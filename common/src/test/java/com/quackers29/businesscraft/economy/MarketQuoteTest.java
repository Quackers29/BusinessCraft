package com.quackers29.businesscraft.economy;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Town prices from the target range, and the spread on top of them. */
class MarketQuoteTest {
    /** Cap 1000 with a target range of 600 to 800. */
    private static MarketQuote at(double stock, double offset) {
        return new MarketQuote(1.0, offset, stock, 1000, 600, 800, 1);
    }

    @Test
    void aTownPaysMoreBelowItsRangeAboutGlobalInsideAndLessAbove() {
        assertEquals(1.5, at(0, 0).townPrice(), 1e-9);
        assertEquals(1.25, at(300, 0).townPrice(), 1e-9);
        assertEquals(1.0, at(600, 0).townPrice(), 1e-9);
        assertEquals(1.0, at(800, 0).townPrice(), 1e-9);
        assertEquals(0.75, at(900, 0).townPrice(), 1e-9);
        assertEquals(0.5, at(1000, 0).townPrice(), 1e-9);
        assertEquals(0.5, at(5000, 0).townPrice(), 1e-9);
    }

    @Test
    void aTownWithNoStorageForAnItemUsesTheGlobalPrice() {
        assertEquals(1.0, new MarketQuote(1.0, 0, 0, 0, 0, 0, 1).townPrice(), 1e-9);
    }

    @Test
    void theSpreadIsAQuarterEitherSide() {
        TradeSpread spread = TradeSpread.forPlayer(UUID.randomUUID(), null);

        assertEquals(1.25, spread.playerPays());
        assertEquals(0.75, spread.playerReceives());
    }

    @Test
    void buyingThenSellingBackTheSameGoodsNeverProfits() {
        TradeSpread spread = TradeSpread.STANDARD;
        for (double stock : new double[] { 64, 600, 650, 800, 840, 1000 }) {
            for (double offset : new double[] { -MarketImpact.MAX_OFFSET, 0, MarketImpact.MAX_OFFSET }) {
                for (int count : new int[] { 1, 16, 64, 576 }) {
                    if (count > stock) {
                        continue;
                    }
                    MarketQuote before = at(stock, offset);
                    double paid = before.purchaseValue(count) * spread.playerPays();
                    double back = at(stock - count, MarketImpact.afterTrade(offset, count, false))
                            .saleValue(count) * spread.playerReceives();
                    assertTrue(back < paid, stock + " " + offset + " " + count);

                    double earned = before.saleValue(count) * spread.playerReceives();
                    double rebuy = at(stock + count, MarketImpact.afterTrade(offset, count, true))
                            .purchaseValue(count) * spread.playerPays();
                    assertTrue(earned < rebuy, stock + " " + offset + " " + count);
                }
            }
        }
    }

    @Test
    void sellingItemByItemAfterBuyingInBulkNeverProfits() {
        MarketQuote before = at(640, 0);
        double paid = before.purchaseValue(64) * TradeSpread.STANDARD.playerPays();
        double stock = 576;
        double offset = MarketImpact.afterTrade(0, 64, false);
        double earned = 0;
        for (int i = 0; i < 64; i++) {
            earned += at(stock, offset).saleValue(1) * TradeSpread.STANDARD.playerReceives();
            stock++;
            offset = MarketImpact.afterTrade(offset, 1, true);
        }
        assertTrue(earned < paid);
    }
}
