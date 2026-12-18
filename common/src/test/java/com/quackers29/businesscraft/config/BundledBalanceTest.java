package com.quackers29.businesscraft.config;

import com.quackers29.businesscraft.data.parsers.DataParser.ResourceAmount;
import com.quackers29.businesscraft.data.codec.TownCodec;
import com.quackers29.businesscraft.data.parsers.Effect;
import com.quackers29.businesscraft.production.ProductionRecipe;
import com.quackers29.businesscraft.production.NeedsRegistry;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.components.TownUpgradeComponent;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Tag;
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

/** Discover gameplay rules from the bundled data. Keep provisional balance targets separately selectable. */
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
        return UpgradeRegistry.getAll().stream().map(node -> DynamicTest.dynamicTest(node.getId(), () -> verifyUpgrade(node)));
    }

    @Test
    void futureUpgradeCanMixPaymentWithNonConsumableRequirements() throws Exception {
        env.writeCsv("upgrades.csv",
                "node_id,category,display_name,repeat,prereq_nodes,benefit_description,research_minutes,required_items,effects\n"
                + "mixed,test,Mixed,max=2;cost=2;benefit=1,,Probe,1,"
                + "wood:10;pop:4;happiness:30;tourist:3;tourism:8;tourism_dist:450,stat:happiness:5\n");
        UpgradeRegistry.load();
        var node = UpgradeRegistry.get("mixed");
        assertNotNull(node);
        assertEquals(6, node.getCosts().size());
        assertEquals(2, node.getMaxRepeats());
        verifyUpgrade(node);
    }

    private static void verifyUpgrade(UpgradeNode node) {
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
            var costs = town.getUpgrades().getUpgradeCost(id);
            for (ResourceAmount absent : costs) {
                if (absent.amount <= 0) continue;
                Town shortTown = fund(town, costs, absent);
                shortTown.getUpgrades().startResearch(id);
                assertNull(shortTown.getUpgrades().getCurrentResearchNode(), absent.resourceId);
                assertStock(shortTown, costs, absent, false);
            }
            town = fund(town, costs, null);
            upgrades = town.getUpgrades();
            upgrades.startResearch(id);
            assertEquals(id, upgrades.getCurrentResearchNode());
            assertStock(town, costs, null, true);
            upgrades.completeResearch();
            upgrades.completeResearch();
            assertEquals(level, upgrades.getUpgradeLevel(id));
        }
        if (limit == levels) {
            // The hypothetical next level is forbidden. Its scaled happiness may exceed the
            // stat's physical limit. Real, attainable levels above still have to fit exactly.
            var costs = town.getUpgrades().getUpgradeCost(id).stream()
                    .map(cost -> "happiness".equals(cost.resourceId) && cost.amount > 100
                            ? new ResourceAmount("happiness", 100) : cost).toList();
            town = fund(town, costs, null);
            town.getUpgrades().startResearch(id);
            assertNull(town.getUpgrades().getCurrentResearchNode());
            assertStock(town, costs, null, false);
        }
    }

    private static Town fund(Town town, List<ResourceAmount> costs, ResourceAmount absent) {
        // Seed cumulative counters through their save representation. A failed attempt gets
        // its own town, so a partial charge or grant cannot be hidden by refilling it.
        var tag = TownCodec.write(town);
        for (ResourceAmount cost : costs) {
            long amount = (long) cost.amount - (cost == absent ? 1 : 0);
            switch (cost.resourceId) {
                case "tourism" -> tag.putLong("totalTouristsArrived", amount);
                case "tourism_dist" -> tag.putDouble("totalTouristDistance", amount);
            }
        }
        town = TownCodec.read(tag);
        for (ResourceAmount cost : costs) {
            int amount = (int) cost.amount - (cost == absent ? 1 : 0);
            String resource = cost.resourceId;
            switch (resource) {
                case "tourism", "tourism_dist" -> { }
                case "tourist" -> {
                    town.setPendingTouristSpawns(0);
                    town.setTouristCount(amount);
                }
                case "pop" -> town.setPopulation(amount);
                case "happiness" -> town.setHappiness(amount - town.getUpgrades().getModifier("happiness")
                        - town.getVisitorCheer());
                case "wu" -> town.setWorkUnits(amount);
                default -> town.addResource(resource, amount - town.getResourceCount(resource));
            }
        }
        assertStock(town, costs, absent, false);
        return town;
    }

    private static void assertStock(Town town, List<ResourceAmount> costs, ResourceAmount absent, boolean paid) {
        for (ResourceAmount cost : costs) {
            boolean requirement = switch (cost.resourceId) {
                case "pop", "happiness", "tourist", "tourism", "tourism_dist" -> true;
                default -> false;
            };
            assertEquals(requirement, TownUpgradeComponent.isRequirement(cost.resourceId), cost.resourceId);
            boolean consumed = paid && !requirement;
            float expected = consumed ? 0 : cost.amount - (cost == absent ? 1 : 0);
            assertEquals(expected, town.getStock(cost.resourceId), 1e-4f, cost.resourceId);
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
    @Tag("balance-policy")
    void noUpgradeCostExceedsTheStorageCap() {
        List<String> tooDear = new ArrayList<>();
        for (UpgradeNode node : UpgradeRegistry.getAll()) {
            if (node.getCosts() == null) {
                continue;
            }
            int levels = node.getMaxRepeats() == -1 ? ENDLESS_LEVELS_AT_BASE_CAP : node.getMaxRepeats();
            for (int level = 0; level < levels; level++) {
                for (ResourceAmount cost : node.getCosts()) {
                    if (TownUpgradeComponent.isRequirement(cost.resourceId)) continue;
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
    @Tag("balance-policy")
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
    @Tag("balance-policy")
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
