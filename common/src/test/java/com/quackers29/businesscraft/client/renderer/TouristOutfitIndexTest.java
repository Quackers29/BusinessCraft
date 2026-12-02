package com.quackers29.businesscraft.client.renderer;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TouristOutfitIndexTest {

    @Test
    void outfitWithoutTextureOrOutOfRangeFallsBackToZero() {
        assertEquals(7, TouristTextures.outfitOrDefault(7, index -> index < 32));
        assertEquals(40, TouristTextures.outfitOrDefault(40, index -> true));
        assertEquals(0, TouristTextures.outfitOrDefault(40, index -> index < 32));
        assertEquals(0, TouristTextures.outfitOrDefault(-1, index -> true));
        assertEquals(0, TouristTextures.outfitOrDefault(255, index -> true));
    }
}
