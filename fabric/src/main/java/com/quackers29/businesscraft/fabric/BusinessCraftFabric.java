
package com.quackers29.businesscraft.fabric;

import com.quackers29.businesscraft.fabric.platform.*;
import com.quackers29.businesscraft.api.PlatformHelper;
import com.quackers29.businesscraft.api.RegistryHelper;
import com.quackers29.businesscraft.api.EventHelper;
import com.quackers29.businesscraft.api.NetworkHelper;
import com.quackers29.businesscraft.api.MenuHelper;
import com.quackers29.businesscraft.api.EntityHelper;
import com.quackers29.businesscraft.api.BlockEntityHelper;
import com.quackers29.businesscraft.api.MenuTypeHelper;
import com.quackers29.businesscraft.api.ItemHandlerHelper;
import com.quackers29.businesscraft.api.NetworkMessages;
import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.debug.DebugConfig;
import com.quackers29.businesscraft.fabric.init.FabricModBlocks;
import com.quackers29.businesscraft.fabric.init.FabricModEntityTypes;
import com.quackers29.businesscraft.fabric.init.FabricModBlockEntities;
import com.quackers29.businesscraft.fabric.init.FabricModMenuTypes;
import com.quackers29.businesscraft.fabric.FabricModMessages;
import com.quackers29.businesscraft.fabric.FabricModEvents;
import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
// PHASE 3.2: ResourceSyncPacket removed - replaced by ResourceViewModelSyncPacket
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import com.quackers29.businesscraft.town.TownManager;

/**
 * Fabric-specific mod entry point for BusinessCraft.
 * This class contains only Fabric-specific bootstrapping code.
 */
public class BusinessCraftFabric implements ModInitializer {

    public static final Logger LOGGER = LoggerFactory.getLogger("BusinessCraft Fabric");

    // Platform helpers - Fabric implementations
    public static final PlatformHelper PLATFORM = new FabricPlatformHelper();
    public static final RegistryHelper REGISTRY = new FabricRegistryHelper();
    public static final EventHelper EVENTS = new FabricEventHelper();
    public static final NetworkHelper NETWORK = new FabricNetworkHelper();
    public static final MenuHelper MENUS = new FabricMenuHelper();
    public static final EntityHelper ENTITIES = new FabricEntityHelper();
    public static final BlockEntityHelper BLOCK_ENTITIES = new FabricBlockEntityHelper();
    public static final MenuTypeHelper MENU_TYPES = new FabricMenuTypeHelper();
    public static final ItemHandlerHelper ITEM_HANDLERS = new FabricItemHandlerHelper();
    public static final NetworkMessages NETWORK_MESSAGES = new FabricNetworkMessages();

    // CLIENT and RENDER are initialized in FabricClientSetup (client-side only) to
    // prevent server crashes


    @Override
    public void onInitialize() {
        LOGGER.info("BusinessCraft Fabric mod starting up");

        // Initialize platform abstractions for common code access
        PlatformAccess.platform = PLATFORM;
        PlatformAccess.registry = REGISTRY;
        PlatformAccess.events = EVENTS;
        PlatformAccess.network = NETWORK;
        PlatformAccess.menus = MENUS;
        PlatformAccess.entities = ENTITIES;
        PlatformAccess.blockEntities = BLOCK_ENTITIES;
        PlatformAccess.menuTypes = MENU_TYPES;
        PlatformAccess.itemHandlers = ITEM_HANDLERS;
        PlatformAccess.networkMessages = NETWORK_MESSAGES;

        // Loads the config and CSV registries once, and starts watching the config file
        com.quackers29.businesscraft.config.ConfigLoader.initialize();
        net.fabricmc.fabric.api.resource.conditions.v1.ResourceConditions.register(
                new net.minecraft.resources.ResourceLocation(
                        com.quackers29.businesscraft.config.TownInterfaceRecipeCondition.NAMESPACE,
                        com.quackers29.businesscraft.config.TownInterfaceRecipeCondition.PATH),
                json -> com.quackers29.businesscraft.config.TownInterfaceRecipeCondition.test());
        // ClientHelper and RenderHelper will be initialized in clientSetup() - only
        // available on client side

        // Register Fabric-specific registrations
        // Register blocks and items during mod initialization
        LOGGER.info("Registering blocks and items...");
        try {
            FabricModBlocks.register();
            LOGGER.info("Blocks registered successfully");
        } catch (Exception e) {
            LOGGER.error("Failed to register blocks", e);
        }

        try {
            FabricModEntityTypes.register();
            LOGGER.info("Entity types registered successfully");
        } catch (Exception e) {
            LOGGER.error("Failed to register entity types", e);
        }

        try {
            FabricModBlockEntities.register();
            LOGGER.info("Block entities registered successfully");
        } catch (Exception e) {
            LOGGER.error("Failed to register block entities", e);
        }

        try {
            FabricModMenuTypes.register();
            LOGGER.info("Menu types registered successfully");
        } catch (Exception e) {
            LOGGER.error("Failed to register menu types", e);
        }

        // Initialize networking (S2C receivers are registered in FabricClientSetup)
        FabricModMessages.register();
        FabricVersionHandshake.registerServer();

        // Initialize common event handlers
        com.quackers29.businesscraft.event.PlayerBoundaryTracker.initialize();
        com.quackers29.businesscraft.event.PlatformPathHandler.initialize();
        com.quackers29.businesscraft.event.TownEventHandler.initialize();
        com.quackers29.businesscraft.api.DevShowcaseHooks.get().onServerSetup();

        ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(
                new com.quackers29.businesscraft.fabric.FabricTouristLookReloadListener());

        // Register events
        FabricModEvents.register();

        // Register server tick event
        ServerTickEvents.END_WORLD_TICK.register(level -> {
            TownManager.get(level).tick();
            com.quackers29.businesscraft.api.DevShowcaseHooks.get().onServerLevelTick(level);
            // Only tick ContractBoard once per server tick (overworld anchor)
            com.quackers29.businesscraft.contract.ContractBoard.tickIfAnchor(level);
        });

        // items.csv and biomes.csv may name #tags, which exist only after the datapacks load
        net.fabricmc.fabric.api.event.lifecycle.v1.CommonLifecycleEvents.TAGS_LOADED.register(
                (registries, client) -> com.quackers29.businesscraft.config.ConfigLoader
                        .onTagsLoaded(client ? null : registries));

        // Register server lifecycle events to capture server instance
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STARTING.register(server -> {
            FabricModMessages.setServer(server);
        });

        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            com.quackers29.businesscraft.api.ProductionTelemetry.get().onServerStarted(
                    server.getServerDirectory().toPath());
        });

        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            com.quackers29.businesscraft.api.ProductionTelemetry.get().onServerStopping();
            LOGGER.info("Server stopping, saving town data...");
            server.getAllLevels().forEach(level -> {
                TownManager.get(level).onServerStopping();
            });
            FabricModMessages.setServer(null);
            com.quackers29.businesscraft.contract.ContractBoard.clearInstances();
            com.quackers29.businesscraft.town.TownManager.clearInstances();
            // An integrated server's client keeps watching until the game closes
            if (server.isDedicatedServer()) {
                com.quackers29.businesscraft.config.ConfigLoader.shutdownHotReload();
            }
        });

        net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents.UNLOAD.register(
                (server, level) -> com.quackers29.businesscraft.event.WorldStateReset.onLevelUnload(level));
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPED.register(
                server -> com.quackers29.businesscraft.event.WorldStateReset.onServerStopped());

        net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents
                .modifyEntriesEvent(net.minecraft.world.item.CreativeModeTabs.BUILDING_BLOCKS)
                .register(entries -> {
                    if (com.quackers29.businesscraft.init.CommonModBlocks.TOWN_INTERFACE_BLOCK != null) {
                        entries.accept(com.quackers29.businesscraft.init.CommonModBlocks.TOWN_INTERFACE_BLOCK.get());
                    }
                    if (com.quackers29.businesscraft.init.CommonModBlocks.PLATFORM_INTERFACE_BLOCK != null) {
                        entries.accept(com.quackers29.businesscraft.init.CommonModBlocks.PLATFORM_INTERFACE_BLOCK.get());
                    }
                });

        net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents
                .modifyEntriesEvent(net.minecraft.world.item.CreativeModeTabs.TOOLS_AND_UTILITIES)
                .register(entries -> {
                    if (com.quackers29.businesscraft.init.CommonModItems.CONDUCTOR_CLIPBOARD != null) {
                        entries.accept(com.quackers29.businesscraft.init.CommonModItems.CONDUCTOR_CLIPBOARD.get());
                    }
                });

        LOGGER.info("BusinessCraft Fabric initialized successfully!");
    }
}
