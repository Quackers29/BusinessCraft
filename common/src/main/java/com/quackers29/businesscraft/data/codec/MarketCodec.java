package com.quackers29.businesscraft.data.codec;

import com.quackers29.businesscraft.economy.GlobalMarket;
import com.quackers29.businesscraft.economy.GraphHistory;
import com.quackers29.businesscraft.economy.TieredHistoryBuffer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** NBT form of the global market's prices, player offsets and volumes, plus the graph history. */
public final class MarketCodec {
    private static final String KEY_GRAPH_HISTORY = "graphHistory";
    private static final String KEY_LAST_SAMPLE_TICK = "lastSampleTick";
    private static final String KEY_GLOBAL = "global";
    private static final String KEY_TOWNS = "towns";
    private static final String KEY_FINE = "f";
    private static final String KEY_HOURLY = "h";
    private static final String KEY_DAILY = "d";
    private static final String KEY_TICKS = "t";
    private static final String KEY_VALUES = "v";

    private MarketCodec() {
    }

    public static void write(GlobalMarket market, CompoundTag tag) {
        tag.put("prices", writePrices(market.getPrices()));

        CompoundTag volume = new CompoundTag();
        market.getVolumes().forEach(volume::putLong);
        tag.put("volume", volume);

        CompoundTag offsets = new CompoundTag();
        market.getPlayerOffsets().forEach(offsets::putDouble);
        tag.put("playerOffsets", offsets);
        tag.putLong("decayedAt", market.getDecayedAt());
    }

    /** Writes live market state plus the graph history. */
    public static void write(GlobalMarket market, GraphHistory history, CompoundTag tag) {
        write(market, tag);
        writeHistory(history, tag);
    }

    /** Writes {@link GraphHistory} under {@code "graphHistory"}. */
    public static void writeHistory(GraphHistory history, CompoundTag tag) {
        if (history == null) {
            return;
        }
        CompoundTag historyTag = new CompoundTag();
        historyTag.putLong(KEY_LAST_SAMPLE_TICK, history.getLastSampleTick());
        historyTag.put(KEY_GLOBAL, writeSeriesMap(history.getGlobalSeries()));

        CompoundTag townsTag = new CompoundTag();
        for (Map.Entry<UUID, Map<String, TieredHistoryBuffer>> town : history.getTownSeries().entrySet()) {
            CompoundTag seriesTag = writeSeriesMap(town.getValue());
            if (!seriesTag.isEmpty()) {
                townsTag.put(town.getKey().toString(), seriesTag);
            }
        }
        historyTag.put(KEY_TOWNS, townsTag);
        tag.put(KEY_GRAPH_HISTORY, historyTag);
    }

    /** Replaces the market's contents with the tag's. */
    public static void read(GlobalMarket market, CompoundTag tag) {
        Map<String, Long> volume = new HashMap<>();
        CompoundTag volumeTag = tag.getCompound("volume");
        for (String key : volumeTag.getAllKeys()) {
            volume.put(key, volumeTag.getLong(key));
        }
        Map<String, Double> offsets = new HashMap<>();
        CompoundTag offsetTag = tag.getCompound("playerOffsets");
        for (String key : offsetTag.getAllKeys()) {
            offsets.put(key, offsetTag.getDouble(key));
        }
        market.restore(readPrices(tag.getCompound("prices")), volume, offsets, tag.getLong("decayedAt"));
    }

    /** Replaces live market state and the graph history with the tag's contents. */
    public static void read(GlobalMarket market, GraphHistory history, CompoundTag tag) {
        read(market, tag);
        readHistory(history, tag);
    }

    /** Replaces {@link GraphHistory} with the tag's {@code "graphHistory"}; empty when absent. */
    public static void readHistory(GraphHistory history, CompoundTag tag) {
        if (history == null) {
            return;
        }
        if (tag == null || !tag.contains(KEY_GRAPH_HISTORY, Tag.TAG_COMPOUND)) {
            history.restore(GraphHistory.NO_SAMPLE_TICK, Map.of(), Map.of());
            return;
        }
        CompoundTag historyTag = tag.getCompound(KEY_GRAPH_HISTORY);
        long lastSampleTick = historyTag.contains(KEY_LAST_SAMPLE_TICK, Tag.TAG_LONG)
                ? historyTag.getLong(KEY_LAST_SAMPLE_TICK)
                : GraphHistory.NO_SAMPLE_TICK;
        Map<String, TieredHistoryBuffer> global = readSeriesMap(historyTag.getCompound(KEY_GLOBAL));

        Map<UUID, Map<String, TieredHistoryBuffer>> towns = new LinkedHashMap<>();
        CompoundTag townsTag = historyTag.getCompound(KEY_TOWNS);
        for (String townKey : townsTag.getAllKeys()) {
            UUID townId = tryParseUuid(townKey);
            if (townId == null || !townsTag.contains(townKey, Tag.TAG_COMPOUND)) {
                continue;
            }
            Map<String, TieredHistoryBuffer> series = readSeriesMap(townsTag.getCompound(townKey));
            if (!series.isEmpty()) {
                towns.put(townId, series);
            }
        }
        history.restore(lastSampleTick, global, towns);
    }

    private static CompoundTag writeSeriesMap(Map<String, TieredHistoryBuffer> seriesById) {
        CompoundTag tag = new CompoundTag();
        for (Map.Entry<String, TieredHistoryBuffer> entry : seriesById.entrySet()) {
            TieredHistoryBuffer buffer = entry.getValue();
            if (buffer != null && !buffer.isEmpty()) {
                CompoundTag seriesTag = new CompoundTag();
                seriesTag.put(KEY_FINE, writeTier(TieredHistoryBuffer.tierSeries(buffer.fineTier())));
                seriesTag.put(KEY_HOURLY, writeTier(TieredHistoryBuffer.tierSeries(buffer.hourlyTier())));
                seriesTag.put(KEY_DAILY, writeTier(TieredHistoryBuffer.tierSeries(buffer.dailyTier())));
                tag.put(entry.getKey(), seriesTag);
            }
        }
        return tag;
    }

    private static Map<String, TieredHistoryBuffer> readSeriesMap(CompoundTag tag) {
        Map<String, TieredHistoryBuffer> out = new LinkedHashMap<>();
        for (String metricId : tag.getAllKeys()) {
            if (!tag.contains(metricId, Tag.TAG_COMPOUND)) {
                continue;
            }
            CompoundTag seriesTag = tag.getCompound(metricId);
            TieredHistoryBuffer buffer = GraphHistory.newSeries(metricId);
            buffer.restore(readTier(seriesTag.getCompound(KEY_FINE)),
                    readTier(seriesTag.getCompound(KEY_HOURLY)),
                    readTier(seriesTag.getCompound(KEY_DAILY)));
            if (!buffer.isEmpty()) {
                out.put(metricId, buffer);
            }
        }
        return out;
    }

    private static CompoundTag writeTier(TieredHistoryBuffer.Series series) {
        CompoundTag tag = new CompoundTag();
        tag.putLongArray(KEY_TICKS, series.ticks());
        float[] values = series.values();
        int[] rawBits = new int[values.length];
        for (int i = 0; i < values.length; i++) {
            rawBits[i] = Float.floatToRawIntBits(values[i]);
        }
        tag.putIntArray(KEY_VALUES, rawBits);
        return tag;
    }

    private static TieredHistoryBuffer.Series readTier(CompoundTag tag) {
        long[] ticks = tag.getLongArray(KEY_TICKS);
        int[] rawBits = tag.getIntArray(KEY_VALUES);
        int len = Math.min(ticks.length, rawBits.length);
        long[] outTicks = new long[len];
        float[] values = new float[len];
        for (int i = 0; i < len; i++) {
            outTicks[i] = ticks[i];
            values[i] = Float.intBitsToFloat(rawBits[i]);
        }
        return new TieredHistoryBuffer.Series(outTicks, values);
    }

    private static CompoundTag writePrices(Map<String, Float> prices) {
        CompoundTag tag = new CompoundTag();
        prices.forEach(tag::putFloat);
        return tag;
    }

    private static Map<String, Float> readPrices(CompoundTag tag) {
        Map<String, Float> prices = new HashMap<>();
        for (String key : tag.getAllKeys()) {
            prices.put(key, tag.getFloat(key));
        }
        return prices;
    }

    private static UUID tryParseUuid(String raw) {
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
