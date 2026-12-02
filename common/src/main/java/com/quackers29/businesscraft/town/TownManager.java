package com.quackers29.businesscraft.town;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.nbt.CompoundTag;
import java.util.Collections;
import com.quackers29.businesscraft.data.TownSavedData;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.quackers29.businesscraft.debug.DebugConfig;
import java.util.HashMap;
import net.minecraft.world.item.Item;
import com.quackers29.businesscraft.config.ConfigLoader;
import com.quackers29.businesscraft.town.service.TownBoundaryService;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.core.Holder;
import net.minecraft.world.item.Items;
import com.quackers29.businesscraft.town.data.TouristDestinationLearning;
import com.quackers29.businesscraft.town.utils.TownNotificationUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;

public class TownManager {
    private static final Logger LOGGER = LoggerFactory.getLogger("BusinessCraft/TownManager");
    private final TownSavedData savedData;
    private final TownBoundaryService boundaryService;
    private final ServerLevel level;

    // Static reference to the current level for context
    private static final Map<ServerLevel, TownManager> INSTANCES = new HashMap<>();

    public TownSavedData getSavedData() {
        return this.savedData;
    }

    public ServerLevel getLevel() {
        return this.level;
    }

    private TownManager(ServerLevel level) {
        this.level = level;
        this.savedData = level.getDataStorage().computeIfAbsent(
                TownSavedData::load,
                TownSavedData::create,
                TownSavedData.NAME);
        this.boundaryService = new TownBoundaryService();
        com.quackers29.businesscraft.config.ConfigLoader.setReloadExecutor(level.getServer());
        DebugConfig.debug(LOGGER, DebugConfig.TOWN_MANAGER, "TownManager initialized for level: {}",
                level.dimension().location());
    }

    public static TownManager get(ServerLevel level) {
        // Ensure Global Market persistence is properly initialized from Overworld data
        // independently of which dimension we are currently accessing
        // This prevents the "reset" bug where accessing from another dimension without
        // loading overworld data first would wipe the global market
        ServerLevel overworld = level.getServer().overworld();
        if (overworld != null) {
            overworld.getDataStorage().computeIfAbsent(com.quackers29.businesscraft.economy.MarketSavedData::load,
                    com.quackers29.businesscraft.economy.MarketSavedData::create,
                    com.quackers29.businesscraft.economy.MarketSavedData.NAME);
        }
        return INSTANCES.computeIfAbsent(level, key -> new TownManager(level));
    }

    /** Finds a town in whichever of {@code levels} holds it, or null. */
    public static <L> Town findTown(Iterable<L> levels, java.util.function.Function<L, TownManager> managers, UUID id) {
        if (id == null) {
            return null;
        }
        for (L level : levels) {
            Town town = managers.apply(level).getTown(id);
            if (town != null) {
                return town;
            }
        }
        return null;
    }

    /** Test and simulation manager that is not attached to a world. */
    TownManager(TownSavedData savedData) {
        this.level = null;
        this.savedData = savedData;
        this.boundaryService = new TownBoundaryService();
    }

    private com.quackers29.businesscraft.contract.ContractBoard headlessContracts;

    /**
     * Board used by town contract ticks. A live world uses {@link com.quackers29.businesscraft.contract.ContractBoard#get}.
     * The headless simulation attaches its own board.
     */
    public com.quackers29.businesscraft.contract.ContractBoard activeContractBoard() {
        if (headlessContracts != null) {
            return headlessContracts;
        }
        if (level != null) {
            return com.quackers29.businesscraft.contract.ContractBoard.get(level);
        }
        return null;
    }

    public void attachHeadlessContracts(com.quackers29.businesscraft.contract.ContractBoard board) {
        this.headlessContracts = board;
    }

    public void addExistingTown(Town town) {
        if (town == null) {
            return;
        }
        savedData.getTowns().put(town.getId(), town);
        markDirty();
    }

    /** Applies a biome kit the same way a newly registered town does. */
    public static void applyStartingKit(Town town, com.quackers29.businesscraft.world.BiomeRegistry.BiomeKit kit) {
        applyBiomeKit(town, kit);
    }

    public static TownManager createHeadless() {
        TownManager manager = new TownManager(TownSavedData.create());
        INSTANCES.put(null, manager);
        return manager;
    }

    static void installForTest(TownManager manager) {
        INSTANCES.put(null, manager);
    }

    /**
     * Cleans up instances that might be stale.
     * Call this when the server is stopping or restarting.
     */
    public static void clearInstances() {
        DebugConfig.debug(LOGGER, DebugConfig.TOWN_MANAGER, "Clearing {} TownManager instances", INSTANCES.size());
        INSTANCES.clear();
        com.quackers29.businesscraft.config.ConfigLoader.setReloadExecutor(null);
    }

    /** Forgets the manager of an unloaded level; its data belongs to that level's storage. */
    public static void evict(ServerLevel level) {
        INSTANCES.remove(level);
    }

    /**
     * Get all active TownManager instances across all loaded levels.
     * Platform-agnostic method to iterate through all managers.
     * 
     * @return An unmodifiable collection of all TownManager instances
     */
    public static java.util.Collection<TownManager> getAllInstances() {
        return Collections.unmodifiableCollection(INSTANCES.values());
    }

    public UUID registerTown(BlockPos pos, String name) {
        // Check minimum distance between towns
        if (!canPlaceTownAt(pos)) {
            LOGGER.warn("Attempted to place town too close to an existing town at position: {}", pos);
            return null; // Return null to indicate failure
        }

        UUID townId = UUID.randomUUID();
        DebugConfig.debug(LOGGER, DebugConfig.TOWN_MANAGER, "Registering new town. ID: {}, Name: {}, Position: {}",
                townId, name, pos);
        Town town = new Town(townId, pos, name);
        savedData.getTowns().put(townId, town);
        com.quackers29.businesscraft.world.BiomeRegistry.BiomeKit kit = null;
        if (level != null) {
            com.quackers29.businesscraft.debug.production.ProductionEventContext.setGameTick(level.getGameTime());
            // Read the block biome before town_created, so the row is not the Town default.
            String biomeIdString = level.getBiome(pos).unwrapKey().map(k -> k.location().toString())
                    .orElse("minecraft:plains");
            town.setBiome(biomeIdString);

            kit = com.quackers29.businesscraft.world.BiomeRegistry.get(biomeIdString);
            if (kit == null) {
                LOGGER.warn("TownManager: No BiomeKit found for '{}'. Defaulting to plains.", biomeIdString);
                kit = com.quackers29.businesscraft.world.BiomeRegistry.get("minecraft:plains");
            }
            if (kit == null) {
                LOGGER.error("TownManager: Failed to load 'minecraft:plains' kit! BiomeRegistry might be empty.");
            } else {
                town.setBiomeVariant(kit.variantName);
            }
        }
        com.quackers29.businesscraft.debug.production.ProductionEvents.townCreated(town);
        if (kit != null) {
            applyBiomeKit(town, kit);
        }

        savedData.setDirty();

        // Notify players in the new town boundary
        if (level != null) {
            String variant = town.getBiomeVariant() != null ? town.getBiomeVariant() : "Unknown";
            Component msg = Component.literal("New Settlement Established: " + town.getName())
                    .withStyle(ChatFormatting.GOLD)
                    .append(Component.literal(" (" + variant + ")").withStyle(ChatFormatting.YELLOW));
            TownNotificationUtils.broadcastToTown(level, town, msg);
        }

        return townId;
    }

    /**
     * Applies biome-kit starting nodes and values, respecting subsystem toggles.
     * <ul>
     * <li>Research off: unlock {@code basic_settlement} only (keeps Option C tourism /
     * tourist_cap); skip other starting nodes.</li>
     * <li>Starting stats ({@code pop}/{@code happiness}/{@code tourist}/{@code *_cap})
     * always apply.</li>
     * <li>Production off: skip ResourceRegistry stock grants (food/wood/money/…).</li>
     * </ul>
     * Package-visible for unit tests.
     */
    static void applyBiomeKit(Town town, com.quackers29.businesscraft.world.BiomeRegistry.BiomeKit kit) {
        if (kit == null || town == null) {
            return;
        }

        if (kit.startingNodes != null) {
            for (String node : kit.startingNodes) {
                String nodeId = node;
                int nodeLevel = 1;
                if (node.contains(":")) {
                    String[] parts = node.split(":");
                    nodeId = parts[0];
                    try {
                        nodeLevel = Integer.parseInt(parts[1]);
                    } catch (NumberFormatException e) {
                        LOGGER.warn("Invalid level format in starting node: {}", node);
                    }
                }

                // Tourism Option C needs basic_settlement even when research is off
                if (!ConfigLoader.researchEnabled && !"basic_settlement".equals(nodeId)) {
                    continue;
                }

                for (int i = 0; i < nodeLevel; i++) {
                    town.getUpgrades().unlockNode(nodeId);
                }
            }
        }

        if (kit.startingValues != null) {
            for (Map.Entry<String, Float> entry : kit.startingValues.entrySet()) {
                String key = entry.getKey();
                float value = entry.getValue();

                if (key.equals("pop") || key.equals("population")) {
                    town.setPopulation((int) value);
                } else if (key.equals("happiness")) {
                    town.setHappiness(value);
                } else if (key.equals("tourist")) {
                    town.addPendingTouristSpawns((int) value);
                } else if (key.endsWith("_cap") || key.endsWith("_modifier")) {
                    town.getUpgrades().addFlatModifier(key, value);
                } else if (!ConfigLoader.productionEnabled) {
                    // Resource stock only feeds production/trading loops — skip when production off
                    continue;
                } else {
                    com.quackers29.businesscraft.economy.ResourceType rt = com.quackers29.businesscraft.economy.ResourceRegistry
                            .get(key);
                    if (rt != null) {
                        net.minecraft.resources.ResourceLocation loc = rt.getCanonicalItemId();
                        Item item = (Item) com.quackers29.businesscraft.api.PlatformAccess
                                .getRegistry().getItem(loc);
                        if (item != null) {
                            town.addResource(item, (int) value);
                        } else {
                            LOGGER.warn("TownManager: Item not found for resource '{}'", key);
                        }
                    } else {
                        LOGGER.warn("TownManager: Unrecognized starting value key '{}'", key);
                    }
                }
            }
        }
    }

    /**
     * Checks if a town can be placed at the specified position based on dynamic
     * boundary calculations
     * 
     * @param pos The position to check
     * @return true if the town can be placed, false otherwise
     */
    public boolean canPlaceTownAt(BlockPos pos) {
        com.quackers29.businesscraft.util.Result<Void, com.quackers29.businesscraft.util.BCError.TownError> result = boundaryService
                .checkTownPlacement(pos, savedData.getTowns().values());

        if (result.isFailure()) {
            DebugConfig.debug(LOGGER, DebugConfig.TOWN_MANAGER, "Town placement failed: {}",
                    result.getError().getMessage());
            return false;
        }

        DebugConfig.debug(LOGGER, DebugConfig.TOWN_MANAGER, "Town placement validated at position: {}", pos);
        return true;
    }

    /**
     * Gets the detailed error message for why a town cannot be placed at a position
     * 
     * @param pos The position to check
     * @return Error message or null if placement is valid
     */
    public String getTownPlacementError(BlockPos pos) {
        com.quackers29.businesscraft.util.Result<Void, com.quackers29.businesscraft.util.BCError.TownError> result = boundaryService
                .checkTownPlacement(pos, savedData.getTowns().values());

        return result.isFailure() ? result.getError().getMessage() : null;
    }

    public Town getTown(UUID id) {
        return savedData.getTowns().get(id);
    }

    /**
     * Add a resource to a town
     * 
     * @param townId The town ID
     * @param item   The resource item
     * @param count  The amount to add
     */
    public void addResource(UUID townId, Item item, int count) {
        Town town = savedData.getTowns().get(townId);
        if (town != null) {
            town.addResource(item, count);
            savedData.setDirty();
        }
    }

    public void saveAllTowns(CompoundTag worldData) {
        CompoundTag townsTag = new CompoundTag();
        savedData.getTowns().forEach((id, town) -> {
            CompoundTag townTag = new CompoundTag();
            town.save(townTag);
            townsTag.put(id.toString(), townTag);
        });
        worldData.put("towns", townsTag);

        savedData.setDirty();
    }

    public void loadAllTowns(CompoundTag worldData) {
        savedData.getTowns().clear();
        if (worldData.contains("towns")) {
            CompoundTag townsTag = worldData.getCompound("towns");
            townsTag.getAllKeys().forEach(key -> {
                UUID id = UUID.fromString(key);
                Town town = Town.load(townsTag.getCompound(key));
                savedData.getTowns().put(id, town);
            });
        }
    }

    public Map<UUID, Town> getAllTowns() {
        return Collections.unmodifiableMap(savedData.getTowns());
    }

    public void clearGhostTowns() {
        savedData.getTowns().entrySet().removeIf(entry -> {
            Town town = entry.getValue();
            // Define your logic to determine if a town is a "ghost town"
            return town.getPopulation() == 0; // Example: remove towns with zero population
        });
        savedData.setDirty();
    }

    public int clearAllTowns() {
        int count = savedData.getTowns().size();
        savedData.getTowns().clear();
        savedData.setDirty();
        return count;
    }

    public void onServerStopping() {
        if (level != null) {
            com.quackers29.businesscraft.block.entity.TownInterfaceEntity.flushPendingVisits(level);
        }
        if (savedData != null) {
            DebugConfig.debug(LOGGER, DebugConfig.TOWN_MANAGER, "Server stopping, marking {} towns as dirty",
                    savedData.getTowns().size());
            savedData.setDirty();
        }
    }

    public void removeTown(UUID id) {
        if (savedData.getTowns().remove(id) != null) {
            savedData.setDirty();
        }
    }

    public void removeTown(ServerLevel level, UUID id) {
        if (id == null) {
            return;
        }
        TouristDestinationLearning.purgeTownFromAllPlatforms(level, id);
        removeTown(id);
    }

    public void markDirty() {
        if (savedData != null) {
            savedData.setDirty();
        }
    }

    public void tick() {
        // The multiplayer smoke seeds a fixed scene, then waits while two clients boot.
        // Town recipes (tourism, starvation) would move population during that wait and
        // make the two clients disagree. The property is set only on that dedicated server.
        if ("setup".equals(System.getProperty("businesscraft.multiplayerSmoke"))) {
            return;
        }
        if (level != null) {
            com.quackers29.businesscraft.debug.production.ProductionEventContext.setGameTick(level.getGameTime());
        }
        for (Town town : savedData.getTowns().values()) {
            town.tick();
        }
    }
}
