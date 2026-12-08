package com.quackers29.businesscraft.data.codec;

import com.quackers29.businesscraft.economy.GlobalMarket;
import com.quackers29.businesscraft.economy.MarketPriceHistory;
import com.quackers29.businesscraft.economy.PriceSample;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class MarketCodecHistoryTest {

    private GlobalMarket market;

    @BeforeEach
    void setUp() {
        market = GlobalMarket.get();
        market.reset();
    }

    @AfterEach
    void tearDown() {
        market.reset();
    }

    @Test
    void roundTripsGlobalMarketHistoryAndTownSeriesWithoutKeyCollision() {
        MarketPriceHistory source = new MarketPriceHistory(16);
        UUID townA = UUID.fromString("11111111-2222-3333-4444-555555555555");
        UUID townB = UUID.fromString("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee");

        source.recordTown(townA, "wood", 1000L, 0.0625f);
        source.recordTown(townA, "wood", 2000L, 0.075f);
        source.recordTown(townB, "iron", 2000L, 1200.0f);
        source.setLastSampleTick(2000L);

        List<PriceSample> globalSamples = List.of(
                new PriceSample(1000L, Map.of("wood", 0.05f)),
                new PriceSample(2000L, Map.of("wood", 0.0001f, "iron", 1234.567f)));
        market.restore(Map.of("wood", 0.05f), Map.of(), Map.of("wood", 0.12), 2000L, globalSamples);

        CompoundTag tag = new CompoundTag();
        MarketCodec.write(market, source, tag);

        market.reset();
        MarketPriceHistory restored = new MarketPriceHistory(16);
        restored.recordTown(townB, "stale_world_item", 999L, 99.0f);

        MarketCodec.read(market, restored, tag);

        // Global market state + global history preserved intact
        assertEquals(0.05f, market.getBasePrice("wood"), 1e-6f);
        assertEquals(0.12, market.getPlayerOffset("wood"), 1e-9);
        assertEquals(2000L, market.getDecayedAt());
        assertEquals(globalSamples, market.getHistory());
        GlobalMarket.SeriesSnapshot woodGlobal = market.historyOf("wood");
        assertArrayEquals(new long[] { 1000L, 2000L }, woodGlobal.ticks());
        assertArrayEquals(new float[] { 0.05f, 0.0001f }, woodGlobal.prices(), 0.0f);

        // Per-town history preserved with exact float precision
        assertEquals(2000L, restored.getLastSampleTick());
        assertNull(restored.getTownSeries(townB, "stale_world_item"), "existing state must be cleared on load");
        assertArrayEquals(new long[] { 1000L, 2000L }, restored.getTownSeries(townA, "wood").copyTicks());
        assertArrayEquals(new float[] { 0.0625f, 0.075f }, restored.getTownSeries(townA, "wood").copyPrices(), 0.0f);
        assertArrayEquals(new float[] { 1200.0f }, restored.getTownSeries(townB, "iron").copyPrices(), 0.0f);
        assertNull(restored.getTownSeries(townB, "wood"));
    }

    @Test
    void absentTownHistoryFieldRestoresEmptyWithoutThrowing() {
        MarketPriceHistory history = new MarketPriceHistory(8);
        history.recordTown(UUID.randomUUID(), "wood", 1000L, 1.0f);
        history.setLastSampleTick(1000L);

        CompoundTag tagWithoutTownHistory = new CompoundTag();
        CompoundTag prices = new CompoundTag();
        prices.putFloat("wood", 2.0f);
        tagWithoutTownHistory.put("prices", prices);

        assertDoesNotThrow(() -> MarketCodec.read(market, history, tagWithoutTownHistory));
        assertEquals(2.0f, market.getPrice("wood"), 1e-6f);
        assertEquals(MarketPriceHistory.NO_SAMPLE_TICK, history.getLastSampleTick());
        assertTrue(history.getTownSeriesMap().isEmpty());
    }

    @Test
    void malformedTownUuidIsSkippedCleanly() {
        CompoundTag tag = new CompoundTag();
        CompoundTag historyTag = new CompoundTag();
        CompoundTag townsTag = new CompoundTag();
        CompoundTag badTown = new CompoundTag();
        CompoundTag series = new CompoundTag();
        series.putLongArray("t", new long[] { 1000L });
        series.putIntArray("p", new int[] { Float.floatToRawIntBits(1.0f) });
        badTown.put("wood", series);
        townsTag.put("not-a-uuid", badTown);
        historyTag.put("towns", townsTag);
        tag.put("townHistory", historyTag);

        MarketPriceHistory history = new MarketPriceHistory(8);
        assertDoesNotThrow(() -> MarketCodec.readHistory(history, tag));
        assertTrue(history.getTownSeriesMap().isEmpty());
    }

    @Test
    void roundTripsZeroValuedTownTreasuryHistory() {
        MarketPriceHistory source = new MarketPriceHistory(16);
        UUID townA = UUID.fromString("11111111-2222-3333-4444-555555555555");
        source.recordTownNonNegative(townA, "money", 1000L, 0.0f);
        source.recordTownNonNegative(townA, "money", 2000L, 125.0f);
        source.recordTownNonNegative(townA, "money", 3000L, 0.0f);
        source.setLastSampleTick(3000L);

        CompoundTag tag = new CompoundTag();
        MarketCodec.writeHistory(source, tag);

        MarketPriceHistory restored = new MarketPriceHistory(16);
        MarketCodec.readHistory(restored, tag);

        assertNotNull(restored.getTownSeries(townA, "money"));
        assertArrayEquals(new long[] { 1000L, 2000L, 3000L }, restored.getTownSeries(townA, "money").copyTicks());
        assertArrayEquals(new float[] { 0.0f, 125.0f, 0.0f }, restored.getTownSeries(townA, "money").copyPrices(), 0.0f);
    }
}
