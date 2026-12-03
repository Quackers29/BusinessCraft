package com.quackers29.businesscraft.ui.modal.specialized;

import com.quackers29.businesscraft.network.packets.ui.TownMapDataResponsePacket.TownMapInfo;
import com.quackers29.businesscraft.network.packets.ui.TownPlatformDataResponsePacket.PlatformInfo;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TownMapInputHandlerTest {

    private final TownMapState state = TownMapStateTest.laidOut();
    private final List<UUID> requests = new ArrayList<>();
    private final TownMapInputHandler input = new TownMapInputHandler(state, requests::add);

    private final TownMapInfo other = TownMapStateTest.town("Other",
            new BlockPos((int) state.offsetX() + 500, 64, (int) state.offsetZ()));

    private double markerX() {
        return state.townMarkerPosition(other)[0];
    }

    private double markerY() {
        return state.townMarkerPosition(other)[1];
    }

    @Test
    void clickingATownSelectsItAndRequestsItsPlatforms() {
        state.setTowns(TownMapStateTest.byId(other));
        assertTrue(input.mouseClicked(markerX(), markerY(), 0));
        assertEquals(other.id, state.selectedTown().id);
        assertEquals(List.of(other.id), requests);
    }

    @Test
    void platformWinsOverTheTownUnderIt() {
        state.setTowns(TownMapStateTest.byId(other));
        state.selectTown(other);
        PlatformInfo platform = TownMapStateTest.platform("A", other.position, other.position.offset(100, 0, 0));
        state.applyPlatforms(other.id, Map.of(platform.id, platform));
        assertTrue(input.mouseClicked(markerX(), markerY(), 0));
        assertSame(platform, state.selectedPlatform());
        assertTrue(requests.isEmpty());
    }

    @Test
    void dragOnEmptyMapPansUntilReleased() {
        double startX = state.offsetX();
        int x = state.mapCenterX();
        int y = state.mapCenterY();
        assertTrue(input.mouseClicked(x, y, 0));
        assertTrue(input.mouseDragged(x + 10, y, 0));
        assertEquals(startX - 100, state.offsetX(), 1e-9);
        assertTrue(input.mouseReleased(0));
        assertFalse(input.mouseDragged(x + 20, y, 0));
        assertFalse(input.mouseReleased(0));
    }

    @Test
    void emptyMapClickDropsAPlatformSelectionBeforeDragging() {
        state.selectTown(other);
        state.selectPlatform(TownMapStateTest.platform("A", null, null));
        assertTrue(input.mouseClicked(state.mapCenterX(), state.mapCenterY(), 0));
        assertNull(state.selectedPlatform());
        assertFalse(input.mouseDragged(state.mapCenterX() + 10, state.mapCenterY(), 0));
    }

    @Test
    void clickOutsideTheMapDeselectsOnceThenPassesThrough() {
        state.selectTown(other);
        assertTrue(input.mouseClicked(1, 1, 0));
        assertNull(state.selectedTown());
        assertFalse(input.mouseClicked(1, 1, 0));
    }

    @Test
    void otherButtonsAndScrollOutsideTheMapAreIgnored() {
        assertFalse(input.mouseClicked(state.mapCenterX(), state.mapCenterY(), 1));
        assertFalse(input.mouseScrolled(1, 1, 1));
        assertEquals(1.0, state.zoom());
        assertTrue(input.mouseScrolled(state.mapCenterX(), state.mapCenterY(), 1));
        assertEquals(1.3, state.zoom(), 1e-9);
    }
}
