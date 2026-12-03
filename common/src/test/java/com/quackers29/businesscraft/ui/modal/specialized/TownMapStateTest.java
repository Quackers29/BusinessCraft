package com.quackers29.businesscraft.ui.modal.specialized;

import com.quackers29.businesscraft.network.packets.ui.TownMapDataResponsePacket.TownMapInfo;
import com.quackers29.businesscraft.network.packets.ui.TownPlatformDataResponsePacket;
import com.quackers29.businesscraft.network.packets.ui.TownPlatformDataResponsePacket.PlatformInfo;
import com.quackers29.businesscraft.network.packets.ui.TownPlatformDataResponsePacket.TownInfo;
import com.quackers29.businesscraft.platform.DestinationMode;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TownMapStateTest {

    private static final BlockPos HOME = new BlockPos(1000, 64, -500);

    static TownMapState laidOut() {
        TownMapState state = new TownMapState(HOME);
        state.layout(480, 270, 9, 36, 6);
        state.recenter();
        return state;
    }

    static TownMapInfo town(String name, BlockPos pos) {
        return new TownMapInfo(UUID.randomUUID(), name, pos, 7, 0);
    }

    static PlatformInfo platform(String name, BlockPos start, BlockPos end) {
        return new PlatformInfo(UUID.randomUUID(), name, true, start, end, Set.of(), 3, 3, null,
                DestinationMode.AUTO);
    }

    static Map<UUID, TownMapInfo> byId(TownMapInfo... towns) {
        Map<UUID, TownMapInfo> map = new LinkedHashMap<>();
        for (TownMapInfo town : towns) {
            map.put(town.id, town);
        }
        return map;
    }

    private static Map<UUID, PlatformInfo> byId(PlatformInfo... platforms) {
        Map<UUID, PlatformInfo> map = new LinkedHashMap<>();
        for (PlatformInfo platform : platforms) {
            map.put(platform.id, platform);
        }
        return map;
    }

    @Test
    void layout_stacksGridAxisHelpAndButtonsInsideThePanel() {
        TownMapState state = laidOut();
        assertTrue(state.mapLeft > state.panelLeft && state.mapRight < state.panelLeft + state.panelWidth);
        assertTrue(state.mapTop > state.panelTop && state.mapTop < state.mapBottom);
        assertTrue(state.xAxisLabelY + 9 <= state.controlsHelpY);
        assertTrue(state.controlsHelpY + 9 <= state.buttonRowTop);
        assertTrue(state.buttonRowTop + TownMapState.BUTTON_ROW_HEIGHT <= state.panelTop + state.panelHeight);
    }

    @Test
    void layout_shortScreenDropsTheHelpLineAndKeepsTheGridAboveTheButtons() {
        TownMapState state = new TownMapState(HOME);
        state.layout(320, 114, 9, 36, 6);
        assertEquals(-1, state.controlsHelpY);
        assertTrue(state.mapBottom > state.mapTop);
        assertTrue(state.mapBottom + state.xAxisBandHeight <= state.buttonRowTop);
    }

    @Test
    void projection_centresTheCurrentTownAndScalesWithZoom() {
        TownMapState state = laidOut();
        assertEquals(state.mapCenterX(), state.worldToScreenX(HOME.getX()));
        assertEquals(state.mapCenterY(), state.worldToScreenZ(HOME.getZ()));
        assertEquals(state.mapCenterX() + 10, state.worldToScreenX(HOME.getX() + 100));
        state.setZoom(10.0);
        assertEquals(state.mapCenterX() + 100, state.worldToScreenX(HOME.getX() + 100));
        assertEquals(state.mapCenterY() - 100, state.worldToScreenZ(HOME.getZ() - 100));
        assertEquals(64, state.blocksToPixels(64));
    }

    @Test
    void pan_movesTheWorldWithTheCursor() {
        TownMapState state = laidOut();
        state.setZoom(10.0);
        state.pan(25, -40);
        assertEquals(HOME.getX() - 25, state.offsetX(), 1e-9);
        assertEquals(HOME.getZ() + 40, state.offsetZ(), 1e-9);
        assertEquals(state.mapCenterX() + 25, state.worldToScreenX(HOME.getX()));
    }

    @Test
    void zoom_stepsAndClamps() {
        TownMapState state = laidOut();
        state.zoomBy(1);
        assertEquals(1.3, state.zoom(), 1e-9);
        state.zoomBy(-1);
        assertEquals(1.0, state.zoom(), 1e-9);
        state.setZoom(10_000);
        assertEquals(TownMapState.MAX_ZOOM, state.zoom());
        state.setZoom(0);
        assertEquals(TownMapState.MIN_ZOOM, state.zoom());
    }

    @Test
    void spacingAndMarkerSizesFollowZoom() {
        TownMapState state = laidOut();
        assertEquals(100, state.gridSpacing());
        assertEquals(6, state.townMarkerSize());
        assertEquals(1, state.platformMarkerSize());
        state.setZoom(30);
        assertEquals(5, state.gridSpacing());
        assertEquals(12, state.townMarkerSize());
        assertEquals(4, state.platformMarkerSize());
        state.setZoom(0.1);
        assertEquals(500, state.gridSpacing());
        assertEquals(3, state.townMarkerSize());
    }

    @Test
    void coordinateSpacing_picksRoundNumbers() {
        assertEquals(5, TownMapState.coordinateSpacing(10, 10));
        assertEquals(250, TownMapState.coordinateSpacing(1400, 100));
        // The longer other axis widens the spacing of a short axis
        assertEquals(500, TownMapState.coordinateSpacing(100, 8000));
        assertEquals(100_000, TownMapState.coordinateSpacing(150_000, 0));
    }

    @Test
    void offMapTownSitsAndIsClickableOnTheEdge() {
        TownMapState state = laidOut();
        TownMapInfo far = town("Far", HOME.offset(100_000, 0, 0));
        state.setTowns(byId(far));
        assertArrayEquals(new int[] { state.mapRight, state.mapCenterY() }, state.townMarkerPosition(far));
        assertSame(state.towns().get(far.id), state.townAt(state.mapRight - 2, state.mapCenterY()));
        assertNull(state.townAt(state.mapCenterX(), state.mapCenterY()));
    }

    @Test
    void currentTownMarkerStaysWhollyInsideTheGrid() {
        TownMapState state = laidOut();
        TownMapInfo home = town("Home", HOME);
        state.pan(-100_000, 0);
        assertEquals(state.mapLeft + state.townMarkerSize() / 2, state.townMarkerPosition(home)[0]);
    }

    @Test
    void clipToMap_trimsCrossingLinesAndRejectsOutsideOnes() {
        TownMapState state = laidOut();
        int y = state.mapCenterY();
        assertArrayEquals(new int[] { state.mapLeft, y, state.mapRight, y },
                state.clipToMap(state.mapLeft - 50, y, state.mapRight + 50, y));
        assertNull(state.clipToMap(state.mapLeft - 50, y, state.mapLeft - 10, y + 5));
    }

    @Test
    void clipToMap_survivesCoordinatesThatOverflowIntProducts() {
        TownMapState state = laidOut();
        int far = 2_000_000;
        int x = state.mapCenterX();
        int y = state.mapCenterY();
        int[] clipped = state.clipToMap(x - far, y - far, x + far, y + far);
        assertNotNull(clipped);
        assertTrue(state.isPointInMap(clipped[0], clipped[1]));
        assertTrue(state.isPointInMap(clipped[2], clipped[3]));
    }

    @Test
    void platformAt_hitsEndMarkersAndThePathOfTheSelectedTownOnly() {
        TownMapState state = laidOut();
        state.setZoom(10.0);
        TownMapInfo home = town("Home", HOME);
        PlatformInfo line = platform("North", HOME.offset(-40, 0, -30), HOME.offset(40, 0, -30));
        PlatformInfo unset = platform("Unset", null, null);
        int y = state.mapCenterY() - 30;
        assertNull(state.platformAt(state.mapCenterX(), y));

        state.selectTown(home);
        state.applyPlatforms(home.id, byId(unset, line));
        assertSame(line, state.platformAt(state.mapCenterX(), y + 3));
        assertSame(line, state.platformAt(state.mapCenterX() - 40, y - 3));
        assertNull(state.platformAt(state.mapCenterX(), y + 8));
        assertNull(state.platformAt(state.mapCenterX() + 60, y));
    }

    @Test
    void platformResponses_areIgnoredForOtherTownsAndRefreshTheSelection() {
        TownMapState state = laidOut();
        TownMapInfo home = town("Home", HOME);
        PlatformInfo first = platform("A", HOME, HOME.offset(5, 0, 0));
        state.selectTown(home);
        state.applyPlatforms(UUID.randomUUID(), byId(first));
        assertNull(state.selectedTownPlatforms());

        state.applyPlatforms(home.id, byId(first));
        state.selectPlatform(first);
        PlatformInfo renamed = new PlatformInfo(first.id, "B", false, first.startPos, first.endPos, Set.of(), 3, 3,
                null, DestinationMode.AUTO);
        state.applyPlatforms(home.id, byId(renamed));
        assertSame(renamed, state.selectedPlatform());

        state.applyPlatforms(home.id, Map.of());
        assertNull(state.selectedPlatform());
    }

    @Test
    void townInfo_updatesTheSelectedTownAndItsListEntry() {
        TownMapState state = laidOut();
        TownMapInfo home = town("Home", HOME);
        state.setTowns(byId(home));
        state.selectTown(home);
        TownInfo info = new TownPlatformDataResponsePacket.TownInfo("Renamed", 12, 3, 40);
        state.applyTownInfo(home.id, info);
        assertSame(info, state.selectedTownInfo());
        assertEquals("Renamed", state.selectedTown().name);
        assertEquals(12, state.towns().get(home.id).population);
        assertEquals(HOME, state.selectedTown().position);
    }

    @Test
    void selectingAnotherTownDropsThePreviousTownsData() {
        TownMapState state = laidOut();
        TownMapInfo home = town("Home", HOME);
        state.selectTown(home);
        state.applyPlatforms(home.id, byId(platform("A", HOME, HOME)));
        state.applyTownInfo(home.id, new TownInfo("Home", 1, 0, 10));
        state.selectTown(state.selectedTown());
        assertNotNull(state.selectedTownPlatforms());

        state.selectTown(town("Other", HOME.offset(50, 0, 0)));
        assertNull(state.selectedTownPlatforms());
        assertNull(state.selectedTownInfo());
    }

    @Test
    void recenter_returnsHomeAndClearsTheWholeSelection() {
        TownMapState state = laidOut();
        TownMapInfo home = town("Home", HOME);
        PlatformInfo only = platform("A", HOME, HOME);
        state.selectTown(home);
        state.applyPlatforms(home.id, byId(only));
        state.selectPlatform(only);
        state.pan(300, 300);
        state.recenter();
        assertEquals(HOME.getX(), state.offsetX(), 1e-9);
        assertNull(state.selectedTown());
        assertNull(state.selectedPlatform());
        assertNull(state.selectedTownPlatforms());
    }

    @Test
    void preloadedTownsSurviveLayoutAndSetTownsCopies() {
        TownMapState state = new TownMapState(HOME);
        assertTrue(state.towns().isEmpty());
        Map<UUID, TownMapInfo> source = byId(town("Home", HOME));
        state.setTowns(source);
        source.clear();
        state.layout(480, 270, 9, 36, 6);
        state.recenter();
        assertEquals(1, state.towns().size());
    }

    @Test
    void infoBoxCoversOnlyWhileATownIsSelected() {
        TownMapState state = laidOut();
        int x = state.panelLeft + 20;
        int y = state.panelTop + 60;
        assertTrue(!state.isCoveredByInfo(x, x + 10, y));
        state.selectTown(town("Home", HOME));
        assertTrue(state.isCoveredByInfo(x, x + 10, y));
        assertTrue(!state.isCoveredByInfo(x, x + 10, y + 100));
    }
}
