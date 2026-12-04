package com.quackers29.businesscraft.economy;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Pure, loader-neutral interval sampler for {@link MarketPriceHistory}.
 * <p>
 * Drives periodic sampling from an injected game-time tick source and price lookup functions,
 * with bounded catch-up when server game time jumps forward.
 */
public final class MarketHistorySampler {

    /**
     * Maximum number of samples recorded in a single tick if game time jumped far ahead.
     * Prevents large loops or flooding the ring buffer with identical prices after a time jump.
     */
    public static final int MAX_CATCHUP_SAMPLES = 4;

    @FunctionalInterface
    public interface GlobalPriceSource {
        /** Returns a positive finite price for {@code resourceId}, or {@code NaN}/{@code <= 0} if unpriced. */
        float price(String resourceId);
    }

    @FunctionalInterface
    public interface TownPriceSource {
        /** Returns a positive finite market price index for {@code townId} and {@code resourceId}, or {@code NaN}/{@code <= 0} if unpriced. */
        float price(UUID townId, String resourceId);
    }

    private final MarketPriceHistory history;
    private final long intervalTicks;
    private final int maxCatchupSamples;

    public MarketHistorySampler(MarketPriceHistory history) {
        this(history, MarketPriceHistory.SAMPLE_INTERVAL_TICKS, MAX_CATCHUP_SAMPLES);
    }

    public MarketHistorySampler(MarketPriceHistory history, long intervalTicks, int maxCatchupSamples) {
        if (history == null) {
            throw new IllegalArgumentException("history must not be null");
        }
        if (intervalTicks <= 0L) {
            throw new IllegalArgumentException("intervalTicks must be positive: " + intervalTicks);
        }
        if (maxCatchupSamples <= 0) {
            throw new IllegalArgumentException("maxCatchupSamples must be positive: " + maxCatchupSamples);
        }
        this.history = history;
        this.intervalTicks = intervalTicks;
        this.maxCatchupSamples = maxCatchupSamples;
    }

    public long getIntervalTicks() {
        return intervalTicks;
    }

    public int getMaxCatchupSamples() {
        return maxCatchupSamples;
    }

    /**
     * Advances the sampler to {@code currentTick}, recording 0 to {@link #getMaxCatchupSamples()}
     * snapshots as intervals elapse.
     *
     * @return the number of snapshots recorded during this call (0 on non-boundary ticks)
     */
    public int tick(long currentTick,
            Collection<String> resourceIds,
            Collection<UUID> townIds,
            GlobalPriceSource globalPrices,
            TownPriceSource townPrices) {
        if (currentTick < 0L) {
            return 0;
        }
        long last = history.getLastSampleTick();
        if (last == MarketPriceHistory.NO_SAMPLE_TICK) {
            recordSnapshot(currentTick, resourceIds, townIds, globalPrices, townPrices);
            history.setLastSampleTick(currentTick);
            return 1;
        }
        if (currentTick < last) {
            // Defensive reset if a world clock ever moved backwards
            history.setLastSampleTick(currentTick);
            return 0;
        }
        long elapsed = currentTick - last;
        if (elapsed < intervalTicks) {
            return 0;
        }

        long dueCount = elapsed / intervalTicks;
        long samplesToRecord = Math.min(dueCount, maxCatchupSamples);
        long firstSampleTick = last + (dueCount - samplesToRecord + 1L) * intervalTicks;
        long recordedTick = last;
        for (int i = 0; i < samplesToRecord; i++) {
            recordedTick = firstSampleTick + (long) i * intervalTicks;
            recordSnapshot(recordedTick, resourceIds, townIds, globalPrices, townPrices);
        }
        history.setLastSampleTick(recordedTick);
        return (int) samplesToRecord;
    }

    private void recordSnapshot(long sampleTick,
            Collection<String> resourceIds,
            Collection<UUID> townIds,
            GlobalPriceSource globalPrices,
            TownPriceSource townPrices) {
        if (resourceIds == null || resourceIds.isEmpty()) {
            return;
        }
        Set<UUID> validTowns = townIds == null ? Set.of() : new LinkedHashSet<>(townIds);
        for (String resourceId : resourceIds) {
            if (resourceId == null || resourceId.isEmpty()) {
                continue;
            }
            float globalPrice = globalPrices == null ? Float.NaN : globalPrices.price(resourceId);
            if (isValidPrice(globalPrice)) {
                history.recordGlobal(resourceId, sampleTick, globalPrice);
            }
            if (townPrices != null && !validTowns.isEmpty()) {
                for (UUID townId : validTowns) {
                    if (townId == null) {
                        continue;
                    }
                    float townPrice = townPrices.price(townId, resourceId);
                    if (isValidPrice(townPrice)) {
                        history.recordTown(townId, resourceId, sampleTick, townPrice);
                    }
                }
            }
        }
    }

    private static boolean isValidPrice(float price) {
        return Float.isFinite(price) && price > 0.0f;
    }
}
