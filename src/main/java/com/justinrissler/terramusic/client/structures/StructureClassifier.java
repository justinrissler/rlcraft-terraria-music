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
    /** Webs alone (no spider spawner): has to be a real nest, ~200 cobwebs nearby. */
    static final int WEB_MIN = 24;
    /** Webs with a spider spawner nearby. */
    static final int WEB_WITH_SPIDER_SPAWNER_MIN = 12;
    /** Rails / fences / planks: at or above this, it's a mineshaft, not a spider cave. */
    static final int MINESHAFT_BLOCKS_MAX = 6;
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
        // Spider caves: dense webs plus a spider spawner (or very dense webs), and not a mineshaft,
        // whose webs and cave spider spawners look much the same
        if (underground && r.mineshaftBlocks < MINESHAFT_BLOCKS_MAX
                && ((r.spiderSpawners > 0 && r.webs >= WEB_WITH_SPIDER_SPAWNER_MIN) || r.webs >= WEB_MIN)) {
            return new Match("spider_cave", r.webs + " cobwebs" + (r.spiderSpawners > 0 ? " + spider spawner" : ""), false);
        }
        if (r.villagers >= VILLAGERS_MIN) {
            return new Match(StructureNames.TOWN, r.villagers + " villagers within " + StructureScanner.VILLAGER_RADIUS + " blocks", false);
        }
        return null;
    }

    private StructureClassifier() {
    }
}
