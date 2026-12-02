package com.quackers29.businesscraft.town.data;

import com.quackers29.businesscraft.town.data.VisitorDwellTracker.Observation;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Regression: overlapping platforms double-paid tourists and paid moving trains on first sight. */
class VisitorDwellTrackerTest {

    private static final long DWELL = 40;
    private static final double STILL = 0.001;
    private static final Vec3 HERE = new Vec3(1, 64, 1);

    private final VisitorDwellTracker tracker = new VisitorDwellTracker();
    private final UUID id = UUID.randomUUID();

    private record Visitor(UUID id, boolean removed) {
    }

    @Test
    void overlappingPlatforms_listEachVisitorOnce() {
        Visitor a = new Visitor(id, false);
        Visitor b = new Visitor(UUID.randomUUID(), false);
        assertEquals(List.of(a, b),
                VisitorDwellTracker.distinctPresent(List.of(a, b, a, a), Visitor::id, Visitor::removed));
    }

    @Test
    void removedVisitorsAreSkipped() {
        Visitor gone = new Visitor(id, true);
        assertEquals(List.of(),
                VisitorDwellTracker.distinctPresent(List.of(gone), Visitor::id, Visitor::removed));
    }

    @Test
    void secondSightingInTheSameTick_isNotAnArrival() {
        assertEquals(Observation.FIRST_SIGHTING, tracker.observe(id, HERE, 100, DWELL, STILL));
        assertEquals(Observation.DWELLING, tracker.observe(id, HERE, 100, DWELL, STILL));
        assertEquals(Observation.DWELLING, tracker.observe(id, HERE, 100, 0, STILL));
    }

    @Test
    void arrivalNeedsTheFullDwellTime() {
        tracker.observe(id, HERE, 100, 80, STILL);
        assertEquals(Observation.DWELLING, tracker.observe(id, HERE, 140, 80, STILL));
        assertEquals(Observation.ARRIVED, tracker.observe(id, HERE, 180, 80, STILL));
    }

    @Test
    void movementRestartsTheDwellTime() {
        tracker.observe(id, HERE, 0, DWELL, STILL);
        Vec3 there = HERE.add(5, 0, 0);
        assertEquals(Observation.MOVED, tracker.observe(id, there, 40, DWELL, STILL));
        assertEquals(Observation.DWELLING, tracker.observe(id, there, 60, DWELL, STILL));
        assertEquals(Observation.ARRIVED, tracker.observe(id, there, 80, DWELL, STILL));
    }

    @Test
    void visitorsThatLeftAreForgotten() {
        tracker.observe(id, HERE, 0, DWELL, STILL);
        tracker.retainOnly(Set.of());
        assertEquals(0, tracker.size());
        assertEquals(Observation.FIRST_SIGHTING, tracker.observe(id, HERE, 400, DWELL, STILL));
    }
}
