package com.quackers29.businesscraft.economy;

import com.quackers29.businesscraft.config.EconomyConfig;
import com.quackers29.businesscraft.debug.DebugConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The global price index. Each resource has a town-driven price, learned from contracts, and a
 * temporary offset from player trades ({@link MarketImpact}). {@link #getPrice} combines the two.
 */
public class GlobalMarket {
    /** Server game ticks between price history samples: one in-game hour. */
    public static final long SAMPLE_INTERVAL_TICKS = 1000L;
    /** Samples kept: seven in-game days. */
    public static final int MAX_SAMPLES = 168;
    private static final long DECAY_INTERVAL_TICKS = 100L;
    private static final long NEVER = -1L;

    /** Lowest global market price an item can fall to. */
    public static final double MIN_PRICE = 0.0001;

    /** Unsold auctions never push a price below this share of its reference price. */
    private static final double FAILED_AUCTION_FLOOR_SHARE = 0.5;

    private static final Logger LOGGER = LoggerFactory.getLogger(GlobalMarket.class);
    private static final GlobalMarket INSTANCE = new GlobalMarket();

    private final Map<String, Float> prices = new HashMap<>();
    private final Map<String, Long> totalVolume = new HashMap<>();
    private final Map<String, Double> playerOffsets = new HashMap<>();
    private final Deque<PriceSample> history = new ArrayDeque<>();
    private long decayedAt = NEVER;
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
        clear();
        LOGGER.info("GlobalMarket reset - all prices cleared for new world");
        markDirty();
    }

    /**
     * Drops the finished world's prices and its save callback. Unlike {@link #reset()} nothing is
     * flagged for saving, so call it only after the world has been written.
     */
    public void unload() {
        dirtyCallback = null;
        clear();
    }

    private void clear() {
        prices.clear();
        totalVolume.clear();
        playerOffsets.clear();
        history.clear();
        decayedAt = NEVER;
    }

    /** The global price of one unit right now, including the effect of recent player trades. */
    public float getPrice(String resourceId) {
        return (float) Math.max(getBasePrice(resourceId) * Math.exp(getPlayerOffset(resourceId)), MIN_PRICE);
    }

    /** The price of one unit as towns' own trading sets it, without player influence. */
    public float getBasePrice(String resourceId) {
        Float traded = prices.get(resourceId);
        float price = traded != null ? traded : ReferencePrices.unitPrice(resourceId);
        return Math.max(price, minPrice());
    }

    /** The current player-trade offset on the logarithm of a price; 0 when players have no effect. */
    public double getPlayerOffset(String resourceId) {
        return playerOffsets.getOrDefault(resourceId, 0.0);
    }

    /**
     * Whether a resource is traded on the market: it is listed in items.csv and has a price there
     * or from towns' trading. Nothing else can be bought or sold by players.
     */
    public boolean isListed(String resourceId) {
        return resourceId != null && ResourceRegistry.get(resourceId) != null
                && (prices.containsKey(resourceId) || ReferencePrices.find(resourceId).isPresent());
    }

    /** Sets the town-driven price. */
    public void setPrice(String resourceId, float price) {
        prices.put(resourceId, Math.max(price, minPrice()));
        markDirty();
    }

    /** Town-driven prices of resources towns have traded. */
    public Map<String, Float> getPrices() {
        return java.util.Collections.unmodifiableMap(prices);
    }

    public Map<String, Double> getPlayerOffsets() {
        return java.util.Collections.unmodifiableMap(playerOffsets);
    }

    /** A player sold to a town: the global price drops in proportion to the units. */
    public void recordPlayerSale(String resourceId, float units) {
        recordPlayerTrade(resourceId, units, true);
    }

    /** A player bought from a town: the global price rises in proportion to the units. */
    public void recordPlayerPurchase(String resourceId, float units) {
        recordPlayerTrade(resourceId, units, false);
    }

    private void recordPlayerTrade(String resourceId, float units, boolean sale) {
        totalVolume.merge(resourceId, (long) units, Long::sum);
        playerOffsets.put(resourceId, MarketImpact.afterTrade(getPlayerOffset(resourceId), units, sale));
        markDirty();
    }

    /**
     * Moves the market to a server game time: player offsets fade and, once per in-game hour, a
     * price sample is recorded. Call every tick; it does little between intervals.
     *
     * @return {@code true} if a new hourly price sample was recorded on this call
     */
    public boolean advanceTo(long gameTime) {
        boolean changed = false;
        if (decayedAt == NEVER || gameTime < decayedAt) {
            decayedAt = gameTime;
        } else if (gameTime - decayedAt >= DECAY_INTERVAL_TICKS) {
            long elapsed = gameTime - decayedAt;
            changed = !playerOffsets.isEmpty();
            playerOffsets.replaceAll((id, offset) -> MarketImpact.decayed(offset, elapsed));
            playerOffsets.values().removeIf(offset -> offset == 0.0);
            decayedAt = gameTime;
        }
        boolean sampled = false;
        PriceSample last = history.peekLast();
        if (last == null || gameTime / SAMPLE_INTERVAL_TICKS > last.gameTime() / SAMPLE_INTERVAL_TICKS) {
            sampled = sample(gameTime);
            changed |= sampled;
        }
        if (changed) {
            markDirty();
        }
        return sampled;
    }

    private boolean sample(long gameTime) {
        Map<String, Float> now = new HashMap<>();
        for (ResourceType type : ResourceRegistry.getAll()) {
            if (isListed(type.getId())) {
                now.put(type.getId(), getPrice(type.getId()));
            }
        }
        if (now.isEmpty()) {
            return false;
        }
        addSample(new PriceSample(gameTime, now));
        return true;
    }

    private void addSample(PriceSample sample) {
        history.addLast(sample);
        while (history.size() > MAX_SAMPLES) {
            history.removeFirst();
        }
    }

    /** Recorded price samples, oldest first. */
    public List<PriceSample> getHistory() {
        return new ArrayList<>(history);
    }

    /** Oldest-to-newest timestamps and prices for a single resource extracted from {@link #getHistory()}. */
    public record SeriesSnapshot(long[] ticks, float[] prices) {
    }

    /** Extracts the recorded global history for {@code resourceId}, oldest first. */
    public SeriesSnapshot historyOf(String resourceId) {
        if (resourceId == null || resourceId.isEmpty() || history.isEmpty()) {
            return new SeriesSnapshot(new long[0], new float[0]);
        }
        int count = 0;
        for (PriceSample sample : history) {
            Float p = sample.prices().get(resourceId);
            if (p != null && Float.isFinite(p) && p > 0.0f) {
                count++;
            }
        }
        if (count == 0) {
            return new SeriesSnapshot(new long[0], new float[0]);
        }
        long[] ticks = new long[count];
        float[] vals = new float[count];
        int i = 0;
        for (PriceSample sample : history) {
            Float p = sample.prices().get(resourceId);
            if (p != null && Float.isFinite(p) && p > 0.0f) {
                ticks[i] = sample.gameTime();
                vals[i] = p;
                i++;
            }
        }
        return new SeriesSnapshot(ticks, vals);
    }

    /** Most recent recorded global sample for {@code resourceId}, or empty arrays if none. */
    public SeriesSnapshot latestHistoryOf(String resourceId) {
        if (resourceId == null || resourceId.isEmpty()) {
            return new SeriesSnapshot(new long[0], new float[0]);
        }
        PriceSample last = history.peekLast();
        if (last == null) {
            return new SeriesSnapshot(new long[0], new float[0]);
        }
        Float p = last.prices().get(resourceId);
        if (p == null || !Float.isFinite(p) || p <= 0.0f) {
            return new SeriesSnapshot(new long[0], new float[0]);
        }
        return new SeriesSnapshot(new long[] { last.gameTime() }, new float[] { p });
    }

    /** The server game time offsets were last faded at, or -1 before the first tick. */
    public long getDecayedAt() {
        return decayedAt;
    }

    public void recordTrade(String resourceId, float quantity, float unitPrice) {
        // Update volume
        long currentVol = totalVolume.getOrDefault(resourceId, 0L);
        totalVolume.put(resourceId, currentVol + (long) quantity);

        // Update price (weighted average or simple learning)
        // For now, simple convergence towards the traded price
        float currentPrice = getBasePrice(resourceId);
        float rate = (float) EconomyConfig.get().marketPriceLearningRate;
        float newPrice = (currentPrice * (1 - rate)) + (unitPrice * rate);
        // Enforce minimum price floor
        newPrice = Math.max(newPrice, minPrice());
        prices.put(resourceId, newPrice);

        LOGGER.debug("Market update {}: price {} -> {}, vol {}", resourceId, currentPrice, newPrice, quantity);
        markDirty();
    }

    public void recordFailedAuction(String resourceId) {
        float currentPrice = getBasePrice(resourceId);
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
    public void restore(Map<String, Float> storedPrices, Map<String, Long> storedVolume,
            Map<String, Double> storedOffsets, long storedDecayedAt, List<PriceSample> storedHistory) {
        // Clear existing data first to prevent cross-world contamination
        clear();
        // Enforce the price floor on load to fix corrupted data
        storedPrices.forEach((id, price) -> prices.put(id, Math.max(price, minPrice())));
        totalVolume.putAll(storedVolume);
        playerOffsets.putAll(storedOffsets);
        decayedAt = storedDecayedAt;
        storedHistory.forEach(this::addSample);
        LOGGER.info("GlobalMarket loaded - {} prices, {} volume entries", prices.size(), totalVolume.size());
    }
}
