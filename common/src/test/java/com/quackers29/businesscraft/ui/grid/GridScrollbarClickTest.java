package com.quackers29.businesscraft.ui.grid;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GridScrollbarClickTest {

    private static UIGridBuilder grid(int rows) {
        UIGridBuilder grid = UIGridBuilder.create(0, 0, 200, 100, 2)
                .withRowHeight(20)
                .withVerticalScrollAuto(true);
        grid.updateTotalRows(rows);
        return grid;
    }

    @Test
    void scrollbarClicksAreNotRowClicks() {
        UIGridBuilder grid = grid(20);
        assertTrue(grid.getClickedRow(100, 30) >= 0);
        assertEquals(-1, grid.getClickedRow(193, 30));
    }

    @Test
    void withoutAScrollbarTheRightEdgeStillSelects() {
        assertTrue(grid(2).getClickedRow(193, 15) >= 0);
    }
}
