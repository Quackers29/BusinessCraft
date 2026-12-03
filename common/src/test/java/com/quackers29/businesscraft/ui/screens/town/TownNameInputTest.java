package com.quackers29.businesscraft.ui.screens.town;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TownNameInputTest {

    @Test
    void blankNamesAreRejectedAndOthersTrimmed() {
        assertEquals(Optional.empty(), TownNamePopup.normalize(null));
        assertEquals(Optional.empty(), TownNamePopup.normalize(""));
        assertEquals(Optional.empty(), TownNamePopup.normalize("   \t "));
        assertEquals(Optional.of("Oak ville"), TownNamePopup.normalize("  Oak ville  "));
    }
}
