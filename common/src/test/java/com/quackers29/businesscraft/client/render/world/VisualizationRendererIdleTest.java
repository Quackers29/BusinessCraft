package com.quackers29.businesscraft.client.render.world;

import com.quackers29.businesscraft.api.ClientHelper;
import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.api.RenderHelper;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class VisualizationRendererIdleTest {

    private static final RenderHelper.WorldRenderContextRecord FRAME =
            new RenderHelper.WorldRenderContextRecord(null, null, 0f);

    private final List<String> clientCalls = new ArrayList<>();
    private ClientHelper previous;

    @BeforeEach
    void recordClientUse() {
        previous = PlatformAccess.client;
        PlatformAccess.client = (ClientHelper) Proxy.newProxyInstance(
                ClientHelper.class.getClassLoader(), new Class<?>[] {ClientHelper.class},
                (proxy, method, args) -> {
                    clientCalls.add(method.getName());
                    return null;
                });
        VisualizationManager.getInstance().clearAll();
    }

    @AfterEach
    void restore() {
        PlatformAccess.client = previous;
        VisualizationManager.getInstance().clearAll();
    }

    @Test
    void idleRenderersReturnBeforeTouchingTheClient() {
        new PlatformVisualizationRenderer().render(FRAME);
        new TownBoundaryVisualizationRenderer().render(FRAME);

        assertEquals(List.of(), clientCalls);
    }

    @Test
    void activeVisualizationWakesOnlyItsOwnRenderer() {
        VisualizationManager.getInstance()
                .showVisualization(VisualizationManager.TYPE_PLATFORM, BlockPos.ZERO, null);
        clientCalls.clear();

        new TownBoundaryVisualizationRenderer().render(FRAME);
        assertEquals(List.of(), clientCalls);

        new PlatformVisualizationRenderer().render(FRAME);
        assertEquals(List.of("getClientLevel"), clientCalls);
    }
}
