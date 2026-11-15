package com.justinrissler.terramusic.audio;

/** Read-only snapshot of a voice, for the F3 screen and commands. */
public final class VoiceInfo {

    public final String playlistId;
    public final String trackKey;
    public final long positionFrames;
    public final long totalFrames;
    public final float volume;
    public final float target;

    VoiceInfo(String playlistId, String trackKey, long positionFrames, long totalFrames, float volume, float target) {
        this.playlistId = playlistId;
        this.trackKey = trackKey;
        this.positionFrames = positionFrames;
        this.totalFrames = totalFrames;
        this.volume = volume;
        this.target = target;
    }

    public static String formatTime(long frames) {
        if (frames < 0) {
            return "?:??";
        }
        long seconds = frames / com.justinrissler.terramusic.tracks.TrackCatalog.SAMPLE_RATE;
        return String.format("%d:%02d", seconds / 60, seconds % 60);
    }
}
