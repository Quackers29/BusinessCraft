package com.quackers29.businesscraft.ui.screens.town;

import com.quackers29.businesscraft.ui.tabs.TownTab;
import com.quackers29.businesscraft.ui.theme.UiTheme;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

import java.util.List;

/**
 * The Town Centre tab headers and the frame under them. Draws exactly what the
 * old retained tab panel drew: a dimmed strip, equal-width tab buttons (the
 * active one raised by a pixel) and the content frame.
 */
public final class TownTabStrip {
    public static final int TAB_HEIGHT = 20;
    public static final int TAB_SPACING = 2;
    public static final int MAX_TAB_WIDTH = 120;

    private static final int STRIP_DIM = 0x80000000;
    private static final int BUTTON_UNDERLAY = 0xFFFFFFFF;
    private static final int HOVER_OUTLINE = 0x80FFFFFF;
    private static final int CORNER_RADIUS = 3;

    private TownTabStrip() {
    }

    /** Width of every tab header: the strip split evenly, capped at {@link #MAX_TAB_WIDTH}. */
    public static int tabWidth(int stripWidth, int tabCount) {
        if (tabCount <= 0) {
            return 0;
        }
        int space = stripWidth - (tabCount + 1) * TAB_SPACING;
        return Math.min(MAX_TAB_WIDTH, space / tabCount);
    }

    public static int tabLeft(int stripX, int index, int tabWidth) {
        return stripX + TAB_SPACING + index * (tabWidth + TAB_SPACING);
    }

    /** Index of the tab header under the point, or -1. */
    public static int indexAt(int stripX, int stripY, int stripWidth, int tabCount, double mouseX, double mouseY) {
        if (mouseY < stripY || mouseY >= stripY + TAB_HEIGHT) {
            return -1;
        }
        int width = tabWidth(stripWidth, tabCount);
        for (int i = 0; i < tabCount; i++) {
            int left = tabLeft(stripX, i, width);
            if (mouseX >= left && mouseX < left + width) {
                return i;
            }
        }
        return -1;
    }

    /** The inside of the content frame, where the active tab draws. */
    public static TownTab.Area contentArea(int stripX, int stripY, int stripWidth, int stripHeight) {
        return new TownTab.Area(stripX, stripY + TAB_HEIGHT, stripWidth, stripHeight - TAB_HEIGHT);
    }

    public static void render(GuiGraphics graphics, Font font, int x, int y, int width, int height,
            List<TownTab> tabs, String activeId, int mouseX, int mouseY) {
        graphics.fill(x, y, x + width, y + height, STRIP_DIM);

        int contentY = y + TAB_HEIGHT;
        int contentHeight = height - TAB_HEIGHT;
        graphics.fill(x, contentY, x + width, contentY + contentHeight, UiTheme.PANEL);
        frame(graphics, x, contentY, width, contentHeight, UiTheme.BORDER);

        int tabWidth = tabWidth(width, tabs.size());
        for (int i = 0; i < tabs.size(); i++) {
            TownTab tab = tabs.get(i);
            int left = tabLeft(x, i, tabWidth);
            boolean active = tab.id().equals(activeId);
            if (active) {
                graphics.fill(left, y, left + tabWidth, y + TAB_HEIGHT + 1, UiTheme.BUTTON);
                graphics.fill(left, y, left + tabWidth, y + 1, UiTheme.GOLD);
            } else {
                graphics.fill(left, y + 1, left + tabWidth, y + TAB_HEIGHT, UiTheme.SECTION);
                frame(graphics, left, y + 1, tabWidth, TAB_HEIGHT - 1, UiTheme.BORDER);
            }
            renderHeader(graphics, font, tab.label(), left, active ? y : y + 1, tabWidth, mouseX, mouseY);
        }
    }

    private static void renderHeader(GuiGraphics graphics, Font font, String label, int x, int y, int width,
            int mouseX, int mouseY) {
        boolean hovered = mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + TAB_HEIGHT;
        graphics.fill(x, y, x + width, y + TAB_HEIGHT, BUTTON_UNDERLAY);
        roundedFill(graphics, x, y, width, TAB_HEIGHT, hovered ? UiTheme.BUTTON_HOVER : UiTheme.BUTTON);
        if (hovered) {
            roundedOutline(graphics, x, y, width, TAB_HEIGHT, HOVER_OUTLINE);
        }
        int textX = x + (width - font.width(label)) / 2;
        int textY = y + (TAB_HEIGHT - 8) / 2;
        graphics.drawString(font, label, textX, textY, UiTheme.TEXT);
    }

    private static void frame(GuiGraphics graphics, int x, int y, int width, int height, int color) {
        graphics.fill(x, y, x + width, y + 1, color);
        graphics.fill(x, y + height - 1, x + width, y + height, color);
        graphics.fill(x, y + 1, x + 1, y + height - 1, color);
        graphics.fill(x + width - 1, y + 1, x + width, y + height - 1, color);
    }

    private static void roundedFill(GuiGraphics graphics, int x, int y, int width, int height, int color) {
        int r = CORNER_RADIUS;
        graphics.fill(x + r, y, x + width - r, y + height, color);
        graphics.fill(x, y + r, x + r, y + height - r, color);
        graphics.fill(x + width - r, y + r, x + width, y + height - r, color);
        quadrant(graphics, x + r, y + r, color, 0);
        quadrant(graphics, x + width - r, y + r, color, 1);
        quadrant(graphics, x + width - r, y + height - r, color, 2);
        quadrant(graphics, x + r, y + height - r, color, 3);
    }

    private static void quadrant(GuiGraphics graphics, int centerX, int centerY, int color, int quadrant) {
        int r = CORNER_RADIUS;
        for (int dx = 0; dx <= r; dx++) {
            for (int dy = 0; dy <= r; dy++) {
                if (dx * dx + dy * dy <= r * r) {
                    pixel(graphics, corner(centerX, dx, quadrant, true), corner(centerY, dy, quadrant, false), color);
                }
            }
        }
    }

    private static void roundedOutline(GuiGraphics graphics, int x, int y, int width, int height, int color) {
        int r = CORNER_RADIUS;
        graphics.hLine(x + r, x + width - r - 1, y, color);
        graphics.hLine(x + r, x + width - r - 1, y + height - 1, color);
        graphics.vLine(x, y + r, y + height - r - 1, color);
        graphics.vLine(x + width - 1, y + r, y + height - r - 1, color);
        quadrantOutline(graphics, x + r, y + r, color, 0);
        quadrantOutline(graphics, x + width - r, y + r, color, 1);
        quadrantOutline(graphics, x + width - r, y + height - r, color, 2);
        quadrantOutline(graphics, x + r, y + height - r, color, 3);
    }

    private static void quadrantOutline(GuiGraphics graphics, int centerX, int centerY, int color, int quadrant) {
        for (int i = 0; i <= 90; i++) {
            double angle = Math.toRadians(i + quadrant * 90);
            int dx = (int) (Math.cos(angle) * CORNER_RADIUS);
            int dy = (int) (Math.sin(angle) * CORNER_RADIUS);
            pixel(graphics, corner(centerX, dx, quadrant, true), corner(centerY, dy, quadrant, false), color);
        }
    }

    /** Offsets a corner pixel the way the old button did: left/top corners subtract, the others add less one. */
    private static int corner(int centre, int offset, int quadrant, boolean horizontal) {
        boolean subtract = horizontal ? (quadrant == 0 || quadrant == 3) : (quadrant == 0 || quadrant == 1);
        return subtract ? centre - offset : centre + offset - 1;
    }

    private static void pixel(GuiGraphics graphics, int x, int y, int color) {
        graphics.fill(x, y, x + 1, y + 1, color);
    }
}
