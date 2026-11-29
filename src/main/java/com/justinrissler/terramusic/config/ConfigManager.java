package com.justinrissler.terramusic.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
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
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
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
 * applies it to the running mod. On first run it writes a nearly empty file (only the user's changes go in
 * it, so new defaults keep arriving with updates), and it rewrites {@code terramusic.defaults.json} every
 * time as a reference. Old full-copy files (version 1) are slimmed down to the user's changes once.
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
            write(file, starter());
            log.info("Wrote a new config to {}", file);
        }

        TerraConfig user;
        try {
            JsonElement tree;
            try (Reader r = Files.newBufferedReader(file.toPath(), StandardCharsets.UTF_8)) {
                tree = new JsonParser().parse(r);
            }
            if (tree.isJsonObject() && isFullCopy(tree.getAsJsonObject())) {
                tree = upgrade(tree.getAsJsonObject(), defaults);
            } else if (tree.isJsonObject()) {
                refreshReadme(tree.getAsJsonObject());
            }
            user = GSON.fromJson(tree, TerraConfig.class);
        } catch (IOException | JsonParseException | IllegalStateException e) {
            String msg = "Couldn't read " + file.getName() + ": " + rootMessage(e) + " (keeping the previous settings)";
            log.error(msg);
            problems.add(msg);
            lastModified = file.lastModified();
            return problems;
        }
        lastModified = file.lastModified();
        TerraConfig merged = merge(defaults, user == null ? new TerraConfig() : user);
        problems.addAll(validate(merged));
        for (String p : problems) {
            log.warn("Config: {}", p);
        }
        active = merged;
        apply(merged);
        return problems;
    }

    /** What a new terramusic.json holds: the readme and version, nothing else. */
    static JsonObject starter() {
        TerraConfig c = new TerraConfig();
        JsonObject o = new JsonObject();
        o.addProperty("_readme", c._readme);
        o.addProperty("version", TerraConfig.CURRENT_VERSION);
        return o;
    }

    /** A file written by 0.6.0-0.6.2, which copied every default into it. */
    static boolean isFullCopy(JsonObject o) {
        JsonElement v = o.get("version");
        return v != null && v.isJsonPrimitive() && v.getAsJsonPrimitive().isNumber() && v.getAsInt() < 2;
    }

    /** Backs up an old full-copy file and rewrites it with only the user's changes. */
    private JsonObject upgrade(JsonObject old, TerraConfig defaults) throws IOException {
        JsonObject slim = slim(old, defaults);
        File backup = new File(file.getParentFile(), file.getName() + ".v1-backup");
        Files.copy(file.toPath(), backup.toPath(), StandardCopyOption.REPLACE_EXISTING);
        write(file, slim);
        log.info("Upgraded {}: kept only the settings that differ from the defaults (old file saved as {})",
                file, backup.getName());
        return slim;
    }

    /** Keeps the explanation at the top of the file current with this version (nothing else changes). */
    private void refreshReadme(JsonObject o) {
        String readme = new TerraConfig()._readme;
        JsonElement old = o.get("_readme");
        if (old != null && old.isJsonPrimitive() && !readme.equals(old.getAsString())) {
            o.addProperty("_readme", readme);
            write(file, o);
        }
    }

    /** Structure rules added after 0.6.0, so an untouched 0.6.0 list is recognised as the old default. */
    private static final List<String> STRUCTURES_ADDED_SINCE_V1 = Arrays.asList("NetherPortal", "P_Crater");

    /**
     * The readme, the current version, and only the parts of {@code user} that differ from the defaults
     * (map entries one by one; lists and other values whole). Lists that match an older default count as
     * defaults too.
     */
    static JsonObject slim(JsonObject user, TerraConfig defaults) {
        JsonObject d = GSON.toJsonTree(defaults).getAsJsonObject();
        JsonObject out = starter();
        for (Map.Entry<String, JsonElement> e : user.entrySet()) {
            String key = e.getKey();
            JsonElement value = e.getValue();
            JsonElement def = d.get(key);
            if ("_readme".equals(key) || "version".equals(key) || value.equals(def)
                    || ("structures".equals(key) && value.equals(oldDefaultStructures(defaults)))) {
                continue;
            }
            if (value.isJsonObject() && def != null && def.isJsonObject()) {
                JsonObject changed = new JsonObject();
                for (Map.Entry<String, JsonElement> sub : value.getAsJsonObject().entrySet()) {
                    if (!sub.getValue().equals(def.getAsJsonObject().get(sub.getKey()))) {
                        changed.add(sub.getKey(), sub.getValue());
                    }
                }
                if (!changed.entrySet().isEmpty()) {
                    out.add(key, changed);
                }
            } else {
                out.add(key, value);
            }
        }
        return out;
    }

    private static JsonElement oldDefaultStructures(TerraConfig defaults) {
        List<StructureNames.Rule> rules = new ArrayList<>();
        for (StructureNames.Rule r : defaults.structures) {
            if (!STRUCTURES_ADDED_SINCE_V1.contains(r.contains)) {
                rules.add(r);
            }
        }
        return GSON.toJsonTree(rules);
    }

    /** True if the file changed on disk since it was last loaded. */
    public boolean changedOnDisk() {
        return file.exists() && file.lastModified() != lastModified;
    }

    /**
     * Defaults with the user's values laid over them: maps merged key by key, the user's structure rules
     * ahead of the default ones (first match wins), other lists replaced.
     */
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
        c.structures = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        List<StructureNames.Rule> all = new ArrayList<>();
        if (user.structures != null) {
            all.addAll(user.structures);
        }
        all.addAll(defaults.structures);
        for (StructureNames.Rule r : all) {
            // A later copy of the same rule can never match first, so drop it (e.g. a copied default list)
            if (r == null || r.contains == null || seen.add(r.contains.toLowerCase(Locale.ROOT) + "\n" + r.slot)) {
                c.structures.add(r);
            }
        }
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

    private void write(File f, Object c) {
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
