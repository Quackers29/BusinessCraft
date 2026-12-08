package com.quackers29.businesscraft.ui.screens.town;

import com.quackers29.businesscraft.ui.screens.town.MarketGraphMath.ClippedSeries;
import com.quackers29.businesscraft.ui.screens.town.MarketGraphMath.HoverPoint;
import com.quackers29.businesscraft.ui.screens.town.MarketGraphMath.TimeRange;
import com.quackers29.businesscraft.ui.screens.town.MarketGraphMath.XAxis;
import com.quackers29.businesscraft.ui.screens.town.MarketGraphMath.YAxis;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MarketGraphMathTest {

    @Test
    void niceNumberProducesCleanStepsAcrossMagnitudes() {
        assertEquals(0.001, MarketGraphMath.niceNumber(0.0008), 1e-9);
        assertEquals(0.01, MarketGraphMath.niceNumber(0.009), 1e-9);
        assertEquals(0.025, MarketGraphMath.niceNumber(0.021), 1e-9);
        assertEquals(0.05, MarketGraphMath.niceNumber(0.04), 1e-9);
        assertEquals(0.25, MarketGraphMath.niceNumber(0.21), 1e-9);
        assertEquals(1.0, MarketGraphMath.niceNumber(0.8), 1e-9);
        assertEquals(5.0, MarketGraphMath.niceNumber(3.1), 1e-9);
        assertEquals(20.0, MarketGraphMath.niceNumber(13.0), 1e-9);
    }

    @Test
    void computeYAxisHandlesSmallPricesAndFlatLinesGracefully() {
        // Small prices around 0.05
        YAxis small = MarketGraphMath.computeYAxis(0.04f, 0.08f, 4);
        assertTrue(small.ticks().length >= 3 && small.ticks().length <= 7);
        assertTrue(small.min() <= 0.04f && small.min() >= 0.0f);
        assertTrue(small.max() >= 0.08f);
        for (String label : small.labels()) {
            assertFalse(label.isEmpty());
            assertTrue(label.contains("."), "small price labels should include decimals: " + label);
        }

        // Flat line at 1.0 -> padded symmetrically so min < 1.0 < max
        YAxis flat = MarketGraphMath.computeYAxis(1.0f, 1.0f, 4);
        assertTrue(flat.min() < 1.0f);
        assertTrue(flat.max() > 1.0f);
        assertTrue(flat.ticks().length >= 3);

        // Very small flat line near zero -> floor never negative
        YAxis tiny = MarketGraphMath.computeYAxis(0.0001f, 0.0001f, 4);
        assertTrue(tiny.min() >= 0.0f);
        assertTrue(tiny.max() > 0.0001f);
    }

    @Test
    void clipWindowRespectsSelectedTimeRange() {
        long[] ticks = { 0L, 24_000L, 48_000L, 72_000L, 96_000L, 120_000L };
        float[] prices = { 1.0f, 1.1f, 1.2f, 1.3f, 1.4f, 1.5f };

        ClippedSeries day1 = MarketGraphMath.clipWindow(ticks, prices, 120_000L, TimeRange.DAY_1);
        assertArrayEquals(new long[] { 96_000L, 120_000L }, day1.ticks());
        assertArrayEquals(new float[] { 1.4f, 1.5f }, day1.prices(), 1e-6f);

        ClippedSeries day3 = MarketGraphMath.clipWindow(ticks, prices, 120_000L, TimeRange.DAY_3);
        assertArrayEquals(new long[] { 48_000L, 72_000L, 96_000L, 120_000L }, day3.ticks());

        ClippedSeries all = MarketGraphMath.clipWindow(ticks, prices, 120_000L, TimeRange.ALL);
        assertEquals(6, all.size());
    }

    @Test
    void xAxisLabelsFormatDaysHoursAndNow() {
        assertEquals("now", MarketGraphMath.formatRelativeTime(100_000L, 100_000L));
        assertEquals("-6h", MarketGraphMath.formatRelativeTime(94_000L, 100_000L));
        assertEquals("-1d", MarketGraphMath.formatRelativeTime(76_000L, 100_000L));
        assertEquals("-2.5d", MarketGraphMath.formatRelativeTime(40_000L, 100_000L));
        assertEquals("-7d", MarketGraphMath.formatRelativeTime(0L, 168_000L));

        XAxis axis = MarketGraphMath.computeXAxis(0L, 168_000L, 168_000L, 4);
        assertEquals(4, axis.ticks().length);
        assertEquals("-7d", axis.labels()[0]);
        assertEquals("now", axis.labels()[3]);
    }

    @Test
    void findNearestIndexAndHoverAtSnapAccurately() {
        long[] ticks = { 1000L, 2000L, 3000L, 4000L };
        assertEquals(0, MarketGraphMath.findNearestIndex(ticks, 0L));
        assertEquals(0, MarketGraphMath.findNearestIndex(ticks, 1400L));
        assertEquals(1, MarketGraphMath.findNearestIndex(ticks, 1600L));
        assertEquals(2, MarketGraphMath.findNearestIndex(ticks, 3000L));
        assertEquals(3, MarketGraphMath.findNearestIndex(ticks, 9000L));
        assertEquals(-1, MarketGraphMath.findNearestIndex(new long[0], 1000L));

        ClippedSeries global = new ClippedSeries(ticks, new float[] { 1.0f, 1.2f, 1.4f, 1.6f });
        ClippedSeries town = new ClippedSeries(ticks, new float[] { 1.1f, 1.3f, 1.5f, 1.7f });

        // Plot from x=100..400 (width 300); tick 2000 is at x = 100 + 100 = 200
        HoverPoint pt = MarketGraphMath.hoverAt(205f, 100, 300, 1000L, 4000L, global, town);
        assertNotNull(pt);
        assertEquals(2000L, pt.tick());
        assertEquals(200, pt.guideX());
        assertEquals(1, pt.globalIndex());
        assertEquals(1.2f, pt.globalPrice(), 1e-6f);
        assertEquals(1.3f, pt.townPrice(), 1e-6f);

        assertNull(MarketGraphMath.hoverAt(200f, 100, 300, 1000L, 4000L,
                ClippedSeries.EMPTY, ClippedSeries.EMPTY));
    }

    @Test
    void percentChangeAndPriceFormattingHandleEdgeCases() {
        assertTrue(Float.isNaN(MarketGraphMath.percentChange(ClippedSeries.EMPTY)));
        assertTrue(Float.isNaN(MarketGraphMath.percentChange(
                new ClippedSeries(new long[] { 1000L }, new float[] { 1.0f }))));

        float up = MarketGraphMath.percentChange(
                new ClippedSeries(new long[] { 1000L, 2000L }, new float[] { 1.0f, 1.25f }));
        assertEquals(25.0f, up, 1e-5f);
        assertEquals("+25.0%", MarketGraphMath.formatPercentChange(up));
        assertEquals("-10.0%", MarketGraphMath.formatPercentChange(-10.0f));
        assertEquals("0.0%", MarketGraphMath.formatPercentChange(0.01f));
        assertEquals("-", MarketGraphMath.formatPercentChange(Float.NaN));

        assertEquals("0.0001", MarketGraphMath.formatPrice(0.0001f));
        assertEquals("0.05", MarketGraphMath.formatPrice(0.05f));
        assertEquals("1.25", MarketGraphMath.formatPrice(1.25f));
        assertEquals("2", MarketGraphMath.formatPrice(2.0f));
        assertEquals("12.5", MarketGraphMath.formatPrice(12.5f));
        assertEquals("140", MarketGraphMath.formatPrice(140.4f));
        assertEquals("-", MarketGraphMath.formatPrice(0.0f));
    }

    @Test
    void hoverAtAndPriceNearTickSupportExtraTownSeries() {
        ClippedSeries other = new ClippedSeries(
                new long[] { 1000L, 2500L, 4000L },
                new float[] { 0.8f, 1.1f, 1.4f });

        // Works even when global and current town series are empty
        HoverPoint pt = MarketGraphMath.hoverAt(250f, 100, 300, 1000L, 4000L,
                ClippedSeries.EMPTY, ClippedSeries.EMPTY, java.util.List.of(other));
        assertNotNull(pt);
        assertEquals(2500L, pt.tick());
        assertFalse(pt.hasGlobal());
        assertFalse(pt.hasTown());
        assertEquals(1.1f, MarketGraphMath.priceNearTick(other, pt.tick()), 1e-6f);
        assertTrue(Float.isNaN(MarketGraphMath.priceNearTick(ClippedSeries.EMPTY, pt.tick())));
    }

    @Test
    void clipWindowAndFormatValueSupportZeroForTreasurySeries() {
        long[] ticks = { 1000L, 2000L, 3000L };
        float[] balances = { 0.0f, 50.0f, 0.0f };

        ClippedSeries strict = MarketGraphMath.clipWindow(ticks, balances, 3000L, TimeRange.DAY_1);
        assertArrayEquals(new long[] { 2000L }, strict.ticks());

        ClippedSeries treasury = MarketGraphMath.clipWindow(ticks, balances, 3000L, TimeRange.DAY_1, true);
        assertArrayEquals(ticks, treasury.ticks());
        assertArrayEquals(balances, treasury.prices(), 0.0f);

        assertEquals("0", MarketGraphMath.formatValue(0.0f, true));
        assertEquals("-", MarketGraphMath.formatValue(0.0f, false));
        assertEquals("-", MarketGraphMath.formatValue(-5.0f, true));
    }
}
