package com.justinrissler.terramusic.audio;

/** Where mixed 16-bit little-endian stereo PCM goes. Lets tests run the mixer without a sound card. */
public interface AudioSink {

    /** Opens the output; throws if no device is available. */
    void open(int sampleRate) throws Exception;

    /** Writes {@code length} bytes; blocks while the device buffer is full (this paces the mixer). */
    void write(byte[] data, int length);

    void close();
}
