package com.quackers29.businesscraft.town.viewmodel;

import com.quackers29.businesscraft.town.service.TownStockService;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TradingViewModelBuilderTest extends ViewModelBuilderFixture {

    @Test
    void aMissingTownGivesAnEmptyModel() {
        TradingViewModel vm = TradingViewModelBuilder.build(null);
        assertTrue(vm.getResourceInfo().isEmpty());
        assertEquals("No Town Data", vm.getLastUpdatedText());
    }

    @Test
    void registeredResourcesShowEvenWithoutStock() {
        TradingViewModel.TradingResourceInfo wood = TradingViewModelBuilder.build(town).getResourceInfo().get("wood");
        assertEquals(0f, wood.currentStock());
        assertFalse(wood.canBuy());
        assertEquals("Out of Stock", wood.statusText());
    }

    @Test
    void aTownWithoutMoneyCannotBuyFromThePlayer() {
        town.getUpgrades().unlockNode("basic_settlement");
        town.addResource("wood", 10);

        TradingViewModel.TradingResourceInfo broke = TradingViewModelBuilder.build(town).getResourceInfo().get("wood");
        assertTrue(broke.canBuy());
        assertFalse(broke.canSell());
        assertEquals("Town Broke", broke.statusText());

        town.addResource(TownStockService.emeraldId(), 100);
        TradingViewModel.TradingResourceInfo funded = TradingViewModelBuilder.build(town).getResourceInfo().get("wood");
        assertTrue(funded.canSell());
        assertEquals("Available", funded.statusText());
    }

    @Test
    void unregisteredStockIsListedByItemIdAndTheCurrencyIsNot() {
        town.addResource("minecraft:nether_star", 2);
        town.addResource(TownStockService.emeraldId(), 50);

        var info = TradingViewModelBuilder.build(town).getResourceInfo();

        assertEquals(2f, info.get("minecraft:nether_star").currentStock());
        assertFalse(info.containsKey("minecraft:emerald"));
    }
}
