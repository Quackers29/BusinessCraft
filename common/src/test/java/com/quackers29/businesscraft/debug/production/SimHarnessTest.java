package com.quackers29.businesscraft.debug.production;

import com.quackers29.businesscraft.world.BiomeRegistry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pieces of the headless production run: CSV overrides and the biome tag table. */
class SimHarnessTest {
    @TempDir
    Path temp;

    @Test
    void aCsvOverrideKeyMayNameARowWithColons() {
        assertArrayEquals(new String[] {"productions.csv", "taxes", "outputs"},
                SimOverrides.splitCsvKey("csv:productions.csv:taxes:outputs"));
        assertArrayEquals(new String[] {"biomes.csv", "minecraft:plains", "weight"},
                SimOverrides.splitCsvKey("csv:biomes.csv:minecraft:plains:weight"));
        assertArrayEquals(new String[] {"biomes.csv", "#minecraft:is_forest", "weight"},
                SimOverrides.splitCsvKey("csv:biomes.csv:#minecraft:is_forest:weight"));
        for (String bad : List.of("csv:biomes.csv", "csv:biomes.csv:weight", "csv::row:col", "csv:file:row:")) {
            assertThrows(IllegalArgumentException.class, () -> SimOverrides.splitCsvKey(bad), bad);
        }
    }

    @Test
    void aCsvOverrideChangesTheRowWithAColonInItsId() throws Exception {
        Path csv = temp.resolve("biomes.csv");
        Files.writeString(csv, "biome_ids,variant,weight\nminecraft:plains,farming,50\n#minecraft:is_forest,lumber,70\n",
                StandardCharsets.UTF_8);
        SimOverrides.applyCsv(temp, Map.of("csv:biomes.csv:#minecraft:is_forest:weight", "5"));

        List<String> lines = Files.readAllLines(csv, StandardCharsets.UTF_8);
        assertEquals("minecraft:plains,farming,50", lines.get(1));
        assertEquals("#minecraft:is_forest,lumber,5", lines.get(2));
    }

    @Test
    void theTagTableAnswersVanillaTagsAndCanBeCleared() {
        try {
            BiomeRegistry.useTagTable(SimBiomeTags.VANILLA);
            assertTrue(BiomeRegistry.isInTag("minecraft:taiga", "#minecraft:is_taiga"));
            assertFalse(BiomeRegistry.isInTag("minecraft:taiga", "#minecraft:is_forest"));
            assertTrue(BiomeRegistry.isInTag("minecraft:forest", "#minecraft:is_forest"));
            assertTrue(BiomeRegistry.isInTag("minecraft:stony_peaks", "minecraft:is_mountain"));
            assertFalse(BiomeRegistry.isInTag("minecraft:plains", "#minecraft:is_forest"));
        } finally {
            BiomeRegistry.useTagTable(null);
        }
        assertFalse(BiomeRegistry.isInTag("minecraft:taiga", "#minecraft:is_taiga"));
    }
}
