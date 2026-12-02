package com.quackers29.businesscraft.ui.managers;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TownNameInputTest {

    @Test
    void blankNamesAreRejectedAndOthersTrimmed() {
        assertEquals(Optional.empty(), TownNameInput.normalize(null));
        assertEquals(Optional.empty(), TownNameInput.normalize(""));
        assertEquals(Optional.empty(), TownNameInput.normalize("   \t "));
        assertEquals(Optional.of("Oak ville"), TownNameInput.normalize("  Oak ville  "));
    }
}
