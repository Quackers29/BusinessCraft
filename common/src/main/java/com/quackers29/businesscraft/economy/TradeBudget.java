package com.quackers29.businesscraft.economy;

/**
 * The most emerald value one player may trade with one town in an in-game day. It grows with how
 * full the town's emerald store is, so a poor town does little business.
 */
public final class TradeBudget {
    /** The budget at a town whose emerald store is full. */
    public static final int MAX_BUDGET = 64;

    private TradeBudget() {
    }

    /** {@code 64 x emeralds / capacity}, rounded down and held between 0 and 64. */
    public static int daily(long emeralds, double capacity) {
        if (emeralds <= 0 || !(capacity > 0)) {
            return 0;
        }
        return (int) Math.min(MAX_BUDGET, Math.floor(MAX_BUDGET * (double) emeralds / capacity));
    }
}
