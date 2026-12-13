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
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Finds the boss that should be playing music, if any. A boss only counts while you're fighting it or
 * about to:
 *
 * <ul>
 *   <li>you swung at it in the last 30 s, or</li>
 *   <li>it's taking damage close to you (your arrows, pets, ...), or</li>
 *   <li>you've reached it: within {@link Settings#bossEngageRange} blocks across and
 *   {@link Settings#bossEngageHeight} up/down (so a golem several floors up doesn't count), with line of
 *   sight, or</li>
 *   <li>(dragons) it's breathing fire while it can see you.</li>
 * </ul>
 *
 * <p>Once fighting, it carries on while the boss can still see you within {@link Settings#bossFightRange}
 * (ranged fights, backing off to heal, a dragon circling), and ends {@link #STICKY_TICKS} after it loses
 * sight of you, or once you're past {@link Settings#bossKeepRange}. Sleeping dragons, tamed mobs and Ice
 * and Fire's dead dragon bodies never count.
 *
 * <p>Mobs that aren't in the table but have a vanilla-style boss bar (Lycanites rares, other mods'
 * bosses) play the Boss 1 fallback under the same fight rules. The mob is matched to its bar by name, so a
 * bar alone, with the mob far away or not fighting you, doesn't trigger anything. Only a mob that could
 * own a bar is matched (see {@link #matchBar}): an ordinary Chupacabra never borrows the bar of a
 * Phosphorescent (altar or rare) Chupacabra nearby.
 */
public final class BossDetector {

    /** How long a fight lasts after the last sign of it, in ticks. */
    private static final int STICKY_TICKS = 30 * 20;
    /** How recently you must have swung at a boss for that to count, in ticks. */
    private static final int RECENT_HIT_TICKS = 30 * 20;

    public static final class Result {
        public final String slot;
        public final String source;

        Result(String slot, String source) {
            this.slot = slot;
            this.source = source;
        }
    }

    private final Map<Integer, Long> fightingUntil = new HashMap<>();
    private final Map<Class<?>, Method[]> methods = new HashMap<>();
    /** Mob classes that threw during detection (logged once each). */
    private final Set<Class<?>> brokenClasses = new HashSet<>();
    private int lastAttackedId = -1;
    private long lastAttackTime = Long.MIN_VALUE / 2; // far past, without overflowing "now - lastAttackTime"
    private Field bossInfoMap;
    private boolean bossInfoMapFailed;

    /**
     * Records that the player swung at an entity. Fed from Forge's AttackEntityEvent, which fires on the
     * client; vanilla's "last attacked entity" is only set where damage is applied (the server).
     */
    public void onPlayerAttack(Entity target, long worldTime) {
        lastAttackedId = target.getEntityId();
        lastAttackTime = worldTime;
    }

    public Result detect(Minecraft mc) {
        EntityPlayer player = mc.player;
        if (mc.world == null || player == null) {
            fightingUntil.clear();
            return null;
        }
        long now = mc.world.getTotalWorldTime();
        fightingUntil.values().removeIf(until -> until < now);

        double keep2 = Settings.bossKeepRange * Settings.bossKeepRange;
        // Names on the boss bars currently shown, for the Boss 1 fallback (unmapped mobs with a boss bar)
        List<String> barNames = Settings.bossBarFallback ? bossBarNames(mc) : new ArrayList<>();
        Entity best = null;
        String bestSlot = null;
        String bestSource = null;
        double bestDist = Double.MAX_VALUE;
        for (Entity e : mc.world.loadedEntityList) {
            if (!(e instanceof EntityLivingBase) || e == player || !e.isEntityAlive()) {
                continue;
            }
            try {
                ResourceLocation key = EntityList.getKey(e);
                String slot = key == null ? null : BossTable.BOSSES.get(key.toString());
                String source = key + "";
                if (slot == null) {
                    // Not in the table: counts as Boss 1 only if it's the mob a boss bar is showing
                    String bar = barNames.isEmpty() ? null : barFor(e, barNames);
                    if (bar == null) {
                        continue;
                    }
                    slot = "boss";
                    source = "boss bar \"" + bar + "\"";
                }
                double d2 = e.getDistanceSq(player);
                if (d2 > keep2 || d2 >= bestDist
                        || (e instanceof EntityTameable && ((EntityTameable) e).isTamed()) || isDeadBody(e)) {
                    continue;
                }
                if (!isFighting((EntityLivingBase) e, player, d2, now)) {
                    continue;
                }
                best = e;
                bestSlot = slot;
                bestSource = source;
                bestDist = d2;
            } catch (RuntimeException | LinkageError ex) {
                // Some other mod's mob misbehaved: skip it rather than crash the game
                if (brokenClasses.add(e.getClass())) {
                    TerraMusic.LOGGER.warn("Skipping {} in boss detection: {}", e.getClass().getName(), ex);
                }
            }
        }
        if (best != null) {
            return new Result(bestSlot, bestSource + String.format(" %.0fm", Math.sqrt(bestDist)));
        }
        return null;
    }

    /** The boss bar this mob owns, or null. */
    private String barFor(Entity e, List<String> barNames) {
        String name = e.getDisplayName().getUnformattedText().toLowerCase(Locale.ROOT).trim();
        Method[] m = methods(e.getClass());
        boolean bossLike;
        if (m[3] != null && m[4] != null) {
            // Lycanites tells the client whether a creature is a boss (spawned as one, or always) or a
            // rare variant (altar summons and wild rares); only those get bars
            bossLike = call(m[3], e) || call(m[4], e);
            if (!bossLike) {
                return null; // even if its name is the same as a boss's ("Chupacabra" spawned as a boss)
            }
        } else {
            bossLike = !e.isNonBoss(); // vanilla's flag, which mod bosses often set
        }
        return matchBar(name, bossLike, barNames);
    }

    /**
     * The bar for a mob called {@code name}. A bar with exactly its name always matches; a bar that only
     * contains its name ("phosphorescent chupacabra" for "chupacabra", or a " (Phase 2)" suffix) matches
     * only if the mob is boss-like. A Lycanites creature that's neither a boss nor a rare never matches.
     */
    static String matchBar(String name, boolean bossLike, List<String> barNames) {
        if (name.isEmpty()) {
            return null;
        }
        for (String bar : barNames) {
            if (bar.equals(name) || (bossLike && bar.contains(name))) {
                return bar;
            }
        }
        return null;
    }

    private boolean isFighting(EntityLivingBase boss, EntityPlayer player, double dist2, long now) {
        int id = boss.getEntityId();
        Method[] m = methods(boss.getClass());
        if (call(m[0], boss)) { // sleeping
            fightingUntil.remove(id);
            return false;
        }
        boolean wasFighting = fightingUntil.containsKey(id);

        boolean swungAtIt = lastAttackedId == id && now - lastAttackTime < RECENT_HIT_TICKS;
        boolean hurtNearby = boss.hurtTime > 0 && dist2 < 32 * 32;
        boolean sign = swungAtIt || hurtNearby;
        if (!sign) {
            double dy = Math.abs(boss.posY - player.posY);
            double dx = boss.posX - player.posX;
            double dz = boss.posZ - player.posZ;
            double horizontal2 = dx * dx + dz * dz;
            double fight2 = Settings.bossFightRange * Settings.bossFightRange;
            double engage2 = Settings.bossEngageRange * Settings.bossEngageRange;
            boolean reachedIt = horizontal2 <= engage2 && dy <= Settings.bossEngageHeight;
            boolean breathing = dist2 < 64 * 64 && call(m[1], boss);
            boolean stillInFight = wasFighting && dist2 <= fight2;
            if (reachedIt || breathing || stillInFight) {
                sign = player.canEntityBeSeen(boss);
            }
        }
        if (sign) {
            fightingUntil.put(id, now + STICKY_TICKS);
            return true;
        }
        return wasFighting; // within the sticky window after the last sign
    }

    /** Ice and Fire leaves dragon bodies around as entities after they die. */
    private boolean isDeadBody(Entity e) {
        return call(methods(e.getClass())[2], e);
    }

    /**
     * {isSleeping, isBreathingFire, isModelDead, isBoss, isRareVariant}, each null if the class doesn't
     * have it. The last two are Lycanites', and both work on the client (the variant and the "spawned as a
     * boss" bit are synced).
     */
    private Method[] methods(Class<?> cls) {
        return methods.computeIfAbsent(cls, c -> new Method[]{
                find(c, "isSleeping"), find(c, "isBreathingFire"), find(c, "isModelDead"),
                find(c, "isBoss"), find(c, "isRareVariant")});
    }

    /**
     * The public no-argument boolean method {@code name}, or null. A mob class can mention another mod's
     * classes that aren't installed (Lycanites' demons have a lighting method for Albedo), and then Java
     * can't list its methods at all and throws {@link NoClassDefFoundError}. For those, the method is
     * looked up one class at a time up the hierarchy, skipping the classes that can't be read;
     * {@link Method#invoke} still runs the mob's own override.
     */
    static Method find(Class<?> c, String name) {
        try {
            return booleanMethod(c.getMethod(name));
        } catch (NoSuchMethodException e) {
            return null;
        } catch (LinkageError e) {
            for (Class<?> k = c; k != null; k = k.getSuperclass()) {
                try {
                    Method m = booleanMethod(k.getDeclaredMethod(name));
                    if (m != null && Modifier.isPublic(m.getModifiers())) {
                        return m;
                    }
                } catch (NoSuchMethodException | LinkageError skip) {
                    // Not declared here, or this class can't be read either: try its superclass
                }
            }
            return null;
        }
    }

    private static Method booleanMethod(Method m) {
        return m.getReturnType() == boolean.class ? m : null;
    }

    private static boolean call(Method m, Entity e) {
        if (m == null) {
            return false;
        }
        try {
            return (Boolean) m.invoke(e);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
            return false;
        }
    }

    /** Lowercased names of the boss bars on screen, minus excluded ones. */
    private List<String> bossBarNames(Minecraft mc) {
        List<String> names = new ArrayList<>();
        Map<?, ?> bars = bossBars(mc);
        if (bars == null) {
            return names;
        }
        for (Object o : bars.values()) {
            if (!(o instanceof BossInfoClient)) {
                continue;
            }
            String lower = ((BossInfoClient) o).getName().getUnformattedText().toLowerCase(Locale.ROOT).trim();
            boolean excluded = false;
            for (String ex : BossTable.BOSS_BAR_EXCLUDES) {
                if (lower.contains(ex)) {
                    excluded = true;
                    break;
                }
            }
            if (!excluded && !lower.isEmpty()) {
                names.add(lower);
            }
        }
        return names;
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
