package com.quackers29.businesscraft.ui.screens;

import com.quackers29.businesscraft.client.ClientStateReset;

/** The town screen tab to reopen. Forgotten on disconnect. */
public final class TownTabMemory {
    public static final String DEFAULT_TAB = "overview";
    private static volatile String lastActiveTab = DEFAULT_TAB;

    static {
        ClientStateReset.register("townTab", TownTabMemory::reset);
    }

    private TownTabMemory() {
    }

    public static String get() {
        return lastActiveTab;
    }

    public static void remember(String tabId) {
        if (tabId != null) {
            lastActiveTab = tabId;
        }
    }

    public static void reset() {
        lastActiveTab = DEFAULT_TAB;
    }
}
