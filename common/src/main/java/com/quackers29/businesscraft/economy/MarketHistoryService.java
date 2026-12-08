package com.quackers29.businesscraft.economy;

import com.quackers29.businesscraft.mc.Currency;
import com.quackers29.businesscraft.config.EconomyConfig;
import com.quackers29.businesscraft.core.ResourceId;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.TownManager;
import com.quackers29.businesscraft.town.service.TownStockService;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;

/**
 * Server-side bridge between {@link GlobalMarket}, {@link TownMarket}, {@link MarketHistorySampler},
 * and live towns.
 * <p>
 * Global history is owned and sampled by {@link GlobalMarket#advanceTo(long)}. Whenever a new
 * global hourly sample is taken, {@link #onGlobalSample(ServerLevel, long)} records the matching
 * per-town mid-prices ({@link TownMarket#unitPrice(Town, String)}) for every listed market item
 * so town and global series share identical timestamps.
 */
public final class MarketHistoryService {

    private static final MarketHistorySampler SAMPLER = new MarketHistorySampler(MarketPriceHistory.get());
    private static volatile BiConsumer<MinecraftServer, Long> sampleListener;

    private MarketHistoryService() {
    }

    /** Installs a listener invoked on the server thread whenever new hourly samples are recorded. */
    public static void setSampleListener(BiConsumer<MinecraftServer, Long> listener) {
        sampleListener = listener;
    }

    /**
     * Live global price index of a listed resource, or {@code Float.NaN} if not listed on the market.
     */
    public static float globalPrice(String resourceId) {
        if (resourceId == null || resourceId.isEmpty()) {
            return Float.NaN;
        }
        GlobalMarket market = GlobalMarket.get();
        if (!market.isListed(resourceId)) {
            return Float.NaN;
        }
        return market.getPrice(resourceId);
    }

    /**
     * Single indirection for a town's market price index (mid price before the buy/sell spread)
     * of a listed resource. Returns {@code Float.NaN} if the town is null or the item is not listed.
     */
    public static float townPrice(Town town, String resourceId) {
        if (town == null || resourceId == null || resourceId.isEmpty()
                || !GlobalMarket.get().isListed(resourceId)) {
            return Float.NaN;
        }
        return TownMarket.unitPrice(town, resourceId);
    }

    /** Ledger resource id of the currency (graphed as Town Treasury rather than a global commodity). */
    public static String currencyResourceId() {
        return Currency.ledgerId();
    }

    /** True when {@code resourceId} represents a town's currency/treasury balance series. */
    public static boolean isTreasuryResourceId(String resourceId) {
        if (resourceId == null || resourceId.isEmpty()) {
            return false;
        }
        return Currency.MONEY.equals(resourceId) || resourceId.equals(currencyResourceId());
    }

    /**
     * Current total treasury balance (held + escrowed currency) of {@code town},
     * or {@code Float.NaN} if {@code town} is null.
     */
    public static float townTreasury(Town town) {
        if (town == null) {
            return Float.NaN;
        }
        String currencyId = currencyResourceId();
        if (currencyId == null || currencyId.isEmpty()) {
            return Float.NaN;
        }
        return (float) Math.max(0L, town.getTotalResourceCount(currencyId));
    }

    /** All listed market resource ids, excluding the configured currency item. */
    public static Set<String> allMarketResourceIds() {
        String currencyId = currencyResourceId();
        GlobalMarket market = GlobalMarket.get();
        Set<String> ids = new LinkedHashSet<>();
        for (ResourceType type : ResourceRegistry.getAll()) {
            String id = type.getId();
            if (id != null && !id.isEmpty() && !id.equals(currencyId) && market.isListed(id)) {
                ids.add(id);
            }
        }
        return ids;
    }

    /**
     * Invoked from {@link TownManager#tick()} on the overworld immediately after
     * {@link GlobalMarket#advanceTo(long)} records a new hourly global sample.
     */
    public static void onGlobalSample(ServerLevel overworld, long gameTime) {
        if (overworld == null) {
            return;
        }
        MarketPriceHistory history = MarketPriceHistory.get();
        Map<UUID, Town> townsById = collectAllTowns();
        Set<String> resourceIds = allMarketResourceIds();

        boolean recorded = SAMPLER.recordAt(
                gameTime,
                resourceIds,
                townsById.keySet(),
                (townId, resourceId) -> townPrice(townsById.get(townId), resourceId));

        if (recorded) {
            String currencyId = currencyResourceId();
            if (currencyId != null && !currencyId.isEmpty()) {
                for (Map.Entry<UUID, Town> entry : townsById.entrySet()) {
                    float balance = townTreasury(entry.getValue());
                    if (Float.isFinite(balance) && balance >= 0.0f) {
                        history.recordTownNonNegative(entry.getKey(), currencyId, gameTime, balance);
                    }
                }
            }
        }

        history.pruneTownsNotIn(townsById.keySet());

        BiConsumer<MinecraftServer, Long> listener = sampleListener;
        MinecraftServer server = overworld.getServer();
        if (listener != null && server != null) {
            listener.accept(server, gameTime);
        }
    }

    private static Map<UUID, Town> collectAllTowns() {
        Map<UUID, Town> towns = new LinkedHashMap<>();
        for (TownManager manager : TownManager.getAllInstances()) {
            towns.putAll(manager.getAllTowns());
        }
        return towns;
    }
}
