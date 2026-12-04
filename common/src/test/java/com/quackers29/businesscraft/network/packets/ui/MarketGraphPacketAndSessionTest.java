package com.quackers29.businesscraft.network.packets.ui;

import com.quackers29.businesscraft.economy.MarketPriceHistory;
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
    void requestPacketOpenAndCloseCarryOnlyPosAndAction() {
        for (MarketGraphRequestPacket original : List.of(
                MarketGraphRequestPacket.open(POS),
                MarketGraphRequestPacket.close(POS),
                MarketGraphRequestPacket.select(POS, "iron"))) {
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            try {
                MarketGraphRequestPacket.encode(original, buf);
                MarketGraphRequestPacket decoded = MarketGraphRequestPacket.decode(buf);
                assertEquals(0, buf.readableBytes());
                assertEquals(original.getTownPos(), decoded.getTownPos());
                assertEquals(original.getAction(), decoded.getAction());
                assertEquals(original.getResourceId(), decoded.getResourceId());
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

        // Full 168-sample capacity
        int cap = MarketPriceHistory.CAPACITY;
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
            assertTrue(fullBuf.readableBytes() < 3000, "encoded full series should stay compact");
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
            buf.writeVarInt(MarketPriceHistory.CAPACITY + 1);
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
                List.of(new MarketGraphCatalogPacket.ItemSummary("wood", "minecraft:oak_log", "Oak Log", 0.25f, 0.28f))));

        cache.applySeries(new MarketGraphSeriesPacket(
                POS, "wood", 2000L, false, 0.25f, 0.28f,
                new long[] { 1000L, 2000L }, new float[] { 0.24f, 0.25f },
                new long[] { 1000L, 2000L }, new float[] { 0.26f, 0.28f }));

        // Append duplicate tick (ignored) and new tick (appended)
        cache.applySeries(new MarketGraphSeriesPacket(
                POS, "wood", 3000L, true, 0.30f, 0.32f,
                new long[] { 2000L, 3000L }, new float[] { 0.99f, 0.30f },
                new long[] { 3000L }, new float[] { 0.32f }));

        ClientMarketGraphCache.SeriesData series = cache.getSeries("wood");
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
}
