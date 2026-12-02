package com.quackers29.businesscraft.ui.util;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Small screen decisions kept free of Minecraft types so they can be unit tested.
 */
public final class UiRules {
    /** Gap between a grid's vertical scrollbar and the grid's right edge. */
    public static final int SCROLLBAR_INSET = 4;

    private UiRules() {
    }

    /** Left edge of a grid's vertical scrollbar. */
    public static int scrollbarLeft(int gridX, int gridWidth, int barWidth) {
        return gridX + gridWidth - barWidth - SCROLLBAR_INSET;
    }

    /** At most {@code maxChars} characters, the last one an ellipsis when text was cut. */
    public static String truncate(String text, int maxChars) {
        if (text == null || maxChars <= 0) {
            return "";
        }
        if (text.length() <= maxChars) {
            return text;
        }
        return text.substring(0, maxChars - 1) + "…";
    }

    /** True when a point is inside the visible band of a scrolled list. */
    public static boolean inViewport(int y, int viewTop, int viewHeight) {
        return y >= viewTop && y < viewTop + viewHeight;
    }

    /** Integer quantities in the same order as the source. */
    public static <K> Map<K, Integer> toIntQuantities(Map<K, Long> quantities) {
        Map<K, Integer> result = new LinkedHashMap<>();
        quantities.forEach((key, value) -> result.put(key, value.intValue()));
        return result;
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
