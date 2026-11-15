package com.justinrissler.terramusic.client;

import net.minecraft.util.ResourceLocation;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.common.BiomeDictionary;
import net.minecraftforge.common.BiomeDictionary.Type;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/** Terraria-style biome families that pick the music. */
public enum BiomeGroup {
    EVIL, EERIE, SNOW, DESERT, JUNGLE, MUSHROOM, OCEAN, DEFAULT;

    /** Registry-name overrides, checked before the Forge biome tags. Moves to the JSON config in phase 6. */
    static final Map<String, BiomeGroup> OVERRIDES;

    static {
        Map<String, BiomeGroup> m = new HashMap<>();
        m.put("srparasites:biome_parasite", EVIL);
        m.put("iceandfire:glacier", SNOW);
        OVERRIDES = Collections.unmodifiableMap(m);
    }

    public static Map<String, BiomeGroup> overrides() {
        return OVERRIDES;
    }

    public static BiomeGroup of(Biome biome) {
        ResourceLocation id = biome.getRegistryName();
        if (id != null) {
            BiomeGroup override = OVERRIDES.get(id.toString());
            if (override != null) {
                return override;
            }
            if ("defiledlands".equals(id.getNamespace())) {
                return EVIL;
            }
        }
        // Forge's "spooky" tag: vanilla's Dark Forest, plus any mod biome tagged that way
        if (BiomeDictionary.hasType(biome, Type.SPOOKY)) {
            return EERIE;
        }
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
