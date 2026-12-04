package com.quackers29.businesscraft.economy;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class MarketPriceHistoryTest {

    @Test
    void defaultConstantsMatchHourlySamplingForSevenDays() {
        assertEquals(1000L, MarketPriceHistory.SAMPLE_INTERVAL_TICKS);
        assertEquals(168, MarketPriceHistory.CAPACITY);
    }

    @Test
    void recordsGlobalAndPerTownSeriesIndependently() {
        MarketPriceHistory history = new MarketPriceHistory(4);
        UUID townA = UUID.randomUUID();
        UUID townB = UUID.randomUUID();

        assertTrue(history.recordGlobal("wood", 1000L, 0.25f));
        assertTrue(history.recordTown(townA, "wood", 1000L, 0.30f));
        assertTrue(history.recordTown(townB, "wood", 1000L, 0.20f));
        assertTrue(history.recordTown(townA, "iron", 1000L, 2.10f));

        assertEquals(0.25f, history.getGlobalSeries("wood").latest().price(), 1e-6f);
        assertEquals(0.30f, history.getTownSeries(townA, "wood").latest().price(), 1e-6f);
        assertEquals(0.20f, history.getTownSeries(townB, "wood").latest().price(), 1e-6f);
        assertEquals(2.10f, history.getTownSeries(townA, "iron").latest().price(), 1e-6f);
        assertNull(history.getTownSeries(townB, "iron"));
    }

    @Test
    void removeTownDropsOnlyThatTownSeries() {
        MarketPriceHistory history = new MarketPriceHistory(4);
        AtomicInteger dirty = new AtomicInteger();
        history.setDirtyCallback(dirty::incrementAndGet);

        UUID townA = UUID.randomUUID();
        UUID townB = UUID.randomUUID();
        history.recordGlobal("wood", 1000L, 1.0f);
        history.recordTown(townA, "wood", 1000L, 1.1f);
        history.recordTown(townB, "wood", 1000L, 0.9f);
        dirty.set(0);

        assertTrue(history.removeTown(townA));
        assertEquals(1, dirty.get());
        assertFalse(history.removeTown(townA));
        assertEquals(1, dirty.get());

        assertNull(history.getTownSeries(townA, "wood"));
        assertNotNull(history.getTownSeries(townB, "wood"));
        assertNotNull(history.getGlobalSeries("wood"));
        assertEquals(1, history.townCount());
    }

    @Test
    void pruneTownsBoundsTownSeriesToValidSet() {
        MarketPriceHistory history = new MarketPriceHistory(4);
        UUID keep = UUID.randomUUID();
        UUID gone1 = UUID.randomUUID();
        UUID gone2 = UUID.randomUUID();

        history.recordTown(keep, "food", 1000L, 0.2f);
        history.recordTown(gone1, "food", 1000L, 0.3f);
        history.recordTown(gone2, "food", 1000L, 0.4f);

        assertEquals(2, history.pruneTownsNotIn(Set.of(keep)));
        assertEquals(1, history.townCount());
        assertNotNull(history.getTownSeries(keep, "food"));
        assertNull(history.getTownSeries(gone1, "food"));
        assertNull(history.getTownSeries(gone2, "food"));
    }

    @Test
    void unloadClearsWithoutDirtyingAndDropsCallback() {
        MarketPriceHistory history = new MarketPriceHistory(4);
        AtomicInteger dirty = new AtomicInteger();
        history.setDirtyCallback(dirty::incrementAndGet);

        UUID town = UUID.randomUUID();
        history.recordGlobal("wood", 1000L, 1.0f);
        history.recordTown(town, "wood", 1000L, 1.2f);
        history.setLastSampleTick(1000L);
        dirty.set(0);

        history.unload();
        assertEquals(0, dirty.get());
        assertTrue(history.getGlobalSeriesMap().isEmpty());
        assertTrue(history.getTownSeriesMap().isEmpty());
        assertEquals(MarketPriceHistory.NO_SAMPLE_TICK, history.getLastSampleTick());

        // Subsequent writes must not invoke the detached callback
        history.recordGlobal("wood", 2000L, 1.5f);
        assertEquals(0, dirty.get());
    }

    @Test
    void restoreReplacesExistingDataWithoutMarkingDirty() {
        MarketPriceHistory history = new MarketPriceHistory(3);
        AtomicInteger dirty = new AtomicInteger();
        history.setDirtyCallback(dirty::incrementAndGet);

        history.recordGlobal("old_item", 500L, 9.0f);
        dirty.set(0);

        PriceHistoryBuffer buf = new PriceHistoryBuffer(3);
        buf.record(1000L, 0.5f);
        buf.record(2000L, 0.6f);
        UUID town = UUID.randomUUID();

        history.restore(2000L, Map.of("wood", buf), Map.of(town, Map.of("wood", buf)));

        assertEquals(0, dirty.get());
        assertEquals(2000L, history.getLastSampleTick());
        assertNull(history.getGlobalSeries("old_item"));
        assertEquals(2, history.getGlobalSeries("wood").size());
        assertEquals(2, history.getTownSeries(town, "wood").size());
    }
}
