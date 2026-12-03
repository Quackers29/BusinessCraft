package com.quackers29.businesscraft.contract;

import com.quackers29.businesscraft.config.ContractConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ContractPricingTest {
    private ContractConfig saved;

    @BeforeEach
    void setUp() {
        saved = ContractConfig.get();
        ContractConfig.use(new ContractConfig());
    }

    @AfterEach
    void tearDown() {
        ContractConfig.use(saved);
    }

    private static int opening(float value, int courier, long emeralds) {
        return ContractPricing.bid(value, 1f, false, 0f, courier, emeralds, 0f);
    }

    @Test
    void aRichTownOpensAtTheNeedBasedValue() {
        assertEquals(120, opening(100f, 0, 10_000));
        assertEquals(80, ContractPricing.bid(100f, 0f, false, 0f, 0, 10_000, 0f));
    }

    @Test
    void openingBidsShrinkWithWealthInsteadOfStalling() {
        int comfortable = opening(100f, 10, 440);
        int modest = opening(100f, 10, 220);
        int poor = opening(100f, 10, 40);
        assertTrue(comfortable > modest && modest > poor && poor > 0,
                comfortable + " > " + modest + " > " + poor);
        assertTrue(poor + 10 <= 20, "at most half the emeralds go into one lot");
    }

    @Test
    void theSmallestBidIsPossibleWithExactlyThatMuch() {
        assertEquals(1, opening(100f, 10, 11));
        assertEquals(0, opening(100f, 10, 10));
        assertEquals(0, opening(100f, 0, 0));
    }

    @Test
    void cheapLotsStillGetAOneEmeraldBid() {
        assertEquals(1, opening(0.01f, 20, 500));
    }

    @Test
    void raisesBeatTheLeaderOrStop() {
        assertEquals(55, ContractPricing.bid(100f, 1f, false, 50f, 0, 10_000, 0f));
        assertEquals(3, ContractPricing.bid(100f, 1f, false, 2f, 0, 10_000, 0f));
        // budget is 3x the value, or 5x when wanted
        assertEquals(0, ContractPricing.bid(100f, 1f, false, 300f, 0, 10_000, 0f));
        assertEquals(330, ContractPricing.bid(100f, 1f, true, 300f, 0, 10_000, 0f));
        // and never more than half of what the town holds
        assertEquals(0, ContractPricing.bid(100f, 1f, false, 50f, 0, 100, 0f));
    }

    @Test
    void lotsStartSmallAndDoubleWithEachSale() {
        assertEquals(64, ContractPricing.lotLimit(0, 10_000));
        assertEquals(256, ContractPricing.lotLimit(2, 10_000));
        assertEquals(10_000, ContractPricing.lotLimit(500, 10_000));
        assertEquals(16, ContractPricing.lotLimit(0, 16));
    }

    @Test
    void askingPriceFallsAsStorageFills() {
        assertEquals(10.5f, ContractPricing.sellUnitPrice(10f, 0f, 0f), 1e-5f);
        assertEquals(6f, ContractPricing.sellUnitPrice(10f, 2f, 0f), 1e-5f);
        assertEquals((float) ContractConfig.get().minSellPrice, ContractPricing.sellUnitPrice(0.01f, 1f, 0f), 1e-6f);
    }
}
