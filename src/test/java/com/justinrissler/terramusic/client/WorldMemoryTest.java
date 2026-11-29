package com.justinrissler.terramusic.client;

import com.justinrissler.terramusic.client.structures.StructureTracker;
import org.apache.logging.log4j.LogManager;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorldMemoryTest {

    private static WorldMemory memory() throws Exception {
        return new WorldMemory(Files.createTempDirectory("terramusic-worlds").toFile(), LogManager.getLogger("test"));
    }

    private static StructureTracker.SavedZone zone(int x) {
        StructureTracker.SavedZone z = new StructureTracker.SavedZone();
        z.x = x;
        z.y = 40;
        z.slot = "dungeon";
        z.reason = "3 spawners";
        return z;
    }

    @Test
    void savesAndLoadsPerWorld() throws Exception {
        WorldMemory m = memory();
        WorldMemory.Data d = m.load("sp_New World", 100);
        assertFalse(d.introPlayed);
        assertTrue(d.zones.isEmpty());
        d.introPlayed = true;
        d.worldTime = 5000;
        d.zones.add(zone(10));
        m.save(d);

        WorldMemory.Data back = m.load("sp_New World", 9000);
        assertTrue(back.introPlayed);
        assertEquals(1, back.zones.size());
        assertEquals(10, back.zones.get(0).x);
        assertFalse(m.load("mp_play.example.com:25565", 9000).introPlayed, "other worlds are separate");
    }

    @Test
    void aRecreatedWorldStartsFresh() throws Exception {
        WorldMemory m = memory();
        WorldMemory.Data d = m.load("sp_World", 0);
        d.introPlayed = true;
        d.worldTime = 500000;
        d.zones.add(zone(1));
        m.save(d);
        WorldMemory.Data fresh = m.load("sp_World", 200);
        assertFalse(fresh.introPlayed, "deleted and recreated under the same name");
        assertTrue(fresh.zones.isEmpty());
        assertTrue(m.load("sp_World", 498000).introPlayed, "a little lag between saves is fine");
    }

    @Test
    void brokenFilesAndOddNames() throws Exception {
        WorldMemory m = memory();
        File f = m.file("mp_My Server:25565");
        assertEquals("mp_my_server_25565.json", f.getName());
        f.getParentFile().mkdirs();
        Files.write(f.toPath(), "{ not json".getBytes(StandardCharsets.UTF_8));
        WorldMemory.Data d = m.load("mp_My Server:25565", 100);
        assertFalse(d.introPlayed, "a broken file starts fresh");
    }
}
