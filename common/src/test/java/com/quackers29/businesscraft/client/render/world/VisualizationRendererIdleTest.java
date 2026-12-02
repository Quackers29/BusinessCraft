package com.quackers29.businesscraft.client.render.world;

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

    private final List<String> renderCalls = new ArrayList<>();
    private RenderHelper previous;

    @BeforeEach
    void recordRenderHelperUse() {
        previous = PlatformAccess.render;
        PlatformAccess.render = (RenderHelper) Proxy.newProxyInstance(
                RenderHelper.class.getClassLoader(), new Class<?>[] {RenderHelper.class},
                (proxy, method, args) -> {
                    renderCalls.add(method.getName());
                    return method.getReturnType() == boolean.class ? false : null;
                });
        VisualizationManager.getInstance().clearAll();
    }

    @AfterEach
    void restore() {
        PlatformAccess.render = previous;
        VisualizationManager.getInstance().clearAll();
    }

    @Test
    void idleRenderersReturnBeforeTouchingTheClient() {
        new PlatformVisualizationRenderer().render("stage", 0f, new Object());
        new TownBoundaryVisualizationRenderer().render("stage", 0f, new Object());

        assertEquals(List.of(), renderCalls);
    }

    @Test
    void activeVisualizationWakesOnlyItsOwnRenderer() {
        VisualizationManager.getInstance()
                .showVisualization(VisualizationManager.TYPE_PLATFORM, BlockPos.ZERO, null);

        new TownBoundaryVisualizationRenderer().render("stage", 0f, new Object());
        assertEquals(List.of(), renderCalls);

        new PlatformVisualizationRenderer().render("stage", 0f, new Object());
        assertEquals(List.of("isRenderStage"), renderCalls);
    }
}
