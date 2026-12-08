package com.quackers29.businesscraft.debug.production;

import java.util.Map;
import java.util.Set;

/**
 * The vanilla biome tags a headless run needs, so {@code #tag} rows in {@code biomes.csv} match as they do on
 * a server. Only the tags the bundled files use; extend it when a row names a new one.
 */
final class SimBiomeTags {
    private static final String FOREST = "minecraft:is_forest";
    private static final String TAIGA = "minecraft:is_taiga";
    private static final String MOUNTAIN = "minecraft:is_mountain";
    private static final String HILL = "minecraft:is_hill";

    static final Map<String, Set<String>> VANILLA = Map.ofEntries(
            Map.entry("minecraft:forest", Set.of(FOREST)),
            Map.entry("minecraft:badlands", Set.of("minecraft:is_badlands")),
            Map.entry("minecraft:flower_forest", Set.of(FOREST)),
            Map.entry("minecraft:birch_forest", Set.of(FOREST)),
            Map.entry("minecraft:old_growth_birch_forest", Set.of(FOREST)),
            Map.entry("minecraft:dark_forest", Set.of(FOREST)),
            Map.entry("minecraft:taiga", Set.of(TAIGA)),
            Map.entry("minecraft:old_growth_pine_taiga", Set.of(TAIGA)),
            Map.entry("minecraft:old_growth_spruce_taiga", Set.of(TAIGA)),
            Map.entry("minecraft:snowy_taiga", Set.of(TAIGA)),
            Map.entry("minecraft:grove", Set.of(FOREST, MOUNTAIN)),
            Map.entry("minecraft:meadow", Set.of(MOUNTAIN)),
            Map.entry("minecraft:snowy_slopes", Set.of(MOUNTAIN)),
            Map.entry("minecraft:frozen_peaks", Set.of(MOUNTAIN)),
            Map.entry("minecraft:jagged_peaks", Set.of(MOUNTAIN)),
            Map.entry("minecraft:stony_peaks", Set.of(MOUNTAIN)),
            Map.entry("minecraft:cherry_grove", Set.of(MOUNTAIN)),
            Map.entry("minecraft:windswept_hills", Set.of(HILL)),
            Map.entry("minecraft:windswept_gravelly_hills", Set.of(HILL)),
            Map.entry("minecraft:windswept_forest", Set.of(HILL)));

    private SimBiomeTags() {
    }
}
