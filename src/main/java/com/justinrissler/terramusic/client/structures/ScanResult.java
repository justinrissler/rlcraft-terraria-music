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
    /**
     * Themed floors and ceilings right around the player: the first solid block below and above each of
     * five columns (the player's and the four next to it), so up to 10 per theme. Being inside a
     * Lycanites dungeon gives high numbers; standing in a cave next to one gives none.
     */
    public final Map<Theme, Integer> enclosing = new EnumMap<>(Theme.class);
    /** Quark crystal cave crystals. */
    public int crystals;
    /** Quark cobbedstone, which only generates in Quark's spider nests (30% of their floor and walls). */
    public int cobbedstone;
    /** Quark permafrost, which fills Quark's icy caves (floor, walls, ceiling and the rock behind them). */
    public int permafrost;
    /** Permafrost or packed ice floors and ceilings right around the player, out of 10, like {@link #enclosing}. */
    public int enclosingIcy;
    /** Netherrack, magma and Better Nether's nether grass (out of place on the overworld surface). */
    public int netherGround;
    /** Nether bricks (blocks, stairs, fences). */
    public int netherBricks;
    /** Purpur and end stone bricks (End cities and RLCraft's End structures). */
    public int endCityBlocks;
    /** Built dungeon blocks: mossy cobblestone, stone bricks. */
    public int dungeonBlocks;
    /** Villagers nearby (including mod villagers that extend vanilla's). */
    public int villagers;

    public int theme(Theme t) {
        Integer n = themes.get(t);
        return n == null ? 0 : n;
    }

    public int enclosing(Theme t) {
        Integer n = enclosing.get(t);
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
