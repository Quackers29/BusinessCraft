package com.quackers29.businesscraft.ui.modal.specialized;

import com.quackers29.businesscraft.debug.DebugConfig;
import com.quackers29.businesscraft.network.packets.ui.TownMapDataResponsePacket.TownMapInfo;
import com.quackers29.businesscraft.network.packets.ui.TownPlatformDataResponsePacket.PlatformInfo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.UUID;
import java.util.function.Consumer;

/**
 * Turns left clicks, drags and scrolls on the town map into {@link TownMapState} changes. Each
 * method returns whether it used the event.
 */
final class TownMapInputHandler {
    private static final Logger LOGGER = LoggerFactory.getLogger(TownMapInputHandler.class);

    private final TownMapState state;
    private final Consumer<UUID> platformRequest;

    private boolean dragging;
    private double lastMouseX;
    private double lastMouseY;

    /** @param platformRequest asks the server for a town's platforms and live info */
    TownMapInputHandler(TownMapState state, Consumer<UUID> platformRequest) {
        this.state = state;
        this.platformRequest = platformRequest;
    }

    boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) {
            return false;
        }
        int x = (int) mouseX;
        int y = (int) mouseY;

        // Platforms of the selected town take priority over town markers
        PlatformInfo platform = state.platformAt(x, y);
        if (platform != null) {
            state.selectPlatform(platform);
            DebugConfig.debug(LOGGER, DebugConfig.UI_MANAGERS, "Selected platform: {}", platform.name);
            return true;
        }

        TownMapInfo town = state.townAt(x, y);
        if (town != null) {
            state.selectTown(town);
            DebugConfig.debug(LOGGER, DebugConfig.UI_MANAGERS, "Selected town: {}", town.name);
            platformRequest.accept(town.id);
            return true;
        }

        if (!state.isPointInMap(x, y)) {
            if (state.selectedTown() == null && state.selectedPlatform() == null) {
                return false;
            }
            state.clearSelection();
            return true;
        }

        // The first click on empty map drops a platform selection; otherwise it starts a drag
        if (state.selectedPlatform() != null) {
            state.selectPlatform(null);
            return true;
        }
        dragging = true;
        lastMouseX = mouseX;
        lastMouseY = mouseY;
        return true;
    }

    boolean mouseDragged(double mouseX, double mouseY, int button) {
        if (!dragging || button != 0) {
            return false;
        }
        state.pan(mouseX - lastMouseX, mouseY - lastMouseY);
        lastMouseX = mouseX;
        lastMouseY = mouseY;
        return true;
    }

    boolean mouseReleased(int button) {
        if (!dragging || button != 0) {
            return false;
        }
        dragging = false;
        return true;
    }

    boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (!state.isPointInMap((int) mouseX, (int) mouseY)) {
            return false;
        }
        state.zoomBy(delta);
        DebugConfig.debug(LOGGER, DebugConfig.UI_MANAGERS, "Map zoom level: {}", state.zoom());
        return true;
    }
}
