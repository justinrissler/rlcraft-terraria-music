package com.justinrissler.terramusic.client;

import com.justinrissler.terramusic.Settings;
import com.justinrissler.terramusic.TerraMusic;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.BossInfoClient;
import net.minecraft.client.gui.GuiBossOverlay;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.passive.EntityTameable;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ResourceLocation;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;

/**
 * Finds the boss that should be playing music, if any.
 *
 * <ol>
 *   <li>The closest mapped boss mob within range ({@link BossTable}). Tamed mobs and dead bodies never
 *   count. Dragons only count while awake and fighting: you swung at it recently, it's taking damage
 *   close to you, or it's breathing fire while it can see you. Once engaged it stays engaged for a while,
 *   so music doesn't drop out mid-fight when it flies off for a moment.</li>
 *   <li>Otherwise, any vanilla-style boss bar on screen (Lycanites bosses and rares, Wither, Ender Dragon,
 *   other mods' bosses) plays the Boss 1 fallback, unless its name matches an exclude.</li>
 * </ol>
 */
public final class BossDetector {

    /** How long a dragon stays "engaged" after the last fighting sign, in ticks. */
    private static final int ENGAGED_TICKS = 20 * 20;
    /** How recently you must have hit a dragon for that to count, in ticks. */
    private static final int RECENT_HIT_TICKS = 20 * 30;

    public static final class Result {
        public final String slot;
        public final String source;

        Result(String slot, String source) {
            this.slot = slot;
            this.source = source;
        }
    }

    private final Map<Integer, Long> engagedUntil = new HashMap<>();
    private int lastAttackedId = -1;
    private long lastAttackTime;
    private final Map<Class<?>, Method[]> dragonMethods = new HashMap<>();
    private Field bossInfoMap;
    private boolean bossInfoMapFailed;

    public Result detect(Minecraft mc) {
        EntityPlayer player = mc.player;
        if (mc.world == null || player == null) {
            engagedUntil.clear();
            return null;
        }
        long now = mc.world.getTotalWorldTime();
        engagedUntil.values().removeIf(until -> until < now);

        double range2 = Settings.bossRange * Settings.bossRange;
        Entity best = null;
        String bestSlot = null;
        double bestDist = Double.MAX_VALUE;
        for (Entity e : mc.world.loadedEntityList) {
            if (!(e instanceof EntityLivingBase) || e == player || !e.isEntityAlive()) {
                continue;
            }
            ResourceLocation key = EntityList.getKey(e);
            if (key == null) {
                continue;
            }
            String id = key.toString();
            String slot = BossTable.BOSSES.get(id);
            if (slot == null) {
                continue;
            }
            double d2 = e.getDistanceSq(player);
            if (d2 > range2 || d2 >= bestDist) {
                continue;
            }
            if (e instanceof EntityTameable && ((EntityTameable) e).isTamed()) {
                continue;
            }
            if (isDeadBody(e)) {
                continue;
            }
            if (BossTable.NEEDS_ENGAGEMENT.contains(id) && !isEngaged(e, player, d2, now)) {
                continue;
            }
            best = e;
            bestSlot = slot;
            bestDist = d2;
        }
        if (best != null) {
            return new Result(bestSlot, EntityList.getKey(best) + String.format(" %.0fm", Math.sqrt(bestDist)));
        }

        if (Settings.bossBarFallback) {
            String bar = visibleBossBar(mc);
            if (bar != null) {
                return new Result("boss", "boss bar \"" + bar + "\"");
            }
        }
        return null;
    }

    /**
     * Records that the player swung at an entity. Fed from Forge's AttackEntityEvent, which fires on the
     * client; vanilla's "last attacked entity" is only set where damage is applied (the server).
     */
    public void onPlayerAttack(Entity target, long worldTime) {
        lastAttackedId = target.getEntityId();
        lastAttackTime = worldTime;
    }

    private boolean isEngaged(Entity dragon, EntityPlayer player, double dist2, long now) {
        Method[] m = dragonMethods(dragon.getClass());
        if (call(m[0], dragon)) { // sleeping
            engagedUntil.remove(dragon.getEntityId());
            return false;
        }
        // You swung at it recently
        boolean hitRecently = lastAttackedId == dragon.getEntityId() && now - lastAttackTime < RECENT_HIT_TICKS;
        // It's taking damage close to you (your arrows, your wolves, ...)
        boolean hurtNearby = dist2 < 32 * 32 && ((EntityLivingBase) dragon).hurtTime > 0;
        // It's breathing fire while it can see you
        boolean breathingAtYou = dist2 < 48 * 48 && call(m[1], dragon) && player.canEntityBeSeen(dragon);
        if (hitRecently || hurtNearby || breathingAtYou) {
            engagedUntil.put(dragon.getEntityId(), now + ENGAGED_TICKS);
            return true;
        }
        Long until = engagedUntil.get(dragon.getEntityId());
        return until != null && until >= now;
    }

    /** Ice and Fire leaves dragon bodies around as entities after they die. */
    private boolean isDeadBody(Entity e) {
        Method[] m = dragonMethods(e.getClass());
        return call(m[2], e);
    }

    /** {isSleeping, isBreathingFire, isModelDead}, each null if the class doesn't have it. */
    private Method[] dragonMethods(Class<?> cls) {
        return dragonMethods.computeIfAbsent(cls, c -> new Method[]{
                find(c, "isSleeping"), find(c, "isBreathingFire"), find(c, "isModelDead")});
    }

    private static Method find(Class<?> c, String name) {
        try {
            Method m = c.getMethod(name);
            return m.getReturnType() == boolean.class ? m : null;
        } catch (NoSuchMethodException e) {
            return null;
        }
    }

    private static boolean call(Method m, Entity e) {
        if (m == null) {
            return false;
        }
        try {
            return (Boolean) m.invoke(e);
        } catch (ReflectiveOperationException | RuntimeException ex) {
            return false;
        }
    }

    /** Name of the first boss bar on screen that isn't excluded, or null. */
    private String visibleBossBar(Minecraft mc) {
        Map<?, ?> bars = bossBars(mc);
        if (bars == null || bars.isEmpty()) {
            return null;
        }
        Iterator<?> it = bars.values().iterator();
        while (it.hasNext()) {
            Object o = it.next();
            if (!(o instanceof BossInfoClient)) {
                continue;
            }
            String name = ((BossInfoClient) o).getName().getUnformattedText();
            String lower = name.toLowerCase(Locale.ROOT);
            boolean excluded = false;
            for (String ex : BossTable.BOSS_BAR_EXCLUDES) {
                if (lower.contains(ex)) {
                    excluded = true;
                    break;
                }
            }
            if (!excluded) {
                return name;
            }
        }
        return null;
    }

    /** The boss overlay's private bar map, found by type so it works with any mappings. */
    private Map<?, ?> bossBars(Minecraft mc) {
        if (bossInfoMapFailed || mc.ingameGUI == null) {
            return null;
        }
        GuiBossOverlay overlay = mc.ingameGUI.getBossOverlay();
        try {
            if (bossInfoMap == null) {
                for (Field f : GuiBossOverlay.class.getDeclaredFields()) {
                    if (Map.class.isAssignableFrom(f.getType())) {
                        f.setAccessible(true);
                        bossInfoMap = f;
                        break;
                    }
                }
                if (bossInfoMap == null) {
                    throw new NoSuchFieldException("no Map field in GuiBossOverlay");
                }
            }
            return (Map<?, ?>) bossInfoMap.get(overlay);
        } catch (ReflectiveOperationException | RuntimeException e) {
            bossInfoMapFailed = true;
            TerraMusic.LOGGER.warn("Couldn't read boss bars; boss bar fallback disabled", e);
            return null;
        }
    }
}
