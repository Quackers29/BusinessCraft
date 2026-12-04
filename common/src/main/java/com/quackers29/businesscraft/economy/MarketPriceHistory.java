package com.quackers29.businesscraft.economy;

import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Bounded price history for every market item: one global series per resource id,
 * plus one series per town per resource id.
 * <p>
 * Pure domain storage with no Minecraft dependencies. Saved alongside {@link GlobalMarket}
 * and cleared on server stop so worlds never leak history into each other.
 */
public final class MarketPriceHistory {

    /** Sampling interval: one in-game hour (24,000 / 24 = 1,000 server game ticks). */
    public static final long SAMPLE_INTERVAL_TICKS = TradeLimitLedger.TICKS_PER_DAY / 24L;

    /** Retention window in in-game days. */
    public static final int RETENTION_DAYS = 7;

    /** Ring-buffer capacity per series: 7 in-game days of hourly samples (168). */
    public static final int CAPACITY = RETENTION_DAYS * 24;

    /** Sentinel indicating no sample has been recorded yet. */
    public static final long NO_SAMPLE_TICK = -1L;

    private static final MarketPriceHistory INSTANCE = new MarketPriceHistory(CAPACITY);

    private final int capacity;
    private final Map<String, PriceHistoryBuffer> globalSeries = new HashMap<>();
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

    /** Records one global price sample for {@code resourceId}. */
    public boolean recordGlobal(String resourceId, long tick, float price) {
        if (resourceId == null || resourceId.isEmpty()) {
            return false;
        }
        PriceHistoryBuffer buffer = globalSeries.computeIfAbsent(resourceId, k -> new PriceHistoryBuffer(capacity));
        if (buffer.record(tick, price)) {
            markDirty();
            return true;
        }
        if (buffer.isEmpty()) {
            globalSeries.remove(resourceId);
        }
        return false;
    }

    /** Records one town price sample for {@code townId} and {@code resourceId}. */
    public boolean recordTown(UUID townId, String resourceId, long tick, float price) {
        if (townId == null || resourceId == null || resourceId.isEmpty()) {
            return false;
        }
        Map<String, PriceHistoryBuffer> byItem = townSeries.computeIfAbsent(townId, k -> new HashMap<>());
        PriceHistoryBuffer buffer = byItem.computeIfAbsent(resourceId, k -> new PriceHistoryBuffer(capacity));
        if (buffer.record(tick, price)) {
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

    public PriceHistoryBuffer getGlobalSeries(String resourceId) {
        return resourceId == null ? null : globalSeries.get(resourceId);
    }

    public PriceHistoryBuffer getTownSeries(UUID townId, String resourceId) {
        if (townId == null || resourceId == null) {
            return null;
        }
        Map<String, PriceHistoryBuffer> byItem = townSeries.get(townId);
        return byItem == null ? null : byItem.get(resourceId);
    }

    public List<PriceHistoryBuffer.Sample> globalSamples(String resourceId, int maxSamples) {
        PriceHistoryBuffer buf = getGlobalSeries(resourceId);
        return buf == null ? List.of() : buf.samples(maxSamples);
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

    public Map<String, PriceHistoryBuffer> getGlobalSeriesMap() {
        return Collections.unmodifiableMap(globalSeries);
    }

    public Map<UUID, Map<String, PriceHistoryBuffer>> getTownSeriesMap() {
        return Collections.unmodifiableMap(townSeries);
    }

    public int townCount() {
        return townSeries.size();
    }

    /** Clears all history and marks dirty (for creating fresh saved data). */
    public void reset() {
        globalSeries.clear();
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
        globalSeries.clear();
        townSeries.clear();
        lastSampleTick = NO_SAMPLE_TICK;
    }

    /** Replaces all series with loaded state without marking dirty. */
    public void restore(long storedLastSampleTick,
            Map<String, PriceHistoryBuffer> storedGlobal,
            Map<UUID, Map<String, PriceHistoryBuffer>> storedTowns) {
        globalSeries.clear();
        townSeries.clear();
        this.lastSampleTick = storedLastSampleTick;
        if (storedGlobal != null) {
            for (Map.Entry<String, PriceHistoryBuffer> entry : storedGlobal.entrySet()) {
                if (entry.getKey() != null && !entry.getKey().isEmpty()
                        && entry.getValue() != null && !entry.getValue().isEmpty()) {
                    PriceHistoryBuffer copy = new PriceHistoryBuffer(capacity);
                    copy.restore(entry.getValue().copyTicks(), entry.getValue().copyPrices());
                    if (!copy.isEmpty()) {
                        globalSeries.put(entry.getKey(), copy);
                    }
                }
            }
        }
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
                        copy.restore(itemEntry.getValue().copyTicks(), itemEntry.getValue().copyPrices());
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
