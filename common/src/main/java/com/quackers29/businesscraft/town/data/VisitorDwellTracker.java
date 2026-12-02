package com.quackers29.businesscraft.town.data;

import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Decides when a visitor standing in a platform area counts as arrived.
 *
 * <p>An arrival needs the visitor to be seen at rest at two different game times
 * at least the dwell time apart. Seeing the same visitor twice in one tick (for
 * example from overlapping platforms) can never satisfy it.
 */
final class VisitorDwellTracker {

    enum Observation {
        FIRST_SIGHTING,
        MOVED,
        DWELLING,
        ARRIVED
    }

    private record Rest(Vec3 position, long since) {
    }

    private final Map<UUID, Rest> visitors = new HashMap<>();

    Observation observe(UUID id, Vec3 position, long gameTime, long dwellTicks, double stillThreshold) {
        Rest rest = visitors.get(id);
        if (rest == null) {
            visitors.put(id, new Rest(position, gameTime));
            return Observation.FIRST_SIGHTING;
        }
        if (position.distanceTo(rest.position()) > stillThreshold) {
            visitors.put(id, new Rest(position, gameTime));
            return Observation.MOVED;
        }
        visitors.put(id, new Rest(position, rest.since()));
        long still = gameTime - rest.since();
        return still > 0 && still >= dwellTicks ? Observation.ARRIVED : Observation.DWELLING;
    }

    /** One entry per visitor id, in first-seen order, without visitors already removed from the world. */
    static <T> List<T> distinctPresent(Iterable<? extends T> found, Function<T, UUID> id, Predicate<T> removed) {
        Set<UUID> seen = new HashSet<>();
        List<T> result = new ArrayList<>();
        for (T visitor : found) {
            if (!removed.test(visitor) && seen.add(id.apply(visitor))) {
                result.add(visitor);
            }
        }
        return result;
    }

    void retainOnly(Set<UUID> present) {
        visitors.keySet().retainAll(present);
    }

    void clear() {
        visitors.clear();
    }

    int size() {
        return visitors.size();
    }
}
