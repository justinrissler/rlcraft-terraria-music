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
    void listsReplaceDefaults() {
        TerraConfig c = parse("{ \"structures\": [ { \"contains\": \"Cathedral\", \"slot\": \"eerie\" } ],"
                + " \"bossBarExcludes\": [ \"Lunar\" ] }");
        ConfigManager.apply(c);
        assertEquals("eerie", StructureNames.slotFor("P_CathedralOfMadness"));
        assertNull(StructureNames.slotFor("P_PlainsCity"), "only the user's rules apply");
        assertTrue(BossTable.BOSS_BAR_EXCLUDES.contains("lunar"));
        assertFalse(BossTable.BOSS_BAR_EXCLUDES.contains("blight"));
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
        assertTrue(new File(m.file().getParentFile(), "terramusic.defaults.json").exists());

        Files.write(m.file().toPath(), "{ \"general\": { \"fadeSeconds\": 4 } }".getBytes(StandardCharsets.UTF_8));
        assertTrue(m.load().isEmpty());
        assertEquals(4f, Settings.fadeSeconds);

        Files.write(m.file().toPath(), "{ \"general\": { \"fadeSeconds\": ".getBytes(StandardCharsets.UTF_8));
        List<String> problems = m.load();
        assertEquals(1, problems.size());
        assertEquals(4f, Settings.fadeSeconds, "a broken file keeps the previous settings");
    }
}
