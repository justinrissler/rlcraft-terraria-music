package com.justinrissler.terramusic.client;

import com.justinrissler.terramusic.compat.BloodmoonCompat;
import com.justinrissler.terramusic.compat.LycanitesCompat;
import com.justinrissler.terramusic.compat.SereneSeasonsCompat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.biome.Biome;

/** Reads a {@link GameContext} from the client world. Keeps the underground detector's state between reads. */
public final class ContextReader {

    /** Snow falls below this temperature (vanilla's threshold). */
    private static final float SNOW_TEMPERATURE = 0.15f;

    private final UndergroundDetector underground = new UndergroundDetector();
    private final BossDetector bosses = new BossDetector();
    private WorldClient lastWorld;

    /** The local player swung at an entity (used for the dragon "fighting" check). */
    public void onPlayerAttack(net.minecraft.entity.Entity target, long worldTime) {
        bosses.onPlayerAttack(target, worldTime);
    }

    public GameContext read(Minecraft mc) {
        WorldClient world = mc.world;
        EntityPlayer player = mc.player;
        if (world == null || player == null) {
            lastWorld = null;
            underground.reset();
            return GameContext.menu();
        }
        if (world != lastWorld) {
            lastWorld = world;
            underground.reset(); // new world or dimension
        }

        GameContext c = new GameContext();
        c.inWorld = true;
        c.dimension = world.provider.getDimension();
        c.y = player.posY;

        BlockPos feet = new BlockPos(player.posX, player.posY, player.posZ);
        Biome biome = world.getBiome(feet);
        ResourceLocation id = biome.getRegistryName();
        c.biomeId = id == null ? biome.getBiomeName() : id.toString();
        c.group = BiomeGroup.of(biome);

        c.underground = underground.update(world, feet);
        c.skyLight = underground.lastSkyLight;
        c.cover = underground.lastCover;
        c.groundDepth = underground.lastDepth;
        c.floating = underground.lastFloating;

        c.timeOfDay = Math.floorMod(world.getWorldTime(), 24000L);
        c.day = SlotResolver.isDay(c.timeOfDay);
        c.morning = c.timeOfDay >= 23000L || c.timeOfDay < 3000L;

        c.worldRaining = world.getRainStrength(1f) > 0.2f;
        c.thundering = c.worldRaining && world.getThunderStrength(1f) > 0.5f;
        c.temperature = SereneSeasonsCompat.temperature(world, biome, feet);
        if (c.worldRaining && SereneSeasonsCompat.hasPrecipitation(world, biome)) {
            if (c.temperature < SNOW_TEMPERATURE) {
                c.snowingHere = true;
            } else {
                c.rainingHere = true;
            }
        }

        c.bloodMoon = BloodmoonCompat.isBloodMoon();
        c.mobEvent = LycanitesCompat.currentEvent(world);
        BossDetector.Result boss = bosses.detect(mc);
        if (boss != null) {
            c.bossSlot = boss.slot;
            c.bossSource = boss.source;
        }
        return c;
    }
}
