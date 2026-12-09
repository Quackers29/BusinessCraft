package com.quackers29.businesscraft.economy;

/**
 * Real-time tick lengths for graph history. Graphs measure active server time (20 ticks per
 * second), not Minecraft days, so a closed world leaves no gap.
 *
 * <p>The graph clock is the overworld game time times {@link #clockScale()}. It is 1 in every real
 * world; the showcase production world raises it so sampling, history tiers, time ranges and axis
 * labels all run as many times faster as its economy does.
 */
public final class HistoryTime {
    public static final long TICKS_PER_SECOND = 20L;
    public static final long TICKS_PER_MINUTE = 60L * TICKS_PER_SECOND;
    public static final long TICKS_PER_HOUR = 60L * TICKS_PER_MINUTE;
    public static final long TICKS_PER_DAY = 24L * TICKS_PER_HOUR;

    private static volatile long clockScale = 1L;

    private HistoryTime() {
    }

    /** The graph clock at {@code gameTime}: game ticks times the clock scale. */
    public static long clock(long gameTime) {
        return gameTime * clockScale;
    }

    public static long clockScale() {
        return clockScale;
    }

    /** Dev and test hook: how many times faster than real time graph history runs (at least 1). */
    public static void setClockScale(long scale) {
        clockScale = Math.max(1L, scale);
    }
}
