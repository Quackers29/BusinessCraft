package com.quackers29.businesscraft.menu;

import com.quackers29.businesscraft.config.ConfigLoader;

/**
 * Decides when an open Town Interface menu sends the town overview: once as soon as it can,
 * then at most once per {@code general.overviewRefreshTicks}. Never while the town is missing.
 */
final class OverviewSyncSchedule {
    private boolean needsImmediateSync = true;
    private long lastSyncTick;

    boolean takeDue(boolean townPresent, long gameTime) {
        if (!townPresent) {
            return false;
        }
        if (!needsImmediateSync && gameTime - lastSyncTick < ConfigLoader.overviewRefreshTicks) {
            return false;
        }
        needsImmediateSync = false;
        lastSyncTick = gameTime;
        return true;
    }
}
