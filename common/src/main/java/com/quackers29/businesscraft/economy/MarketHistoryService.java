package com.quackers29.businesscraft.economy;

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
 * Server-side bridge between {@link MarketHistorySampler}, {@link GlobalMarket}, and live towns.
 * <p>
 * All price reads go through {@link #globalPrice(String)} and {@link #townPrice(Town, String)}
 * so dynamic per-town pricing changes only need updating in one place.
 */
public final class MarketHistoryService {

    private static final MarketHistorySampler SAMPLER = new MarketHistorySampler(MarketPriceHistory.get());
    private static volatile BiConsumer<MinecraftServer, Long> sampleListener;

    private MarketHistoryService() {
    }

    /** Installs a listener invoked on the server thread whenever new samples are recorded. */
    public static void setSampleListener(BiConsumer<MinecraftServer, Long> listener) {
        sampleListener = listener;
    }

    /**
     * Single indirection for the global market price index of {@code resourceId}.
     * Returns {@code Float.NaN} when the resource has no known price.
     */
    public static float globalPrice(String resourceId) {
        if (resourceId == null || resourceId.isEmpty()) {
            return Float.NaN;
        }
        GlobalMarket market = GlobalMarket.get();
        if (market.getPrices().containsKey(resourceId)
                || ResourceRegistry.get(resourceId) != null
                || ReferencePrices.find(resourceId).isPresent()) {
            return market.getPrice(resourceId);
        }
        return Float.NaN;
    }

    /**
     * Single indirection for a town's market price index (mid price) of {@code resourceId}.
     * When per-town dynamic pricing / spread is introduced, only this method needs to change.
     */
    public static float townPrice(Town town, String resourceId) {
        if (town == null) {
            return Float.NaN;
        }
        return globalPrice(resourceId);
    }

    /** Ledger resource id of the configured currency item (excluded from market graphs). */
    public static String currencyResourceId() {
        ResourceId configured = ResourceId.tryParse(EconomyConfig.get().currencyItem);
        ResourceId currency = configured != null ? configured : ResourceId.EMERALD;
        return TownStockService.idFor(currency);
    }

    /** All market resource ids (registered resources + traded/recorded resources), excluding currency. */
    public static Set<String> allMarketResourceIds() {
        String currencyId = currencyResourceId();
        Set<String> ids = new LinkedHashSet<>();
        for (ResourceType type : ResourceRegistry.getAll()) {
            String id = type.getId();
            if (id != null && !id.isEmpty() && !id.equals(currencyId)) {
                ids.add(id);
            }
        }
        for (String id : GlobalMarket.get().getPrices().keySet()) {
            if (id != null && !id.isEmpty() && !id.equals(currencyId)) {
                ids.add(id);
            }
        }
        for (String id : MarketPriceHistory.get().getGlobalSeriesMap().keySet()) {
            if (id != null && !id.isEmpty() && !id.equals(currencyId)) {
                ids.add(id);
            }
        }
        return ids;
    }

    /**
     * Invoked once per server tick from the overworld-anchored {@link TownManager#tick()}.
     * Fast-paths in O(1) on non-boundary ticks without scanning items or towns.
     */
    public static void tickServer(ServerLevel overworld) {
        if (overworld == null) {
            return;
        }
        long gameTime = overworld.getGameTime();
        MarketPriceHistory history = MarketPriceHistory.get();
        long last = history.getLastSampleTick();
        if (last != MarketPriceHistory.NO_SAMPLE_TICK && gameTime >= last
                && (gameTime - last) < SAMPLER.getIntervalTicks()) {
            return;
        }

        Map<UUID, Town> townsById = collectAllTowns();
        Set<String> resourceIds = allMarketResourceIds();

        int recorded = SAMPLER.tick(
                gameTime,
                resourceIds,
                townsById.keySet(),
                MarketHistoryService::globalPrice,
                (townId, resourceId) -> townPrice(townsById.get(townId), resourceId));

        if (recorded > 0) {
            history.pruneTownsNotIn(townsById.keySet());
            BiConsumer<MinecraftServer, Long> listener = sampleListener;
            MinecraftServer server = overworld.getServer();
            if (listener != null && server != null) {
                listener.accept(server, history.getLastSampleTick());
            }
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
