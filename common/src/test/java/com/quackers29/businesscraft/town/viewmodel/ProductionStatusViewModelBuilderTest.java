package com.quackers29.businesscraft.town.viewmodel;

import com.quackers29.businesscraft.production.ProductionRegistry;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class ProductionStatusViewModelBuilderTest extends ViewModelBuilderFixture {

    @Test
    void aMissingTownGivesAnEmptyModel() {
        ProductionStatusViewModel vm = ProductionStatusViewModelBuilder.buildProductionViewModel(null);
        assertEquals(0, vm.getRecipeCount());
        assertEquals("Inactive", vm.getOverallStatus());
    }

    @Test
    void everyRegisteredRecipeIsListedAndIdleBeforeAnyProgress() {
        ProductionStatusViewModel vm = ProductionStatusViewModelBuilder.buildProductionViewModel(town);

        assertEquals(ProductionRegistry.getAll().size(), vm.getRecipeCount());
        assertEquals("No Active Productions", vm.getTotalActiveProductions());
        assertEquals("Inactive", vm.getOverallStatus());
        assertEquals("No Output", vm.getEconomicOutput());

        ProductionStatusViewModel.ProductionRecipeInfo farming = vm.getRecipeInfo("farming");
        assertEquals("Basic Wheat Farming", farming.getDisplayName());
        assertEquals("Ready", farming.getStatusText());
        assertEquals("Not Started", farming.getProgressText());
        assertEquals("Wu: 1", farming.getInputsText());
        assertEquals("Food: 40", farming.getOutputsText());
        assertEquals("0.0 hours/cycle", farming.getCycleTimeText());
        assertFalse(farming.isActive());
    }
}
