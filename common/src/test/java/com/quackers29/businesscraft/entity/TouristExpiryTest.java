package com.quackers29.businesscraft.entity;

import com.quackers29.businesscraft.menu.TouristScreenData;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Regression: touristExpiryMinutes = 0 deleted tourists on their first tick. */
class TouristExpiryTest {

    @Test
    void zeroOrNegativeMinutes_neverExpire() {
        for (double minutes : new double[] { 0.0, -5.0 }) {
            int ticks = TouristExpiry.initialTicks(minutes);
            assertEquals(TouristExpiry.NEVER, ticks);
            assertFalse(TouristExpiry.countsDown(true, minutes, ticks));
        }
    }

    @Test
    void switchingTheConfigToZero_stopsExistingCountdowns() {
        assertFalse(TouristExpiry.countsDown(true, 0.0, 1));
    }

    @Test
    void unlimitedTourist_staysUnlimitedWhenTheConfigChanges() {
        assertFalse(TouristExpiry.countsDown(true, 120.0, TouristExpiry.NEVER));
    }

    @Test
    void positiveMinutes_countDown() {
        assertEquals(2400, TouristExpiry.initialTicks(2.0));
        assertEquals(1, TouristExpiry.initialTicks(0.000001));
        assertTrue(TouristExpiry.countsDown(true, 2.0, 2400));
        assertFalse(TouristExpiry.countsDown(false, 2.0, 2400));
    }

    @Test
    void screenShowsNoTimeLimit() {
        assertEquals(TouristExpiry.NEVER, TouristScreenData.clampSeconds(TouristExpiry.NEVER));
        assertEquals(TouristExpiry.NEVER, TouristTimer.minusElapsed(TouristExpiry.NEVER, 0, 4000));
        String line = new TouristTimer.Clock().text(0, 0, TouristExpiry.NEVER, TouristExpiry.NEVER, true);
        assertTrue(line.endsWith("no time limit"), line);
        assertEquals("No limit", TouristTradeCatalog.formatRemaining(TouristExpiry.NEVER));
    }
}
