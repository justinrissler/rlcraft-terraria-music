package com.justinrissler.terramusic;

import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.File;
import java.util.Locale;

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

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        File gameDir = event.getModConfigurationDirectory().getParentFile();
        musicFolder = new File(gameDir, "music");

        File[] tracks = musicFolder.listFiles((dir, name) -> name.toLowerCase(Locale.ROOT).endsWith(".ogg"));
        if (tracks == null) {
            LOGGER.warn("{} {} loaded, but music folder not found: {}", Tags.MOD_NAME, Tags.VERSION, musicFolder.getAbsolutePath());
        } else {
            LOGGER.info("{} {} loaded; found {} .ogg tracks in {}", Tags.MOD_NAME, Tags.VERSION, tracks.length, musicFolder.getAbsolutePath());
        }
    }
}
