package com.quackers29.businesscraft.economy;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TradePricingTest {

    @Test
    void purchasesRoundUpAndCostAtLeastOne() {
        assertEquals(8, TradePricing.purchaseCost(7.5));
        assertEquals(1, TradePricing.purchaseCost(0.0001));
        assertEquals(1, TradePricing.purchaseCost(10 * 0.1f), "float noise does not add an emerald");
        assertEquals(-1, TradePricing.purchaseCost(0));
        assertEquals(-1, TradePricing.purchaseCost(Double.NaN));
        assertEquals(-1, TradePricing.purchaseCost(6.4e31));
    }

    @Test
    void roundingNeverMakesMoney() {
        for (double value : new double[] { 0.003, 0.9999, 1, 1.5, 13.25, 848 }) {
            assertTrue(TradePricing.saleValue(value, 1_000_000, 1_000_000) <= TradePricing.purchaseCost(value));
        }
    }
}
