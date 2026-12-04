package com.quackers29.businesscraft.data.codec;

import com.quackers29.businesscraft.economy.GlobalMarket;
import com.quackers29.businesscraft.economy.MarketPriceHistory;
import com.quackers29.businesscraft.economy.PriceHistoryBuffer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** NBT form of the global market's prices, traded volumes, and bounded price history. */
public final class MarketCodec {
    private static final String KEY_HISTORY = "history";
    private static final String KEY_LAST_SAMPLE_TICK = "lastSampleTick";
    private static final String KEY_GLOBAL = "global";
    private static final String KEY_TOWNS = "towns";
    private static final String KEY_TICKS = "t";
    private static final String KEY_PRICES = "p";

    private MarketCodec() {
    }

    public static void write(GlobalMarket market, CompoundTag tag) {
        CompoundTag prices = new CompoundTag();
        market.getPrices().forEach(prices::putFloat);
        tag.put("prices", prices);

        CompoundTag volume = new CompoundTag();
        market.getVolumes().forEach(volume::putLong);
        tag.put("volume", volume);
    }

    /** Writes both live market prices/volumes and bounded price history. */
    public static void write(GlobalMarket market, MarketPriceHistory history, CompoundTag tag) {
        write(market, tag);
        writeHistory(history, tag);
    }

    /** Writes {@link MarketPriceHistory} into {@code tag} under {@code "history"}. */
    public static void writeHistory(MarketPriceHistory history, CompoundTag tag) {
        if (history == null) {
            return;
        }
        CompoundTag historyTag = new CompoundTag();
        historyTag.putLong(KEY_LAST_SAMPLE_TICK, history.getLastSampleTick());

        CompoundTag globalTag = new CompoundTag();
        for (Map.Entry<String, PriceHistoryBuffer> entry : history.getGlobalSeriesMap().entrySet()) {
            PriceHistoryBuffer buf = entry.getValue();
            if (buf != null && !buf.isEmpty()) {
                globalTag.put(entry.getKey(), writeSeries(buf));
            }
        }
        historyTag.put(KEY_GLOBAL, globalTag);

        CompoundTag townsTag = new CompoundTag();
        for (Map.Entry<UUID, Map<String, PriceHistoryBuffer>> townEntry : history.getTownSeriesMap().entrySet()) {
            CompoundTag townItemsTag = new CompoundTag();
            for (Map.Entry<String, PriceHistoryBuffer> itemEntry : townEntry.getValue().entrySet()) {
                PriceHistoryBuffer buf = itemEntry.getValue();
                if (buf != null && !buf.isEmpty()) {
                    townItemsTag.put(itemEntry.getKey(), writeSeries(buf));
                }
            }
            if (!townItemsTag.isEmpty()) {
                townsTag.put(townEntry.getKey().toString(), townItemsTag);
            }
        }
        historyTag.put(KEY_TOWNS, townsTag);

        tag.put(KEY_HISTORY, historyTag);
    }

    /** Replaces the market's contents with the tag's. */
    public static void read(GlobalMarket market, CompoundTag tag) {
        Map<String, Float> prices = new HashMap<>();
        CompoundTag pricesTag = tag.getCompound("prices");
        for (String key : pricesTag.getAllKeys()) {
            prices.put(key, pricesTag.getFloat(key));
        }
        Map<String, Long> volume = new HashMap<>();
        CompoundTag volumeTag = tag.getCompound("volume");
        for (String key : volumeTag.getAllKeys()) {
            volume.put(key, volumeTag.getLong(key));
        }
        market.restore(prices, volume);
    }

    /** Replaces both live market state and price history with the tag's contents. */
    public static void read(GlobalMarket market, MarketPriceHistory history, CompoundTag tag) {
        read(market, tag);
        readHistory(history, tag);
    }

    /**
     * Replaces {@link MarketPriceHistory} with the tag's {@code "history"} compound.
     * Tolerates an absent field by restoring an empty history.
     */
    public static void readHistory(MarketPriceHistory history, CompoundTag tag) {
        if (history == null) {
            return;
        }
        if (tag == null || !tag.contains(KEY_HISTORY, Tag.TAG_COMPOUND)) {
            history.restore(MarketPriceHistory.NO_SAMPLE_TICK, Map.of(), Map.of());
            return;
        }
        CompoundTag historyTag = tag.getCompound(KEY_HISTORY);
        long lastSampleTick = historyTag.contains(KEY_LAST_SAMPLE_TICK, Tag.TAG_LONG)
                ? historyTag.getLong(KEY_LAST_SAMPLE_TICK)
                : MarketPriceHistory.NO_SAMPLE_TICK;
        int capacity = history.getCapacity();

        Map<String, PriceHistoryBuffer> global = new HashMap<>();
        CompoundTag globalTag = historyTag.getCompound(KEY_GLOBAL);
        for (String resourceId : globalTag.getAllKeys()) {
            if (globalTag.contains(resourceId, Tag.TAG_COMPOUND)) {
                PriceHistoryBuffer buf = readSeries(globalTag.getCompound(resourceId), capacity);
                if (!buf.isEmpty()) {
                    global.put(resourceId, buf);
                }
            }
        }

        Map<UUID, Map<String, PriceHistoryBuffer>> towns = new HashMap<>();
        CompoundTag townsTag = historyTag.getCompound(KEY_TOWNS);
        for (String townKey : townsTag.getAllKeys()) {
            UUID townId = tryParseUuid(townKey);
            if (townId == null || !townsTag.contains(townKey, Tag.TAG_COMPOUND)) {
                continue;
            }
            CompoundTag townItemsTag = townsTag.getCompound(townKey);
            Map<String, PriceHistoryBuffer> byItem = new HashMap<>();
            for (String resourceId : townItemsTag.getAllKeys()) {
                if (townItemsTag.contains(resourceId, Tag.TAG_COMPOUND)) {
                    PriceHistoryBuffer buf = readSeries(townItemsTag.getCompound(resourceId), capacity);
                    if (!buf.isEmpty()) {
                        byItem.put(resourceId, buf);
                    }
                }
            }
            if (!byItem.isEmpty()) {
                towns.put(townId, byItem);
            }
        }

        history.restore(lastSampleTick, global, towns);
    }

    private static CompoundTag writeSeries(PriceHistoryBuffer buf) {
        CompoundTag seriesTag = new CompoundTag();
        seriesTag.putLongArray(KEY_TICKS, buf.copyTicks());
        float[] prices = buf.copyPrices();
        int[] rawBits = new int[prices.length];
        for (int i = 0; i < prices.length; i++) {
            rawBits[i] = Float.floatToRawIntBits(prices[i]);
        }
        seriesTag.putIntArray(KEY_PRICES, rawBits);
        return seriesTag;
    }

    private static PriceHistoryBuffer readSeries(CompoundTag seriesTag, int capacity) {
        PriceHistoryBuffer buf = new PriceHistoryBuffer(capacity);
        long[] ticks = seriesTag.getLongArray(KEY_TICKS);
        int[] rawBits = seriesTag.getIntArray(KEY_PRICES);
        int len = Math.min(ticks.length, rawBits.length);
        if (len <= 0) {
            return buf;
        }
        float[] prices = new float[len];
        for (int i = 0; i < len; i++) {
            prices[i] = Float.intBitsToFloat(rawBits[i]);
        }
        buf.restore(ticks, prices);
        return buf;
    }

    private static UUID tryParseUuid(String raw) {
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
