package com.quackers29.businesscraft.town.components;

/**
 * The cadence production and research run on: game ticks are counted and the work is done once per
 * {@link #TICKS}, crediting all the elapsed time at once. Ticks counted towards the next step are not
 * saved.
 */
final class CoarseStep {
    static final int TICKS = 20;
    /** Progress one step is worth at normal speed; 1200 ticks make a minute. */
    static final float MINUTES = TICKS / 1200.0f;
    /** Absorbs float drift in summed steps, so a whole number of steps does not need one more. */
    private static final float TOLERANCE = 1.0e-4f;

    private int elapsed;

    /** Counts one game tick; true when a step is due. */
    boolean advance() {
        if (++elapsed < TICKS) {
            return false;
        }
        elapsed = 0;
        return true;
    }

    static boolean reached(float progress, float required) {
        return progress >= required - TOLERANCE;
    }
}
