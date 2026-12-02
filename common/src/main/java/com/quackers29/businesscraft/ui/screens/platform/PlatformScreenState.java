package com.quackers29.businesscraft.ui.screens.platform;

/**
 * What the Platform Interface screen can show. Only the interface block itself, which is next to the
 * player, can say the platform is inactive. Platform details come from a server snapshot, so a Town
 * Centre outside the client's render distance only ever delays them.
 */
public enum PlatformScreenState {
    LOADING, INACTIVE, READY;

    public static PlatformScreenState of(boolean interfaceKnown, boolean interfaceActive, boolean hasSnapshot) {
        if (!interfaceKnown) {
            return LOADING;
        }
        if (!interfaceActive) {
            return INACTIVE;
        }
        return hasSnapshot ? READY : LOADING;
    }
}
