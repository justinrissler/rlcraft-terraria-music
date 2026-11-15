package com.justinrissler.terramusic.tracks;

import java.io.File;

/** One music file in the instance's music folder. */
public final class Track {

    /** Short name used in config, e.g. {@code overworld_day}. See {@link TrackCatalog#keyOf(String)}. */
    public final String key;
    public final File file;
    public final int channels;
    public final int sampleRate;
    /** Length in sample frames, or -1 if unknown. */
    public final long totalFrames;

    public Track(String key, File file, int channels, int sampleRate, long totalFrames) {
        this.key = key;
        this.file = file;
        this.channels = channels;
        this.sampleRate = sampleRate;
        this.totalFrames = totalFrames;
    }

    @Override
    public String toString() {
        return key;
    }
}
