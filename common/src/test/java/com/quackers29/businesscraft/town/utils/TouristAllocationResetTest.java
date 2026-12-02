package com.quackers29.businesscraft.town.utils;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** V1 follow-up Phase 3: allocations leaked into the next world. */
class TouristAllocationResetTest {

    @Test
    void clearForgetsEveryOrigin() {
        TouristAllocationTracker.recordTouristSpawn(UUID.randomUUID(), UUID.randomUUID());
        assertTrue(TouristAllocationTracker.trackedOrigins() > 0);

        TouristAllocationTracker.clear();

        assertEquals(0, TouristAllocationTracker.trackedOrigins());
    }
}
