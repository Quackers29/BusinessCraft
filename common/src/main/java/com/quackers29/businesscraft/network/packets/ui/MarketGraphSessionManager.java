package com.quackers29.businesscraft.network.packets.ui;

import com.quackers29.businesscraft.economy.HistoryTime;
import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.block.entity.TownInterfaceEntity;
import com.quackers29.businesscraft.economy.GraphCategory;
import com.quackers29.businesscraft.economy.GraphHistory;
import com.quackers29.businesscraft.economy.GraphMetric;
import com.quackers29.businesscraft.economy.PriceHistoryBuffer;
import com.quackers29.businesscraft.economy.TieredHistoryBuffer;
import com.quackers29.businesscraft.economy.TownGraphMetrics;
import com.quackers29.businesscraft.mc.Currency;
import com.quackers29.businesscraft.network.LoadedTownAccess;
import com.quackers29.businesscraft.network.ServerPacketGuards;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.TownManager;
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
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks open graph screens on the server, rate-limits their requests, checks town reach and
 * metric availability, and pushes the newest sample to each viewer when one is taken.
 */
public final class MarketGraphSessionManager {
    private static final Logger LOGGER = LoggerFactory.getLogger(MarketGraphSessionManager.class);

    /** Sliding rate-limit window in milliseconds per player. */
    public static final long RATE_WINDOW_MS = 1000L;
    /** Maximum open/select requests accepted per player within {@link #RATE_WINDOW_MS}. */
    public static final int MAX_REQUESTS_PER_WINDOW = 12;

    public record ViewerSession(BlockPos townPos, UUID townId, String selectedResourceId, long windowTicks) {
        public ViewerSession(BlockPos townPos, UUID townId, String selectedResourceId) {
            this(townPos, townId, selectedResourceId, MarketGraphRequestPacket.ALL_HISTORY);
        }

        public ViewerSession withResource(String resourceId) {
            return new ViewerSession(townPos, townId, resourceId, windowTicks);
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

        long currentTick = HistoryTime.clock(player.serverLevel().getServer().overworld().getGameTime());
        long window = packet.getWindowTicks();
        if (packet.getAction() == MarketGraphRequestPacket.Action.OPEN) {
            List<MarketGraphCatalogPacket.ItemSummary> items = buildCatalogItems(town);
            String initial = initialMetric(items, packet.getInitialCategory());
            SESSIONS.put(playerId, new ViewerSession(townPos, town.getId(), initial, window));

            PlatformAccess.getNetworkMessages().sendToPlayer(
                    new MarketGraphCatalogPacket(townPos, town.getName(), resolveCurrencyName(), currentTick, items),
                    player);

            if (initial != null) {
                sendFullSeries(player, townPos, town, townManager, initial, currentTick, window);
            }
            return;
        }

        if (packet.getAction() == MarketGraphRequestPacket.Action.SELECT) {
            String metricId = ServerPacketGuards.sanitizeBoundedText(
                    packet.getResourceId(), ServerPacketGuards.MAX_PACKET_STRING_LENGTH);
            if (!isSelectable(metricId)) {
                LOGGER.debug("Rejected unknown graph metric '{}' from {}", metricId, player.getName().getString());
                return;
            }
            SESSIONS.put(playerId, new ViewerSession(townPos, town.getId(), metricId, window));
            sendFullSeries(player, townPos, town, townManager, metricId, currentTick, window);
        }
    }

    /** Whether a client may select {@code metricId} now (package-visible for tests). */
    static boolean isSelectable(String metricId) {
        return metricId != null && !metricId.isEmpty() && TownGraphMetrics.find(metricId) != null;
    }

    /** The first metric of {@code category}, else the first metric at all, else {@code null}. */
    static String initialMetric(List<MarketGraphCatalogPacket.ItemSummary> items, GraphCategory category) {
        for (MarketGraphCatalogPacket.ItemSummary item : items) {
            if (item.category() == category) {
                return item.resourceId();
            }
        }
        return items.isEmpty() ? null : items.get(0).resourceId();
    }

    /**
     * Pushes the newest sample to every online viewer who is still in reach of their viewed town.
     * Viewers who disconnected or walked out of reach are evicted.
     */
    public static void onNewSample(MinecraftServer server, long sampleTick) {
        if (server == null || SESSIONS.isEmpty()) {
            return;
        }
        GraphHistory history = GraphHistory.get();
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
            String metricId = session.selectedResourceId();
            if (!isSelectable(metricId)) {
                continue;
            }
            TownManager townManager = TownManager.get(player.serverLevel());
            Town town = townManager == null ? null : townManager.getTown(session.townId());
            if (town == null) {
                it.remove();
                continue;
            }

            TieredHistoryBuffer.Series global = latestOf(history.globalSeries(metricId));
            TieredHistoryBuffer.Series own = latestOf(history.townSeries(session.townId(), metricId));
            List<MarketGraphSeriesPacket.OtherTownSeries> otherTowns = collectOtherTowns(
                    townManager, town.getId(), metricId, Long.MIN_VALUE, true);

            PlatformAccess.getNetworkMessages().sendToPlayer(
                    new MarketGraphSeriesPacket(session.townPos(), metricId, sampleTick, true,
                            currentGlobal(metricId), currentTown(metricId, town),
                            global.ticks(), global.values(), own.ticks(), own.values(), otherTowns),
                    player);
        }
    }

    private static void sendFullSeries(ServerPlayer player, BlockPos townPos, Town town,
            TownManager townManager, String metricId, long currentTick, long windowTicks) {
        GraphHistory history = GraphHistory.get();
        long minTick = windowStart(currentTick, windowTicks);
        TieredHistoryBuffer.Series global = windowOf(history.globalSeries(metricId), minTick);
        TieredHistoryBuffer.Series own = windowOf(history.townSeries(town.getId(), metricId), minTick);

        List<MarketGraphSeriesPacket.OtherTownSeries> otherTowns = collectOtherTowns(
                townManager, town.getId(), metricId, minTick, false);

        PlatformAccess.getNetworkMessages().sendToPlayer(
                new MarketGraphSeriesPacket(townPos, metricId, currentTick, false,
                        currentGlobal(metricId), currentTown(metricId, town),
                        global.ticks(), global.values(), own.ticks(), own.values(), otherTowns),
                player);
    }

    /** First tick inside a window ending at {@code nowTick} (package-visible for tests). */
    static long windowStart(long nowTick, long windowTicks) {
        if (windowTicks <= 0L || windowTicks == MarketGraphRequestPacket.ALL_HISTORY || windowTicks >= nowTick) {
            return Long.MIN_VALUE;
        }
        return nowTick - windowTicks;
    }

    private static TieredHistoryBuffer.Series windowOf(TieredHistoryBuffer buffer, long minTick) {
        return buffer == null ? TieredHistoryBuffer.Series.EMPTY : buffer.samplesSince(minTick);
    }

    private static TieredHistoryBuffer.Series latestOf(TieredHistoryBuffer buffer) {
        PriceHistoryBuffer.Sample latest = buffer == null ? null : buffer.latest();
        return latest == null
                ? TieredHistoryBuffer.Series.EMPTY
                : new TieredHistoryBuffer.Series(new long[] { latest.tick() }, new float[] { latest.price() });
    }

    private static List<MarketGraphSeriesPacket.OtherTownSeries> collectOtherTowns(
            TownManager townManager, UUID currentTownId, String metricId, long minTick, boolean latestOnly) {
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

        GraphHistory history = GraphHistory.get();
        int limit = Math.min(others.size(), MarketGraphSeriesPacket.MAX_OTHER_TOWNS);
        List<MarketGraphSeriesPacket.OtherTownSeries> result = new ArrayList<>(limit);
        for (int i = 0; i < limit; i++) {
            Town other = others.get(i);
            TieredHistoryBuffer buffer = history.townSeries(other.getId(), metricId);
            TieredHistoryBuffer.Series series = latestOnly ? latestOf(buffer) : windowOf(buffer, minTick);
            String name = other.getName() != null ? other.getName() : "";
            result.add(new MarketGraphSeriesPacket.OtherTownSeries(other.getId(), name,
                    currentTown(metricId, other), series.ticks(), series.values()));
        }
        return result;
    }

    /** Builds the catalog list shown in the graph screen (package-visible for tests). */
    static List<MarketGraphCatalogPacket.ItemSummary> buildCatalogItems(Town town) {
        List<MarketGraphCatalogPacket.ItemSummary> items = new ArrayList<>();
        for (GraphMetric metric : TownGraphMetrics.catalog(town, GraphHistory.get())) {
            items.add(new MarketGraphCatalogPacket.ItemSummary(
                    metric.id(), metric.iconItemId(), metric.displayName(),
                    currentGlobal(metric.id()), currentTown(metric.id(), town),
                    metric.category(), metric.unitLabel(), metric.hasGlobal(), metric.allowZero()));
        }
        return items;
    }

    private static float currentGlobal(String metricId) {
        float value = TownGraphMetrics.globalValue(metricId);
        return Float.isFinite(value) && value > 0.0f ? value : 0.0f;
    }

    private static float currentTown(String metricId, Town town) {
        float value = TownGraphMetrics.townValue(metricId, town);
        return Float.isFinite(value) && value >= 0.0f ? value : 0.0f;
    }

    private static String resolveCurrencyName() {
        return Currency.name();
    }
}
