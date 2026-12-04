package com.quackers29.businesscraft.network.packets.ui;

import com.quackers29.businesscraft.client.ClientStateReset;
import com.quackers29.businesscraft.economy.MarketPriceHistory;
import com.quackers29.businesscraft.economy.PriceHistoryBuffer;
import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Client-side cache of the currently viewed town's Market Graph catalog and fetched item series.
 * Cleared automatically on disconnect via {@link ClientStateReset}.
 */
public final class ClientMarketGraphCache {
    private static final ClientMarketGraphCache INSTANCE = new ClientMarketGraphCache();

    static {
        ClientStateReset.register("marketGraph", INSTANCE::clear);
    }

    public static final class SeriesData {
        private final PriceHistoryBuffer global = new PriceHistoryBuffer(MarketPriceHistory.CAPACITY);
        private final PriceHistoryBuffer town = new PriceHistoryBuffer(MarketPriceHistory.CAPACITY);
        private float currentGlobalPrice;
        private float currentTownPrice;

        public synchronized void replace(float currentGlobal, float currentTown,
                long[] globalTicks, float[] globalPrices,
                long[] townTicks, float[] townPrices) {
            this.currentGlobalPrice = currentGlobal;
            this.currentTownPrice = currentTown;
            this.global.restore(globalTicks, globalPrices);
            this.town.restore(townTicks, townPrices);
        }

        public synchronized void append(float currentGlobal, float currentTown,
                long[] globalTicks, float[] globalPrices,
                long[] townTicks, float[] townPrices) {
            this.currentGlobalPrice = currentGlobal;
            this.currentTownPrice = currentTown;
            appendSamples(this.global, globalTicks, globalPrices);
            appendSamples(this.town, townTicks, townPrices);
        }

        private static void appendSamples(PriceHistoryBuffer buf, long[] ticks, float[] prices) {
            int len = Math.min(ticks.length, prices.length);
            for (int i = 0; i < len; i++) {
                PriceHistoryBuffer.Sample latest = buf.latest();
                if (latest == null || ticks[i] > latest.tick()) {
                    buf.record(ticks[i], prices[i]);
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
        if (packet.isAppend()) {
            data.append(packet.getCurrentGlobalPrice(), packet.getCurrentTownPrice(),
                    packet.getGlobalTicks(), packet.getGlobalPrices(),
                    packet.getTownTicks(), packet.getTownPrices());
        } else {
            data.replace(packet.getCurrentGlobalPrice(), packet.getCurrentTownPrice(),
                    packet.getGlobalTicks(), packet.getGlobalPrices(),
                    packet.getTownTicks(), packet.getTownPrices());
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
                    updated.set(i, new MarketGraphCatalogPacket.ItemSummary(
                            item.resourceId(), item.itemId(), item.displayName(), globalPrice, townPrice));
                    items = Collections.unmodifiableList(updated);
                }
                return;
            }
        }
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
