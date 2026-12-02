package com.quackers29.businesscraft.event;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/**
 * Per-player platform path creation state. Two players editing paths on the same town
 * block do not share click progress.
 */
public final class PlatformPathSessions {
    public static final class Session {
        public final ResourceKey<Level> dimension;
        public final BlockPos townBlockPos;
        public final UUID platformId;
        boolean awaitingSecondClick;
        long lastClickTime;

        Session(ResourceKey<Level> dimension, BlockPos townBlockPos, UUID platformId) {
            this.dimension = dimension;
            this.townBlockPos = townBlockPos.immutable();
            this.platformId = platformId;
        }

        /**
         * True when a click in {@code clickDimension} may look up the Town Centre: same
         * dimension as the session and its chunk already loaded (a lookup would load it).
         */
        boolean canResolveTown(ResourceKey<Level> clickDimension, Predicate<BlockPos> chunkLoaded) {
            return dimension.equals(clickDimension) && chunkLoaded.test(townBlockPos);
        }
    }

    private static final Map<UUID, Session> BY_PLAYER = new ConcurrentHashMap<>();

    private PlatformPathSessions() {
    }

    public static void begin(UUID playerId, ResourceKey<Level> dimension, BlockPos townBlockPos, UUID platformId) {
        BY_PLAYER.put(playerId, new Session(dimension, townBlockPos, platformId));
    }

    public static Session get(UUID playerId) {
        return BY_PLAYER.get(playerId);
    }

    public static void clear(UUID playerId) {
        BY_PLAYER.remove(playerId);
    }

    /** Drops sessions started in a dimension that is going away. */
    public static void clearDimension(ResourceKey<Level> dimension) {
        BY_PLAYER.values().removeIf(session -> session.dimension.equals(dimension));
    }

    public static void clearAll() {
        BY_PLAYER.clear();
    }
}
