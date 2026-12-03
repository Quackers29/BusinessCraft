package com.quackers29.businesscraft.town.components;

import com.quackers29.businesscraft.util.BCIds;
import net.minecraft.nbt.CompoundTag;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.quackers29.businesscraft.debug.DebugConfig;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * A town's resource ledger, keyed by logical resource id.
 * Uses long for resource counts to support large-scale economies (max ~9.2 quintillion).
 */
public class TownResources {
    private static final Logger LOGGER = LoggerFactory.getLogger(TownResources.class);
    private final Map<String, Long> resources = new HashMap<>();
    /** Parts of a unit deposited but not yet adding up to a whole one. */
    private final FractionalCarry fractions = new FractionalCarry();

    /**
     * Add a specific resource to the town
     *
     * @param resourceId The resource
     * @param count      The amount to add (negative removes, never below zero)
     */
    public void addResource(String resourceId, long count) {
        if (resourceId == null || count == 0)
            return;

        long current = resources.getOrDefault(resourceId, 0L);
        if (count > 0) {
            try {
                resources.put(resourceId, Math.addExact(current, count));
            } catch (ArithmeticException e) {
                resources.put(resourceId, Long.MAX_VALUE);
            }
        } else if (current > 0) {
            resources.put(resourceId, Math.max(0, current + count));
        } else {
            return;
        }
        DebugConfig.debug(LOGGER, DebugConfig.TOWN_DATA_SYSTEMS, "Resource {} changed by {} (new amount: {})",
                resourceId, count, resources.get(resourceId));
    }

    /** Adds a possibly fractional number of units, keeping the remainder for later deposits. */
    public void deposit(String resourceId, double units) {
        if (resourceId == null || !(units > 0))
            return;
        addResource(resourceId, fractions.take(resourceId, units));
    }

    public long getResourceCount(String resourceId) {
        return resources.getOrDefault(resourceId, 0L);
    }

    /**
     * Consume a specific amount of resources
     *
     * @return True if the resources were successfully consumed
     */
    public boolean consumeResource(String resourceId, long count) {
        if (resourceId == null || count <= 0)
            return false;

        long currentCount = resources.getOrDefault(resourceId, 0L);
        if (currentCount < count)
            return false;

        resources.put(resourceId, currentCount - count);
        return true;
    }

    /** @return an unmodifiable view of all resources */
    public Map<String, Long> getAllResources() {
        return Collections.unmodifiableMap(resources);
    }

    public void save(CompoundTag tag) {
        CompoundTag resourcesTag = new CompoundTag();
        resources.forEach(resourcesTag::putLong);
        tag.put("resources", resourcesTag);
        tag.put("resourceFractions", fractions.save());
    }

    public void load(CompoundTag tag) {
        resources.clear();
        CompoundTag resourcesTag = tag.getCompound("resources");
        for (String key : resourcesTag.getAllKeys()) {
            resources.put(key, Math.max(0L, resourcesTag.getLong(key)));
        }
        fractions.load(tag.getCompound("resourceFractions"));
    }
}
