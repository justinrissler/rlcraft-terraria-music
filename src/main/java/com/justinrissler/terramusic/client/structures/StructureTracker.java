package com.justinrissler.terramusic.client.structures;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Turns raw per-scan detections into a steady structure state:
 * <ul>
 *   <li>A new structure has to be seen {@link #ENTER_SCANS} scans in a row before it takes over, and the
 *   current one is kept until it's been missing for {@link #EXIT_SCANS} scans, so walking along a dungeon
 *   wall or past a window doesn't flicker.</li>
 *   <li>Dungeon-like areas are remembered (per dimension), so clearing a dungeon's spawners doesn't end
 *   its music while you're still inside, as long as its blocks are still around. They're saved per world
 *   (see {@link #exportZones} / {@link #importZones}), so they survive leaving and rejoining.</li>
 * </ul>
 * Pure (no Minecraft calls), for testing.
 */
public final class StructureTracker {

    static final int ENTER_SCANS = 2;
    static final int EXIT_SCANS = 3;
    static final int ZONE_RADIUS = 20;
    static final int ZONE_HEIGHT = 10;
    static final int MAX_ZONES = 1024;

    private static final class Zone {
        final int dimension;
        final int x;
        final int y;
        final int z;
        final String slot;
        final String reason;

        Zone(int dimension, int x, int y, int z, String slot, String reason) {
            this.dimension = dimension;
            this.x = x;
            this.y = y;
            this.z = z;
            this.slot = slot;
            this.reason = reason;
        }

        boolean contains(int dim, int px, int py, int pz) {
            return dim == dimension && Math.abs(px - x) <= ZONE_RADIUS && Math.abs(pz - z) <= ZONE_RADIUS
                    && Math.abs(py - y) <= ZONE_HEIGHT;
        }
    }

    /** A remembered zone as saved to disk (plain fields for Gson). */
    public static final class SavedZone {
        public int dimension;
        public int x;
        public int y;
        public int z;
        public String slot;
        public String reason;
    }

    private final Deque<Zone> zones = new ArrayDeque<>();
    private boolean zonesChanged;
    private String current;
    private String currentReason;
    private String candidate;
    private int candidateScans;
    private int missingScans;

    /**
     * One scan's worth of evidence.
     *
     * @param recComplexNames structure names from the singleplayer reader (may be empty)
     * @param match           the block/spawner classification, or null
     * @param structureBlocksNearby whether dungeon-ish or themed blocks are still around (for remembered zones)
     */
    public void update(int dimension, int x, int y, int z, List<String> recComplexNames,
                       StructureClassifier.Match match, boolean structureBlocksNearby) {
        String slot = null;
        String reason = null;

        // 1. Named Recurrent Complex structures (singleplayer)
        for (String name : recComplexNames) {
            String s = StructureNames.slotFor(name);
            if (s != null && (slot == null || rank(s) > rank(slot))) {
                slot = s;
                reason = "Recurrent Complex structure " + name;
            }
        }
        // 2. Blocks and spawners
        if (match != null && (slot == null || rank(match.slot) > rank(slot))) {
            slot = match.slot;
            reason = match.reason;
            if (match.rememberable) {
                remember(dimension, x, y, z, match.slot, match.reason);
            }
        }
        // 3. A dungeon we found earlier this session, if its blocks are still around
        if (slot == null && structureBlocksNearby) {
            for (Zone zone : zones) {
                if (zone.contains(dimension, x, y, z)) {
                    slot = zone.slot;
                    reason = zone.reason + " (remembered)";
                    break;
                }
            }
        }
        debounce(slot, reason);
    }

    private void debounce(String slot, String reason) {
        if (slot != null && slot.equals(current)) {
            currentReason = reason;
            missingScans = 0;
            candidate = null;
            candidateScans = 0;
            return;
        }
        if (slot != null) {
            if (slot.equals(candidate)) {
                candidateScans++;
            } else {
                candidate = slot;
                candidateScans = 1;
            }
            if (candidateScans >= ENTER_SCANS) {
                current = slot;
                currentReason = reason;
                candidate = null;
                candidateScans = 0;
                missingScans = 0;
                return;
            }
        } else {
            candidate = null;
            candidateScans = 0;
        }
        if (current != null && ++missingScans >= EXIT_SCANS) {
            current = null;
            currentReason = null;
            missingScans = 0;
        }
    }

    private void remember(int dimension, int x, int y, int z, String slot, String reason) {
        for (Zone zone : zones) {
            if (zone.slot.equals(slot) && zone.contains(dimension, x, y, z)
                    && Math.abs(zone.x - x) <= ZONE_RADIUS / 2 && Math.abs(zone.z - z) <= ZONE_RADIUS / 2) {
                return; // already covered well enough
            }
        }
        zones.addFirst(new Zone(dimension, x, y, z, slot, reason));
        while (zones.size() > MAX_ZONES) {
            zones.removeLast();
        }
        zonesChanged = true;
    }

    /** Remembered zones, newest first, for saving. */
    public List<SavedZone> exportZones() {
        List<SavedZone> out = new ArrayList<>(zones.size());
        for (Zone zone : zones) {
            SavedZone s = new SavedZone();
            s.dimension = zone.dimension;
            s.x = zone.x;
            s.y = zone.y;
            s.z = zone.z;
            s.slot = zone.slot;
            s.reason = zone.reason;
            out.add(s);
        }
        return out;
    }

    /** Adds saved zones (newest first) behind any found since joining. Bad entries are skipped. */
    public void importZones(List<SavedZone> saved) {
        if (saved == null) {
            return;
        }
        for (SavedZone s : saved) {
            if (s != null && s.slot != null && !s.slot.isEmpty() && zones.size() < MAX_ZONES) {
                zones.addLast(new Zone(s.dimension, s.x, s.y, s.z, s.slot, s.reason == null ? s.slot : s.reason));
            }
        }
    }

    /** True once after a zone was added (so the caller saves). */
    public boolean takeZonesChanged() {
        boolean changed = zonesChanged;
        zonesChanged = false;
        return changed;
    }

    /** Named/specific structures beat generic ones; towns rank lowest. */
    static int rank(String slot) {
        switch (slot) {
            case "nether_city":
            case "end_megacity":
            case "aberrant":
            case "lihzahrd":
            case "eerie":
                return 4;
            case "dungeon":
                return 3;
            case "gem_cave":
            case "spider_cave":
            case "ice_ug":
                return 2;
            case StructureNames.TOWN:
                return 1;
            default:
                return 0;
        }
    }

    /** The current structure slot (or {@link StructureNames#TOWN}), or null. */
    public String current() {
        return current;
    }

    public String currentReason() {
        return currentReason;
    }

    public void reset() {
        current = null;
        currentReason = null;
        candidate = null;
        candidateScans = 0;
        missingScans = 0;
    }

    /** Forget remembered dungeons (e.g. switching worlds or servers). */
    public void forgetZones() {
        zones.clear();
        zonesChanged = false;
    }
}
