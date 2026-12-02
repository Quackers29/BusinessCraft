package com.quackers29.businesscraft.ui.util;

import java.util.HashMap;
import java.util.Map;

/**
 * Small screen decisions kept free of Minecraft types so they can be unit tested.
 */
public final class UiRules {
    private UiRules() {
    }

    /** A list scrolls only when it holds more rows than fit. */
    public static boolean needsScroll(int rows, int visibleRows) {
        return rows > Math.max(0, visibleRows);
    }

    /** Rows a platform list needs: one per platform plus the header row. An empty list has no header. */
    public static int platformListRows(int platforms) {
        return platforms <= 0 ? 0 : platforms + 1;
    }

    /** Data already handed to a screen survives a re-init; a screen without data starts empty. */
    public static <K, V> Map<K, V> retainOrEmpty(Map<K, V> existing) {
        return existing == null ? new HashMap<>() : existing;
    }
}
