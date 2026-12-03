package com.quackers29.businesscraft.contract;

import com.quackers29.businesscraft.config.ContractConfig;

/** How towns size and price their sell contracts and what they bid. No world access. */
public final class ContractPricing {
    /** Units in a town's first lot of a resource. */
    public static final int STARTER_LOT_QUANTITY = 64;
    private static final double ROUNDING_TOLERANCE = 1.0e-3;
    private static final double MIN_BID_INCREMENT = 1.0;
    private static final double MIN_BID_INCREMENT_SHARE = 0.1;
    /** A town holding this many times a lot's cost opens at the full value; poorer towns open lower. */
    private static final double COMFORTABLE_WEALTH_FACTOR = 4.0;
    /** Most of its emeralds a town ties up in one lot, unless the smallest possible bid needs more. */
    private static final double MAX_SPEND_SHARE = 0.5;

    private ContractPricing() {
    }

    /** The largest lot a town offers: it doubles with every lot of that resource it has sold. */
    public static long lotLimit(long previousSales, int maxSellQuantity) {
        int doublings = (int) Math.max(0, Math.min(previousSales, 24));
        return Math.min((long) STARTER_LOT_QUANTITY << doublings, maxSellQuantity);
    }

    /**
     * Asking price per unit: from 5% above market with barely any excess down to 40% below it with
     * full storage.
     *
     * @param excessRatio 0 at the excess threshold, 1 at the storage cap
     * @param jitter      random price variation, as a share of the market price
     */
    public static float sellUnitPrice(float marketPrice, float excessRatio, float jitter) {
        float modifier = 0.05f - clamp01(excessRatio) * 0.45f;
        return Math.max(marketPrice * (1.0f + modifier + jitter), (float) ContractConfig.get().minSellPrice);
    }

    /** How badly a town needs a resource: 0 at the stock threshold, 1 when empty or wanted. */
    public static float needRatio(long stock, float threshold, boolean wanted) {
        if (wanted || threshold <= 0) {
            return 1.0f;
        }
        return clamp01((threshold - stock) / threshold);
    }

    /**
     * The whole emeralds a town bids on a lot, not counting the courier fee it escrows on top.
     * An opening bid follows need (80% to 120% of the lot's value) and shrinks with the town's
     * wealth, so a poor town still bids what it can instead of leaving the auction empty.
     *
     * @param lotValue market value of the whole lot
     * @param emeralds the town's spendable emeralds
     * @return the bid, or 0 if the town cannot or will not bid
     */
    public static int bid(float lotValue, float needRatio, boolean wanted, float currentHighest, int courierCost,
            long emeralds, float jitter) {
        ContractConfig config = ContractConfig.get();
        double smallestTotal = 1.0 + courierCost;
        double budget = Math.max(lotValue * (wanted ? config.wantedBidMultiplier : config.maxBidMultiplier),
                smallestTotal);
        double spendable = Math.min(emeralds, Math.max(emeralds * MAX_SPEND_SHARE, smallestTotal));
        long ceiling = (long) Math.floor(Math.min(budget, spendable) - courierCost);
        ceiling = Math.min(ceiling, Integer.MAX_VALUE);
        if (ceiling < 1) {
            return 0;
        }
        if (currentHighest > 0) {
            double increment = Math.max(MIN_BID_INCREMENT, currentHighest * MIN_BID_INCREMENT_SHARE);
            double raise = Math.ceil(currentHighest + increment);
            return raise > ceiling ? 0 : (int) raise;
        }
        float modifier = 0.80f + clamp01(needRatio) * 0.40f + jitter;
        float wealth = (float) Math.min(1.0, emeralds / (COMFORTABLE_WEALTH_FACTOR * (lotValue + courierCost)));
        // The tolerance keeps float noise from rounding a whole amount up
        double opening = Math.ceil(lotValue * modifier * wealth - ROUNDING_TOLERANCE);
        return (int) Math.max(1, Math.min(opening, ceiling));
    }

    private static float clamp01(float value) {
        return Math.max(0f, Math.min(1f, value));
    }
}
