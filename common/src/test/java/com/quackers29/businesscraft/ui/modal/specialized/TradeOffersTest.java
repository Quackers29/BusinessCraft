package com.quackers29.businesscraft.ui.modal.specialized;

import com.quackers29.businesscraft.town.viewmodel.TradingViewModel;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TradeOffersTest {
    private static final TradingViewModel.BuyOffer BREAD =
            new TradingViewModel.BuyOffer("minecraft:bread", "Bread", 0.5f, 20, "0.5");

    private static TradingViewModel model(int payoutCap, TradingViewModel.Allowance allowance) {
        return new TradingViewModel(Map.of(),
                Map.of("minecraft:bread", new TradingViewModel.ItemQuote("food", 0.5f)), "Emerald", "now",
                new TradingViewModel.Desk("Oakville", "minecraft:emerald", payoutCap, 1f, List.of(BREAD)),
                allowance);
    }

    @Test
    void aSaleShowsWhatTheTownWillPay() {
        TradingViewModel vm = model(10, TradingViewModel.Allowance.UNLIMITED);

        assertEquals("Earn: 8 Emerald", TradeOffers.sale(vm, "minecraft:bread", 16, true).headline());
        assertEquals("Earn: 10 Emerald", TradeOffers.sale(vm, "minecraft:bread", 64, true).headline(),
                "capped by the server's figure");
        assertEquals("Earn: 3 Emerald", TradeOffers.sale(vm, "minecraft:dirt", 3, true).headline(),
                "unquoted items use the server's default price");
    }

    @Test
    void salesTheServerWouldRefuseAreDisabled() {
        TradingViewModel vm = model(10, TradingViewModel.Allowance.UNLIMITED);

        assertFalse(TradeOffers.sale(null, "minecraft:bread", 4, true).allowed());
        assertFalse(TradeOffers.sale(vm, null, 0, true).allowed());
        assertFalse(TradeOffers.sale(vm, "minecraft:emerald", 4, true).allowed());
        assertFalse(TradeOffers.sale(vm, "minecraft:bread", 4, false).allowed());
        assertFalse(TradeOffers.sale(vm, "minecraft:bread", 1, true).allowed());
        assertFalse(TradeOffers.sale(model(0, TradingViewModel.Allowance.UNLIMITED), "minecraft:bread", 4, true)
                .allowed());
    }

    @Test
    void aPurchaseNeedsStockFundsAndATradeLeft() {
        TradingViewModel vm = model(10, TradingViewModel.Allowance.of(20, 19));

        assertTrue(TradeOffers.purchase(vm, BREAD, 16, 8).allowed());
        assertEquals("You have 7", TradeOffers.purchase(vm, BREAD, 16, 7).detail());
        assertEquals("Only 20 in stock", TradeOffers.purchase(vm, BREAD, 64, 99).detail());
        assertFalse(TradeOffers.purchase(vm, null, 1, 99).allowed());

        TradeOffers.Preview spent = TradeOffers.purchase(model(10, TradingViewModel.Allowance.of(20, 20)), BREAD, 1, 99);
        assertFalse(spent.allowed());
        assertEquals(TradeOffers.LIMIT_REACHED, spent.detail());
    }
}
