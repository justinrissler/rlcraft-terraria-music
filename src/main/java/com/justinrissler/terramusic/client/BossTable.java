package com.justinrissler.terramusic.client;

import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Entity ID → boss slot (the boss table in PLAN.md). IDs verified against each mod's registration code;
 * {@link com.justinrissler.terramusic.StartupChecks} also checks them against the game's registry at
 * startup. The active tables come from the JSON config ({@code bosses}, {@code bossBarExcludes}); these
 * are the defaults.
 */
public final class BossTable {

    public static final Map<String, String> DEFAULT_BOSSES;
    public static final Set<String> DEFAULT_BOSS_BAR_EXCLUDES;

    /** Active entity ID → boss slot (from the config). */
    public static volatile Map<String, String> BOSSES;
    /** Boss bars whose name contains any of these (case-insensitive) don't trigger the Boss 1 fallback. */
    public static volatile Set<String> BOSS_BAR_EXCLUDES;

    static {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("defiledlands:the_destroyer", "boss_destroyer");
        m.put("defiledlands:the_mourner", "boss_eater");
        m.put("battletowers:golem", "boss_golem");
        m.put("iceandfire:seaserpent", "boss_fishron");
        m.put("iceandfire:firedragon", "boss_plantera");
        m.put("iceandfire:icedragon", "boss_deerclops");
        m.put("iceandfire:cyclops", "boss_brain");
        m.put("iceandfire:gorgon", "boss_queen_bee");
        m.put("lycanitesmobs:amalgalich", "boss_cultist");
        m.put("lycanitesmobs:asmodeus", "boss_wall_of_flesh");
        m.put("lycanitesmobs:rahovart", "boss_skeletron");
        m.put("minecraft:wither", "boss_prime");
        m.put("minecraft:ender_dragon", "boss_moon_lord");
        // Extra bosses (round 1, Q9): proposed, adjust after seeing them in game
        m.put("srparasites:sim_dragone", "boss_mechdusa");
        m.put("iceandfire:myrmex_queen", "boss_queen_slime");
        DEFAULT_BOSSES = Collections.unmodifiableMap(m);
        BOSSES = DEFAULT_BOSSES;

        Set<String> excludes = new HashSet<>();
        excludes.add("blight");
        DEFAULT_BOSS_BAR_EXCLUDES = Collections.unmodifiableSet(excludes);
        BOSS_BAR_EXCLUDES = DEFAULT_BOSS_BAR_EXCLUDES;
    }

    private BossTable() {
    }
}
