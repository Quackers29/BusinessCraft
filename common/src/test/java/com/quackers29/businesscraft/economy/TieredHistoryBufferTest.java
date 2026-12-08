package com.quackers29.businesscraft.economy;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TieredHistoryBufferTest {
    private static final long MINUTE = HistoryTime.TICKS_PER_MINUTE;
    private static final long HOUR = HistoryTime.TICKS_PER_HOUR;
    private static final long DAY = HistoryTime.TICKS_PER_DAY;

    @Test
    void realTimeConstants() {
        assertEquals(20L, HistoryTime.TICKS_PER_SECOND);
        assertEquals(1_200L, MINUTE);
        assertEquals(72_000L, HOUR);
        assertEquals(1_728_000L, DAY);
        assertEquals(438, TieredHistoryBuffer.MAX_POINTS);
    }

    @Test
    void hourlyAndDailyTiersKeepTheLastValueOfEachBucket() {
        TieredHistoryBuffer buffer = new TieredHistoryBuffer(true);
        // Four samples in hour 0, two in hour 1
        buffer.record(0L, 1f);
        buffer.record(15 * MINUTE, 2f);
        buffer.record(30 * MINUTE, 3f);
        buffer.record(45 * MINUTE, 4f);
        buffer.record(HOUR, 5f);
        buffer.record(HOUR + 30 * MINUTE, 6f);

        assertEquals(6, buffer.fineTier().size());
        assertArrayEquals(new long[] { 45 * MINUTE, HOUR + 30 * MINUTE }, buffer.hourlyTier().copyTicks());
        assertArrayEquals(new float[] { 4f, 6f }, buffer.hourlyTier().copyPrices());
        assertEquals(1, buffer.dailyTier().size());
        assertEquals(6f, buffer.dailyTier().latest().price());
    }

    @Test
    void ignoresOlderTicksAndInvalidValues() {
        TieredHistoryBuffer counts = new TieredHistoryBuffer(true);
        assertTrue(counts.record(100L, 0f), "counts keep zero");
        assertFalse(counts.record(100L, 1f), "same tick");
        assertFalse(counts.record(50L, 1f), "older tick");
        assertFalse(counts.record(200L, -1f));
        assertFalse(counts.record(200L, Float.NaN));

        TieredHistoryBuffer prices = new TieredHistoryBuffer(false);
        assertFalse(prices.record(100L, 0f), "prices drop zero");
        assertTrue(prices.record(100L, 0.5f));
    }

    @Test
    void keepsMoreThanThirtyDaysWithinMaxPoints() {
        TieredHistoryBuffer buffer = new TieredHistoryBuffer(true);
        long end = 40 * DAY;
        for (long tick = 0; tick <= end; tick += MINUTE) {
            buffer.record(tick, tick / (float) DAY);
        }
        assertEquals(TieredHistoryBuffer.FINE_SLOTS, buffer.fineTier().size());
        assertEquals(TieredHistoryBuffer.HOURLY_SLOTS, buffer.hourlyTier().size());
        assertEquals(41, buffer.dailyTier().size());

        TieredHistoryBuffer.Series all = buffer.samples();
        assertTrue(all.size() <= TieredHistoryBuffer.MAX_POINTS);
        assertEquals(0L, all.ticks()[0] / DAY, "oldest point is from day 0");
        assertEquals(end, all.ticks()[all.size() - 1]);
        for (int i = 1; i < all.size(); i++) {
            assertTrue(all.ticks()[i] > all.ticks()[i - 1], "strictly rising, no overlap at " + i);
        }
    }

    @Test
    void stitchesDailyThenHourlyThenFineInsideTheWindow() {
        TieredHistoryBuffer buffer = new TieredHistoryBuffer(true);
        long end = 20 * DAY;
        for (long tick = 0; tick <= end; tick += MINUTE) {
            buffer.record(tick, 1f);
        }
        long fineStart = buffer.fineTier().oldest().tick();
        long hourlyStart = buffer.hourlyTier().oldest().tick();

        TieredHistoryBuffer.Series lastHour = buffer.samplesSince(end - HOUR);
        assertEquals(61, lastHour.size(), "the last hour comes from the fine tier");

        TieredHistoryBuffer.Series week = buffer.samplesSince(end - 7 * DAY);
        assertTrue(week.ticks()[0] >= end - 7 * DAY);
        int hourlyPoints = 0;
        for (long tick : week.ticks()) {
            if (tick < fineStart) {
                hourlyPoints++;
                assertTrue(tick >= hourlyStart);
            }
        }
        assertTrue(hourlyPoints > 100, "older part of the week is hourly: " + hourlyPoints);

        TieredHistoryBuffer.Series month = buffer.samplesSince(end - 30 * DAY);
        assertTrue(month.ticks()[0] < hourlyStart, "beyond seven days comes from the daily tier");
    }

    @Test
    void restoreRoundTripsEveryTier() {
        TieredHistoryBuffer buffer = new TieredHistoryBuffer(true);
        for (long tick = 0; tick <= 3 * DAY; tick += 10 * MINUTE) {
            buffer.record(tick, (tick % 7) * 1f);
        }
        TieredHistoryBuffer copy = new TieredHistoryBuffer(true);
        copy.restore(TieredHistoryBuffer.tierSeries(buffer.fineTier()),
                TieredHistoryBuffer.tierSeries(buffer.hourlyTier()),
                TieredHistoryBuffer.tierSeries(buffer.dailyTier()));
        assertArrayEquals(buffer.samples().ticks(), copy.samples().ticks());
        assertArrayEquals(buffer.samples().values(), copy.samples().values());
    }
}
