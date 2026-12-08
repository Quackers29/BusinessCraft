package com.quackers29.businesscraft.ui.screens.town;

import com.quackers29.businesscraft.ui.screens.town.MarketGraphMath.ClippedSeries;
import com.quackers29.businesscraft.ui.screens.town.MarketGraphMath.HoverPoint;
import com.quackers29.businesscraft.economy.HistoryTime;
import com.quackers29.businesscraft.ui.screens.town.MarketGraphMath.TimeRange;
import com.quackers29.businesscraft.ui.screens.town.MarketGraphMath.XAxis;
import com.quackers29.businesscraft.ui.screens.town.MarketGraphMath.YAxis;
import java.util.List;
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
        long h = HistoryTime.TICKS_PER_HOUR;
        long d = HistoryTime.TICKS_PER_DAY;
        long now = 40 * d;
        long[] ticks = { 0L, now - 10 * d, now - 3 * d, now - 12 * h, now - 3 * h, now - 30 * 1_200L, now };
        float[] prices = { 1.0f, 1.1f, 1.2f, 1.3f, 1.4f, 1.5f, 1.6f };

        assertEquals(2, MarketGraphMath.clipWindow(ticks, prices, now, TimeRange.HOUR_1).size());
        assertEquals(3, MarketGraphMath.clipWindow(ticks, prices, now, TimeRange.HOUR_6).size());
        assertEquals(4, MarketGraphMath.clipWindow(ticks, prices, now, TimeRange.DAY_1).size());
        assertEquals(5, MarketGraphMath.clipWindow(ticks, prices, now, TimeRange.DAY_7).size());
        assertEquals(6, MarketGraphMath.clipWindow(ticks, prices, now, TimeRange.DAY_30).size());
        assertEquals(7, MarketGraphMath.clipWindow(ticks, prices, now, TimeRange.ALL).size());
        assertEquals(List.of("1h", "6h", "1d", "7d", "30d", "All"),
                java.util.Arrays.stream(TimeRange.values()).map(TimeRange::label).toList());
    }

    @Test
    void xAxisLabelsUseRealMinutesHoursAndDays() {
        long m = HistoryTime.TICKS_PER_MINUTE;
        long h = HistoryTime.TICKS_PER_HOUR;
        long d = HistoryTime.TICKS_PER_DAY;
        long now = 100 * d;
        assertEquals("now", MarketGraphMath.formatRelativeTime(now, now));
        assertEquals("now", MarketGraphMath.formatRelativeTime(now - 20 * 20L, now));
        assertEquals("-15m", MarketGraphMath.formatRelativeTime(now - 15 * m, now));
        assertEquals("-3h", MarketGraphMath.formatRelativeTime(now - 3 * h, now));
        assertEquals("-1d", MarketGraphMath.formatRelativeTime(now - 23 * h - 50 * m, now));
        assertEquals("-2d", MarketGraphMath.formatRelativeTime(now - 2 * d, now));
        assertEquals("-2.5d", MarketGraphMath.formatRelativeTime(now - 2 * d - 12 * h, now));
        assertEquals("-30d", MarketGraphMath.formatRelativeTime(now - 30 * d, now));

        XAxis axis = MarketGraphMath.computeXAxis(now - 6 * h, now, now, 4);
        assertEquals(4, axis.ticks().length);
        assertEquals("-6h", axis.labels()[0]);
        assertEquals("now", axis.labels()[3]);
    }

    @Test
    void valuesFormatWithTheirUnits() {
        assertEquals("62%", MarketGraphMath.formatWithUnit(62f, true, "%"));
        assertEquals("14m", MarketGraphMath.formatWithUnit(14f, true, "m"));
        assertEquals("40 WU", MarketGraphMath.formatWithUnit(40f, true, "WU"));
        assertEquals("120", MarketGraphMath.formatWithUnit(120f, true, ""));
        assertEquals("0", MarketGraphMath.formatWithUnit(0f, true, ""));
        assertEquals("-", MarketGraphMath.formatWithUnit(0f, false, "Emerald"));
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
