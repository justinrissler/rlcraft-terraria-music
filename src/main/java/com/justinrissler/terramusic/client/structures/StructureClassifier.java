package com.justinrissler.terramusic.client.structures;

import com.justinrissler.terramusic.client.SlotResolver;

/**
 * Turns a {@link ScanResult} into a structure slot (or {@link StructureNames#TOWN}). Pure, for testing.
 * Thresholds are in sampled blocks (about 1 in 8 blocks is sampled).
 */
public final class StructureClassifier {

    static final int THEME_MIN = 8;
    static final int END_CITY_MIN = 12;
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

    public static Match classify(ScanResult r, int dimension, boolean underground) {
        ScanResult.Theme theme = r.strongestTheme();
        if (theme != null && r.theme(theme) >= THEME_MIN) {
            String name = "Lycanites " + theme.name().toLowerCase() + " dungeon";
            switch (theme) {
                case ABERRANT:
                    return new Match("aberrant", name, true);
                case LUSH:
                    return new Match("lihzahrd", name, true);
                case SHADOW: // Shadow Labyrinth
                case ASHEN:  // Ashen Mausoleum
                    return new Match("eerie", name, true);
                default:
                    return new Match("dungeon", name, true);
            }
        }
        if (dimension == SlotResolver.END && r.endCityBlocks >= END_CITY_MIN) {
            return new Match("end_megacity", "End city blocks", true);
        }
        if (dimension == SlotResolver.NETHER && r.netherBricks >= NETHER_BRICK_MIN) {
            return new Match("nether_city", "Nether bricks", true);
        }
        // Dungeons: several spawners, so the little one-spawner cobblestone rooms don't count.
        // Spider spawners only count towards a dungeon when it's clearly built (lots of dungeon blocks).
        int otherSpawners = r.spawners - r.spiderSpawners;
        boolean builtUp = r.dungeonBlocks >= DUNGEON_BLOCKS_MIN;
        if (otherSpawners >= DUNGEON_SPAWNERS_MIN || (builtUp && r.spawners >= DUNGEON_SPAWNERS_MIN)
                || (builtUp && otherSpawners >= DUNGEON_SPAWNERS_MIN - 1)) {
            return new Match("dungeon", r.spawners + " spawners", true);
        }
        if (r.crystals >= CRYSTAL_MIN) {
            return new Match("gem_cave", "crystal cave", false);
        }
        // Spider caves: dense webs plus a spider spawner (or very dense webs), and not a mineshaft,
        // whose webs and cave spider spawners look much the same
        if (underground && r.mineshaftBlocks < MINESHAFT_BLOCKS_MAX
                && ((r.spiderSpawners > 0 && r.webs >= WEB_WITH_SPIDER_SPAWNER_MIN) || r.webs >= WEB_MIN)) {
            return new Match("spider_cave", r.webs + " cobwebs" + (r.spiderSpawners > 0 ? " + spider spawner" : ""), false);
        }
        if (r.villagers >= VILLAGERS_MIN) {
            return new Match(StructureNames.TOWN, r.villagers + " villagers", false);
        }
        return null;
    }

    private StructureClassifier() {
    }
}
