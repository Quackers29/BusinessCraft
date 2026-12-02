package com.quackers29.businesscraft.fabric;

import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.client.CommonClientSetup;
import com.quackers29.businesscraft.fabric.event.FabricClientEventHooks;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Fabric client-side initialization
 */
public class FabricClientSetup implements ClientModInitializer {
    private static final Logger LOGGER = LoggerFactory.getLogger("BusinessCraft Fabric");

    @Override
    public void onInitializeClient() {
        try {
            com.quackers29.businesscraft.client.network.ClientPacketHandler.register();
            net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STOPPING.register(
                    client -> com.quackers29.businesscraft.config.ConfigLoader.shutdownHotReload());
            // CRITICAL: Register client-side packet handlers FIRST
            registerClientPackets();

            // Initialize client-side platform helpers
            PlatformAccess.client = new com.quackers29.businesscraft.fabric.platform.FabricClientHelper();
            PlatformAccess.render = new com.quackers29.businesscraft.fabric.platform.FabricRenderHelper();

            // Register client-side events
            try {
                FabricClientEventHooks.register();
            } catch (Exception e) {
                LOGGER.warn("Could not register client events", e);
            }

            // Register screens deterministically (ModInitializer has already registered MenuTypes)
            CommonClientSetup.registerScreens();

            // Initialize common client setup (key handlers, render events)
            CommonClientSetup.init();

            EntityModelLayerRegistry.registerModelLayer(
                    com.quackers29.businesscraft.client.model.TouristModel.LAYER,
                    com.quackers29.businesscraft.client.model.TouristModel::createBodyLayer);

            // Register entity renderers
            CommonClientSetup.registerRenderers((type, provider) -> {
                EntityRendererRegistry.register((net.minecraft.world.entity.EntityType) type,
                        (context) -> provider.create(context));
            });

            LOGGER.info("BusinessCraft Fabric client setup complete");
        } catch (Exception e) {
            LOGGER.error("CRITICAL: Exception in onInitializeClient", e);
            throw e;
        }
    }

    /**
     * Register client-side packet handlers
     */
    private void registerClientPackets() {
        try {
            FabricModMessages.registerClientPackets();
            LOGGER.info("Client packet handlers registered");
        } catch (Exception e) {
            LOGGER.warn("Could not register client packet handlers", e);
        }
    }
}
