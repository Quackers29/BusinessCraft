package com.quackers29.businesscraft.platform;

import com.quackers29.businesscraft.core.BlockCoord;
import java.util.UUID;
import java.util.Map;
import java.util.HashMap;
import com.quackers29.businesscraft.config.ConfigLoader;
import java.util.HashSet;
import java.util.Set;

/**
 * Represents a tourist platform in BusinessCraft
 */
public class Platform {
    private UUID id;
    private String name;
    private boolean enabled;
    private BlockCoord startPos;
    private BlockCoord endPos;
    private BlockCoord interfacePos;
    private int searchRadius = PlatformSpawn.DEFAULT_RADIUS;
    private int spread = PlatformSpawn.DEFAULT_SPREAD;
    private Set<UUID> enabledDestinations = new HashSet<>();
    private DestinationMode destinationMode = ConfigLoader.defaultDestinationMode;
    private final PlatformLearnedRoutes learnedRoutes = new PlatformLearnedRoutes();
    private Runnable changeListener;

    /**
     * Create a new platform with a random ID
     */
    public Platform() {
        this.id = UUID.randomUUID();
        this.name = "New Platform";
        this.enabled = true;
    }

    /**
     * Create a new platform with the given ID
     */
    public Platform(UUID id) {
        this.id = id;
        this.name = "New Platform";
        this.enabled = true;
    }

    /**
     * Create a new platform with the given name, enabled state, and path
     */
    public Platform(String name, boolean enabled, BlockCoord startPos, BlockCoord endPos) {
        this.id = UUID.randomUUID();
        this.name = name;
        this.enabled = enabled;
        this.startPos = startPos;
        this.endPos = endPos;
    }

    /** Called after any change, including learned routes, so the owning town can flag itself for saving. */
    public void setChangeListener(Runnable listener) {
        this.changeListener = listener;
        learnedRoutes.setChangeListener(listener);
    }

    private void changed() {
        if (changeListener != null) {
            changeListener.run();
        }
    }

    /** Called after any change, including learned routes, so the owning town can flag itself for saving. */
    public void setChangeListener(Runnable listener) {
        this.changeListener = listener;
        learnedRoutes.setChangeListener(listener);
    }

    private void changed() {
        if (changeListener != null) {
            changeListener.run();
        }
    }

    /**
     * Get the unique ID of this platform
     */
    public UUID getId() {
        return id;
    }

    /**
     * Get the name of this platform
     */
    public String getName() {
        return name;
    }

    /**
     * Set the name of this platform
     */
    public void setName(String name) {
        if (!java.util.Objects.equals(this.name, name)) {
            this.name = name;
            changed();
        }
    }

    /**
     * Check if this platform is enabled
     */
    public boolean isEnabled() {
        return enabled;
    }

    /**
     * Set whether this platform is enabled
     */
    public void setEnabled(boolean enabled) {
        if (this.enabled != enabled) {
            this.enabled = enabled;
            changed();
        }
    }

    /**
     * Get the start position of this platform
     */
    public BlockCoord getStartPos() {
        return startPos;
    }

    /**
     * Set the start position of this platform
     */
    public void setStartPos(BlockCoord startPos) {
        if (!java.util.Objects.equals(this.startPos, startPos)) {
            this.startPos = startPos;
            changed();
        }
    }

    /**
     * Get the end position of this platform
     */
    public BlockCoord getEndPos() {
        return endPos;
    }

    /**
     * Set the end position of this platform
     */
    public void setEndPos(BlockCoord endPos) {
        if (!java.util.Objects.equals(this.endPos, endPos)) {
            this.endPos = endPos;
            changed();
        }
    }

    /**
     * World position of the Platform Interface block that owns this platform.
     */
    public BlockCoord getInterfacePos() {
        return interfacePos;
    }

    public void setInterfacePos(BlockCoord interfacePos) {
        if (!java.util.Objects.equals(this.interfacePos, interfacePos)) {
            this.interfacePos = interfacePos;
            changed();
        }
    }

    public int getSearchRadius() {
        return PlatformSpawn.clampRadius(searchRadius);
    }

    public void setSearchRadius(int searchRadius) {
        int radius = PlatformSpawn.clampRadius(searchRadius);
        int clampedSpread = PlatformSpawn.clampSpread(this.spread, radius);
        if (this.searchRadius != radius || this.spread != clampedSpread) {
            this.searchRadius = radius;
            this.spread = clampedSpread;
            changed();
        }
    }

    public int getSpread() {
        return PlatformSpawn.clampSpread(spread, getSearchRadius());
    }

    public void setSpread(int spread) {
        int clamped = PlatformSpawn.clampSpread(spread, this.searchRadius);
        if (this.spread != clamped) {
            this.spread = clamped;
            changed();
        }
    }

    /** Sets a stored radius and spread together, clamped to the current limits. Loading is not a change. */
    public void restoreSpawnArea(int storedRadius, int storedSpread) {
        this.searchRadius = PlatformSpawn.clampRadius(storedRadius);
        this.spread = PlatformSpawn.clampSpread(storedSpread, this.searchRadius);
    }

    /**
     * Check if this platform is complete (has both start and end positions)
     */
    public boolean isComplete() {
        return startPos != null && endPos != null;
    }

    /**
     * Check if this platform has no enabled destinations (accepts any)
     */
    public boolean hasNoEnabledDestinations() {
        return enabledDestinations.isEmpty();
    }

    /**
     * Enable a destination for this platform
     */
    public void enableDestination(UUID destinationId) {
        if (enabledDestinations.add(destinationId)) {
            changed();
        }
    }

    /**
     * Disable a destination for this platform
     */
    public void disableDestination(UUID destinationId) {
        if (enabledDestinations.remove(destinationId)) {
            changed();
        }
    }

    /**
     * Check if a destination is enabled for this platform
     */
    public boolean isDestinationEnabled(UUID destinationId) {
        return enabledDestinations.contains(destinationId);
    }

    /**
     * Get all enabled destinations
     */
    public Set<UUID> getEnabledDestinations() {
        return new HashSet<>(enabledDestinations);
    }

    /**
     * Clear all enabled destinations
     */
    public void clearEnabledDestinations() {
        if (!enabledDestinations.isEmpty()) {
            enabledDestinations.clear();
            changed();
        }
    }

    /**
     * Get destinations as a map (for compatibility with existing code)
     * 
     * @return Map of destination IDs to enabled status
     */
    public Map<UUID, Boolean> getDestinations() {
        Map<UUID, Boolean> result = new HashMap<>();
        for (UUID dest : enabledDestinations) {
            result.put(dest, true);
        }
        return result;
    }

    /**
     * Set destination enabled status
     * 
     * @param destinationId The destination ID
     * @param enabled       Whether the destination is enabled
     */
    public void setDestinationEnabled(UUID destinationId, boolean enabled) {
        if (enabled) {
            enableDestination(destinationId);
            setDestinationMode(DestinationMode.SPECIFIC);
        } else {
            disableDestination(destinationId);
        }
    }

    public DestinationMode getDestinationMode() {
        return destinationMode;
    }

    public void setDestinationMode(DestinationMode mode) {
        if (mode != null && this.destinationMode != mode) {
            this.destinationMode = mode;
            changed();
        }
    }

    public PlatformLearnedRoutes getLearnedRoutes() {
        return learnedRoutes;
    }

    public void clearLearnedRoutes() {
        learnedRoutes.clear();
    }

    /**
     * Short label for UI (Any / Auto / Specific list).
     */
    public String getDestinationModeDisplayLabel() {
        return switch (destinationMode) {
            case ANY -> "Any";
            case AUTO -> "Auto";
            case SPECIFIC -> {
                int n = enabledDestinations.size();
                if (n == 0) {
                    yield "Specific (none)";
                }
                yield n == 1 ? "1 town" : n + " towns";
            }
        };
    }

    @Override
    public boolean equals(Object o) {
        if (this == o)
            return true;
        if (o == null || getClass() != o.getClass())
            return false;
        Platform platform = (Platform) o;
        return enabled == platform.enabled &&
                searchRadius == platform.searchRadius &&
                spread == platform.spread &&
                java.util.Objects.equals(id, platform.id) &&
                java.util.Objects.equals(name, platform.name) &&
                java.util.Objects.equals(startPos, platform.startPos) &&
                java.util.Objects.equals(endPos, platform.endPos) &&
                java.util.Objects.equals(interfacePos, platform.interfacePos) &&
                java.util.Objects.equals(enabledDestinations, platform.enabledDestinations) &&
                destinationMode == platform.destinationMode &&
                java.util.Objects.equals(learnedRoutes, platform.learnedRoutes);
    }

    @Override
    public int hashCode() {
        return java.util.Objects.hash(id, name, enabled, searchRadius, spread, startPos, endPos, interfacePos,
                enabledDestinations, destinationMode, learnedRoutes);
    }
}
