package com.quackers29.businesscraft.ui.screens.town;

import com.quackers29.businesscraft.economy.HistoryTime;

import java.util.List;
import java.util.Locale;

/**
 * Pure, loader-neutral math helpers for the Market Graph screen:
 * time-window clipping, nice-number Y-axis tick generation, relative X-axis labels,
 * coordinate projection, nearest-sample hover lookup, and price/change formatting.
 */
public final class MarketGraphMath {

    /** Selectable client-side history windows. */
    public enum TimeRange {
        HOUR_1("1h", HistoryTime.TICKS_PER_HOUR),
        HOUR_6("6h", HistoryTime.TICKS_PER_HOUR * 6L),
        DAY_1("1d", HistoryTime.TICKS_PER_DAY),
        DAY_7("7d", HistoryTime.TICKS_PER_DAY * 7L),
        DAY_30("30d", HistoryTime.TICKS_PER_DAY * 30L),
        ALL("All", Long.MAX_VALUE);

        private final String label;
        private final long windowTicks;

        TimeRange(String label, long windowTicks) {
            this.label = label;
            this.windowTicks = windowTicks;
        }

        public String label() {
            return label;
        }

        public long windowTicks() {
            return windowTicks;
        }
    }

    /** A clipped time series slice, oldest to newest. */
    public record ClippedSeries(long[] ticks, float[] prices) {
        public static final ClippedSeries EMPTY = new ClippedSeries(new long[0], new float[0]);

        public boolean isEmpty() {
            return ticks.length == 0;
        }

        public int size() {
            return ticks.length;
        }
    }

    /** Computed Y-axis range and nice tick values + formatted labels (bottom to top). */
    public record YAxis(float min, float max, float[] ticks, String[] labels) {
    }

    /** Computed X-axis range and evenly distributed ticks + relative time labels (left to right). */
    public record XAxis(long minTick, long maxTick, long[] ticks, String[] labels) {
    }

    /** Result of hovering inside the plot area. */
    public record HoverPoint(
            long tick,
            int guideX,
            int globalIndex,
            float globalPrice,
            int townIndex,
            float townPrice) {
        public boolean hasGlobal() {
            return globalIndex >= 0 && Float.isFinite(globalPrice);
        }

        public boolean hasTown() {
            return townIndex >= 0 && Float.isFinite(townPrice);
        }
    }

    private static final double[] NICE_STEPS = { 1.0, 2.0, 2.5, 5.0, 10.0 };

    private MarketGraphMath() {
    }

    /**
     * Clips an oldest-to-newest series to the window ending at {@code latestTick}.
     * Non-finite or non-positive samples are filtered out.
     */
    public static ClippedSeries clipWindow(long[] ticks, float[] prices, long latestTick, TimeRange range) {
        return clipWindow(ticks, prices, latestTick, range, false);
    }

    /**
     * Clips an oldest-to-newest series to the window ending at {@code latestTick}.
     * When {@code allowZero} is true, zero-valued samples (e.g. an empty town treasury) are kept.
     */
    public static ClippedSeries clipWindow(long[] ticks, float[] prices, long latestTick,
            TimeRange range, boolean allowZero) {
        if (ticks == null || prices == null) {
            return ClippedSeries.EMPTY;
        }
        int len = Math.min(ticks.length, prices.length);
        if (len == 0) {
            return ClippedSeries.EMPTY;
        }
        long minTick = (range == null || range == TimeRange.ALL)
                ? Long.MIN_VALUE
                : latestTick - range.windowTicks();

        int count = 0;
        for (int i = 0; i < len; i++) {
            if (ticks[i] >= minTick && Float.isFinite(prices[i])
                    && (allowZero ? prices[i] >= 0.0f : prices[i] > 0.0f)) {
                count++;
            }
        }
        if (count == 0) {
            return ClippedSeries.EMPTY;
        }
        long[] outTicks = new long[count];
        float[] outPrices = new float[count];
        int w = 0;
        for (int i = 0; i < len; i++) {
            if (ticks[i] >= minTick && Float.isFinite(prices[i])
                    && (allowZero ? prices[i] >= 0.0f : prices[i] > 0.0f)) {
                outTicks[w] = ticks[i];
                outPrices[w] = prices[i];
                w++;
            }
        }
        return new ClippedSeries(outTicks, outPrices);
    }

    /**
     * Computes a readable Y axis with approximately {@code targetIntervals + 1} nice-number ticks
     * covering {@code [dataMin, dataMax]}. Handles flat lines and very small prices gracefully.
     */
    public static YAxis computeYAxis(float dataMin, float dataMax, int targetIntervals) {
        int intervals = Math.max(2, Math.min(8, targetIntervals));
        if (!Float.isFinite(dataMin) || !Float.isFinite(dataMax) || dataMax <= 0.0f) {
            return buildYAxis(0.0, 1.0, 0.25);
        }
        double lo = Math.min(dataMin, dataMax);
        double hi = Math.max(dataMin, dataMax);
        double span = hi - lo;

        if (span <= Math.max(1e-7, hi * 1e-4)) {
            // Flat line: pad symmetrically so the line sits cleanly in the middle
            double pad = Math.max(hi * 0.15, 0.005);
            lo = Math.max(0.0, lo - pad);
            hi = hi + pad;
            span = hi - lo;
        } else {
            // Add a small 8% vertical breathing room so lines don't scrape the border
            double pad = span * 0.08;
            lo = Math.max(0.0, lo - pad);
            hi = hi + pad;
            span = hi - lo;
        }

        double rawStep = span / intervals;
        double step = niceNumber(rawStep);
        double niceMin = Math.floor(lo / step) * step;
        if (niceMin < 0.0) {
            niceMin = 0.0;
        }
        double niceMax = Math.ceil(hi / step) * step;
        if (niceMax <= niceMin) {
            niceMax = niceMin + step * intervals;
        }

        // If rounding expanded the range to too many ticks, widen step one notch
        int tickCount = (int) Math.round((niceMax - niceMin) / step) + 1;
        if (tickCount > intervals + 3) {
            step = niceNumber(step * 1.5);
            niceMin = Math.max(0.0, Math.floor(lo / step) * step);
            niceMax = Math.ceil(hi / step) * step;
        }

        return buildYAxis(niceMin, niceMax, step);
    }

    private static YAxis buildYAxis(double niceMin, double niceMax, double step) {
        int count = Math.max(2, (int) Math.round((niceMax - niceMin) / step) + 1);
        float[] ticks = new float[count];
        String[] labels = new String[count];
        int decimals = decimalsForStep(step);
        for (int i = 0; i < count; i++) {
            double val = niceMin + i * step;
            if (Math.abs(val) < 1e-9) {
                val = 0.0;
            }
            ticks[i] = (float) val;
            labels[i] = formatAxisValue(val, decimals);
        }
        return new YAxis((float) niceMin, (float) (niceMin + (count - 1) * step), ticks, labels);
    }

    /** Rounds {@code value} up to the nearest nice step of the form {1, 2, 2.5, 5, 10} × 10^k. */
    static double niceNumber(double value) {
        if (!Double.isFinite(value) || value <= 0.0) {
            return 1.0;
        }
        double exp = Math.floor(Math.log10(value));
        double base = Math.pow(10.0, exp);
        double frac = value / base;
        for (double nice : NICE_STEPS) {
            if (frac <= nice + 1e-9) {
                return nice * base;
            }
        }
        return 10.0 * base;
    }

    private static int decimalsForStep(double step) {
        if (step >= 1.0 - 1e-9) {
            return 0;
        }
        if (step >= 0.1 - 1e-9) {
            return Math.abs(step * 10.0 - Math.rint(step * 10.0)) < 1e-4 ? 1 : 2;
        }
        if (step >= 0.01 - 1e-9) {
            return Math.abs(step * 100.0 - Math.rint(step * 100.0)) < 1e-4 ? 2 : 3;
        }
        if (step >= 0.001 - 1e-9) {
            return Math.abs(step * 1000.0 - Math.rint(step * 1000.0)) < 1e-4 ? 3 : 4;
        }
        return 4;
    }

    private static String formatAxisValue(double value, int decimals) {
        if (decimals <= 0) {
            return String.format(Locale.ROOT, "%.0f", value);
        }
        return String.format(Locale.ROOT, "%." + decimals + "f", value);
    }

    /**
     * Computes X-axis bounds and evenly spaced tick labels relative to {@code nowTick}.
     */
    public static XAxis computeXAxis(long minTick, long maxTick, long nowTick, int tickCount) {
        int count = Math.max(2, Math.min(6, tickCount));
        long hi = Math.max(maxTick, nowTick);
        long lo = minTick;
        if (hi <= lo) {
            lo = hi - HistoryTime.TICKS_PER_MINUTE;
        }
        long span = hi - lo;
        long[] ticks = new long[count];
        String[] labels = new String[count];
        for (int i = 0; i < count; i++) {
            long t = (i == count - 1) ? hi : lo + (span * i) / (count - 1);
            ticks[i] = t;
            labels[i] = formatRelativeTime(t, hi);
        }
        return new XAxis(lo, hi, ticks, labels);
    }

    /**
     * Formats a tick relative to {@code nowTick} in real play time: "now", "-15m", "-3h", "-2d",
     * "-2.5d".
     */
    public static String formatRelativeTime(long tick, long nowTick) {
        long delta = Math.max(0L, nowTick - tick);
        long minute = HistoryTime.TICKS_PER_MINUTE;
        long hour = HistoryTime.TICKS_PER_HOUR;
        long day = HistoryTime.TICKS_PER_DAY;
        if (delta < minute / 2L) {
            return "now";
        }
        if (delta < hour) {
            long minutes = Math.max(1L, Math.round((double) delta / minute));
            return minutes >= 60L ? "-1h" : "-" + minutes + "m";
        }
        if (delta < day) {
            long hours = Math.max(1L, Math.round((double) delta / hour));
            return hours >= 24L ? "-1d" : "-" + hours + "h";
        }
        double days = (double) delta / day;
        double roundedHalf = Math.round(days * 2.0) / 2.0;
        if (Math.abs(roundedHalf - Math.rint(roundedHalf)) < 1e-6) {
            return "-" + Math.round(roundedHalf) + "d";
        }
        return String.format(Locale.ROOT, "-%.1fd", roundedHalf);
    }

    /** Maps a tick into pixel X within {@code [plotX, plotX + plotW]}. */
    public static float xForTick(long tick, long minTick, long maxTick, int plotX, int plotW) {
        if (plotW <= 0) {
            return plotX;
        }
        if (maxTick <= minTick) {
            return plotX + plotW * 0.5f;
        }
        double frac = (double) (tick - minTick) / (double) (maxTick - minTick);
        frac = Math.max(0.0, Math.min(1.0, frac));
        return (float) (plotX + frac * plotW);
    }

    /** Maps a price into pixel Y within {@code [plotY, plotY + plotH]} (higher price = smaller Y). */
    public static float yForPrice(float price, float minPrice, float maxPrice, int plotY, int plotH) {
        if (plotH <= 0) {
            return plotY;
        }
        if (maxPrice <= minPrice) {
            return plotY + plotH * 0.5f;
        }
        double frac = (double) (price - minPrice) / (double) (maxPrice - minPrice);
        frac = Math.max(0.0, Math.min(1.0, frac));
        return (float) (plotY + plotH - frac * plotH);
    }

    /**
     * Binary-searches an oldest-to-newest tick array for the index nearest to {@code targetTick}.
     * Returns {@code -1} when {@code ticks} is empty.
     */
    public static int findNearestIndex(long[] ticks, long targetTick) {
        if (ticks == null || ticks.length == 0) {
            return -1;
        }
        if (ticks.length == 1 || targetTick <= ticks[0]) {
            return 0;
        }
        int last = ticks.length - 1;
        if (targetTick >= ticks[last]) {
            return last;
        }
        int lo = 0;
        int hi = last;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            long v = ticks[mid];
            if (v == targetTick) {
                return mid;
            }
            if (v < targetTick) {
                lo = mid + 1;
            } else {
                hi = mid - 1;
            }
        }
        // Now hi < targetTick < lo
        long distLo = Math.abs(ticks[lo] - targetTick);
        long distHi = Math.abs(targetTick - ticks[hi]);
        return distHi <= distLo ? hi : lo;
    }

    /**
     * Computes the snapped hover sample at {@code mouseX} across both global and town series.
     * Returns {@code null} when neither series has any points or {@code plotW <= 0}.
     */
    public static HoverPoint hoverAt(float mouseX, int plotX, int plotW, long xMin, long xMax,
            ClippedSeries global, ClippedSeries town) {
        return hoverAt(mouseX, plotX, plotW, xMin, xMax, global, town, List.of());
    }

    /**
     * Computes the snapped hover sample at {@code mouseX} across global, current town, and any
     * additional visible town series. Returns {@code null} when no series has points or {@code plotW <= 0}.
     */
    public static HoverPoint hoverAt(float mouseX, int plotX, int plotW, long xMin, long xMax,
            ClippedSeries global, ClippedSeries town, List<ClippedSeries> extras) {
        if (plotW <= 0) {
            return null;
        }
        boolean hasG = global != null && !global.isEmpty();
        boolean hasT = town != null && !town.isEmpty();
        boolean hasExtra = false;
        if (extras != null) {
            for (ClippedSeries extra : extras) {
                if (extra != null && !extra.isEmpty()) {
                    hasExtra = true;
                    break;
                }
            }
        }
        if (!hasG && !hasT && !hasExtra) {
            return null;
        }
        double frac = Math.max(0.0, Math.min(1.0, (mouseX - plotX) / (double) plotW));
        long targetTick = xMax <= xMin ? xMax : xMin + Math.round(frac * (xMax - xMin));

        int gIdx = hasG ? findNearestIndex(global.ticks(), targetTick) : -1;
        int tIdx = hasT ? findNearestIndex(town.ticks(), targetTick) : -1;

        long bestDist = Long.MAX_VALUE;
        long snappedTick = targetTick;
        if (gIdx >= 0) {
            long d = Math.abs(global.ticks()[gIdx] - targetTick);
            if (d < bestDist) {
                bestDist = d;
                snappedTick = global.ticks()[gIdx];
            }
        }
        if (tIdx >= 0) {
            long d = Math.abs(town.ticks()[tIdx] - targetTick);
            if (d < bestDist) {
                bestDist = d;
                snappedTick = town.ticks()[tIdx];
            }
        }
        if (extras != null) {
            for (ClippedSeries extra : extras) {
                if (extra == null || extra.isEmpty()) {
                    continue;
                }
                int idx = findNearestIndex(extra.ticks(), targetTick);
                if (idx >= 0) {
                    long d = Math.abs(extra.ticks()[idx] - targetTick);
                    if (d < bestDist) {
                        bestDist = d;
                        snappedTick = extra.ticks()[idx];
                    }
                }
            }
        }

        int guideX = Math.round(xForTick(snappedTick, xMin, xMax, plotX, plotW));
        float gPrice = gIdx >= 0 ? global.prices()[gIdx] : Float.NaN;
        float tPrice = tIdx >= 0 ? town.prices()[tIdx] : Float.NaN;
        return new HoverPoint(snappedTick, guideX, gIdx, gPrice, tIdx, tPrice);
    }

    /** Returns the price at the sample nearest to {@code tick}, or {@code Float.NaN} if {@code series} is empty. */
    public static float priceNearTick(ClippedSeries series, long tick) {
        if (series == null || series.isEmpty()) {
            return Float.NaN;
        }
        int idx = findNearestIndex(series.ticks(), tick);
        return idx >= 0 ? series.prices()[idx] : Float.NaN;
    }

    /**
     * Percentage change from oldest to newest sample in {@code series}, or {@code Float.NaN}
     * if fewer than 2 samples exist or the starting price is non-positive.
     */
    public static float percentChange(ClippedSeries series) {
        if (series == null || series.size() < 2) {
            return Float.NaN;
        }
        float first = series.prices()[0];
        float last = series.prices()[series.size() - 1];
        if (!Float.isFinite(first) || !Float.isFinite(last) || first <= 0.0f) {
            return Float.NaN;
        }
        return ((last - first) / first) * 100.0f;
    }

    /** Formats a percentage change with explicit sign (e.g. "+12.4%", "-3.1%", "0.0%", or "—"). */
    public static String formatPercentChange(float pct) {
        if (!Float.isFinite(pct)) {
            return "-";
        }
        if (Math.abs(pct) < 0.05f) {
            return "0.0%";
        }
        return String.format(Locale.ROOT, "%+.1f%%", pct);
    }

    /** Formats a price cleanly across orders of magnitude (e.g. "0.0001", "0.05", "1.25", "12.5", "140"). */
    public static String formatPrice(float value) {
        return formatValue(value, false);
    }

    /**
     * Formats a value with its unit: "%" and "m" attach directly ("62%", "14m"), other labels follow
     * after a space ("12.5 Emeralds", "40 WU"), and an empty label gives a plain number.
     */
    public static String formatWithUnit(float value, boolean allowZero, String unitLabel) {
        String number = formatValue(value, allowZero);
        if ("-".equals(number) || unitLabel == null || unitLabel.isEmpty()) {
            return number;
        }
        if ("%".equals(unitLabel) || "m".equals(unitLabel)) {
            return number + unitLabel;
        }
        return number + " " + unitLabel;
    }

    /** Formats a value cleanly; when {@code allowZero} is true, {@code 0.0f} formats as {@code "0"} instead of {@code "-"}. */
    public static String formatValue(float value, boolean allowZero) {
        if (!Float.isFinite(value) || value < 0.0f || (!allowZero && value <= 0.0f)) {
            return "-";
        }
        if (value == 0.0f) {
            return "0";
        }
        int decimals;
        if (value >= 100.0f) {
            decimals = 0;
        } else if (value >= 10.0f) {
            decimals = 1;
        } else if (value >= 1.0f) {
            decimals = 2;
        } else if (value >= 0.01f) {
            decimals = 3;
        } else {
            decimals = 4;
        }
        String formatted = String.format(Locale.ROOT, "%." + decimals + "f", value);
        if (decimals > 0 && formatted.indexOf('.') >= 0) {
            int end = formatted.length();
            while (end > 0 && formatted.charAt(end - 1) == '0') {
                end--;
            }
            if (end > 0 && formatted.charAt(end - 1) == '.') {
                end--;
            }
            formatted = formatted.substring(0, end);
        }
        return formatted;
    }
}
