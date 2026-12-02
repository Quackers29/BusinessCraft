package com.quackers29.businesscraft.service;

import net.minecraft.world.phys.Vec3;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.UUID;

/**
 * Last seen vehicle positions, bounded: vehicles not seen for the retention time are forgotten,
 * and the least recently seen go first once the limit is reached.
 */
final class VehiclePositionTracker {
    private record Sighting(Vec3 position, long gameTime) {
    }

    /** Insertion order is sighting order: every update re-inserts. */
    private final LinkedHashMap<UUID, Sighting> sightings = new LinkedHashMap<>();

    /** Records the vehicle and returns where it was last seen, or null when not remembered. */
    Vec3 update(UUID vehicle, Vec3 position, long gameTime, long retentionTicks, int maxEntries) {
        prune(gameTime, retentionTicks);
        Sighting previous = sightings.remove(vehicle);
        sightings.put(vehicle, new Sighting(position, gameTime));
        Iterator<UUID> eldest = sightings.keySet().iterator();
        while (sightings.size() > Math.max(1, maxEntries)) {
            eldest.next();
            eldest.remove();
        }
        return previous == null ? null : previous.position();
    }

    private void prune(long gameTime, long retentionTicks) {
        Iterator<Sighting> eldest = sightings.values().iterator();
        while (eldest.hasNext() && gameTime - eldest.next().gameTime() > retentionTicks) {
            eldest.remove();
        }
    }

    int size() {
        return sightings.size();
    }

    void clear() {
        sightings.clear();
    }
}
