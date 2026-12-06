package com.quackers29.businesscraft.contract;

/**
 * The most a town bids or the least it asks, and why: {@code cost} (its own cost of making the goods),
 * {@code urgent} (short of a good it cannot make fast enough), {@code market} (it cannot make the good; its
 * budget limits it), {@code storage} (a nearly full store) or {@code cash} (short of money).
 *
 * @param limit emeralds per unit for an ask, for the whole lot for a bid
 */
public record PriceLimit(double limit, String reason) {
    public static final String COST = "cost";
    public static final String URGENT = "urgent";
    public static final String MARKET = "market";
    public static final String STORAGE = "storage";
    public static final String CASH = "cash";
}
