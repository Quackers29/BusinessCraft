package com.quackers29.businesscraft.economy;

import java.util.ArrayList;
import java.util.List;

/**
 * One graph series kept at three resolutions so it covers months in a few hundred points:
 * every sample ({@link #FINE_SLOTS}), the last value of each real hour ({@link #HOURLY_SLOTS})
 * and the last value of each real day ({@link #DAILY_SLOTS}).
 * <p>
 * Zero values are kept when {@code allowZero} (counts and stock); otherwise only positive values
 * (prices).
 */
public final class TieredHistoryBuffer {
    public static final int FINE_SLOTS = 180;
    public static final int HOURLY_SLOTS = 168;
    public static final int DAILY_SLOTS = 90;
    /** Most points {@link #samplesSince(long)} can return. */
    public static final int MAX_POINTS = FINE_SLOTS + HOURLY_SLOTS + DAILY_SLOTS;

    /** Oldest-first ticks and values. */
    public record Series(long[] ticks, float[] values) {
        public static final Series EMPTY = new Series(new long[0], new float[0]);

        public int size() {
            return ticks.length;
        }
    }

    private final boolean allowZero;
    private final PriceHistoryBuffer fine = new PriceHistoryBuffer(FINE_SLOTS);
    private final PriceHistoryBuffer hourly = new PriceHistoryBuffer(HOURLY_SLOTS);
    private final PriceHistoryBuffer daily = new PriceHistoryBuffer(DAILY_SLOTS);

    public TieredHistoryBuffer(boolean allowZero) {
        this.allowZero = allowZero;
    }

    public boolean allowZero() {
        return allowZero;
    }

    public boolean isEmpty() {
        return fine.isEmpty() && hourly.isEmpty() && daily.isEmpty();
    }

    /** Whether {@code value} can be stored in this series. */
    public boolean accepts(float value) {
        return Float.isFinite(value) && (allowZero ? value >= 0.0f : value > 0.0f);
    }

    /**
     * Records one sample. Ticks must rise; an older or equal tick is ignored.
     *
     * @return true if the sample was stored
     */
    public boolean record(long tick, float value) {
        if (!accepts(value)) {
            return false;
        }
        PriceHistoryBuffer.Sample last = fine.latest();
        if (last != null && tick <= last.tick()) {
            return false;
        }
        append(fine, tick, value);
        rollUp(hourly, tick, value, HistoryTime.TICKS_PER_HOUR);
        rollUp(daily, tick, value, HistoryTime.TICKS_PER_DAY);
        return true;
    }

    private void rollUp(PriceHistoryBuffer tier, long tick, float value, long bucketTicks) {
        PriceHistoryBuffer.Sample last = tier.latest();
        if (last != null && Math.floorDiv(last.tick(), bucketTicks) == Math.floorDiv(tick, bucketTicks)) {
            tier.replaceLatest(tick, value);
        } else {
            append(tier, tick, value);
        }
    }

    private void append(PriceHistoryBuffer tier, long tick, float value) {
        if (allowZero) {
            tier.recordNonNegative(tick, value);
        } else {
            tier.record(tick, value);
        }
    }

    /** Newest sample, or {@code null} when empty. */
    public PriceHistoryBuffer.Sample latest() {
        PriceHistoryBuffer.Sample sample = fine.latest();
        if (sample != null) {
            return sample;
        }
        sample = hourly.latest();
        return sample != null ? sample : daily.latest();
    }

    /** Every stored point, stitched oldest first: daily, then hourly, then every sample. */
    public Series samples() {
        return samplesSince(Long.MIN_VALUE);
    }

    /**
     * Points with {@code tick >= minTick}, oldest first and without overlap: daily points older
     * than the oldest hourly point, hourly points older than the oldest fine point, then every
     * fine point. At most {@link #MAX_POINTS}.
     */
    public Series samplesSince(long minTick) {
        long fineStart = oldestTick(fine);
        long hourlyStart = Math.min(oldestTick(hourly), fineStart);
        List<PriceHistoryBuffer.Sample> out = new ArrayList<>();
        addRange(out, daily, minTick, hourlyStart);
        addRange(out, hourly, minTick, fineStart);
        addRange(out, fine, minTick, Long.MAX_VALUE);
        long[] ticks = new long[out.size()];
        float[] values = new float[out.size()];
        for (int i = 0; i < out.size(); i++) {
            ticks[i] = out.get(i).tick();
            values[i] = out.get(i).price();
        }
        return new Series(ticks, values);
    }

    private static long oldestTick(PriceHistoryBuffer tier) {
        PriceHistoryBuffer.Sample oldest = tier.oldest();
        return oldest == null ? Long.MAX_VALUE : oldest.tick();
    }

    private static void addRange(List<PriceHistoryBuffer.Sample> out, PriceHistoryBuffer tier,
            long minTick, long beforeTick) {
        for (PriceHistoryBuffer.Sample sample : tier.samplesSince(minTick)) {
            if (sample.tick() < beforeTick) {
                out.add(sample);
            }
        }
    }

    public PriceHistoryBuffer fineTier() {
        return fine;
    }

    public PriceHistoryBuffer hourlyTier() {
        return hourly;
    }

    public PriceHistoryBuffer dailyTier() {
        return daily;
    }

    /** Replaces all three tiers with stored oldest-first arrays. */
    public void restore(Series storedFine, Series storedHourly, Series storedDaily) {
        restoreTier(fine, storedFine);
        restoreTier(hourly, storedHourly);
        restoreTier(daily, storedDaily);
    }

    private void restoreTier(PriceHistoryBuffer tier, Series stored) {
        Series series = stored == null ? Series.EMPTY : stored;
        if (allowZero) {
            tier.restoreNonNegative(series.ticks(), series.values());
        } else {
            tier.restore(series.ticks(), series.values());
        }
    }

    /** One tier's contents as arrays. */
    public static Series tierSeries(PriceHistoryBuffer tier) {
        return new Series(tier.copyTicks(), tier.copyPrices());
    }
}
