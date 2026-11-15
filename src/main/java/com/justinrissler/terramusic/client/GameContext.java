package com.justinrissler.terramusic.client;

/**
 * Snapshot of everything the slot rules look at, read once per evaluation. Plain fields so tests can
 * build one directly.
 */
public final class GameContext {

    public boolean inWorld;
    public int dimension;
    public String biomeId = "?";
    public BiomeGroup group = BiomeGroup.DEFAULT;
    public double y;

    public boolean underground;
    public int skyLight;
    public int cover;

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
