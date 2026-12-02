package com.quackers29.businesscraft.ui.modal.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PopupButtonLayoutTest {

    @Test
    void clickAreaMatchesTheDrawnButtons() {
        PopupButtonLayout buttons = PopupButtonLayout.of(10, 20, 300, 150);
        // Drawn 16px above the popup bottom and 20px tall.
        assertEquals(20 + 150 - 16 - 20, buttons.y());
        assertTrue(buttons.overOk(buttons.okX(), buttons.y()));
        assertTrue(buttons.overOk(buttons.okX() + 99, buttons.y() + 19));
        assertFalse(buttons.overOk(buttons.okX(), buttons.y() + 20));
        assertFalse(buttons.overOk(buttons.okX(), buttons.y() - 1));
        assertTrue(buttons.overCancel(buttons.cancelX(), buttons.y() + 19));
        assertFalse(buttons.overCancel(buttons.okX(), buttons.y()));
    }
}
