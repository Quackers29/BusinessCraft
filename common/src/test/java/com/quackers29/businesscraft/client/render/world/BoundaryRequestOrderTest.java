package com.quackers29.businesscraft.client.render.world;

import com.quackers29.businesscraft.testutil.McBootstrap;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class BoundaryRequestOrderTest {

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @AfterEach
    void clear() {
        ClientTownIndicatorCache.get().clear();
        VisualizationManager.getInstance().clearAll();
    }

    @Test
    void anImmediateReplyIsKept() {
        BlockPos pos = new BlockPos(4, 64, 4);
        TownBoundaryVisualizationRenderer.requestBoundaries(List.of(pos),
                sent -> ClientTownIndicatorCache.get().updateBoundaryRadius(sent, 40));

        assertEquals(40, ClientTownIndicatorCache.get().getBoundaryRadius(pos));
    }

    @Test
    void visualizationsCanBeReadWhileChanging() throws InterruptedException {
        VisualizationManager manager = VisualizationManager.getInstance();
        AtomicBoolean running = new AtomicBoolean(true);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Thread writer = new Thread(() -> {
            try {
                for (int i = 0; i < 20_000; i++) {
                    manager.showVisualization(VisualizationManager.TYPE_PLATFORM, new BlockPos(i % 40, 64, 0), null);
                }
            } catch (Throwable t) {
                failure.set(t);
            } finally {
                running.set(false);
            }
        });
        writer.start();
        while (running.get()) {
            manager.shouldShowVisualization(VisualizationManager.TYPE_PLATFORM, new BlockPos(-1, 64, 0));
            manager.getActiveVisualizations(VisualizationManager.TYPE_PLATFORM);
        }
        writer.join();
        assertNull(failure.get());
    }
}
