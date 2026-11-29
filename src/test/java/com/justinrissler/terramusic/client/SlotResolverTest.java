package com.justinrissler.terramusic.client;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SlotResolverTest {

    @AfterEach
    void clearForced() {
        SlotResolver.setForcedSlot(null);
    }

    private static GameContext surface(BiomeGroup group, boolean day) {
        GameContext c = new GameContext();
        c.inWorld = true;
        c.dimension = 0;
        c.group = group;
        c.y = 70;
        c.day = day;
        return c;
    }

    @Test
    void dayAndNightBoundaries() {
        assertTrue(SlotResolver.isDay(0));
        assertTrue(SlotResolver.isDay(6000));
        assertTrue(SlotResolver.isDay(12499));
        assertFalse(SlotResolver.isDay(12500));
        assertFalse(SlotResolver.isDay(18000));
        assertFalse(SlotResolver.isDay(23499));
        assertTrue(SlotResolver.isDay(23500));
    }

    @Test
    void usesTimeOfDayNotTotalTime() {
        // World time keeps counting across days (and jumps when sleeping)
        assertTrue(SlotResolver.isDay(24000L * 57 + 1000));
        assertFalse(SlotResolver.isDay(24000L * 57 + 14000));
    }

    @Test
    void menuAndForced() {
        assertEquals("menu", SlotResolver.resolve(GameContext.menu()));
        SlotResolver.setForcedSlot("dungeon");
        assertEquals("dungeon", SlotResolver.resolve(surface(BiomeGroup.DEFAULT, true)));
        assertEquals("menu", SlotResolver.resolve(GameContext.menu()), "forcing doesn't apply on the menu");
    }

    @Test
    void defaultDayNight() {
        assertEquals("day", SlotResolver.resolve(surface(BiomeGroup.DEFAULT, true)));
        assertEquals("night", SlotResolver.resolve(surface(BiomeGroup.DEFAULT, false)));
    }

    @Test
    void dimensions() {
        GameContext c = surface(BiomeGroup.DEFAULT, true);
        c.dimension = SlotResolver.NETHER;
        assertEquals("underworld", SlotResolver.resolve(c));
        c.dimension = SlotResolver.END;
        assertEquals("end", SlotResolver.resolve(c));
    }

    @Test
    void undergroundVariants() {
        GameContext c = surface(BiomeGroup.DEFAULT, true);
        c.underground = true;
        assertEquals("underground", SlotResolver.resolve(c));
        c.group = BiomeGroup.EVIL;
        assertEquals("evil_ug", SlotResolver.resolve(c));
        c.group = BiomeGroup.SNOW;
        assertEquals("ice_ug", SlotResolver.resolve(c));
        c.group = BiomeGroup.DESERT;
        assertEquals("desert_ug", SlotResolver.resolve(c));
        c.group = BiomeGroup.JUNGLE;
        assertEquals("jungle_ug", SlotResolver.resolve(c));
        c.group = BiomeGroup.OCEAN;
        assertEquals("underground", SlotResolver.resolve(c));
    }

    @Test
    void undergroundIgnoresWeatherAndTime() {
        GameContext c = surface(BiomeGroup.DEFAULT, false);
        c.underground = true;
        c.worldRaining = c.rainingHere = c.thundering = true;
        assertEquals("underground", SlotResolver.resolve(c));
    }

    @Test
    void surfaceBiomes() {
        assertEquals("evil", SlotResolver.resolve(surface(BiomeGroup.EVIL, false)));
        assertEquals("ice", SlotResolver.resolve(surface(BiomeGroup.SNOW, true)));
        assertEquals("desert", SlotResolver.resolve(surface(BiomeGroup.DESERT, true)));
        assertEquals("jungle", SlotResolver.resolve(surface(BiomeGroup.JUNGLE, true)));
        assertEquals("jungle_night", SlotResolver.resolve(surface(BiomeGroup.JUNGLE, false)));
        assertEquals("ocean", SlotResolver.resolve(surface(BiomeGroup.OCEAN, true)));
        assertEquals("ocean_night", SlotResolver.resolve(surface(BiomeGroup.OCEAN, false)));
        assertEquals("mushroom", SlotResolver.resolve(surface(BiomeGroup.MUSHROOM, true)));
    }

    @Test
    void rainOnlyReplacesPlainDayNight() {
        GameContext c = surface(BiomeGroup.DEFAULT, true);
        c.worldRaining = c.rainingHere = true;
        assertEquals("rain", SlotResolver.resolve(c));
        c.morning = true;
        assertEquals("morning_rain", SlotResolver.resolve(c));
        c.thundering = true;
        assertEquals("storm", SlotResolver.resolve(c));

        GameContext jungle = surface(BiomeGroup.JUNGLE, true);
        jungle.worldRaining = jungle.rainingHere = true;
        assertEquals("jungle", SlotResolver.resolve(jungle));
    }

    @Test
    void snowingAnywherePlaysIce() {
        GameContext c = surface(BiomeGroup.DEFAULT, true);
        c.worldRaining = c.snowingHere = true;
        assertEquals("ice", SlotResolver.resolve(c));
        // winter without snow falling: normal day music
        c.worldRaining = c.snowingHere = false;
        assertEquals("day", SlotResolver.resolve(c));
    }

    @Test
    void desertRainIsSandstorm() {
        GameContext c = surface(BiomeGroup.DESERT, true);
        c.worldRaining = true; // no rain actually falls in deserts
        assertEquals("sandstorm", SlotResolver.resolve(c));
    }

    @Test
    void evilBiomeBeatsSnowfall() {
        GameContext c = surface(BiomeGroup.EVIL, true);
        c.worldRaining = c.snowingHere = true;
        assertEquals("evil", SlotResolver.resolve(c));
    }

    @Test
    void altitude() {
        GameContext c = surface(BiomeGroup.DEFAULT, true);
        c.y = 120;
        assertEquals("day", SlotResolver.resolve(c));
        c.y = 126; // just under the clouds
        assertEquals("high_wind", SlotResolver.resolve(c));
        c.y = 200;
        assertEquals("space_day", SlotResolver.resolve(c));
        c.day = false;
        assertEquals("space", SlotResolver.resolve(c));
        // rain on a peak plays rain, not wind
        c.day = true;
        c.y = 130;
        c.worldRaining = c.rainingHere = true;
        assertEquals("rain", SlotResolver.resolve(c));
    }

    @Test
    void floatingIslandPlaysAetherAtAnyHeight() {
        GameContext c = surface(BiomeGroup.DEFAULT, true);
        c.floating = true;
        c.y = 140;
        assertEquals("aether", SlotResolver.resolve(c));
        c.y = 220;
        assertEquals("aether", SlotResolver.resolve(c), "an island in space is still an island");
    }

    @Test
    void decisionsExplainThemselves() {
        GameContext c = surface(BiomeGroup.DEFAULT, true);
        c.biomeId = "minecraft:plains";
        SlotResolver.Decision d = SlotResolver.decide(c);
        assertEquals("day", d.slot);
        assertTrue(d.reason.contains("daytime") && d.reason.contains("minecraft:plains"), d.reason);

        c.underground = true;
        c.mobEvent = "rudolph";
        d = SlotResolver.decide(c);
        assertEquals("underground", d.slot);
        assertTrue(d.reason.contains("only plays on the overworld surface"), d.reason);

        c.structureSlot = "lihzahrd";
        c.structureReason = "inside a Lycanites lush dungeon";
        d = SlotResolver.decide(c);
        assertEquals("lihzahrd", d.slot);
        assertTrue(d.reason.startsWith("structure: inside a Lycanites lush dungeon"), d.reason);
    }

    @Test
    void hallowBiome() {
        assertEquals("hallow", SlotResolver.resolve(surface(BiomeGroup.HALLOW, true)));
        assertEquals("hallow", SlotResolver.resolve(surface(BiomeGroup.HALLOW, false)));
        GameContext ug = surface(BiomeGroup.HALLOW, true);
        ug.underground = true;
        assertEquals("hallow_ug", SlotResolver.resolve(ug));
        GameContext rain = surface(BiomeGroup.HALLOW, true);
        rain.rainingHere = true;
        assertEquals("hallow", SlotResolver.resolve(rain), "biome music beats rain");
    }

    @Test
    void creditsJoiningAndIntro() {
        GameContext c = surface(BiomeGroup.DEFAULT, true);
        c.joining = true;
        assertEquals("menu", SlotResolver.resolve(c), "title music holds while joining");
        c.joining = false;
        c.intro = true;
        assertEquals("intro", SlotResolver.resolve(c));
        c.bloodMoon = true;
        c.day = false;
        assertEquals("intro", SlotResolver.resolve(c), "the intro beats events");
        c.bossSlot = "boss_golem";
        assertEquals("boss_golem", SlotResolver.resolve(c), "a boss beats the intro");
        c.credits = true;
        assertEquals("credits", SlotResolver.resolve(c), "the credits beat everything");
    }

    @Test
    void introPlaysOnceInANewWorld() {
        Intro intro = new Intro();
        intro.joined(0);
        assertTrue(intro.deciding(500));
        assertFalse(intro.readyToDecide(500));
        assertTrue(intro.readyToDecide(2500));
        assertTrue(intro.decide(2500, 100, false), "a 5-second-old world gets the intro");
        assertTrue(intro.playing());
        long fade = 6 * 44100;
        intro.progress(3000, true, false, 0, -1, fade);
        assertTrue(intro.playing(), "waits for its voice to start");
        intro.progress(3500, true, true, 44100, 100 * 44100, fade);
        intro.progress(60000, true, true, 50 * 44100, 100 * 44100, fade);
        assertTrue(intro.playing());
        intro.progress(95000, true, true, 95 * 44100, 100 * 44100, fade);
        assertFalse(intro.playing(), "ends a crossfade before the track does");

        Intro old = new Intro();
        old.joined(0);
        assertFalse(old.decide(2500, 50000, false), "an old world gets no intro");
        Intro again = new Intro();
        again.joined(0);
        assertFalse(again.decide(2500, 100, true), "only once per world");
    }

    @Test
    void introEndsWhenInterruptedOrMissing() {
        long fade = 6 * 44100;
        Intro boss = new Intro();
        boss.joined(0);
        boss.decide(2000, 0, false);
        boss.progress(3000, true, true, 44100, 100 * 44100, fade);
        boss.progress(3500, true, false, 0, -1, fade);
        assertFalse(boss.playing(), "a boss took over: the intro doesn't come back");

        Intro missing = new Intro();
        missing.joined(0);
        missing.decide(2000, 0, false);
        missing.progress(2500, false, false, 0, -1, fade);
        assertFalse(missing.playing(), "no intro track: skip it");

        Intro unknownLength = new Intro();
        unknownLength.joined(0);
        unknownLength.decide(2000, 0, false);
        unknownLength.progress(3000, true, true, 80 * 44100, -1, fade);
        unknownLength.progress(3500, true, true, 44100, -1, fade);
        assertFalse(unknownLength.playing(), "started over: it ended");
    }
}
