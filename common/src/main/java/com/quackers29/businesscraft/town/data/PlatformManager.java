package com.quackers29.businesscraft.town.data;

import com.quackers29.businesscraft.config.ConfigLoader;
import com.quackers29.businesscraft.platform.Platform;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.*;

/**
 * One town's platform list: storage, cap and placement rules, and NBT. The server instance is owned by
 * {@link com.quackers29.businesscraft.town.Town}; a Town Centre block entity on the client keeps its own
 * read-only copy built from sync data.
 */
public class PlatformManager {
    public enum RelinkResult {
        LINKED,
        RELINKED,
        AT_CAP,
        DUPLICATE,
        NOT_OURS
    }

    // Platform storage
    private final List<Platform> platforms = new ArrayList<>();

    // Callback for notifying when changes occur
    private Runnable changeCallback;

    /** Bumps on every change so a loaded Town Centre knows when to send clients a fresh copy. */
    private int revision;

    /**
     * Sets the callback to be invoked when platform data changes
     * 
     * @param callback The callback to invoke on changes
     */
    public void setChangeCallback(Runnable callback) {
        this.changeCallback = callback;
    }

    public int getRevision() {
        return revision;
    }

    /**
     * Notifies that platform data has changed
     */
    private void notifyChanged() {
        revision++;
        if (changeCallback != null) {
            changeCallback.run();
        }
    }

    /** Adds a stored platform; its settings and route learning then report changes here. */
    private void track(Platform platform) {
        platform.setChangeListener(this::notifyChanged);
        platforms.add(platform);
    }

    /** A copy of the platform list. */
    public List<Platform> getPlatforms() {
        return new ArrayList<>(platforms);
    }

    /**
     * Adds a platform owned by a Platform Interface block. Fails at the cap, on a duplicate position,
     * or when another interface is closer than {@code platforms.minSeparation}.
     *
     * @return the new platform id, or null when the add was rejected
     */
    public UUID addInterfacePlatform(BlockPos interfacePos) {
        if (interfacePos == null || platforms.size() >= ConfigLoader.maxPlatformsPerTown) {
            return null;
        }
        BlockPos pos = interfacePos.immutable();
        for (Platform existing : platforms) {
            BlockPos other = existing.getInterfacePos();
            if (other == null) {
                continue;
            }
            if (other.equals(pos) || com.quackers29.businesscraft.platform.PlatformPlacement.tooClose(pos, other)) {
                return null;
            }
        }
        Platform platform = new Platform();
        platform.setName("Platform " + (platforms.size() + 1));
        platform.setEnabled(true);
        platform.setDestinationMode(com.quackers29.businesscraft.config.ConfigLoader.defaultDestinationMode);
        platform.setInterfacePos(pos);
        track(platform);
        notifyChanged();
        return platform.getId();
    }

    /**
     * Re-associates a loaded Platform Interface with the platform it already owns.
     * Recreates the platform when the town still exists but the entry was missing, and refuses to steal
     * one owned by a different block.
     */
    public RelinkResult relink(UUID platformId, BlockPos interfacePos) {
        if (platformId == null || interfacePos == null) {
            return RelinkResult.NOT_OURS;
        }
        BlockPos pos = interfacePos.immutable();
        Platform existing = getPlatform(platformId);
        if (existing == null) {
            if (platforms.size() >= ConfigLoader.maxPlatformsPerTown) {
                return RelinkResult.AT_CAP;
            }
            for (Platform other : platforms) {
                if (pos.equals(other.getInterfacePos())) {
                    return RelinkResult.DUPLICATE;
                }
            }
            Platform created = new Platform(platformId);
            created.setName("Platform " + (platforms.size() + 1));
            created.setEnabled(true);
            created.setInterfacePos(pos);
            track(created);
            notifyChanged();
            return RelinkResult.RELINKED;
        }
        if (existing.getInterfacePos() == null || !existing.getInterfacePos().equals(pos)) {
            return existing.getInterfacePos() == null ? RelinkResult.NOT_OURS : RelinkResult.DUPLICATE;
        }
        return RelinkResult.LINKED;
    }

    public List<BlockPos> getInterfacePositions() {
        List<BlockPos> positions = new ArrayList<>();
        for (Platform platform : platforms) {
            if (platform.getInterfacePos() != null) {
                positions.add(platform.getInterfacePos());
            }
        }
        return positions;
    }

    /**
     * Removes a platform by ID
     * 
     * @param platformId The ID of the platform to remove
     * @return true if removed, false if not found
     */
    public boolean removePlatform(UUID platformId) {
        boolean removed = platforms.removeIf(p -> p.getId().equals(platformId));
        if (removed) {
            notifyChanged();
        }
        return removed;
    }

    /**
     * Gets a platform by ID
     * 
     * @param platformId The platform ID
     * @return The platform, or null if not found
     */
    public Platform getPlatform(UUID platformId) {
        return platforms.stream()
                .filter(p -> p.getId().equals(platformId))
                .findFirst()
                .orElse(null);
    }

    /**
     * Sets the path start for a specific platform
     * 
     * @param platformId The platform ID
     * @param pos        The start position
     * @return true if successful, false if platform not found
     */
    public boolean setPlatformPathStart(UUID platformId, BlockPos pos) {
        Platform platform = getPlatform(platformId);
        if (platform != null) {
            platform.setStartPos(pos);
            return true;
        }
        return false;
    }

    /**
     * Sets the path end for a specific platform
     * 
     * @param platformId The platform ID
     * @param pos        The end position
     * @return true if successful, false if platform not found
     */
    public boolean setPlatformPathEnd(UUID platformId, BlockPos pos) {
        Platform platform = getPlatform(platformId);
        if (platform != null) {
            platform.setEndPos(pos);
            return true;
        }
        return false;
    }

    /**
     * Toggles a platform's enabled state
     * 
     * @param platformId The platform ID
     * @return true if successful, false if platform not found
     */
    public boolean togglePlatformEnabled(UUID platformId) {
        Platform platform = getPlatform(platformId);
        if (platform != null) {
            platform.setEnabled(!platform.isEnabled());
            return true;
        }
        return false;
    }

    /**
     * Checks if we can add more platforms
     * 
     * @return true if more platforms can be added
     */
    public boolean canAddMorePlatforms() {
        return platforms.size() < ConfigLoader.maxPlatformsPerTown;
    }

    /**
     * Gets the maximum number of platforms allowed
     * 
     * @return The maximum platform count
     */
    public int getMaxPlatforms() {
        return ConfigLoader.maxPlatformsPerTown;
    }

    /**
     * Gets the current number of platforms
     * 
     * @return The current platform count
     */
    public int getPlatformCount() {
        return platforms.size();
    }

    /**
     * Saves platform data to NBT. The list is written even when empty so a client copy is cleared.
     * 
     * @param tag The compound tag to save to
     */
    public void saveToNBT(CompoundTag tag) {
        ListTag platformsTag = new ListTag();
        for (Platform platform : platforms) {
            platformsTag.add(platform.toNBT());
        }
        tag.put("platforms", platformsTag);
    }

    /**
     * Replaces the list with the platforms in {@code tag}. Loading is not a change.
     * 
     * @param tag The compound tag to load from
     */
    public void loadFromNBT(CompoundTag tag) {
        platforms.clear();
        ListTag platformsTag = tag.getList("platforms", Tag.TAG_COMPOUND);
        for (int i = 0; i < platformsTag.size(); i++) {
            Platform platform = Platform.fromNBT(platformsTag.getCompound(i));
            if (platform.getInterfacePos() != null) {
                track(platform);
            }
        }
    }

    /**
     * Gets all enabled and complete platforms
     * 
     * @return List of enabled and complete platforms
     */
    public List<Platform> getEnabledPlatforms() {
        return platforms.stream()
                .filter(p -> p.isEnabled() && p.isComplete())
                .toList();
    }

    /**
     * Clears all platform data (useful for cleanup)
     */
    public void clear() {
        platforms.clear();
    }
}
