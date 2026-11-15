package com.justinrissler.terramusic;

import com.justinrissler.terramusic.audio.JavaSoundSink;
import com.justinrissler.terramusic.audio.MusicEngine;
import com.justinrissler.terramusic.client.ClientEvents;
import com.justinrissler.terramusic.client.TerraMusicCommand;
import com.justinrissler.terramusic.config.ConfigManager;
import com.justinrissler.terramusic.tracks.SlotTable;
import com.justinrissler.terramusic.tracks.TrackCatalog;
import net.minecraft.client.Minecraft;
import net.minecraft.util.SoundCategory;
import net.minecraftforge.client.ClientCommandHandler;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLPostInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.File;
import java.util.List;
import java.util.Random;

/**
 * Terra Music: plays the Terraria soundtrack in RLCraft with Terraria-style
 * track selection and crossfading. See PLAN.md in the repository.
 *
 * <p>Client-only: {@code clientSideOnly} keeps Forge from loading it on a
 * dedicated server, and {@code acceptableRemoteVersions = "*"} lets the client
 * join servers that don't have it installed.
 */
@Mod(
        modid = Tags.MOD_ID,
        name = Tags.MOD_NAME,
        version = Tags.VERSION,
        clientSideOnly = true,
        acceptableRemoteVersions = "*"
)
public class TerraMusic {

    public static final Logger LOGGER = LogManager.getLogger(Tags.MOD_NAME);

    /** The instance's {@code music/} folder, where the Terraria .ogg files live. */
    public static File musicFolder;
    public static File configDir;
    public static TrackCatalog catalog = TrackCatalog.empty();
    public static MusicEngine engine;
    public static ConfigManager config;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        configDir = event.getModConfigurationDirectory();
        File gameDir = configDir.getParentFile();
        musicFolder = new File(gameDir, "music");

        config = new ConfigManager(configDir, LOGGER);
        engine = new MusicEngine(new JavaSoundSink(), LOGGER, new Random());
        reloadAll();
        LOGGER.info("{} {} loaded; found {} .ogg tracks in {}", Tags.MOD_NAME, Tags.VERSION, catalog.size(), musicFolder.getAbsolutePath());

        MinecraftForge.EVENT_BUS.register(new ClientEvents(engine));
        ClientCommandHandler.instance.registerCommand(new TerraMusicCommand(engine));

        // Start right away so the title music plays during RLCraft's long loading screen. Client ticks
        // (which normally feed the volume) don't run until the main menu, so take the sliders now.
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.gameSettings != null) {
            engine.setVolume(mc.gameSettings.getSoundLevel(SoundCategory.MASTER)
                    * mc.gameSettings.getSoundLevel(SoundCategory.MUSIC) * Settings.volumeMultiplier);
        }
        engine.setActiveSlot("menu");
        engine.start();
    }

    @Mod.EventHandler
    public void postInit(FMLPostInitializationEvent event) {
        StartupChecks.run(configDir);
    }

    /**
     * Reloads the config file and rescans the music folder, then rebuilds the slot playlists.
     *
     * @return config problems to show the player (empty if none)
     */
    public static List<String> reloadAll() {
        List<String> problems = config.load();
        engine.setFadeSeconds(Settings.fadeSeconds);
        catalog = TrackCatalog.scan(musicFolder, LOGGER);
        engine.setSlots(SlotTable.build(ConfigManager.playableSlots(config.active()), catalog, LOGGER));
        return problems;
    }
}
