package com.quackers29.businesscraft.service;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** V1 follow-up Phase 3: remembered vehicle positions grew without bound. */
class VehiclePositionTrackerTest {

    @Test
    void returnsThePreviousPositionWhileRemembered() {
        VehiclePositionTracker tracker = new VehiclePositionTracker();
        UUID cart = UUID.randomUUID();

        assertNull(tracker.update(cart, new Vec3(1, 0, 0), 0, 100, 10));
        assertEquals(new Vec3(1, 0, 0), tracker.update(cart, new Vec3(2, 0, 0), 100, 100, 10));
        assertNull(tracker.update(cart, new Vec3(3, 0, 0), 201, 100, 10));
    }

    @Test
    void askingAgainInTheSameTickComparesWithTheEarlierTick() {
        VehiclePositionTracker tracker = new VehiclePositionTracker();
        UUID cart = UUID.randomUUID();

        assertNull(tracker.update(cart, Vec3.ZERO, 20, 100, 10));
        assertNull(tracker.update(cart, Vec3.ZERO, 20, 100, 10));
        assertEquals(Vec3.ZERO, tracker.update(cart, new Vec3(1, 0, 0), 40, 100, 10));
        assertEquals(Vec3.ZERO, tracker.update(cart, new Vec3(1, 0, 0), 40, 100, 10));
        assertEquals(new Vec3(1, 0, 0), tracker.update(cart, new Vec3(1, 0, 0), 60, 100, 10));
    }

    @Test
    void prunesUnseenVehiclesAndHoldsTheLimit() {
        VehiclePositionTracker tracker = new VehiclePositionTracker();
        UUID kept = UUID.randomUUID();
        tracker.update(UUID.randomUUID(), Vec3.ZERO, 0, 100, 10);
        tracker.update(kept, Vec3.ZERO, 90, 100, 10);

        tracker.update(UUID.randomUUID(), Vec3.ZERO, 150, 100, 10);
        assertEquals(2, tracker.size());

        tracker.update(kept, Vec3.ZERO, 151, 100, 2);
        tracker.update(UUID.randomUUID(), Vec3.ZERO, 152, 100, 2);
        assertEquals(2, tracker.size());
        assertNotNull(tracker.update(kept, Vec3.ZERO, 153, 100, 2));
    }
}
