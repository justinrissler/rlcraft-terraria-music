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
        assertEquals("eerie", StructureNames.slotFor("P_SpookyHouse"));
        assertEquals("eerie", StructureNames.slotFor("P_CultIsland"));
        assertEquals("eerie", StructureNames.slotFor("RLCraft_Defiled_Cult_OG"));
        assertEquals("eerie", StructureNames.slotFor("P_WitchDungeon"));
        assertEquals("eerie", StructureNames.slotFor("WitchTower"));
        assertEquals("eerie", StructureNames.slotFor("RLCraft_SwampHut"));
    }

    @Test
    void eerieBiomeOnSurfaceOnly() {
        GameContext c = surface();
        c.group = BiomeGroup.EERIE;
        assertEquals("eerie", SlotResolver.resolve(c));
        c.worldRaining = c.rainingHere = true;
        assertEquals("eerie", SlotResolver.resolve(c), "biome music keeps playing in the rain");
        c.underground = true;
        assertEquals("underground", SlotResolver.resolve(c));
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

    static ScanResult inside(ScanResult.Theme theme) {
        ScanResult r = new ScanResult();
        r.themes.put(theme, 30);
        r.enclosing.put(theme, 8);
        return r;
    }

    @Test
    void lycanitesDungeons() {
        assertEquals("aberrant", StructureClassifier.classify(inside(ScanResult.Theme.ABERRANT), 0, true).slot);
        assertEquals("lihzahrd", StructureClassifier.classify(inside(ScanResult.Theme.LUSH), 0, true).slot);
        assertEquals("eerie", StructureClassifier.classify(inside(ScanResult.Theme.SHADOW), 0, true).slot);
        assertEquals("eerie", StructureClassifier.classify(inside(ScanResult.Theme.ASHEN), 0, true).slot);
        assertEquals("dungeon", StructureClassifier.classify(inside(ScanResult.Theme.DEMONIC), 0, true).slot);
    }

    @Test
    void netherGroundOnTheOverworldSurfaceIsEerie() {
        assertEquals("eerie", StructureNames.slotFor("RLCraft_NetherPortal1_Chiom"));
        assertEquals("eerie", StructureNames.slotFor("RLCraft_NetherPortal2_Felix"));
        assertEquals("eerie", StructureNames.slotFor("P_Crater"));

        ScanResult r = new ScanResult();
        r.netherGround = 30;
        assertEquals("eerie", StructureClassifier.classify(r, 0, false).slot);
        assertNull(StructureClassifier.classify(r, 0, true), "underground netherrack is a dungeon's business");
        assertNull(StructureClassifier.classify(r, -1, false), "it's everywhere in the Nether");
        r.villagers = 3;
        assertEquals(StructureNames.TOWN, StructureClassifier.classify(r, 0, false).slot, "a town's forge isn't eerie");
        ScanResult fireplace = new ScanResult();
        fireplace.netherGround = 2;
        assertNull(StructureClassifier.classify(fireplace, 0, false));
    }

    @Test
    void cavesBesideLycanitesDungeonsDontCount() {
        // Walls seen through the rock, but stone floor and ceiling: not inside
        ScanResult r = new ScanResult();
        r.themes.put(ScanResult.Theme.LUSH, 30);
        r.enclosing.put(ScanResult.Theme.LUSH, 1);
        assertNull(StructureClassifier.classify(r, 0, true));
        // ...and its spawners behind the wall don't make it a dungeon either
        r.spawners = 5;
        assertNull(StructureClassifier.classify(r, 0, true));
        // A themed floor and ceiling around you: inside
        r.enclosing.put(ScanResult.Theme.LUSH, 3);
        assertEquals("lihzahrd", StructureClassifier.classify(r, 0, true).slot);
        // Spawners with no Lycanites dungeon nearby are still a dungeon
        ScanResult plain = new ScanResult();
        plain.spawners = 5;
        assertEquals("dungeon", StructureClassifier.classify(plain, 0, true).slot);
    }

    @Test
    void cavesAndDimensionCities() {
        ScanResult crystals = new ScanResult();
        crystals.crystals = 10;
        assertEquals("gem_cave", StructureClassifier.classify(crystals, 0, true).slot);

        ScanResult nest = new ScanResult();
        nest.cobbedstone = 30;
        assertEquals("spider_cave", StructureClassifier.classify(nest, 0, true).slot);
        assertNull(StructureClassifier.classify(nest, 0, false), "cobbedstone on the surface isn't a spider cave");

        ScanResult aFew = new ScanResult();
        aFew.cobbedstone = 3;
        assertNull(StructureClassifier.classify(aFew, 0, true), "a few blocks (a player's build) aren't a nest");

        ScanResult nether = new ScanResult();
        nether.netherBricks = 40;
        assertEquals("nether_city", StructureClassifier.classify(nether, SlotResolver.NETHER, true).slot);
        assertNull(StructureClassifier.classify(nether, 0, true), "nether bricks in the overworld are just blocks");

        ScanResult end = new ScanResult();
        end.endCityBlocks = 40;
        assertEquals("end_megacity", StructureClassifier.classify(end, SlotResolver.END, false).slot);
    }

    private static ScanResult permafrostCave() {
        ScanResult r = new ScanResult();
        r.permafrost = 190;
        r.enclosingIcy = 9;
        return r;
    }

    @Test
    void permafrostCaves() {
        assertEquals("ice_ug", StructureClassifier.classify(permafrostCave(), 0, true).slot);
        assertNull(StructureClassifier.classify(permafrostCave(), 0, false), "not on the surface above one");

        ScanResult beside = permafrostCave();
        beside.enclosingIcy = 1;
        assertNull(StructureClassifier.classify(beside, 0, true), "permafrost seen through the rock isn't inside");

        ScanResult build = permafrostCave();
        build.permafrost = 10;
        assertNull(StructureClassifier.classify(build, 0, true), "a few blocks (a player's build) aren't a cave");

        ScanResult dungeon = permafrostCave();
        dungeon.spawners = 4;
        assertEquals("dungeon", StructureClassifier.classify(dungeon, 0, true).slot, "dungeons come first");
    }

    @Test
    void permafrostCaveUnderTaigaPlaysUndergroundIce() {
        StructureTracker t = new StructureTracker();
        // Under a town in singleplayer, the cave still wins
        List<String> town = Collections.singletonList("RLCraft_SmallTown");
        StructureClassifier.Match m = StructureClassifier.classify(permafrostCave(), 0, true);
        t.update(0, 0, 30, 0, town, m, false);
        t.update(0, 0, 30, 0, town, m, false);
        GameContext c = surface();
        c.biomeId = "minecraft:taiga";
        c.underground = true;
        assertEquals("underground", SlotResolver.resolve(c));
        c.structureSlot = t.current();
        assertEquals("ice_ug", SlotResolver.resolve(c));
        c.bossSlot = "boss_golem";
        assertEquals("boss_golem", SlotResolver.resolve(c));
    }

    @Test
    void spiderNestWithSpawnersButNoWebs() {
        // the player has cleared the webs; the cobbedstone is still there
        ScanResult r = new ScanResult();
        r.spawners = 2;
        r.spiderSpawners = 2;
        r.cobbedstone = 12;
        assertEquals("spider_cave", StructureClassifier.classify(r, 0, true).slot);
    }

    @Test
    void spiderSpawnersAloneAreNotASpiderCave() {
        // a mineshaft's cave spider spawner, with no nest around it
        ScanResult r = new ScanResult();
        r.spawners = 1;
        r.spiderSpawners = 1;
        assertNull(StructureClassifier.classify(r, 0, true));
    }

    @Test
    void dungeonBeatsSpiderCave() {
        // a spawner dungeon inside a spider nest
        ScanResult r = new ScanResult();
        r.spawners = 4;
        r.spiderSpawners = 1;
        r.cobbedstone = 30;
        assertEquals("dungeon", StructureClassifier.classify(r, 0, true).slot);
    }

    @Test
    void dungeons() {
        ScanResult three = new ScanResult();
        three.spawners = 3;
        assertEquals("dungeon", StructureClassifier.classify(three, 0, false).slot);

        ScanResult builtTwo = new ScanResult();
        builtTwo.spawners = 2;
        builtTwo.dungeonBlocks = 20;
        assertEquals("dungeon", StructureClassifier.classify(builtTwo, 0, true).slot);

        ScanResult vanillaRoom = new ScanResult();
        vanillaRoom.spawners = 1;
        vanillaRoom.dungeonBlocks = 10; // the little mossy cobblestone room with one spawner
        assertNull(StructureClassifier.classify(vanillaRoom, 0, true));

        ScanResult two = new ScanResult();
        two.spawners = 2;
        assertNull(StructureClassifier.classify(two, 0, true), "two spawners alone aren't enough");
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
        for (String slot : Arrays.asList("dungeon", "aberrant", "lihzahrd", "gem_cave", "spider_cave", "ice_ug",
                "nether_city", "end_megacity", "town_day", "town_night", "eerie")) {
            assertTrue(DefaultSlots.SLOTS.containsKey(slot), slot);
        }
    }

    // ---- tracker ----

    private static StructureClassifier.Match dungeon() {
        ScanResult r = new ScanResult();
        r.spawners = 4;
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
        c.y = 140; // e.g. a floating dungeon tower, high enough for High Wind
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

    @Test
    void rememberedZonesSurviveSavingAndLoading() {
        StructureTracker t = new StructureTracker();
        t.update(0, 0, 40, 0, NONE, dungeon(), true);
        assertTrue(t.takeZonesChanged());
        assertTrue(!t.takeZonesChanged(), "reported once");
        List<StructureTracker.SavedZone> saved = t.exportZones();
        assertEquals(1, saved.size());

        StructureTracker later = new StructureTracker(); // rejoined the world
        later.importZones(saved);
        for (int i = 0; i < 3; i++) {
            later.update(0, 8, 42, -6, NONE, null, true);
        }
        assertEquals("dungeon", later.current());
        assertTrue(later.currentReason().contains("remembered"));
    }
}
