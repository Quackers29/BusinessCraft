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
        return bid(lotValue, needRatio, wanted, currentHighest, courierCost, emeralds, jitter, 0.0,
                Double.POSITIVE_INFINITY);
    }

    /**
     * As {@link #bid(float, float, boolean, float, int, long, float)}, never below the seller's asking total
     * {@code minTotal} and never above {@code maxTotal}, the bidder's own cost of making the lot.
     *
     * @return the bid, or 0 if no bid fits between the two
     */
    public static int bid(float lotValue, float needRatio, boolean wanted, float currentHighest, int courierCost,
            long emeralds, float jitter, double minTotal, double maxTotal) {
        double ownCost = maxTotal < Double.POSITIVE_INFINITY ? maxTotal : Double.NaN;
        return quote(lotValue, needRatio, wanted, currentHighest, courierCost, emeralds, jitter, minTotal, ownCost, 0)
                .amount();
    }

    /** A bid and the most the town would have paid. {@code amount} 0 means no bid. */
    public record Bid(int amount, PriceLimit limit) {
    }

    /**
     * The bid for a lot between the seller's asking total and the most the town pays. That most is its market
     * budget (the lot's value times {@code contracts.maxBidMultiplier}, or {@code wantedBidMultiplier}, and at
     * most half its emeralds, after the courier fee) when it cannot make the good ({@code ownCostTotal} NaN);
     * otherwise its own cost of making the lot, raised towards the market budget by {@code urgency} (0 to 1),
     * and never more than it can spend.
     *
     * @param askTotal     the seller's asking price for the whole lot: the least a bid may be
     * @param ownCostTotal the bidder's own cost of making the whole lot, NaN when it cannot make it
     */
    public static Bid quote(float lotValue, float needRatio, boolean wanted, float currentHighest, int courierCost,
            long emeralds, float jitter, double askTotal, double ownCostTotal, double urgency) {
        ContractConfig config = ContractConfig.get();
        double smallestTotal = 1.0 + courierCost;
        double budget = Math.max(lotValue * (wanted ? config.wantedBidMultiplier : config.maxBidMultiplier),
                smallestTotal);
        double spendable = Math.min(emeralds, Math.max(emeralds * MAX_SPEND_SHARE, smallestTotal));
        double market = Math.min(budget, spendable) - courierCost;
        PriceLimit limit;
        if (Double.isNaN(ownCostTotal)) {
            limit = new PriceLimit(market, PriceLimit.MARKET);
        } else {
            double u = Math.max(0, Math.min(1, urgency));
            double most = Math.max(ownCostTotal, ownCostTotal + (market - ownCostTotal) * u);
            limit = new PriceLimit(Math.min(market, most),
                    most > ownCostTotal + ROUNDING_TOLERANCE ? PriceLimit.URGENT : PriceLimit.COST);
        }
        long ceiling = (long) Math.floor(limit.limit() + ROUNDING_TOLERANCE);
        ceiling = Math.min(ceiling, Integer.MAX_VALUE);
        long floor = (long) Math.max(1, Math.ceil(askTotal - ROUNDING_TOLERANCE));
        if (ceiling < 1 || ceiling < floor) {
            return new Bid(0, limit);
        }
        if (currentHighest > 0) {
            double increment = Math.max(MIN_BID_INCREMENT, currentHighest * MIN_BID_INCREMENT_SHARE);
            double raise = Math.max(Math.ceil(currentHighest + increment), floor);
            return new Bid(raise > ceiling ? 0 : (int) raise, limit);
        }
        float modifier = 0.80f + clamp01(needRatio) * 0.40f + jitter;
        float wealth = (float) Math.min(1.0, emeralds / (COMFORTABLE_WEALTH_FACTOR * (lotValue + courierCost)));
        // The tolerance keeps float noise from rounding a whole amount up
        double opening = Math.ceil(lotValue * modifier * wealth - ROUNDING_TOLERANCE);
        return new Bid((int) Math.max(floor, Math.min(opening, ceiling)), limit);
    }

    private static float clamp01(float value) {
        return Math.max(0f, Math.min(1f, value));
    }
}
