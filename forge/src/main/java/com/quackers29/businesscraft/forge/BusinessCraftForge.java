package com.quackers29.businesscraft.forge;

import com.quackers29.businesscraft.forge.platform.ForgePlatformHelper;
import com.quackers29.businesscraft.forge.platform.ForgeRegistryHelper;
import com.quackers29.businesscraft.forge.platform.ForgeEventHelper;
import com.quackers29.businesscraft.forge.platform.ForgeNetworkHelper;
import com.quackers29.businesscraft.forge.platform.ForgeMenuHelper;
import com.quackers29.businesscraft.forge.platform.ForgeEntityHelper;
import com.quackers29.businesscraft.forge.platform.ForgeBlockEntityHelper;
import com.quackers29.businesscraft.forge.platform.ForgeMenuTypeHelper;
import com.quackers29.businesscraft.forge.platform.ForgeItemHandlerHelper;
import com.quackers29.businesscraft.forge.platform.ForgeNetworkMessages;

import com.quackers29.businesscraft.forge.init.ForgeModBlocks;
import com.quackers29.businesscraft.forge.init.ForgeModEntityTypes;
import com.quackers29.businesscraft.forge.init.ForgeModBlockEntities;
import com.quackers29.businesscraft.forge.init.ForgeModMenuTypes;
import com.quackers29.businesscraft.forge.network.ForgeModMessages;
import com.quackers29.businesscraft.api.PlatformHelper;
import com.quackers29.businesscraft.api.RegistryHelper;
import com.quackers29.businesscraft.api.EventHelper;
import com.quackers29.businesscraft.api.NetworkHelper;
import com.quackers29.businesscraft.api.MenuHelper;
import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.api.ClientHelper;
import com.quackers29.businesscraft.api.RenderHelper;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.server.ServerLifecycleHooks;
import net.minecraft.server.level.ServerLevel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.quackers29.businesscraft.town.TownManager;
import com.quackers29.businesscraft.config.ConfigLoader;
import com.quackers29.businesscraft.debug.DebugConfig;
import com.quackers29.businesscraft.command.ClearTownsCommand;

/**
 * Forge-specific mod entry point for BusinessCraft.
 * This class contains only Forge-specific bootstrapping code.
 * All business logic is in the common module.
 */
@Mod(BusinessCraftForge.MOD_ID)
public class BusinessCraftForge {
    public static final String MOD_ID = "businesscraft";
    private static final Logger LOGGER = LoggerFactory.getLogger(BusinessCraftForge.class);

    // Platform abstractions - these will be used by the common code
    public static final PlatformHelper PLATFORM = new ForgePlatformHelper();
    public static final RegistryHelper REGISTRY = new ForgeRegistryHelper();
    public static final EventHelper EVENTS = new ForgeEventHelper();
    public static final NetworkHelper NETWORK = new ForgeNetworkHelper();
    public static final MenuHelper MENUS = new ForgeMenuHelper();
    public static final com.quackers29.businesscraft.api.EntityHelper ENTITIES = new ForgeEntityHelper();
    public static final com.quackers29.businesscraft.api.BlockEntityHelper BLOCK_ENTITIES = new ForgeBlockEntityHelper();
    public static final com.quackers29.businesscraft.api.MenuTypeHelper MENU_TYPES = new ForgeMenuTypeHelper();
    public static final com.quackers29.businesscraft.api.ItemHandlerHelper ITEM_HANDLERS = new ForgeItemHandlerHelper();
    public static final com.quackers29.businesscraft.api.NetworkMessages NETWORK_MESSAGES = new ForgeNetworkMessages();

    // CLIENT and RENDER are initialized in ForgeClientSetup (client-side only) to
    // prevent server crashes

    static {
        // Initialize platform abstractions for common code access early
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
    }

    public BusinessCraftForge() {
        LOGGER.info("BusinessCraft Forge mod starting up");
        IEventBus modEventBus = FMLJavaModLoadingContext.get().getModEventBus();

        ((ForgeRegistryHelper) REGISTRY).register(modEventBus);

        // Initialize Forge-specific registrations
        ForgeModBlocks.register();
        ForgeModEntityTypes.register();
        ForgeModBlockEntities.register();
        ForgeModMenuTypes.register();

        modEventBus.addListener(this::commonSetup);
        modEventBus.addListener(this::onCreativeModeTabBuildContents);

        // Initialize networking
        ForgeModMessages.register();

        // Register ourselves for server and other game events
        MinecraftForge.EVENT_BUS.register(this);
        MinecraftForge.EVENT_BUS.addListener(this::onAddReloadListeners);

        // items.csv and biomes.csv may name #tags, which exist only after the datapacks load
        MinecraftForge.EVENT_BUS.addListener((net.minecraftforge.event.TagsUpdatedEvent event) ->
                ConfigLoader.onTagsLoaded(
                        event.getUpdateCause() == net.minecraftforge.event.TagsUpdatedEvent.UpdateCause.SERVER_DATA_LOAD
                                ? event.getRegistryAccess()
                                : null));

        // Register server lifecycle events
        MinecraftForge.EVENT_BUS.addListener(this::onServerStopping);
        MinecraftForge.EVENT_BUS.addListener(this::onServerStarted);
        MinecraftForge.EVENT_BUS.addListener((net.minecraftforge.event.server.ServerStoppedEvent event) ->
                com.quackers29.businesscraft.event.WorldStateReset.onServerStopped());

        MinecraftForge.EVENT_BUS.addListener(
                (net.minecraftforge.event.GameShuttingDownEvent event) -> ConfigLoader.shutdownHotReload());

        // Register the world unload event listener
        MinecraftForge.EVENT_BUS.addListener(this::onLevelUnload);

        LOGGER.info("BusinessCraft Forge initialized. Press F3+K in-game to toggle town debug overlay.");
    }

    private void commonSetup(final FMLCommonSetupEvent event) {
        LOGGER.info("BusinessCraft Forge common setup starting");

        // Loads the config and CSV registries once, and starts watching the config file
        ConfigLoader.initialize();
        event.enqueueWork(com.quackers29.businesscraft.forge.init.ForgeRecipeConditions::register);

        // Report active debug logging configuration
        DebugConfig.logActiveDebuggers();

        // Block items are now registered via RegistryObject
        LOGGER.info("Block items registered via RegistryObject");

        // Initialize server-side event handlers
        com.quackers29.businesscraft.event.PlayerBoundaryTracker.initialize();
        com.quackers29.businesscraft.event.PlatformPathHandler.initialize();
        com.quackers29.businesscraft.event.TownEventHandler.initialize();
        com.quackers29.businesscraft.api.DevShowcaseHooks.get().onServerSetup();

        LOGGER.info("BusinessCraft Forge common setup complete.");
    }

    private void onAddReloadListeners(AddReloadListenerEvent event) {
        event.addListener(new com.quackers29.businesscraft.entity.tourist.TouristLookReloadListener());
    }

    @SubscribeEvent
    public void onRegisterCommands(RegisterCommandsEvent event) {
        ClearTownsCommand.register(event.getDispatcher());

        com.quackers29.businesscraft.command.ClearContractsCommand.register(event.getDispatcher());
        com.quackers29.businesscraft.command.DumpTownDataCommand.register(event.getDispatcher());
        com.quackers29.businesscraft.command.ProductionDebugCommand.register(event.getDispatcher());
        com.quackers29.businesscraft.command.ValidateConfigCommand.register(event.getDispatcher());
        com.quackers29.businesscraft.command.ReloadConfigCommand.register(event.getDispatcher());
    }

    private void onServerStopping(ServerStoppingEvent event) {
        com.quackers29.businesscraft.debug.production.ProductionEventLog.onServerStopping();
        LOGGER.info("Server stopping, saving town data...");
        ServerLifecycleHooks.getCurrentServer().getAllLevels().forEach(level -> {
            TownManager.get((ServerLevel) level).onServerStopping();
        });

        // Clear all instances after saving to ensure a clean slate on next load
        TownManager.clearInstances();

        // Clear ContractBoard instances
        com.quackers29.businesscraft.contract.ContractBoard.clearInstances();

        // An integrated server's client keeps watching until the game closes
        if (event.getServer().isDedicatedServer()) {
            ConfigLoader.shutdownHotReload();
        }
    }

    private void onServerStarted(ServerStartedEvent event) {
        LOGGER.info("Server started, initializing town data...");
        ServerLifecycleHooks.getCurrentServer().getAllLevels().forEach(level -> {
            if (level instanceof ServerLevel) {
                ServerLevel serverLevel = (ServerLevel) level;
                // This ensures TownManager is initialized for each level
                TownManager townManager = TownManager.get(serverLevel);

                // Log number of towns loaded
                int townCount = townManager.getAllTowns().size();
                LOGGER.info("Loaded {} towns for level: {}", townCount, level.dimension().location());
            }
        });
        com.quackers29.businesscraft.debug.production.ProductionEventLog.onServerStarted(
                ServerLifecycleHooks.getCurrentServer().getServerDirectory().toPath());
    }

    private void onCreativeModeTabBuildContents(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == net.minecraft.world.item.CreativeModeTabs.BUILDING_BLOCKS) {
            // Add our Town Interface block item to the Building Blocks creative tab
            if (com.quackers29.businesscraft.init.CommonModBlocks.TOWN_INTERFACE_BLOCK != null) {
                event.accept(com.quackers29.businesscraft.init.CommonModBlocks.TOWN_INTERFACE_BLOCK.get());
            }
            if (com.quackers29.businesscraft.init.CommonModBlocks.PLATFORM_INTERFACE_BLOCK != null) {
                event.accept(com.quackers29.businesscraft.init.CommonModBlocks.PLATFORM_INTERFACE_BLOCK.get());
            }
        }
        if (event.getTabKey() == net.minecraft.world.item.CreativeModeTabs.TOOLS_AND_UTILITIES) {
            if (com.quackers29.businesscraft.init.CommonModItems.CONDUCTOR_CLIPBOARD != null) {
                event.accept(com.quackers29.businesscraft.init.CommonModItems.CONDUCTOR_CLIPBOARD.get());
            }
        }
    }

    // Add a level unload event handler
    private void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel serverLevel) {
            com.quackers29.businesscraft.event.WorldStateReset.onLevelUnload(serverLevel);
        }
    }

    @SubscribeEvent
    public void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.level instanceof ServerLevel serverLevel) {
            TownManager.get(serverLevel).tick();
            com.quackers29.businesscraft.api.DevShowcaseHooks.get().onServerLevelTick(serverLevel);
            // Only tick ContractBoard once per server tick (overworld anchor)
            com.quackers29.businesscraft.contract.ContractBoard.tickIfAnchor(serverLevel);
        }
    }
}
