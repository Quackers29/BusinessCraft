package com.quackers29.businesscraft.economy;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class MarketHistorySamplerTest {

    @Test
    void samplesExactlyOncePerInterval() {
        MarketPriceHistory history = new MarketPriceHistory(16);
        MarketHistorySampler sampler = new MarketHistorySampler(history, 1000L, 4);
        UUID townA = UUID.randomUUID();
        List<String> items = List.of("wood", "iron");
        List<UUID> towns = List.of(townA);

        float[] woodTown = { 0.30f };
        MarketHistorySampler.TownPriceSource town = (tid, id) -> id.equals("wood") ? woodTown[0] : 2.2f;

        // First call records initial sample at tick 500
        assertEquals(1, sampler.tick(500L, items, towns, town));
        assertEquals(1, history.getTownSeries(townA, "wood").size());
        assertEquals(500L, history.getLastSampleTick());

        // Ticks before 1500 record nothing
        woodTown[0] = 0.50f;
        assertEquals(0, sampler.tick(501L, items, towns, town));
        assertEquals(0, sampler.tick(1499L, items, towns, town));
        assertEquals(1, history.getTownSeries(townA, "wood").size());

        // Tick 1500 crosses one interval -> records exactly once
        assertEquals(1, sampler.tick(1500L, items, towns, town));
        assertEquals(2, history.getTownSeries(townA, "wood").size());
        assertEquals(1500L, history.getTownSeries(townA, "wood").latest().tick());
        assertEquals(0.50f, history.getTownSeries(townA, "wood").latest().price(), 1e-6f);
        assertEquals(2.2f, history.getTownSeries(townA, "iron").latest().price(), 1e-6f);

        // Second call at same tick records nothing
        assertEquals(0, sampler.tick(1500L, items, towns, town));
    }

    @Test
    void recordAtAlignsToGlobalSampleTicksAndDeduplicatesSameTick() {
        MarketPriceHistory history = new MarketPriceHistory(16);
        MarketHistorySampler sampler = new MarketHistorySampler(history, 1000L, 4);
        UUID townA = UUID.randomUUID();

        assertTrue(sampler.recordAt(1000L, List.of("wood"), List.of(townA), (t, id) -> 0.45f));
        assertFalse(sampler.recordAt(1000L, List.of("wood"), List.of(townA), (t, id) -> 0.99f));
        assertTrue(sampler.recordAt(2000L, List.of("wood"), List.of(townA), (t, id) -> 0.55f));

        assertArrayEquals(new long[] { 1000L, 2000L }, history.getTownSeries(townA, "wood").copyTicks());
        assertArrayEquals(new float[] { 0.45f, 0.55f }, history.getTownSeries(townA, "wood").copyPrices(), 1e-6f);
        assertEquals(2000L, history.getLastSampleTick());
    }

    @Test
    void catchUpIsBoundedWhenTicksJumpFarAhead() {
        MarketPriceHistory history = new MarketPriceHistory(32);
        MarketHistorySampler sampler = new MarketHistorySampler(history, 1000L, 4);
        UUID townA = UUID.randomUUID();

        assertEquals(1, sampler.tick(0L, List.of("wood"), List.of(townA), (t, id) -> 1.1f));

        // Jump ahead by 50 intervals -> bounded to MAX_CATCHUP_SAMPLES (4)
        int recorded = sampler.tick(50_000L, List.of("wood"), List.of(townA), (t, id) -> 1.6f);
        assertEquals(4, recorded);
        assertEquals(5, history.getTownSeries(townA, "wood").size());
        assertArrayEquals(new long[] { 0L, 47_000L, 48_000L, 49_000L, 50_000L },
                history.getTownSeries(townA, "wood").copyTicks());
        assertEquals(50_000L, history.getLastSampleTick());

        // Next tick just after jump does not re-trigger
        assertEquals(0, sampler.tick(50_500L, List.of("wood"), List.of(townA), (t, id) -> 1.6f));
    }

    @Test
    void skipsItemsAndTownsWithNoPrice() {
        MarketPriceHistory history = new MarketPriceHistory(8);
        MarketHistorySampler sampler = new MarketHistorySampler(history, 1000L, 4);
        UUID townA = UUID.randomUUID();
        UUID townB = UUID.randomUUID();

        Map<String, Float> townAPrices = Map.of("wood", 0.30f, "zero", 0.0f, "neg", -2.0f);
        sampler.tick(
                1000L,
                List.of("wood", "unpriced", "zero", "neg"),
                List.of(townA, townB),
                (tid, id) -> tid.equals(townA) ? townAPrices.getOrDefault(id, Float.NaN) : Float.NaN);

        assertNotNull(history.getTownSeries(townA, "wood"));
        assertNull(history.getTownSeries(townA, "unpriced"));
        assertNull(history.getTownSeries(townA, "zero"));
        assertNull(history.getTownSeries(townA, "neg"));
        assertNull(history.getTownSeries(townB, "wood"));
        assertEquals(1, history.townCount());
    }

    @Test
    void handlesBackwardTickGracefully() {
        MarketPriceHistory history = new MarketPriceHistory(8);
        MarketHistorySampler sampler = new MarketHistorySampler(history, 1000L, 4);
        UUID townA = UUID.randomUUID();

        assertEquals(1, sampler.tick(5000L, List.of("wood"), List.of(townA), (t, id) -> 1.0f));
        assertEquals(0, sampler.tick(2000L, List.of("wood"), List.of(townA), (t, id) -> 1.0f));
        assertEquals(2000L, history.getLastSampleTick());
        assertEquals(1, sampler.tick(3000L, List.of("wood"), List.of(townA), (t, id) -> 1.2f));
        assertEquals(2, history.getTownSeries(townA, "wood").size());
    }
}
