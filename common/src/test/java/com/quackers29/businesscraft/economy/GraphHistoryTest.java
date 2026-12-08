package com.quackers29.businesscraft.economy;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GraphHistoryTest {

    @Test
    void recordsTownAndGlobalSeriesIndependently() {
        GraphHistory history = GraphHistory.createForTest();
        UUID townA = UUID.randomUUID();
        UUID townB = UUID.randomUUID();

        assertTrue(history.recordTown(townA, "price:wood", 1000L, 0.30f));
        assertTrue(history.recordTown(townB, "price:wood", 1000L, 0.20f));
        assertTrue(history.recordTown(townA, "stat:population", 1000L, 0f));
        assertTrue(history.recordGlobal("price:wood", 1000L, 0.25f));

        assertEquals(0.30f, history.townSeries(townA, "price:wood").latest().price(), 1e-6f);
        assertEquals(0.20f, history.townSeries(townB, "price:wood").latest().price(), 1e-6f);
        assertEquals(0f, history.townSeries(townA, "stat:population").latest().price());
        assertEquals(0.25f, history.globalSeries("price:wood").latest().price(), 1e-6f);
        assertNull(history.townSeries(townB, "stat:population"));
    }

    @Test
    void pricesDropZeroButStatsAndStockKeepIt() {
        GraphHistory history = GraphHistory.createForTest();
        UUID town = UUID.randomUUID();
        assertFalse(history.recordTown(town, "price:wood", 1L, 0f));
        assertTrue(history.recordTown(town, "stock:wood", 1L, 0f));
        assertTrue(history.recordTown(town, "stat:money", 1L, 0f));
    }

    @Test
    void removeAndPruneTowns() {
        GraphHistory history = GraphHistory.createForTest();
        AtomicInteger dirty = new AtomicInteger();
        history.setDirtyCallback(dirty::incrementAndGet);
        UUID keep = UUID.randomUUID();
        UUID gone1 = UUID.randomUUID();
        UUID gone2 = UUID.randomUUID();
        history.recordTown(keep, "stat:population", 1L, 5f);
        history.recordTown(gone1, "stat:population", 1L, 5f);
        history.recordTown(gone2, "stat:population", 1L, 5f);

        assertTrue(history.removeTown(gone1));
        assertFalse(history.removeTown(gone1));
        assertEquals(1, dirty.get());
        assertEquals(1, history.pruneTownsNotIn(Set.of(keep)));
        assertEquals(1, history.townCount());
        assertNotNull(history.townSeries(keep, "stat:population"));
    }

    @Test
    void unloadClearsWithoutDirtyingAndDropsCallback() {
        GraphHistory history = GraphHistory.createForTest();
        AtomicInteger dirty = new AtomicInteger();
        history.setDirtyCallback(dirty::incrementAndGet);
        UUID town = UUID.randomUUID();
        history.recordTown(town, "stat:population", 1000L, 5f);
        history.setLastSampleTick(1000L);

        history.unload();
        assertEquals(0, dirty.get());
        assertTrue(history.getTownSeries().isEmpty());
        assertEquals(GraphHistory.NO_SAMPLE_TICK, history.getLastSampleTick());
        history.removeTown(town);
        history.markDirty();
        assertEquals(0, dirty.get(), "detached callback is never called");
    }

    @Test
    void restoreReplacesExistingDataWithoutMarkingDirty() {
        GraphHistory history = GraphHistory.createForTest();
        AtomicInteger dirty = new AtomicInteger();
        history.setDirtyCallback(dirty::incrementAndGet);
        UUID oldTown = UUID.randomUUID();
        history.recordTown(oldTown, "stat:population", 500L, 9f);

        TieredHistoryBuffer wood = GraphHistory.newSeries("price:wood");
        wood.record(1000L, 0.5f);
        wood.record(2000L, 0.6f);
        UUID town = UUID.randomUUID();
        history.restore(2000L, Map.of("price:wood", wood), Map.of(town, Map.of("price:wood", wood)));

        assertEquals(0, dirty.get());
        assertEquals(2000L, history.getLastSampleTick());
        assertNull(history.townSeries(oldTown, "stat:population"));
        assertEquals(2, history.townSeries(town, "price:wood").samples().size());
        assertEquals(2, history.globalSeries("price:wood").samples().size());
    }
}
