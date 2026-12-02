package com.quackers29.businesscraft.ui.grid;

import com.quackers29.businesscraft.ui.theme.UiTheme;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GridToggleColorTest {

    @Test
    void bareToggleElementIsRedWithGreenAsItsOtherState() {
        GridElement element = new GridElement(GridElement.Type.TOGGLE, 0, 0, 1, 1);
        assertEquals(UiTheme.OFF_BG, element.backgroundColor);
        assertEquals(UiTheme.ON_BG, element.altBackgroundColor);
    }

    @Test
    void defaultToggleContentCarriesBothStateColors() {
        GridContent off = GridContent.toggle("Off", false, value -> { });
        assertEquals(UiTheme.ON_BG, off.bgColor);
        assertEquals(UiTheme.OFF_BG, off.altBgColor);
    }
}
