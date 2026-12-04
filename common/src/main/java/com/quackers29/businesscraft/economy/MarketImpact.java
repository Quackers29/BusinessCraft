package com.quackers29.businesscraft.economy;

/**
 * How player trades move the global price index. The move is held as an offset on the logarithm of
 * the price, so equal sales and purchases cancel out, and it fades back to the town-driven price.
 */
public final class MarketImpact {
    /** Offset one traded unit adds or removes: about 6% for 64 units. */
    public static final double OFFSET_PER_UNIT = 0.001;
    /** Players alone can at most halve or double a price. */
    public static final double MAX_OFFSET = Math.log(2.0);
    /** Server game ticks for an offset to halve: one in-game day. */
    public static final long HALF_LIFE_TICKS = 24000L;
    private static final double NEGLIGIBLE_OFFSET = 1.0e-4;

    private MarketImpact() {
    }

    /** The offset after players sell ({@code sale}) or buy {@code units} of a resource. */
    public static double afterTrade(double offset, double units, boolean sale) {
        double moved = offset + (sale ? -units : units) * OFFSET_PER_UNIT;
        return Math.max(-MAX_OFFSET, Math.min(MAX_OFFSET, moved));
    }

    /** The offset left after {@code ticks} without trades; 0 once it no longer matters. */
    public static double decayed(double offset, long ticks) {
        double left = offset * Math.pow(0.5, (double) ticks / HALF_LIFE_TICKS);
        return Math.abs(left) < NEGLIGIBLE_OFFSET ? 0.0 : left;
    }
}
