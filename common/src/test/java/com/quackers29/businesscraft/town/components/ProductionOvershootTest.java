package com.quackers29.businesscraft.town.components;

import com.quackers29.businesscraft.config.ProductionConfig;
import com.quackers29.businesscraft.production.ProductionRegistry;
import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.testutil.ProductionTestEnv;
import com.quackers29.businesscraft.town.Town;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** M2.10: time past a completed cycle counts towards the next one. A step is 1/60 of a minute. */
class ProductionOvershootTest {

    private static final String HEADER = "prod_id,display_name,base_cycle_time_minutes,inputs,conditions,outputs,group,max_batches\n";
    /** A step and a half. */
    private static final String STEP_AND_HALF = "0.025";
    /** Three fifths of a step. */
    private static final String SHORT = "0.01";

    @TempDir
    Path tempDir;

    private ProductionTestEnv env;
    private Town town;
    private TownProductionComponent comp;

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @BeforeEach
    void setUp() {
        env = ProductionTestEnv.install(tempDir);
        env.loadBundledItems();
        ProductionConfig.get().speedMultiplier = 1.0;
        ProductionConfig.get().minPopForUpkeep = 0;
        ProductionConfig.get().starvationPopulationLoss = 1;
        town = new Town(UUID.fromString("66666666-6666-6666-6666-666666666666"), new BlockPos(0, 64, 0), "OverTown");
        comp = town.getProduction();
        town.getUpgrades().addFlatModifier("storage_cap_all", 1000f);
    }

    @AfterEach
    void tearDown() {
        env.close();
    }

    private void recipe(String id, String rest) throws Exception {
        env.writeCsv("productions.csv", HEADER + id + ",Name," + rest + "\n");
        ProductionRegistry.load();
        town.getUpgrades().addFlatModifier(id, 1f);
    }

    private void tick(int steps) {
        for (int i = 0; i < steps * CoarseStep.TICKS; i++) {
            comp.tick();
        }
    }

    private long count(String resourceId) {
        return town.getResourceCount(resourceId);
    }

    @Test
    void overshootIsCarriedIntoTheNextCycle() throws Exception {
        recipe("farm", STEP_AND_HALF + ",,,food:1");

        tick(2);
        assertEquals(1, count("food"));
        assertEquals(1f / 3f, comp.getActiveRecipes().get("farm"), 1e-3f);

        tick(1);
        assertEquals(2, count("food"), "second cycle ends on step 3, not step 4");

        tick(57);
        assertEquals(40, count("food"));
    }

    @Test
    void cycleShorterThanAStepKeepsItsRate() throws Exception {
        recipe("farm", SHORT + ",,,food:1");

        tick(60); // one minute of 0.01 minute cycles

        assertEquals(100, count("food"));
    }

    @Test
    void extraCyclesInAStepStopWhenInputsRunOut() throws Exception {
        recipe("mill", "0.002,wood:1,,planks:1");
        town.addResource("wood", 3);

        tick(1);

        assertEquals(0, count("wood"));
        assertEquals(3, count("planks"));
        assertTrue(comp.getActiveRecipes().get("mill") < 1f);
    }

    @Test
    void cyclesThatDidNotFitAreNotBanked() throws Exception {
        recipe("farm", "0.002,,,food:1"); // eight cycles a step
        town.getUpgrades().addFlatModifier("storage_cap_all", 3f);

        tick(1);
        assertEquals(3, count("food"));
        assertTrue(comp.getActiveRecipes().get("farm") < 1f);

        town.getUpgrades().addFlatModifier("storage_cap_all", 1000f);
        tick(1);
        assertTrue(count("food") <= 3 + 9, "only this step's cycles, plus the carried fraction");
    }

    @Test
    void shortenedCycleDoesNotReleaseABurst() throws Exception {
        recipe("farm", "1,,,food:1");
        tick(50);

        town.getUpgrades().addFlatModifier("farm", 20f); // cycle is now 3 steps
        tick(1);

        assertEquals(1, count("food"));
    }

    @Test
    void starvationCarriesOvershootToo() throws Exception {
        recipe(TownProductionComponent.UPKEEP_RECIPE_ID, STEP_AND_HALF + ",food:1*pop,,");
        town.setPopulation(10);

        tick(3);

        assertEquals(8, town.getPopulation());
    }
}
