package com.quackers29.businesscraft.town.viewmodel;

import com.quackers29.businesscraft.mc.Currency;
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

        town.addResource(Currency.ledgerId(), 100);
        TradingViewModel.TradingResourceInfo funded = TradingViewModelBuilder.build(town).getResourceInfo().get("wood");
        assertTrue(funded.canSell());
        assertEquals("Available", funded.statusText());
    }

    @Test
    void theTownOffersItsStockWithBothPricesButNeverItsCurrency() {
        town.getUpgrades().unlockNode("basic_settlement");
        town.addResource("wood", 12);
        town.addResource(Currency.ledgerId(), 30);
        GlobalMarket.get().setPrice("wood", 1f);

        TradingViewModel vm = TradingViewModelBuilder.build(town);

        var offers = vm.getDesk().offers();
        assertEquals(1, offers.size());
        assertEquals(12, offers.get(0).available());
        assertEquals("1", offers.get(0).quote().globalDisplay());
        // 12 wood against a buy target of 100 (the floor for a resource the town does not use)
        assertEquals("1.44", offers.get(0).quote().townDisplay(), "nearly out of stock");
        assertEquals(30, vm.getDesk().salePayoutCap());
        assertEquals(town.getName(), vm.getDesk().townName());
        assertNull(vm.getQuote("minecraft:emerald"));
    }

    /** MA.13: the client looks an item up in the quotes and never reads the resource registry. */
    @Test
    void itemsAreQuotedAtTheirUnitValue() {
        var equivalents = ResourceRegistry.get("iron").getEquivalents();
        equivalents.put(ResourceId.parse("iron_block"), 9f);

        TradingViewModel vm = TradingViewModelBuilder.build(town);

        assertEquals(vm.getQuote("minecraft:iron_ingot").market().globalPrice() * 9,
                vm.getQuote("minecraft:iron_block").market().globalPrice(), 1e-6);
        assertEquals("iron", vm.getQuote("minecraft:iron_block").resourceId());
        assertNull(vm.getQuote("minecraft:dirt"));
    }

    @Test
    void itemsOffTheMarketAreNeitherQuotedNorOffered() {
        town.addResource("minecraft:nether_star", 2);

        TradingViewModel vm = TradingViewModelBuilder.build(town);

        assertNull(vm.getQuote("minecraft:nether_star"));
        assertTrue(vm.getDesk().offers().isEmpty());
        assertFalse(vm.getResourceInfo().containsKey("minecraft:nether_star"));
    }
}
