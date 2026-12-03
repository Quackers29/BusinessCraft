package com.quackers29.businesscraft.data.codec;

import com.quackers29.businesscraft.economy.GlobalMarket;
import net.minecraft.nbt.CompoundTag;

import java.util.HashMap;
import java.util.Map;

/** NBT form of the global market's prices and traded volumes. */
public final class MarketCodec {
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
}
