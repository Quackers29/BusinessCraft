package com.quackers29.businesscraft.api;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;

public interface RenderHelper {
    void renderOverlay(Object guiGraphics, float partialTick, int screenWidth, int screenHeight);

    void registerOverlay(String overlayId, OverlayRenderer overlay);

    void unregisterOverlay(String overlayId);

    @FunctionalInterface
    interface OverlayRenderer {
        void render(Object guiGraphics, float partialTick, int screenWidth, int screenHeight);
    }

    /**
     * One frame of world rendering, built by the loader once translucent blocks are drawn.
     * Client only.
     *
     * @param poseStack the level renderer's stack; geometry drawn with it is camera-relative
     */
    record WorldRenderContextRecord(PoseStack poseStack, Camera camera, float partialTick) {
    }
}
