package com.quackers29.businesscraft.ui.util;

/**
 * Pairs a screen's release with its rebuild. {@code Screen.removed()} runs on every switch away,
 * including to a child screen that later returns to the same instance, so {@code init()} has to
 * restore whatever {@code removed()} released.
 */
public final class ScreenLifecycleGuard {
    private boolean released;

    /** Runs {@code release} once per shown period. */
    public void removed(Runnable release) {
        if (released) {
            return;
        }
        released = true;
        release.run();
    }

    /** Runs {@code rebuild} only when the screen is shown again after a release. */
    public void init(Runnable rebuild) {
        if (!released) {
            return;
        }
        released = false;
        rebuild.run();
    }
}
