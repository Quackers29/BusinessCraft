package com.quackers29.businesscraft.ui.modal.specialized;

import com.quackers29.businesscraft.ui.theme.UiTheme;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/** A flat action button on the trade screen: its bounds, and how it draws in each state. */
record TradeButton(int x, int y, int width, int height) {

    /** Fill, frame and label colour. Actions never use the toggles' light green or light red. */
    record Style(int fill, int frame, int label) {
        static Style of(boolean enabled, boolean selected, boolean hovered) {
            if (!enabled) {
                return new Style(UiTheme.BUTTON_DISABLED, UiTheme.LINE, UiTheme.MUTED);
            }
            return new Style(hovered ? UiTheme.BUTTON_HOVER : UiTheme.BUTTON,
                    selected ? UiTheme.BORDER : UiTheme.LINE, selected ? UiTheme.GOLD : UiTheme.TEXT);
        }
    }

    boolean contains(double mouseX, double mouseY) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    void draw(GuiGraphics graphics, Font font, String label, boolean enabled, boolean selected,
            int mouseX, int mouseY) {
        Style style = Style.of(enabled, selected, contains(mouseX, mouseY));
        graphics.fill(x, y, x + width, y + height, style.fill());
        graphics.renderOutline(x, y, width, height, style.frame());
        graphics.drawString(font, label, x + (width - font.width(label)) / 2, y + (height - 8) / 2,
                style.label(), false);
    }
}
