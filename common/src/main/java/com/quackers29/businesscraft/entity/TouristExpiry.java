package com.quackers29.businesscraft.entity;

/**
 * Tourist lifespan rules. A {@code tourists.touristExpiryMinutes} of 0 or less
 * means tourists never expire.
 */
public final class TouristExpiry {
    /** Countdown value of a tourist that has no time limit, in ticks and in seconds. */
    public static final int NEVER = -1;

    private TouristExpiry() {
    }

    /** Countdown a tourist starts with, or {@link #NEVER}. */
    public static int initialTicks(double expiryMinutes) {
        if (expiryMinutes <= 0) {
            return NEVER;
        }
        return (int) Math.max(1, Math.min(Integer.MAX_VALUE, expiryMinutes * 60 * 20));
    }

    /** True when a stationary tourist's countdown should advance. */
    public static boolean countsDown(boolean expiryEnabled, double expiryMinutes, int remainingTicks) {
        return expiryEnabled && expiryMinutes > 0 && remainingTicks != NEVER;
    }

    /** Whole seconds left for display, keeping {@link #NEVER}. */
    public static int remainingSeconds(int remainingTicks) {
        return remainingTicks == NEVER ? NEVER : Math.max(0, remainingTicks) / 20;
    }
}
