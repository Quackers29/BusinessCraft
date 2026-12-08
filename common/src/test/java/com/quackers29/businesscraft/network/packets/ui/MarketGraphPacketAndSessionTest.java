package com.quackers29.businesscraft.network.packets.ui;

import com.quackers29.businesscraft.economy.GraphCategory;
import com.quackers29.businesscraft.economy.TieredHistoryBuffer;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class MarketGraphPacketAndSessionTest {

    private static final BlockPos POS = new BlockPos(10, 64, -20);

    @AfterEach
    void tearDown() {
        MarketGraphSessionManager.clearAll();
        ClientMarketGraphCache.getInstance().clear();
    }

    @Test
    void requestPacketRoundTripsActionCategoryAndWindow() {
        for (MarketGraphRequestPacket original : List.of(
                MarketGraphRequestPacket.open(POS, GraphCategory.STOCK, 3_600L),
                MarketGraphRequestPacket.close(POS),
                MarketGraphRequestPacket.select(POS, "price:iron", MarketGraphRequestPacket.ALL_HISTORY))) {
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            try {
                MarketGraphRequestPacket.encode(original, buf);
                MarketGraphRequestPacket decoded = MarketGraphRequestPacket.decode(buf);
                assertEquals(0, buf.readableBytes());
                assertEquals(original.getTownPos(), decoded.getTownPos());
                assertEquals(original.getAction(), decoded.getAction());
                assertEquals(original.getResourceId(), decoded.getResourceId());
                assertEquals(original.getWindowTicks(), decoded.getWindowTicks());
                if (original.getAction() == MarketGraphRequestPacket.Action.OPEN) {
                    assertEquals(GraphCategory.STOCK, decoded.getInitialCategory());
                }
            } finally {
                buf.release();
            }
        }
    }

    @Test
    void seriesPacketRoundTripsEmptyAndFullCapacityWithoutLoss() {
        // Empty series
        MarketGraphSeriesPacket empty = new MarketGraphSeriesPacket(
                POS, "wood", 0L, false, 0.25f, 0.25f,
                new long[0], new float[0], new long[0], new float[0]);
        FriendlyByteBuf emptyBuf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            MarketGraphSeriesPacket.encode(empty, emptyBuf);
            MarketGraphSeriesPacket decoded = MarketGraphSeriesPacket.decode(emptyBuf);
            assertEquals(0, emptyBuf.readableBytes());
            assertEquals(0, decoded.getGlobalTicks().length);
            assertEquals(0, decoded.getTownTicks().length);
        } finally {
            emptyBuf.release();
        }

        // Full stitched capacity
        int cap = TieredHistoryBuffer.MAX_POINTS;
        long[] gTicks = new long[cap];
        float[] gPrices = new float[cap];
        long[] tTicks = new long[cap];
        float[] tPrices = new float[cap];
        for (int i = 0; i < cap; i++) {
            gTicks[i] = 100_000L + i * 1000L;
            gPrices[i] = 0.05f + i * 0.0125f;
            tTicks[i] = 100_000L + i * 1000L;
            tPrices[i] = 0.04f + i * 0.015f;
        }
        MarketGraphSeriesPacket full = new MarketGraphSeriesPacket(
                POS, "food", 267_000L, false, gPrices[cap - 1], tPrices[cap - 1],
                gTicks, gPrices, tTicks, tPrices);
        FriendlyByteBuf fullBuf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            MarketGraphSeriesPacket.encode(full, fullBuf);
            assertTrue(fullBuf.readableBytes() < 8000, "encoded full series should stay compact");
            MarketGraphSeriesPacket decoded = MarketGraphSeriesPacket.decode(fullBuf);
            assertEquals(0, fullBuf.readableBytes());
            assertArrayEquals(gTicks, decoded.getGlobalTicks());
            assertArrayEquals(gPrices, decoded.getGlobalPrices(), 0.0f);
            assertArrayEquals(tTicks, decoded.getTownTicks());
            assertArrayEquals(tPrices, decoded.getTownPrices(), 0.0f);
        } finally {
            fullBuf.release();
        }
    }

    @Test
    void seriesPacketRejectsOversizedOrNegativeLength() {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            buf.writeBlockPos(POS);
            buf.writeUtf("wood");
            buf.writeLong(1000L);
            buf.writeBoolean(false);
            buf.writeFloat(1.0f);
            buf.writeFloat(1.0f);
            buf.writeVarInt(TieredHistoryBuffer.MAX_POINTS + 1);
            assertThrows(IllegalArgumentException.class, () -> MarketGraphSeriesPacket.decode(buf));
        } finally {
            buf.release();
        }
    }

    @Test
    void clientCacheReplacesAndAppendsLiveUpdatesCleanly() {
        ClientMarketGraphCache cache = ClientMarketGraphCache.getInstance();
        cache.applyCatalog(new MarketGraphCatalogPacket(
                POS, "Oakville", "Emerald", 2000L,
                List.of(price("price:wood", 0.25f, 0.28f))));

        cache.applySeries(new MarketGraphSeriesPacket(
                POS, "price:wood", 2000L, false, 0.25f, 0.28f,
                new long[] { 1000L, 2000L }, new float[] { 0.24f, 0.25f },
                new long[] { 1000L, 2000L }, new float[] { 0.26f, 0.28f }));

        // Append duplicate tick (ignored) and new tick (appended)
        cache.applySeries(new MarketGraphSeriesPacket(
                POS, "price:wood", 3000L, true, 0.30f, 0.32f,
                new long[] { 2000L, 3000L }, new float[] { 0.99f, 0.30f },
                new long[] { 3000L }, new float[] { 0.32f }));

        ClientMarketGraphCache.SeriesData series = cache.getSeries("price:wood");
        assertNotNull(series);
        assertArrayEquals(new long[] { 1000L, 2000L, 3000L }, series.globalTicks());
        assertArrayEquals(new float[] { 0.24f, 0.25f, 0.30f }, series.globalPrices(), 1e-6f);
        assertArrayEquals(new long[] { 1000L, 2000L, 3000L }, series.townTicks());
        assertArrayEquals(new float[] { 0.26f, 0.28f, 0.32f }, series.townPrices(), 1e-6f);
        assertEquals(0.30f, cache.getItems().get(0).currentGlobalPrice(), 1e-6f);
        assertEquals(0.32f, cache.getItems().get(0).currentTownPrice(), 1e-6f);
    }

    @Test
    void sessionManagerRateLimitsBurstAndResetsWindow() {
        UUID player = UUID.randomUUID();
        long t0 = 10_000L;
        for (int i = 0; i < MarketGraphSessionManager.MAX_REQUESTS_PER_WINDOW; i++) {
            assertTrue(MarketGraphSessionManager.allowRequest(player, t0 + i));
        }
        assertFalse(MarketGraphSessionManager.allowRequest(player, t0 + 50));
        // After window elapses, requests are accepted again
        assertTrue(MarketGraphSessionManager.allowRequest(player, t0 + MarketGraphSessionManager.RATE_WINDOW_MS));
    }

    @Test
    void sessionManagerLifecycleAndClearAll() {
        UUID player = UUID.randomUUID();
        UUID town = UUID.randomUUID();
        MarketGraphSessionManager.putSession(player, new MarketGraphSessionManager.ViewerSession(POS, town, "wood"));
        assertEquals(1, MarketGraphSessionManager.activeViewerCount());
        assertEquals("wood", MarketGraphSessionManager.getSession(player).selectedResourceId());

        MarketGraphSessionManager.closeSession(player);
        assertEquals(0, MarketGraphSessionManager.activeViewerCount());

        MarketGraphSessionManager.putSession(player, new MarketGraphSessionManager.ViewerSession(POS, town, "iron"));
        MarketGraphSessionManager.clearAll();
        assertEquals(0, MarketGraphSessionManager.activeViewerCount());
    }

    @Test
    void seriesPacketRoundTripsOtherTownsAndRejectsOversizedOtherCount() {
        UUID townB = UUID.randomUUID();
        UUID townC = UUID.randomUUID();
        MarketGraphSeriesPacket packet = new MarketGraphSeriesPacket(
                POS, "iron", 5000L, false, 1.0f, 1.1f,
                new long[] { 4000L, 5000L }, new float[] { 0.95f, 1.0f },
                new long[] { 4000L, 5000L }, new float[] { 1.05f, 1.1f },
                List.of(
                        new MarketGraphSeriesPacket.OtherTownSeries(
                                townB, "Birchton", 0.9f,
                                new long[] { 4000L, 5000L }, new float[] { 0.88f, 0.9f }),
                        new MarketGraphSeriesPacket.OtherTownSeries(
                                townC, "Cedarport", 1.25f,
                                new long[0], new float[0])));
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            MarketGraphSeriesPacket.encode(packet, buf);
            MarketGraphSeriesPacket decoded = MarketGraphSeriesPacket.decode(buf);
            assertEquals(0, buf.readableBytes());
            assertEquals(2, decoded.getOtherTowns().size());
            assertEquals(townB, decoded.getOtherTowns().get(0).townId());
            assertEquals("Birchton", decoded.getOtherTowns().get(0).townName());
            assertEquals(0.9f, decoded.getOtherTowns().get(0).currentPrice(), 0.0f);
            assertArrayEquals(new long[] { 4000L, 5000L }, decoded.getOtherTowns().get(0).ticks());
            assertArrayEquals(new float[] { 0.88f, 0.9f }, decoded.getOtherTowns().get(0).prices(), 0.0f);
            assertEquals(townC, decoded.getOtherTowns().get(1).townId());
            assertEquals("Cedarport", decoded.getOtherTowns().get(1).townName());
            assertEquals(0, decoded.getOtherTowns().get(1).ticks().length);
        } finally {
            buf.release();
        }

        FriendlyByteBuf badBuf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            badBuf.writeBlockPos(POS);
            badBuf.writeUtf("iron");
            badBuf.writeLong(1000L);
            badBuf.writeBoolean(false);
            badBuf.writeFloat(1.0f);
            badBuf.writeFloat(1.0f);
            badBuf.writeVarInt(0); // global
            badBuf.writeVarInt(0); // town
            badBuf.writeVarInt(MarketGraphSeriesPacket.MAX_OTHER_TOWNS + 1);
            assertThrows(IllegalArgumentException.class, () -> MarketGraphSeriesPacket.decode(badBuf));
        } finally {
            badBuf.release();
        }
    }

    @Test
    void clientCacheReplacesAndAppendsOtherTownsCleanly() {
        ClientMarketGraphCache cache = ClientMarketGraphCache.getInstance();
        cache.applyCatalog(new MarketGraphCatalogPacket(
                POS, "Oakville", "Emerald", 2000L,
                List.of(price("price:wood", 0.25f, 0.28f))));

        UUID townB = UUID.randomUUID();
        UUID townC = UUID.randomUUID();
        cache.applySeries(new MarketGraphSeriesPacket(
                POS, "price:wood", 2000L, false, 0.25f, 0.28f,
                new long[] { 1000L, 2000L }, new float[] { 0.24f, 0.25f },
                new long[] { 1000L, 2000L }, new float[] { 0.26f, 0.28f },
                List.of(new MarketGraphSeriesPacket.OtherTownSeries(
                        townB, "Birchton", 0.22f,
                        new long[] { 1000L, 2000L }, new float[] { 0.20f, 0.22f }))));

        // Append new sample for townB (plus duplicate tick ignored) and newly founded townC
        cache.applySeries(new MarketGraphSeriesPacket(
                POS, "price:wood", 3000L, true, 0.30f, 0.32f,
                new long[] { 3000L }, new float[] { 0.30f },
                new long[] { 3000L }, new float[] { 0.32f },
                List.of(
                        new MarketGraphSeriesPacket.OtherTownSeries(
                                townB, "Birchton", 0.24f,
                                new long[] { 2000L, 3000L }, new float[] { 0.99f, 0.24f }),
                        new MarketGraphSeriesPacket.OtherTownSeries(
                                townC, "Cedarport", 0.35f,
                                new long[] { 3000L }, new float[] { 0.35f }))));

        ClientMarketGraphCache.SeriesData series = cache.getSeries("price:wood");
        assertNotNull(series);
        List<ClientMarketGraphCache.OtherTownSnapshot> others = series.otherTowns();
        assertEquals(2, others.size());
        assertEquals(townB, others.get(0).townId());
        assertArrayEquals(new long[] { 1000L, 2000L, 3000L }, others.get(0).ticks());
        assertArrayEquals(new float[] { 0.20f, 0.22f, 0.24f }, others.get(0).prices(), 1e-6f);
        assertEquals(0.24f, others.get(0).currentPrice(), 1e-6f);

        assertEquals(townC, others.get(1).townId());
        assertEquals("Cedarport", others.get(1).townName());
        assertArrayEquals(new long[] { 3000L }, others.get(1).ticks());
        assertArrayEquals(new float[] { 0.35f }, others.get(1).prices(), 1e-6f);
    }

    @Test
    void clientCachePreservesZeroValuedTreasurySeries() {
        ClientMarketGraphCache cache = ClientMarketGraphCache.getInstance();
        cache.applyCatalog(new MarketGraphCatalogPacket(
                POS, "Oakville", "Emerald", 2000L,
                List.of(new MarketGraphCatalogPacket.ItemSummary("stat:money", "minecraft:emerald", "Town Treasury", 0.0f, 0.0f,
                        GraphCategory.STATS, "Emerald", false, true))));

        UUID townB = UUID.randomUUID();
        cache.applySeries(new MarketGraphSeriesPacket(
                POS, "stat:money", 2000L, false, 0.0f, 0.0f,
                new long[0], new float[0],
                new long[] { 1000L, 2000L }, new float[] { 10.0f, 0.0f },
                List.of(new MarketGraphSeriesPacket.OtherTownSeries(
                        townB, "Birchton", 0.0f,
                        new long[] { 1000L, 2000L }, new float[] { 0.0f, 25.0f }))));

        cache.applySeries(new MarketGraphSeriesPacket(
                POS, "stat:money", 3000L, true, 0.0f, 0.0f,
                new long[0], new float[0],
                new long[] { 3000L }, new float[] { 0.0f },
                List.of(new MarketGraphSeriesPacket.OtherTownSeries(
                        townB, "Birchton", 0.0f,
                        new long[] { 3000L }, new float[] { 0.0f }))));

        ClientMarketGraphCache.SeriesData series = cache.getSeries("stat:money");
        assertNotNull(series);
        assertEquals(0, series.globalTicks().length);
        assertArrayEquals(new long[] { 1000L, 2000L, 3000L }, series.townTicks());
        assertArrayEquals(new float[] { 10.0f, 0.0f, 0.0f }, series.townPrices(), 0.0f);
        assertEquals(1, series.otherTowns().size());
        assertArrayEquals(new float[] { 0.0f, 25.0f, 0.0f }, series.otherTowns().get(0).prices(), 0.0f);
    }

    private static MarketGraphCatalogPacket.ItemSummary price(String id, float global, float town) {
        return new MarketGraphCatalogPacket.ItemSummary(id, "minecraft:oak_log", "Oak Log", global, town,
                GraphCategory.PRICES, "Emerald", true, false);
    }

    @Test
    void catalogPacketRoundTripsMetricFlags() {
        MarketGraphCatalogPacket packet = new MarketGraphCatalogPacket(POS, "Oakville", "Emerald", 9L, List.of(
                new MarketGraphCatalogPacket.ItemSummary("stat:happiness", "minecraft:sunflower", "Happiness",
                        0f, 62f, GraphCategory.STATS, "%", false, true),
                price("price:wood", 0.25f, 0.28f)));
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            MarketGraphCatalogPacket.encode(packet, buf);
            MarketGraphCatalogPacket decoded = MarketGraphCatalogPacket.decode(buf);
            assertEquals(0, buf.readableBytes());
            assertEquals(packet.getItems(), decoded.getItems());
        } finally {
            buf.release();
        }
    }

    @Test
    void windowStartAndInitialMetric() {
        assertEquals(Long.MIN_VALUE, MarketGraphSessionManager.windowStart(10_000L, MarketGraphRequestPacket.ALL_HISTORY));
        assertEquals(Long.MIN_VALUE, MarketGraphSessionManager.windowStart(1_000L, 72_000L), "window longer than history");
        assertEquals(10_000L - 3_600L, MarketGraphSessionManager.windowStart(10_000L, 3_600L));

        List<MarketGraphCatalogPacket.ItemSummary> items = List.of(
                new MarketGraphCatalogPacket.ItemSummary("stat:money", "", "Town Treasury", 0f, 5f,
                        GraphCategory.STATS, "Emerald", false, true),
                new MarketGraphCatalogPacket.ItemSummary("stock:wood", "", "Wood", 0f, 5f,
                        GraphCategory.STOCK, "", false, true));
        assertEquals("stock:wood", MarketGraphSessionManager.initialMetric(items, GraphCategory.STOCK));
        assertEquals("stat:money", MarketGraphSessionManager.initialMetric(items, GraphCategory.PRICES),
                "an empty tab falls back to the first metric");
        assertNull(MarketGraphSessionManager.initialMetric(List.of(), GraphCategory.STATS));
    }

    @Test
    void clientCacheTakesZeroRuleFromCatalog() {
        ClientMarketGraphCache cache = ClientMarketGraphCache.getInstance();
        cache.applyCatalog(new MarketGraphCatalogPacket(POS, "Oakville", "Emerald", 1L, List.of(
                new MarketGraphCatalogPacket.ItemSummary("stock:wood", "", "Wood", 0f, 0f,
                        GraphCategory.STOCK, "", false, true),
                price("price:wood", 0.25f, 0.28f))));
        assertTrue(cache.allowsZero("stock:wood"));
        assertFalse(cache.allowsZero("price:wood"));
        assertNotNull(cache.getItem("stock:wood"));
    }
}
