package com.quackers29.businesscraft.network.packets.ui;

import com.quackers29.businesscraft.client.ClientStateReset;
import com.quackers29.businesscraft.economy.TieredHistoryBuffer;
import com.quackers29.businesscraft.economy.PriceHistoryBuffer;
import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Client-side cache of the currently viewed town's graph catalog and fetched metric series.
 * Cleared automatically on disconnect via {@link ClientStateReset}.
 */
public final class ClientMarketGraphCache {
    private static final ClientMarketGraphCache INSTANCE = new ClientMarketGraphCache();

    static {
        ClientStateReset.register("marketGraph", INSTANCE::clear);
    }

    /** Immutable snapshot of one other town's cached series for rendering. */
    public record OtherTownSnapshot(
            UUID townId,
            String townName,
            float currentPrice,
            long[] ticks,
            float[] prices) {
    }

    public static final class SeriesData {
        private static final class OtherTownEntry {
            final UUID townId;
            String townName;
            final PriceHistoryBuffer buffer = new PriceHistoryBuffer(TieredHistoryBuffer.MAX_POINTS);
            float currentPrice;

            OtherTownEntry(UUID townId, String townName, float currentPrice) {
                this.townId = townId;
                this.townName = townName;
                this.currentPrice = currentPrice;
            }
        }

        private final PriceHistoryBuffer global = new PriceHistoryBuffer(TieredHistoryBuffer.MAX_POINTS);
        private final PriceHistoryBuffer town = new PriceHistoryBuffer(TieredHistoryBuffer.MAX_POINTS);
        private final Map<UUID, OtherTownEntry> otherTowns = new LinkedHashMap<>();
        private float currentGlobalPrice;
        private float currentTownPrice;

        public synchronized void replace(float currentGlobal, float currentTown,
                long[] globalTicks, float[] globalPrices,
                long[] townTicks, float[] townPrices,
                List<MarketGraphSeriesPacket.OtherTownSeries> others,
                boolean allowZero) {
            this.currentGlobalPrice = currentGlobal;
            this.currentTownPrice = currentTown;
            this.global.restore(globalTicks, globalPrices);
            if (allowZero) {
                this.town.restoreNonNegative(townTicks, townPrices);
            } else {
                this.town.restore(townTicks, townPrices);
            }
            this.otherTowns.clear();
            if (others != null) {
                for (MarketGraphSeriesPacket.OtherTownSeries other : others) {
                    OtherTownEntry entry = new OtherTownEntry(other.townId(), other.townName(), other.currentPrice());
                    if (allowZero) {
                        entry.buffer.restoreNonNegative(other.ticks(), other.prices());
                    } else {
                        entry.buffer.restore(other.ticks(), other.prices());
                    }
                    this.otherTowns.put(other.townId(), entry);
                }
            }
        }

        public synchronized void append(float currentGlobal, float currentTown,
                long[] globalTicks, float[] globalPrices,
                long[] townTicks, float[] townPrices,
                List<MarketGraphSeriesPacket.OtherTownSeries> others,
                boolean allowZero) {
            this.currentGlobalPrice = currentGlobal;
            this.currentTownPrice = currentTown;
            appendSamples(this.global, globalTicks, globalPrices, false);
            appendSamples(this.town, townTicks, townPrices, allowZero);
            if (others != null) {
                for (MarketGraphSeriesPacket.OtherTownSeries other : others) {
                    OtherTownEntry entry = this.otherTowns.computeIfAbsent(other.townId(),
                            id -> new OtherTownEntry(id, other.townName(), other.currentPrice()));
                    entry.townName = other.townName();
                    entry.currentPrice = other.currentPrice();
                    appendSamples(entry.buffer, other.ticks(), other.prices(), allowZero);
                }
            }
        }

        private static void appendSamples(PriceHistoryBuffer buf, long[] ticks, float[] prices, boolean allowZero) {
            int len = Math.min(ticks.length, prices.length);
            for (int i = 0; i < len; i++) {
                PriceHistoryBuffer.Sample latest = buf.latest();
                if (latest == null || ticks[i] > latest.tick()) {
                    if (allowZero) {
                        buf.recordNonNegative(ticks[i], prices[i]);
                    } else {
                        buf.record(ticks[i], prices[i]);
                    }
                }
            }
        }

        public synchronized long[] globalTicks() {
            return global.copyTicks();
        }

        public synchronized float[] globalPrices() {
            return global.copyPrices();
        }

        public synchronized long[] townTicks() {
            return town.copyTicks();
        }

        public synchronized float[] townPrices() {
            return town.copyPrices();
        }

        public synchronized float currentGlobalPrice() {
            return currentGlobalPrice;
        }

        public synchronized float currentTownPrice() {
            return currentTownPrice;
        }

        public synchronized List<OtherTownSnapshot> otherTowns() {
            if (otherTowns.isEmpty()) {
                return List.of();
            }
            List<OtherTownSnapshot> out = new ArrayList<>(otherTowns.size());
            for (OtherTownEntry entry : otherTowns.values()) {
                out.add(new OtherTownSnapshot(
                        entry.townId,
                        entry.townName,
                        entry.currentPrice,
                        entry.buffer.copyTicks(),
                        entry.buffer.copyPrices()));
            }
            return Collections.unmodifiableList(out);
        }
    }

    private volatile BlockPos townPos;
    private volatile String townName = "";
    private volatile String currencyName = "Emerald";
    private volatile long currentGameTick;
    private volatile List<MarketGraphCatalogPacket.ItemSummary> items = List.of();
    private final Map<String, SeriesData> seriesByResource = new ConcurrentHashMap<>();

    private ClientMarketGraphCache() {
    }

    public static ClientMarketGraphCache getInstance() {
        return INSTANCE;
    }

    public synchronized void clear() {
        townPos = null;
        townName = "";
        currencyName = "Emerald";
        currentGameTick = 0L;
        items = List.of();
        seriesByResource.clear();
    }

    public synchronized void applyCatalog(MarketGraphCatalogPacket packet) {
        if (packet == null) {
            return;
        }
        if (!Objects.equals(townPos, packet.getTownPos())) {
            seriesByResource.clear();
        }
        townPos = packet.getTownPos();
        townName = packet.getTownName();
        currencyName = packet.getCurrencyName();
        currentGameTick = packet.getCurrentGameTick();
        items = List.copyOf(packet.getItems());
    }

    public synchronized void applySeries(MarketGraphSeriesPacket packet) {
        if (packet == null) {
            return;
        }
        if (townPos != null && !Objects.equals(townPos, packet.getTownPos())) {
            return;
        }
        if (townPos == null) {
            townPos = packet.getTownPos();
        }
        currentGameTick = Math.max(currentGameTick, packet.getCurrentGameTick());
        SeriesData data = seriesByResource.computeIfAbsent(packet.getResourceId(), id -> new SeriesData());
        boolean allowZero = allowsZero(packet.getResourceId());
        if (packet.isAppend()) {
            data.append(packet.getCurrentGlobalPrice(), packet.getCurrentTownPrice(),
                    packet.getGlobalTicks(), packet.getGlobalPrices(),
                    packet.getTownTicks(), packet.getTownPrices(),
                    packet.getOtherTowns(), allowZero);
        } else {
            data.replace(packet.getCurrentGlobalPrice(), packet.getCurrentTownPrice(),
                    packet.getGlobalTicks(), packet.getGlobalPrices(),
                    packet.getTownTicks(), packet.getTownPrices(),
                    packet.getOtherTowns(), allowZero);
        }
        // Keep the item list's current prices aligned with the latest series update
        updateItemPrices(packet.getResourceId(), packet.getCurrentGlobalPrice(), packet.getCurrentTownPrice());
    }

    private void updateItemPrices(String resourceId, float globalPrice, float townPrice) {
        if (items.isEmpty() || resourceId == null) {
            return;
        }
        for (int i = 0; i < items.size(); i++) {
            MarketGraphCatalogPacket.ItemSummary item = items.get(i);
            if (item.resourceId().equals(resourceId)) {
                if (item.currentGlobalPrice() != globalPrice || item.currentTownPrice() != townPrice) {
                    List<MarketGraphCatalogPacket.ItemSummary> updated = new ArrayList<>(items);
                    updated.set(i, item.withValues(globalPrice, townPrice));
                    items = Collections.unmodifiableList(updated);
                }
                return;
            }
        }
    }

    /** Whether {@code metricId}'s series keeps zero values, from the catalog (prices never do). */
    public boolean allowsZero(String metricId) {
        for (MarketGraphCatalogPacket.ItemSummary item : items) {
            if (item.resourceId().equals(metricId)) {
                return item.allowZero();
            }
        }
        return com.quackers29.businesscraft.economy.TownGraphMetrics.allowsZero(metricId);
    }

    /** The catalog entry for {@code metricId}, or {@code null}. */
    public MarketGraphCatalogPacket.ItemSummary getItem(String metricId) {
        for (MarketGraphCatalogPacket.ItemSummary item : items) {
            if (item.resourceId().equals(metricId)) {
                return item;
            }
        }
        return null;
    }

    public BlockPos getTownPos() {
        return townPos;
    }

    public String getTownName() {
        return townName;
    }

    public String getCurrencyName() {
        return currencyName;
    }

    public long getCurrentGameTick() {
        return currentGameTick;
    }

    public List<MarketGraphCatalogPacket.ItemSummary> getItems() {
        return items;
    }

    public SeriesData getSeries(String resourceId) {
        return resourceId == null ? null : seriesByResource.get(resourceId);
    }

    public boolean hasCatalogFor(BlockPos pos) {
        return pos != null && Objects.equals(townPos, pos);
    }
}
