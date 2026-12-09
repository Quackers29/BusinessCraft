package com.quackers29.businesscraft.ui.screens.town;

import com.quackers29.businesscraft.ui.theme.UiTheme;
import com.quackers29.businesscraft.ui.util.UiRules;
import com.quackers29.businesscraft.ui.util.UiTextWrap;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;

/**
 * A framed, scrollable list of "Label: value" rows. A value that fits beside
 * its label stays on one line; anything longer wraps under the label across
 * the full width. Keeps its scroll position between frames and refreshes.
 */
public final class LabelValueList {
    static final int PAD = 8;
    static final int SCROLL_STEP = 12;

    public record Row(String key, String value, List<String> lines, boolean beside, int height, String tooltip) {
    }

    /** Rows and scroll limits for one size of list. */
    public record Layout(List<Row> rows, int innerWidth, int labelCap, int viewTop, int viewHeight,
            int contentHeight) {
        public int maxScroll() {
            return Math.max(0, contentHeight - viewHeight);
        }
    }

    private int scroll;
    private Layout lastLayout;

    /** Pure layout: no drawing, so it can be tested without a game. */
    public static Layout layout(Map<String, String> data, Map<String, String> tooltips, int width, int height,
            ToIntFunction<String> measure, int lineHeight) {
        int innerWidth = Math.max(8, width - PAD * 2 - 6);
        int viewHeight = Math.max(lineHeight, height - 12);
        int labelCap = (int) (innerWidth * 0.46f);
        List<Row> rows = new ArrayList<>();
        int contentHeight = 0;
        for (Map.Entry<String, String> entry : data.entrySet()) {
            String key = entry.getKey() == null ? "" : entry.getKey();
            String value = entry.getValue() == null ? "" : entry.getValue();
            String tooltip = tooltips != null ? tooltips.get(entry.getKey()) : null;
            int valueRoom = Math.max(8, innerWidth - Math.min(measure.applyAsInt(key) + 6, labelCap) - 4);
            boolean beside = measure.applyAsInt(key) <= labelCap && measure.applyAsInt(value) <= valueRoom;
            List<String> lines = beside ? List.of(value) : UiTextWrap.wrap(value, innerWidth, measure);
            int rowHeight = beside
                    ? lineHeight + 4
                    : lineHeight + 2 + lines.size() * (lineHeight + 1) + 3;
            rows.add(new Row(key, value, lines, beside, rowHeight, tooltip));
            contentHeight += rowHeight;
        }
        return new Layout(rows, innerWidth, labelCap, 6, viewHeight, contentHeight);
    }

    public static int clampScroll(int scroll, Layout layout) {
        return Math.max(0, Math.min(scroll, layout.maxScroll()));
    }

    public int scroll() {
        return scroll;
    }

    public void render(GuiGraphics graphics, Font font, int x, int y, int width, int height,
            Map<String, String> data, Map<String, String> tooltips, int mouseX, int mouseY) {
        graphics.fill(x, y, x + width, y + height, UiTheme.PANEL);
        graphics.hLine(x, x + width - 1, y, UiTheme.BORDER);
        graphics.hLine(x, x + width - 1, y + height - 1, UiTheme.BORDER);
        graphics.vLine(x, y, y + height - 1, UiTheme.BORDER);
        graphics.vLine(x + width - 1, y, y + height - 1, UiTheme.BORDER);

        Layout layout = layout(data, tooltips, width, height, font::width, font.lineHeight);
        lastLayout = layout;
        scroll = clampScroll(scroll, layout);
        int viewTop = y + layout.viewTop();
        int viewHeight = layout.viewHeight();

        graphics.enableScissor(x + 2, viewTop, x + width - 2, viewTop + viewHeight);
        int cursor = viewTop - scroll;
        String hovered = null;
        for (Row row : layout.rows()) {
            int rowBottom = cursor + row.height();
            boolean over = mouseX >= x && mouseX < x + width && mouseY >= cursor && mouseY < rowBottom
                    && UiRules.inViewport(mouseY, viewTop, viewHeight);
            if (over && row.tooltip() != null) {
                hovered = row.tooltip();
            }
            if (rowBottom > viewTop && cursor < viewTop + viewHeight) {
                graphics.drawString(font, row.key(), x + PAD, cursor, UiTheme.TEXT, false);
                if (row.beside()) {
                    int valueX = x + PAD + Math.min(font.width(row.key()) + 6, layout.labelCap());
                    graphics.drawString(font, row.value(), valueX, cursor, UiTheme.AQUA, false);
                } else {
                    int lineY = cursor + font.lineHeight + 2;
                    for (String line : row.lines()) {
                        graphics.drawString(font, line, x + PAD, lineY, UiTheme.AQUA, false);
                        lineY += font.lineHeight + 1;
                    }
                }
            }
            cursor += row.height();
        }
        graphics.disableScissor();

        int maxScroll = layout.maxScroll();
        if (maxScroll > 0) {
            int trackX = x + width - 6;
            int thumbHeight = Math.max(8, viewHeight * viewHeight / layout.contentHeight());
            int thumbY = viewTop + (int) ((viewHeight - thumbHeight) * (scroll / (float) maxScroll));
            graphics.fill(trackX, viewTop, trackX + 3, viewTop + viewHeight, UiTheme.TRACK);
            graphics.fill(trackX, thumbY, trackX + 3, thumbY + thumbHeight, UiTheme.BORDER);
        }
        if (hovered != null) {
            graphics.renderTooltip(font, Component.literal(hovered), mouseX, mouseY);
        }
    }

    /** Scrolls by whole steps; false when the list has nothing to scroll. */
    public boolean mouseScrolled(double delta) {
        if (lastLayout == null || lastLayout.maxScroll() == 0) {
            return false;
        }
        scroll = (int) Math.max(0, Math.min(lastLayout.maxScroll(), scroll - delta * SCROLL_STEP));
        return true;
    }
}
