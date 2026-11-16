package com.justinrissler.terramusic.client.structures;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Recurrent Complex structure name → slot, by name pattern (checked in order, first match wins). Built from
 * RLCraft's {@code structures/active} list. {@link #TOWN} is a marker resolved to Town Day / Town Night.
 * Unmatched names (loot rooms, decorations, trees, ...) don't affect the music. The active list comes from
 * the JSON config ({@code structures}); these are the defaults.
 */
public final class StructureNames {

    public static final String TOWN = "town";

    /** "If the structure name contains this, play this slot" (an empty slot means "ignore it"). */
    public static final class Rule {
        public String contains;
        public String slot;

        public Rule() {
        }

        public Rule(String contains, String slot) {
            this.contains = contains;
            this.slot = slot == null ? "" : slot;
        }
    }

    public static final List<Rule> DEFAULT_RULES;
    private static volatile List<Rule> rules;

    public static List<Rule> rules() {
        return rules;
    }

    public static void setRules(List<Rule> list) {
        rules = Collections.unmodifiableList(new ArrayList<>(list));
    }

    static {
        List<Rule> r = new ArrayList<>();
        // Ignore building blocks of other structures (loot rooms, decorations, trees)
        r.add(new Rule("_Loot_", null));
        r.add(new Rule("ShivLoot", null));
        r.add(new Rule("Decoration", null));
        r.add(new Rule("Tree_", null));
        // Dimension specials
        r.add(new Rule("NetherCity", "nether_city"));
        r.add(new Rule("End_MegaCity", "end_megacity"));
        // Themed
        r.add(new Rule("MayanTemple", "lihzahrd"));
        // Spooky places
        r.add(new Rule("SpookyHouse", "eerie"));
        r.add(new Rule("CultIsland", "eerie"));
        r.add(new Rule("Defiled_Cult", "eerie"));
        r.add(new Rule("WitchDungeon", "eerie"));
        r.add(new Rule("WitchTower", "eerie"));
        r.add(new Rule("SwampHut", "eerie"));
        r.add(new Rule("NetherPortal", "eerie")); // ruined Nether portals on the overworld surface
        r.add(new Rule("P_Crater", "eerie"));     // netherrack and soul sand crater
        r.add(new Rule("JungleVillage", TOWN));
        // Towns and villages
        r.add(new Rule("PlainsCity", TOWN));
        r.add(new Rule("IceCity", TOWN));
        r.add(new Rule("IslandCity", TOWN));
        r.add(new Rule("SeasidePort", TOWN));
        r.add(new Rule("TownMeridor", TOWN));
        r.add(new Rule("Deqing", TOWN));
        r.add(new Rule("Town", TOWN)); // RLCraft_SmallTown, RLCraft_DesertTown, RLCraft_LargeUndergroundTown
        r.add(new Rule("Village", TOWN));
        r.add(new Rule("FriendlyOutpost", TOWN));
        // Dungeons
        r.add(new Rule("Dungeon", "dungeon"));
        r.add(new Rule("BattleTower", "dungeon"));
        r.add(new Rule("4Towers", "dungeon"));
        r.add(new Rule("ThreeTowers", "dungeon"));
        r.add(new Rule("WizardTower", "dungeon"));
        r.add(new Rule("Stronghold", "dungeon"));
        r.add(new Rule("Cathedral", "dungeon"));
        r.add(new Rule("Temple", "dungeon"));
        r.add(new Rule("Sanctuary", "dungeon"));
        r.add(new Rule("Hideout", "dungeon"));
        r.add(new Rule("SkyCastle", "dungeon"));
        r.add(new Rule("UndergroundRuin", "dungeon"));
        r.add(new Rule("RLCraft_Boss", "dungeon"));
        r.add(new Rule("RLCraft_Basic", "dungeon"));
        r.add(new Rule("RLCraft_Decent", "dungeon"));
        r.add(new Rule("RLCraft_Good", "dungeon"));
        r.add(new Rule("RLCraft_Great", "dungeon"));
        DEFAULT_RULES = Collections.unmodifiableList(r);
        rules = DEFAULT_RULES;
    }

    /** Slot for a structure name, {@link #TOWN}, or null if it doesn't affect the music. */
    public static String slotFor(String structureName) {
        if (structureName == null) {
            return null;
        }
        String lower = structureName.toLowerCase(Locale.ROOT);
        for (Rule rule : rules) {
            if (rule.contains != null && !rule.contains.isEmpty()
                    && lower.contains(rule.contains.toLowerCase(Locale.ROOT))) {
                return rule.slot == null || rule.slot.isEmpty() ? null : rule.slot;
            }
        }
        return null;
    }

    private StructureNames() {
    }
}
