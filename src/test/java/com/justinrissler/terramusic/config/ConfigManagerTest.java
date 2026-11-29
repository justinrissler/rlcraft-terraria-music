package com.justinrissler.terramusic.config;

import com.justinrissler.terramusic.Settings;
import com.justinrissler.terramusic.client.BossTable;
import com.justinrissler.terramusic.client.EventMapping;
import com.justinrissler.terramusic.client.structures.ScanResult;
import com.justinrissler.terramusic.client.structures.StructureClassifier;
import com.justinrissler.terramusic.client.structures.StructureNames;
import com.justinrissler.terramusic.tracks.DefaultSlots;
import org.apache.logging.log4j.LogManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfigManagerTest {

    @AfterEach
    void restoreDefaults() {
        ConfigManager.apply(TerraConfig.defaults());
    }

    private static TerraConfig parse(String json) {
        return ConfigManager.merge(TerraConfig.defaults(), ConfigManager.GSON.fromJson(json, TerraConfig.class));
    }

    @Test
    void defaultsRoundTripAndAreValid() {
        TerraConfig d = TerraConfig.defaults();
        String json = ConfigManager.GSON.toJson(d);
        assertTrue(json.contains("\"old_one's_army\""), "apostrophes stay readable (no HTML escaping)");
        TerraConfig back = parse(json);
        assertEquals(d.slots, back.slots);
        assertEquals(d.bosses, back.bosses);
        assertEquals(d.mobEvents, back.mobEvents);
        assertEquals(d.structures.size(), back.structures.size());
        assertEquals(DefaultSlots.SLOTS.keySet(), back.slots.keySet());
        assertTrue(ConfigManager.validate(back).isEmpty(), "defaults have no problems: " + ConfigManager.validate(back));
    }

    @Test
    void partialFileMergesOverDefaults() {
        TerraConfig c = parse("{ \"general\": { \"fadeSeconds\": 9 },"
                + " \"slots\": { \"day\": [\"overworld_day\"], \"rain\": [] },"
                + " \"bosses\": { \"iceandfire:firedragon\": \"boss_twins\", \"minecraft:wither\": \"\" } }");
        assertEquals(9f, c.general.fadeSeconds);
        assertEquals(124, c.general.highWindY, "fields not in the file keep their defaults");
        assertEquals(1, c.slots.get("day").size());
        assertTrue(c.slots.containsKey("night"), "other slots still come from the defaults");
        assertFalse(ConfigManager.playableSlots(c).containsKey("rain"), "[] turns a slot off");
        assertEquals("boss_twins", c.bosses.get("iceandfire:firedragon"));
        assertEquals("boss_destroyer", c.bosses.get("defiledlands:the_destroyer"));

        ConfigManager.apply(c);
        assertEquals(9f, Settings.fadeSeconds);
        assertEquals("boss_twins", BossTable.BOSSES.get("iceandfire:firedragon"));
        assertNull(BossTable.BOSSES.get("minecraft:wither"), "\"\" removes a boss");
    }

    @Test
    void structureRulesGoAheadOfTheDefaults() {
        TerraConfig c = parse("{ \"structures\": [ { \"contains\": \"Cathedral\", \"slot\": \"eerie\" },"
                + " { \"contains\": \"WitchTower\", \"slot\": \"\" } ],"
                + " \"bossBarExcludes\": [ \"Lunar\" ] }");
        ConfigManager.apply(c);
        assertEquals("eerie", StructureNames.slotFor("P_CathedralOfMadness"), "the user's rule wins");
        assertEquals(StructureNames.TOWN, StructureNames.slotFor("P_PlainsCity"), "default rules still apply");
        assertEquals("eerie", StructureNames.slotFor("RLCraft_NetherPortal1_Chiom"), "including new ones");
        assertNull(StructureNames.slotFor("WitchTower_2"), "\"\" turns a default rule off");
        assertTrue(BossTable.BOSS_BAR_EXCLUDES.contains("lunar"));
        assertFalse(BossTable.BOSS_BAR_EXCLUDES.contains("blight"), "bossBarExcludes still replaces");
    }

    @Test
    void eventsAndThemes() {
        TerraConfig c = parse("{ \"mobEvents\": { \"halloween\": \"eerie\", \"poopparty\": \"\" },"
                + " \"mobEventFallback\": \"\", \"lycanitesDungeons\": { \"demonic\": \"underworld\", \"shadow\": \"\" } }");
        ConfigManager.apply(c);
        assertEquals("eerie", EventMapping.slotFor("halloween_landspawner"));
        assertNull(EventMapping.slotFor("poopparty"), "\"\" turns an event's music off");
        assertNull(EventMapping.slotFor("brand_new_event"), "empty fallback: unknown events play nothing");
        assertEquals("invasion_frost", EventMapping.slotFor("rudolph"), "untouched events keep defaults");

        ScanResult demonic = new ScanResult();
        demonic.themes.put(ScanResult.Theme.DEMONIC, 30);
        demonic.enclosing.put(ScanResult.Theme.DEMONIC, 8);
        assertEquals("underworld", StructureClassifier.classify(demonic, 0, true).slot);
        ScanResult shadow = new ScanResult();
        shadow.themes.put(ScanResult.Theme.SHADOW, 30);
        shadow.enclosing.put(ScanResult.Theme.SHADOW, 8);
        assertNull(StructureClassifier.classify(shadow, 0, true), "theme turned off");
    }

    @Test
    void validationCatchesTypos() {
        TerraConfig c = parse("{ \"bosses\": { \"x:y\": \"boss_destroyr\" },"
                + " \"biomeGroups\": { \"minecraft:swampland\": \"spooky\" },"
                + " \"lycanitesDungeons\": { \"volcanic\": \"dungeon\" },"
                + " \"structures\": [ { \"contains\": \"Tower\", \"slot\": \"dungeons\" } ] }");
        List<String> problems = ConfigManager.validate(c);
        assertEquals(4, problems.size(), problems.toString());
    }

    @Test
    void loadCreatesFilesAndSurvivesBrokenJson() throws Exception {
        File dir = Files.createTempDirectory("terramusic-config").toFile();
        ConfigManager m = new ConfigManager(dir, LogManager.getLogger("test"));
        assertTrue(m.load().isEmpty());
        assertTrue(m.file().exists());
        String fresh = new String(Files.readAllBytes(m.file().toPath()), StandardCharsets.UTF_8);
        assertFalse(fresh.contains("\"structures\""), "a new file doesn't copy the defaults: " + fresh);
        assertFalse(fresh.contains("\"general\""), fresh);
        assertTrue(new File(m.file().getParentFile(), "terramusic.defaults.json").exists());

        Files.write(m.file().toPath(), "{ \"general\": { \"fadeSeconds\": 4 } }".getBytes(StandardCharsets.UTF_8));
        assertTrue(m.load().isEmpty());
        assertEquals(4f, Settings.fadeSeconds);

        Files.write(m.file().toPath(), "{ \"general\": { \"fadeSeconds\": ".getBytes(StandardCharsets.UTF_8));
        List<String> problems = m.load();
        assertEquals(1, problems.size());
        assertEquals(4f, Settings.fadeSeconds, "a broken file keeps the previous settings");
    }

    /** What 0.6.0-0.6.2 wrote on first launch: every default, before NetherPortal / P_Crater existed. */
    private static TerraConfig oldFullCopy() {
        TerraConfig c = TerraConfig.defaults();
        c.version = 1;
        List<StructureNames.Rule> rules = new ArrayList<>();
        for (StructureNames.Rule r : c.structures) {
            if (!r.contains.equals("NetherPortal") && !r.contains.equals("P_Crater")) {
                rules.add(r);
            }
        }
        c.structures = rules;
        return c;
    }

    @Test
    void oldFullCopyIsSlimmedToTheUsersChanges() throws Exception {
        File dir = Files.createTempDirectory("terramusic-config").toFile();
        ConfigManager m = new ConfigManager(dir, LogManager.getLogger("test"));
        TerraConfig old = oldFullCopy();
        old.general.fadeSeconds = 3f;
        old.bosses.put("minecraft:wither", "boss_twins");
        m.file().getParentFile().mkdirs();
        Files.write(m.file().toPath(), ConfigManager.GSON.toJson(old).getBytes(StandardCharsets.UTF_8));

        assertTrue(m.load().isEmpty());
        assertEquals("eerie", StructureNames.slotFor("RLCraft_NetherPortal1_Chiom"), "new default rules apply");
        assertEquals(3f, Settings.fadeSeconds, "the user's change is kept");
        assertEquals("boss_twins", BossTable.BOSSES.get("minecraft:wither"));

        String now = new String(Files.readAllBytes(m.file().toPath()), StandardCharsets.UTF_8);
        com.google.gson.JsonObject o = new com.google.gson.JsonParser().parse(now).getAsJsonObject();
        assertEquals(2, o.get("version").getAsInt());
        assertNull(o.get("structures"), now);
        assertNull(o.get("slots"), now);
        assertEquals(1, o.getAsJsonObject("general").entrySet().size(), now);
        assertEquals(1, o.getAsJsonObject("bosses").entrySet().size(), now);
        assertTrue(new File(m.file().getParentFile(), "terramusic.json.v1-backup").exists());
        assertFalse(m.changedOnDisk(), "rewriting the file doesn't trigger a reload");
    }

    @Test
    void editedOldListsAreKept() {
        TerraConfig old = oldFullCopy();
        old.structures.remove(0);
        old.bossBarExcludes = new ArrayList<>(old.bossBarExcludes);
        old.bossBarExcludes.add("Lunar");
        com.google.gson.JsonObject slim = ConfigManager.slim(
                ConfigManager.GSON.toJsonTree(old).getAsJsonObject(), TerraConfig.defaults());
        assertEquals(old.structures.size(), slim.getAsJsonArray("structures").size());
        assertTrue(slim.has("bossBarExcludes"));
        assertFalse(slim.has("mobEvents"));
    }
}
