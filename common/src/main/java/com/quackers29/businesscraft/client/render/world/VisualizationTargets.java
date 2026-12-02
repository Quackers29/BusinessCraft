package com.quackers29.businesscraft.client.render.world;

import net.minecraft.core.BlockPos;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

/** Picks which active visualizations to draw this frame, working only from their synced positions. */
public final class VisualizationTargets {
    private VisualizationTargets() {
    }

    public static <T> void forEachVisible(List<T> active, Function<T, BlockPos> positionOf, BlockPos viewer,
            int maxDistance, Predicate<BlockPos> isLoaded, Consumer<T> draw) {
        double maxDistanceSquared = (double) maxDistance * maxDistance;
        for (T entry : active) {
            BlockPos pos = positionOf.apply(entry);
            if (pos.distSqr(viewer) <= maxDistanceSquared && isLoaded.test(pos)) {
                draw.accept(entry);
            }
        }
    }
}
