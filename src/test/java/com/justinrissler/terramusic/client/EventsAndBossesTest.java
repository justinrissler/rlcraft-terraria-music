package com.justinrissler.terramusic.client;

import com.justinrissler.terramusic.tracks.DefaultSlots;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EventsAndBossesTest {

    private static GameContext surfaceNight() {
        GameContext c = new GameContext();
        c.inWorld = true;
        c.dimension = SlotResolver.OVERWORLD;
        c.y = 70;
        c.day = false;
        return c;
    }

    @Test
    void eventNamesMapToInvasions() {
        assertEquals("invasion_pumpkin", EventMapping.slotFor("halloween"));
        assertEquals("invasion_pumpkin", EventMapping.slotFor("halloween_landspawner"));
        assertEquals("invasion_martian", EventMapping.slotFor("aberrant_assimilation_skyspawner"));
        assertEquals("invasion_pirate", EventMapping.slotFor("seastorm_waterspawner"));
        assertEquals("invasion_frost", EventMapping.slotFor("satanclaws_spawner"));
        assertEquals(EventMapping.FALLBACK, EventMapping.slotFor("some_new_event"));
        assertNull(EventMapping.slotFor(null));
        assertNull(EventMapping.slotFor(""));
    }

    @Test
    void allMappedSlotsExist() {
        for (String slot : EventMapping.EVENTS.values()) {
            assertTrue(DefaultSlots.SLOTS.containsKey(slot), "event slot missing: " + slot);
        }
        for (String slot : BossTable.BOSSES.values()) {
            assertTrue(DefaultSlots.SLOTS.containsKey(slot), "boss slot missing: " + slot);
        }
        assertTrue(DefaultSlots.SLOTS.containsKey("boss"));
        assertTrue(DefaultSlots.SLOTS.containsKey("blood_moon"));
    }

    @Test
    void bloodMoonOnlyAtNight() {
        GameContext c = surfaceNight();
        c.bloodMoon = true;
        assertEquals("blood_moon", SlotResolver.resolve(c));
        // Dawn ends it by the clock, even if the mod hasn't cleared its flag yet (e.g. after sleeping)
        c.day = true;
        assertEquals("day", SlotResolver.resolve(c));
    }

    @Test
    void eventsOnlyOnOverworldSurface() {
        GameContext c = surfaceNight();
        c.mobEvent = "halloween";
        assertEquals("invasion_pumpkin", SlotResolver.resolve(c));
        c.underground = true;
        assertEquals("underground", SlotResolver.resolve(c));
        c.underground = false;
        c.dimension = SlotResolver.NETHER;
        assertEquals("underworld", SlotResolver.resolve(c));
    }

    @Test
    void eventBeatsBloodMoonAndBiome() {
        GameContext c = surfaceNight();
        c.group = BiomeGroup.JUNGLE;
        c.bloodMoon = true;
        c.mobEvent = "rudolph";
        assertEquals("invasion_frost", SlotResolver.resolve(c));
        c.mobEvent = null;
        assertEquals("blood_moon", SlotResolver.resolve(c));
    }

    @Test
    void bossBeatsEverythingEverywhere() {
        GameContext c = surfaceNight();
        c.bloodMoon = true;
        c.mobEvent = "halloween";
        c.bossSlot = "boss_destroyer";
        assertEquals("boss_destroyer", SlotResolver.resolve(c));
        c.underground = true;
        assertEquals("boss_destroyer", SlotResolver.resolve(c));
        c.dimension = SlotResolver.NETHER;
        assertEquals("boss_destroyer", SlotResolver.resolve(c));
    }

    @Test
    void onlyBossLikeMobsBorrowABar() {
        List<String> bars = Arrays.asList("phosphorescent chupacabra");
        assertNull(BossDetector.matchBar("chupacabra", false, bars),
                "an ordinary chupacabra doesn't own the altar chupacabra's bar");
        assertEquals("phosphorescent chupacabra", BossDetector.matchBar("phosphorescent chupacabra", true, bars));
        assertEquals("rahovart (phase 2)", BossDetector.matchBar("rahovart", true, Arrays.asList("rahovart (phase 2)")),
                "a boss's bar can carry extra text");
        assertEquals("some boss", BossDetector.matchBar("some boss", false, Arrays.asList("some boss")),
                "an exact name always matches");
        assertNull(BossDetector.matchBar("", true, bars));
    }

    /** Stands in for a mod's base mob class (Lycanites' BaseCreatureEntity). */
    public static class FakeBaseMob {
        public boolean isBoss() {
            return true;
        }

        public boolean isRareVariant() {
            return false;
        }
    }

    /** Stands in for an optional mod that isn't installed (Albedo). */
    public static class NotInstalled {
    }

    /** A mob with a method that uses the missing mod's class, like Lycanites' demons and Albedo lights. */
    public static class FakeDemon extends FakeBaseMob {
        @Override
        public boolean isBoss() {
            return false;
        }

        public NotInstalled provideLight() {
            return null;
        }

        public boolean isSleeping() {
            return true;
        }
    }

    /** Loads {@link FakeDemon} itself and can't find {@link NotInstalled}, as in RLCraft without Albedo. */
    private static final class MissingModLoader extends ClassLoader {
        MissingModLoader() {
            super(EventsAndBossesTest.class.getClassLoader());
        }

        @Override
        protected synchronized Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (name.equals(NotInstalled.class.getName())) {
                throw new ClassNotFoundException(name);
            }
            if (!name.equals(FakeDemon.class.getName())) {
                return super.loadClass(name, resolve);
            }
            Class<?> c = findLoadedClass(name);
            if (c == null) {
                byte[] bytes = bytesOf(name.replace('.', '/') + ".class");
                c = defineClass(name, bytes, 0, bytes.length);
            }
            return c;
        }

        private byte[] bytesOf(String path) throws ClassNotFoundException {
            InputStream in = getParent().getResourceAsStream(path);
            if (in == null) {
                throw new ClassNotFoundException(path);
            }
            try (InputStream closing = in) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buffer = new byte[4096];
                for (int n; (n = closing.read(buffer)) > 0; ) {
                    out.write(buffer, 0, n);
                }
                return out.toByteArray();
            } catch (IOException e) {
                throw new ClassNotFoundException(path, e);
            }
        }
    }

    @Test
    void mobsThatUseAMissingModDontCrashBossDetection() throws Exception {
        Class<?> demon = new MissingModLoader().loadClass(FakeDemon.class.getName());
        assertThrows(NoClassDefFoundError.class, () -> demon.getMethod("isBoss"),
                "Java can't list the methods of this class: the crash from 2026-12-13");

        Method isBoss = BossDetector.find(demon, "isBoss");
        assertNotNull(isBoss, "found on the superclass, which can be read");
        assertEquals(false, isBoss.invoke(demon.getConstructor().newInstance()), "the mob's own override still runs");
        assertNotNull(BossDetector.find(demon, "isRareVariant"));
        assertNull(BossDetector.find(demon, "isSleeping"), "declared only on the class that can't be read");
        assertNull(BossDetector.find(demon, "isModelDead"), "not there at all");
        assertNotNull(BossDetector.find(FakeBaseMob.class, "isBoss"), "ordinary classes work as before");
    }
}
