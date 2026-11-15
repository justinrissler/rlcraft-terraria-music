package com.justinrissler.terramusic.tracks;

import org.apache.logging.log4j.Logger;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Slot name → {@link Playlist}, resolved against a {@link TrackCatalog}. Immutable. */
public final class SlotTable {

    private final Map<String, Playlist> slots;

    private SlotTable(Map<String, Playlist> slots) {
        this.slots = Collections.unmodifiableMap(slots);
    }

    public static SlotTable empty() {
        return new SlotTable(new LinkedHashMap<>());
    }

    public static SlotTable build(Map<String, List<String>> definition, TrackCatalog catalog, Logger log) {
        Map<String, Playlist> slots = new LinkedHashMap<>();
        for (Map.Entry<String, List<String>> e : definition.entrySet()) {
            List<Track> tracks = new ArrayList<>();
            for (String key : e.getValue()) {
                Track track = catalog.get(key);
                if (track == null) {
                    log.warn("Slot '{}': no track with key '{}' in the music folder", e.getKey(), key);
                } else {
                    tracks.add(track);
                }
            }
            if (tracks.isEmpty()) {
                log.warn("Slot '{}' has no playable tracks and will be silent", e.getKey());
            } else {
                slots.put(e.getKey(), new Playlist(tracks));
            }
        }
        return new SlotTable(slots);
    }

    /** The playlist for a slot, or null if the slot is unknown or has no tracks. */
    public Playlist get(String slot) {
        return slot == null ? null : slots.get(slot);
    }

    public Map<String, Playlist> all() {
        return slots;
    }
}
