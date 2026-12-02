package com.quackers29.businesscraft.client;

import com.quackers29.businesscraft.api.PlatformAccess;
import org.lwjgl.glfw.GLFW;

public class TownDebugKeyHandler {

    public static void initialize() {
        PlatformAccess.getEvents().registerKeyInputCallback(TownDebugKeyHandler::onKeyInput);
    }

    private static boolean onKeyInput(int keyCode, int action) {
        if (shouldToggle(keyCode, action, TownDebugOverlay.isScreenOpen())) {
            TownDebugOverlay.toggleVisibility();
        }
        return false;
    }

    /** F4 is ignored while any screen, including chat, has the keyboard. */
    static boolean shouldToggle(int keyCode, int action, boolean screenOpen) {
        return action == GLFW.GLFW_PRESS && keyCode == GLFW.GLFW_KEY_F4 && !screenOpen;
    }
}
