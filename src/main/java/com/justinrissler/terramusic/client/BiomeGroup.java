package com.justinrissler.terramusic.client;

import net.minecraft.util.ResourceLocation;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.common.BiomeDictionary;
import net.minecraftforge.common.BiomeDictionary.Type;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** Terraria-style biome families that pick the music. */
public enum BiomeGroup {
    EVIL, EERIE, HALLOW, SNOW, DESERT, JUNGLE, MUSHROOM, OCEAN, DEFAULT;

    /**
     * Default biome overrides, checked before the Forge biome tags. Keys are biome IDs, or
     * {@code namespace:*} for every biome from a mod.
     */
    public static final Map<String, BiomeGroup> DEFAULT_OVERRIDES;

    /** Active overrides (from the config {@code biomeGroups}). */
    private static volatile Map<String, BiomeGroup> overrides;

    static {
        Map<String, BiomeGroup> m = new LinkedHashMap<>();
        m.put("defiledlands:*", EVIL);
        m.put("srparasites:biome_parasite", EVIL);
        m.put("iceandfire:glacier", SNOW);
        m.put("minecraft:mutated_forest", HALLOW); // Flower Forest: the pack's prettiest, rarest biome
        DEFAULT_OVERRIDES = Collections.unmodifiableMap(m);
        overrides = DEFAULT_OVERRIDES;
    }

    public static Map<String, BiomeGroup> overrides() {
        return overrides;
    }

    public static void setOverrides(Map<String, BiomeGroup> map) {
        overrides = Collections.unmodifiableMap(new LinkedHashMap<>(map));
    }

    /** Parses a group name from the config ("evil", "Snow", ...), or null if unknown. */
    public static BiomeGroup parse(String name) {
        if (name == null) {
            return null;
        }
        try {
            return valueOf(name.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public static BiomeGroup of(Biome biome) {
        ResourceLocation id = biome.getRegistryName();
        if (id != null) {
            Map<String, BiomeGroup> o = overrides;
            BiomeGroup override = o.get(id.toString());
            if (override == null) {
                override = o.get(id.getNamespace() + ":*");
            }
            if (override != null) {
                return override;
            }
        }
        // No biome is Eerie by default (Forge's "spooky" tag is only the Dark Forest, which keeps normal
        // music); EERIE is there for config overrides. Eerie comes from structures instead.
        if (BiomeDictionary.hasType(biome, Type.MUSHROOM)) {
            return MUSHROOM;
        }
        if (BiomeDictionary.hasType(biome, Type.SNOWY)) {
            return SNOW;
        }
        if (BiomeDictionary.hasType(biome, Type.JUNGLE)) {
            return JUNGLE;
        }
        if (BiomeDictionary.hasType(biome, Type.OCEAN) || BiomeDictionary.hasType(biome, Type.BEACH)) {
            return OCEAN;
        }
        if (BiomeDictionary.hasType(biome, Type.MESA)
                || (BiomeDictionary.hasType(biome, Type.SANDY) && BiomeDictionary.hasType(biome, Type.HOT))) {
            return DESERT;
        }
        return DEFAULT;
    }
}
