package com.justinrissler.terramusic.audio;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;

/**
 * Plays PCM through Java Sound on its own line, outside Minecraft's sound system (like MusicEvents does),
 * so we control the samples and can mix several tracks for real crossfades.
 */
public final class JavaSoundSink implements AudioSink {

    /** Device buffer length in frames (~0.19 s at 44.1 kHz): low enough for responsive volume changes. */
    private static final int BUFFER_FRAMES = 8192;

    private SourceDataLine line;

    @Override
    public void open(int sampleRate) throws Exception {
        AudioFormat format = new AudioFormat(sampleRate, 16, 2, true, false);
        SourceDataLine l = AudioSystem.getSourceDataLine(format);
        l.open(format, BUFFER_FRAMES * 4);
        l.start();
        line = l;
    }

    @Override
    public void write(byte[] data, int length) {
        line.write(data, 0, length);
    }

    @Override
    public void close() {
        if (line != null) {
            line.stop();
            line.flush();
            line.close();
            line = null;
        }
    }
}
