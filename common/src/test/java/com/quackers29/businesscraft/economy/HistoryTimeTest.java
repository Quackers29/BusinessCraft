package com.quackers29.businesscraft.economy;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HistoryTimeTest {

    @AfterEach
    void reset() {
        HistoryTime.setClockScale(1L);
    }

    @Test
    void realWorldsUseGameTime() {
        assertEquals(1L, HistoryTime.clockScale());
        assertEquals(72_000L, HistoryTime.clock(72_000L));
    }

    @Test
    void scaledClockMakesAGraphHourShorter() {
        HistoryTime.setClockScale(20L);
        // 3 real minutes of game ticks are one graph hour
        assertEquals(HistoryTime.TICKS_PER_HOUR, HistoryTime.clock(3L * HistoryTime.TICKS_PER_MINUTE));
    }

    @Test
    void samplingFollowsTheScaledClock() {
        HistoryTime.setClockScale(20L);
        long interval = 60L * HistoryTime.TICKS_PER_SECOND;
        long first = HistoryTime.clock(1_000L);
        // 60 graph seconds pass in 3 real seconds (60 game ticks)
        assertFalse(GraphHistorySampler.isDue(first, HistoryTime.clock(1_059L), interval));
        assertTrue(GraphHistorySampler.isDue(first, HistoryTime.clock(1_060L), interval));
    }

    @Test
    void scaleNeverDropsBelowOne() {
        HistoryTime.setClockScale(0L);
        assertEquals(1L, HistoryTime.clockScale());
    }
}
