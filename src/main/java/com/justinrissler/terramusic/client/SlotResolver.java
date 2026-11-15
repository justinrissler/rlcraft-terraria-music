package com.justinrissler.terramusic.client;

import com.justinrissler.terramusic.Settings;
import com.justinrissler.terramusic.client.structures.StructureNames;

/**
 * Decides which slot should be playing, from a {@link GameContext}. Pure function, so the rules are unit
 * tested.
 *
 * <p>Rules, highest priority first:
 * <ol>
 *   <li>Boss (anywhere, underground too)</li>
 *   <li>Overworld surface only: Lycanites mob event → invasion music; blood moon at night → Eerie.
 *   The blood moon also needs it to be night by the clock, so dawn ends it even if you sleep through.</li>
 *   <li>Structures, special caves and towns (any dimension): Nether City, End MegaCity, Lycanites dungeons,
 *   dungeons, crystal and spider caves, Town Day / Town Night</li>
 *   <li>Nether → underworld; End → end</li>
 *   <li>Underground → the biome's underground version, else plain underground</li>
 *   <li>Surface: floating island → Aether; space height → Space Day / Space; then biome music (evil, snow/snowing, desert/sandstorm, jungle, mushroom, ocean)
 *   → weather (storm, rain / morning rain) → high wind → day / night</li>
 * </ol>
 * As in Terraria, weather only replaces the plain day/night music; biomes with their own music keep it.
 */
public final class SlotResolver {

    public static final int OVERWORLD = 0;
    public static final int NETHER = -1;
    public static final int END = 1;

    /** Overrides everything in-world while set (from {@code /terramusic force}). */
    private static volatile String forcedSlot;

    public static String resolve(GameContext c) {
        if (!c.inWorld) {
            return "menu";
        }
        String forced = forcedSlot;
        if (forced != null) {
            return forced;
        }
        if (c.bossSlot != null) {
            return c.bossSlot;
        }
        // Events play on the overworld surface, as Terraria's invasions and blood moon do
        if (c.dimension == OVERWORLD && !c.underground) {
            String event = EventMapping.slotFor(c.mobEvent);
            if (event != null) {
                return event;
            }
            if (c.bloodMoon && !c.day) {
                return "blood_moon";
            }
        }
        // Structures, special caves and towns (any dimension, above and below ground)
        if (c.structureSlot != null) {
            if (StructureNames.TOWN.equals(c.structureSlot)) {
                return c.day ? "town_day" : "town_night";
            }
            return c.structureSlot;
        }
        if (c.dimension == NETHER) {
            return "underworld";
        }
        if (c.dimension == END) {
            return "end";
        }
        if (c.underground) {
            switch (c.group) {
                case EVIL:
                    return "evil_ug";
                case SNOW:
                    return "ice_ug";
                case DESERT:
                    return "desert_ug";
                case JUNGLE:
                    return "jungle_ug";
                case MUSHROOM:
                    return "mushroom";
                default:
                    return "underground";
            }
        }
        if (c.floating) {
            return "aether";
        }
        if (c.y >= Settings.spaceY) {
            return c.day ? "space_day" : "space";
        }
        switch (c.group) {
            case EVIL:
                return "evil";
            case EERIE:
                return "eerie";
            case SNOW:
                return "ice";
            default:
                break;
        }
        if (c.snowingHere) {
            return "ice";
        }
        switch (c.group) {
            case DESERT:
                return c.worldRaining ? "sandstorm" : "desert";
            case JUNGLE:
                return c.day ? "jungle" : "jungle_night";
            case MUSHROOM:
                return "mushroom";
            case OCEAN:
                return c.day ? "ocean" : "ocean_night";
            default:
                break;
        }
        if (c.rainingHere) {
            if (c.thundering) {
                return "storm";
            }
            return c.morning ? "morning_rain" : "rain";
        }
        if (c.y >= Settings.highWindY) {
            return "high_wind";
        }
        return c.day ? "day" : "night";
    }

    /**
     * Day runs from just before sunrise (23500) to just after sunset (12500). Recalculated from the clock
     * every time, so sleeping or /time set switches straight to the right music.
     */
    public static boolean isDay(long worldTime) {
        long t = Math.floorMod(worldTime, 24000L);
        return t < 12500L || t >= 23500L;
    }

    public static String getForcedSlot() {
        return forcedSlot;
    }

    public static void setForcedSlot(String slot) {
        forcedSlot = slot;
    }

    private SlotResolver() {
    }
}
