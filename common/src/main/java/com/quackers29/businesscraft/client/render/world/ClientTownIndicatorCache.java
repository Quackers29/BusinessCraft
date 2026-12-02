package com.quackers29.businesscraft.client.render.world;

import com.quackers29.businesscraft.client.ClientStateReset;
import net.minecraft.core.BlockPos;

import java.util.Collection;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Client-side per-position state for Town Interface indicators: the boundary radius the server last
 * sent for each town being visualized. Belongs to the current world and is dropped with it.
 */
public final class ClientTownIndicatorCache {
    private static final int MIN_DRAWN_RADIUS = 5;
    private static final ClientTownIndicatorCache INSTANCE = new ClientTownIndicatorCache();

    static {
        ClientStateReset.registerLevel("townIndicators", INSTANCE::clear);
    }

    /** Radius per tracked town; 0 until the server answers. */
    private final Map<BlockPos, Integer> boundaryRadii = new ConcurrentHashMap<>();

    private ClientTownIndicatorCache() {
    }

    public static ClientTownIndicatorCache get() {
        return INSTANCE;
    }

    public void track(BlockPos pos) {
        boundaryRadii.putIfAbsent(pos.immutable(), 0);
    }

    /** Applies a server answer. Ignored for towns that are no longer being visualized. */
    public void updateBoundaryRadius(BlockPos pos, int radius) {
        boundaryRadii.computeIfPresent(pos, (key, old) -> radius);
    }

    /** The radius to draw, or 0 when there is nothing to draw yet. */
    public int getBoundaryRadius(BlockPos pos) {
        int radius = boundaryRadii.getOrDefault(pos, 0);
        return radius > 0 ? Math.max(radius, MIN_DRAWN_RADIUS) : 0;
    }

    public void retainOnly(Collection<BlockPos> positions) {
        boundaryRadii.keySet().retainAll(positions);
    }

    public int size() {
        return boundaryRadii.size();
    }

    public void clear() {
        boundaryRadii.clear();
    }
}
