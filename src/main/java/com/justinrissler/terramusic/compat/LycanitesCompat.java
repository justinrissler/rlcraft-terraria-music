package com.justinrissler.terramusic.compat;

import com.justinrissler.terramusic.TerraMusic;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.Loader;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;

/**
 * Optional Lycanites Mobs hook: the name of the mob event currently running, as the client knows it.
 * World events (the random ones that hit everyone) come first; otherwise any per-player event, skipping
 * the "boss" channel (altar summons, which boss detection already covers).
 */
public final class LycanitesCompat {

    private static boolean initialised;
    private static Method getForWorld;
    private static Field worldEventPlayer;
    private static Field playerEvents;
    private static Field playerMobEvent;
    private static Field eventName;
    private static Field eventChannel;

    private static void init() {
        initialised = true;
        if (!Loader.isModLoaded("lycanitesmobs")) {
            return;
        }
        try {
            Class<?> extendedWorld = Class.forName("com.lycanitesmobs.ExtendedWorld");
            Class<?> playerClient = Class.forName("com.lycanitesmobs.core.mobevent.MobEventPlayerClient");
            Class<?> mobEvent = Class.forName("com.lycanitesmobs.core.mobevent.MobEvent");
            getForWorld = extendedWorld.getMethod("getForWorld", World.class);
            worldEventPlayer = extendedWorld.getField("clientWorldEventPlayer");
            playerEvents = extendedWorld.getField("clientMobEventPlayers");
            playerMobEvent = playerClient.getField("mobEvent");
            eventName = mobEvent.getField("name");
            eventChannel = mobEvent.getField("channel");
            TerraMusic.LOGGER.info("Lycanites Mobs found: mob events will play invasion music");
        } catch (ReflectiveOperationException | LinkageError e) {
            TerraMusic.LOGGER.warn("Lycanites Mobs found but its event classes couldn't be loaded", e);
            getForWorld = null;
        }
    }

    /** The running event's name (e.g. {@code halloween}), or null. */
    public static String currentEvent(World world) {
        if (!initialised) {
            init();
        }
        if (getForWorld == null || world == null) {
            return null;
        }
        try {
            Object ext = getForWorld.invoke(null, world);
            if (ext == null) {
                return null;
            }
            String name = nameOf(worldEventPlayer.get(ext));
            if (name != null) {
                return name;
            }
            Object players = playerEvents.get(ext);
            if (players instanceof Map) {
                for (Object player : ((Map<?, ?>) players).values()) {
                    Object event = player == null ? null : playerMobEvent.get(player);
                    if (event != null && !"boss".equals(eventChannel.get(event))) {
                        String n = (String) eventName.get(event);
                        if (n != null) {
                            return n;
                        }
                    }
                }
            }
            return null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            TerraMusic.LOGGER.warn("Lycanites event lookup failed; disabling mob event music", e);
            getForWorld = null;
            return null;
        }
    }

    private static String nameOf(Object eventPlayer) throws IllegalAccessException {
        if (eventPlayer == null) {
            return null;
        }
        Object event = playerMobEvent.get(eventPlayer);
        return event == null ? null : (String) eventName.get(event);
    }

    private LycanitesCompat() {
    }
}
