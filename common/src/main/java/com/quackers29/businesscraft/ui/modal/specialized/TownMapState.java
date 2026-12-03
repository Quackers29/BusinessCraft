package com.quackers29.businesscraft.ui.modal.specialized;

import com.quackers29.businesscraft.network.packets.ui.TownMapDataResponsePacket.TownMapInfo;
import com.quackers29.businesscraft.network.packets.ui.TownPlatformDataResponsePacket.PlatformInfo;
import com.quackers29.businesscraft.network.packets.ui.TownPlatformDataResponsePacket.TownInfo;
import com.quackers29.businesscraft.ui.theme.UiTheme;
import com.quackers29.businesscraft.ui.util.UiRules;
import net.minecraft.core.BlockPos;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Everything the town map knows: panel layout, camera, the data received from the server, the
 * selection, and the projection and hit tests that follow from them. Holds no GUI objects, so it
 * can be unit tested.
 */
final class TownMapState {

    /** Screen pixels per world block at zoom 1. */
    static final double PIXELS_PER_BLOCK = 0.1;
    static final double MIN_ZOOM = 0.05;
    static final double MAX_ZOOM = 600.0;
    static final double ZOOM_STEP = 1.3;

    static final int BUTTON_ROW_HEIGHT = 20;
    static final int BUTTON_ROW_PAD = 8;
    private static final int GAP_X_TO_HELP = 2;
    private static final int GAP_HELP_TO_BUTTONS = 4;
    private static final int MIN_MAP_GRID_HEIGHT = 24;

    static final int INFO_OFFSET_X = 10;
    static final int INFO_OFFSET_Y = 50;
    static final int INFO_WIDTH = 200;
    static final int INFO_HEIGHT = 60;

    private static final int PLATFORM_MARKER_SLACK = 2;
    private static final int PATH_CLICK_TOLERANCE = 3;

    private final BlockPos currentTownPos;

    // Panel and map grid, in screen pixels
    int panelLeft;
    int panelTop;
    int panelWidth;
    int panelHeight;
    int mapLeft;
    int mapTop;
    int mapRight;
    int mapBottom;

    // Axis gutters and the rows below the grid
    int rightAxisGutter;
    int xAxisBandHeight;
    int xAxisLabelY;
    int zAxisTitleY;
    int buttonRowTop;
    /** Y of the controls help line, or -1 when the panel is too short for it. */
    int controlsHelpY = -1;

    // Camera: the world position shown at the centre of the grid
    private double offsetX;
    private double offsetZ;
    private double zoom = 1.0;

    private Map<UUID, TownMapInfo> towns;
    private TownMapInfo selectedTown;
    private Map<UUID, PlatformInfo> selectedTownPlatforms;
    private PlatformInfo selectedPlatform;
    /** Live town info (including the boundary radius) for the selected town. */
    private TownInfo selectedTownInfo;

    TownMapState(BlockPos currentTownPos) {
        this.currentTownPos = currentTownPos;
        this.towns = UiRules.retainOrEmpty(null);
    }

    // ---- Layout -----------------------------------------------------------

    /**
     * Lays out the panel (top to bottom): title, map grid, X-axis ticks and labels, help line,
     * buttons. Shrinks the grid when vertical space is tight and never grows into the button row.
     *
     * @param coordinateLabelWidth font width of the widest expected coordinate label
     * @param xTitleWidth          font width of the "X" axis title
     */
    void layout(int screenWidth, int screenHeight, int lineHeight, int coordinateLabelWidth, int xTitleWidth) {
        int outerMargin = UiTheme.SPACE_2;
        panelWidth = Math.max(120, screenWidth - outerMargin * 2);
        panelHeight = Math.max(72, screenHeight - outerMargin * 2);
        if (panelWidth > screenWidth - 4) {
            panelWidth = Math.max(80, screenWidth - 4);
        }
        if (panelHeight > screenHeight - 4) {
            panelHeight = Math.max(64, screenHeight - 4);
        }
        panelLeft = (screenWidth - panelWidth) / 2;
        panelTop = (screenHeight - panelHeight) / 2;

        int leftAxisGutter = 8 + coordinateLabelWidth;
        rightAxisGutter = 8 + xTitleWidth + 6;
        int topAxisGutter = lineHeight + 4;
        xAxisBandHeight = 5 + 7 + lineHeight;
        int titleAreaHeight = panelHeight <= 100 ? 30 : 42;

        buttonRowTop = panelTop + panelHeight - BUTTON_ROW_PAD - BUTTON_ROW_HEIGHT;
        int stackBottom = buttonRowTop - GAP_HELP_TO_BUTTONS;

        int minHeightForHelp = xAxisBandHeight + MIN_MAP_GRID_HEIGHT + topAxisGutter
                + titleAreaHeight + lineHeight + GAP_X_TO_HELP;
        if (panelHeight < minHeightForHelp) {
            controlsHelpY = -1;
        } else {
            controlsHelpY = stackBottom - lineHeight;
            stackBottom = controlsHelpY - GAP_X_TO_HELP;
        }

        mapBottom = stackBottom - xAxisBandHeight;
        int mapRegionTop = panelTop + titleAreaHeight + topAxisGutter;
        int availableHeight = mapBottom - mapRegionTop;
        int mapHeight = availableHeight < MIN_MAP_GRID_HEIGHT ? Math.max(12, availableHeight) : availableHeight;

        mapTop = mapBottom - mapHeight;
        if (mapTop < mapRegionTop) {
            mapTop = mapRegionTop;
        }
        if (mapBottom <= mapTop) {
            mapBottom = mapTop + MIN_MAP_GRID_HEIGHT;
        }

        int contentWidth = panelWidth - leftAxisGutter - rightAxisGutter;
        int mapWidth = Math.max(20, contentWidth);
        mapLeft = panelLeft + leftAxisGutter + Math.max(0, (contentWidth - mapWidth) / 2);
        mapRight = mapLeft + mapWidth;

        xAxisLabelY = mapBottom + 7;
        zAxisTitleY = panelTop + titleAreaHeight + 2;
    }

    int mapCenterX() {
        return (mapLeft + mapRight) / 2;
    }

    int mapCenterY() {
        return (mapTop + mapBottom) / 2;
    }

    // ---- Camera and projection -------------------------------------------

    double offsetX() {
        return offsetX;
    }

    double offsetZ() {
        return offsetZ;
    }

    double zoom() {
        return zoom;
    }

    /** Sets the zoom, clamped to the supported range. */
    void setZoom(double newZoom) {
        zoom = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, newZoom));
    }

    void zoomBy(double scrollDelta) {
        setZoom(zoom * (scrollDelta > 0 ? ZOOM_STEP : 1.0 / ZOOM_STEP));
    }

    /** Moves the map with a drag of the given screen distance. */
    void pan(double screenDx, double screenDy) {
        offsetX -= screenDx / pixelsPerBlock();
        offsetZ -= screenDy / pixelsPerBlock();
    }

    /** Centres the camera on the current town and drops any selection. */
    void recenter() {
        if (currentTownPos != null) {
            offsetX = currentTownPos.getX();
            offsetZ = currentTownPos.getZ();
            clearSelection();
        }
    }

    private double pixelsPerBlock() {
        return zoom * PIXELS_PER_BLOCK;
    }

    int worldToScreenX(double worldX) {
        return (int) (mapCenterX() + (worldX - offsetX) * pixelsPerBlock());
    }

    int worldToScreenZ(double worldZ) {
        return (int) (mapCenterY() + (worldZ - offsetZ) * pixelsPerBlock());
    }

    /** A length in world blocks as screen pixels. */
    int blocksToPixels(int blocks) {
        return (int) (blocks * pixelsPerBlock());
    }

    double viewWidthInBlocks() {
        return (mapRight - mapLeft) / pixelsPerBlock();
    }

    double viewHeightInBlocks() {
        return (mapBottom - mapTop) / pixelsPerBlock();
    }

    /** World spacing of the reference grid at the current zoom. */
    int gridSpacing() {
        if (zoom >= 400.0) {
            return 1;
        } else if (zoom >= 200.0) {
            return 2;
        } else if (zoom >= 100.0) {
            return 3;
        } else if (zoom >= 20.0) {
            return 5;
        } else if (zoom >= 10.0) {
            return 10;
        } else if (zoom >= 5.0) {
            return 25;
        } else if (zoom >= 2.0) {
            return 50;
        } else if (zoom >= 1.0) {
            return 100;
        } else if (zoom >= 0.5) {
            return 200;
        }
        return 500;
    }

    int townMarkerSize() {
        if (zoom >= 400.0) {
            return 24;
        } else if (zoom >= 200.0) {
            return 20;
        } else if (zoom >= 100.0) {
            return 18;
        } else if (zoom >= 50.0) {
            return 16;
        } else if (zoom >= 15.0) {
            return 12;
        } else if (zoom >= 8.0) {
            return 10;
        } else if (zoom >= 3.0) {
            return 8;
        } else if (zoom >= 1.0) {
            return 6;
        } else if (zoom >= 0.3) {
            return 4;
        }
        return 3;
    }

    /** Half the side of a platform end marker. */
    int platformMarkerSize() {
        return Math.max(1, (int) (2 * Math.min(zoom / 10.0, 2.0)));
    }

    /**
     * World spacing of the axis labels: a round number giving about seven labels along the longer
     * of the primary axis and a share of the other one.
     */
    static int coordinateSpacing(double primaryAxisBlocks, double otherAxisBlocks) {
        double target = Math.max(primaryAxisBlocks, otherAxisBlocks * 0.35) / 7.0;
        for (int spacing : new int[] { 5, 10, 25, 50, 100, 250, 500, 1000, 2500, 5000, 10000 }) {
            if (target <= spacing) {
                return spacing;
            }
        }
        return (int) Math.pow(10, Math.ceil(Math.log10(target)));
    }

    // ---- Geometry ---------------------------------------------------------

    boolean isPointInMap(int x, int y) {
        return x >= mapLeft && x <= mapRight && y >= mapTop && y <= mapBottom;
    }

    /** Keeps a point at least {@code margin} pixels inside the grid. Returns {@code {x, y}}. */
    int[] clampToMap(int x, int y, int margin) {
        return new int[] {
                Math.max(mapLeft + margin, Math.min(mapRight - margin, x)),
                Math.max(mapTop + margin, Math.min(mapBottom - margin, y))
        };
    }

    boolean isCurrentTown(TownMapInfo town) {
        return currentTownPos != null && town.position.equals(currentTownPos);
    }

    boolean isTownWithinMap(TownMapInfo town) {
        return isPointInMap(worldToScreenX(town.position.getX()), worldToScreenZ(town.position.getZ()));
    }

    /**
     * Where a town marker is drawn and clicked: its projected position inside the grid, otherwise
     * on the grid edge. The current town stays a whole marker inside the grid. Returns
     * {@code {x, y}}.
     */
    int[] townMarkerPosition(TownMapInfo town) {
        int x = worldToScreenX(town.position.getX());
        int y = worldToScreenZ(town.position.getZ());
        return clampToMap(x, y, isCurrentTown(town) ? townMarkerSize() / 2 : 0);
    }

    TownMapInfo townAt(int x, int y) {
        int reach = townMarkerSize();
        for (TownMapInfo town : towns.values()) {
            int[] marker = townMarkerPosition(town);
            if (Math.abs(x - marker[0]) <= reach && Math.abs(y - marker[1]) <= reach) {
                return town;
            }
        }
        return null;
    }

    /** Whether any part of a platform path may cross the grid. */
    boolean isPathVisible(int x1, int y1, int x2, int y2) {
        return isPointInMap(x1, y1) || isPointInMap(x2, y2)
                || (x1 < mapLeft && x2 > mapRight) || (x1 > mapRight && x2 < mapLeft)
                || (y1 < mapTop && y2 > mapBottom) || (y1 > mapBottom && y2 < mapTop);
    }

    /** The selected town's platform whose end marker or path is under the point. */
    PlatformInfo platformAt(int x, int y) {
        if (selectedTown == null || selectedTownPlatforms == null) {
            return null;
        }
        int reach = platformMarkerSize() + PLATFORM_MARKER_SLACK;
        for (PlatformInfo platform : selectedTownPlatforms.values()) {
            // A newly created platform has no path yet
            if (platform.startPos == null || platform.endPos == null) {
                continue;
            }
            int startX = worldToScreenX(platform.startPos.getX());
            int startY = worldToScreenZ(platform.startPos.getZ());
            int endX = worldToScreenX(platform.endPos.getX());
            int endY = worldToScreenZ(platform.endPos.getZ());
            if (!isPathVisible(startX, startY, endX, endY)) {
                continue;
            }
            boolean onStart = isPointInMap(startX, startY)
                    && Math.abs(x - startX) <= reach && Math.abs(y - startY) <= reach;
            boolean onEnd = isPointInMap(endX, endY)
                    && Math.abs(x - endX) <= reach && Math.abs(y - endY) <= reach;
            if (onStart || onEnd || isNearSegment(x, y, startX, startY, endX, endY, PATH_CLICK_TOLERANCE)) {
                return platform;
            }
        }
        return null;
    }

    static boolean isNearSegment(int x, int y, int x1, int y1, int x2, int y2, int tolerance) {
        double dx = x2 - x1;
        double dy = y2 - y1;
        double length = Math.sqrt(dx * dx + dy * dy);
        if (length == 0) {
            return false;
        }
        double distance = Math.abs(dy * x - dx * y + (double) x2 * y1 - (double) y2 * x1) / length;
        double along = ((x - x1) * dx + (y - y1) * dy) / (length * length);
        return distance <= tolerance && along >= 0 && along <= 1;
    }

    /**
     * Cohen-Sutherland clipping of a line to the grid. Returns {@code {x1, y1, x2, y2}}, or null
     * when the line lies entirely outside. Intersections use long products: at high zoom the
     * projected coordinates are large enough to overflow int.
     */
    int[] clipToMap(int x1, int y1, int x2, int y2) {
        int code1 = outcode(x1, y1);
        int code2 = outcode(x2, y2);
        while (true) {
            if ((code1 | code2) == 0) {
                return new int[] { x1, y1, x2, y2 };
            }
            if ((code1 & code2) != 0) {
                return null;
            }
            int out = code1 != 0 ? code1 : code2;
            int x;
            int y;
            if ((out & 8) != 0) { // Top
                x = x1 + (int) ((long) (x2 - x1) * (mapTop - y1) / (y2 - y1));
                y = mapTop;
            } else if ((out & 4) != 0) { // Bottom
                x = x1 + (int) ((long) (x2 - x1) * (mapBottom - y1) / (y2 - y1));
                y = mapBottom;
            } else if ((out & 2) != 0) { // Right
                y = y1 + (int) ((long) (y2 - y1) * (mapRight - x1) / (x2 - x1));
                x = mapRight;
            } else { // Left
                y = y1 + (int) ((long) (y2 - y1) * (mapLeft - x1) / (x2 - x1));
                x = mapLeft;
            }
            if (out == code1) {
                x1 = x;
                y1 = y;
                code1 = outcode(x1, y1);
            } else {
                x2 = x;
                y2 = y;
                code2 = outcode(x2, y2);
            }
        }
    }

    private int outcode(int x, int y) {
        int code = 0;
        if (x < mapLeft) {
            code |= 1;
        }
        if (x > mapRight) {
            code |= 2;
        }
        if (y < mapTop) {
            code |= 8;
        }
        if (y > mapBottom) {
            code |= 4;
        }
        return code;
    }

    /** Whether something at these pixels would sit under the selection info box. */
    boolean isCoveredByInfo(int left, int right, int y) {
        int infoLeft = panelLeft + INFO_OFFSET_X;
        int infoTop = panelTop + INFO_OFFSET_Y;
        return selectedTown != null
                && y >= infoTop && y <= infoTop + INFO_HEIGHT
                && right >= infoLeft && left <= infoLeft + INFO_WIDTH;
    }

    // ---- Data and selection ----------------------------------------------

    BlockPos currentTownPos() {
        return currentTownPos;
    }

    Map<UUID, TownMapInfo> towns() {
        return towns;
    }

    void setTowns(Map<UUID, TownMapInfo> newTowns) {
        towns = newTowns != null ? new HashMap<>(newTowns) : new HashMap<>();
    }

    TownMapInfo selectedTown() {
        return selectedTown;
    }

    Map<UUID, PlatformInfo> selectedTownPlatforms() {
        return selectedTownPlatforms;
    }

    PlatformInfo selectedPlatform() {
        return selectedPlatform;
    }

    TownInfo selectedTownInfo() {
        return selectedTownInfo;
    }

    /** Selects a town. Platform data belonging to a previously selected town is dropped. */
    void selectTown(TownMapInfo town) {
        if (selectedTown == null || !selectedTown.id.equals(town.id)) {
            clearSelection();
        }
        selectedTown = town;
    }

    void selectPlatform(PlatformInfo platform) {
        selectedPlatform = platform;
    }

    void clearSelection() {
        selectedTown = null;
        selectedTownPlatforms = null;
        selectedPlatform = null;
        selectedTownInfo = null;
    }

    /** Takes a platform response. Responses for towns that are no longer selected are ignored. */
    void applyPlatforms(UUID townId, Map<UUID, PlatformInfo> platforms) {
        if (selectedTown == null || !selectedTown.id.equals(townId)) {
            return;
        }
        selectedTownPlatforms = new HashMap<>(platforms);
        if (selectedPlatform != null) {
            UUID keep = selectedPlatform.id;
            selectedPlatform = platforms.values().stream()
                    .filter(platform -> platform.id.equals(keep))
                    .findFirst()
                    .orElse(null);
        }
    }

    /** Takes the live town info that arrives with a platform response. */
    void applyTownInfo(UUID townId, TownInfo info) {
        if (selectedTown == null || !selectedTown.id.equals(townId)) {
            selectedPlatform = null;
            return;
        }
        selectedTownInfo = info;
        selectedTown = new TownMapInfo(selectedTown.id, info.name, selectedTown.position,
                info.population, info.touristCount);
        towns.put(townId, selectedTown);
    }
}
