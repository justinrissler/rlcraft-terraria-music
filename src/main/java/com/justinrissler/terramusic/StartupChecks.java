package com.justinrissler.terramusic;

import com.justinrissler.terramusic.client.BiomeGroup;
import com.justinrissler.terramusic.client.BossTable;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * After all mods have registered, checks every boss ID and biome override against the game's own
 * registries, and logs which ones don't exist (typos or a mod that isn't installed). Also writes every
 * registered mob ID to {@code config/terramusic/entity-ids.txt} for mapping more bosses.
 */
public final class StartupChecks {

    public static void run(File configDir) {
        List<String> missing = new ArrayList<>();
        int found = 0;
        for (String id : BossTable.BOSSES.keySet()) {
            if (ForgeRegistries.ENTITIES.containsKey(new ResourceLocation(id))) {
                found++;
            } else {
                missing.add(id);
            }
        }
        TerraMusic.LOGGER.info("Boss table: {} of {} mob IDs exist in this game", found, BossTable.BOSSES.size());
        for (String id : missing) {
            TerraMusic.LOGGER.warn("Boss table: mob ID '{}' doesn't exist in this game (typo, or mod not installed)", id);
        }

        for (Map.Entry<String, BiomeGroup> e : BiomeGroup.overrides().entrySet()) {
            if (e.getKey().endsWith(":*")) {
                continue; // whole-mod wildcard
            }
            if (!ForgeRegistries.BIOMES.containsKey(new ResourceLocation(e.getKey()))) {
                TerraMusic.LOGGER.warn("Biome override: biome '{}' doesn't exist in this game", e.getKey());
            }
        }

        writeBiomeGroups(configDir);

        File out = new File(new File(configDir, "terramusic"), "entity-ids.txt");
        out.getParentFile().mkdirs();
        try (PrintWriter w = new PrintWriter(out, StandardCharsets.UTF_8.name())) {
            w.println("# Every mob/entity ID registered in this game, written by Terra Music at startup.");
            for (ResourceLocation id : new TreeSet<>(ForgeRegistries.ENTITIES.getKeys())) {
                String s = id.toString();
                String slot = BossTable.BOSSES.get(s);
                w.println(slot == null ? s : s + "    <- boss: " + slot);
            }
        } catch (IOException e) {
            TerraMusic.LOGGER.warn("Couldn't write {}", out, e);
        }
    }

    /** Writes every biome and the music group it falls into, and logs the Eerie ones. */
    private static void writeBiomeGroups(File configDir) {
        Map<BiomeGroup, List<String>> byGroup = new java.util.EnumMap<>(BiomeGroup.class);
        for (Biome biome : ForgeRegistries.BIOMES.getValuesCollection()) {
            ResourceLocation id = biome.getRegistryName();
            if (id == null) {
                continue;
            }
            BiomeGroup group;
            try {
                group = BiomeGroup.of(biome);
            } catch (RuntimeException e) {
                continue;
            }
            byGroup.computeIfAbsent(group, g -> new ArrayList<>()).add(id.toString());
        }
        List<String> eerie = byGroup.get(BiomeGroup.EERIE);
        TerraMusic.LOGGER.info("Eerie biomes: {}", eerie == null ? "none" : String.join(", ", eerie));

        File out = new File(new File(configDir, "terramusic"), "biome-groups.txt");
        out.getParentFile().mkdirs();
        try (PrintWriter w = new PrintWriter(out, StandardCharsets.UTF_8.name())) {
            w.println("# Every biome and the music group it uses on the surface, written by Terra Music at startup.");
            for (Map.Entry<BiomeGroup, List<String>> e : byGroup.entrySet()) {
                w.println();
                w.println("[" + e.getKey().name().toLowerCase() + "]");
                List<String> ids = new ArrayList<>(e.getValue());
                java.util.Collections.sort(ids);
                for (String id : ids) {
                    w.println(id);
                }
            }
        } catch (IOException e) {
            TerraMusic.LOGGER.warn("Couldn't write {}", out, e);
        }
    }

    private StartupChecks() {
    }
}
