package com.quackers29.businesscraft.town.data;

import com.quackers29.businesscraft.config.TouristConfig;
import com.quackers29.businesscraft.mc.McCoords;
import com.quackers29.businesscraft.entity.TouristEntity;
import com.quackers29.businesscraft.platform.Platform;
import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.TownManager;
import com.quackers29.businesscraft.town.utils.TouristAllocationTracker;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.quackers29.businesscraft.debug.DebugConfig;

import java.util.*;

/**
 * Helper class for tourist spawning and destination selection.
 * Extracted from TownBlockEntity to improve code organization.
 * 
 * This class handles the complex tourist spawning logic including
 * destination selection, spawn position calculation, and tourist entity
 * creation.
 */
public class TouristSpawningHelper {
    private static final int SPAWN_ATTEMPTS = 3;

    private static final Logger LOGGER = LoggerFactory.getLogger(TouristSpawningHelper.class);

    // Special UUID for "any town" destination
    private static final UUID ANY_TOWN_DESTINATION = new UUID(0, 0);

    private final Random random = new Random();

    /**
     * Attempts to spawn a tourist on the specified platform
     * 
     * @param level        The level
     * @param town         The origin town
     * @param platform     The platform to spawn on
     * @param originTownId The ID of the origin town
     * @return true if a tourist was spawned, false otherwise
     */
    public boolean spawnTouristOnPlatform(Level level, Town town, Platform platform, UUID originTownId) {
        // Skip if town can't support more tourists
        if (!town.canAddMoreTourists()) {
            DebugConfig.debug(LOGGER, DebugConfig.TOURIST_SPAWNING,
                    "Cannot spawn tourist - town {} at maximum capacity ({}/{})",
                    town.getName(), town.getTouristCount(), town.getMaxTourists());
            return false;
        }

        BlockPos startPos = McCoords.pos(platform.getStartPos());
        BlockPos endPos = McCoords.pos(platform.getEndPos());

        if (startPos == null || endPos == null)
            return false;

        int spread = platform.getSpread();
        int radius = platform.getSearchRadius();
        int band = Math.max(spread, 1);

        // Count existing tourists in the platform area, wide enough for the spawn spread.
        AABB pathBounds = new AABB(
                Math.min(startPos.getX(), endPos.getX()) - band,
                Math.min(startPos.getY(), endPos.getY()) - 2,
                Math.min(startPos.getZ(), endPos.getZ()) - band,
                Math.max(startPos.getX(), endPos.getX()) + band,
                Math.max(startPos.getY(), endPos.getY()) + 3,
                Math.max(startPos.getZ(), endPos.getZ()) + band);

        List<Villager> existingTourists = level.getEntitiesOfClass(Villager.class, pathBounds);

        // Use configurable max tourists per platform
        if (existingTourists.size() < TouristConfig.get().maxPerTown) {
            // Select a destination for the tourist
            UUID destinationTownId = selectTouristDestination(level, platform, originTownId);
            if (destinationTownId == null) {
                return false;
            }

            // Retry until a free spot is found, up to SPAWN_ATTEMPTS
            for (int attempt = 0; attempt < SPAWN_ATTEMPTS; attempt++) {
                double progress = random.nextDouble();
                double lateral = spread == 0 ? 0 : (random.nextDouble() * 2.0 - 1.0) * spread;
                double[] xz = com.quackers29.businesscraft.platform.PlatformSpawn.point(
                        startPos, endPos, progress, lateral, spread, radius);
                int x = (int) Math.round(xz[0]);
                int z = (int) Math.round(xz[1]);
                BlockPos spawnPos = findStandingPos(level, x, z, startPos.getY(), radius);
                if (spawnPos == null) {
                    continue;
                }

                // Check if the position is already occupied
                boolean isOccupied = existingTourists.stream()
                        .anyMatch(v -> {
                            BlockPos villagerPos = v.blockPosition();
                            return Math.abs(villagerPos.getX() - spawnPos.getX()) < 1 &&
                                    Math.abs(villagerPos.getZ() - spawnPos.getZ()) < 1;
                        });

                if (!isOccupied) {
                    // Get destination town name for the tourist tag
                    String destinationName = "Destination N/A";
                    if (level instanceof ServerLevel serverLevel) {
                        Town destTown = TownManager.get(serverLevel).getTown(destinationTownId);
                        if (destTown != null) {
                            destinationName = destTown.getName();
                        }
                    }

                    // Spawn the tourist
                    if (spawnTourist(level, spawnPos, town, platform, destinationTownId, destinationName)) {
                        return true;
                    }
                }
            }
        }

        return false;
    }

    /**
     * Selects a destination town for a tourist based on platform configuration and
     * town population
     * 
     * @param level        The level
     * @param platform     The platform the tourist is spawning from
     * @param originTownId The ID of the origin town
     * @return The selected destination town ID, or null if no valid destination
     *         found
     */
    public UUID selectTouristDestination(Level level, Platform platform, UUID originTownId) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return null;
        }

        com.quackers29.businesscraft.platform.DestinationMode mode = platform.getDestinationMode();
        if (mode == com.quackers29.businesscraft.platform.DestinationMode.ANY) {
            return ANY_TOWN_DESTINATION;
        }
        if (mode == com.quackers29.businesscraft.platform.DestinationMode.AUTO) {
            return TouristDestinationLearning.selectAutoDestination(serverLevel, platform, originTownId, random);
        }

        // SPECIFIC — enabled allow-list
        Map<UUID, Boolean> platformDestinations = platform.getDestinations();

        // If no specific destinations are set or all destinations are disabled,
        // SPECIFIC mode cannot pick a target.
        if (platformDestinations.isEmpty() || platform.hasNoEnabledDestinations()) {
            return null;
        }

        // Filter to only enabled destinations
        List<UUID> enabledDestinations = new ArrayList<>();
        for (Map.Entry<UUID, Boolean> entry : platformDestinations.entrySet()) {
            if (entry.getValue()) {
                enabledDestinations.add(entry.getKey());
            }
        }

        if (enabledDestinations.isEmpty()) {
            return null;
        }

        // Select a destination based on population weights and fairness
        return selectFairTownByPopulation(serverLevel, enabledDestinations, originTownId);
    }

    /**
     * Selects a town based on population and fair allocation
     * 
     * @param serverLevel  The server level
     * @param allowedTowns List of allowed town IDs, or null for all towns except
     *                     current
     * @param originTownId The ID of the origin town to exclude
     * @return The selected town ID, or null if no valid towns found
     */
    public UUID selectFairTownByPopulation(ServerLevel serverLevel, List<UUID> allowedTowns, UUID originTownId) {
        TownManager townManager = TownManager.get(serverLevel);
        Map<UUID, Town> allTowns = townManager.getAllTowns();

        // Remove current town from options
        Map<UUID, Town> possibleTowns = new HashMap<>(allTowns);
        possibleTowns.remove(originTownId);

        // Filter to only allowed towns if specified
        if (allowedTowns != null) {
            possibleTowns.keySet().retainAll(allowedTowns);
        }

        if (possibleTowns.isEmpty()) {
            return null;
        }

        // Create a map of town ID to population for the tracker
        Map<UUID, Integer> populationMap = new HashMap<>();
        for (Map.Entry<UUID, Town> entry : possibleTowns.entrySet()) {
            populationMap.put(entry.getKey(), (int) entry.getValue().getPopulation());
        }

        // Use our allocation tracker to select a fair destination
        return TouristAllocationTracker.selectFairDestination(originTownId, populationMap);
    }

    /**
     * Feet position on solid ground near the path height, with room to stand. Null in an unloaded
     * chunk: a path can reach past the chunks its Platform Interface keeps loaded.
     */
    private static BlockPos findStandingPos(Level level, int x, int z, int pathY, int verticalRange) {
        if (!level.isLoaded(new BlockPos(x, pathY, z))) {
            return null;
        }
        int top = pathY + 2;
        int bottom = pathY - Math.max(2, verticalRange);
        for (int y = top; y >= bottom; y--) {
            BlockPos feet = new BlockPos(x, y, z);
            if (!level.getBlockState(feet).isAir() || !level.getBlockState(feet.above()).isAir()) {
                continue;
            }
            BlockPos ground = feet.below();
            if (!level.getBlockState(ground).getCollisionShape(level, ground).isEmpty()) {
                return feet;
            }
        }
        return null;
    }

    /** Counts a newly spawned tourist against its origin town and destination allocation. */
    static void registerSpawn(Town originTown, UUID destinationTownId) {
        originTown.addTourist();
        TouristAllocationTracker.recordTouristSpawn(originTown.getId(), destinationTownId);
    }

    /**
     * Spawns a tourist villager at the specified location
     * 
     * @param level             The level
     * @param pos               The spawn position
     * @param originTown        The origin town
     * @param platform          The platform
     * @param destinationTownId The destination town ID
     * @param destinationName   The destination town name
     */
    private boolean spawnTourist(Level level, BlockPos pos, Town originTown, Platform platform,
            UUID destinationTownId, String destinationName) {
        if (level.getBlockState(pos).isAir() && level.getBlockState(pos.above()).isAir()) {
            // Create our custom TouristEntity instead of a regular Villager
            TouristEntity tourist = new TouristEntity(
                    (net.minecraft.world.entity.EntityType<TouristEntity>) PlatformAccess.getEntities()
                            .getTouristEntityType(),
                    level,
                    originTown,
                    platform,
                    destinationTownId,
                    destinationName);

            // Position the tourist
            tourist.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);

            // Spawn the entity into the world
            boolean success = level.addFreshEntity(tourist);

            if (success) {
                DebugConfig.debug(LOGGER, DebugConfig.TOURIST_SPAWNING, "Spawned tourist at {} from {} to {}", pos,
                        originTown.getName(), destinationName);

                if (level instanceof net.minecraft.server.level.ServerLevel serverLevel) {
                    com.quackers29.businesscraft.entity.TouristEffects.playSpawn(
                            serverLevel, tourist.position());
                }

                registerSpawn(originTown, destinationTownId);
            }
            return success;
        }
        return false;
    }
}
