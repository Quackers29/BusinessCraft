package com.quackers29.businesscraft.fabric.event;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The callback lists the input mixins dispatch into. */
class FabricEventCallbackHandlerTest {

    @AfterEach
    void clear() {
        FabricEventCallbackHandler.keyInputCallbacks.clear();
        FabricEventCallbackHandler.mouseScrollCallbacks.clear();
        FabricEventCallbackHandler.levelUnloadCallbacks.clear();
    }

    @Test
    void theFirstKeyCallbackThatConsumesStopsTheRest() {
        List<String> seen = new ArrayList<>();
        assertFalse(FabricClientEventHooks.dispatchKeyInput(65, 1));
        FabricEventCallbackHandler.registerKeyInputCallback((key, action) -> !seen.add("first " + key));
        FabricEventCallbackHandler.registerKeyInputCallback((key, action) -> seen.add("second " + key));
        FabricEventCallbackHandler.registerKeyInputCallback((key, action) -> seen.add("third " + key));

        assertTrue(FabricClientEventHooks.dispatchKeyInput(65, 1));

        assertEquals(List.of("first 65", "second 65"), seen);
    }

    @Test
    void scrollAndLevelUnloadReachTheirCallbacks() {
        List<Object> seen = new ArrayList<>();
        FabricEventCallbackHandler.registerMouseScrollCallback(delta -> {
            seen.add(delta);
            return false;
        });
        FabricEventCallbackHandler.registerLevelUnloadCallback(level -> seen.add("unload"));

        assertFalse(FabricClientEventHooks.dispatchMouseScroll(-1.0));
        FabricClientEventHooks.dispatchClientLevelUnload(null);

        assertEquals(List.of(-1.0, "unload"), seen);
    }
}
