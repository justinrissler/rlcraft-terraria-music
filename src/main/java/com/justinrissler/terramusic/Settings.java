package com.justinrissler.terramusic;

/** Tunables. Phase 6 moves these into the JSON config; for now they're constants. */
public final class Settings {

    /** Seconds for a full crossfade between two tracks. Adjustable in game with /terramusic fade. */
    public static float fadeSeconds = 6f;

    /** Extra multiplier on top of Minecraft's Master × Music sliders. */
    public static float volumeMultiplier = 1f;

    /** Pause (with a quick fade) while the game window is minimized or not focused. */
    public static boolean pauseWhenUnfocused = true;

    /** Music fades out while a jukebox record is playing within this many blocks. */
    public static double jukeboxRange = 64;

    /** How often the music slot is re-evaluated, in client ticks. */
    public static int resolveIntervalTicks = 10;

    private Settings() {
    }
}
