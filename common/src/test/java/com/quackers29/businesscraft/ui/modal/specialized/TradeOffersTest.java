package com.quackers29.businesscraft.ui.modal.specialized;

import com.quackers29.businesscraft.economy.MarketQuote;
import com.quackers29.businesscraft.economy.TradeSpread;
import com.quackers29.businesscraft.town.viewmodel.TradingViewModel;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TradeOffersTest {
    // No target range, no player effect: 1 emerald a loaf at the town
    private static final TradingViewModel.ItemQuote QUOTE = new TradingViewModel.ItemQuote("food",
            new MarketQuote(1.0, 0.0, 0, 0, 0, 0, 1), "1", "1");
    private static final TradingViewModel.BuyOffer BREAD =
            new TradingViewModel.BuyOffer("minecraft:bread", "Bread", QUOTE, 20);

    private static TradingViewModel model(int payoutCap, TradingViewModel.Allowance allowance) {
        return new TradingViewModel(Map.of(),
                Map.of("minecraft:bread", QUOTE), "Emerald", "now",
                new TradingViewModel.Desk("Oakville", "minecraft:emerald", payoutCap, List.of(BREAD)),
                allowance, TradeSpread.STANDARD);
    }

    @Test
    void aSaleShowsWhatTheTownWillPayAfterTheSpread() {
        TradingViewModel vm = model(10, TradingViewModel.Allowance.UNLIMITED);

        // 8 loaves at 0.75, less the price drop the sale itself causes
        assertEquals("Earn: 5 Emerald", TradeOffers.sale(vm, "minecraft:bread", 8, true).headline());
        assertEquals("Earn: 10 Emerald", TradeOffers.sale(vm, "minecraft:bread", 64, true).headline(),
                "capped by the server's figure");
        assertEquals("Town 1  Global 1", TradeOffers.prices(QUOTE));
    }

    @Test
    void anItemOffTheMarketCannotBeSold() {
        TradeOffers.Preview preview =
                TradeOffers.sale(model(10, TradingViewModel.Allowance.UNLIMITED), "minecraft:stick", 64, true);

        assertEquals(TradeOffers.NOT_TRADED, preview.headline());
        assertFalse(preview.allowed());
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

        assertTrue(TradeOffers.purchase(vm, BREAD, 16, 21).allowed());
        assertEquals("You have 7", TradeOffers.purchase(vm, BREAD, 16, 7).detail());
        assertEquals("Only 20 in stock", TradeOffers.purchase(vm, BREAD, 64, 99).detail());
        assertFalse(TradeOffers.purchase(vm, null, 1, 99).allowed());

        TradeOffers.Preview spent = TradeOffers.purchase(model(10, TradingViewModel.Allowance.of(20, 20)), BREAD, 1, 99);
        assertFalse(spent.allowed());
        assertEquals(TradeOffers.LIMIT_REACHED, spent.detail());
    }
}
