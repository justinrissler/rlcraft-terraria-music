package com.justinrissler.terramusic.config;

import com.justinrissler.terramusic.client.BiomeGroup;
import com.justinrissler.terramusic.client.BossTable;
import com.justinrissler.terramusic.client.EventMapping;
import com.justinrissler.terramusic.client.structures.ScanResult;
import com.justinrissler.terramusic.client.structures.StructureClassifier;
import com.justinrissler.terramusic.client.structures.StructureNames;
import com.justinrissler.terramusic.tracks.DefaultSlots;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Everything in {@code config/terramusic/terramusic.json}. Serialised with Gson; field names are the JSON
 * keys. Fields left out of the user's file keep their defaults, and maps are merged entry by entry (see
 * {@link ConfigManager#merge}).
 */
public final class TerraConfig {

    public String _readme = "Terra Music config. Only put what you want to change here: everything else comes "
            + "from the built-in defaults (all listed in terramusic.defaults.json, rewritten every launch), so "
            + "updates keep adding new defaults. Saved changes reload in game within a couple of seconds (or use "
            + "/terramusic reload). Maps ('general', 'slots', 'bosses', ...) merge with the defaults key by key; "
            + "set a value to \"\" (or [] for slots) to turn that entry off. 'structures' rules are checked before "
            + "the default rules (first match wins), so add only the ones you want; a rule with \"slot\": \"\" stops "
            + "matching names turning music on. 'bossBarExcludes' replaces the default list when present. "
            + "Track keys: file name without the album prefix, track number and .ogg (see /terramusic slots). "
            + "Biome groups: evil, eerie, hallow, snow, desert, jungle, mushroom, ocean, default.";

    /** File format: 1 = 0.6.0-0.6.2, which wrote every default into the file; 2 = only the user's changes. */
    public static final int CURRENT_VERSION = 2;

    public int version = CURRENT_VERSION;

    /** Tuning numbers. */
    public General general = new General();

    /** Slot → track keys. */
    public Map<String, List<String>> slots;

    /** Biome ID (or "namespace:*") → biome group name. */
    public Map<String, String> biomeGroups;

    /** Mob ID → boss slot. */
    public Map<String, String> bosses;

    /** Boss bars whose name contains any of these don't trigger the Boss 1 fallback. */
    public List<String> bossBarExcludes;

    /** Lycanites mob event name → slot. */
    public Map<String, String> mobEvents;

    /** Slot for Lycanites events not listed in mobEvents ("" for none). */
    public String mobEventFallback;

    /** Lycanites dungeon theme (aberrant, ashen, demonic, desert, lush, shadow, stream) → slot. */
    public Map<String, String> lycanitesDungeons;

    /** Recurrent Complex structure name rules, checked in order before the default rules (singleplayer). */
    public List<StructureNames.Rule> structures;

    public static final class General {
        /** Seconds for a full crossfade between two tracks. */
        public float fadeSeconds = 6f;
        /** Extra multiplier on top of Minecraft's Master x Music sliders. */
        public float volumeMultiplier = 1f;
        /** Pause while the game window is minimized or not focused. */
        public boolean pauseWhenUnfocused = true;
        /** Fade out while a jukebox record is playing within this many blocks. */
        public double jukeboxRange = 64;
        /** Surface Y at or above which High Wind plays (clouds are at 128). */
        public double highWindY = 124;
        /** Y at or above which Space Day / Space plays. */
        public double spaceY = 192;
        /** Floating-island Aether: the ground must be at least this far below you... */
        public int floatingMinHeight = 30;
        /** ...and you at or above this Y. */
        public int floatingMinY = 100;
        /** A boss starts counting within this many blocks horizontally (with line of sight)... */
        public double bossEngageRange = 20;
        /** ...and this many blocks up/down. */
        public double bossEngageHeight = 8;
        /** Once fighting, it continues while the boss can see you within this range. */
        public double bossFightRange = 96;
        /** Bosses further than this never count. */
        public double bossKeepRange = 128;
        /** Unmapped mobs with a boss bar play Boss 1 (same fight rules). */
        public boolean bossBarFallback = true;
        /** Play blood moon music (Bloodmoon mod). */
        public boolean bloodMoonMusic = true;
        /** Play invasion music for Lycanites mob events. */
        public boolean mobEventMusic = true;
        /** Detect structures, special caves and towns. */
        public boolean structureMusic = true;
        /** Singleplayer: read Recurrent Complex structure names. */
        public boolean recurrentComplex = true;
    }

    /** A config filled with all the built-in defaults. */
    public static TerraConfig defaults() {
        TerraConfig c = new TerraConfig();
        c.slots = new LinkedHashMap<>();
        for (Map.Entry<String, List<String>> e : DefaultSlots.SLOTS.entrySet()) {
            c.slots.put(e.getKey(), new ArrayList<>(e.getValue()));
        }
        c.biomeGroups = new LinkedHashMap<>();
        for (Map.Entry<String, BiomeGroup> e : BiomeGroup.DEFAULT_OVERRIDES.entrySet()) {
            c.biomeGroups.put(e.getKey(), e.getValue().name().toLowerCase(Locale.ROOT));
        }
        c.bosses = new LinkedHashMap<>(BossTable.DEFAULT_BOSSES);
        c.bossBarExcludes = new ArrayList<>(BossTable.DEFAULT_BOSS_BAR_EXCLUDES);
        c.mobEvents = new LinkedHashMap<>(EventMapping.DEFAULT_EVENTS);
        c.mobEventFallback = EventMapping.DEFAULT_FALLBACK;
        c.lycanitesDungeons = new LinkedHashMap<>();
        for (Map.Entry<ScanResult.Theme, String> e : StructureClassifier.DEFAULT_THEME_SLOTS.entrySet()) {
            c.lycanitesDungeons.put(e.getKey().name().toLowerCase(Locale.ROOT), e.getValue());
        }
        c.structures = new ArrayList<>();
        for (StructureNames.Rule r : StructureNames.DEFAULT_RULES) {
            c.structures.add(new StructureNames.Rule(r.contains, r.slot));
        }
        return c;
    }
}
