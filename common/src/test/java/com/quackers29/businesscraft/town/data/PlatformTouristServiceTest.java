package com.quackers29.businesscraft.town.data;

import com.quackers29.businesscraft.config.TouristConfig;
import com.quackers29.businesscraft.mc.McCoords;
import com.quackers29.businesscraft.platform.DestinationMode;
import com.quackers29.businesscraft.platform.Platform;
import com.quackers29.businesscraft.testutil.BareWorld;
import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.testutil.RegistryFields;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.TownManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** MA.2: spawning follows the platforms reported as loaded; the Town Centre chunk plays no part. */
class PlatformTouristServiceTest {
    private static final BlockPos CENTRE = new BlockPos(1000, 64, 1000);

    private final List<Platform> spawnedOn = new ArrayList<>();
    private final PlatformTouristService service = new PlatformTouristService((level, town, platform) -> {
        spawnedOn.add(platform);
        return true;
    });
    private int savedMinPopulation;
    private BareWorld.BareLevel level;
    private Town town;
    private Platform loaded;
    private Platform unloaded;

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @BeforeEach
    void setUp() {
        savedMinPopulation = TouristConfig.get().minPopulation;
        TouristConfig.get().minPopulation = 5;
        level = BareWorld.level(null);
        TownManager manager = TownManager.createHeadless();
        RegistryFields.<Map<ServerLevel, TownManager>>get(TownManager.class, "INSTANCES").put(level, manager);
        town = new Town(UUID.randomUUID(), CENTRE, "Faraway");
        town.setPopulation(20);
        town.setPendingTouristSpawns(3);
        manager.addExistingTown(town);
        loaded = platformAt(CENTRE.offset(6, 0, 0));
        unloaded = platformAt(CENTRE.offset(-6, 0, 0));
    }

    @AfterEach
    void tearDown() {
        TownManager.clearInstances();
        TouristConfig.get().minPopulation = savedMinPopulation;
    }

    @Test
    void spawnsOnlyOnReportedPlatformsOncePerSecond() {
        for (int time = 1; time <= 40; time++) {
            level.gameTime = time;
            service.platformTicked(town.getId(), loaded.getId());
            service.tick(level);
        }

        assertEquals(List.of(loaded, loaded), spawnedOn);
        assertEquals(1, town.getPendingTouristSpawns());
        assertTrue(level.chunkQueries.isEmpty());
    }

    @Test
    void severalReportedPlatformsStillSpawnOneTouristPerSecond() {
        level.gameTime = 20;
        service.platformTicked(town.getId(), loaded.getId());
        service.platformTicked(town.getId(), unloaded.getId());

        service.tick(level);

        assertEquals(1, spawnedOn.size());
    }

    @Test
    void reportsLastOneTickOnly() {
        level.gameTime = 19;
        service.platformTicked(town.getId(), loaded.getId());
        service.tick(level);
        level.gameTime = 20;
        service.tick(level);

        assertTrue(spawnedOn.isEmpty());
    }

    @Test
    void aDisabledPlatformSpawnsNobody() {
        loaded.setEnabled(false);
        level.gameTime = 20;
        service.platformTicked(town.getId(), loaded.getId());

        service.tick(level);

        assertTrue(spawnedOn.isEmpty());
        assertEquals(3, town.getPendingTouristSpawns());
    }

    @Test
    void aPathReachingIntoAnUnloadedChunkIsNotRead() {
        town.getUpgrades().addFlatModifier("tourist_cap", 5);
        loaded.setDestinationMode(DestinationMode.ANY);
        assertTrue(town.canAddMoreTourists());

        // The bare level fails any block read, so this only passes if the unloaded path is skipped
        assertFalse(new TouristSpawningHelper().spawnTouristOnPlatform(level, town, loaded, town.getId()));
    }

    private Platform platformAt(BlockPos interfacePos) {
        UUID id = town.getPlatformManager().addInterfacePlatform(interfacePos);
        Platform platform = town.getPlatformManager().getPlatform(id);
        platform.setStartPos(McCoords.coord(interfacePos.offset(0, 0, 2)));
        platform.setEndPos(McCoords.coord(interfacePos.offset(0, 0, 6)));
        return platform;
    }
}
