package com.quackers29.businesscraft.data.codec;

import com.quackers29.businesscraft.economy.GlobalMarket;
import com.quackers29.businesscraft.economy.PriceSample;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** NBT form of the global market's prices, player offsets, volumes and price history. */
public final class MarketCodec {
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

        ListTag history = new ListTag();
        for (PriceSample sample : market.getHistory()) {
            CompoundTag entry = new CompoundTag();
            entry.putLong("time", sample.gameTime());
            entry.put("prices", writePrices(sample.prices()));
            history.add(entry);
        }
        tag.put("history", history);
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
        List<PriceSample> history = new ArrayList<>();
        ListTag historyTag = tag.getList("history", Tag.TAG_COMPOUND);
        for (int i = 0; i < historyTag.size(); i++) {
            CompoundTag entry = historyTag.getCompound(i);
            history.add(new PriceSample(entry.getLong("time"), readPrices(entry.getCompound("prices"))));
        }
        market.restore(readPrices(tag.getCompound("prices")), volume, offsets, tag.getLong("decayedAt"), history);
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
}
