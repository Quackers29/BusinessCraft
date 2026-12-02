package com.quackers29.businesscraft.client.render.world;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;

class VisualizationTargetsTest {

    @Test
    void drawsOnlySyncedPositionsThatAreInRangeAndLoaded() {
        BlockPos near = new BlockPos(10, 64, 0);
        BlockPos far = new BlockPos(500, 64, 0);
        BlockPos unloaded = new BlockPos(20, 64, 0);
        List<BlockPos> queried = new ArrayList<>();
        List<BlockPos> drawn = new ArrayList<>();

        VisualizationTargets.forEachVisible(List.of(near, far, unloaded), Function.identity(),
                new BlockPos(0, 64, 0), 128, pos -> {
                    queried.add(pos);
                    return !pos.equals(unloaded);
                }, drawn::add);

        assertEquals(List.of(near), drawn);
        assertEquals(List.of(near, unloaded), queried);
    }

    @Test
    void nothingActiveQueriesNoWorldState() {
        VisualizationTargets.forEachVisible(List.<BlockPos>of(), Function.identity(), BlockPos.ZERO, 128,
                pos -> fail("no chunk may be checked"), pos -> fail("nothing to draw"));
    }
}
