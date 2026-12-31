package com.justinrissler.terramusic.client.structures;

import com.justinrissler.terramusic.client.SlotResolver;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/**
 * Turns a {@link ScanResult} into a structure slot (or {@link StructureNames#TOWN}). Pure, for testing.
 * Thresholds are in sampled blocks (about 1 in 8 blocks is sampled).
 */
public final class StructureClassifier {

    static final int THEME_MIN = 8;
    /** Themed floor/ceiling hits (out of 10) needed to count as inside a Lycanites dungeon. */
    static final int ENCLOSED_MIN = 3;
    static final int END_CITY_MIN = 12;
    /**
     * Netherrack / magma / nether grass on the overworld surface: the ruined Nether portals and the crater
     * have 230-1250 of those blocks; the next most is ~50 (fireplaces and forges), so ~130 blocks.
     */
    static final int NETHER_GROUND_MIN = 16;
    static final int NETHER_BRICK_MIN = 16;
    static final int CRYSTAL_MIN = 4;
    /**
     * Cobbedstone for a spider cave, ~60 blocks. Quark's nests here are at least 20x24x20 rooms with 30% of
     * the floor and walls cobbedstone, so even a small one gives a few dozen samples.
     */
    static final int COBBEDSTONE_MIN = 8;
    /**
     * Permafrost for an icy cave, ~250 blocks. Quark turns all the stone in the cave's area into it, so inside
     * one the scan finds 60-2500 samples...
     */
    static final int PERMAFROST_MIN = 32;
    /**
     * ...but ordinary caves next to one see up to ~1350 through the rock, so the floor and ceiling have to be
     * icy too (3 of 10: 97-99% of the places to stand in a real one, against 1-2% of those around it).
     */
    static final int ENCLOSED_ICY_MIN = 3;
    static final int DUNGEON_SPAWNERS_MIN = 3;
    static final int DUNGEON_BLOCKS_MIN = 16;
    static final int VILLAGERS_MIN = 2;

    public static final class Match {
        public final String slot;
        public final String reason;
        /** True for dungeon-like matches worth remembering after spawners are gone. */
        public final boolean rememberable;

        Match(String slot, String reason, boolean rememberable) {
            this.slot = slot;
            this.reason = reason;
            this.rememberable = rememberable;
        }
    }

    /** Default Lycanites dungeon theme → slot. */
    public static final Map<ScanResult.Theme, String> DEFAULT_THEME_SLOTS;
    /** Active theme → slot (from the config {@code lycanitesDungeons}); an empty slot means no music. */
    private static volatile Map<ScanResult.Theme, String> themeSlots;

    static {
        Map<ScanResult.Theme, String> m = new EnumMap<>(ScanResult.Theme.class);
        m.put(ScanResult.Theme.ABERRANT, "aberrant");  // Aberrant Station
        m.put(ScanResult.Theme.LUSH, "lihzahrd");      // Lush Tomb
        m.put(ScanResult.Theme.SHADOW, "eerie");       // Shadow Labyrinth
        m.put(ScanResult.Theme.ASHEN, "eerie");        // Ashen Mausoleum
        m.put(ScanResult.Theme.DEMONIC, "dungeon");    // Demonic Temple
        m.put(ScanResult.Theme.DESERT, "dungeon");     // Desert Crypts
        m.put(ScanResult.Theme.STREAM, "dungeon");     // Stream Shrine
        DEFAULT_THEME_SLOTS = Collections.unmodifiableMap(m);
        themeSlots = DEFAULT_THEME_SLOTS;
    }

    public static Map<ScanResult.Theme, String> themeSlots() {
        return themeSlots;
    }

    public static void setThemeSlots(Map<ScanResult.Theme, String> map) {
        Map<ScanResult.Theme, String> m = new EnumMap<>(ScanResult.Theme.class);
        m.putAll(map);
        themeSlots = Collections.unmodifiableMap(m);
    }

    public static Match classify(ScanResult r, int dimension, boolean underground) {
        // Lycanites dungeons: only once you're inside (themed floor/ceiling around you), not from a cave
        // next to one, since the scan sees their walls through the rock
        ScanResult.Theme inside = null;
        for (ScanResult.Theme t : ScanResult.Theme.values()) {
            if (r.theme(t) >= THEME_MIN && r.enclosing(t) >= ENCLOSED_MIN
                    && (inside == null || r.enclosing(t) > r.enclosing(inside))) {
                inside = t;
            }
        }
        if (inside != null) {
            String slot = themeSlots.get(inside);
            if (slot != null && !slot.isEmpty()) {
                return new Match(slot, "inside a Lycanites " + inside.name().toLowerCase() + " dungeon ("
                        + r.enclosing(inside) + "/10 themed floor and ceiling)", false);
            }
        }
        ScanResult.Theme near = r.strongestTheme();
        boolean besideThemedDungeon = inside == null && near != null && r.theme(near) >= THEME_MIN;
        // Out-of-place Nether ground on the overworld surface (ruined portals, craters); not in towns
        if (dimension == SlotResolver.OVERWORLD && !underground && r.netherGround >= NETHER_GROUND_MIN
                && r.villagers < VILLAGERS_MIN) {
            return new Match("eerie", r.netherGround + " netherrack / magma / nether grass samples on the"
                    + " overworld surface", false);
        }
        if (dimension == SlotResolver.END && r.endCityBlocks >= END_CITY_MIN) {
            return new Match("end_megacity", r.endCityBlocks + " purpur / end brick samples", true);
        }
        if (dimension == SlotResolver.NETHER && r.netherBricks >= NETHER_BRICK_MIN) {
            return new Match("nether_city", r.netherBricks + " nether brick samples", true);
        }
        // Dungeons: several spawners, so the little one-spawner cobblestone rooms don't count.
        // Spider spawners only count towards a dungeon when it's clearly built (lots of dungeon blocks).
        int otherSpawners = r.spawners - r.spiderSpawners;
        boolean builtUp = r.dungeonBlocks >= DUNGEON_BLOCKS_MIN;
        // (Skipped right beside a Lycanites dungeon: those spawners are its own, behind the wall.)
        if (!besideThemedDungeon && (otherSpawners >= DUNGEON_SPAWNERS_MIN || (builtUp && r.spawners >= DUNGEON_SPAWNERS_MIN)
                || (builtUp && otherSpawners >= DUNGEON_SPAWNERS_MIN - 1))) {
            return new Match("dungeon", r.spawners + " spawners within " + StructureScanner.SPAWNER_RADIUS
                    + " blocks" + (builtUp ? ", stone brick / mossy cobblestone" : ""), true);
        }
        if (r.crystals >= CRYSTAL_MIN) {
            return new Match("gem_cave", r.crystals + " Quark crystal samples", false);
        }
        // Spider caves: Quark spider nests, by their cobbedstone floor and walls. Unlike cobwebs, it's still
        // there after the player clears the webs, and nothing else generates it (mineshafts don't count).
        if (underground && r.cobbedstone >= COBBEDSTONE_MIN) {
            return new Match("spider_cave", r.cobbedstone + " cobbedstone samples (Quark spider nest)", false);
        }
        // Icy caves: Quark's permafrost caves. They're only blocks, under any cold biome (e.g. taiga, which isn't
        // snowy), so the biome doesn't show them.
        if (underground && r.permafrost >= PERMAFROST_MIN && r.enclosingIcy >= ENCLOSED_ICY_MIN) {
            return new Match("ice_ug", "inside a Quark permafrost cave (" + r.permafrost + " permafrost samples, "
                    + r.enclosingIcy + "/10 icy floor and ceiling)", false);
        }
        if (r.villagers >= VILLAGERS_MIN) {
            return new Match(StructureNames.TOWN, r.villagers + " villagers within " + StructureScanner.VILLAGER_RADIUS + " blocks", false);
        }
        return null;
    }

    private StructureClassifier() {
    }
}
