package com.quackers29.businesscraft.economy;

/**
 * Whole-currency amounts for manual trades at the global market price. Sales round down and
 * purchases round up, so buying and selling the same goods never creates currency.
 */
public final class TradePricing {
    private static final double WHOLE_EPSILON = 1.0e-4;

    private TradePricing() {
    }

    /** Currency owed for a sale, capped by what the town holds and by the per-trade maximum. */
    public static int saleValue(int count, float pricePerItem, long townCurrency, int maxPayment) {
        double value = (double) count * pricePerItem;
        if (!Double.isFinite(value) || value < 1.0D || townCurrency <= 0 || maxPayment <= 0) {
            return 0;
        }
        return (int) Math.min(Math.min((long) value, townCurrency), maxPayment);
    }

    /** Currency a purchase costs, at least 1; or -1 when the price cannot be charged. */
    public static int purchaseCost(int count, float pricePerItem) {
        double value = (double) count * pricePerItem;
        if (count <= 0 || !Double.isFinite(value) || value <= 0 || value > Integer.MAX_VALUE) {
            return -1;
        }
        return (int) Math.max(1L, (long) Math.ceil(value - WHOLE_EPSILON));
    }
}
