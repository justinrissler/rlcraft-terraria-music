package com.justinrissler.terramusic.client;

import net.minecraft.client.Minecraft;

/**
 * Decides which slot should be playing right now.
 *
 * <p>Phase 2 version: menu on the title screen, otherwise day or night from the world clock. Phase 3 adds
 * biomes, underground, weather and dimensions; later phases add events, bosses and structures on top.
 */
public final class SlotResolver {

    /** Overrides everything in-world while set (from {@code /terramusic force}). */
    private static volatile String forcedSlot;

    public static String resolve(Minecraft mc) {
        if (mc.world == null || mc.player == null) {
            return "menu";
        }
        String forced = forcedSlot;
        if (forced != null) {
            return forced;
        }
        return isDay(mc.world.getWorldTime()) ? "day" : "night";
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
