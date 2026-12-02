package com.quackers29.businesscraft.ui.theme;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class UiContrastTest {

    @Test
    void statePairsAreLegible() {
        for (int fill : new int[] {UiTheme.ON_BG, UiTheme.ON_BG_HOVER, UiTheme.OFF_BG, UiTheme.GOLD,
                UiTheme.BUTTON, UiTheme.BUTTON_HOVER, UiTheme.SECTION, 0xA0335599}) {
            assertTrue(UiTheme.contrast(UiTheme.textOn(fill), fill) >= 4.5, Integer.toHexString(fill));
        }
    }

    @Test
    void goldButtonsUseDarkTextAndDarkButtonsWhite() {
        assertEquals(UiTheme.DARK_TEXT, UiTheme.textOn(UiTheme.GOLD));
        assertEquals(UiTheme.TEXT, UiTheme.textOn(UiTheme.BUTTON));
        assertEquals(UiTheme.ON_FG, UiTheme.textOn(UiTheme.ON_BG));
        assertEquals(UiTheme.OFF_FG, UiTheme.textOn(UiTheme.OFF_BG));
    }
}
