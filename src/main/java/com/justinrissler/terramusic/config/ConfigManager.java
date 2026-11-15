package com.justinrissler.terramusic.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import com.justinrissler.terramusic.Settings;
import com.justinrissler.terramusic.client.BiomeGroup;
import com.justinrissler.terramusic.client.BossTable;
import com.justinrissler.terramusic.client.EventMapping;
import com.justinrissler.terramusic.client.structures.ScanResult;
import com.justinrissler.terramusic.client.structures.StructureClassifier;
import com.justinrissler.terramusic.client.structures.StructureNames;
import org.apache.logging.log4j.Logger;

import java.io.File;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Loads {@code config/terramusic/terramusic.json}, merges it over the built-in defaults, checks it, and
 * applies it to the running mod. Writes the file with defaults on first run, and rewrites
 * {@code terramusic.defaults.json} every time as a reference.
 */
public final class ConfigManager {

    public static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private final File file;
    private final File defaultsFile;
    private final Logger log;
    private TerraConfig active = TerraConfig.defaults();
    private long lastModified;

    public ConfigManager(File configDir, Logger log) {
        File dir = new File(configDir, "terramusic");
        this.file = new File(dir, "terramusic.json");
        this.defaultsFile = new File(dir, "terramusic.defaults.json");
        this.log = log;
    }

    public TerraConfig active() {
        return active;
    }

    public File file() {
        return file;
    }

    /**
     * Loads (or creates) the config and applies it. On a broken file, keeps the previous config.
     *
     * @return problems found (empty if none); the first entry is the parse error if the file couldn't be read
     */
    public List<String> load() {
        List<String> problems = new ArrayList<>();
        TerraConfig defaults = TerraConfig.defaults();
        file.getParentFile().mkdirs();
        write(defaultsFile, defaults);
        if (!file.exists()) {
            write(file, defaults);
            log.info("Wrote default config to {}", file);
        }
        lastModified = file.lastModified();

        TerraConfig user;
        try (Reader r = Files.newBufferedReader(file.toPath(), StandardCharsets.UTF_8)) {
            user = GSON.fromJson(r, TerraConfig.class);
        } catch (IOException | JsonParseException e) {
            String msg = "Couldn't read " + file.getName() + ": " + rootMessage(e) + " (keeping the previous settings)";
            log.error(msg);
            problems.add(msg);
            return problems;
        }
        TerraConfig merged = merge(defaults, user == null ? new TerraConfig() : user);
        problems.addAll(validate(merged));
        for (String p : problems) {
            log.warn("Config: {}", p);
        }
        active = merged;
        apply(merged);
        return problems;
    }

    /** True if the file changed on disk since it was last loaded. */
    public boolean changedOnDisk() {
        return file.exists() && file.lastModified() != lastModified;
    }

    /** Defaults with the user's values laid over them (maps merged key by key, lists replaced). */
    static TerraConfig merge(TerraConfig defaults, TerraConfig user) {
        TerraConfig c = new TerraConfig();
        c.general = user.general != null ? user.general : defaults.general;
        c.slots = mergeMap(defaults.slots, user.slots);
        c.biomeGroups = mergeMap(defaults.biomeGroups, user.biomeGroups);
        c.bosses = mergeMap(defaults.bosses, user.bosses);
        c.bossBarExcludes = user.bossBarExcludes != null ? user.bossBarExcludes : defaults.bossBarExcludes;
        c.mobEvents = mergeMap(defaults.mobEvents, user.mobEvents);
        c.mobEventFallback = user.mobEventFallback != null ? user.mobEventFallback : defaults.mobEventFallback;
        c.lycanitesDungeons = mergeMap(defaults.lycanitesDungeons, user.lycanitesDungeons);
        c.structures = user.structures != null ? user.structures : defaults.structures;
        return c;
    }

    private static <V> Map<String, V> mergeMap(Map<String, V> defaults, Map<String, V> user) {
        Map<String, V> m = new LinkedHashMap<>(defaults);
        if (user != null) {
            for (Map.Entry<String, V> e : user.entrySet()) {
                if (e.getKey() != null) {
                    m.put(e.getKey(), e.getValue());
                }
            }
        }
        return m;
    }

    /** Problems a person would want to know about: typos in slot names, groups and themes. */
    static List<String> validate(TerraConfig c) {
        List<String> problems = new ArrayList<>();
        Set<String> slots = new HashSet<>(c.slots.keySet());
        slots.add(StructureNames.TOWN);
        checkSlots(problems, "bosses", c.bosses, slots);
        checkSlots(problems, "mobEvents", c.mobEvents, slots);
        checkSlots(problems, "lycanitesDungeons", c.lycanitesDungeons, slots);
        if (c.mobEventFallback != null && !c.mobEventFallback.isEmpty() && !slots.contains(c.mobEventFallback)) {
            problems.add("mobEventFallback: unknown slot '" + c.mobEventFallback + "'");
        }
        if (c.structures != null) {
            for (StructureNames.Rule r : c.structures) {
                if (r == null || r.contains == null || r.contains.isEmpty()) {
                    problems.add("structures: a rule has no 'contains'");
                } else if (r.slot != null && !r.slot.isEmpty() && !slots.contains(r.slot)) {
                    problems.add("structures: '" + r.contains + "' uses unknown slot '" + r.slot + "'");
                }
            }
        }
        for (Map.Entry<String, String> e : c.biomeGroups.entrySet()) {
            if (e.getValue() != null && !e.getValue().isEmpty() && BiomeGroup.parse(e.getValue()) == null) {
                problems.add("biomeGroups: '" + e.getKey() + "' has unknown group '" + e.getValue() + "'");
            }
        }
        for (String theme : c.lycanitesDungeons.keySet()) {
            if (parseTheme(theme) == null) {
                problems.add("lycanitesDungeons: unknown theme '" + theme + "'");
            }
        }
        return problems;
    }

    private static void checkSlots(List<String> problems, String section, Map<String, String> map, Set<String> slots) {
        for (Map.Entry<String, String> e : map.entrySet()) {
            String slot = e.getValue();
            if (slot != null && !slot.isEmpty() && !slots.contains(slot)) {
                problems.add(section + ": '" + e.getKey() + "' uses unknown slot '" + slot + "'");
            }
        }
    }

    /** Pushes the config into the running mod (everything except the slot playlists, see TerraMusic). */
    static void apply(TerraConfig c) {
        TerraConfig.General g = c.general;
        Settings.fadeSeconds = g.fadeSeconds;
        Settings.volumeMultiplier = g.volumeMultiplier;
        Settings.pauseWhenUnfocused = g.pauseWhenUnfocused;
        Settings.jukeboxRange = g.jukeboxRange;
        Settings.highWindY = g.highWindY;
        Settings.spaceY = g.spaceY;
        Settings.floatingMinHeight = g.floatingMinHeight;
        Settings.floatingMinY = g.floatingMinY;
        Settings.bossEngageRange = g.bossEngageRange;
        Settings.bossEngageHeight = g.bossEngageHeight;
        Settings.bossFightRange = g.bossFightRange;
        Settings.bossKeepRange = g.bossKeepRange;
        Settings.bossBarFallback = g.bossBarFallback;
        Settings.bloodMoonMusic = g.bloodMoonMusic;
        Settings.mobEventMusic = g.mobEventMusic;
        Settings.structureMusic = g.structureMusic;
        Settings.recurrentComplex = g.recurrentComplex;

        Map<String, BiomeGroup> groups = new LinkedHashMap<>();
        for (Map.Entry<String, String> e : c.biomeGroups.entrySet()) {
            BiomeGroup group = BiomeGroup.parse(e.getValue());
            if (group != null) {
                groups.put(e.getKey(), group);
            }
        }
        BiomeGroup.setOverrides(groups);

        BossTable.BOSSES = withoutEmpty(c.bosses);
        Set<String> excludes = new LinkedHashSet<>();
        for (String s : nonNull(c.bossBarExcludes)) {
            if (s != null && !s.trim().isEmpty()) {
                excludes.add(s.trim().toLowerCase(Locale.ROOT));
            }
        }
        BossTable.BOSS_BAR_EXCLUDES = excludes;

        Map<String, String> events = new LinkedHashMap<>();
        for (Map.Entry<String, String> e : c.mobEvents.entrySet()) {
            events.put(e.getKey().toLowerCase(Locale.ROOT), e.getValue() == null ? "" : e.getValue());
        }
        EventMapping.EVENTS = events;
        EventMapping.FALLBACK = c.mobEventFallback == null ? "" : c.mobEventFallback;

        Map<ScanResult.Theme, String> themes = new LinkedHashMap<>();
        for (Map.Entry<String, String> e : c.lycanitesDungeons.entrySet()) {
            ScanResult.Theme t = parseTheme(e.getKey());
            if (t != null) {
                themes.put(t, e.getValue() == null ? "" : e.getValue());
            }
        }
        StructureClassifier.setThemeSlots(themes);

        List<StructureNames.Rule> rules = new ArrayList<>();
        for (StructureNames.Rule r : nonNull(c.structures)) {
            if (r != null && r.contains != null && !r.contains.isEmpty()) {
                rules.add(new StructureNames.Rule(r.contains, r.slot));
            }
        }
        StructureNames.setRules(rules);
    }

    /** Slots with their track lists, minus slots set to an empty list. */
    public static Map<String, List<String>> playableSlots(TerraConfig c) {
        Map<String, List<String>> m = new LinkedHashMap<>();
        for (Map.Entry<String, List<String>> e : c.slots.entrySet()) {
            if (e.getValue() != null && !e.getValue().isEmpty()) {
                m.put(e.getKey(), e.getValue());
            }
        }
        return m;
    }

    private static Map<String, String> withoutEmpty(Map<String, String> map) {
        Map<String, String> m = new LinkedHashMap<>();
        for (Map.Entry<String, String> e : map.entrySet()) {
            if (e.getValue() != null && !e.getValue().isEmpty()) {
                m.put(e.getKey(), e.getValue());
            }
        }
        return m;
    }

    private static <T> Collection<T> nonNull(Collection<T> c) {
        return c == null ? new ArrayList<>() : c;
    }

    static ScanResult.Theme parseTheme(String name) {
        try {
            return ScanResult.Theme.valueOf(name.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException | NullPointerException e) {
            return null;
        }
    }

    private void write(File f, TerraConfig c) {
        try (Writer w = Files.newBufferedWriter(f.toPath(), StandardCharsets.UTF_8)) {
            GSON.toJson(c, w);
        } catch (IOException e) {
            log.warn("Couldn't write {}", f, e);
        }
    }

    private static String rootMessage(Throwable t) {
        Throwable root = t;
        while (root.getCause() != null) {
            root = root.getCause();
        }
        return root.getMessage() == null ? root.toString() : root.getMessage();
    }
}
