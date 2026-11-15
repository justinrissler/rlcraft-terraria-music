package com.justinrissler.terramusic.audio;

import com.justinrissler.terramusic.tracks.Playlist;
import com.justinrissler.terramusic.tracks.SlotTable;
import com.justinrissler.terramusic.tracks.Track;
import com.justinrissler.terramusic.tracks.TrackCatalog;
import org.apache.logging.log4j.Logger;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Terraria-style music mixer.
 *
 * <p>Every chunk, exactly one slot is active (or none). The active slot's voice ramps up to full volume;
 * every other voice ramps down and is dropped once silent. Going back to a slot whose voice is still
 * fading out picks it up where it is, so it keeps its place. When a track ends, the voice moves straight
 * on to another random track from the same playlist (repeats allowed).
 *
 * <p>Threading: the client thread only sets volatile fields and queues commands; voices, decoding and
 * mixing live entirely on the mixer thread.
 */
public final class MusicEngine {

    public static final int SAMPLE_RATE = TrackCatalog.SAMPLE_RATE;
    static final int CHUNK_FRAMES = 1024;
    private static final int MAX_VOICES = 8;

    private final AudioSink sink;
    private final Logger log;
    private final Random random;

    // Set from the client thread
    private volatile SlotTable slots = SlotTable.empty();
    private volatile String activeSlot;
    private volatile float volume = 1f;
    private volatile boolean paused;
    private volatile float fadeSeconds = 3f;
    private volatile float gainFadeSeconds = 0.3f;
    private final ConcurrentLinkedQueue<Runnable> commands = new ConcurrentLinkedQueue<>();

    // Mixer thread only
    private final List<Voice> voices = new ArrayList<>();
    private final Set<File> badFiles = new HashSet<>();
    private final float[] mix = new float[CHUNK_FRAMES * 2];
    private final float[] buf = new float[CHUNK_FRAMES * 2];
    private final byte[] out = new byte[CHUNK_FRAMES * 4];
    private float gain;
    private String failedPlaylistId;
    private int chunkCounter;

    // Published by the mixer thread
    private volatile List<VoiceInfo> snapshot = Collections.emptyList();
    private volatile String status = "stopped";
    private volatile float publishedGain;

    private Thread thread;
    private volatile boolean running;

    public MusicEngine(AudioSink sink, Logger log, Random random) {
        this.sink = sink;
        this.log = log;
        this.random = random;
    }

    // ---- client-thread API ----

    public synchronized void start() {
        if (thread != null) {
            return;
        }
        running = true;
        thread = new Thread(this::run, "TerraMusic-Mixer");
        thread.setDaemon(true);
        thread.setPriority(Thread.NORM_PRIORITY + 1);
        thread.start();
    }

    public synchronized void stop() {
        running = false;
        thread = null;
    }

    public void setSlots(SlotTable slots) {
        this.slots = slots;
        commands.add(() -> failedPlaylistId = null);
    }

    public SlotTable getSlots() {
        return slots;
    }

    /** The slot to play, or null for silence (everything fades out). */
    public void setActiveSlot(String slot) {
        this.activeSlot = slot;
    }

    public String getActiveSlot() {
        return activeSlot;
    }

    /** Output volume, 0..1 (master × music slider × multiplier × jukebox duck). */
    public void setVolume(float volume) {
        this.volume = Math.max(0f, Math.min(1f, volume));
    }

    /** Fades all output out quickly and stops decoding while true (e.g. game window not focused). */
    public void setPaused(boolean paused) {
        this.paused = paused;
    }

    public boolean isPaused() {
        return paused;
    }

    public void setFadeSeconds(float seconds) {
        this.fadeSeconds = Math.max(0.05f, seconds);
    }

    /** Jumps the active voice to another random track from its playlist. */
    public void skip() {
        commands.add(() -> {
            for (Voice v : voices) {
                if (v.target > 0f) {
                    openTrack(v);
                }
            }
        });
    }

    public List<VoiceInfo> getVoices() {
        return snapshot;
    }

    public String getStatus() {
        return status;
    }

    public float getGain() {
        return publishedGain;
    }

    // ---- mixer thread ----

    private void run() {
        boolean open = false;
        boolean warned = false;
        while (running) {
            if (!open) {
                try {
                    sink.open(SAMPLE_RATE);
                    open = true;
                    status = "running";
                    log.info("Audio output opened ({} Hz stereo)", SAMPLE_RATE);
                } catch (Throwable t) {
                    status = "no audio output: " + t.getMessage();
                    if (!warned) {
                        log.warn("Could not open audio output; retrying every 5 s", t);
                        warned = true;
                    }
                    sleep(5000);
                    continue;
                }
            }
            try {
                if (paused && gain <= 0f) {
                    runCommands();
                    publish();
                    sleep(20);
                    continue;
                }
                int bytes = mixChunk();
                sink.write(out, bytes);
            } catch (Throwable t) {
                log.error("Mixer error; resetting voices", t);
                for (Voice v : voices) {
                    v.closeStream();
                }
                voices.clear();
                sleep(500);
            }
        }
        for (Voice v : voices) {
            v.closeStream();
        }
        voices.clear();
        sink.close();
        status = "stopped";
    }

    /** Mixes one chunk into {@link #out}; returns the number of bytes to write. */
    int mixChunk() {
        runCommands();
        updateVoices();

        Arrays.fill(mix, 0f);
        float step = 1f / (fadeSeconds * SAMPLE_RATE);
        for (Voice v : voices) {
            fill(v);
            v.mixInto(buf, mix, CHUNK_FRAMES, step);
        }
        voices.removeIf(v -> {
            if (v.isSilent() || v.track == null) {
                v.closeStream();
                return true;
            }
            return false;
        });

        float targetGain = paused ? 0f : volume;
        float gainStep = 1f / (gainFadeSeconds * SAMPLE_RATE);
        float g = gain;
        for (int i = 0, s = 0, b = 0; i < CHUNK_FRAMES; i++, s += 2) {
            if (g < targetGain) {
                g = Math.min(targetGain, g + gainStep);
            } else if (g > targetGain) {
                g = Math.max(targetGain, g - gainStep);
            }
            b = writeSample(mix[s] * g, b);
            b = writeSample(mix[s + 1] * g, b);
        }
        gain = g;

        if (++chunkCounter % 5 == 0) {
            publish();
        }
        return out.length;
    }

    private int writeSample(float sample, int b) {
        if (sample > 1f) {
            sample = 1f;
        } else if (sample < -1f) {
            sample = -1f;
        }
        int s = (int) (sample * 32767f);
        out[b] = (byte) s;
        out[b + 1] = (byte) (s >> 8);
        return b + 2;
    }

    private void updateVoices() {
        Playlist want = slots.get(activeSlot);
        boolean found = false;
        for (Voice v : voices) {
            boolean active = want != null && v.id.equals(want.id);
            v.target = active ? 1f : 0f;
            found |= active;
        }
        if (want == null) {
            failedPlaylistId = null;
        } else if (!found && !want.id.equals(failedPlaylistId)) {
            Voice v = new Voice(want);
            if (openTrack(v)) {
                v.target = 1f;
                voices.add(v);
                failedPlaylistId = null;
            } else {
                failedPlaylistId = want.id; // don't retry every chunk; retried when the slot changes
            }
        }
        while (voices.size() > MAX_VOICES) {
            Voice quietest = null;
            for (Voice v : voices) {
                if (v.target <= 0f && (quietest == null || v.volume < quietest.volume)) {
                    quietest = v;
                }
            }
            if (quietest == null) {
                break;
            }
            quietest.closeStream();
            voices.remove(quietest);
        }
    }

    /** Fills {@link #buf} with a full chunk from the voice, moving on to the next track if one ends. */
    private void fill(Voice v) {
        int got = 0;
        int attempts = 0;
        while (got < CHUNK_FRAMES && v.track != null) {
            int n;
            try {
                n = v.read(buf, got, CHUNK_FRAMES - got);
            } catch (IOException e) {
                log.warn("Error decoding {}: {}", v.track.file.getName(), e.getMessage());
                badFiles.add(v.track.file);
                n = 0;
            }
            got += n;
            if (got < CHUNK_FRAMES) {
                // Track ended. A wanted voice moves on to a new random track; a fading one just stops.
                if (v.target > 0f && attempts++ < 3 && openTrack(v)) {
                    continue;
                }
                v.closeStream();
                v.track = null;
            }
        }
        if (got < CHUNK_FRAMES) {
            Arrays.fill(buf, got * 2, CHUNK_FRAMES * 2, 0f);
        }
    }

    /** Opens a random playable track for the voice; false if none can be opened. */
    private boolean openTrack(Voice v) {
        List<Track> candidates = new ArrayList<>();
        for (Track t : v.playlist.tracks) {
            if (!badFiles.contains(t.file)) {
                candidates.add(t);
            }
        }
        while (!candidates.isEmpty()) {
            Track t = candidates.get(random.nextInt(candidates.size()));
            try {
                v.open(t);
                return true;
            } catch (IOException e) {
                log.warn("Cannot play {}: {}", t.file.getName(), e.getMessage());
                badFiles.add(t.file);
                candidates.remove(t);
            }
        }
        v.closeStream();
        v.track = null;
        return false;
    }

    private void runCommands() {
        Runnable r;
        while ((r = commands.poll()) != null) {
            r.run();
        }
    }

    private void publish() {
        List<VoiceInfo> infos = new ArrayList<>(voices.size());
        for (Voice v : voices) {
            infos.add(v.info());
        }
        snapshot = Collections.unmodifiableList(infos);
        publishedGain = gain;
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
