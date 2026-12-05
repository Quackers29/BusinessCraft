package com.quackers29.businesscraft.town.components;

import com.quackers29.businesscraft.config.ContractConfig;
import com.quackers29.businesscraft.config.ProductionConfig;
import com.quackers29.businesscraft.config.ResearchConfig;
import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.testutil.ProductionTestEnv;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.TownManager;
import com.quackers29.businesscraft.util.BcRandom;
import com.quackers29.businesscraft.world.BiomeRegistry;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A town nobody visits and nothing trades with, running the bundled CSVs for many in-game days: it
 * moves slowly, keeps moving, and cannot lock itself up.
 */
class IsolatedTownPaceTest {
    private static final int DAY = 24000;

    @TempDir
    Path tempDir;

    private ProductionTestEnv env;
    private boolean contracts;

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @BeforeEach
    void setUp() {
        env = ProductionTestEnv.install(tempDir);
        env.loadBundledRegistries();
        contracts = ContractConfig.get().enabled;
        ContractConfig.get().enabled = false;
        ProductionConfig.get().enabled = true;
        ResearchConfig.get().enabled = true;
        ProductionConfig.get().speedMultiplier = 1.0;
        ResearchConfig.get().speedMultiplier = 1.0;
        ProductionConfig.get().minPopForUpkeep = 5;
        ProductionConfig.get().starvationPopulationLoss = 1;
        ProductionConfig.get().minStockPercent = 60;
        ProductionConfig.get().dailyTickInterval = DAY;
        BcRandom.reseed(18L);
    }

    @AfterEach
    void tearDown() {
        ContractConfig.get().enabled = contracts;
        BcRandom.reset();
        env.close();
    }

    private static Town town(BiomeRegistry.BiomeKit kit) {
        Town town = new Town(UUID.nameUUIDFromBytes(kit.variantId.getBytes()), new BlockPos(0, 64, 0), kit.variantId);
        TownManager.applyStartingKit(town, kit);
        return town;
    }

    private static void run(Town town, int days) {
        for (int tick = 0; tick < days * DAY; tick++) {
            town.tick();
        }
    }

    private static int researchLevels(Town town) {
        return town.getUpgrades().getUpgradeLevels().values().stream().mapToInt(Integer::intValue).sum();
    }

    @Test
    void everyBundledKit_progressesSlowlyAndSteadily() {
        for (BiomeRegistry.BiomeKit kit : BiomeRegistry.getAllKits()) {
            Town town = town(kit);
            int startLevels = researchLevels(town);
            double startPop = town.getPopulation();
            String name = kit.variantId;

            run(town, 1);
            assertTrue(researchLevels(town) - startLevels <= 1, name + ": one day buys at most one upgrade");
            assertTrue(town.getPopulation() - startPop <= 1, name + ": one day adds at most one villager");

            run(town, 29);
            int month = researchLevels(town);
            double monthPop = town.getPopulation();
            assertTrue(town.getUpgrades().isUnlocked("woodcutting_basic"), name + ": reaches woodcutting");
            assertTrue(monthPop > startPop, name + ": grows");

            run(town, 30);
            // A town keeps researching while some upgrade is worth its cost; with nothing worth buying it waits
            assertTrue(researchLevels(town) > month
                    || com.quackers29.businesscraft.town.ai.TownResearchAI.getBestUpgradeTarget(town) == null,
                    name + ": still researching in the second month, or nothing is worth buying");
            assertTrue(town.getPopulation() >= monthPop, name + ": does not collapse");
            assertTrue(town.getResourceCount("food") > 0, name + ": still fed");
        }
    }

    @Test
    void aStrippedStarvingTown_recoversOnItsOwn() {
        BiomeRegistry.BiomeKit kit = BiomeRegistry.getAllKits().stream()
                .filter(k -> k.variantId.equals("standard")).findFirst().orElseThrow();
        Town town = town(kit);
        for (String resource : new String[] { "food", "wood", "money" }) {
            town.addResource(resource, -town.getResourceCount(resource));
        }
        town.setWorkUnits(0);
        town.setPopulation(60);

        run(town, 30);

        assertTrue(town.getPopulation() >= 5, "starvation stops at the upkeep minimum");
        assertTrue(town.getResourceCount("food") > 0, "farming restarts from nothing");
        assertTrue(town.getUpgrades().isUnlocked("woodcutting_basic"), "and the town can research again");
        assertTrue(town.getResourceCount("wood") > 0 || researchLevels(town) > 2);
    }
}
