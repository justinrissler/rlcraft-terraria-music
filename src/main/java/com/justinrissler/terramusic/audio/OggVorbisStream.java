package com.justinrissler.terramusic.audio;

import com.jcraft.jogg.Packet;
import com.jcraft.jogg.Page;
import com.jcraft.jogg.StreamState;
import com.jcraft.jogg.SyncState;
import com.jcraft.jorbis.Block;
import com.jcraft.jorbis.Comment;
import com.jcraft.jorbis.DspState;
import com.jcraft.jorbis.Info;

import java.io.BufferedInputStream;
import java.io.Closeable;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * Streams PCM out of an Ogg Vorbis file using JOrbis (bundled with Minecraft via
 * paulscode's codecjorbis). Output is always interleaved stereo float samples in
 * [-1, 1]; mono files are duplicated to both channels, extra channels are dropped.
 */
public final class OggVorbisStream implements Closeable {

    private static final int READ_SIZE = 8192;

    private final InputStream in;
    private final SyncState oy = new SyncState();
    private final StreamState os = new StreamState();
    private final Page og = new Page();
    private final Packet op = new Packet();
    private final Info vi = new Info();
    private final Comment vc = new Comment();
    private final DspState vd = new DspState();
    private final Block vb = new Block(vd);
    private final float[][][] pcm = new float[1][][];
    private final int[] index;
    private boolean endOfStream;

    public final int channels;
    public final int sampleRate;

    public OggVorbisStream(File file) throws IOException {
        in = new BufferedInputStream(new FileInputStream(file), 65536);
        try {
            oy.init();
            readHeaders();
        } catch (IOException | RuntimeException e) {
            close();
            throw e instanceof IOException ? (IOException) e : new IOException("Failed to read Vorbis headers", e);
        }
        channels = vi.channels;
        sampleRate = vi.rate;
        index = new int[vi.channels];
    }

    private void readHeaders() throws IOException {
        if (!readPage()) {
            throw new IOException("Not an Ogg stream");
        }
        os.init(og.serialno());
        vi.init();
        vc.init();
        if (os.pagein(og) < 0 || os.packetout(op) != 1 || vi.synthesis_headerin(vc, op) < 0) {
            throw new IOException("Not an Ogg Vorbis stream");
        }
        int headers = 1;
        while (headers < 3) {
            int r = os.packetout(op);
            if (r == 1) {
                if (vi.synthesis_headerin(vc, op) < 0) {
                    throw new IOException("Corrupt Vorbis header");
                }
                headers++;
            } else if (r == 0) {
                if (!readPage()) {
                    throw new IOException("End of file inside Vorbis headers");
                }
                os.pagein(og);
            } else {
                throw new IOException("Corrupt Vorbis header packet");
            }
        }
        vd.synthesis_init(vi);
        vb.init(vd);
    }

    /** Pulls the next Ogg page into {@link #og}; false at end of file. */
    private boolean readPage() throws IOException {
        while (true) {
            int r = oy.pageout(og);
            if (r == 1) {
                return true;
            }
            if (r < 0) {
                continue; // lost sync; pageout skips ahead
            }
            int offset = oy.buffer(READ_SIZE);
            int n = in.read(oy.data, offset, READ_SIZE);
            if (n <= 0) {
                return false;
            }
            oy.wrote(n);
        }
    }

    /**
     * Decodes up to {@code frames} stereo frames into {@code out} starting at frame {@code offsetFrames}
     * (so samples {@code [offsetFrames*2, (offsetFrames+frames)*2)}).
     *
     * @return frames written; fewer than requested only at the end of the track (0 once fully drained)
     */
    public int read(float[] out, int offsetFrames, int frames) throws IOException {
        int written = 0;
        while (written < frames) {
            int available = vd.synthesis_pcmout(pcm, index);
            if (available > 0) {
                int n = Math.min(available, frames - written);
                float[] left = pcm[0][0];
                float[] right = channels > 1 ? pcm[0][1] : left;
                int li = index[0];
                int ri = channels > 1 ? index[1] : li;
                int o = (offsetFrames + written) * 2;
                for (int i = 0; i < n; i++) {
                    out[o++] = left[li + i];
                    out[o++] = right[ri + i];
                }
                vd.synthesis_read(n);
                written += n;
                continue;
            }
            if (endOfStream) {
                break;
            }
            int r = os.packetout(op);
            if (r == 1) {
                if (vb.synthesis(op) == 0) {
                    vd.synthesis_blockin(vb);
                }
            } else if (r == 0) {
                if (readPage()) {
                    os.pagein(og);
                } else {
                    endOfStream = true;
                }
            }
            // r < 0: hole in the data; skip the packet
        }
        return written;
    }

    @Override
    public void close() {
        try {
            in.close();
        } catch (IOException ignored) {
        }
        try {
            os.clear();
            vb.clear();
            vd.clear();
            vi.clear();
            oy.clear();
        } catch (RuntimeException ignored) {
        }
    }
}
