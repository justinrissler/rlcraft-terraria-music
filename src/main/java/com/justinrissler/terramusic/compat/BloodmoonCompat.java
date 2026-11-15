package com.justinrissler.terramusic.compat;

import com.justinrissler.terramusic.TerraMusic;
import net.minecraftforge.fml.common.Loader;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/** Optional Bloodmoon (lumien) hook: reads the client-side "blood moon active" flag the mod syncs to clients. */
public final class BloodmoonCompat {

    private static boolean initialised;
    private static Field instanceField;
    private static Method isActive;

    private static void init() {
        initialised = true;
        if (!Loader.isModLoaded("bloodmoon")) {
            return;
        }
        try {
            Class<?> handler = Class.forName("lumien.bloodmoon.client.ClientBloodmoonHandler");
            instanceField = handler.getField("INSTANCE");
            isActive = handler.getMethod("isBloodmoonActive");
            TerraMusic.LOGGER.info("Bloodmoon found: blood moons will play Eerie");
        } catch (ReflectiveOperationException | LinkageError e) {
            TerraMusic.LOGGER.warn("Bloodmoon found but its client handler couldn't be loaded", e);
            isActive = null;
        }
    }

    public static boolean isBloodMoon() {
        if (!initialised) {
            init();
        }
        if (isActive == null) {
            return false;
        }
        try {
            Object instance = instanceField.get(null);
            return instance != null && (Boolean) isActive.invoke(instance);
        } catch (ReflectiveOperationException | RuntimeException e) {
            TerraMusic.LOGGER.warn("Bloodmoon lookup failed; disabling blood moon music", e);
            isActive = null;
            return false;
        }
    }

    private BloodmoonCompat() {
    }
}
