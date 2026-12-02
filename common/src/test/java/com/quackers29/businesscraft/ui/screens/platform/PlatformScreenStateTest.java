package com.quackers29.businesscraft.ui.screens.platform;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PlatformScreenStateTest {

    @Test
    void missingTownDataIsLoadingNotInactive() {
        assertEquals(PlatformScreenState.LOADING, PlatformScreenState.of(true, true, false));
        assertEquals(PlatformScreenState.LOADING, PlatformScreenState.of(false, false, false));
    }

    @Test
    void onlyTheInterfaceBlockDeclaresInactive() {
        assertEquals(PlatformScreenState.INACTIVE, PlatformScreenState.of(true, false, false));
        assertEquals(PlatformScreenState.INACTIVE, PlatformScreenState.of(true, false, true));
        assertEquals(PlatformScreenState.READY, PlatformScreenState.of(true, true, true));
    }
}
