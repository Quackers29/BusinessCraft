package com.quackers29.businesscraft.town.components;

import com.quackers29.businesscraft.mc.Currency;
import com.quackers29.businesscraft.config.ProductionConfig;
import com.quackers29.businesscraft.config.GeneralConfig;
import com.quackers29.businesscraft.data.codec.TownCodec;
import com.quackers29.businesscraft.town.service.TownStockService;
import com.quackers29.businesscraft.production.ProductionRegistry;
import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.testutil.ProductionTestEnv;
import com.quackers29.businesscraft.town.Town;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tick-driven tests of TownProductionComponent recipe processing against real registries loaded from
 * CSV: cycle timing, consume and produce, upgrade speed, conditions, expression amounts, output
 * stalls, starvation, special outputs (pop, tourist, wu, stat) and NBT.
 *
 * Recipes advance in steps of {@link CoarseStep#TICKS} game ticks, so the helpers count steps. Cycle
 * times in the test CSVs are whole numbers of steps unless the test is about overshoot.
 */
class TownProductionProcessingTest {

    private static final String HEADER = "prod_id,display_name,base_cycle_time_minutes,inputs,conditions,outputs,group,max_batches\n";
    /** 6 steps. */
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
        env.loadBundledItems(); // wood, food, money, planks, ...
        ProductionConfig.get().minPopForUpkeep = 0;
        town = new Town(UUID.fromString("44444444-4444-4444-4444-444444444444"), new BlockPos(0, 64, 0), "ProcTown");
        comp = town.getProduction();
        town.getUpgrades().addFlatModifier("storage_cap_all", 1000f);
    }

    @AfterEach
    void tearDown() {
        env.close();
    }

    private void recipes(String rows) throws Exception {
        env.writeCsv("productions.csv", HEADER + rows);
        ProductionRegistry.load();
    }

    private void unlock(String... recipeIds) {
        for (String id : recipeIds) {
            town.getUpgrades().addFlatModifier(id, 1f);
        }
    }

    private void tick(int steps) {
        for (int i = 0; i < steps * CoarseStep.TICKS; i++) {
            comp.tick();
        }
    }

    /** Tourism is ticked by the tourist system, not by tick() (Option C). */
    private void tourismTicks(int steps) {
        for (int i = 0; i < steps * CoarseStep.TICKS; i++) {
            comp.tickTourismRecipe();
        }
    }

    private long count(String resourceId) {
        return town.getResourceCount(resourceId);
    }

    // --- cycle timing, consume, produce ---

    private final int savedBorderRadius = GeneralConfig.get().defaultBorderRadius;

    @org.junit.jupiter.api.AfterEach
    void restoreBorderRadius() {
        GeneralConfig.get().defaultBorderRadius = savedBorderRadius;
    }

    @Test
    void recipe_completesOnTheCycleTick_andProgressResets() throws Exception {
        recipes("farm,Farm," + SIX + ",,,food:4\n");
        unlock("farm");

        tick(5);
        assertEquals(0, count("food"));
        assertEquals(5 * CoarseStep.MINUTES / Float.parseFloat(SIX), comp.getActiveRecipes().get("farm"), 1e-3f);

        tick(1);
        assertEquals(4, count("food"));
        assertEquals(0f, comp.getActiveRecipes().get("farm"), 1e-6f, "progress resets after a cycle");

        tick(6);
        assertEquals(8, count("food"));
    }

    @Test
    void exactStockCanPayRoundedProductButNotARealFractionalShortfall() throws Exception {
        recipes("extra,Extra," + SIX + ",wood:15.000001,,food:1\n"
                + "exact,Exact," + SIX + ",wood:0.15*pop,,planks:1\n");
        unlock("extra", "exact");
        town.getUpgrades().addFlatModifier("pop_cap", 100);
        town.setPopulation(100);
        town.addResource("wood", 15);
        assertEquals(TownProductionComponent.RecipeState.MISSING_INPUT,
                comp.getRecipeStatus(ProductionRegistry.get("extra")).state());
        assertEquals(TownProductionComponent.RecipeState.RUNNING,
                comp.getRecipeStatus(ProductionRegistry.get("exact")).state());
        tick(6);
        assertEquals(0, count("food"));
        assertEquals(1, count("planks"));
        assertEquals(0, count("wood"));
    }

    @Test
    void lockedRecipe_neverRuns() throws Exception {
        recipes("farm,Farm," + SIX + ",,,food:4\n");
        tick(30);
        assertEquals(0, count("food"));
        assertTrue(comp.getActiveRecipes().isEmpty());
    }

    @Test
    void upgradeModifierIsTheSpeedMultiplier() throws Exception {
        recipes("farm,Farm," + SIX + ",,,food:4\n");
        town.getUpgrades().addFlatModifier("farm", 2f); // double speed: 3 ticks per cycle

        tick(3);
        assertEquals(4, count("food"));
        tick(3);
        assertEquals(8, count("food"));
    }

    @Test
    void inputsAreConsumedAndOutputsProduced() throws Exception {
        recipes("mill,Mill," + SIX + ",wood:4,,planks:16\n");
        unlock("mill");
        town.addResource("wood", 10);

        tick(6);

        assertEquals(6, count("wood"));
        assertEquals(16, count("planks"));
    }

    @Test
    void missingInput_blocksProgressAndResetsIt() throws Exception {
        recipes("mill,Mill," + SIX + ",wood:4,,planks:16\n");
        unlock("mill");
        town.addResource("wood", 3);

        tick(10);
        assertEquals(3, count("wood"));
        assertEquals(0, count("planks"));
        assertEquals(0f, comp.getActiveRecipes().get("mill"), 1e-6f);

        // partial progress is lost when an input disappears mid-cycle
        town.addResource("wood", 1);
        tick(3);
        assertTrue(comp.getActiveRecipes().get("mill") > 0f);
        town.addResource("wood", -4);
        tick(1);
        assertEquals(0f, comp.getActiveRecipes().get("mill"), 1e-6f);
    }

    @Test
    void multipleOutputsAndInputs_allApplied() throws Exception {
        recipes("combo,Combo," + SIX + ",wood:2;food:1,,planks:3;money:5\n");
        unlock("combo");
        town.addResource("wood", 2);
        town.addResource("food", 1);

        tick(6);

        assertEquals(0, count("wood"));
        assertEquals(0, count("food"));
        assertEquals(3, count("planks"));
        assertEquals(5, count(Currency.ledgerId()));
    }

    // --- expression amounts ---

    @Test
    void outputAmountExpression_scalesWithPopulation() throws Exception {
        recipes("taxes,Taxes," + SIX + ",,,money:2*pop\n");
        unlock("taxes");
        town.setPopulation(7);

        tick(6);

        assertEquals(14, count(Currency.ledgerId()));
    }

    @Test
    void inputAmountExpression_scalesWithPopulation_andIsRequired() throws Exception {
        recipes("eat,Eat," + SIX + ",food:1*pop,,money:1\n");
        unlock("eat");
        town.setPopulation(5);
        town.addResource("food", 4);

        tick(12);
        assertEquals(4, count("food"), "needs 5 food for 5 pop");
        assertEquals(0, count(Currency.ledgerId()));

        town.addResource("food", 3);
        tick(6);
        assertEquals(2, count("food"));
        assertEquals(1, count(Currency.ledgerId()));
    }

    @Test
    void amountExpression_usesUpgradeModifier() throws Exception {
        recipes("dig,Dig," + SIX + ",,,wood:1*bonus\n");
        unlock("dig");
        town.getUpgrades().addFlatModifier("bonus", 3f);

        tick(6);

        assertEquals(3, count("wood"));
    }

    @Test
    void unknownExpressionToken_makesOutputZero_whichValidationReports() throws Exception {
        recipes("typo,Typo," + SIX + ",,,wood:1*popp\n");
        unlock("typo");
        town.setPopulation(5);

        tick(6);

        assertEquals(0, count("wood"), "unknown token evaluates to 0");
    }

    // --- conditions ---

    @Test
    void conditionNotMet_resetsProgress_conditionMet_runs() throws Exception {
        recipes("grow,Grow," + SIX + ",,pop>10,food:1\n");
        unlock("grow");
        town.setPopulation(10);

        tick(12);
        assertEquals(0, count("food"));

        town.setPopulation(11);
        tick(6);
        assertEquals(1, count("food"));
    }

    @Test
    void minCondition_isTheBuyTarget() throws Exception {
        recipes("mill,Mill," + SIX + ",wood:1,wood>min,planks:1\n");
        unlock("mill");
        // The mill's own use sets the buy target: reserveBuyHours of wood
        long target = (long) Math.floor(town.getReserves().buyTarget("wood"));
        assertTrue(target > 0 && target < 900, "target " + target);
        town.addResource("wood", target);

        tick(6);
        assertEquals(0, count("planks"));

        town.addResource("wood", 2);
        tick(6);
        assertEquals(1, count("planks"));
    }

    @Test
    void surplusCondition_requiresProductionAboveConsumption() throws Exception {
        recipes("farm,Farm,1,,,food:10\n"
                + "mouths,Mouths,1,food:20,,money:1\n"
                + "dep,Dep," + SIX + ",,surplus:food,wood:1\n");
        unlock("farm", "dep");
        tick(6);
        assertEquals(1, count("wood"), "farm alone is a surplus");

        unlock("mouths"); // consumption 20/min vs production 10/min
        tick(6);
        assertEquals(1, count("wood"), "no surplus once mouths run");
    }

    /** surplus:food|food>40%: a town grows on its farms, or on stored (bought) food while stock lasts. */
    @Test
    void eitherOrCondition_passesOnASurplusOrOnStock() throws Exception {
        recipes("mouths,Mouths,1,food:20,,money:1\n"
                + "farm,Farm,1,,,food:30\n"
                + "dep,Dep," + SIX + ",,surplus:food|food>40%,wood:1\n");
        unlock("mouths", "dep"); // eats 20/min, makes none: no surplus
        town.addResource("food", 500); // cap 1000: 50%, above the 40% bar

        tick(6);
        assertEquals(1, count("wood"), "stock above 40% passes without a surplus");

        town.addResource("food", 400 - count("food")); // 40%: not above the bar
        tick(6);
        assertEquals(1, count("wood"), "40% or less and no surplus: held back");

        town.addResource("food", -count("food"));
        unlock("farm"); // makes 30/min against 20/min eaten
        tick(6);
        assertEquals(2, count("wood"), "a surplus passes with an empty store");
    }

    /** reserve:food>Nh: passes while stock lasts more than N in-game hours at the town's use. */
    @Test
    void reserveCondition_comparesHoursOfStockAtTheCurrentUse() throws Exception {
        recipes("mouths,Mouths,1,food:20,,money:1\n"
                + "dep,Dep," + SIX + ",,reserve:food>24h,wood:1\n");
        unlock("mouths", "dep"); // eats 20 a minute
        double perHour = 20 * com.quackers29.businesscraft.town.service.TownReserveService.minutesPerHour();
        long day = (long) Math.ceil(24 * perHour);

        town.addResource("food", day + 100 - count("food"));
        assertTrue(town.getReserves().reserveHours("food") > 24.0);
        tick(6);
        assertEquals(1, count("wood"), "more than a day of food passes");

        town.addResource("food", day / 2 - count("food"));
        tick(6);
        assertEquals(1, count("wood"), "half a day of food is held back");
    }

    // --- output stalls ---

    @Test
    void outputFull_stallsAndKeepsProgress() throws Exception {
        recipes("farm,Farm," + SIX + ",,,food:4\n");
        unlock("farm");
        town.getUpgrades().addFlatModifier("storage_cap_all", 10f); // cap 10
        town.addResource("food", 8);

        tick(10);
        assertEquals(8, count("food"), "8 + 4 would exceed the cap of 10");

        // space frees up: the recipe resumes
        town.addResource("food", -4);
        tick(6);
        assertEquals(8, count("food"));
    }

    @Test
    void outputStall_afterPartialProgress_keepsThatProgress() throws Exception {
        recipes("farm,Farm," + SIX + ",,,food:4\n");
        unlock("farm");
        town.getUpgrades().addFlatModifier("storage_cap_all", 10f);
        tick(3);
        float before = comp.getActiveRecipes().get("farm");
        assertTrue(before > 0f);

        town.addResource("food", 8); // now full for a 4-unit output
        tick(5);

        assertEquals(before, comp.getActiveRecipes().get("farm"), 1e-6f);
        assertEquals(8, count("food"));
    }

    @Test
    void touristOutput_stallsAtTouristCap_andWhenSpawningDisabled() throws Exception {
        recipes("tourism,Tourism," + SIX + ",,,tourist:1\n");
        unlock("tourism");
        town.getUpgrades().addFlatModifier("tourist_cap", 2f);
        town.setTouristSpawningEnabled(true);

        tourismTicks(6);
        assertEquals(1, town.getPendingTouristSpawns());
        tourismTicks(6);
        assertEquals(2, town.getPendingTouristSpawns());
        tourismTicks(12);
        assertEquals(2, town.getPendingTouristSpawns(), "stalled at tourist_cap");
    }

    @Test
    void touristOutput_notProducedWhenSpawningDisabled() throws Exception {
        recipes("tourism,Tourism," + SIX + ",,,tourist:1\n");
        unlock("tourism");
        town.getUpgrades().addFlatModifier("tourist_cap", 5f);
        town.setTouristSpawningEnabled(true);
        tourismTicks(6);
        assertEquals(1, town.getPendingTouristSpawns());

        town.setTouristSpawningEnabled(false);
        tourismTicks(12);
        assertEquals(1, town.getPendingTouristSpawns());
    }

    // --- special inputs and outputs ---

    @Test
    void workUnits_areConsumedAndProduced_andCappedByWuCap() throws Exception {
        recipes("make,Make," + SIX + ",,,wu:5\nuse,Use," + SIX + ",wu:3,,wood:1\n");
        unlock("make");
        town.getUpgrades().addFlatModifier("wu_cap", 7f);

        tick(6);
        assertEquals(5, town.getWorkUnits());
        tick(6);
        assertEquals(7, town.getWorkUnits(), "the second cycle fills the 2 units of room");
        tick(12);
        assertEquals(7, town.getWorkUnits(), "a full cap stalls");

        unlock("use");
        tick(6);
        assertEquals(4, town.getWorkUnits(), "make stalled, use consumed 3");
        assertEquals(1, count("wood"));
    }

    @Test
    void populationOutput_addsToPopulation() throws Exception {
        recipes("grow,Grow," + SIX + ",,,population:2\n");
        unlock("grow");
        town.setPopulation(10);

        tick(6);

        assertEquals(12, town.getPopulation());
    }

    @Test
    void statOutput_accumulatesIntoUpgradeModifier() throws Exception {
        recipes("expand,Expand," + SIX + ",,,border:1\n");
        unlock("expand");

        tick(6);
        assertEquals(1f, town.getUpgrades().getModifier("border"), 1e-6f);
        tick(6);
        assertEquals(2f, town.getUpgrades().getModifier("border"), 1e-6f);
    }

    // --- starvation ---

    @Test
    void diet_withFood_consumesFoodAndKeepsPopulation() throws Exception {
        env.writeNeeds("diet,Food,," + SIX + ",food:1*pop=50,starve\n");
        town.setPopulation(4);
        town.addResource("food", 10);

        tick(6);

        assertEquals(6, count("food"));
        assertEquals(4, town.getPopulation());
    }

    @Test
    void diet_withoutFood_killsOneVillagerPerCycle() throws Exception {
        env.writeNeeds("diet,Food,," + SIX + ",food:1*pop=50,starve\n");
        town.setPopulation(4);

        tick(5);
        assertEquals(4, town.getPopulation());
        tick(1);
        assertEquals(3, town.getPopulation());
        tick(6);
        assertEquals(2, town.getPopulation());
    }

    @Test
    void diet_starvation_eatsTheRemainingPartialStack() throws Exception {
        env.writeNeeds("diet,Food,," + SIX + ",food:1*pop=50,starve\n");
        town.setPopulation(5);
        town.addResource("food", 2); // needs 5

        tick(6);

        assertEquals(4, town.getPopulation());
        assertEquals(0, count("food"));
    }

    @Test
    void starvation_neverGoesBelowZeroPopulation() throws Exception {
        env.writeNeeds("diet,Food,," + SIX + ",food:1*pop=50,starve\n");
        town.setPopulation(1);

        tick(30);

        assertEquals(0, town.getPopulation());
    }

    @Test
    void otherRecipesWithMissingInputs_doNotStarve() throws Exception {
        recipes("eat,Eat," + SIX + ",food:1*pop,,money:1\n");
        unlock("eat");
        town.setPopulation(4);

        tick(30);

        assertEquals(4, town.getPopulation());
    }

    // --- happiness ---

    @Test
    void happiness_followsFoodStockAgainstTheBuyTarget() throws Exception {
        recipes("noop,Noop,1,,,food:1\n");
        env.writeNeeds("diet,Food,,20,food:1*pop=50,starve\n"); // nobody to feed: the buy target is the floor
        town.setPopulation(0); // too small a town to eat
        // Nothing eats: the buy target is the floor. 600 food = full base 50
        com.quackers29.businesscraft.config.EconomyConfig.get().reserveFloorLow = 600;
        town.addResource("food", 600);
        tick(20);
        assertEquals(50f, town.getHappiness(), 1e-3f);

        town.addResource("food", -300); // half of the min level -> 25
        tick(20);
        assertEquals(25f, town.getHappiness(), 1e-3f);

        town.addResource("food", 1000); // above the min level is clamped at 50
        tick(20);
        assertEquals(50f, town.getHappiness(), 1e-3f);
    }

    @Test
    void happiness_modifierFromUpgradesIsAdded() throws Exception {
        recipes("noop,Noop,1,,,food:1\n");
        env.writeNeeds("diet,Food,,20,food:1*pop=50,starve\n"); // nobody to feed: the buy target is the floor
        town.setPopulation(0);
        com.quackers29.businesscraft.config.EconomyConfig.get().reserveFloorLow = 600;
        town.getUpgrades().addFlatModifier("happiness", 50f);
        town.addResource("food", 600);
        tick(20);
        assertEquals(100f, town.getHappiness(), 1e-3f);
    }

    // --- persistence ---

    @Test
    void progressSurvivesNbtRoundTrip() throws Exception {
        recipes("farm,Farm," + SIX + ",,,food:4\n");
        unlock("farm");
        tick(3);
        float progress = comp.getActiveRecipes().get("farm");

        CompoundTag tag = new CompoundTag();
        TownCodec.writeProduction(comp, tag);

        TownProductionComponent restored = new TownProductionComponent(town);
        TownCodec.readProduction(restored, tag);

        assertEquals(progress, restored.getActiveRecipes().get("farm"), 1e-6f);
    }

    @Test
    void load_withNoSavedProgress_clearsPreviousProgress() throws Exception {
        recipes("farm,Farm," + SIX + ",,,food:4\n");
        unlock("farm");
        tick(3);
        TownCodec.readProduction(comp, new CompoundTag());
        assertTrue(comp.getActiveRecipes().isEmpty());
    }

    // --- caps: population, border, stalled surplus ---

    @Test
    void population_doesNotGrowPastPopCap() throws Exception {
        recipes("grow,Grow," + SIX + ",,,pop:1\n");
        unlock("grow");
        town.getUpgrades().addFlatModifier("pop_cap", 12f);
        town.setPopulation(11);

        tick(6);
        assertEquals(12, town.getPopulation());
        tick(12);
        assertEquals(12, town.getPopulation(), "growth stalls once pop_cap is reached");
    }

    @Test
    void population_clampsALargerStepToTheCap() throws Exception {
        recipes("grow,Grow," + SIX + ",,,pop:5\n");
        unlock("grow");
        town.getUpgrades().addFlatModifier("pop_cap", 12f);
        town.setPopulation(10);

        tick(6);
        assertEquals(12, town.getPopulation(), "a +5 step at 10 stops at the cap of 12");
        tick(12);
        assertEquals(12, town.getPopulation());
    }

    @Test
    void population_withoutACap_isNotGivenOne() throws Exception {
        recipes("grow,Grow," + SIX + ",,,pop:1\n");
        unlock("grow");
        town.setPopulation(3);

        tick(12);
        assertEquals(5, town.getPopulation());
    }

    @Test
    void populationGrowthCondition_stopsAtPopCap() throws Exception {
        recipes("population_growth,Growth," + SIX + ",,happiness>60;pop<pop_cap,pop:1\n");
        unlock("population_growth");
        town.getUpgrades().addFlatModifier("pop_cap", 12f);
        town.getUpgrades().addFlatModifier("happiness", 80f); // each step recomputes the food part
        town.setPopulation(11);

        tick(6);
        assertEquals(12, town.getPopulation());
        tick(12);
        assertEquals(12, town.getPopulation());
    }

    @Test
    void surplus_ignoresProducerStalledAtCap() throws Exception {
        recipes("farm,Farm,1,,,food:40\n"
                + "dep,Dep," + SIX + ",,surplus:food,wood:1\n");
        unlock("farm", "dep");
        town.getUpgrades().addFlatModifier("storage_cap_all", 10f);

        tick(6);
        assertEquals(0, count("wood"), "a barn that cannot take the output is not a surplus");

        town.getUpgrades().addFlatModifier("storage_cap_all", 1000f);
        tick(6);
        assertEquals(1, count("wood"));
    }

    @Test
    void workUnits_fillUpToTheCap_whenOneCycleMakesMoreThanFits() throws Exception {
        recipes("labour,Labour," + SIX + ",,,wu:1*pop\n");
        unlock("labour");
        town.getUpgrades().addFlatModifier("wu_cap", 20f);
        town.setPopulation(50);

        tick(6);
        assertEquals(20, town.getWorkUnits(), "a populous town must not stall on its own output");

        town.addWorkUnits(-5);
        tick(6);
        assertEquals(20, town.getWorkUnits());
    }

    @Test
    void expandBorder_runsWhileCrowded_andStopsWhenTheTownHasRoom() throws Exception {
        GeneralConfig.get().defaultBorderRadius = 10;
        recipes("border_expansion_production,Expand," + SIX + ",,pop>80%pop_cap;crowding>1,border:1\n");
        env.writeCsv("kits.csv",
                "kit_id,kit_name,description,biome_ids,weight,starting_nodes,starting_values\n"
                        + "test,Test Town,d,minecraft:plains,10,,pop:10\n");
        com.quackers29.businesscraft.world.BiomeRegistry.load();
        unlock("border_expansion_production");
        town.setBiome("minecraft:plains");
        town.setBiomeVariant("Test Town");
        town.getUpgrades().addFlatModifier("pop_cap", 100f);
        town.setPopulation(90);

        // baseline density 10/100 = 0.1; current 90/100 = 0.9; ratio 9 > 1, and 90 > 80
        tick(6);
        assertEquals(11, town.getBoundaryRadius());

        // 90/40^2 = 0.05625, ratio 0.5625 < 1: the town has its room back
        town.getUpgrades().addFlatModifier("border", 30f);
        tick(18);
        assertEquals(40, town.getBoundaryRadius());
    }

    @Test
    void expandBorder_doesNotRunAtOrBelowEightyPercentOfPopCap() throws Exception {
        GeneralConfig.get().defaultBorderRadius = 10;
        recipes("border_expansion_production,Expand," + SIX + ",,pop>80%pop_cap;crowding>1,border:1\n");
        env.writeCsv("kits.csv",
                "kit_id,kit_name,description,biome_ids,weight,starting_nodes,starting_values\n"
                        + "test,Test Town,d,minecraft:plains,10,,pop:10\n");
        com.quackers29.businesscraft.world.BiomeRegistry.load();
        unlock("border_expansion_production");
        town.setBiome("minecraft:plains");
        town.setBiomeVariant("Test Town");
        town.getUpgrades().addFlatModifier("pop_cap", 100f);
        town.setPopulation(80);

        tick(12);
        assertEquals(10, town.getBoundaryRadius());
    }

    @Test
    void repeatUnlock_doesNotSpeedTheRecipeItTurnsOn() throws Exception {
        env.writeCsv("upgrades.csv",
                "node_id,category,display_name,repeat,prereq_nodes,benefit_description,research_minutes,required_items,effects\n"
                        + "expand_node,general,Expand,max=infinite;cost=2;benefit=2,,d,0,,unlock:expand\n");
        com.quackers29.businesscraft.production.UpgradeRegistry.load();
        recipes("expand,Expand," + SIX + ",,,wood:1\n");

        town.getUpgrades().unlockNode("expand_node");
        town.getUpgrades().unlockNode("expand_node");
        town.getUpgrades().unlockNode("expand_node");
        assertEquals(3, town.getUpgrades().getUpgradeLevel("expand_node"));
        assertEquals(1f, town.getUpgrades().getModifier("expand"), 1e-6f);

        tick(6);
        assertEquals(1, count("wood"), "one cycle at the base time, not four");
        tick(6);
        assertEquals(2, count("wood"));
    }
}
