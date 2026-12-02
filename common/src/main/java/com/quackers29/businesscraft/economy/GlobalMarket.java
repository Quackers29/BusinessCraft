package com.quackers29.businesscraft.economy;

import com.quackers29.businesscraft.config.ConfigLoader;
import com.quackers29.businesscraft.debug.DebugConfig;
import net.minecraft.nbt.CompoundTag;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.Map;

public class GlobalMarket {
    private static final Logger LOGGER = LoggerFactory.getLogger(GlobalMarket.class);
    private static final GlobalMarket INSTANCE = new GlobalMarket();

    private final Map<String, Float> prices = new HashMap<>();
    private final Map<String, Long> totalVolume = new HashMap<>();
    private Runnable dirtyCallback;

    public void setDirtyCallback(Runnable callback) {
        this.dirtyCallback = callback;
    }

    private void markDirty() {
        if (dirtyCallback != null) {
            dirtyCallback.run();
        }
    }

    /** Price floor ({@code economy.marketMinPrice}) so prices never collapse to zero. */
    private static float minPrice() {
        return (float) ConfigLoader.marketMinPrice;
    }

    public static GlobalMarket get() {
        return INSTANCE;
    }

    public void reset() {
        prices.clear();
        totalVolume.clear();
        LOGGER.info("GlobalMarket reset - all prices cleared for new world");
        markDirty();
    }

    /**
     * Drops the finished world's prices and its save callback. Unlike {@link #reset()} nothing is
     * flagged for saving, so call it only after the world has been written.
     */
    public void unload() {
        dirtyCallback = null;
        prices.clear();
        totalVolume.clear();
    }

    public float getPrice(String resourceId) {
        float price = prices.getOrDefault(resourceId, 1.0f);
        return Math.max(price, minPrice());
    }

    public void setPrice(String resourceId, float price) {
        prices.put(resourceId, Math.max(price, minPrice()));
        markDirty();
    }

    public Map<String, Float> getPrices() {
        return java.util.Collections.unmodifiableMap(prices);
    }

    public void recordTrade(String resourceId, float quantity, float unitPrice) {
        // Update volume
        long currentVol = totalVolume.getOrDefault(resourceId, 0L);
        totalVolume.put(resourceId, currentVol + (long) quantity);

        // Update price (weighted average or simple learning)
        // For now, simple convergence towards the traded price
        float currentPrice = getPrice(resourceId);
        float rate = (float) ConfigLoader.marketPriceLearningRate;
        float newPrice = (currentPrice * (1 - rate)) + (unitPrice * rate);
        // Enforce minimum price floor
        newPrice = Math.max(newPrice, minPrice());
        prices.put(resourceId, newPrice);

        LOGGER.debug("Market update {}: price {} -> {}, vol {}", resourceId, currentPrice, newPrice, quantity);
        markDirty();
    }

    public void recordFailedAuction(String resourceId) {
        float currentPrice = getPrice(resourceId);
        float dropRate = (float) ConfigLoader.marketFailedAuctionDropRate;
        float newPrice = Math.max(currentPrice * (1 - dropRate), minPrice());
        prices.put(resourceId, newPrice);

        DebugConfig.debug(LOGGER, DebugConfig.GLOBAL_MARKET,
                "Failed auction: {} price {} -> {} ({}% drop)",
                resourceId, String.format("%.4f", currentPrice), String.format("%.4f", newPrice),
                Math.round(dropRate * 100));
        markDirty();
    }

    public void load(CompoundTag tag) {
        // Clear existing data first to prevent cross-world contamination
        prices.clear();
        totalVolume.clear();

        if (tag.contains("prices")) {
            CompoundTag pricesTag = tag.getCompound("prices");
            for (String key : pricesTag.getAllKeys()) {
                // Enforce minimum price floor on load to fix corrupted data
                float loadedPrice = pricesTag.getFloat(key);
                prices.put(key, Math.max(loadedPrice, minPrice()));
            }
        }
        if (tag.contains("volume")) {
            CompoundTag volTag = tag.getCompound("volume");
            for (String key : volTag.getAllKeys()) {
                totalVolume.put(key, volTag.getLong(key));
            }
        }

        LOGGER.info("GlobalMarket loaded - {} prices, {} volume entries", prices.size(), totalVolume.size());
    }

    public void save(CompoundTag tag) {
        CompoundTag pricesTag = new CompoundTag();
        prices.forEach(pricesTag::putFloat);
        tag.put("prices", pricesTag);

        CompoundTag volTag = new CompoundTag();
        totalVolume.forEach(volTag::putLong);
        tag.put("volume", volTag);
    }
}
