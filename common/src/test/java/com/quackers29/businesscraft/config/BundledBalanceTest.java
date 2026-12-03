package com.quackers29.businesscraft.config;

import com.quackers29.businesscraft.data.parsers.DataParser.ResourceAmount;
import com.quackers29.businesscraft.data.parsers.Effect;
import com.quackers29.businesscraft.production.ProductionRecipe;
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

import static org.junit.jupiter.api.Assertions.*;

/** The numbers in the bundled CSVs: every cost fits in storage, and the default pace is slow. */
class BundledBalanceTest {
    /** Levels of an endless upgrade that must be payable without any storage upgrade. */
    private static final int ENDLESS_LEVELS_AT_BASE_CAP = 10;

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
