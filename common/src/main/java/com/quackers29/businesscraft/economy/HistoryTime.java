package com.quackers29.businesscraft.economy;

/**
 * Real-time tick lengths for graph history. Graphs measure active server time (20 ticks per
 * second), not Minecraft days, so a closed world leaves no gap.
 */
public final class HistoryTime {
    public static final long TICKS_PER_SECOND = 20L;
    public static final long TICKS_PER_MINUTE = 60L * TICKS_PER_SECOND;
    public static final long TICKS_PER_HOUR = 60L * TICKS_PER_MINUTE;
    public static final long TICKS_PER_DAY = 24L * TICKS_PER_HOUR;

    private HistoryTime() {
    }
}
