package com.quackers29.businesscraft.ui.modal.specialized;

import com.quackers29.businesscraft.ui.theme.UiTheme;

/** Fill and label colour of the Trade button. Hovering an active button keeps it green. */
record TradeButtonStyle(int fill, int label) {
    static TradeButtonStyle of(boolean active, boolean hovered) {
        if (!active) {
            return new TradeButtonStyle(UiTheme.BUTTON, UiTheme.MUTED);
        }
        return new TradeButtonStyle(hovered ? UiTheme.ON_BG_HOVER : UiTheme.ON_BG, UiTheme.ON_FG);
    }
}
