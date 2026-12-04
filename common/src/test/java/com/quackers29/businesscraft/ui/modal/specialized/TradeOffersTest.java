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
    private static final TradingViewModel.Budget AMPLE = TradingViewModel.Budget.of(64, 0, "Emerald");
    // No target range, no player effect: 1 emerald a loaf at the town
    private static final TradingViewModel.ItemQuote QUOTE = new TradingViewModel.ItemQuote("food",
            new MarketQuote(1.0, 0.0, 0, 0, 0, 0, 1), "1", "1");
    private static final TradingViewModel.BuyOffer BREAD =
            new TradingViewModel.BuyOffer("minecraft:bread", "Bread", QUOTE, 20);

    private static TradingViewModel model(int payoutCap, TradingViewModel.Budget budget) {
        return new TradingViewModel(Map.of(),
                Map.of("minecraft:bread", QUOTE), "Emerald", "now",
                new TradingViewModel.Desk("Oakville", "minecraft:emerald", payoutCap, List.of(BREAD)),
                budget, TradeSpread.STANDARD);
    }

    @Test
    void aSaleShowsWhatTheTownWillPayAfterTheSpread() {
        TradingViewModel vm = model(10, AMPLE);

        // 8 loaves at 0.75, less the price drop the sale itself causes
        assertEquals("Earn: 5 Emerald", TradeOffers.sale(vm, "minecraft:bread", 8, true).headline());
        assertEquals("Earn: 10 Emerald", TradeOffers.sale(vm, "minecraft:bread", 64, true).headline(),
                "capped by the server's figure");
        assertEquals("Town 1  Global 1", TradeOffers.prices(QUOTE));
    }

    @Test
    void anItemOffTheMarketCannotBeSold() {
        TradeOffers.Preview preview =
                TradeOffers.sale(model(10, AMPLE), "minecraft:stick", 64, true);

        assertEquals(TradeOffers.NOT_TRADED, preview.headline());
        assertFalse(preview.allowed());
    }

    @Test
    void salesTheServerWouldRefuseAreDisabled() {
        TradingViewModel vm = model(10, AMPLE);

        assertFalse(TradeOffers.sale(null, "minecraft:bread", 4, true).allowed());
        assertFalse(TradeOffers.sale(vm, null, 0, true).allowed());
        assertFalse(TradeOffers.sale(vm, "minecraft:emerald", 4, true).allowed());
        assertFalse(TradeOffers.sale(vm, "minecraft:bread", 4, false).allowed());
        assertFalse(TradeOffers.sale(vm, "minecraft:bread", 1, true).allowed());
        assertFalse(TradeOffers.sale(model(0, AMPLE), "minecraft:bread", 4, true)
                .allowed());
    }

    @Test
    void aPurchaseNeedsStockFundsAndBudget() {
        TradingViewModel vm = model(10, AMPLE);

        assertTrue(TradeOffers.purchase(vm, BREAD, 16, 21).allowed());
        assertEquals("You have 7", TradeOffers.purchase(vm, BREAD, 16, 7).detail());
        assertEquals("Only 20 in stock", TradeOffers.purchase(vm, BREAD, 64, 99).detail());
        assertFalse(TradeOffers.purchase(vm, null, 1, 99).allowed());

        TradingViewModel nearlySpent = model(10, TradingViewModel.Budget.of(48, 45, "Emerald"));
        assertEquals("Over budget: 3 left", TradeOffers.purchase(nearlySpent, BREAD, 16, 99).detail());
        assertFalse(TradeOffers.sale(nearlySpent, "minecraft:bread", 8, true).allowed());
        TradingViewModel spent = model(10, TradingViewModel.Budget.of(48, 48, "Emerald"));
        assertEquals(TradeOffers.NO_BUDGET, TradeOffers.purchase(spent, BREAD, 1, 99).detail());
    }

    @Test
    void theHeaderShowsWhatIsLeftOfTheBudget() {
        assertEquals("Budget today: 37 / 48 emeralds", TradingViewModel.Budget.of(48, 11, "Emerald").text());
    }
}
