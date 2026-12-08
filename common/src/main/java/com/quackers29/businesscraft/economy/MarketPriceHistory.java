package com.quackers29.businesscraft.economy;

import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Bounded per-town price history for every listed market item.
 * <p>
 * Global price history lives in {@link GlobalMarket#getHistory()}; this store tracks only the
 * per-town mid-price series so global history is never duplicated. Samples are aligned to the
 * same hourly cadence and 7-day retention as {@link GlobalMarket}.
 * <p>
 * Pure domain storage with no Minecraft dependencies. Saved alongside {@link GlobalMarket}
 * and cleared on server stop so worlds never leak history into each other.
 */
public final class MarketPriceHistory {

    /** Sampling interval: one in-game hour, matching {@link GlobalMarket#SAMPLE_INTERVAL_TICKS}. */
    public static final long SAMPLE_INTERVAL_TICKS = GlobalMarket.SAMPLE_INTERVAL_TICKS;

    /** Ring-buffer capacity per series: 7 in-game days of hourly samples, matching {@link GlobalMarket#MAX_SAMPLES}. */
    public static final int CAPACITY = GlobalMarket.MAX_SAMPLES;

    /** Retention window in in-game days. */
    public static final int RETENTION_DAYS = CAPACITY / 24;

    /** Sentinel indicating no sample has been recorded yet. */
    public static final long NO_SAMPLE_TICK = -1L;

    private static final MarketPriceHistory INSTANCE = new MarketPriceHistory(CAPACITY);

    private final int capacity;
    private final Map<UUID, Map<String, PriceHistoryBuffer>> townSeries = new HashMap<>();
    private long lastSampleTick = NO_SAMPLE_TICK;
    private Runnable dirtyCallback;

    public MarketPriceHistory(int capacity) {
        if (capacity <= 0) {
            throw new IllegalArgumentException("Capacity must be positive: " + capacity);
        }
        this.capacity = capacity;
    }

    public static MarketPriceHistory get() {
        return INSTANCE;
    }

    public int getCapacity() {
        return capacity;
    }

    public void setDirtyCallback(Runnable callback) {
        this.dirtyCallback = callback;
    }

    private void markDirty() {
        if (dirtyCallback != null) {
            dirtyCallback.run();
        }
    }

    public long getLastSampleTick() {
        return lastSampleTick;
    }

    public void setLastSampleTick(long tick) {
        if (this.lastSampleTick != tick) {
            this.lastSampleTick = tick;
            markDirty();
        }
    }

    /** Records one town price sample for {@code townId} and {@code resourceId}. */
    public boolean recordTown(UUID townId, String resourceId, long tick, float price) {
        return recordTownInternal(townId, resourceId, tick, price, false);
    }

    /** Records one non-negative town sample (allowing {@code 0.0f}, e.g. town treasury). */
    public boolean recordTownNonNegative(UUID townId, String resourceId, long tick, float value) {
        return recordTownInternal(townId, resourceId, tick, value, true);
    }

    private boolean recordTownInternal(UUID townId, String resourceId, long tick, float value, boolean allowZero) {
        if (townId == null || resourceId == null || resourceId.isEmpty()) {
            return false;
        }
        Map<String, PriceHistoryBuffer> byItem = townSeries.computeIfAbsent(townId, k -> new HashMap<>());
        PriceHistoryBuffer buffer = byItem.computeIfAbsent(resourceId, k -> new PriceHistoryBuffer(capacity));
        boolean stored = allowZero ? buffer.recordNonNegative(tick, value) : buffer.record(tick, value);
        if (stored) {
            markDirty();
            return true;
        }
        if (buffer.isEmpty()) {
            byItem.remove(resourceId);
            if (byItem.isEmpty()) {
                townSeries.remove(townId);
            }
        }
        return false;
    }

    public PriceHistoryBuffer getTownSeries(UUID townId, String resourceId) {
        if (townId == null || resourceId == null) {
            return null;
        }
        Map<String, PriceHistoryBuffer> byItem = townSeries.get(townId);
        return byItem == null ? null : byItem.get(resourceId);
    }

    public List<PriceHistoryBuffer.Sample> townSamples(UUID townId, String resourceId, int maxSamples) {
        PriceHistoryBuffer buf = getTownSeries(townId, resourceId);
        return buf == null ? List.of() : buf.samples(maxSamples);
    }

    /** Drops all buffered series belonging to a deleted town. */
    public boolean removeTown(UUID townId) {
        if (townId == null) {
            return false;
        }
        if (townSeries.remove(townId) != null) {
            markDirty();
            return true;
        }
        return false;
    }

    /**
     * Bounds town series storage to currently existing towns.
     *
     * @return number of stale town entries removed
     */
    public int pruneTownsNotIn(Set<UUID> validTownIds) {
        int removed = 0;
        Iterator<UUID> it = townSeries.keySet().iterator();
        while (it.hasNext()) {
            UUID id = it.next();
            if (validTownIds == null || !validTownIds.contains(id)) {
                it.remove();
                removed++;
            }
        }
        if (removed > 0) {
            markDirty();
        }
        return removed;
    }

    public Map<UUID, Map<String, PriceHistoryBuffer>> getTownSeriesMap() {
        return Collections.unmodifiableMap(townSeries);
    }

    public int townCount() {
        return townSeries.size();
    }

    /** Clears all town history and marks dirty (for creating fresh saved data). */
    public void reset() {
        townSeries.clear();
        lastSampleTick = NO_SAMPLE_TICK;
        markDirty();
    }

    /**
     * Drops the finished world's history and save callback without marking dirty,
     * matching {@link GlobalMarket#unload()}.
     */
    public void unload() {
        dirtyCallback = null;
        townSeries.clear();
        lastSampleTick = NO_SAMPLE_TICK;
    }

    /** Replaces all town series with loaded state without marking dirty. */
    public void restore(long storedLastSampleTick,
            Map<UUID, Map<String, PriceHistoryBuffer>> storedTowns) {
        townSeries.clear();
        this.lastSampleTick = storedLastSampleTick;
        if (storedTowns != null) {
            for (Map.Entry<UUID, Map<String, PriceHistoryBuffer>> townEntry : storedTowns.entrySet()) {
                if (townEntry.getKey() == null || townEntry.getValue() == null) {
                    continue;
                }
                Map<String, PriceHistoryBuffer> byItem = new HashMap<>();
                for (Map.Entry<String, PriceHistoryBuffer> itemEntry : townEntry.getValue().entrySet()) {
                    if (itemEntry.getKey() != null && !itemEntry.getKey().isEmpty()
                            && itemEntry.getValue() != null && !itemEntry.getValue().isEmpty()) {
                        PriceHistoryBuffer copy = new PriceHistoryBuffer(capacity);
                        copy.restoreNonNegative(itemEntry.getValue().copyTicks(), itemEntry.getValue().copyPrices());
                        if (!copy.isEmpty()) {
                            byItem.put(itemEntry.getKey(), copy);
                        }
                    }
                }
                if (!byItem.isEmpty()) {
                    townSeries.put(townEntry.getKey(), byItem);
                }
            }
        }
    }
}
