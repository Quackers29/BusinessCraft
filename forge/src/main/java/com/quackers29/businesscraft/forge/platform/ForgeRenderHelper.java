package com.quackers29.businesscraft.forge.platform;

import com.quackers29.businesscraft.api.RenderHelper;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.Set;
import java.util.HashSet;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Forge implementation of RenderHelper
 */
public class ForgeRenderHelper implements RenderHelper {
    private final Map<String, OverlayRenderer> registeredOverlays = new ConcurrentHashMap<>();

    @Override
    public void renderOverlay(Object guiGraphics, float partialTick, int screenWidth, int screenHeight) {
        // This method is not used directly - overlays are registered with ForgeGui
        // Cast handled by Forge implementation
    }

    @Override
    public void registerOverlay(String overlayId, OverlayRenderer overlay) {
        registeredOverlays.put(overlayId, overlay);
        // Overlay will be rendered during RenderGameOverlayEvent
    }

    @Override
    public void unregisterOverlay(String overlayId) {
        registeredOverlays.remove(overlayId);
        // Note: Forge doesn't have a direct unregister method, but we can track it
    }

    /**
     * Get the map of registered overlays (for use by event handler)
     */
    public Map<String, OverlayRenderer> getRegisteredOverlays() {
        return registeredOverlays;
    }

    /**
     * Static handler for registering and rendering overlays
     */
    @Mod.EventBusSubscriber(modid = "businesscraft", bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
    public static class ForgeOverlayRegistry {
        private static ForgeRenderHelper renderHelper;
        private static final Set<String> registeredOverlayIds = new HashSet<>();

        public static void setRenderHelper(ForgeRenderHelper helper) {
            renderHelper = helper;
        }

        public static boolean isOverlayRegistered(String overlayId) {
            return registeredOverlayIds.contains(overlayId);
        }

        @SubscribeEvent
        public static void onRenderGuiOverlay(RenderGuiOverlayEvent.Post event) {
            // Render custom overlays after hotbar (always rendered)
            if (event.getOverlay().id().equals(VanillaGuiOverlay.HOTBAR.id())) {
                if (renderHelper != null) {
                    GuiGraphics guiGraphics = event.getGuiGraphics();
                    int screenWidth = guiGraphics.guiWidth();
                    int screenHeight = guiGraphics.guiHeight();
                    float partialTick = event.getPartialTick();

                    // Render all registered overlays
                    for (Map.Entry<String, OverlayRenderer> entry : renderHelper.getRegisteredOverlays().entrySet()) {
                        entry.getValue().render(guiGraphics, partialTick, screenWidth, screenHeight);
                    }
                }
            }
        }
    }
}
