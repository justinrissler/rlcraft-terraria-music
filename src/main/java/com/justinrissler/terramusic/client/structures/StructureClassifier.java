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
    static final int WEB_MIN = 10;
    static final int WEB_WITH_SPIDER_SPAWNER_MIN = 4;
    static final int DUNGEON_BLOCKS_MIN = 8;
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
        if (r.crystals >= CRYSTAL_MIN) {
            return new Match("gem_cave", "crystal cave", false);
        }
        if (underground && (r.webs >= WEB_MIN || (r.spiderSpawners > 0 && r.webs >= WEB_WITH_SPIDER_SPAWNER_MIN))) {
            return new Match("spider_cave", "cobwebs" + (r.spiderSpawners > 0 ? " + spider spawner" : ""), false);
        }
        int otherSpawners = r.spawners - r.spiderSpawners;
        if (r.spawners >= 2 || (r.spawners >= 1 && r.dungeonBlocks >= DUNGEON_BLOCKS_MIN)
                || (otherSpawners >= 1 && r.dungeonBlocks >= DUNGEON_BLOCKS_MIN / 2)) {
            return new Match("dungeon", r.spawners + " spawner(s)", true);
        }
        if (r.villagers >= VILLAGERS_MIN) {
            return new Match(StructureNames.TOWN, r.villagers + " villagers", false);
        }
        return null;
    }

    private StructureClassifier() {
    }
}
