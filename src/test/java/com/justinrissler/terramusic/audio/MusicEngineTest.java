package com.justinrissler.terramusic.audio;

import com.justinrissler.terramusic.tracks.DefaultSlots;
import com.justinrissler.terramusic.tracks.Playlist;
import com.justinrissler.terramusic.tracks.SlotTable;
import com.justinrissler.terramusic.tracks.Track;
import com.justinrissler.terramusic.tracks.TrackCatalog;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class MusicEngineTest {

    private static final Logger LOG = LogManager.getLogger("TerraMusicTest");

    /** The local test instance; tests that need real tracks are skipped when it isn't there. */
    private static final File MUSIC = new File(
            "C:/Users/Justin/curseforge/minecraft/Instances/RLCraft n SIMPLE tomb n tmusic ME claude/music");

    @Test
    void voiceRampsLinearlyTowardsTarget() {
        Track t = new Track("x", new File("x.ogg"), 2, 44100, -1);
        Voice v = new Voice(new Playlist(Collections.singletonList(t)));
        v.volume = 0f;
        v.target = 1f;
        float[] buf = new float[8];
        java.util.Arrays.fill(buf, 1f);
        float[] mix = new float[8];
        v.mixInto(buf, mix, 4, 0.25f);
        assertEquals(1f, v.volume, 1e-6);
        assertEquals(0.25f, mix[0], 1e-6);
        assertEquals(1f, mix[6], 1e-6);
        v.target = 0f;
        v.mixInto(buf, new float[8], 4, 0.5f);
        assertTrue(v.isSilent());
    }

    @Test
    void decodesRealTrack() throws Exception {
        assumeTrue(MUSIC.isDirectory(), "test instance not present");
        TrackCatalog catalog = TrackCatalog.scan(MUSIC, LOG);
        Track day = catalog.get("overworld_day");
        assertTrue(day.totalFrames > 44100L * 60, "overworld_day should be over a minute long");
        try (OggVorbisStream s = new OggVorbisStream(day.file)) {
            assertEquals(2, s.channels);
            assertEquals(44100, s.sampleRate);
            float[] buf = new float[4096 * 2];
            int n = s.read(buf, 0, 4096);
            assertEquals(4096, n);
            // skip the quiet intro; there should be actual signal within the first ~5 s
            float peak = 0f;
            for (int i = 0; i < 50; i++) {
                s.read(buf, 0, 4096);
                for (float f : buf) {
                    peak = Math.max(peak, Math.abs(f));
                }
            }
            assertTrue(peak > 0.01f, "expected audible signal, peak was " + peak);
            assertTrue(peak <= 1.5f, "samples out of range: " + peak);
        }
    }

    /**
     * Terraria-style crossfade: switching slots keeps both voices playing while one fades in and the
     * other out; switching back before the old one is silent reuses it rather than restarting.
     */
    @Test
    void crossfadesAndResumesFadingVoice() {
        assumeTrue(MUSIC.isDirectory(), "test instance not present");
        TrackCatalog catalog = TrackCatalog.scan(MUSIC, LOG);
        MusicEngine engine = new MusicEngine(new NullSink(), LOG, new Random(1));
        engine.setSlots(SlotTable.build(DefaultSlots.SLOTS, catalog, LOG));
        engine.setFadeSeconds(1f);
        int chunksPerSecond = MusicEngine.SAMPLE_RATE / MusicEngine.CHUNK_FRAMES;

        engine.setActiveSlot("night");
        run(engine, chunksPerSecond * 2);
        List<VoiceInfo> v = engine.getVoices();
        assertEquals(1, v.size());
        assertEquals("overworld_night", v.get(0).trackKey);
        assertEquals(1f, v.get(0).volume, 1e-3);
        long nightPosition = v.get(0).positionFrames;

        engine.setActiveSlot("desert");
        run(engine, chunksPerSecond / 2);
        v = engine.getVoices();
        assertEquals(2, v.size(), "both tracks should play during the crossfade");
        float nightVol = volumeOf(v, "overworld_night");
        float desertVol = volumeOf(v, "desert");
        assertTrue(nightVol > 0.2f && nightVol < 0.8f, "night mid-fade: " + nightVol);
        assertTrue(desertVol > 0.2f && desertVol < 0.8f, "desert mid-fade: " + desertVol);

        // Back to night before it finished fading out: same voice continues from where it was
        engine.setActiveSlot("night");
        run(engine, chunksPerSecond * 2);
        v = engine.getVoices();
        assertEquals(1, v.size(), "desert should have faded out and been dropped");
        assertEquals("overworld_night", v.get(0).trackKey);
        assertTrue(v.get(0).positionFrames > nightPosition + MusicEngine.SAMPLE_RATE * 2L,
                "night should have kept playing, not restarted");

        engine.setActiveSlot(null);
        run(engine, chunksPerSecond * 2);
        assertTrue(engine.getVoices().isEmpty(), "everything fades out with no slot");
    }

    /** When a track ends, the same voice moves straight on to a (random) next track instead of stopping. */
    @Test
    void movesOnToNextTrackWhenOneEnds() {
        assumeTrue(MUSIC.isDirectory(), "test instance not present");
        TrackCatalog catalog = TrackCatalog.scan(MUSIC, LOG);
        MusicEngine engine = new MusicEngine(new NullSink(), LOG, new Random(3));
        engine.setSlots(SlotTable.build(DefaultSlots.SLOTS, catalog, LOG));
        engine.setActiveSlot("night"); // single-track playlist, so the next track is the same one again

        long length = catalog.get("overworld_night").totalFrames;
        int chunks = (int) (length / MusicEngine.CHUNK_FRAMES) + MusicEngine.SAMPLE_RATE * 5 / MusicEngine.CHUNK_FRAMES;
        run(engine, chunks);
        List<VoiceInfo> v = engine.getVoices();
        assertEquals(1, v.size());
        assertEquals("overworld_night", v.get(0).trackKey);
        assertEquals(1f, v.get(0).volume, 1e-3, "no dip in volume at the track boundary");
        assertTrue(v.get(0).positionFrames < MusicEngine.SAMPLE_RATE * 10L,
                "should be a few seconds into the next play-through, was " + v.get(0).positionFrames);
    }

    @Test
    void sameTracksDifferentSlotsDoNotCrossfade() {
        assumeTrue(MUSIC.isDirectory(), "test instance not present");
        TrackCatalog catalog = TrackCatalog.scan(MUSIC, LOG);
        SlotTable slots = SlotTable.build(DefaultSlots.SLOTS, catalog, LOG);
        assertEquals(slots.get("jungle_ug").id, slots.get("spider_cave").id);
        assertNotEquals(slots.get("day").id, slots.get("night").id);

        MusicEngine engine = new MusicEngine(new NullSink(), LOG, new Random(2));
        engine.setSlots(slots);
        engine.setActiveSlot("jungle_ug");
        run(engine, 50);
        engine.setActiveSlot("spider_cave");
        run(engine, 50);
        assertEquals(1, engine.getVoices().size());
    }

    private static void run(MusicEngine engine, int chunks) {
        for (int i = 0; i < chunks; i++) {
            engine.mixChunk();
        }
        // force a snapshot so getVoices() reflects the latest state
        for (int i = 0; i < 5; i++) {
            engine.mixChunk();
        }
    }

    private static float volumeOf(List<VoiceInfo> voices, String key) {
        for (VoiceInfo v : voices) {
            if (v.trackKey.equals(key)) {
                return v.volume;
            }
        }
        throw new AssertionError("no voice playing " + key + " in " + voices.size() + " voices");
    }

    private static final class NullSink implements AudioSink {
        @Override
        public void open(int sampleRate) {
        }

        @Override
        public void write(byte[] data, int length) {
        }

        @Override
        public void close() {
        }
    }
}
