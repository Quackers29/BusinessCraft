package com.quackers29.businesscraft.config;

import com.quackers29.businesscraft.data.parsers.DataParser.ResourceAmount;
import com.quackers29.businesscraft.data.parsers.Effect;
import com.quackers29.businesscraft.production.ProductionRecipe;
import com.quackers29.businesscraft.production.NeedsRegistry;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.components.TownUpgradeComponent;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;
import com.quackers29.businesscraft.production.ProductionRegistry;
import com.quackers29.businesscraft.production.UpgradeNode;
import com.quackers29.businesscraft.production.UpgradeRegistry;
import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.testutil.ProductionTestEnv;
import com.quackers29.businesscraft.world.BiomeRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/** The numbers in the bundled CSVs: every cost fits in storage, and the default pace is slow. */
class BundledBalanceTest {
    /** Levels of an endless upgrade that must be payable without any storage upgrade. */
    private static final int ENDLESS_LEVELS_AT_BASE_CAP = 10;

    @TempDir
    Path tempDir;

    private ProductionTestEnv env;

    @TestFactory
    Stream<DynamicTest> recipeAmountsAtDifferentTownSizes() {
        return ProductionRegistry.getAll().stream().flatMap(recipe -> NeedsRegistry.variants(recipe).stream())
                .map(recipe -> DynamicTest.dynamicTest(recipe.getId() + " " + recipe.getDisplayName(), () -> {
                    for (int population : List.of(1, 5, 100, 1000)) {
                        Town town = new Town(new UUID(0, population), BlockPos.ZERO, "Probe");
                        town.getUpgrades().unlockNode("basic_settlement");
                        town.setPopulation(population);
                        town.setHappiness(80);
                        var production = town.getProduction();
                        float minutes = production.getCycleMinutes(recipe);
                        assertTrue(Float.isFinite(minutes) && minutes > 0, "cycle at " + population);
                        for (ResourceAmount input : recipe.getInputs()) {
                            float amount = production.resolveInputAmount(recipe, input);
                            assertTrue(Float.isFinite(amount) && amount >= 0, input.resourceId + " at " + population);
                        }
                        for (ResourceAmount output : recipe.getOutputs()) {
                            float amount = production.resolveOutputAmount(recipe, output);
                            assertTrue(Float.isFinite(amount) && amount >= 0, output.resourceId + " at " + population);
                        }
                    }
                }));
    }

    @TestFactory
    Stream<DynamicTest> eachUpgradeChargesExactlyOnceAndHonoursItsLimit() {
        return UpgradeRegistry.getAll().stream().map(node -> DynamicTest.dynamicTest(node.getId(), () -> {
            Town town = new Town(new UUID(0, 1), BlockPos.ZERO, "Research");
            var upgrades = town.getUpgrades();
            String id = node.getId();
            Map<String, Integer> prerequisites = new TreeMap<>();
            for (String pre : node.getPrereqNodes()) {
                if (UpgradeNode.isBiomePrereq(pre)) {
                    town.setBiome(pre.substring(UpgradeNode.BIOME_PREREQ.length()));
                } else {
                    assertNotNull(UpgradeRegistry.get(pre), pre);
                    prerequisites.put(pre, 1);
                }
            }
            // Install prerequisites directly so a grant cannot pre-unlock the node under test.
            upgrades.restore(prerequisites, null, 0, 0, Map.of());
            upgrades.refreshModifiers();
            int limit = node.isRepeatable() ? node.getMaxRepeats() : 1;
            int levels = limit == -1 ? 5 : Math.min(limit, 10);
            for (int level = 1; level <= levels; level++) {
                var costs = upgrades.getUpgradeCost(id);
                for (ResourceAmount cost : costs) {
                    assertFalse(TownUpgradeComponent.isRequirement(cost.resourceId),
                            "Provide a non-consumed requirement fixture for " + cost.resourceId);
                    setStock(town, cost.resourceId, (long) cost.amount);
                }
                for (ResourceAmount missing : costs) {
                    if (missing.amount > 0) {
                        setStock(town, missing.resourceId, (long) missing.amount - 1);
                        upgrades.startResearch(id);
                        assertNull(upgrades.getCurrentResearchNode(), missing.resourceId);
                        setStock(town, missing.resourceId, (long) missing.amount);
                        for (ResourceAmount untouched : costs) {
                            assertEquals(untouched.amount, town.getStock(untouched.resourceId));
                        }
                    }
                }
                upgrades.startResearch(id);
                assertEquals(id, upgrades.getCurrentResearchNode());
                for (ResourceAmount cost : costs) {
                    assertEquals(0f, town.getStock(cost.resourceId), cost.resourceId);
                }
                upgrades.completeResearch();
                upgrades.completeResearch();
                assertEquals(level, upgrades.getUpgradeLevel(id));
            }
            if (limit == levels) {
                var costs = upgrades.getUpgradeCost(id);
                costs.forEach(cost -> setStock(town, cost.resourceId, (long) cost.amount));
                upgrades.startResearch(id);
                assertNull(upgrades.getCurrentResearchNode());
                costs.forEach(cost -> assertEquals(cost.amount, town.getStock(cost.resourceId)));
            }
        }));
    }

    private static void setStock(Town town, String resource, long amount) {
        if ("wu".equals(resource)) {
            town.setWorkUnits(amount);
        } else {
            town.addResource(resource, amount - town.getResourceCount(resource));
        }
    }

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @BeforeEach
    void setUp() {
        env = ProductionTestEnv.install(tempDir);
        env.loadBundledRegistries();
    }

    @AfterEach
    void tearDown() {
        env.close();
    }

    /** What a town has with nothing but its settlement: the least room any cost can meet. */
    private static float baseCap(String resource) {
        String stat = resource.equals("wu") ? "wu_cap" : "storage_cap_all";
        float cap = 0f;
        for (Effect effect : UpgradeRegistry.get("basic_settlement").getEffects()) {
            if (effect.getTarget().equals(stat)) {
                cap += effect.getValue();
            }
        }
        return cap;
    }

    @Test
    void noUpgradeCostExceedsTheStorageCap() {
        List<String> tooDear = new ArrayList<>();
        for (UpgradeNode node : UpgradeRegistry.getAll()) {
            if (node.getCosts() == null) {
                continue;
            }
            int levels = node.getMaxRepeats() == -1 ? ENDLESS_LEVELS_AT_BASE_CAP : node.getMaxRepeats();
            for (int level = 0; level < levels; level++) {
                for (ResourceAmount cost : node.getCosts()) {
                    double amount = Math.ceil(cost.amount * Math.pow(node.getCostMultiplier(), level));
                    if (amount > baseCap(cost.resourceId)) {
                        tooDear.add(node.getId() + " level " + (level + 1) + ": " + cost.resourceId + " " + amount);
                    }
                }
            }
        }
        assertEquals(List.of(), tooDear);
    }

    @Test
    void recipeBatchesAndStartingStockFitTheStorageCap() {
        for (ProductionRecipe recipe : ProductionRegistry.getAll()) {
            for (ResourceAmount input : recipe.getInputs()) {
                if (input.amount > 0) {
                    assertTrue(input.amount <= baseCap(input.resourceId), recipe.getId() + " " + input.resourceId);
                }
            }
        }
        for (BiomeRegistry.BiomeKit kit : BiomeRegistry.getAllKits()) {
            for (String resource : List.of("food", "wood", "money")) {
                assertTrue(kit.startingValues.getOrDefault(resource, 0f) <= baseCap(resource),
                        kit.variantId + " " + resource);
            }
        }
    }

    @Test
    void defaultTimingsAreRealMinutes() {
        for (ProductionRecipe recipe : ProductionRegistry.getAll()) {
            assertTrue(recipe.getBaseCycleTimeMinutes() >= 1f, recipe.getId());
        }
        for (UpgradeNode node : UpgradeRegistry.getAll()) {
            if (node.getCosts() != null && !node.getCosts().isEmpty()) {
                assertTrue(node.getResearchMinutes() >= 20f, node.getId() + " takes at least an in-game day");
            }
        }
    }
}
