package com.justinrissler.terramusic.client;

import com.justinrissler.terramusic.Settings;
import com.justinrissler.terramusic.client.structures.StructureNames;

/**
 * Decides which slot should be playing, from a {@link GameContext}. Pure function, so the rules are unit
 * tested.
 *
 * <p>Rules, highest priority first:
 * <ol>
 *   <li>End credits screen: Journey's End</li>
 *   <li>Just joined: title music for a moment, until the world's age is known</li>
 *   <li>Boss (anywhere, underground too)</li>
 *   <li>First time in a brand-new world: The Journey Begins, once</li>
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

    /** A slot and a readable explanation of why it was picked (shown on F3). */
    public static final class Decision {
        public final String slot;
        public final String reason;

        Decision(String slot, String reason) {
            this.slot = slot;
            this.reason = reason;
        }
    }

    public static String resolve(GameContext c) {
        return decide(c).slot;
    }

    public static Decision decide(GameContext c) {
        if (!c.inWorld) {
            return new Decision("menu", "not in a world");
        }
        String forced = forcedSlot;
        if (forced != null) {
            return new Decision(forced, "forced with /terramusic force (\"/terramusic force off\" to stop)");
        }
        if (c.credits) {
            return new Decision("credits", "the End credits are rolling");
        }
        if (c.joining) {
            return new Decision("menu", "just joined: title music until the world's age arrives");
        }
        if (c.bossSlot != null) {
            return new Decision(c.bossSlot, "boss fight: " + c.bossSource);
        }
        if (c.intro) {
            return new Decision("intro", "first time in a brand-new world (plays once)");
        }
        // Events play on the overworld surface, as Terraria's invasions and blood moon do
        if (c.dimension == OVERWORLD && !c.underground) {
            String event = EventMapping.slotFor(c.mobEvent);
            if (event != null) {
                return new Decision(event, "Lycanites mob event \"" + c.mobEvent + "\" (overworld surface)");
            }
            if (c.bloodMoon && !c.day) {
                return new Decision("blood_moon", "blood moon at night (overworld surface)");
            }
        }
        String why = eventsSkipped(c);
        // Structures, special caves and towns (any dimension, above and below ground)
        if (c.structureSlot != null) {
            if (StructureNames.TOWN.equals(c.structureSlot)) {
                return new Decision(c.day ? "town_day" : "town_night",
                        "town (" + c.structureReason + "), " + (c.day ? "day" : "night") + why);
            }
            return new Decision(c.structureSlot, "structure: " + c.structureReason + why);
        }
        if (c.dimension == NETHER) {
            return new Decision("underworld", "in the Nether, no structure around" + why);
        }
        if (c.dimension == END) {
            return new Decision("end", "in the End, no structure around" + why);
        }
        if (c.underground) {
            String ug = String.format("underground (sky light %d, %d blocks overhead, %s)", c.skyLight, c.cover,
                    c.groundDepth == UndergroundDetector.NO_DEPTH ? "ground level unknown"
                            : c.groundDepth + " below the ground around you");
            switch (c.group) {
                case EVIL:
                    return new Decision("evil_ug", ug + " in evil biome " + c.biomeId + why);
                case SNOW:
                    return new Decision("ice_ug", ug + " in snow biome " + c.biomeId + why);
                case DESERT:
                    return new Decision("desert_ug", ug + " in desert biome " + c.biomeId + why);
                case JUNGLE:
                    return new Decision("jungle_ug", ug + " in jungle biome " + c.biomeId + why);
                case MUSHROOM:
                    return new Decision("mushroom", ug + " in mushroom biome " + c.biomeId + why);
                case HALLOW:
                    return new Decision("hallow_ug", ug + " in hallow biome " + c.biomeId + why);
                default:
                    return new Decision("underground", ug + ", biome " + c.biomeId + " has no underground music" + why);
            }
        }
        if (c.floating) {
            return new Decision("aether", String.format("floating island: big air gap under you, ground %d+ blocks"
                    + " below, Y %d >= %d", Settings.floatingMinHeight, (int) c.y, Settings.floatingMinY) + why);
        }
        if (c.y >= Settings.spaceY) {
            return new Decision(c.day ? "space_day" : "space",
                    String.format("Y %d >= %d (space), %s", (int) c.y, (int) Settings.spaceY, c.day ? "day" : "night") + why);
        }
        String biome = " biome " + c.biomeId;
        switch (c.group) {
            case EVIL:
                return new Decision("evil", "evil" + biome + " (biome music beats weather)" + why);
            case EERIE:
                return new Decision("eerie", "eerie" + biome + " (biome music beats weather)" + why);
            case SNOW:
                return new Decision("ice", "snow" + biome + " (biome music beats weather)" + why);
            default:
                break;
        }
        if (c.snowingHere) {
            return new Decision("ice", String.format("snowing here (temperature %.2f < 0.15)", c.temperature) + why);
        }
        switch (c.group) {
            case DESERT:
                return c.worldRaining
                        ? new Decision("sandstorm", "desert" + biome + " while it's raining elsewhere: sandstorm" + why)
                        : new Decision("desert", "desert" + biome + why);
            case JUNGLE:
                return new Decision(c.day ? "jungle" : "jungle_night", "jungle" + biome + ", " + (c.day ? "day" : "night") + why);
            case MUSHROOM:
                return new Decision("mushroom", "mushroom" + biome + why);
            case HALLOW:
                return new Decision("hallow", "hallow" + biome + why);
            case OCEAN:
                return new Decision(c.day ? "ocean" : "ocean_night", "ocean/beach" + biome + ", " + (c.day ? "day" : "night") + why);
            default:
                break;
        }
        String plain = "; biome " + c.biomeId + " has no music of its own";
        if (c.rainingHere) {
            if (c.thundering) {
                return new Decision("storm", "thunderstorm here" + plain + why);
            }
            return c.morning
                    ? new Decision("morning_rain", "raining here in the morning (time 23000-3000)" + plain + why)
                    : new Decision("rain", "raining here" + plain + why);
        }
        if (c.y >= Settings.highWindY) {
            return new Decision("high_wind", String.format("Y %d >= %d (high wind)", (int) c.y, (int) Settings.highWindY) + plain + why);
        }
        return new Decision(c.day ? "day" : "night", (c.day ? "daytime" : "nighttime")
                + " (time " + c.timeOfDay + "), " + c.weatherName() + plain + why);
    }

    /** Notes why an active event or blood moon isn't playing (they only play on the overworld surface). */
    private static String eventsSkipped(GameContext c) {
        boolean surface = c.dimension == OVERWORLD && !c.underground;
        if (c.mobEvent != null) {
            return surface ? "; event \"" + c.mobEvent + "\" has no music set"
                    : "; event \"" + c.mobEvent + "\" only plays on the overworld surface";
        }
        if (c.bloodMoon) {
            return !c.day && !surface ? "; blood moon only plays on the overworld surface" : "";
        }
        return "";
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
