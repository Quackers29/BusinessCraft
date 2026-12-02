package com.quackers29.businesscraft.town.data;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Destination-learning results for a town whose Town Centre chunk was not loaded when they happened.
 * Platforms live on the block entity, so the results wait on the town until it ticks again.
 * Bounded: the oldest event is dropped when full.
 */
public final class PendingRouteEvents {

    public enum Type {
        PASS, ARRIVAL, EXPIRY
    }

    /**
     * @param otherTownId the passed, arrived-at or never-reached town
     * @param tick        game time at which it happened
     */
    public record Event(Type type, UUID platformId, UUID otherTownId, double payableDistance,
            long tripDurationTicks, long tick) {
    }

    private final List<Event> events = new ArrayList<>();

    public void add(Event event, int capacity) {
        events.add(event);
        while (events.size() > Math.max(0, capacity)) {
            events.remove(0);
        }
    }

    public boolean isEmpty() {
        return events.isEmpty();
    }

    /** Returns the queued events oldest first and empties the queue. */
    public List<Event> drain() {
        List<Event> drained = new ArrayList<>(events);
        events.clear();
        return drained;
    }

    public ListTag toNBT() {
        ListTag list = new ListTag();
        for (Event event : events) {
            CompoundTag tag = new CompoundTag();
            tag.putString("Type", event.type().name());
            tag.putUUID("Platform", event.platformId());
            tag.putUUID("Town", event.otherTownId());
            tag.putDouble("Distance", event.payableDistance());
            tag.putLong("TripTicks", event.tripDurationTicks());
            tag.putLong("Tick", event.tick());
            list.add(tag);
        }
        return list;
    }

    public void load(CompoundTag parent, String key) {
        events.clear();
        ListTag list = parent.getList(key, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag tag = list.getCompound(i);
            events.add(new Event(Type.valueOf(tag.getString("Type")), tag.getUUID("Platform"),
                    tag.getUUID("Town"), tag.getDouble("Distance"), tag.getLong("TripTicks"),
                    tag.getLong("Tick")));
        }
    }
}
