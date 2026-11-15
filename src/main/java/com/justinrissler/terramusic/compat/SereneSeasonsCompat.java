package com.justinrissler.terramusic.compat;

import com.justinrissler.terramusic.TerraMusic;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.fml.common.Loader;

import java.lang.reflect.Method;

/**
 * Optional Serene Seasons hooks, via reflection so the mod works without it. Uses the same helpers Serene
 * Seasons patches into rain/snow rendering, so "snowing here" matches what's falling on screen in winter.
 */
public final class SereneSeasonsCompat {

    private static boolean initialised;
    private static Method getFloatTemperature; // (World, Biome, BlockPos) -> float
    private static Method shouldRenderRainSnow; // (World, Biome) -> boolean

    private static void init() {
        initialised = true;
        if (!Loader.isModLoaded("sereneseasons")) {
            return;
        }
        try {
            Class<?> helper = Class.forName("sereneseasons.season.SeasonASMHelper");
            getFloatTemperature = helper.getMethod("getFloatTemperature", World.class, Biome.class, BlockPos.class);
            shouldRenderRainSnow = helper.getMethod("shouldRenderRainSnow", World.class, Biome.class);
            TerraMusic.LOGGER.info("Serene Seasons found: using seasonal temperatures for snow detection");
        } catch (ReflectiveOperationException | LinkageError e) {
            TerraMusic.LOGGER.warn("Serene Seasons found but its helpers couldn't be loaded; using vanilla temperatures", e);
            getFloatTemperature = null;
            shouldRenderRainSnow = null;
        }
    }

    /** Temperature at a position, adjusted for the season when Serene Seasons is installed. */
    public static float temperature(World world, Biome biome, BlockPos pos) {
        if (!initialised) {
            init();
        }
        if (getFloatTemperature != null) {
            try {
                return (Float) getFloatTemperature.invoke(null, world, biome, pos);
            } catch (ReflectiveOperationException | RuntimeException e) {
                getFloatTemperature = null;
                TerraMusic.LOGGER.warn("Serene Seasons temperature lookup failed; falling back to vanilla", e);
            }
        }
        return biome.getTemperature(pos);
    }

    /** Whether rain or snow falls in this biome at all (deserts and savannas normally get none). */
    public static boolean hasPrecipitation(World world, Biome biome) {
        if (!initialised) {
            init();
        }
        if (shouldRenderRainSnow != null) {
            try {
                return (Boolean) shouldRenderRainSnow.invoke(null, world, biome);
            } catch (ReflectiveOperationException | RuntimeException e) {
                shouldRenderRainSnow = null;
                TerraMusic.LOGGER.warn("Serene Seasons precipitation lookup failed; falling back to vanilla", e);
            }
        }
        return biome.canRain() || biome.getEnableSnow();
    }

    private SereneSeasonsCompat() {
    }
}
