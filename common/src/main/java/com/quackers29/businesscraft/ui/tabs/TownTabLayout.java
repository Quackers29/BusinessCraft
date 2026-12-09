package com.quackers29.businesscraft.ui.tabs;

import com.quackers29.businesscraft.ui.theme.UiTheme;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/**
 * Where tab content sits inside the content frame, and the shared pieces every
 * tab draws. The numbers match the old retained layout: 10 px padding, and 30 px
 * kept below the content for a header row (only Production uses the header).
 */
public final class TownTabLayout {
    public static final int PADDING = 10;
    public static final int HEADER_HEIGHT = 12;
    public static final int HEADER_GAP = 10;
    /** Room kept for a header in every tab, header or not. */
    public static final int HEADER_ROOM = 30;
    /** Dim fill under each content block. */
    public static final int CONTENT_DIM = 0x80000000;

    private TownTabLayout() {
    }

    /** The content block of a tab without a header. */
    public static TownTab.Area content(TownTab.Area area) {
        return new TownTab.Area(area.x() + PADDING, area.y() + PADDING,
                area.width() - PADDING * 2, area.height() - PADDING * 2 - HEADER_ROOM);
    }

    /** The header row of a tab that has one. */
    public static TownTab.Area header(TownTab.Area area) {
        return new TownTab.Area(area.x() + PADDING, area.y() + PADDING, area.width() - PADDING * 2, HEADER_HEIGHT);
    }

    /** The content block of a tab with a header: same size, below the header. */
    public static TownTab.Area contentBelowHeader(TownTab.Area area) {
        TownTab.Area content = content(area);
        return new TownTab.Area(content.x(), content.y() + HEADER_HEIGHT + HEADER_GAP, content.width(),
                content.height());
    }

    public static void dim(GuiGraphics graphics, TownTab.Area block) {
        graphics.fill(block.x(), block.y(), block.x() + block.width(), block.y() + block.height(), CONTENT_DIM);
    }

    /** Centred aqua header text on its dimmed row. */
    public static void renderHeader(GuiGraphics graphics, Font font, TownTab.Area header, String text) {
        dim(graphics, header);
        int textX = header.x() + header.width() / 2 - font.width(text) / 2;
        graphics.drawString(font, text, textX, header.y(), UiTheme.AQUA, true);
    }
}
