package com.quackers29.businesscraft.ui.modal.core;

import com.quackers29.businesscraft.ui.theme.UiTheme;

/** Where a popup's Cancel and OK buttons are. Drawing and clicking both read this. */
record PopupButtonLayout(int cancelX, int okX, int y) {
    static final int PADDING = UiTheme.SPACE_4;
    static final int BUTTON_WIDTH = 100;
    static final int BUTTON_HEIGHT = UiTheme.BUTTON_HEIGHT;
    static final int SPACING = 10;

    static PopupButtonLayout of(int popupX, int popupY, int popupWidth, int popupHeight) {
        int startX = popupX + (popupWidth - (BUTTON_WIDTH * 2 + SPACING)) / 2;
        return new PopupButtonLayout(startX, startX + BUTTON_WIDTH + SPACING,
                popupY + popupHeight - PADDING - BUTTON_HEIGHT);
    }

    boolean overCancel(double x, double y) {
        return contains(cancelX, x, y);
    }

    boolean overOk(double x, double y) {
        return contains(okX, x, y);
    }

    private boolean contains(int buttonX, double pointX, double pointY) {
        return pointX >= buttonX && pointX < buttonX + BUTTON_WIDTH
                && pointY >= y && pointY < y + BUTTON_HEIGHT;
    }
}
