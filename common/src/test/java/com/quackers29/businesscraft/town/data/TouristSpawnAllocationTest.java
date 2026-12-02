package com.quackers29.businesscraft.town.data;

import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.utils.TouristAllocationTracker;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity.RemovalReason;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Regression: spawn allocations must be recorded, and released when a tourist is gone. */
class TouristSpawnAllocationTest {

    private final Town origin = new Town(UUID.randomUUID(), new BlockPos(0, 64, 0), "Origin");
    private final UUID first = UUID.randomUUID();
    private final UUID second = UUID.randomUUID();
    private final Map<UUID, Integer> equalPopulations = Map.of(first, 10, second, 10);

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    private UUID pick() {
        return TouristAllocationTracker.selectFairDestination(origin.getId(), equalPopulations);
    }

    @Test
    void spawningCountsAgainstTheDestination() {
        TouristSpawningHelper.registerSpawn(origin, first);
        assertEquals(second, pick());
        TouristSpawningHelper.registerSpawn(origin, second);
        TouristSpawningHelper.registerSpawn(origin, second);
        assertEquals(first, pick());
    }

    @Test
    void destroyedTouristsReleaseTheirAllocation_unloadedOnesKeepIt() {
        TouristSpawningHelper.registerSpawn(origin, first);
        TouristSpawningHelper.registerSpawn(origin, first);
        TouristSpawningHelper.registerSpawn(origin, second);

        TouristAllocationTracker.releaseRemovedTourist(origin.getId(), first, RemovalReason.UNLOADED_TO_CHUNK);
        assertEquals(second, pick());

        TouristAllocationTracker.releaseRemovedTourist(origin.getId(), first, RemovalReason.DISCARDED);
        TouristAllocationTracker.releaseRemovedTourist(origin.getId(), first, RemovalReason.KILLED);
        assertEquals(first, pick());
    }

    @Test
    void anyTownTicketsAreNotAllocated() {
        TouristSpawningHelper.registerSpawn(origin, first);
        UUID anyTown = new UUID(0, 0);
        for (int i = 0; i < 5; i++) {
            TouristSpawningHelper.registerSpawn(origin, anyTown);
        }
        // Counting the five open tickets would leave both real towns equally short
        TouristSpawningHelper.registerSpawn(origin, second);
        TouristSpawningHelper.registerSpawn(origin, second);
        assertEquals(first, pick());
    }
}
