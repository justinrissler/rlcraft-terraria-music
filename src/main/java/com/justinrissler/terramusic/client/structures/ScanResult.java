package com.justinrissler.terramusic.client.structures;

import java.util.EnumMap;
import java.util.Map;

/**
 * What the structure scan found around the player. Block counts are counts of <em>sampled</em> blocks
 * (the scan checks every other block on each axis, so roughly 1 in 8). Plain fields so tests can build one.
 */
public final class ScanResult {

    /** Lycanites dungeon themes, recognised by their block names. */
    public enum Theme {
        ABERRANT, ASHEN, DEMONIC, DESERT, LUSH, SHADOW, STREAM
    }

    /** Mob spawners near the player (any mob). */
    public int spawners;
    /** Of those, spawners for spiders / cave spiders. */
    public int spiderSpawners;
    public final Map<Theme, Integer> themes = new EnumMap<>(Theme.class);
    /** Quark crystal cave crystals. */
    public int crystals;
    /** Cobwebs. */
    public int webs;
    /** Nether bricks (blocks, stairs, fences). */
    public int netherBricks;
    /** Purpur and end stone bricks (End cities and RLCraft's End structures). */
    public int endCityBlocks;
    /** Built dungeon blocks: mossy cobblestone, stone bricks. */
    public int dungeonBlocks;
    /** Mineshaft supports and tracks: rails, oak fences, planks. */
    public int mineshaftBlocks;
    /** Villagers nearby (including mod villagers that extend vanilla's). */
    public int villagers;

    public int theme(Theme t) {
        Integer n = themes.get(t);
        return n == null ? 0 : n;
    }

    public Theme strongestTheme() {
        Theme best = null;
        int bestCount = 0;
        for (Map.Entry<Theme, Integer> e : themes.entrySet()) {
            if (e.getValue() > bestCount) {
                best = e.getKey();
                bestCount = e.getValue();
            }
        }
        return best;
    }
}
