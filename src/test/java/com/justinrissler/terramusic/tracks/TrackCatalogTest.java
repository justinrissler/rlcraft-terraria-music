package com.justinrissler.terramusic.tracks;

import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TrackCatalogTest {

    @Test
    void keyStripsAlbumPrefixNumberAndExtension() {
        assertEquals("overworld_day", TrackCatalog.keyOf("scott_lloyd_shelly_-_terraria_soundtrack_-_01_overworld_day.ogg"));
        assertEquals("alternate_day", TrackCatalog.keyOf("scott_lloyd_shelly_-_terraria_soundtrack_volume_2_-_04_alternate_day.ogg"));
        assertEquals("underground", TrackCatalog.keyOf("scott_lloyd_shelly_-_terraria_soundtrack_-_05_underground.ogg"));
    }

    @Test
    void keyKeepsDashesInsideTitleAndStraightensApostrophes() {
        assertEquals("journey's_end_-_credits",
                TrackCatalog.keyOf("scott_lloyd_shelly_-_terraria_soundtrack_volume_4_-_23_journey's_end_-_credits.ogg"));
        assertEquals("old_one's_army",
                TrackCatalog.keyOf("scott_lloyd_shelly_-_terraria_soundtrack_volume_4_-_10_old_one’s_army.ogg"));
    }

    @Test
    void keyFallsBackToPlainFileName() {
        assertEquals("my_song", TrackCatalog.keyOf("My_Song.OGG"));
    }

    /** Every key used by the default slot table exists in the RLCraft instance's track list, and keys are unique. */
    @Test
    void defaultSlotsMatchInstanceTracks() throws IOException {
        List<String> files;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(
                TrackCatalogTest.class.getResourceAsStream("/track-files.txt"), StandardCharsets.UTF_8))) {
            files = r.lines().filter(l -> !l.trim().isEmpty()).collect(Collectors.toList());
        }
        Set<String> keys = new HashSet<>();
        for (String f : files) {
            assertTrue(keys.add(TrackCatalog.keyOf(f)), "duplicate key for " + f);
        }
        for (Map.Entry<String, List<String>> slot : DefaultSlots.SLOTS.entrySet()) {
            for (String key : slot.getValue()) {
                assertTrue(keys.contains(key), "slot " + slot.getKey() + " uses unknown key " + key);
            }
        }
    }
}
