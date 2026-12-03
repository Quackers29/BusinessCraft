package com.quackers29.businesscraft.ui.modal.specialized;

import com.quackers29.businesscraft.ui.theme.UiTheme;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TradeButtonTest {

    @Test
    void everyStateStaysReadableAndNoActionLooksLikeAToggle() {
        for (boolean enabled : new boolean[] { false, true }) {
            for (boolean selected : new boolean[] { false, true }) {
                for (boolean hovered : new boolean[] { false, true }) {
                    TradeButton.Style style = TradeButton.Style.of(enabled, selected, hovered);
                    assertTrue(UiTheme.contrast(style.label(), style.fill()) >= 4.5,
                            enabled + " " + selected + " " + hovered);
                    assertNotEquals(UiTheme.ON_BG, style.fill());
                    assertNotEquals(UiTheme.OFF_BG, style.fill());
                }
            }
        }
    }
}
