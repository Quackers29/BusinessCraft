package com.quackers29.businesscraft.economy;

import com.quackers29.businesscraft.config.GeneralConfig;
import com.quackers29.businesscraft.town.Town;

import java.util.Map;
import java.util.UUID;

/**
 * Takes a graph sample every {@code general.historySampleSeconds} of server time, on its own
 * clock: stats and stock are recorded even when trading is off or nothing is listed.
 */
public final class GraphHistorySampler {

    private GraphHistorySampler() {
    }

    /** Ticks between samples from the current config. */
    public static long intervalTicks() {
        return GeneralConfig.get().historySampleSeconds * HistoryTime.TICKS_PER_SECOND;
    }

    /** Whether a sample is due at {@code nowTick}. A clock that went backwards samples at once. */
    public static boolean isDue(long lastSampleTick, long nowTick, long intervalTicks) {
        if (nowTick < 0L) {
            return false;
        }
        if (lastSampleTick == GraphHistory.NO_SAMPLE_TICK || nowTick < lastSampleTick) {
            return true;
        }
        return nowTick - lastSampleTick >= Math.max(1L, intervalTicks);
    }

    /**
     * Records every metric of {@code towns} when a sample is due, prunes removed towns and flags
     * the history for saving.
     *
     * @return true if a sample was taken
     */
    public static boolean sample(GraphHistory history, long nowTick, Map<UUID, Town> towns, long intervalTicks) {
        if (!isDue(history.getLastSampleTick(), nowTick, intervalTicks)) {
            return false;
        }
        TownGraphMetrics.recordAll(history, nowTick, towns.values());
        history.pruneTownsNotIn(towns.keySet());
        history.setLastSampleTick(nowTick);
        history.markDirty();
        return true;
    }
}
