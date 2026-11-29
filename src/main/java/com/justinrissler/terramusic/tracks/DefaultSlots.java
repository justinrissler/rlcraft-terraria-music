package com.justinrissler.terramusic.tracks;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Built-in slot → track-key table, matching the Default mapping in PLAN.md. Phase 6 moves this into a
 * user-editable JSON config; until then this is the source of truth.
 */
public final class DefaultSlots {

    public static final Map<String, List<String>> SLOTS;

    static {
        Map<String, List<String>> m = new LinkedHashMap<>();
        // Menu
        put(m, "menu", "title_screen", "alt_title");
        // Once, when you first join a brand-new world; and the End credits
        put(m, "intro", "the_journey_begins");
        put(m, "credits", "journey's_end_-_credits");
        // Surface defaults & weather
        put(m, "day", "overworld_day", "alternate_day");
        put(m, "night", "overworld_night");
        put(m, "rain", "rain");
        put(m, "morning_rain", "morning_rain");
        put(m, "storm", "storm");
        put(m, "high_wind", "high_wind");
        put(m, "aether", "aether");
        put(m, "space_day", "space_day");
        put(m, "space", "space");
        // Underground default
        put(m, "underground", "underground", "alternate_underground");
        // Biomes
        put(m, "ice", "ice");
        put(m, "ice_ug", "underground_ice");
        put(m, "desert", "desert");
        put(m, "desert_ug", "underground_desert");
        put(m, "sandstorm", "sandstorm");
        put(m, "jungle", "jungle");
        put(m, "jungle_night", "jungle_night");
        put(m, "jungle_ug", "underground_jungle");
        put(m, "ocean", "ocean");
        put(m, "ocean_night", "ocean_night");
        put(m, "mushroom", "mushrooms");
        put(m, "evil", "corruption", "crimson");
        put(m, "evil_ug", "underground_corruption", "underground_crimson");
        put(m, "hallow", "the_hallow");
        put(m, "hallow_ug", "underground_hallow");
        // Dimensions
        put(m, "underworld", "underworld");
        put(m, "end", "graveyard");
        // Structures & caves
        put(m, "nether_city", "lihzahrd");
        put(m, "eerie", "eerie");
        put(m, "end_megacity", "empress_of_light");
        put(m, "gem_cave", "underground_hallow");
        put(m, "spider_cave", "underground_jungle");
        put(m, "dungeon", "dungeon");
        put(m, "aberrant", "martian_madness");
        put(m, "lihzahrd", "lihzahrd");
        put(m, "town_day", "town_day");
        put(m, "town_night", "town_night");
        // Events
        put(m, "blood_moon", "eerie");
        put(m, "invasion_goblin", "goblin_army");
        put(m, "invasion_pirate", "pirate_invasion");
        put(m, "invasion_pumpkin", "pumpkin_moon");
        put(m, "invasion_frost", "frost_moon");
        put(m, "invasion_old_ones", "old_one's_army");
        put(m, "invasion_eclipse", "eclipse");
        put(m, "invasion_slime", "slime_rain");
        put(m, "invasion_martian", "martian_madness");
        put(m, "celestial", "celestial_pillars");
        // Bosses
        put(m, "boss", "eye_of_cthulhu");
        put(m, "boss_destroyer", "the_destroyer");
        put(m, "boss_eater", "eater_of_worlds");
        put(m, "boss_golem", "golem");
        put(m, "boss_fishron", "duke_fishron");
        put(m, "boss_plantera", "plantera");
        put(m, "boss_deerclops", "dont_starve_x_terraria_deerclops_theme_remix");
        put(m, "boss_brain", "brain_of_cthulhu");
        put(m, "boss_queen_bee", "queen_bee");
        put(m, "boss_cultist", "lunatic_cultist");
        put(m, "boss_wall_of_flesh", "wall_of_flesh");
        put(m, "boss_skeletron", "skeletron");
        put(m, "boss_prime", "skeletron_prime");
        put(m, "boss_moon_lord", "moon_lord");
        put(m, "boss_queen_slime", "queen_slime");
        put(m, "boss_twins", "the_twins");
        put(m, "boss_mechdusa", "mechdusa");
        SLOTS = Collections.unmodifiableMap(m);
    }

    private static void put(Map<String, List<String>> m, String slot, String... keys) {
        m.put(slot, Collections.unmodifiableList(Arrays.asList(keys)));
    }

    private DefaultSlots() {
    }
}
