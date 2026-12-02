package com.quackers29.businesscraft.util;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Block entity lookups that never force a chunk to load. {@code Level.getBlockEntity} loads the chunk
 * synchronously, so server-side code that runs on its own (ticks, tourist events, removals) must ask
 * whether the position is loaded first.
 */
public final class LoadedBlockEntities {
    private LoadedBlockEntities() {
    }

    /** The block entity of the given type at {@code pos}, or null when absent or its chunk is not loaded. */
    public static <T> T get(Level level, BlockPos pos, Class<T> type) {
        return get(pos, level::isLoaded, level::getBlockEntity, type);
    }

    /** {@code lookup} is only called for a position {@code isLoaded} accepts. */
    public static <T> T get(BlockPos pos, Predicate<BlockPos> isLoaded, Function<BlockPos, ?> lookup,
            Class<T> type) {
        if (pos == null || !isLoaded.test(pos)) {
            return null;
        }
        Object found = lookup.apply(pos);
        return type.isInstance(found) ? type.cast(found) : null;
    }
}
