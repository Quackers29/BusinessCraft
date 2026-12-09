package com.quackers29.businesscraft.ui.screens.town;

import com.quackers29.businesscraft.ui.tabs.TownTab;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TownTabStripTest {
    private static final int X = 100;
    private static final int Y = 50;
    private static final int WIDTH = 236;

    @Test
    void fourTabsShareTheStripEvenly() {
        assertEquals(56, TownTabStrip.tabWidth(WIDTH, 4));
        assertEquals(102, TownTabStrip.tabLeft(X, 0, 56));
        assertEquals(160, TownTabStrip.tabLeft(X, 1, 56));
        assertEquals(276, TownTabStrip.tabLeft(X, 3, 56));
    }

    @Test
    void tabWidthIsCappedAndSafeWithNoTabs() {
        assertEquals(TownTabStrip.MAX_TAB_WIDTH, TownTabStrip.tabWidth(1000, 2));
        assertEquals(0, TownTabStrip.tabWidth(WIDTH, 0));
    }

    @Test
    void clicksHitTheTabUnderTheMouse() {
        assertEquals(0, TownTabStrip.indexAt(X, Y, WIDTH, 4, 102, Y));
        assertEquals(0, TownTabStrip.indexAt(X, Y, WIDTH, 4, 157, Y + 19));
        assertEquals(1, TownTabStrip.indexAt(X, Y, WIDTH, 4, 160, Y + 10));
        assertEquals(3, TownTabStrip.indexAt(X, Y, WIDTH, 4, 331, Y + 10));
    }

    @Test
    void clicksBetweenBesideOrBelowTabsMissEveryTab() {
        assertEquals(-1, TownTabStrip.indexAt(X, Y, WIDTH, 4, 158, Y + 10), "gap between tabs");
        assertEquals(-1, TownTabStrip.indexAt(X, Y, WIDTH, 4, 101, Y + 10), "left of the first tab");
        assertEquals(-1, TownTabStrip.indexAt(X, Y, WIDTH, 4, 332, Y + 10), "right of the last tab");
        assertEquals(-1, TownTabStrip.indexAt(X, Y, WIDTH, 4, 120, Y + TownTabStrip.TAB_HEIGHT), "content area");
        assertEquals(-1, TownTabStrip.indexAt(X, Y, WIDTH, 4, 120, Y - 1), "above the strip");
    }

    @Test
    void contentAreaSitsUnderTheHeaders() {
        assertEquals(new TownTab.Area(X, Y + 20, WIDTH, 164), TownTabStrip.contentArea(X, Y, WIDTH, 184));
    }
}
