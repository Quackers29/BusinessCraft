package com.quackers29.businesscraft.town;

import com.quackers29.businesscraft.config.GeneralConfig;
import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.town.service.TownBoundaryService;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Regression: biomes.csv starting_values {@code border:10} used to set a new town's
 * radius (via the border modifier), while placement used general.defaultBorderRadius (50).
 * The config value is now the only starting radius, and its bundled default is 10 so
 * new towns stay the same size they had in practice.
 */
class TownBorderRadiusSourceTest {

    private final int saved = GeneralConfig.get().defaultBorderRadius;

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @AfterEach
    void restore() {
        GeneralConfig.get().defaultBorderRadius = saved;
    }

    @Test
    void bundledDefaultMatchesThePreviousEffectiveStartRadius() {
        assertEquals(10, GeneralConfig.get().defaultBorderRadius);
    }

    @Test
    void bundledBiomeKitsDoNotSetABorder() throws IOException {
        try (InputStream in = getClass().getResourceAsStream("/assets/businesscraft/config/biomes.csv")) {
            assertNotNull(in);
            assertFalse(new String(in.readAllBytes(), StandardCharsets.UTF_8).contains("border:"));
        }
    }

    @Test
    void aNewTownsRadiusIsTheOneUsedToPlaceIt() {
        GeneralConfig.get().defaultBorderRadius = 35;
        Town existing = new Town(UUID.randomUUID(), new BlockPos(0, 64, 0), "Existing");
        TownBoundaryService service = new TownBoundaryService();

        assertEquals(35, existing.getBoundaryRadius());
        assertTrue(service.checkTownPlacement(new BlockPos(69, 64, 0), List.of(existing)).isPresent());
        assertTrue(service.checkTownPlacement(new BlockPos(70, 64, 0), List.of(existing)).isEmpty());
        Town placed = new Town(UUID.randomUUID(), new BlockPos(70, 64, 0), "Placed");
        assertFalse(placed.wouldOverlapWith(existing));
    }
}
