package com.justinrissler.terramusic.client;

/**
 * Snapshot of everything the slot rules look at, read once per evaluation. Plain fields so tests can
 * build one directly.
 */
public final class GameContext {

    public boolean inWorld;
    /** Just joined: the title music holds for a moment while the world's age arrives (see {@link Intro}). */
    public boolean joining;
    /** The Journey Begins: first time in a brand-new world. */
    public boolean intro;
    /** The End credits screen is showing. */
    public boolean credits;
    public int dimension;
    public String biomeId = "?";
    public BiomeGroup group = BiomeGroup.DEFAULT;
    public double y;

    public boolean underground;
    public int skyLight;
    public int cover;
    /** Blocks below the surrounding ground (negative = above it), or {@link UndergroundDetector#NO_DEPTH}. */
    public int groundDepth = UndergroundDetector.NO_DEPTH;
    /** Standing on a sky island / floating structure. */
    public boolean floating;

    /** World time within the day, 0..23999. */
    public long timeOfDay;
    public boolean day;
    /** Early morning (dawn to ~9 AM): Terraria's Morning Rain window. */
    public boolean morning;

    /** It's raining in the world at all (deserts included, where it shows as nothing). */
    public boolean worldRaining;
    /** Rain is actually falling where the player is. */
    public boolean rainingHere;
    /** Snow is actually falling where the player is. */
    public boolean snowingHere;
    public boolean thundering;
    public float temperature;

    /** Bloodmoon mod reports a blood moon (music also requires night). */
    public boolean bloodMoon;
    /** Running Lycanites mob event name, or null. */
    public String mobEvent;
    /** Boss slot to play, or null. */
    public String bossSlot;
    /** What triggered the boss music (entity id + distance, or boss bar name), for F3. */
    public String bossSource;

    /** Structure / special-cave slot, {@code "town"}, or null. */
    public String structureSlot;
    /** Why (structure name, spawner count, blocks...), for F3. */
    public String structureReason;

    public static GameContext menu() {
        return new GameContext();
    }

    public String weatherName() {
        if (snowingHere) {
            return thundering ? "snow+thunder" : "snow";
        }
        if (rainingHere) {
            return thundering ? "thunderstorm" : "rain";
        }
        return worldRaining ? "rain elsewhere" : "clear";
    }
}
