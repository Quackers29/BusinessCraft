package com.quackers29.businesscraft.data.codec;

import com.quackers29.businesscraft.economy.GlobalMarket;
import com.quackers29.businesscraft.economy.GraphHistory;
import com.quackers29.businesscraft.economy.HistoryTime;
import com.quackers29.businesscraft.economy.TieredHistoryBuffer;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MarketCodecHistoryTest {
    private static final UUID TOWN_A = UUID.fromString("11111111-2222-3333-4444-555555555555");
    private static final UUID TOWN_B = UUID.fromString("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee");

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
    void roundTripsMarketStateAndEveryTierForStatsStockAndPrices() {
        GraphHistory source = GraphHistory.createForTest();
        // Three days at ten-minute steps fills fine, hourly and daily tiers
        for (long tick = 0; tick <= 3 * HistoryTime.TICKS_PER_DAY; tick += 10 * HistoryTime.TICKS_PER_MINUTE) {
            float wave = (tick % 13) / 13f;
            source.recordTown(TOWN_A, "stat:money", tick, tick % 2 == 0 ? 0f : 125f);
            source.recordTown(TOWN_A, "stock:wood", tick, 40f * wave);
            source.recordTown(TOWN_A, "price:wood", tick, 0.0625f + wave);
            source.recordGlobal("price:wood", tick, 0.05f + wave);
        }
        source.recordTown(TOWN_B, "stat:population", 1000L, 12f);
        source.setLastSampleTick(3 * HistoryTime.TICKS_PER_DAY);
        market.restore(Map.of("wood", 0.05f), Map.of(), Map.of("wood", 0.12), 2000L);

        CompoundTag tag = new CompoundTag();
        MarketCodec.write(market, source, tag);

        market.reset();
        GraphHistory restored = GraphHistory.createForTest();
        restored.recordTown(TOWN_B, "stat:stale", 999L, 99f);
        MarketCodec.read(market, restored, tag);

        assertEquals(0.05f, market.getBasePrice("wood"), 1e-6f);
        assertEquals(0.12, market.getPlayerOffset("wood"), 1e-9);
        assertEquals(2000L, market.getDecayedAt());

        assertEquals(source.getLastSampleTick(), restored.getLastSampleTick());
        assertNull(restored.townSeries(TOWN_B, "stat:stale"), "existing state is cleared on load");
        for (String id : new String[] { "stat:money", "stock:wood", "price:wood" }) {
            assertSameTiers(source.townSeries(TOWN_A, id), restored.townSeries(TOWN_A, id));
        }
        assertSameTiers(source.globalSeries("price:wood"), restored.globalSeries("price:wood"));
        assertSameTiers(source.townSeries(TOWN_B, "stat:population"), restored.townSeries(TOWN_B, "stat:population"));
        assertTrue(restored.townSeries(TOWN_A, "stat:money").allowZero());
        assertEquals(false, restored.townSeries(TOWN_A, "price:wood").allowZero());
    }

    private static void assertSameTiers(TieredHistoryBuffer expected, TieredHistoryBuffer actual) {
        assertArrayEquals(expected.fineTier().copyTicks(), actual.fineTier().copyTicks());
        assertArrayEquals(expected.fineTier().copyPrices(), actual.fineTier().copyPrices(), 0f);
        assertArrayEquals(expected.hourlyTier().copyTicks(), actual.hourlyTier().copyTicks());
        assertArrayEquals(expected.hourlyTier().copyPrices(), actual.hourlyTier().copyPrices(), 0f);
        assertArrayEquals(expected.dailyTier().copyTicks(), actual.dailyTier().copyTicks());
        assertArrayEquals(expected.dailyTier().copyPrices(), actual.dailyTier().copyPrices(), 0f);
    }

    @Test
    void absentHistoryRestoresEmpty() {
        GraphHistory history = GraphHistory.createForTest();
        history.recordTown(UUID.randomUUID(), "stat:population", 1000L, 1f);
        history.setLastSampleTick(1000L);

        CompoundTag tag = new CompoundTag();
        CompoundTag prices = new CompoundTag();
        prices.putFloat("wood", 2.0f);
        tag.put("prices", prices);

        assertDoesNotThrow(() -> MarketCodec.read(market, history, tag));
        assertEquals(2.0f, market.getPrice("wood"), 1e-6f);
        assertEquals(GraphHistory.NO_SAMPLE_TICK, history.getLastSampleTick());
        assertTrue(history.getTownSeries().isEmpty());
    }

    @Test
    void malformedTownUuidIsSkipped() {
        GraphHistory source = GraphHistory.createForTest();
        source.recordTown(TOWN_A, "stat:population", 1000L, 5f);
        CompoundTag tag = new CompoundTag();
        MarketCodec.writeHistory(source, tag);
        CompoundTag towns = tag.getCompound("graphHistory").getCompound("towns");
        towns.put("not-a-uuid", towns.getCompound(TOWN_A.toString()));
        towns.remove(TOWN_A.toString());

        GraphHistory restored = GraphHistory.createForTest();
        assertDoesNotThrow(() -> MarketCodec.readHistory(restored, tag));
        assertTrue(restored.getTownSeries().isEmpty());
    }
}
