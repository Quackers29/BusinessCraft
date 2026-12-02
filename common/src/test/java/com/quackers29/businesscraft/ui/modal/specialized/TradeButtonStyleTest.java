package com.quackers29.businesscraft.ui.modal.specialized;

import com.quackers29.businesscraft.ui.theme.UiTheme;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class TradeButtonStyleTest {

    @Test
    void labelStaysLegibleInEveryState() {
        for (boolean active : new boolean[] {true, false}) {
            for (boolean hovered : new boolean[] {true, false}) {
                TradeButtonStyle style = TradeButtonStyle.of(active, hovered);
                assertTrue(UiTheme.contrast(style.label(), style.fill()) >= 4.5,
                        "active=" + active + " hovered=" + hovered);
            }
        }
    }
}
