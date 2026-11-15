package com.justinrissler.terramusic;

/** Tunables. Set from the {@code general} section of the JSON config; these are the defaults. */
public final class Settings {

    /** Seconds for a full crossfade between two tracks. Adjustable in game with /terramusic fade. */
    public static float fadeSeconds = 6f;

    /** Extra multiplier on top of Minecraft's Master × Music sliders. */
    public static float volumeMultiplier = 1f;

    /** Pause (with a quick fade) while the game window is minimized or not focused. */
    public static boolean pauseWhenUnfocused = true;

    /** Music fades out while a jukebox record is playing within this many blocks. */
    public static double jukeboxRange = 64;

    /** On the surface at or above this Y, play High Wind instead of day/night music (just under cloud height, 128). */
    public static double highWindY = 124;

    /** At or above this Y, play Space Day / Space (Terraria's space layer). */
    public static double spaceY = 192;

    /** Floating-island Aether music needs the ground at least this far below you... */
    public static int floatingMinHeight = 30;
    /** ...and you at or above this Y. */
    public static int floatingMinY = 100;

    /** A boss starts counting once you're within this many blocks of it horizontally, with line of sight... */
    public static double bossEngageRange = 20;
    /** ...and within this many blocks up/down (so a boss several floors away doesn't count). */
    public static double bossEngageHeight = 8;
    /** Once fighting, the fight continues while the boss can see you within this range (ranged fights, healing). */
    public static double bossFightRange = 96;
    /** Bosses further than this never count. */
    public static double bossKeepRange = 128;

    /**
     * Any other boss bar on screen plays the Boss 1 fallback. In RLCraft that includes Lycanites rare
     * variants (e.g. Lunar Grue). Blights and Champions don't use boss bars, so they never trigger it.
     */
    public static boolean bossBarFallback = true;

    /** Play blood moon music (Bloodmoon mod). */
    public static boolean bloodMoonMusic = true;
    /** Play invasion music for Lycanites mob events. */
    public static boolean mobEventMusic = true;
    /** Detect structures, special caves and towns. */
    public static boolean structureMusic = true;
    /** Singleplayer: read Recurrent Complex structure names. */
    public static boolean recurrentComplex = true;

    /** How often the music slot is re-evaluated, in client ticks. */
    public static int resolveIntervalTicks = 10;

    private Settings() {
    }
}
