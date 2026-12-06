package com.quackers29.businesscraft.town.components;

import com.quackers29.businesscraft.config.EconomyConfig;
import com.quackers29.businesscraft.config.ProductionConfig;
import com.quackers29.businesscraft.economy.GlobalMarket;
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

/**
 * Economy step 6b: make-or-buy in production. Idle labour is worth a share of the town's best recipe, a recipe
 * whose goods cost more to make than to buy gets no labour, and only an emergency need goes first.
 */
class ProductionMakeOrBuyTest {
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
        GlobalMarket.get().unload();
        ProductionConfig.get().minPopForUpkeep = 0;
        ProductionConfig.get().labourAllocation = true;
        ProductionConfig.get().labourReservePercent = 0;
        EconomyConfig eco = EconomyConfig.get();
        eco.reserveFloorLow = 100;
        eco.reserveFloorHigh = 300;
        eco.wage = 0.1;
        eco.maxWage = 10.0;
        eco.wageSmoothing = 1.0;
        eco.idleWageShare = 0.5;
        eco.upkeepEmergencyHours = 12.0;
        eco.buyWhenCheaper = true;
        eco.makeOrBuyMargin = 1.1;
        town = new Town(UUID.fromString("88888888-8888-8888-8888-888888888888"), new BlockPos(0, 64, 0), "Chooser");
        comp = town.getProduction();
        town.getUpgrades().addFlatModifier("storage_cap_all", 5000f);
        town.getUpgrades().addFlatModifier("wu_cap", 100f);
    }

    @AfterEach
    void tearDown() {
        GlobalMarket.get().unload();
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
    void aRecipeDearerToMakeThanToBuyGetsNoLabourOnceTheTownHoldsItsBuyTarget() throws Exception {
        // 40 WU at 0.1 = 4 emeralds for one paper worth well under 1 here: cheaper to buy
        recipes("mill,Mill," + SIX + ",wu:40,,paper:1,crafting,2\n");
        unlock("mill");
        town.addWorkUnits(50);

        assertFalse(comp.isCheaperToBuy(ProductionRegistry.get("mill")),
                "short of paper and nobody sells it: make it anyway");

        town.addResource("paper", 150); // above the 100 buy target, below the 300 sell target
        assertTrue(comp.isCheaperToBuy(ProductionRegistry.get("mill")));
        assertEquals(TownProductionComponent.RecipeState.CHEAPER_TO_BUY,
                comp.getRecipeStatus(ProductionRegistry.get("mill")).state());
        tick(6);
        assertEquals(150, town.getResourceCount("paper"));
        assertEquals(50, town.getWorkUnits(), "no labour spent");

        EconomyConfig.get().buyWhenCheaper = false;
        tick(6);
        assertTrue(town.getResourceCount("paper") > 150, "switched off: it makes the paper anyway");
    }

    @Test
    void aCheapRecipePassesAndTheMarginDecides() throws Exception {
        // 1 WU at 0.1 for 8 food worth 0.2 or more each
        recipes("farm,Farm," + SIX + ",wu:1,,food:8,farming,2\n"
                + "mill,Mill," + SIX + ",wu:8,,paper:1,crafting,2\n");
        unlock("farm", "mill");

        assertFalse(comp.isCheaperToBuy(ProductionRegistry.get("farm")));
        town.addResource("paper", 150); // holds its buy target: free to leave paper to the market
        double worth = com.quackers29.businesscraft.economy.TownMarket.unitPrice(town, "paper");
        double cost = town.getCosts().batchCost(ProductionRegistry.get("mill"));
        assertEquals(0.8, cost, 1e-9, "8 WU at the 0.1 wage");
        EconomyConfig.get().makeOrBuyMargin = cost / worth * 0.99;
        assertTrue(comp.isCheaperToBuy(ProductionRegistry.get("mill")), "just over the margin");
        EconomyConfig.get().makeOrBuyMargin = cost / worth * 1.01;
        assertFalse(comp.isCheaperToBuy(ProductionRegistry.get("mill")), "a wider margin keeps making it");
    }

    @Test
    void aRecipeThatMakesMoneyIsNeverCheaperToBuy() throws Exception {
        recipes("tax,Tax," + SIX + ",wu:100,,money:1,civic,2\n");
        unlock("tax");
        assertFalse(comp.isCheaperToBuy(ProductionRegistry.get("tax")));
    }

    @Test
    void idleLabourIsWorthAShareOfTheBestRecipe() throws Exception {
        recipes("farm,Farm," + SIX + ",wu:1,,food:8,farming,2\n");
        unlock("farm");
        town.addWorkUnits(100); // at the cap: idle
        double best = comp.valuePerWorkUnit(ProductionRegistry.get("farm"));

        tick(1);

        assertEquals(0.5 * best, comp.getShadowWage(), 1e-6, "smoothing 1: straight to half the best value");

        EconomyConfig.get().idleWageShare = 0.0;
        tick(1);
        assertEquals(0.1, comp.getShadowWage(), 1e-9, "share 0: the wage floor, as before");
    }

    @Test
    void anEmergencyNeedIsMadeWhateverItCosts() throws Exception {
        // Food costs far more to make than to buy, but villagers eat it
        recipes("farm,Farm," + SIX + ",wu:40,,food:1,farming,2\n");
        env.writeNeeds("diet,Food,,20,food:1*pop=10,starve,-40\n");
        unlock("farm");
        town.setPopulation(10);
        town.addWorkUnits(50);
        EconomyConfig.get().reserveFloorLow = 0;
        EconomyConfig.get().reserveBuyHours = 10; // the buy target is 10 hours of food
        double perHour = town.getReserves().usePerHour("food");
        assertTrue(perHour > 0);
        town.addResource("food", (int) Math.ceil(perHour * 13)); // 13 hours: above the buy target

        assertEquals(TownProductionComponent.RecipeState.CHEAPER_TO_BUY,
                comp.getRecipeStatus(ProductionRegistry.get("farm")).state(), "12 hours is the emergency");

        EconomyConfig.get().upkeepEmergencyHours = 20;
        assertEquals(TownProductionComponent.RecipeState.RUNNING,
                comp.getRecipeStatus(ProductionRegistry.get("farm")).state(), "under 20 hours: make it anyway");
    }
}
