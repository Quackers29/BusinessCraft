package com.quackers29.businesscraft.town.viewmodel;

import com.quackers29.businesscraft.config.ProductionConfig;
import com.quackers29.businesscraft.config.TouristConfig;
import com.quackers29.businesscraft.production.ProductionRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProductionStatusViewModelBuilderTest extends ViewModelBuilderFixture {

    private boolean savedTourists;

    @BeforeEach
    void switchOn() {
        savedTourists = TouristConfig.get().enabled;
        TouristConfig.get().enabled = true;
    }

    @AfterEach
    void restoreTourists() {
        TouristConfig.get().enabled = savedTourists;
    }

    @Test
    void aMissingTownGivesAnEmptyModel() {
        ProductionStatusViewModel vm = ProductionStatusViewModelBuilder.buildProductionViewModel(null);
        assertEquals(0, vm.getRecipeCount());
    }

    private ProductionStatusViewModel.ProductionRecipeInfo recipe(String id) {
        return ProductionStatusViewModelBuilder.buildProductionViewModel(town).getRecipeInfo(id);
    }

    private void tickSteps(int ticks) {
        for (int i = 0; i < ticks; i++) {
            town.getProduction().tick();
        }
    }

    @Test
    void everyRegisteredRecipeIsListedAndLockedBeforeAnyUpgrade() {
        ProductionStatusViewModel vm = ProductionStatusViewModelBuilder.buildProductionViewModel(town);

        assertEquals(ProductionRegistry.getAll().size(), vm.getRecipeCount());
        assertTrue(vm.isProductionEnabled());

        ProductionStatusViewModel.ProductionRecipeInfo farming = vm.getRecipeInfo("farming");
        assertEquals("Farming", farming.getDisplayName());
        assertEquals("Locked - needs an upgrade", farming.getStatusText());
        assertEquals("Locked", farming.getListText());
        assertEquals("Not Started", farming.getProgressText());
        assertEquals("Work Units: 1", farming.getInputsText());
        assertEquals("Food: 8", farming.getOutputsText());
        assertEquals("2 min", farming.getCycleTimeText());
        assertEquals("+4 Food/min when running", farming.getProductionRateText());
        assertFalse(farming.isActive());
    }

    @Test
    void aStalledRecipeSaysWhy() {
        town.getUpgrades().unlockNode("basic_settlement");

        assertEquals("Missing Work Units", recipe("farming").getStatusText());
        assertEquals("No input", recipe("farming").getListText());
        assertFalse(recipe("farming").hasRequirements());

        town.addWorkUnits(10);
        assertEquals("Active", recipe("farming").getStatusText());
        assertTrue(recipe("farming").isActive());

        town.addResource("food", (long) town.getStorageCap("food"));
        assertEquals("Blocked - Food storage is full", recipe("farming").getStatusText());
        assertFalse(recipe("farming").isActive());
    }

    @Test
    void anUnmetConditionIsNamed() {
        town.getUpgrades().unlockNode("basic_settlement");
        town.getUpgrades().unlockNode("woodcutting_basic");
        town.getUpgrades().unlockNode("sawmill_basic");

        assertEquals("Waiting - needs Wood reserve > 24 hours", recipe("sawmill").getStatusText());
        assertEquals("Waiting", recipe("sawmill").getListText());
    }

    @Test
    void anUnmetEitherOrConditionNamesBothWays() throws Exception {
        env.writeCsv("productions.csv", "prod_id,display_name,base_cycle_time_minutes,inputs,conditions,outputs,group,"
                + "max_batches\npopulation_growth,Growth,1,,surplus:food|reserve:food>24h,pop:1,growth,\n");
        ProductionRegistry.load();
        town.getUpgrades().addFlatModifier("population_growth", 1f);
        town.addResource("food", -town.getResourceCount("food"));
        town.setPopulation(90); // eats food; nothing makes any

        assertEquals("Waiting - needs a surplus of Food or Food reserve > 24 hours",
                recipe("population_growth").getStatusText());
    }

    @Test
    void upkeepIsIdleInASmallTownAndStarvingInAHungryOne() {
        town.getUpgrades().unlockNode("basic_settlement");

        assertEquals("Not needed in a town this small", recipe("diet").getStatusText());

        town.setPopulation(10);
        assertEquals("Starving - not enough food", recipe("diet").getStatusText());
        assertTrue(recipe("diet").isActive());
    }

    @Test
    void expressionAmountsAreResolvedForTheTown() {
        town.setPopulation(10);

        assertEquals("Food: 10", recipe("diet").getInputsText());
        assertEquals("-0.5 Food/min", recipe("diet").getProductionRateText(), "a need runs without research");
        assertEquals("Work Units: 4", recipe("work_unit_production").getOutputsText());
        town.setHappiness(62.5f);
        assertEquals("Population: 0.025", recipe("population_growth").getOutputsText(), "0.0004 x happiness");
    }

    @Test
    void cycleTimeAndRateFollowUpgradesAndTheServerPace() {
        town.getUpgrades().unlockNode("basic_settlement");
        town.addWorkUnits(10);
        town.getUpgrades().unlockNode("farming_advanced");

        assertEquals("1 min 20 sec", recipe("farming").getCycleTimeText());
        assertEquals("+6 Food/min", recipe("farming").getProductionRateText());

        ProductionConfig.get().speedMultiplier = 4.0;
        assertEquals("20 sec", recipe("farming").getCycleTimeText());
        assertEquals("+24 Food/min", recipe("farming").getProductionRateText());
    }

    @Test
    void progressIsShownAgainstTheEffectiveCycle() {
        town.getUpgrades().unlockNode("basic_settlement");
        town.addWorkUnits(10);

        tickSteps(1200); // one of farming's two minutes

        assertEquals("50%", recipe("farming").getListText());
        assertEquals("50% Complete", recipe("farming").getProgressText());
    }

    @Test
    void withProductionOffOnlyTheStillRunningTourismRecipeIsListed() {
        ProductionConfig.get().enabled = false;

        ProductionStatusViewModel vm = ProductionStatusViewModelBuilder.buildProductionViewModel(town);

        assertFalse(vm.isProductionEnabled());
        assertEquals(1, vm.getRecipeCount());
        assertTrue(vm.hasRecipe("tourism"));

        TouristConfig.get().enabled = false;
        assertEquals(0, ProductionStatusViewModelBuilder.buildProductionViewModel(town).getRecipeCount());
    }

    @Test
    void tourismSaysWhenTheTouristSystemIsOff() {
        TouristConfig.get().enabled = false;

        assertEquals("Off", recipe("tourism").getListText());
    }
}
