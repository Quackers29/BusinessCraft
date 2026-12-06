package com.quackers29.businesscraft.town.components;

import com.quackers29.businesscraft.config.ProductionConfig;
import com.quackers29.businesscraft.data.parsers.DataParser;
import com.quackers29.businesscraft.data.parsers.Effect;
import com.quackers29.businesscraft.production.ProductionRegistry;
import com.quackers29.businesscraft.production.UpgradeRegistry;
import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.testutil.ProductionTestEnv;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.world.BiomeEffects;
import com.quackers29.businesscraft.world.BiomeRegistry;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Economy step 2a: {@code input:} and {@code output:} effects from {@code biomes.csv} and research, recipe groups,
 * biome stat effects and {@code biome:} research requirements.
 */
class RecipeFactorTest {
    private static final String PROD_HEADER =
            "prod_id,display_name,base_cycle_time_minutes,inputs,conditions,outputs,group,max_batches\n";
    private static final String UP_HEADER = "node_id,category,display_name,repeat,prereq_nodes,"
            + "benefit_description,research_minutes,required_items,effects\n";
    private static final String BIOME_HEADER = "biome_ids,display_name,effects\n";
    /** Six coarse steps per cycle, as in TownProductionProcessingTest. */
    private static final String SIX = "0.1";

    @TempDir
    Path tempDir;

    private ProductionTestEnv env;
    private Town town;

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @BeforeEach
    void setUp() throws Exception {
        env = ProductionTestEnv.install(tempDir);
        env.loadBundledItems();
        ProductionConfig.get().minPopForUpkeep = 0;
        BiomeRegistry.useTagTable(Map.of("minecraft:jagged_peaks", java.util.Set.of("minecraft:is_mountain")));
        env.writeCsv("productions.csv", PROD_HEADER
                + "mill,Mill," + SIX + ",wood:4,,planks:4,crafting\n"
                + "farm,Farm," + SIX + ",,,food:4,farming\n");
        ProductionRegistry.load();
        env.writeCsv("upgrades.csv", UP_HEADER
                + "lean,crafting,Lean Milling,max=5;cost=1,,d,0,,input:mill:wood:0.5\n"
                + "deep,mining,Deep Mining,,biome:#minecraft:is_mountain,d,0,,stat:pop_cap:1\n");
        UpgradeRegistry.load();
        biomes("minecraft:plains,Plains,input:#crafting:wood:0.5;output:mill:planks:2;stat:pop_cap:7\n");
        town = new Town(UUID.fromString("55555555-5555-5555-5555-555555555555"), new BlockPos(0, 64, 0), "Factors");
    }

    @AfterEach
    void tearDown() {
        BiomeRegistry.useTagTable(null);
        env.close();
    }

    private void biomes(String rows) throws Exception {
        env.writeCsv("biomes.csv", BIOME_HEADER + rows);
        BiomeEffects.load();
    }

    private void levels(Map<String, Integer> levels) {
        java.util.Map<String, Float> flat = new java.util.HashMap<>(Map.of("storage_cap_all", 1000f, "mill", 1f));
        town.getUpgrades().restore(levels, null, 0f, 0L, flat);
    }

    private void tick(int steps) {
        for (int i = 0; i < steps * CoarseStep.TICKS; i++) {
            town.getProduction().tick();
        }
    }

    // --- parsing ---

    @Test
    void inputAndOutputEffectsParseWithGroupsAndWildcards() {
        List<Effect> effects = DataParser.parseEffects("input:#mining:wu:0.5;output:*:*:1.2");
        assertEquals(Effect.Verb.INPUT, effects.get(0).getVerb());
        assertEquals("#mining", effects.get(0).getTarget());
        assertEquals("wu", effects.get(0).getResource());
        assertEquals(0.5f, effects.get(0).getValue());
        assertEquals(Effect.Verb.OUTPUT, effects.get(1).getVerb());
        assertEquals("*", effects.get(1).getTarget());
        assertEquals("*", effects.get(1).getResource());
        assertTrue(effects.get(1).isRecipeFactor());
    }

    @Test
    void badFactorEffectsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> DataParser.parseEffects("input:mill:wood:-1"));
        assertThrows(IllegalArgumentException.class, () -> DataParser.parseEffects("input:mill:0.5"));
        assertThrows(IllegalArgumentException.class, () -> DataParser.parseEffects("output:#:wood:2"));
    }

    @Test
    void patternsMatchRecipeIdGroupOrAnything() {
        assertTrue(Effect.recipeMatches("mill", "mill", "crafting"));
        assertTrue(Effect.recipeMatches("#crafting", "mill", "crafting"));
        assertTrue(Effect.recipeMatches("*", "mill", ""));
        assertFalse(Effect.recipeMatches("#crafting", "farm", "farming"));
        assertFalse(Effect.recipeMatches("#", "mill", ""));
        assertTrue(Effect.resourceMatches("*", "wood"));
        assertFalse(Effect.resourceMatches("food", "wood"));
    }

    // --- production ---

    @Test
    void noBiomeRowMeansFactorOne() {
        town.setBiome("minecraft:desert");
        assertEquals(1f, town.getUpgrades().recipeFactor(Effect.Verb.INPUT, "mill", "crafting", "wood"));
    }

    @Test
    void biomeFactorsChangeWhatACycleUsesAndMakes() {
        town.setBiome("minecraft:plains");
        levels(Map.of());
        town.addResource("wood", 100);

        tick(6);

        assertEquals(98, town.getResourceCount("wood"), "wood:4 x 0.5");
        assertEquals(8, town.getResourceCount("planks"), "planks:4 x 2");
    }

    @Test
    void researchFactorsStackPerLevelAndMultiplyWithTheBiome() {
        town.setBiome("minecraft:plains");
        levels(Map.of("lean", 2));

        assertEquals(0.125f, town.getUpgrades().recipeFactor(Effect.Verb.INPUT, "mill", "crafting", "wood"),
                1e-6f, "biome 0.5 x research 0.5^2");
        assertEquals(1f, town.getUpgrades().recipeFactor(Effect.Verb.INPUT, "farm", "farming", "wood"));
    }

    @Test
    void factorsNeverLeakIntoTheAdditiveModifiers() {
        town.setBiome("minecraft:plains");
        levels(Map.of("lean", 1));

        assertEquals(1f, town.getUpgrades().getModifier("mill"), "the flat unlock only");
        assertEquals(7f, town.getUpgrades().getModifier("pop_cap"), "biome stat: adds once");
    }

    @Test
    void movingTheTownChangesItsBiomeEffects() {
        town.setBiome("minecraft:plains");
        levels(Map.of());
        assertEquals(7f, town.getUpgrades().getModifier("pop_cap"));

        town.setBiome("minecraft:desert");

        assertEquals(0f, town.getUpgrades().getModifier("pop_cap"));
        assertEquals(1f, town.getUpgrades().recipeFactor(Effect.Verb.OUTPUT, "mill", "crafting", "planks"));
    }

    @Test
    void biomesCannotUnlockRecipes() throws Exception {
        biomes("*,Anywhere,unlock:mill\n");

        assertTrue(BiomeEffects.getAll().get(0).effects().isEmpty());
        assertTrue(com.quackers29.businesscraft.config.ValidationReport.current().lines().stream()
                .anyMatch(l -> l.contains("biomes.csv") && l.contains("cannot unlock")));
    }

    // --- biome: requirements ---

    @Test
    void biomeRequirementFollowsTheTownsBiome() {
        town.setBiome("minecraft:plains");
        assertFalse(town.isUnlocked("biome:#minecraft:is_mountain"));
        assertFalse(town.getUpgrades().isUnlocked("biome:#minecraft:is_mountain"));

        town.setBiome("minecraft:jagged_peaks");
        assertTrue(town.isUnlocked("biome:#minecraft:is_mountain"));
        assertTrue(town.isUnlocked("biome:minecraft:jagged_peaks"));
    }
}
