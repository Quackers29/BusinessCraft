package com.quackers29.businesscraft.economy;

/**
 * Whole-currency amounts for the value of a manual trade. Sales round down and purchases round up,
 * so rounding never creates currency.
 */
public final class TradePricing {
    private static final double WHOLE_EPSILON = 1.0e-4;

    private TradePricing() {
    }

    /** Currency owed for a sale worth {@code value}, capped by the town's funds and the per-trade maximum. */
    public static int saleValue(double value, long townCurrency, int maxPayment) {
        if (!Double.isFinite(value) || value < 1.0D - WHOLE_EPSILON || townCurrency <= 0 || maxPayment <= 0) {
            return 0;
        }
        return (int) Math.min(Math.min((long) (value + WHOLE_EPSILON), townCurrency), maxPayment);
    }

    /** Currency a purchase worth {@code value} costs, at least 1; or -1 when it cannot be charged. */
    public static int purchaseCost(double value) {
        if (!Double.isFinite(value) || value <= 0 || value > Integer.MAX_VALUE) {
            return -1;
        }
        return (int) Math.max(1L, (long) Math.ceil(value - WHOLE_EPSILON));
    }
}
