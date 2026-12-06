package com.quackers29.businesscraft.town.components;

import com.quackers29.businesscraft.config.EconomyConfig;
import com.quackers29.businesscraft.config.ProductionConfig;
import com.quackers29.businesscraft.config.ValidationReport;
import com.quackers29.businesscraft.data.codec.TownCodec;
import com.quackers29.businesscraft.production.ProductionRegistry;
import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.testutil.ProductionTestEnv;
import com.quackers29.businesscraft.town.Town;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Economy step 2b: batchable recipes ({@code max_batches}) share the town's work units by value per work unit,
 * keep a labour reserve for extra batches, stop when stocked, keep their progress when labour is short, and
 * food upkeep inputs go first.
 */
class LabourAllocationTest {
    private static final String HEADER =
            "prod_id,display_name,base_cycle_time_minutes,inputs,conditions,outputs,group,max_batches\n";
    /** Six coarse steps per cycle. */
    private static final String SIX = "0.1";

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
        ProductionConfig.get().minPopForUpkeep = 0;
        ProductionConfig.get().labourAllocation = true;
        ProductionConfig.get().labourReservePercent = 0;
        ProductionConfig.get().taxHappinessPenalty = 3.0;
        EconomyConfig.get().reserveFloorLow = 100;
        EconomyConfig.get().reserveFloorHigh = 300;
        // The allocator's mechanics; make-or-buy in production has its own test (ProductionMakeOrBuyTest)
        EconomyConfig.get().buyWhenCheaper = false;
        EconomyConfig.get().idleWageShare = 0.0;
        town = new Town(UUID.fromString("66666666-6666-6666-6666-666666666666"), new BlockPos(0, 64, 0), "Labour");
        comp = town.getProduction();
        town.getUpgrades().addFlatModifier("storage_cap_all", 5000f);
        town.getUpgrades().addFlatModifier("wu_cap", 100f);
    }

    @AfterEach
    void tearDown() {
        env.close();
    }

    private void recipes(String rows) throws Exception {
        env.writeCsv("productions.csv", HEADER + rows);
        ProductionRegistry.load();
    }

    private void unlock(String... ids) {
        for (String id : ids) {
            town.getUpgrades().addFlatModifier(id, 1f);
        }
    }

    private void tick(int steps) {
        for (int i = 0; i < steps * CoarseStep.TICKS; i++) {
            comp.tick();
        }
    }

    @Test
    void aBatchableCycleRunsAsManyBatchesAsItCanPay() throws Exception {
        recipes("farm,Farm," + SIX + ",wu:2,,food:4,farming,5\n");
        unlock("farm");
        town.addWorkUnits(100);

        tick(6);

        assertEquals(20, town.getResourceCount("food"), "5 batches of food:4");
        assertEquals(90, town.getWorkUnits(), "5 batches of wu:2");
        assertEquals(5, comp.getLastBatches().get("farm"));
    }

    @Test
    void extraBatchesLeaveTheLabourReserve() throws Exception {
        ProductionConfig.get().labourReservePercent = 25; // 25 of the 100 cap
        recipes("farm,Farm," + SIX + ",wu:10,,food:1,farming,5\n");
        unlock("farm");
        town.addWorkUnits(45);

        tick(6);

        assertEquals(2, town.getResourceCount("food"), "45 - 25 held pays two batches of 10");
        assertEquals(25, town.getWorkUnits());
    }

    @Test
    void theFirstBatchMayUseTheReserve() throws Exception {
        ProductionConfig.get().labourReservePercent = 50;
        recipes("farm,Farm," + SIX + ",wu:10,,food:1,farming,5\n");
        unlock("farm");
        town.addWorkUnits(10);

        tick(6);

        assertEquals(1, town.getResourceCount("food"));
        assertEquals(0, town.getWorkUnits());
    }

    @Test
    void theRecipeWithMoreValuePerWorkUnitGetsTheLabourFirst() throws Exception {
        recipes("poor,Poor Farm," + SIX + ",wu:1,,food:2,farming,10\n"
                + "rich,Rich Farm," + SIX + ",wu:1,,food:8,farming,10\n");
        unlock("poor", "rich");
        town.addWorkUnits(11);

        assertTrue(comp.valuePerWorkUnit(ProductionRegistry.get("rich"))
                > comp.valuePerWorkUnit(ProductionRegistry.get("poor")));

        tick(6);

        assertEquals(10, comp.getLastBatches().get("rich"));
        assertEquals(1, comp.getLastBatches().get("poor"), "one work unit left: one batch");
        assertEquals(82, town.getResourceCount("food"));
    }

    @Test
    void shortOfLabourARecipeKeepsItsProgress() throws Exception {
        recipes("farm,Farm," + SIX + ",wu:1,,food:1,farming,3\n");
        unlock("farm");
        town.addWorkUnits(1);
        tick(3);
        town.addWorkUnits(-1);

        tick(5);

        assertEquals(0.5f, comp.getActiveRecipes().get("farm"), 1e-3f, "waits half way, not reset");
        assertEquals(0, comp.getLastBatches().get("farm"));

        town.addWorkUnits(3);
        tick(3);
        assertEquals(3, town.getResourceCount("food"), "finishes the cycle it was on");
    }

    @Test
    void aStockedRecipeGetsNoLabour() throws Exception {
        recipes("farm,Farm," + SIX + ",wu:1,,food:4,farming,5\n");
        unlock("farm");
        town.addWorkUnits(50);
        town.addResource("food", 400); // sell target: floorHigh 300

        assertTrue(comp.isStocked(ProductionRegistry.get("farm")));
        tick(12);

        assertEquals(400, town.getResourceCount("food"));
        assertEquals(50, town.getWorkUnits());
        assertEquals(TownProductionComponent.RecipeState.STOCKED,
                comp.getRecipeStatus(ProductionRegistry.get("farm")).state());

        town.addResource("food", -200);
        tick(6);
        assertTrue(town.getResourceCount("food") > 200, "below the sell target it runs again");
    }

    @Test
    void foodForUpkeepGoesFirstAndMayUseTheReserve() throws Exception {
        ProductionConfig.get().labourReservePercent = 100;
        env.writeNeeds("diet,Eat,,20,food:1*pop=50,starve\n");
        recipes("rich,Rich,"  + SIX + ",wu:1,,wood:50,woodcutting,10\n"
                + "farm,Farm," + SIX + ",wu:1,,food:2,farming,10\n");
        unlock("rich", "farm");
        town.setPopulation(10);
        town.addWorkUnits(10);

        tick(6);

        assertEquals(10, comp.getLastBatches().get("farm"), "food is under its buy target: farms first, all labour");
        assertEquals(20, town.getResourceCount("food"));
    }

    @Test
    void allocationOffRunsOneBatchInFileOrder() throws Exception {
        ProductionConfig.get().labourAllocation = false;
        recipes("farm,Farm," + SIX + ",wu:1,,food:4,farming,5\n");
        unlock("farm");
        town.addWorkUnits(50);

        tick(6);

        assertEquals(4, town.getResourceCount("food"));
        assertTrue(comp.getLastBatches().isEmpty());
    }

    @Test
    void ratesCountTheLatestBatchesAndCapacityCountsMaxBatches() throws Exception {
        recipes("farm,Farm,1,wu:1,,food:4,farming,5\n");
        unlock("farm");
        assertEquals(4f, comp.getProductionRate("food"), 1e-4f, "never allocated: one batch");
        assertEquals(20f, comp.getProductionCapacity("food"), 1e-4f);

        town.addWorkUnits(3);
        tick(60);

        assertEquals(3, comp.getLastBatches().get("farm"));
        assertEquals(12f, comp.getProductionRate("food"), 1e-4f);
    }

    @Test
    void taxesCostHappinessWhileCollected() throws Exception {
        recipes("taxes,Taxes,20,,,money:1*pop,civic,\n");
        env.writeNeeds("diet,Food,,20,food:1*pop=50,starve\n");
        town.addResource("food", 1000);
        tick(1);
        float untaxed = town.getHappiness();

        unlock("taxes");
        tick(1);

        assertEquals(untaxed - 3f, town.getHappiness(), 1e-4f);
    }

    @Test
    void maxBatchesMustBeAWholeNumberOfOneOrMore() throws Exception {
        recipes("a,A,1,,,food:1,,\nb,B,1,,,food:1,,3\nc,C,1,,,food:1,,0\nd,D,1,,,food:1,,two\n");

        assertEquals(1, ProductionRegistry.get("a").getMaxBatches());
        assertFalse(ProductionRegistry.get("a").isBatchable());
        assertEquals(3, ProductionRegistry.get("b").getMaxBatches());
        assertEquals(1, ProductionRegistry.get("c").getMaxBatches());
        assertEquals(1, ProductionRegistry.get("d").getMaxBatches());
        assertEquals(2, ValidationReport.current().lines().stream().filter(l -> l.contains("max_batches")).count());
    }

    @Test
    void theLatestBatchesAreSaved() throws Exception {
        recipes("farm,Farm," + SIX + ",wu:1,,food:4,farming,5\n");
        unlock("farm");
        town.addWorkUnits(4);
        tick(6);

        CompoundTag tag = TownCodec.write(town);
        Town copy = TownCodec.read(tag);

        assertEquals(4, copy.getProduction().getLastBatches().get("farm"));
    }
}
