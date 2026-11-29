package com.justinrissler.terramusic.client;

import com.justinrissler.terramusic.Settings;
import com.justinrissler.terramusic.TerraMusic;
import com.justinrissler.terramusic.client.structures.RecComplexReader;
import com.justinrissler.terramusic.client.structures.ScanResult;
import com.justinrissler.terramusic.client.structures.StructureClassifier;
import com.justinrissler.terramusic.client.structures.StructureScanner;
import com.justinrissler.terramusic.client.structures.StructureTracker;
import com.justinrissler.terramusic.compat.BloodmoonCompat;
import com.justinrissler.terramusic.compat.LycanitesCompat;
import com.justinrissler.terramusic.compat.SereneSeasonsCompat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiWinGame;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.biome.Biome;

import java.io.File;

/**
 * Reads a {@link GameContext} from the client world. Keeps the underground detector's state between reads,
 * and the per-world memory (remembered dungeons, intro) while in a world.
 */
public final class ContextReader {

    /** Save remembered dungeons at most this often while playing (and always on leaving). */
    private static final long SAVE_INTERVAL_MS = 10000;

    /** Snow falls below this temperature (vanilla's threshold). */
    private static final float SNOW_TEMPERATURE = 0.15f;

    private final UndergroundDetector underground = new UndergroundDetector();
    private final BossDetector bosses = new BossDetector();
    private final StructureScanner scanner = new StructureScanner();
    private final StructureTracker structures = new StructureTracker();
    private final RecComplexReader recComplex = new RecComplexReader();
    private final Intro intro = new Intro();
    private WorldMemory memory;
    private String worldKey;
    private WorldMemory.Data saved;
    private long lastWorldAge;
    private long lastSaveMs;
    private boolean savePending;
    private WorldClient lastWorld;
    private int reads;

    public Intro intro() {
        return intro;
    }

    /** The local player swung at an entity (used for the dragon "fighting" check). */
    public void onPlayerAttack(net.minecraft.entity.Entity target, long worldTime) {
        bosses.onPlayerAttack(target, worldTime);
    }

    public GameContext read(Minecraft mc) {
        WorldClient world = mc.world;
        EntityPlayer player = mc.player;
        long now = System.currentTimeMillis();
        if (world == null || player == null) {
            if (lastWorld != null) {
                saveMemory(now); // left the world/server
                structures.forgetZones();
                intro.left();
                worldKey = null;
                saved = null;
            }
            lastWorld = null;
            underground.reset();
            structures.reset();
            return GameContext.menu();
        }
        if (lastWorld == null) {
            intro.joined(now); // joined a world or server (dimension changes swap the world directly)
            worldKey = worldKey(mc);
        }
        if (world != lastWorld) {
            lastWorld = world;
            underground.reset(); // new world or dimension
            structures.reset();
        }
        lastWorldAge = world.getTotalWorldTime();
        if (intro.readyToDecide(now)) {
            // The client world reads 0 until the server's first time update arrives
            if (lastWorldAge > 0) {
                loadMemory(now, true);
            } else if (intro.waitedTooLong(now)) {
                loadMemory(now, false);
            }
        } else if (saved != null) {
            savePending |= structures.takeZonesChanged();
            if (savePending && now - lastSaveMs > SAVE_INTERVAL_MS) {
                saveMemory(now);
            }
        }

        GameContext c = new GameContext();
        c.inWorld = true;
        c.joining = intro.deciding(now);
        c.intro = intro.playing();
        c.credits = mc.currentScreen instanceof GuiWinGame;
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

        c.bloodMoon = Settings.bloodMoonMusic && BloodmoonCompat.isBloodMoon();
        c.mobEvent = Settings.mobEventMusic ? LycanitesCompat.currentEvent(world) : null;
        BossDetector.Result boss = bosses.detect(mc);
        if (boss != null) {
            c.bossSlot = boss.slot;
            c.bossSource = boss.source;
        }

        // Structures: scan every other read (~1 s), since it samples a few thousand blocks
        if (!Settings.structureMusic) {
            structures.reset();
        } else if (reads++ % 2 == 0) {
            ScanResult scan = scanner.scan(world, feet);
            if (Settings.recurrentComplex) {
                recComplex.request(mc, c.dimension, feet);
            }
            StructureClassifier.Match match = StructureClassifier.classify(scan, c.dimension, c.underground);
            boolean structureBlocks = scan.dungeonBlocks >= 4 || scan.netherBricks >= 8 || scan.endCityBlocks >= 6;
            structures.update(c.dimension, feet.getX(), feet.getY(), feet.getZ(),
                    Settings.recurrentComplex ? recComplex.latest() : java.util.Collections.<String>emptyList(),
                    match, structureBlocks);
        }
        c.structureSlot = structures.current();
        c.structureReason = structures.currentReason();
        return c;
    }

    /**
     * Once the world's age is known after joining: load what we remember and decide on the intro. If the
     * age never arrived, there's no intro and no check for a reset world.
     */
    private void loadMemory(long now, boolean ageKnown) {
        long age = ageKnown ? lastWorldAge : Long.MAX_VALUE / 2;
        if (worldKey == null) {
            intro.decide(now, age, false);
            return;
        }
        saved = memory().load(worldKey, age);
        structures.importZones(saved.zones);
        if (intro.decide(now, age, saved.introPlayed)) {
            saved.introPlayed = true;
        }
        saveMemory(now);
    }

    private void saveMemory(long now) {
        if (saved == null) {
            return;
        }
        saved.worldTime = Math.max(saved.worldTime, lastWorldAge);
        saved.zones = structures.exportZones();
        structures.takeZonesChanged();
        savePending = false;
        memory().save(saved);
        lastSaveMs = now;
    }

    private WorldMemory memory() {
        if (memory == null) {
            memory = new WorldMemory(new File(new File(TerraMusic.configDir, "terramusic"), "worlds"), TerraMusic.LOGGER);
        }
        return memory;
    }

    /** "sp_<save folder>" in singleplayer (including a LAN host), "mp_<address>" on a server, else null. */
    private static String worldKey(Minecraft mc) {
        if (mc.isIntegratedServerRunning() && mc.getIntegratedServer() != null) {
            return "sp_" + mc.getIntegratedServer().getFolderName();
        }
        ServerData server = mc.getCurrentServerData();
        if (server != null && server.serverIP != null && !server.serverIP.isEmpty()) {
            return "mp_" + server.serverIP;
        }
        return null;
    }
}
