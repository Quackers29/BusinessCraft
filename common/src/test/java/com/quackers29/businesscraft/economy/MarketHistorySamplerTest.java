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

        float[] woodGlobal = { 0.25f };
        float[] woodTown = { 0.30f };

        MarketHistorySampler.GlobalPriceSource global = id -> id.equals("wood") ? woodGlobal[0] : 2.0f;
        MarketHistorySampler.TownPriceSource town = (tid, id) -> id.equals("wood") ? woodTown[0] : 2.2f;

        // First call records initial sample at tick 500
        assertEquals(1, sampler.tick(500L, items, towns, global, town));
        assertEquals(1, history.getGlobalSeries("wood").size());
        assertEquals(500L, history.getLastSampleTick());

        // Ticks before 1500 record nothing
        woodGlobal[0] = 0.50f;
        assertEquals(0, sampler.tick(501L, items, towns, global, town));
        assertEquals(0, sampler.tick(1499L, items, towns, global, town));
        assertEquals(1, history.getGlobalSeries("wood").size());

        // Tick 1500 crosses one interval -> records exactly once
        assertEquals(1, sampler.tick(1500L, items, towns, global, town));
        assertEquals(2, history.getGlobalSeries("wood").size());
        assertEquals(1500L, history.getGlobalSeries("wood").latest().tick());
        assertEquals(0.50f, history.getGlobalSeries("wood").latest().price(), 1e-6f);
        assertEquals(0.30f, history.getTownSeries(townA, "wood").latest().price(), 1e-6f);
        assertEquals(2.0f, history.getGlobalSeries("iron").latest().price(), 1e-6f);
        assertEquals(2.2f, history.getTownSeries(townA, "iron").latest().price(), 1e-6f);

        // Second call at same tick records nothing
        assertEquals(0, sampler.tick(1500L, items, towns, global, town));
    }

    @Test
    void catchUpIsBoundedWhenTicksJumpFarAhead() {
        MarketPriceHistory history = new MarketPriceHistory(32);
        MarketHistorySampler sampler = new MarketHistorySampler(history, 1000L, 4);
        UUID townA = UUID.randomUUID();

        assertEquals(1, sampler.tick(0L, List.of("wood"), List.of(townA), id -> 1.0f, (t, id) -> 1.1f));

        // Jump ahead by 50 intervals -> bounded to MAX_CATCHUP_SAMPLES (4)
        int recorded = sampler.tick(50_000L, List.of("wood"), List.of(townA), id -> 1.5f, (t, id) -> 1.6f);
        assertEquals(4, recorded);
        assertEquals(5, history.getGlobalSeries("wood").size());
        assertArrayEquals(new long[] { 0L, 47_000L, 48_000L, 49_000L, 50_000L },
                history.getGlobalSeries("wood").copyTicks());
        assertEquals(50_000L, history.getLastSampleTick());

        // Next tick just after jump does not re-trigger
        assertEquals(0, sampler.tick(50_500L, List.of("wood"), List.of(townA), id -> 1.5f, (t, id) -> 1.6f));
    }

    @Test
    void skipsItemsAndTownsWithNoPrice() {
        MarketPriceHistory history = new MarketPriceHistory(8);
        MarketHistorySampler sampler = new MarketHistorySampler(history, 1000L, 4);
        UUID townA = UUID.randomUUID();
        UUID townB = UUID.randomUUID();

        Map<String, Float> globalPrices = Map.of("wood", 0.25f, "zero", 0.0f, "neg", -2.0f);
        sampler.tick(
                1000L,
                List.of("wood", "unpriced", "zero", "neg"),
                List.of(townA, townB),
                id -> globalPrices.getOrDefault(id, Float.NaN),
                (tid, id) -> (tid.equals(townA) && id.equals("wood")) ? 0.30f : Float.NaN);

        assertNotNull(history.getGlobalSeries("wood"));
        assertNull(history.getGlobalSeries("unpriced"));
        assertNull(history.getGlobalSeries("zero"));
        assertNull(history.getGlobalSeries("neg"));

        assertNotNull(history.getTownSeries(townA, "wood"));
        assertNull(history.getTownSeries(townB, "wood"));
        assertEquals(1, history.townCount());
    }

    @Test
    void handlesBackwardTickGracefully() {
        MarketPriceHistory history = new MarketPriceHistory(8);
        MarketHistorySampler sampler = new MarketHistorySampler(history, 1000L, 4);

        assertEquals(1, sampler.tick(5000L, List.of("wood"), List.of(), id -> 1.0f, null));
        assertEquals(0, sampler.tick(2000L, List.of("wood"), List.of(), id -> 1.0f, null));
        assertEquals(2000L, history.getLastSampleTick());
        assertEquals(1, sampler.tick(3000L, List.of("wood"), List.of(), id -> 1.2f, null));
        assertEquals(2, history.getGlobalSeries("wood").size());
    }
}
