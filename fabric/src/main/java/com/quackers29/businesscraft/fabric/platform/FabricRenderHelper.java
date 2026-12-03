package com.quackers29.businesscraft.fabric.platform;

import com.quackers29.businesscraft.api.RenderHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.gui.GuiGraphics;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Fabric implementation of RenderHelper
 * Uses Fabric API directly for overlay rendering
 */
public class FabricRenderHelper implements RenderHelper {
    private static final Logger LOGGER = LoggerFactory.getLogger(FabricRenderHelper.class);

    private final Map<String, OverlayRenderer> registeredOverlays = new ConcurrentHashMap<>();
    private static boolean hudCallbackRegistered = false;

    @Override
    public void renderOverlay(Object guiGraphics, float partialTick, int screenWidth, int screenHeight) {
        // Not used - overlays are registered with Fabric's HudRenderCallback
    }

    @Override
    public void registerOverlay(String overlayId, OverlayRenderer overlay) {
        registeredOverlays.put(overlayId, overlay);

        // Register HUD callback once for all overlays
        if (!hudCallbackRegistered) {
            HudRenderCallback.EVENT.register((guiGraphics, tickDelta) -> {
                int screenWidth = guiGraphics.guiWidth();
                int screenHeight = guiGraphics.guiHeight();

                // Render all registered overlays
                for (Map.Entry<String, OverlayRenderer> entry : registeredOverlays.entrySet()) {
                    entry.getValue().render(guiGraphics, tickDelta, screenWidth, screenHeight);
                }
            });
            hudCallbackRegistered = true;
            LOGGER.debug("Registered Fabric HUD render callback for custom overlays");
        }

        LOGGER.debug("Registered overlay: {}", overlayId);
    }

    @Override
    public void unregisterOverlay(String overlayId) {
        registeredOverlays.remove(overlayId);
        LOGGER.debug("Unregistered overlay: {}", overlayId);
    }

    /**
     * Get registered overlays (for debugging)
     */
    public Map<String, OverlayRenderer> getRegisteredOverlays() {
        return registeredOverlays;
    }
}
