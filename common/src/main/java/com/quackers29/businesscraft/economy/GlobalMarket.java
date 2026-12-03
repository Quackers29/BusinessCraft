package com.quackers29.businesscraft.economy;

import com.quackers29.businesscraft.config.EconomyConfig;
import com.quackers29.businesscraft.debug.DebugConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.Map;

public class GlobalMarket {
    /** Lowest global market price an item can fall to. */
    public static final double MIN_PRICE = 0.0001;

    /** Unsold auctions never push a price below this share of its reference price. */
    private static final double FAILED_AUCTION_FLOOR_SHARE = 0.5;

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
        return (float) MIN_PRICE;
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
        Float traded = prices.get(resourceId);
        float price = traded != null ? traded : ReferencePrices.unitPrice(resourceId);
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
        float rate = (float) EconomyConfig.get().marketPriceLearningRate;
        float newPrice = (currentPrice * (1 - rate)) + (unitPrice * rate);
        // Enforce minimum price floor
        newPrice = Math.max(newPrice, minPrice());
        prices.put(resourceId, newPrice);

        LOGGER.debug("Market update {}: price {} -> {}, vol {}", resourceId, currentPrice, newPrice, quantity);
        markDirty();
    }

    public void recordFailedAuction(String resourceId) {
        float currentPrice = getPrice(resourceId);
        float dropRate = (float) EconomyConfig.get().marketFailedAuctionDropRate;
        // Unsold lots are normal for a town nobody trades with, so they alone cannot wipe out a price
        float floor = (float) (ReferencePrices.find(resourceId).orElse(0) * FAILED_AUCTION_FLOOR_SHARE);
        float newPrice = Math.max(currentPrice * (1 - dropRate), Math.max(Math.min(currentPrice, floor), minPrice()));
        prices.put(resourceId, newPrice);

        DebugConfig.debug(LOGGER, DebugConfig.GLOBAL_MARKET,
                "Failed auction: {} price {} -> {} ({}% drop)",
                resourceId, String.format("%.4f", currentPrice), String.format("%.4f", newPrice),
                Math.round(dropRate * 100));
        markDirty();
    }

    public Map<String, Long> getVolumes() {
        return java.util.Collections.unmodifiableMap(totalVolume);
    }

    /** Replaces the contents with stored data, without flagging it for saving. */
    public void restore(Map<String, Float> storedPrices, Map<String, Long> storedVolume) {
        // Clear existing data first to prevent cross-world contamination
        prices.clear();
        totalVolume.clear();
        // Enforce the price floor on load to fix corrupted data
        storedPrices.forEach((id, price) -> prices.put(id, Math.max(price, minPrice())));
        totalVolume.putAll(storedVolume);
        LOGGER.info("GlobalMarket loaded - {} prices, {} volume entries", prices.size(), totalVolume.size());
    }
}
