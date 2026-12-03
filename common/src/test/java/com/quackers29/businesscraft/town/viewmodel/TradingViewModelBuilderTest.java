package com.quackers29.businesscraft.town.viewmodel;

import com.quackers29.businesscraft.economy.GlobalMarket;
import com.quackers29.businesscraft.core.ResourceId;
import com.quackers29.businesscraft.economy.ResourceRegistry;
import com.quackers29.businesscraft.town.service.TownStockService;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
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
    void theTownOffersItsStockAtTheMarketPriceButNeverItsCurrency() {
        town.addResource("wood", 12);
        town.addResource(TownStockService.emeraldId(), 30);
        GlobalMarket.get().setPrice("wood", 0.25f);

        TradingViewModel vm = TradingViewModelBuilder.build(town);

        var offers = vm.getDesk().offers();
        assertEquals(1, offers.size());
        assertEquals(12, offers.get(0).available());
        assertEquals(0.25f, offers.get(0).pricePerItem());
        assertEquals("0.25", offers.get(0).priceDisplay());
        assertEquals(30, vm.getDesk().salePayoutCap());
        assertEquals(town.getName(), vm.getDesk().townName());
        assertNull(vm.getQuote("minecraft:emerald"));
    }

    /** MA.13: the client looks an item up in the quotes and never reads the resource registry. */
    @Test
    void itemsAreQuotedAtTheirUnitValue() {
        var equivalents = ResourceRegistry.get("iron").getEquivalents();
        equivalents.put(ResourceId.parse("iron_block"), 9f);
        town.addResource("minecraft:nether_star", 1);

        TradingViewModel vm = TradingViewModelBuilder.build(town);
        float iron = vm.getResourceInfo().get("iron").pricePerUnit();

        assertEquals(new TradingViewModel.ItemQuote("iron", iron * 9f), vm.getQuote("minecraft:iron_block"));
        assertEquals("minecraft:nether_star", vm.getQuote("minecraft:nether_star").resourceId());
        assertNull(vm.getQuote("minecraft:dirt"));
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
