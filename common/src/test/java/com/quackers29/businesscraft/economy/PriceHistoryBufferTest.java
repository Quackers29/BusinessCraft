package com.quackers29.businesscraft.economy;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PriceHistoryBufferTest {

    @Test
    void rejectsNonPositiveCapacity() {
        assertThrows(IllegalArgumentException.class, () -> new PriceHistoryBuffer(0));
        assertThrows(IllegalArgumentException.class, () -> new PriceHistoryBuffer(-5));
    }

    @Test
    void emptyBufferBehaviour() {
        PriceHistoryBuffer buf = new PriceHistoryBuffer(8);
        assertEquals(8, buf.capacity());
        assertEquals(0, buf.size());
        assertTrue(buf.isEmpty());
        assertNull(buf.latest());
        assertNull(buf.oldest());
        assertTrue(buf.samples().isEmpty());
        assertTrue(buf.samples(4).isEmpty());
        assertTrue(buf.samplesSince(0L).isEmpty());
        assertNull(buf.minMax(4));
        assertNull(buf.minMaxSince(0L));
        assertArrayEquals(new long[0], buf.copyTicks());
        assertArrayEquals(new float[0], buf.copyPrices());
    }

    @Test
    void partialFillMaintainsOldestToNewestOrder() {
        PriceHistoryBuffer buf = new PriceHistoryBuffer(5);
        assertTrue(buf.record(1000L, 1.5f));
        assertTrue(buf.record(2000L, 2.0f));
        assertTrue(buf.record(3000L, 1.25f));

        assertEquals(3, buf.size());
        assertFalse(buf.isEmpty());
        assertEquals(new PriceHistoryBuffer.Sample(1000L, 1.5f), buf.oldest());
        assertEquals(new PriceHistoryBuffer.Sample(3000L, 1.25f), buf.latest());
        assertEquals(List.of(
                new PriceHistoryBuffer.Sample(1000L, 1.5f),
                new PriceHistoryBuffer.Sample(2000L, 2.0f),
                new PriceHistoryBuffer.Sample(3000L, 1.25f)), buf.samples());
    }

    @Test
    void fillPastCapacityDropsOldestAndStaysBounded() {
        PriceHistoryBuffer buf = new PriceHistoryBuffer(4);
        for (int i = 1; i <= 10; i++) {
            assertTrue(buf.record(i * 1000L, i * 0.5f));
            assertTrue(buf.size() <= 4);
        }

        assertEquals(4, buf.size());
        assertEquals(new PriceHistoryBuffer.Sample(7000L, 3.5f), buf.oldest());
        assertEquals(new PriceHistoryBuffer.Sample(10000L, 5.0f), buf.latest());
        assertEquals(List.of(
                new PriceHistoryBuffer.Sample(7000L, 3.5f),
                new PriceHistoryBuffer.Sample(8000L, 4.0f),
                new PriceHistoryBuffer.Sample(9000L, 4.5f),
                new PriceHistoryBuffer.Sample(10000L, 5.0f)), buf.samples());
        assertArrayEquals(new long[] { 7000L, 8000L, 9000L, 10000L }, buf.copyTicks());
        assertArrayEquals(new float[] { 3.5f, 4.0f, 4.5f, 5.0f }, buf.copyPrices(), 1e-6f);
    }

    @Test
    void windowExtractionByCountAndByTick() {
        PriceHistoryBuffer buf = new PriceHistoryBuffer(5);
        for (int i = 0; i < 7; i++) {
            buf.record(i * 1000L, 1.0f + i);
        }
        // Buffer contains ticks 2000, 3000, 4000, 5000, 6000 -> prices 3, 4, 5, 6, 7
        assertEquals(List.of(), buf.samples(0));
        assertEquals(List.of(new PriceHistoryBuffer.Sample(6000L, 7.0f)), buf.samples(1));
        assertEquals(List.of(
                new PriceHistoryBuffer.Sample(5000L, 6.0f),
                new PriceHistoryBuffer.Sample(6000L, 7.0f)), buf.samples(2));
        assertEquals(5, buf.samples(99).size());

        assertEquals(List.of(
                new PriceHistoryBuffer.Sample(4000L, 5.0f),
                new PriceHistoryBuffer.Sample(5000L, 6.0f),
                new PriceHistoryBuffer.Sample(6000L, 7.0f)), buf.samplesSince(4000L));
        assertEquals(List.of(), buf.samplesSince(9000L));
    }

    @Test
    void minMaxOverWindowAndFlatSeries() {
        PriceHistoryBuffer buf = new PriceHistoryBuffer(6);
        buf.record(1000L, 10.0f);
        buf.record(2000L, 2.0f);
        buf.record(3000L, 5.0f);
        buf.record(4000L, 3.0f);

        assertEquals(new PriceHistoryBuffer.RangeStats(2.0f, 10.0f), buf.minMax(10));
        assertEquals(new PriceHistoryBuffer.RangeStats(3.0f, 5.0f), buf.minMax(2));
        assertEquals(new PriceHistoryBuffer.RangeStats(2.0f, 5.0f), buf.minMaxSince(2000L));
        assertNull(buf.minMax(0));
        assertNull(buf.minMaxSince(5000L));

        PriceHistoryBuffer flat = new PriceHistoryBuffer(4);
        flat.record(1000L, 0.25f);
        flat.record(2000L, 0.25f);
        assertEquals(new PriceHistoryBuffer.RangeStats(0.25f, 0.25f), flat.minMax(4));
    }

    @Test
    void rejectsInvalidPricesWithoutCorruptingBuffer() {
        PriceHistoryBuffer buf = new PriceHistoryBuffer(3);
        assertFalse(buf.record(1000L, 0.0f));
        assertFalse(buf.record(1000L, -1.0f));
        assertFalse(buf.record(1000L, Float.NaN));
        assertFalse(buf.record(1000L, Float.POSITIVE_INFINITY));
        assertTrue(buf.isEmpty());

        assertTrue(buf.record(2000L, 0.05f));
        assertEquals(1, buf.size());
        assertEquals(0.05f, buf.latest().price(), 1e-6f);
    }

    @Test
    void restoreKeepsNewestUpToCapacity() {
        PriceHistoryBuffer buf = new PriceHistoryBuffer(3);
        buf.record(999L, 99.0f);

        buf.restore(
                new long[] { 1000L, 2000L, 3000L, 4000L, 5000L },
                new float[] { 1f, 2f, 3f, 4f, 5f });

        assertEquals(3, buf.size());
        assertArrayEquals(new long[] { 3000L, 4000L, 5000L }, buf.copyTicks());
        assertArrayEquals(new float[] { 3f, 4f, 5f }, buf.copyPrices(), 1e-6f);
    }
}
