package com.justinrissler.terramusic.client;

import com.google.gson.JsonParseException;
import com.justinrissler.terramusic.client.structures.StructureTracker;
import com.justinrissler.terramusic.config.ConfigManager;
import org.apache.logging.log4j.Logger;

import java.io.File;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * What Terra Music remembers about each world or server, kept on the client in
 * {@code config/terramusic/worlds/<world>.json}: remembered dungeon zones, and whether the intro played.
 * Works on any server, since nothing is stored on it.
 */
public final class WorldMemory {

    /** A world's age can drop a little between saves (saving lags); more than this means it was reset. */
    static final long RESET_SLACK_TICKS = 6000;

    public static final class Data {
        /** Which world: "sp_<save folder>" or "mp_<server address>". */
        public String world;
        /** The world's age (total ticks) when last saved, to notice a world that was deleted and recreated. */
        public long worldTime;
        public boolean introPlayed;
        public List<StructureTracker.SavedZone> zones = new ArrayList<>();
    }

    private final File dir;
    private final Logger log;

    public WorldMemory(File dir, Logger log) {
        this.dir = dir;
        this.log = log;
    }

    /**
     * The saved data for a world, or fresh data if there's none, it can't be read, or the world is younger
     * than when it was last saved (deleted and recreated under the same name, or a server reset).
     */
    public Data load(String key, long worldAge) {
        File f = file(key);
        Data d = null;
        if (f.exists()) {
            try (Reader r = Files.newBufferedReader(f.toPath(), StandardCharsets.UTF_8)) {
                d = ConfigManager.GSON.fromJson(r, Data.class);
            } catch (IOException | JsonParseException e) {
                log.warn("Couldn't read {} ({}); starting fresh for this world", f, e.getMessage());
            }
        }
        if (d != null && d.worldTime > worldAge + RESET_SLACK_TICKS) {
            log.info("World {} is younger than when Terra Music last saw it; forgetting its saved data", key);
            d = null;
        }
        if (d == null) {
            d = new Data();
        }
        d.world = key;
        if (d.zones == null) {
            d.zones = new ArrayList<>();
        }
        return d;
    }

    public void save(Data d) {
        File f = file(d.world);
        try {
            dir.mkdirs();
            File tmp = new File(dir, f.getName() + ".tmp");
            try (Writer w = Files.newBufferedWriter(tmp.toPath(), StandardCharsets.UTF_8)) {
                ConfigManager.GSON.toJson(d, w);
            }
            Files.move(tmp.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            log.warn("Couldn't save {}: {}", f, e.getMessage());
        }
    }

    File file(String key) {
        return new File(dir, fileName(key) + ".json");
    }

    /** A safe file name for a world key: lower case, anything but letters, digits, '.', '-' and '_' → '_'. */
    static String fileName(String key) {
        String s = key.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]", "_");
        return s.length() > 100 ? s.substring(0, 100) : s;
    }
}
