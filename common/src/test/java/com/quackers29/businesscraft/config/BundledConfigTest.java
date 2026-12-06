package com.quackers29.businesscraft.config;

import com.quackers29.businesscraft.production.ProductionRegistry;
import com.quackers29.businesscraft.production.UpgradeRegistry;
import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.testutil.ProductionTestEnv;
import com.quackers29.businesscraft.world.BiomeRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Review item E1: the CSV files shipped in the jar are exactly what a fresh install gets, and
 * they must pass validation with zero warnings. This would have caught the unknown
 * {@code border_basic} starting node in biomes.csv.
 */
class BundledConfigTest {

    @TempDir
    Path tempDir;

    private ProductionTestEnv env;

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @BeforeEach
    void setUp() {
        env = ProductionTestEnv.install(tempDir);
    }

    @AfterEach
    void tearDown() {
        env.close();
    }

    @Test
    void freshInstall_bundledCsvsLoadWithZeroWarnings() {
        env.loadBundledRegistries();
        ConfigValidator.validate();

        assertEquals(java.util.List.of(), ValidationReport.current().lines(), "bundled CSVs must be warning-free");
    }

    @Test
    void aBiomeOnTwoRowsIsWarned() throws Exception {
        env.loadBundledRegistries();
        Files.writeString(env.businesscraftDir().resolve("biomes.csv"), "biome_ids,display_name,effects\n"
                + "#minecraft:is_forest,Forest,input:farming:wu:1.25\n"
                + "minecraft:plains,Plains,\n"
                + "#minecraft:is_forest,Forest again,input:farming:wu:1.5\n");
        ValidationReport.reset();
        com.quackers29.businesscraft.world.BiomeEffects.load();

        assertTrue(ValidationReport.current().lines().stream().anyMatch(l -> l.contains("is also on line 2")),
                ValidationReport.current().lines().toString());
    }

    @Test
    void freshInstall_writesEveryCsvFromTheJar() {
        env.loadBundledRegistries();

        for (String name : java.util.List.of("items.csv", "productions.csv", "upgrades.csv", "biomes.csv",
                "tourist_trades.csv")) {
            assertTrue(Files.exists(env.businesscraftDir().resolve(name)), name + " should be installed");
        }
    }

    @Test
    void freshInstall_hasTheDesignedRecipesAndNodes() {
        env.loadBundledRegistries();

        assertEquals(17, ProductionRegistry.getFileRecipes().size());
        assertEquals(4, com.quackers29.businesscraft.production.NeedsRegistry.getAll().size());
        assertEquals(21, ProductionRegistry.getAll().size(), "needs run as recipes too");
        assertEquals(23, UpgradeRegistry.getAll().size());
        // tourism generation depends on this recipe existing
        assertNotNull(ProductionRegistry.get("tourism"));
        assertNotNull(ProductionRegistry.get("taxes"));
        assertNotNull(ProductionRegistry.get("work_unit_production"));
        assertNotNull(UpgradeRegistry.get("basic_settlement"));
        assertNull(UpgradeRegistry.get("basic_taxes"), "stale fallback id must be gone");
        assertNull(ProductionRegistry.get("basic_farming"), "stale fallback id must be gone");
    }

    @Test
    void freshInstall_everyBiomeKitStartsWithBasicSettlement() {
        env.loadBundledRegistries();

        assertFalse(BiomeRegistry.getAllKits().isEmpty());
        for (BiomeRegistry.BiomeKit kit : BiomeRegistry.getAllKits()) {
            assertTrue(kit.startingNodes.contains("basic_settlement"), kit.variantId);
        }
    }

    @Test
    void popCapUpgrade_needsNoTouristArrivals() {
        env.loadBundledRegistries();

        assertEquals(java.util.List.of("planks", "bricks", "money"), UpgradeRegistry.get("pop_cap_upgrade").getCosts()
                .stream().map(cost -> cost.resourceId).toList());
    }

    @Test
    void farming_needsWorkUnits_andEverySettlementMakesThem() {
        env.loadBundledRegistries();

        assertTrue(ProductionRegistry.get("farming").getInputs().stream()
                .anyMatch(input -> input.resourceId.equals("wu")), "farming must not make food for free");
        assertEquals(java.util.List.of("wu"), UpgradeRegistry.get("farming_basic").getCosts().stream()
                .map(cost -> cost.resourceId).toList());
        var settlement = UpgradeRegistry.get("basic_settlement").getEffects();
        for (String effect : java.util.List.of("work_unit_production", "wu_cap", "farming_basic")) {
            assertTrue(settlement.stream().anyMatch(e -> e.getTarget().equals(effect)), effect);
        }
    }

    @Test
    void bundledToml_hasNoDeadTickIntervalAndCommentsAboveKeys() throws Exception {
        String toml = new String(BundledConfigTest.class
                .getResourceAsStream("/assets/businesscraft/config/businesscraft.toml").readAllBytes());
        String production = toml.substring(toml.indexOf("[production]"), toml.indexOf("[trading]"));
        assertFalse(production.contains("tickInterval = 100"), "production.tickInterval was dead and is removed");
        assertTrue(production.contains("dailyTickInterval"));

        String research = toml.substring(toml.indexOf("[research]"), toml.indexOf("[jade]"));
        assertTrue(research.indexOf('#') < research.indexOf("enabled"), "research comment must sit above the key");
    }
}
