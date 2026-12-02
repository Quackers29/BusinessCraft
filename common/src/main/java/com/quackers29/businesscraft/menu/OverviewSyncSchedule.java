package com.quackers29.businesscraft.menu;

/**
 * Decides when an open Town Interface menu sends the town overview: once as soon as it can,
 * then at most once per refresh period. Never while the town is missing.
 */
final class OverviewSyncSchedule {
    private static final long REFRESH_TICKS = 20;

    private boolean needsImmediateSync = true;
    private long lastSyncTick;

    boolean takeDue(boolean townPresent, long gameTime) {
        if (!townPresent) {
            return false;
        }
        if (!needsImmediateSync && gameTime - lastSyncTick < REFRESH_TICKS) {
            return false;
        }
        needsImmediateSync = false;
        lastSyncTick = gameTime;
        return true;
    }
}
