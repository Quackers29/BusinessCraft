package com.quackers29.businesscraft.ui.modal.specialized;

import com.quackers29.businesscraft.network.packets.ui.TownMapDataResponsePacket.TownMapInfo;
import com.quackers29.businesscraft.network.packets.ui.TownPlatformDataResponsePacket.PlatformInfo;
import com.quackers29.businesscraft.network.packets.ui.TownPlatformDataResponsePacket.TownInfo;
import com.quackers29.businesscraft.ui.theme.UiTheme;
import com.quackers29.businesscraft.ui.util.UiLabelLayout;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** Draws the town map from a {@link TownMapState}. Changes nothing in the state. */
final class TownMapRenderer {

    private static final int GRID_COLOR = 0x40AAAAAA;
    private static final int HOVER_COLOR = 0xFFFFFFFF;
    private static final int AXIS_TITLE_COLOR = 0xFFCCCCCC;
    private static final int HELP_COLOR = 0xFFAAAAAA;
    private static final int BOUNDARY_COLOR = 0xFF00FF00; // Matches the in-world boundary
    private static final int BOUNDARY_SEGMENTS = 64;
    private static final int PLATFORM_NAME_BACKGROUND = 0x80000000;
    private static final double PLATFORM_NAME_MIN_ZOOM = 5.0;
    private static final String CONTROLS_HELP = "Drag to pan • Scroll to zoom • Click town for info";

    private final TownMapState state;
    private final List<UiLabelLayout.Rect> townNameBoxes = new ArrayList<>();

    TownMapRenderer(TownMapState state) {
        this.state = state;
    }

    /** Draws the panel and everything in it. Buttons are drawn by the screen afterwards. */
    void render(GuiGraphics graphics, Font font, Component title, int mouseX, int mouseY) {
        drawBox(graphics, state.panelLeft, state.panelTop, state.panelWidth, state.panelHeight, UiTheme.PANEL);
        drawTitle(graphics, font, title);
        drawMap(graphics, font, mouseX, mouseY);
        drawSelectionInfo(graphics, font);
        drawControlsHelp(graphics, font);
    }

    private static void drawBox(GuiGraphics graphics, int x, int y, int width, int height, int fill) {
        graphics.fill(x, y, x + width, y + height, fill);
        drawOutline(graphics, x, y, x + width - 1, y + height - 1, UiTheme.BORDER);
    }

    private static void drawOutline(GuiGraphics graphics, int left, int top, int right, int bottom, int color) {
        graphics.hLine(left, right, top, color);
        graphics.hLine(left, right, bottom, color);
        graphics.vLine(left, top, bottom, color);
        graphics.vLine(right, top, bottom, color);
    }

    private void drawTitle(GuiGraphics graphics, Font font, Component title) {
        graphics.drawCenteredString(font, title, state.panelLeft + state.panelWidth / 2, state.panelTop + 15,
                UiTheme.GOLD);
        graphics.hLine(state.panelLeft + 20, state.panelLeft + state.panelWidth - 20, state.panelTop + 35,
                UiTheme.BORDER);
    }

    private void drawMap(GuiGraphics graphics, Font font, int mouseX, int mouseY) {
        drawBox(graphics, state.mapLeft, state.mapTop, state.mapRight - state.mapLeft,
                state.mapBottom - state.mapTop, UiTheme.SECTION);
        drawCompass(graphics, font);
        drawGrid(graphics);
        drawTowns(graphics, font, mouseX, mouseY);
        drawSelectedTownPlatforms(graphics, font);
        drawCurrentPosition(graphics);
        drawCoordinateMarkers(graphics, font);
    }

    private void drawCompass(GuiGraphics graphics, Font font) {
        int x = state.panelLeft + state.panelWidth - 40;
        int y = state.panelTop + 60;
        graphics.drawString(font, "N", x, y, UiTheme.GOLD);
        graphics.vLine(x + 5, y - 10, y - 2, UiTheme.GOLD);
        graphics.hLine(x + 3, x + 7, y - 10, UiTheme.GOLD);
        graphics.hLine(x + 4, x + 6, y - 9, UiTheme.GOLD);
    }

    private void drawGrid(GuiGraphics graphics) {
        int spacing = state.gridSpacing();
        double halfWidth = state.viewWidthInBlocks() / 2;
        double halfHeight = state.viewHeightInBlocks() / 2;

        int startX = ((int) (state.offsetX() - halfWidth) / spacing) * spacing;
        for (int worldX = startX; worldX <= state.offsetX() + halfWidth; worldX += spacing) {
            int x = state.worldToScreenX(worldX);
            if (x >= state.mapLeft && x <= state.mapRight) {
                graphics.vLine(x, state.mapTop, state.mapBottom, GRID_COLOR);
            }
        }

        int startZ = ((int) (state.offsetZ() - halfHeight) / spacing) * spacing;
        for (int worldZ = startZ; worldZ <= state.offsetZ() + halfHeight; worldZ += spacing) {
            int y = state.worldToScreenZ(worldZ);
            if (y >= state.mapTop && y <= state.mapBottom) {
                graphics.hLine(state.mapLeft, state.mapRight, y, GRID_COLOR);
            }
        }
    }

    private void drawCoordinateMarkers(GuiGraphics graphics, Font font) {
        double viewWidth = state.viewWidthInBlocks();
        double viewHeight = state.viewHeightInBlocks();
        int spacingX = TownMapState.coordinateSpacing(viewWidth, viewHeight);
        int spacingZ = TownMapState.coordinateSpacing(viewHeight, viewWidth);

        // X axis, below the grid
        int startX = (int) (Math.floor((state.offsetX() - viewWidth / 2) / spacingX) * spacingX);
        for (int worldX = startX; worldX <= state.offsetX() + viewWidth / 2; worldX += spacingX) {
            int x = state.worldToScreenX(worldX);
            if (x >= state.mapLeft && x <= state.mapRight) {
                graphics.vLine(x, state.mapBottom, state.mapBottom + 5, UiTheme.BORDER);
                String label = String.valueOf(worldX);
                graphics.drawString(font, label, x - font.width(label) / 2, state.xAxisLabelY, UiTheme.TEXT);
            }
        }

        // Z axis, left of the grid, with the first and last values pinned to the north and south edges
        int startZ = (int) (Math.floor((state.offsetZ() - viewHeight / 2) / spacingZ) * spacingZ);
        int endZ = (int) (Math.floor((state.offsetZ() + viewHeight / 2) / spacingZ) * spacingZ);
        for (int worldZ = startZ; worldZ <= endZ; worldZ += spacingZ) {
            drawZAxisTick(graphics, font, worldZ, -1);
        }
        if (startZ != endZ) {
            drawZAxisTick(graphics, font, startZ, state.mapTop);
            drawZAxisTick(graphics, font, endZ, state.mapBottom - font.lineHeight);
        }

        int xTitleX = state.panelLeft + state.panelWidth - state.rightAxisGutter
                + (state.rightAxisGutter - font.width("X")) / 2;
        graphics.drawString(font, "X", xTitleX, state.xAxisLabelY, AXIS_TITLE_COLOR);

        int zTitleX = state.mapLeft - 15;
        if (!state.isCoveredByInfo(zTitleX, zTitleX + font.width("Z"), state.zAxisTitleY)
                && zTitleX >= state.panelLeft + 2) {
            graphics.drawString(font, "Z", zTitleX, state.zAxisTitleY, AXIS_TITLE_COLOR);
        }
    }

    /** Draws one Z-axis tick and label. A {@code forcedLabelY} of 0 or more pins the label there. */
    private void drawZAxisTick(GuiGraphics graphics, Font font, int worldZ, int forcedLabelY) {
        int y = state.worldToScreenZ(worldZ);
        int top = state.mapTop;
        int bottom = state.mapBottom;
        if (forcedLabelY < 0 && (y < top - font.lineHeight || y > bottom + font.lineHeight)) {
            return;
        }
        if (state.isCoveredByInfo(state.mapLeft - 50, state.mapLeft, y)) {
            return;
        }

        String label = String.valueOf(worldZ);
        int labelX = Math.max(state.panelLeft + 2, state.mapLeft - font.width(label) - 7);
        int labelY;
        if (forcedLabelY >= 0) {
            labelY = forcedLabelY;
        } else if (y <= top + 2) {
            labelY = top;
        } else if (y >= bottom - 2) {
            labelY = bottom - font.lineHeight;
        } else {
            labelY = Math.max(state.zAxisTitleY + font.lineHeight + 1, y - font.lineHeight / 2);
        }
        if (labelY + font.lineHeight > bottom + state.xAxisBandHeight || labelY < state.panelTop) {
            return;
        }

        graphics.hLine(state.mapLeft - 5, state.mapLeft, Math.max(top, Math.min(bottom, y)), UiTheme.BORDER);
        graphics.drawString(font, label, labelX, labelY, UiTheme.TEXT);
    }

    private void drawTowns(GuiGraphics graphics, Font font, int mouseX, int mouseY) {
        townNameBoxes.clear();
        for (TownMapInfo town : state.towns().values()) {
            drawTown(graphics, font, town, mouseX, mouseY);
        }
    }

    private void drawTown(GuiGraphics graphics, Font font, TownMapInfo town, int mouseX, int mouseY) {
        boolean current = state.isCurrentTown(town);
        boolean within = state.isTownWithinMap(town);
        int[] marker = state.townMarkerPosition(town);
        int x = marker[0];
        int y = marker[1];
        int size = state.townMarkerSize();

        int color = UiTheme.ON_BG;
        if (town == state.selectedTown()) {
            color = UiTheme.AQUA;
        } else if (current) {
            color = UiTheme.GOLD;
        }

        if (!within && !current) {
            drawEdgeIndicator(graphics, x, y, town, (color & 0x00FFFFFF) | 0x80000000, size);
        } else {
            graphics.fill(x - size / 2, y - size / 2, x + size / 2, y + size / 2, color);
            if (within) {
                drawTownName(graphics, font, town, size);
            }
        }

        if (Math.abs(mouseX - x) <= size && Math.abs(mouseY - y) <= size) {
            int[] topLeft = { x - size - 1, y - size - 1 };
            int[] bottomRight = { x + size + 1, y + size + 1 };
            if (current) {
                topLeft = state.clampToMap(topLeft[0], topLeft[1], 0);
                bottomRight = state.clampToMap(bottomRight[0], bottomRight[1], 0);
            }
            drawOutline(graphics, topLeft[0], topLeft[1], bottomRight[0], bottomRight[1], HOVER_COLOR);
        }
    }

    private void drawTownName(GuiGraphics graphics, Font font, TownMapInfo town, int markerSize) {
        int width = font.width(town.name);
        int x = state.worldToScreenX(town.position.getX()) - width / 2;
        int y = state.worldToScreenZ(town.position.getZ()) - markerSize / 2 - 12;
        int[] placed = UiLabelLayout.place(x, y, Math.max(width, 8), Math.max(font.lineHeight, 9), townNameBoxes);
        if (!state.isCoveredByInfo(placed[0], placed[0] + width, placed[1])) {
            graphics.drawString(font, town.name, placed[0], placed[1], UiTheme.TEXT, false);
        }
    }

    /** A small square on the grid edge with a nub pointing towards an off-map town. */
    private void drawEdgeIndicator(GuiGraphics graphics, int x, int y, TownMapInfo town, int color, int size) {
        int dx = state.worldToScreenX(town.position.getX()) - x;
        int dy = state.worldToScreenZ(town.position.getZ()) - y;
        if (dx == 0 && dy == 0) {
            return;
        }
        graphics.fill(x - size / 3, y - size / 3, x + size / 3, y + size / 3, color);
        int arrow = size / 4;
        if (Math.abs(dx) > Math.abs(dy)) {
            int direction = dx > 0 ? 1 : -1;
            graphics.fill(x + direction * arrow, y - arrow / 2,
                    x + direction * arrow + direction * arrow / 2, y + arrow / 2, color);
        } else {
            int direction = dy > 0 ? 1 : -1;
            graphics.fill(x - arrow / 2, y + direction * arrow,
                    x + arrow / 2, y + direction * arrow + direction * arrow / 2, color);
        }
    }

    private void drawSelectedTownPlatforms(GuiGraphics graphics, Font font) {
        if (state.selectedTown() == null || state.selectedTownPlatforms() == null
                || state.selectedTownPlatforms().isEmpty()) {
            return;
        }
        for (PlatformInfo platform : state.selectedTownPlatforms().values()) {
            if (platform.startPos != null && platform.endPos != null) {
                drawPlatform(graphics, font, platform);
            }
        }
        drawSelectedTownBoundary(graphics);
    }

    private void drawPlatform(GuiGraphics graphics, Font font, PlatformInfo platform) {
        int startX = state.worldToScreenX(platform.startPos.getX());
        int startY = state.worldToScreenZ(platform.startPos.getZ());
        int endX = state.worldToScreenX(platform.endPos.getX());
        int endY = state.worldToScreenZ(platform.endPos.getZ());
        if (!state.isPathVisible(startX, startY, endX, endY)) {
            return;
        }

        boolean selected = state.selectedPlatform() != null && state.selectedPlatform().id.equals(platform.id);
        int pathColor;
        int markerColor;
        if (selected) {
            pathColor = 0xFFFFFF00;
            markerColor = 0xFFFFAA00;
        } else {
            pathColor = platform.enabled ? 0xFF00FF00 : 0xFFFF0000;
            markerColor = platform.enabled ? 0xFF00AA00 : 0xFFAA0000;
        }

        drawClippedLine(graphics, startX, startY, endX, endY, pathColor);
        int size = state.platformMarkerSize();
        drawPlatformMarker(graphics, startX, startY, size, markerColor, selected);
        drawPlatformMarker(graphics, endX, endY, size, markerColor, selected);

        if (state.zoom() >= PLATFORM_NAME_MIN_ZOOM && state.isPointInMap(startX, startY)) {
            int width = font.width(platform.name);
            int x = Math.max(state.mapLeft, Math.min(state.mapRight - width, startX - width / 2));
            int y = Math.max(state.mapTop, Math.min(state.mapBottom - 10, startY - size - 12));
            if (!state.isCoveredByInfo(x, x + width, y)) {
                graphics.fill(x - 2, y - 1, x + width + 2, y + 9, PLATFORM_NAME_BACKGROUND);
                graphics.drawString(font, platform.name, x, y, UiTheme.TEXT);
            }
        }
    }

    private void drawPlatformMarker(GuiGraphics graphics, int x, int y, int size, int color, boolean selected) {
        if (!state.isPointInMap(x, y)) {
            return;
        }
        graphics.fill(x - size, y - size, x + size, y + size, color);
        if (selected) {
            int ring = size + 2;
            drawOutline(graphics, x - ring, y - ring, x + ring, y + ring, HOVER_COLOR);
        }
    }

    /** The boundary only shows once the live town info for the selected town has arrived. */
    private void drawSelectedTownBoundary(GuiGraphics graphics) {
        TownInfo info = state.selectedTownInfo();
        if (info == null || info.boundaryRadius <= 0) {
            return;
        }
        BlockPos center = state.selectedTown().position;
        int centerX = state.worldToScreenX(center.getX());
        int centerY = state.worldToScreenZ(center.getZ());
        int radius = state.blocksToPixels(info.boundaryRadius);
        double step = 2 * Math.PI / BOUNDARY_SEGMENTS;
        for (int i = 0; i < BOUNDARY_SEGMENTS; i++) {
            drawClippedLine(graphics,
                    centerX + (int) (Math.cos(i * step) * radius),
                    centerY + (int) (Math.sin(i * step) * radius),
                    centerX + (int) (Math.cos((i + 1) * step) * radius),
                    centerY + (int) (Math.sin((i + 1) * step) * radius),
                    BOUNDARY_COLOR);
        }
    }

    private void drawClippedLine(GuiGraphics graphics, int x1, int y1, int x2, int y2, int color) {
        int[] line = state.clipToMap(x1, y1, x2, y2);
        if (line == null) {
            return;
        }
        int steps = Math.max(Math.abs(line[2] - line[0]), Math.abs(line[3] - line[1]));
        if (steps == 0) {
            return;
        }
        for (int i = 0; i <= steps; i++) {
            int x = line[0] + (line[2] - line[0]) * i / steps;
            int y = line[1] + (line[3] - line[1]) * i / steps;
            graphics.fill(x, y, x + 1, y + 1, color);
        }
    }

    private void drawCurrentPosition(GuiGraphics graphics) {
        BlockPos pos = state.currentTownPos();
        if (pos == null) {
            return;
        }
        int size = 4;
        int[] at = state.clampToMap(state.worldToScreenX(pos.getX()), state.worldToScreenZ(pos.getZ()), size);
        graphics.fill(at[0] - size, at[1] - size, at[0] + size, at[1] + size, UiTheme.GOLD);
        drawOutline(graphics, at[0] - size - 1, at[1] - size - 1, at[0] + size, at[1] + size, UiTheme.TEXT);
    }

    private void drawSelectionInfo(GuiGraphics graphics, Font font) {
        TownMapInfo town = state.selectedTown();
        BlockPos currentPos = state.currentTownPos();
        if (town == null || currentPos == null) {
            return;
        }
        int x = state.panelLeft + TownMapState.INFO_OFFSET_X;
        int y = state.panelTop + TownMapState.INFO_OFFSET_Y;
        drawBox(graphics, x, y, TownMapState.INFO_WIDTH, TownMapState.INFO_HEIGHT, UiTheme.SECTION);

        PlatformInfo platform = state.selectedPlatform();
        String[] lines;
        if (platform != null) {
            lines = new String[] {
                    "Selected: " + platform.name + (platform.enabled ? " (Enabled)" : " (Disabled)"),
                    "Town: " + town.name,
                    "Start Pos: " + describe(platform.startPos),
                    "End Pos: " + describe(platform.endPos)
            };
        } else {
            lines = new String[] {
                    "Selected: " + town.name,
                    String.format("Distance: %.1f blocks", Math.sqrt(currentPos.distSqr(town.position))),
                    String.format("Position: X %d, Z %d", town.position.getX(), town.position.getZ()),
                    "Population: " + town.population
            };
        }
        for (int i = 0; i < lines.length; i++) {
            graphics.drawString(font, lines[i], x + 5, y + 8 + i * 12, UiTheme.TEXT);
        }
    }

    private static String describe(BlockPos pos) {
        return String.format("%d, %d, %d", pos.getX(), pos.getY(), pos.getZ());
    }

    private void drawControlsHelp(GuiGraphics graphics, Font font) {
        if (state.controlsHelpY < 0) {
            return;
        }
        graphics.drawString(font, CONTROLS_HELP,
                state.panelLeft + state.panelWidth / 2 - font.width(CONTROLS_HELP) / 2,
                state.controlsHelpY, HELP_COLOR);
    }
}
