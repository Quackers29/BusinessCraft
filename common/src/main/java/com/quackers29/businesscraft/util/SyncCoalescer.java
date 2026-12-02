package com.quackers29.businesscraft.util;

/**
 * Collapses a stream of changes into at most one sync per interval. The first change after a quiet
 * spell syncs at once, and the last change is never lost.
 */
public final class SyncCoalescer {
    private boolean pending;
    private long nextAllowed = Long.MIN_VALUE;

    public void markPending() {
        pending = true;
    }

    /** Call every tick; true when the pending changes should be synced now. */
    public boolean takeDue(long gameTime, int intervalTicks) {
        if (!pending || gameTime < nextAllowed) {
            return false;
        }
        pending = false;
        nextAllowed = gameTime + Math.max(1, intervalTicks);
        return true;
    }
}
