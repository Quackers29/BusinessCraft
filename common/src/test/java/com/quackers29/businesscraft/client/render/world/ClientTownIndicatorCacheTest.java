package com.quackers29.businesscraft.client.render.world;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ClientTownIndicatorCacheTest {

    private final ClientTownIndicatorCache cache = ClientTownIndicatorCache.get();
    private final BlockPos first = new BlockPos(0, 64, 0);
    private final BlockPos second = new BlockPos(100, 64, 0);

    @AfterEach
    void clear() {
        cache.clear();
    }

    @Test
    void radiusIsDrawnOnlyForTrackedTownsAfterTheServerAnswers() {
        cache.updateBoundaryRadius(first, 60);
        assertEquals(0, cache.size());

        cache.track(first);
        assertEquals(0, cache.getBoundaryRadius(first));

        cache.updateBoundaryRadius(first, 60);
        cache.track(first);
        assertEquals(60, cache.getBoundaryRadius(first));
    }

    @Test
    void retainOnlyForgetsTownsNoLongerVisualized() {
        cache.track(first);
        cache.track(second);

        cache.retainOnly(List.of(second));

        assertEquals(1, cache.size());
    }
}
