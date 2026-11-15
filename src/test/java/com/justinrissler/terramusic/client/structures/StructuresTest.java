package com.justinrissler.terramusic.client.structures;

import com.justinrissler.terramusic.client.BiomeGroup;
import com.justinrissler.terramusic.client.GameContext;
import com.justinrissler.terramusic.client.SlotResolver;
import com.justinrissler.terramusic.tracks.DefaultSlots;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StructuresTest {

    private static final List<String> NONE = Collections.emptyList();

    // ---- structure names (RLCraft's Recurrent Complex list) ----

    @Test
    void recComplexNames() {
        assertEquals(StructureNames.TOWN, StructureNames.slotFor("P_PlainsCity"));
        assertEquals(StructureNames.TOWN, StructureNames.slotFor("RLCraft_SmallTown"));
        assertEquals(StructureNames.TOWN, StructureNames.slotFor("RLCraft_LargeUndergroundTown"));
        assertEquals(StructureNames.TOWN, StructureNames.slotFor("P_TownMeridor"));
        assertEquals(StructureNames.TOWN, StructureNames.slotFor("P_VillageInn"));
        assertEquals(StructureNames.TOWN, StructureNames.slotFor("P_JungleVillage"));
        assertEquals("nether_city", StructureNames.slotFor("RLCraft_NetherCity_Church"));
        assertEquals("end_megacity", StructureNames.slotFor("RLCraft_End_MegaCity_Middle_Boss"));
        assertEquals("lihzahrd", StructureNames.slotFor("P_MayanTemple3"));
        assertEquals("dungeon", StructureNames.slotFor("P_CathedralOfMadness"));
        assertEquals("dungeon", StructureNames.slotFor("RLCraft_MegaBattleTower_BossFloor"));
        assertEquals("dungeon", StructureNames.slotFor("P_TreeDungeon"));
        assertEquals("dungeon", StructureNames.slotFor("RLCraft_GreatSkeleton"));
        assertNull(StructureNames.slotFor("RLCraft_Loot_Great"));
        assertNull(StructureNames.slotFor("Tree_Oak_TheMushroomOak_v3"));
        assertNull(StructureNames.slotFor("RLCraft_End_Decoration_1"));
        assertNull(StructureNames.slotFor("HobbitHole"));
    }

    @Test
    void lycanitesThemeBlockNames() {
        assertEquals(ScanResult.Theme.ABERRANT, StructureScanner.lycanitesTheme("aberrantstonebrick"));
        assertEquals(ScanResult.Theme.ABERRANT, StructureScanner.lycanitesTheme("aberrantcrystal"));
        assertEquals(ScanResult.Theme.DEMONIC, StructureScanner.lycanitesTheme("demonstonetile_stairs"));
        assertEquals(ScanResult.Theme.LUSH, StructureScanner.lycanitesTheme("lushstonepillar"));
        assertNull(StructureScanner.lycanitesTheme("veswax"));
        assertNull(StructureScanner.lycanitesTheme("acid"));
    }

    // ---- classifier ----

    @Test
    void lycanitesDungeons() {
        ScanResult r = new ScanResult();
        r.themes.put(ScanResult.Theme.ABERRANT, 30);
        assertEquals("aberrant", StructureClassifier.classify(r, 0, true).slot);
        r.themes.clear();
        r.themes.put(ScanResult.Theme.LUSH, 30);
        assertEquals("lihzahrd", StructureClassifier.classify(r, 0, true).slot);
        r.themes.clear();
        r.themes.put(ScanResult.Theme.SHADOW, 30);
        assertEquals("dungeon", StructureClassifier.classify(r, 0, true).slot);
    }

    @Test
    void cavesAndDimensionCities() {
        ScanResult crystals = new ScanResult();
        crystals.crystals = 10;
        assertEquals("gem_cave", StructureClassifier.classify(crystals, 0, true).slot);

        ScanResult webs = new ScanResult();
        webs.webs = 15;
        assertEquals("spider_cave", StructureClassifier.classify(webs, 0, true).slot);
        assertNull(StructureClassifier.classify(webs, 0, false), "webs on the surface aren't a spider cave");

        ScanResult nether = new ScanResult();
        nether.netherBricks = 40;
        assertEquals("nether_city", StructureClassifier.classify(nether, SlotResolver.NETHER, true).slot);
        assertNull(StructureClassifier.classify(nether, 0, true), "nether bricks in the overworld are just blocks");

        ScanResult end = new ScanResult();
        end.endCityBlocks = 40;
        assertEquals("end_megacity", StructureClassifier.classify(end, SlotResolver.END, false).slot);
    }

    @Test
    void spiderSpawnersInWebsAreSpiderCaveNotDungeon() {
        ScanResult r = new ScanResult();
        r.spawners = 2;
        r.spiderSpawners = 2;
        r.webs = 6;
        assertEquals("spider_cave", StructureClassifier.classify(r, 0, true).slot);
    }

    @Test
    void dungeons() {
        ScanResult two = new ScanResult();
        two.spawners = 2;
        assertEquals("dungeon", StructureClassifier.classify(two, 0, false).slot);

        ScanResult vanilla = new ScanResult();
        vanilla.spawners = 1;
        vanilla.dungeonBlocks = 10; // mossy cobblestone room
        assertEquals("dungeon", StructureClassifier.classify(vanilla, 0, true).slot);

        ScanResult lone = new ScanResult();
        lone.spawners = 1;
        assertNull(StructureClassifier.classify(lone, 0, true), "a lone spawner with nothing built around it");
    }

    @Test
    void towns() {
        ScanResult r = new ScanResult();
        r.villagers = 3;
        assertEquals(StructureNames.TOWN, StructureClassifier.classify(r, 0, false).slot);
        r.villagers = 1;
        assertNull(StructureClassifier.classify(r, 0, false));
    }

    @Test
    void allStructureSlotsExist() {
        for (String slot : Arrays.asList("dungeon", "aberrant", "lihzahrd", "gem_cave", "spider_cave",
                "nether_city", "end_megacity", "town_day", "town_night")) {
            assertTrue(DefaultSlots.SLOTS.containsKey(slot), slot);
        }
    }

    // ---- tracker ----

    private static StructureClassifier.Match dungeon() {
        ScanResult r = new ScanResult();
        r.spawners = 3;
        return StructureClassifier.classify(r, 0, true);
    }

    @Test
    void needsTwoScansToEnterAndThreeToLeave() {
        StructureTracker t = new StructureTracker();
        t.update(0, 0, 40, 0, NONE, dungeon(), true);
        assertNull(t.current(), "one glimpse isn't enough");
        t.update(0, 0, 40, 0, NONE, dungeon(), true);
        assertEquals("dungeon", t.current());
        // walk out of range (no blocks around either)
        t.update(0, 100, 40, 100, NONE, null, false);
        t.update(0, 100, 40, 100, NONE, null, false);
        assertEquals("dungeon", t.current(), "keeps it briefly");
        t.update(0, 100, 40, 100, NONE, null, false);
        assertNull(t.current());
    }

    @Test
    void remembersClearedDungeon() {
        StructureTracker t = new StructureTracker();
        t.update(0, 0, 40, 0, NONE, dungeon(), true);
        t.update(0, 0, 40, 0, NONE, dungeon(), true);
        // spawners broken: no match, but its blocks are still around and we're inside the area
        for (int i = 0; i < 5; i++) {
            t.update(0, 8, 42, -6, NONE, null, true);
        }
        assertEquals("dungeon", t.current());
        assertTrue(t.currentReason().contains("remembered"));
        // same spot in another dimension doesn't count
        StructureTracker other = new StructureTracker();
        other.update(0, 0, 40, 0, NONE, dungeon(), true);
        other.update(0, 0, 40, 0, NONE, dungeon(), true);
        for (int i = 0; i < 5; i++) {
            other.update(SlotResolver.NETHER, 0, 40, 0, NONE, null, true);
        }
        assertNull(other.current());
    }

    @Test
    void namedStructureBeatsGenericMatch() {
        StructureTracker t = new StructureTracker();
        List<String> names = Collections.singletonList("RLCraft_NetherCity_Church");
        ScanResult r = new ScanResult();
        r.spawners = 2;
        StructureClassifier.Match m = StructureClassifier.classify(r, SlotResolver.NETHER, true);
        t.update(SlotResolver.NETHER, 0, 60, 0, names, m, true);
        t.update(SlotResolver.NETHER, 0, 60, 0, names, m, true);
        assertEquals("nether_city", t.current());
    }

    // ---- resolver priorities ----

    private static GameContext surface() {
        GameContext c = new GameContext();
        c.inWorld = true;
        c.dimension = SlotResolver.OVERWORLD;
        c.y = 70;
        c.day = true;
        return c;
    }

    @Test
    void structureBeatsBiomeAndAltitude() {
        GameContext c = surface();
        c.group = BiomeGroup.SNOW;
        c.floating = true; // e.g. a floating dungeon tower
        c.structureSlot = "dungeon";
        assertEquals("dungeon", SlotResolver.resolve(c));
        c.underground = true;
        c.structureSlot = "gem_cave";
        assertEquals("gem_cave", SlotResolver.resolve(c));
    }

    @Test
    void townDayNight() {
        GameContext c = surface();
        c.structureSlot = StructureNames.TOWN;
        assertEquals("town_day", SlotResolver.resolve(c));
        c.day = false;
        assertEquals("town_night", SlotResolver.resolve(c));
    }

    @Test
    void structureInNetherAndEnd() {
        GameContext c = surface();
        c.dimension = SlotResolver.NETHER;
        c.structureSlot = "nether_city";
        assertEquals("nether_city", SlotResolver.resolve(c));
        c.dimension = SlotResolver.END;
        c.structureSlot = "end_megacity";
        assertEquals("end_megacity", SlotResolver.resolve(c));
    }

    @Test
    void bossAndEventsBeatStructures() {
        GameContext c = surface();
        c.structureSlot = "dungeon";
        c.mobEvent = "halloween";
        assertEquals("invasion_pumpkin", SlotResolver.resolve(c));
        c.bossSlot = "boss_golem";
        assertEquals("boss_golem", SlotResolver.resolve(c));
    }
}
