package com.quackers29.businesscraft.economy;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Saved graph history for the Town Centre graphs: global series (market prices) and per-town
 * series (stats, stock and town prices), each a {@link TieredHistoryBuffer} keyed by metric id
 * ({@link TownGraphMetrics}). Sampled by {@link GraphHistorySampler}; saved by
 * {@link MarketSavedData}.
 */
public final class GraphHistory {
    public static final long NO_SAMPLE_TICK = -1L;

    private static final GraphHistory INSTANCE = new GraphHistory();

    private final Map<String, TieredHistoryBuffer> global = new LinkedHashMap<>();
    private final Map<UUID, Map<String, TieredHistoryBuffer>> towns = new LinkedHashMap<>();
    private long lastSampleTick = NO_SAMPLE_TICK;
    private Runnable dirtyCallback;

    public static GraphHistory get() {
        return INSTANCE;
    }

    public void setDirtyCallback(Runnable callback) {
        this.dirtyCallback = callback;
    }

    public void markDirty() {
        if (dirtyCallback != null) {
            dirtyCallback.run();
        }
    }

    public long getLastSampleTick() {
        return lastSampleTick;
    }

    public void setLastSampleTick(long tick) {
        this.lastSampleTick = tick;
    }

    /** Records a global sample, creating the series on first use. */
    public boolean recordGlobal(String metricId, long tick, float value) {
        if (metricId == null || metricId.isEmpty()) {
            return false;
        }
        return global.computeIfAbsent(metricId, GraphHistory::newSeries).record(tick, value);
    }

    /** Records a town sample, creating the series on first use. */
    public boolean recordTown(UUID townId, String metricId, long tick, float value) {
        if (townId == null || metricId == null || metricId.isEmpty()) {
            return false;
        }
        return towns.computeIfAbsent(townId, id -> new LinkedHashMap<>())
                .computeIfAbsent(metricId, GraphHistory::newSeries)
                .record(tick, value);
    }

    /** The global series for {@code metricId}, or {@code null}. */
    public TieredHistoryBuffer globalSeries(String metricId) {
        return metricId == null ? null : global.get(metricId);
    }

    /** A town's series for {@code metricId}, or {@code null}. */
    public TieredHistoryBuffer townSeries(UUID townId, String metricId) {
        if (townId == null || metricId == null) {
            return null;
        }
        Map<String, TieredHistoryBuffer> byMetric = towns.get(townId);
        return byMetric == null ? null : byMetric.get(metricId);
    }

    public boolean hasTownSeries(UUID townId, String metricId) {
        TieredHistoryBuffer series = townSeries(townId, metricId);
        return series != null && !series.isEmpty();
    }

    public boolean removeTown(UUID townId) {
        if (townId != null && towns.remove(townId) != null) {
            markDirty();
            return true;
        }
        return false;
    }

    /** Drops every town not in {@code validTownIds}. */
    public int pruneTownsNotIn(Set<UUID> validTownIds) {
        int before = towns.size();
        towns.keySet().removeIf(id -> validTownIds == null || !validTownIds.contains(id));
        int removed = before - towns.size();
        if (removed > 0) {
            markDirty();
        }
        return removed;
    }

    public Map<String, TieredHistoryBuffer> getGlobalSeries() {
        return Collections.unmodifiableMap(global);
    }

    public Map<UUID, Map<String, TieredHistoryBuffer>> getTownSeries() {
        return Collections.unmodifiableMap(towns);
    }

    public int townCount() {
        return towns.size();
    }

    /** Clears everything for a new world and flags it for saving. */
    public void reset() {
        clear();
        markDirty();
    }

    /** Drops the finished world's history and its save callback. */
    public void unload() {
        dirtyCallback = null;
        clear();
    }

    private void clear() {
        global.clear();
        towns.clear();
        lastSampleTick = NO_SAMPLE_TICK;
    }

    /** Replaces everything with stored data, without flagging it for saving. */
    public void restore(long storedLastSampleTick, Map<String, TieredHistoryBuffer> storedGlobal,
            Map<UUID, Map<String, TieredHistoryBuffer>> storedTowns) {
        clear();
        lastSampleTick = storedLastSampleTick;
        if (storedGlobal != null) {
            global.putAll(storedGlobal);
        }
        if (storedTowns != null) {
            storedTowns.forEach((id, series) -> towns.put(id, new LinkedHashMap<>(series)));
        }
    }

    /** New empty series with the zero rule for {@code metricId}. */
    public static TieredHistoryBuffer newSeries(String metricId) {
        return new TieredHistoryBuffer(TownGraphMetrics.allowsZero(metricId));
    }

    /** Test helper: a fresh, unshared history. */
    public static GraphHistory createForTest() {
        return new GraphHistory();
    }

    private GraphHistory() {
    }
}
