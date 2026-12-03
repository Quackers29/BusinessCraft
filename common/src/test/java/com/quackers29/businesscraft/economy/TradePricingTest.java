package com.quackers29.businesscraft.economy;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TradePricingTest {

    @Test
    void purchasesRoundUpAndCostAtLeastOne() {
        assertEquals(8, TradePricing.purchaseCost(15, 0.5f));
        assertEquals(1, TradePricing.purchaseCost(1, 0.0001f));
        assertEquals(1, TradePricing.purchaseCost(10, 0.1f), "float noise does not add an emerald");
        assertEquals(-1, TradePricing.purchaseCost(0, 1f));
        assertEquals(-1, TradePricing.purchaseCost(1, Float.NaN));
        assertEquals(-1, TradePricing.purchaseCost(64, 1.0e30f));
    }

    @Test
    void buyingAndSellingBackNeverMakesMoney() {
        for (float price : new float[] { 0.003f, 0.1f, 0.4f, 1f, 1.7f, 13.25f }) {
            for (int count = 1; count <= 64; count++) {
                assertTrue(TradePricing.saleValue(count, price, 1_000_000, 1_000_000)
                        <= TradePricing.purchaseCost(count, price), price + " x" + count);
            }
        }
    }
}
