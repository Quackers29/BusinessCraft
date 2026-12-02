package com.quackers29.businesscraft.client;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.lwjgl.glfw.GLFW;

import static org.junit.jupiter.api.Assertions.*;

class TownDebugOverlayRulesTest {

    @AfterEach
    void reset() {
        TownDebugOverlay.reset();
    }

    @Test
    void requestsOncePerIntervalEvenWithoutAnAnswer() {
        TownDebugOverlay.reset();
        int requests = 0;
        for (int tick = 0; tick < 60; tick++) {
            if (TownDebugOverlay.refreshDue(20)) {
                requests++;
            }
        }
        assertEquals(3, requests);
    }

    @Test
    void scrollStaysWithinTheContent() {
        assertEquals(0, TownDebugOverlay.scrolled(0, 1.0, 15, 100));
        assertEquals(15, TownDebugOverlay.scrolled(0, -1.0, 15, 100));
        assertEquals(100, TownDebugOverlay.scrolled(95, -1.0, 15, 100));
        assertTrue(TownDebugOverlay.contentHeight(10, 10) > TownDebugOverlay.contentHeight(1, 10));
    }

    @Test
    void f4IsIgnoredWhileAScreenIsOpen() {
        assertTrue(TownDebugKeyHandler.shouldToggle(GLFW.GLFW_KEY_F4, GLFW.GLFW_PRESS, false));
        assertFalse(TownDebugKeyHandler.shouldToggle(GLFW.GLFW_KEY_F4, GLFW.GLFW_PRESS, true));
        assertFalse(TownDebugKeyHandler.shouldToggle(GLFW.GLFW_KEY_F4, GLFW.GLFW_RELEASE, false));
        assertFalse(TownDebugKeyHandler.shouldToggle(GLFW.GLFW_KEY_F3, GLFW.GLFW_PRESS, false));
    }
}
