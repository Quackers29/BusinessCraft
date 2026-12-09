package com.quackers29.businesscraft.economy;

import java.util.ArrayList;
import java.util.List;

/**
 * Fixed-capacity ring buffer for one price history series.
 * Uses primitive {@code long[]} and {@code float[]} storage so memory per series stays bounded
 * and compact without boxed sample lists.
 */
public final class PriceHistoryBuffer {

    /** One recorded price observation at a server game-time tick. */
    public record Sample(long tick, float price) {
    }

    /** Inclusive price bounds over a window of samples. */
    public record RangeStats(float min, float max) {
    }

    private final long[] ticks;
    private final float[] prices;
    private int head;
    private int size;

    public PriceHistoryBuffer(int capacity) {
        if (capacity <= 0) {
            throw new IllegalArgumentException("Capacity must be positive: " + capacity);
        }
        this.ticks = new long[capacity];
        this.prices = new float[capacity];
    }

    public int capacity() {
        return prices.length;
    }

    public int size() {
        return size;
    }

    public boolean isEmpty() {
        return size == 0;
    }

    /**
     * Appends one sample. When full, the oldest sample is overwritten.
     * Non-finite or non-positive prices are ignored.
     *
     * @return true if the sample was stored
     */
    public boolean record(long tick, float price) {
        if (!Float.isFinite(price) || price <= 0.0f) {
            return false;
        }
        return appendUnchecked(tick, price);
    }

    /**
     * Appends one non-negative sample (allowing {@code 0.0f}, e.g. for town treasury balances).
     * Non-finite or negative values are ignored.
     *
     * @return true if the sample was stored
     */
    public boolean recordNonNegative(long tick, float value) {
        if (!Float.isFinite(value) || value < 0.0f) {
            return false;
        }
        return appendUnchecked(tick, value);
    }

    private boolean appendUnchecked(long tick, float value) {
        int capacity = prices.length;
        if (size < capacity) {
            int writeIndex = (head + size) % capacity;
            ticks[writeIndex] = tick;
            prices[writeIndex] = value;
            size++;
        } else {
            ticks[head] = tick;
            prices[head] = value;
            head = (head + 1) % capacity;
        }
        return true;
    }

    /** Overwrites the newest sample's tick and value; does nothing when empty. */
    public void replaceLatest(long tick, float value) {
        if (size == 0) {
            return;
        }
        int idx = indexAt(size - 1);
        ticks[idx] = tick;
        prices[idx] = value;
    }

    /** Most recent sample, or {@code null} when empty. */
    public Sample latest() {
        if (size == 0) {
            return null;
        }
        int idx = indexAt(size - 1);
        return new Sample(ticks[idx], prices[idx]);
    }

    /** Oldest sample, or {@code null} when empty. */
    public Sample oldest() {
        if (size == 0) {
            return null;
        }
        return new Sample(ticks[head], prices[head]);
    }

    /** All buffered samples ordered oldest to newest. */
    public List<Sample> samples() {
        return samples(size);
    }

    /** Up to {@code maxSamples} newest samples, ordered oldest to newest. */
    public List<Sample> samples(int maxSamples) {
        if (size == 0 || maxSamples <= 0) {
            return List.of();
        }
        int count = Math.min(size, maxSamples);
        int start = size - count;
        List<Sample> result = new ArrayList<>(count);
        for (int i = start; i < size; i++) {
            int idx = indexAt(i);
            result.add(new Sample(ticks[idx], prices[idx]));
        }
        return result;
    }

    /** All buffered samples with {@code tick >= minTick}, ordered oldest to newest. */
    public List<Sample> samplesSince(long minTick) {
        if (size == 0) {
            return List.of();
        }
        List<Sample> result = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            int idx = indexAt(i);
            if (ticks[idx] >= minTick) {
                result.add(new Sample(ticks[idx], prices[idx]));
            }
        }
        return result;
    }

    /** Min and max price over the newest {@code maxSamples} entries, or {@code null} if none. */
    public RangeStats minMax(int maxSamples) {
        if (size == 0 || maxSamples <= 0) {
            return null;
        }
        int count = Math.min(size, maxSamples);
        int start = size - count;
        float min = Float.POSITIVE_INFINITY;
        float max = Float.NEGATIVE_INFINITY;
        for (int i = start; i < size; i++) {
            float p = prices[indexAt(i)];
            if (p < min) {
                min = p;
            }
            if (p > max) {
                max = p;
            }
        }
        return new RangeStats(min, max);
    }

    /** Min and max price over entries with {@code tick >= minTick}, or {@code null} if none. */
    public RangeStats minMaxSince(long minTick) {
        if (size == 0) {
            return null;
        }
        float min = Float.POSITIVE_INFINITY;
        float max = Float.NEGATIVE_INFINITY;
        boolean found = false;
        for (int i = 0; i < size; i++) {
            int idx = indexAt(i);
            if (ticks[idx] >= minTick) {
                float p = prices[idx];
                if (p < min) {
                    min = p;
                }
                if (p > max) {
                    max = p;
                }
                found = true;
            }
        }
        return found ? new RangeStats(min, max) : null;
    }

    /** Copies all ticks oldest to newest. */
    public long[] copyTicks() {
        long[] copy = new long[size];
        for (int i = 0; i < size; i++) {
            copy[i] = ticks[indexAt(i)];
        }
        return copy;
    }

    /** Copies all prices oldest to newest. */
    public float[] copyPrices() {
        float[] copy = new float[size];
        for (int i = 0; i < size; i++) {
            copy[i] = prices[indexAt(i)];
        }
        return copy;
    }

    /** Drops all buffered samples. */
    public void clear() {
        head = 0;
        size = 0;
    }

    /**
     * Replaces contents with stored oldest-to-newest arrays.
     * If more entries are supplied than {@link #capacity()}, only the newest entries are kept.
     */
    public void restore(long[] storedTicks, float[] storedPrices) {
        restoreInternal(storedTicks, storedPrices, false);
    }

    /**
     * Replaces contents with stored oldest-to-newest arrays, keeping zero-valued samples.
     * If more entries are supplied than {@link #capacity()}, only the newest entries are kept.
     */
    public void restoreNonNegative(long[] storedTicks, float[] storedPrices) {
        restoreInternal(storedTicks, storedPrices, true);
    }

    private void restoreInternal(long[] storedTicks, float[] storedPrices, boolean allowZero) {
        clear();
        if (storedTicks == null || storedPrices == null) {
            return;
        }
        int len = Math.min(storedTicks.length, storedPrices.length);
        int start = Math.max(0, len - prices.length);
        for (int i = start; i < len; i++) {
            if (allowZero) {
                recordNonNegative(storedTicks[i], storedPrices[i]);
            } else {
                record(storedTicks[i], storedPrices[i]);
            }
        }
    }

    private int indexAt(int logicalOffset) {
        return (head + logicalOffset) % prices.length;
    }
}
