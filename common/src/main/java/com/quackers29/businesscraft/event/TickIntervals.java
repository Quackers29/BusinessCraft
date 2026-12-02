package com.quackers29.businesscraft.event;

/** Throttling driven by the ticking object's own age, so one player's ticks never shift another's. */
public final class TickIntervals {
    private TickIntervals() {
    }

    public static boolean isDue(int tickCount, int intervalTicks) {
        return tickCount % intervalTicks == 0;
    }
}
