package com.quackers29.businesscraft.network.packets.ui;

import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.block.entity.TownInterfaceEntity;
import com.quackers29.businesscraft.config.EconomyConfig;
import com.quackers29.businesscraft.core.ResourceId;
import com.quackers29.businesscraft.economy.GlobalMarket;
import com.quackers29.businesscraft.economy.MarketHistoryService;
import com.quackers29.businesscraft.economy.MarketPriceHistory;
import com.quackers29.businesscraft.economy.PriceHistoryBuffer;
import com.quackers29.businesscraft.economy.ResourceRegistry;
import com.quackers29.businesscraft.economy.ResourceType;
import com.quackers29.businesscraft.mc.McIds;
import com.quackers29.businesscraft.network.LoadedTownAccess;
import com.quackers29.businesscraft.network.ServerPacketGuards;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.TownManager;
import com.quackers29.businesscraft.town.service.TownStockService;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks active Market Graph viewer sessions on the server, rate-limits client selection requests,
 * validates town reach and trading state, and pushes incremental live updates when new samples arrive.
 */
public final class MarketGraphSessionManager {
    private static final Logger LOGGER = LoggerFactory.getLogger(MarketGraphSessionManager.class);

    /** Sliding rate-limit window in milliseconds per player. */
    public static final long RATE_WINDOW_MS = 1000L;
    /** Maximum open/select requests accepted per player within {@link #RATE_WINDOW_MS}. */
    public static final int MAX_REQUESTS_PER_WINDOW = 12;

    public record ViewerSession(BlockPos townPos, UUID townId, String selectedResourceId) {
        public ViewerSession withResource(String resourceId) {
            return new ViewerSession(townPos, townId, resourceId);
        }
    }

    private static final class RateBucket {
        long windowStartMs;
        int count;

        boolean tryAcquire(long nowMs) {
            if (nowMs - windowStartMs >= RATE_WINDOW_MS) {
                windowStartMs = nowMs;
                count = 1;
                return true;
            }
            if (count >= MAX_REQUESTS_PER_WINDOW) {
                return false;
            }
            count++;
            return true;
        }
    }

    private static final Map<UUID, ViewerSession> SESSIONS = new ConcurrentHashMap<>();
    private static final Map<UUID, RateBucket> RATE_LIMITS = new ConcurrentHashMap<>();

    private MarketGraphSessionManager() {
    }

    /** Clears all viewer sessions and rate buckets (called on server stop). */
    public static void clearAll() {
        SESSIONS.clear();
        RATE_LIMITS.clear();
    }

    /** Removes a player's viewer session (e.g. on CLOSE or disconnect). */
    public static void closeSession(UUID playerId) {
        if (playerId != null) {
            SESSIONS.remove(playerId);
        }
    }

    /** Returns the active viewer session for {@code playerId}, or {@code null}. */
    public static ViewerSession getSession(UUID playerId) {
        return playerId == null ? null : SESSIONS.get(playerId);
    }

    /** Number of active viewer sessions. */
    public static int activeViewerCount() {
        return SESSIONS.size();
    }

    /** Pure rate-limit check (package-visible for deterministic unit tests). */
    static boolean allowRequest(UUID playerId, long nowMs) {
        if (playerId == null) {
            return false;
        }
        RateBucket bucket = RATE_LIMITS.computeIfAbsent(playerId, id -> new RateBucket());
        synchronized (bucket) {
            return bucket.tryAcquire(nowMs);
        }
    }

    /** Registers or updates a viewer session (package-visible for tests). */
    static void putSession(UUID playerId, ViewerSession session) {
        if (playerId != null && session != null) {
            SESSIONS.put(playerId, session);
        }
    }

    /** Handles a C2S {@link MarketGraphRequestPacket} on the server thread. */
    public static void handleRequest(ServerPlayer player, MarketGraphRequestPacket packet) {
        if (player == null || packet == null) {
            return;
        }
        UUID playerId = player.getUUID();
        if (packet.getAction() == MarketGraphRequestPacket.Action.CLOSE) {
            closeSession(playerId);
            return;
        }
        if (!EconomyConfig.get().tradingEnabled) {
            closeSession(playerId);
            return;
        }
        if (!allowRequest(playerId, System.currentTimeMillis())) {
            LOGGER.debug("Rate-limited MarketGraphRequestPacket from {}", player.getName().getString());
            return;
        }

        BlockPos townPos = packet.getTownPos();
        TownInterfaceEntity townInterface = LoadedTownAccess.getIfLoadedInReach(player, townPos);
        if (townInterface == null) {
            closeSession(playerId);
            return;
        }
        TownManager townManager = TownManager.get(player.serverLevel());
        Town town = townManager == null ? null : townManager.getTown(townInterface.getTownId());
        if (town == null) {
            closeSession(playerId);
            return;
        }

        long currentTick = player.serverLevel().getServer().overworld().getGameTime();
        if (packet.getAction() == MarketGraphRequestPacket.Action.OPEN) {
            List<MarketGraphCatalogPacket.ItemSummary> items = buildCatalogItems(town);
            String initialResource = items.isEmpty() ? null : items.get(0).resourceId();
            SESSIONS.put(playerId, new ViewerSession(townPos, town.getId(), initialResource));

            PlatformAccess.getNetworkMessages().sendToPlayer(
                    new MarketGraphCatalogPacket(townPos, town.getName(), resolveCurrencyName(), currentTick, items),
                    player);

            if (initialResource != null) {
                sendFullSeries(player, townPos, town, townManager, initialResource, currentTick);
            }
            return;
        }

        if (packet.getAction() == MarketGraphRequestPacket.Action.SELECT) {
            String resourceId = ServerPacketGuards.sanitizeBoundedText(
                    packet.getResourceId(), ServerPacketGuards.MAX_PACKET_STRING_LENGTH);
            Set<String> validIds = MarketHistoryService.allMarketResourceIds();
            if (resourceId.isEmpty() || !validIds.contains(resourceId)) {
                LOGGER.debug("Rejected unknown market graph item '{}' from {}",
                        resourceId, player.getName().getString());
                return;
            }
            SESSIONS.put(playerId, new ViewerSession(townPos, town.getId(), resourceId));
            sendFullSeries(player, townPos, town, townManager, resourceId, currentTick);
        }
    }

    /**
     * Pushes the newest sample to every online viewer who is still in reach of their viewed town.
     * Viewers who disconnected or walked out of reach are evicted.
     */
    public static void onNewSample(MinecraftServer server, long sampleTick) {
        if (server == null || SESSIONS.isEmpty()) {
            return;
        }
        if (!EconomyConfig.get().tradingEnabled) {
            SESSIONS.clear();
            return;
        }
        MarketPriceHistory history = MarketPriceHistory.get();
        Iterator<Map.Entry<UUID, ViewerSession>> it = SESSIONS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, ViewerSession> entry = it.next();
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            ViewerSession session = entry.getValue();
            if (player == null || player.hasDisconnected()) {
                it.remove();
                continue;
            }
            TownInterfaceEntity townInterface = LoadedTownAccess.getIfLoadedInReach(player, session.townPos());
            if (townInterface == null || !session.townId().equals(townInterface.getTownId())) {
                it.remove();
                continue;
            }
            String resourceId = session.selectedResourceId();
            if (resourceId == null || resourceId.isEmpty()) {
                continue;
            }
            TownManager townManager = TownManager.get(player.serverLevel());
            Town town = townManager == null ? null : townManager.getTown(session.townId());
            if (town == null) {
                it.remove();
                continue;
            }

            GlobalMarket.SeriesSnapshot gLatest = GlobalMarket.get().latestHistoryOf(resourceId);
            PriceHistoryBuffer townBuf = history.getTownSeries(session.townId(), resourceId);
            PriceHistoryBuffer.Sample tLatest = townBuf == null ? null : townBuf.latest();

            long[] gTicks = gLatest.ticks();
            float[] gPrices = gLatest.prices();
            long[] tTicks = tLatest != null ? new long[] { tLatest.tick() } : new long[0];
            float[] tPrices = tLatest != null ? new float[] { tLatest.price() } : new float[0];

            float currentGlobal = safePrice(MarketHistoryService.globalPrice(resourceId));
            float currentTown = safePrice(MarketHistoryService.townPrice(town, resourceId));
            List<MarketGraphSeriesPacket.OtherTownSeries> otherTowns = collectOtherTowns(
                    townManager, town.getId(), resourceId, true);

            PlatformAccess.getNetworkMessages().sendToPlayer(
                    new MarketGraphSeriesPacket(session.townPos(), resourceId, sampleTick, true,
                            currentGlobal, currentTown, gTicks, gPrices, tTicks, tPrices, otherTowns),
                    player);
        }
    }

    private static void sendFullSeries(ServerPlayer player, BlockPos townPos, Town town,
            TownManager townManager, String resourceId, long currentTick) {
        GlobalMarket.SeriesSnapshot globalSeries = GlobalMarket.get().historyOf(resourceId);
        PriceHistoryBuffer townBuf = MarketPriceHistory.get().getTownSeries(town.getId(), resourceId);

        long[] gTicks = globalSeries.ticks();
        float[] gPrices = globalSeries.prices();
        long[] tTicks = townBuf != null ? townBuf.copyTicks() : new long[0];
        float[] tPrices = townBuf != null ? townBuf.copyPrices() : new float[0];

        float currentGlobal = safePrice(MarketHistoryService.globalPrice(resourceId));
        float currentTown = safePrice(MarketHistoryService.townPrice(town, resourceId));
        List<MarketGraphSeriesPacket.OtherTownSeries> otherTowns = collectOtherTowns(
                townManager, town.getId(), resourceId, false);

        PlatformAccess.getNetworkMessages().sendToPlayer(
                new MarketGraphSeriesPacket(townPos, resourceId, currentTick, false,
                        currentGlobal, currentTown, gTicks, gPrices, tTicks, tPrices, otherTowns),
                player);
    }

    private static List<MarketGraphSeriesPacket.OtherTownSeries> collectOtherTowns(
            TownManager townManager, UUID currentTownId, String resourceId, boolean latestOnly) {
        if (townManager == null) {
            return List.of();
        }
        List<Town> others = new ArrayList<>();
        for (Town candidate : townManager.getAllTowns().values()) {
            if (candidate != null && candidate.getId() != null && !candidate.getId().equals(currentTownId)) {
                others.add(candidate);
            }
        }
        if (others.isEmpty()) {
            return List.of();
        }
        others.sort(Comparator
                .comparing((Town t) -> t.getName() != null ? t.getName() : "", String.CASE_INSENSITIVE_ORDER)
                .thenComparing(Town::getId));

        MarketPriceHistory history = MarketPriceHistory.get();
        int limit = Math.min(others.size(), MarketGraphSeriesPacket.MAX_OTHER_TOWNS);
        List<MarketGraphSeriesPacket.OtherTownSeries> result = new ArrayList<>(limit);
        for (int i = 0; i < limit; i++) {
            Town other = others.get(i);
            PriceHistoryBuffer buf = history.getTownSeries(other.getId(), resourceId);
            long[] ticks;
            float[] prices;
            if (buf == null) {
                ticks = new long[0];
                prices = new float[0];
            } else if (latestOnly) {
                PriceHistoryBuffer.Sample latest = buf.latest();
                ticks = latest != null ? new long[] { latest.tick() } : new long[0];
                prices = latest != null ? new float[] { latest.price() } : new float[0];
            } else {
                ticks = buf.copyTicks();
                prices = buf.copyPrices();
            }
            float curPrice = safePrice(MarketHistoryService.townPrice(other, resourceId));
            String name = other.getName() != null ? other.getName() : "";
            result.add(new MarketGraphSeriesPacket.OtherTownSeries(other.getId(), name, curPrice, ticks, prices));
        }
        return result;
    }

    private static List<MarketGraphCatalogPacket.ItemSummary> buildCatalogItems(Town town) {
        Set<String> resourceIds = MarketHistoryService.allMarketResourceIds();
        List<MarketGraphCatalogPacket.ItemSummary> items = new ArrayList<>(resourceIds.size());
        for (String resourceId : resourceIds) {
            float globalPrice = MarketHistoryService.globalPrice(resourceId);
            if (!Float.isFinite(globalPrice) || globalPrice <= 0.0f) {
                continue;
            }
            float townPrice = safePrice(MarketHistoryService.townPrice(town, resourceId));
            ResourceId canonicalItem = resolveCanonicalItem(resourceId);
            String itemIdStr = canonicalItem != null ? canonicalItem.toString() : "";
            String displayName = resolveDisplayName(resourceId, canonicalItem);
            items.add(new MarketGraphCatalogPacket.ItemSummary(
                    resourceId, itemIdStr, displayName, globalPrice, townPrice));
        }
        items.sort(Comparator.comparing(MarketGraphCatalogPacket.ItemSummary::displayName, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(MarketGraphCatalogPacket.ItemSummary::resourceId));
        return items;
    }

    private static ResourceId resolveCanonicalItem(String resourceId) {
        ResourceType type = ResourceRegistry.get(resourceId);
        if (type != null && type.getCanonicalItemId() != null) {
            return type.getCanonicalItemId();
        }
        return TownStockService.itemIdFor(resourceId);
    }

    private static String resolveDisplayName(String resourceId, ResourceId canonicalItem) {
        if (canonicalItem != null && McIds.exists(canonicalItem)) {
            return McIds.displayName(canonicalItem);
        }
        return resourceId;
    }

    private static String resolveCurrencyName() {
        ResourceId configured = ResourceId.tryParse(EconomyConfig.get().currencyItem);
        if (configured != null && McIds.exists(configured)) {
            return McIds.displayName(configured);
        }
        return "Emerald";
    }

    private static float safePrice(float price) {
        return Float.isFinite(price) && price > 0.0f ? price : 0.0f;
    }
}
