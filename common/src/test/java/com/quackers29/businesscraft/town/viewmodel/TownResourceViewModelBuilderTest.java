package com.quackers29.businesscraft.town.viewmodel;

import com.quackers29.businesscraft.config.ProductionConfig;
import com.quackers29.businesscraft.mc.McIds;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TownResourceViewModelBuilderTest extends ViewModelBuilderFixture {

    @Test
    void aMissingTownGivesAnEmptyModel() {
        TownResourceViewModel vm = TownResourceViewModelBuilder.buildResourceViewModel(null);
        assertEquals(0, vm.getResourceCount());
        assertEquals("No Resources", vm.getTotalResourcesDisplay());
        assertEquals("No Data", vm.getOverallStatus());
    }

    @Test
    void aTownWithNoStockHasNoEconomy() {
        TownResourceViewModel vm = TownResourceViewModelBuilder.buildResourceViewModel(town);
        assertEquals("No Economy", vm.getOverallStatus());
        assertEquals("Unknown", vm.getEconomicTrend());
        assertFalse(vm.hasResource(McIds.id(Items.APPLE)));
    }

    @Test
    void registeredResourcesAreFormattedAndUnregisteredItemsSkipped() {
        town.setPopulation(7);
        town.addResource("food", 1500);
        town.addResource("minecraft:nether_star", 3);

        TownResourceViewModel vm = TownResourceViewModelBuilder.buildResourceViewModel(town);

        TownResourceViewModel.ResourceDisplayInfo bread = vm.getResourceDisplay(McIds.id(Items.APPLE));
        assertEquals("Raw Food", bread.getDisplayName());
        assertEquals("1.5K", bread.getCurrentAmount());
        assertEquals("No Production", bread.getProductionRate());
        assertEquals("-0.35/min", bread.getConsumptionRate(), "7 villagers eat 7 food every 20 minutes");
        assertEquals("", bread.getInTransit());
        assertEquals("Unlimited", bread.getCapacity(), "no storage upgrade yet");
        assertFalse(bread.isCapacityFull());
        assertFalse(vm.hasResource(McIds.id(Items.NETHER_STAR)));
        assertEquals(7, vm.getPopulation());
    }

    @Test
    void storageCapsDriveTheFullFlagAndNameTheUpgrade() {
        town.getUpgrades().unlockNode("basic_settlement");
        float cap = town.getStorageCap("food");
        assertTrue(cap > 0);
        town.addResource("food", (long) cap);

        TownResourceViewModel.ResourceDisplayInfo bread =
                TownResourceViewModelBuilder.buildResourceViewModel(town).getResourceDisplay(McIds.id(Items.APPLE));

        assertTrue(bread.isCapacityFull());
        assertEquals("Full", bread.getCapacityPercentage());
        assertEquals("Full", bread.getStatusIndicator());
        assertTrue(bread.getActiveEffects().stream().anyMatch(e -> e.startsWith("Basic Settlement: +")),
                bread.getActiveEffects().toString());
    }

    /** Regression: per-minute rates were converted as if they were per day and shown per hour. */
    @Test
    void ratesArePerMinuteAndFollowTheServerPace() {
        town.getUpgrades().unlockNode("basic_settlement");
        town.addResource("food", 10);

        assertEquals("+4/min", TownResourceViewModelBuilder.buildResourceViewModel(town)
                .getResourceDisplay(McIds.id(Items.APPLE)).getProductionRate());

        ProductionConfig.get().speedMultiplier = 0.5;
        assertEquals("+2/min", TownResourceViewModelBuilder.buildResourceViewModel(town)
                .getResourceDisplay(McIds.id(Items.APPLE)).getProductionRate());
    }
}
