package com.justinrissler.terramusic.client;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Lycanites mob event name → invasion slot, grouped by theme. Per-player variants
 * ({@code _spawner}, {@code _landspawner}, {@code _skyspawner}, {@code _waterspawner}) use their base event.
 * Unknown events fall back to Goblin Army. The active table comes from the JSON config
 * ({@code mobEvents}, {@code mobEventFallback}); these are the defaults.
 */
public final class EventMapping {

    public static final String DEFAULT_FALLBACK = "invasion_goblin";
    public static final Map<String, String> DEFAULT_EVENTS;

    /** Active event → slot (from the config). An empty slot means that event plays no music. */
    public static volatile Map<String, String> EVENTS;
    /** Slot for events not in the table; empty for none. */
    public static volatile String FALLBACK = DEFAULT_FALLBACK;

    static {
        Map<String, String> m = new LinkedHashMap<>();
        // Hordes of beasts and critters → Goblin Army
        put(m, "invasion_goblin", "marchofthegorgomites", "primalfury", "raptorrampage", "reptileruckus",
                "rootriot", "saltytree", "boulderdash", "bladeflurry");
        // Sea and storm → Pirate Invasion
        put(m, "invasion_pirate", "seastorm", "sharknado", "tsunami", "windstorm");
        // Halloween → Pumpkin Moon
        put(m, "invasion_pumpkin", "halloween");
        // Christmas and cold → Frost Moon
        put(m, "invasion_frost", "rudolph", "satanclaws", "wintersgrasp", "subzero");
        // Fire, demons and shadow → Old One's Army
        put(m, "invasion_old_ones", "shadowgames", "hellsfury", "cinderfall", "eruption", "roasting", "dragonsroar");
        // Plague, swarms and venom → Solar Eclipse
        put(m, "invasion_eclipse", "blackplague", "theswarm", "wingedvenom", "arachnophobia");
        // Silly ones → Slime Rain
        put(m, "invasion_slime", "poopparty", "bamstorm");
        // Aberrant aliens → Martian Madness
        put(m, "invasion_martian", "aberrant_assimilation");
        DEFAULT_EVENTS = Collections.unmodifiableMap(m);
        EVENTS = DEFAULT_EVENTS;
    }

    private static void put(Map<String, String> m, String slot, String... events) {
        for (String e : events) {
            m.put(e, slot);
        }
    }

    /** Strips the per-player spawner suffix: {@code halloween_landspawner} → {@code halloween}. */
    public static String baseName(String event) {
        return event.toLowerCase().replaceFirst("_(land|sky|water)?spawner$", "");
    }

    /** The slot for an event, or null for no event (or an event set to play nothing). */
    public static String slotFor(String event) {
        if (event == null || event.isEmpty()) {
            return null;
        }
        String slot = EVENTS.get(baseName(event));
        if (slot == null) {
            slot = FALLBACK;
        }
        return slot == null || slot.isEmpty() ? null : slot;
    }

    private EventMapping() {
    }
}
