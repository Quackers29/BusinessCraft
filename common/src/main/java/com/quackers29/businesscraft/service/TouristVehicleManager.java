package com.quackers29.businesscraft.service;

import com.quackers29.businesscraft.compat.create.CreateTrainAdapter;
import com.quackers29.businesscraft.config.ConfigLoader;
import com.quackers29.businesscraft.debug.DebugConfig;
import com.quackers29.businesscraft.api.PlatformAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.vehicle.Minecart;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;
import java.util.function.Predicate;

/**
 * Manages the mounting of tourists to different vehicle types
 * Extracted from TownBlockEntity to create a more modular and maintainable
 * component
 */
public class TouristVehicleManager {
    private static final Logger LOGGER = LoggerFactory.getLogger(TouristVehicleManager.class);
    // Note: Access config values through ConfigLoader static fields directly to support hot-reloading
    // and avoid class load order issues with static constants that cache values

    private final CreateTrainAdapter createTrains = new CreateTrainAdapter();

    // Maps to track vehicle positions for movement detection
    private final VehiclePositionTracker lastVehiclePositions = new VehiclePositionTracker();

    /**
     * Attempts to mount available tourists to nearby vehicles
     *
     * @param level        The current level
     * @param pathStart    The start point of the tourist path
     * @param pathEnd      The end point of the tourist path
     * @param searchRadius The radius to search for vehicles and tourists
     * @param townId       The ID of the town
     * @return The number of tourists successfully mounted
     */
    public int mountTouristsToVehicles(Level level, BlockPos pathStart, BlockPos pathEnd,
            int searchRadius, UUID townId) {
        if (level == null || level.isClientSide || pathStart == null || pathEnd == null) {
            return 0;
        }

        int mountedCount = 0;

        // Create bounds for entity searching
        AABB searchBounds = createSearchBounds(pathStart, pathEnd, searchRadius);

        // Get tourists that can be mounted
        List<Villager> tourists = findAvailableTourists(level, searchBounds, townId);
        if (tourists.isEmpty()) {
            return 0;
        }

        // Handle mounting to Create mod trains if enabled
        if (ConfigLoader.enableCreateTrains) {
            mountedCount += mountTouristsToCreateTrains(level, searchBounds, tourists);
        }

        // Handle mounting to vanilla minecarts if enabled
        if (ConfigLoader.enableMinecarts) {
            mountedCount += mountTouristsToMinecarts(level, searchBounds, tourists);
        }

        return mountedCount;
    }

    /**
     * Creates an appropriate search bound box around the path
     */
    private AABB createSearchBounds(BlockPos start, BlockPos end, int radius) {
        return new AABB(
                Math.min(start.getX(), end.getX()) - radius,
                Math.min(start.getY(), end.getY()) - 2,
                Math.min(start.getZ(), end.getZ()) - radius,
                Math.max(start.getX(), end.getX()) + radius,
                Math.max(start.getY(), end.getY()) + 4,
                Math.max(start.getZ(), end.getZ()) + radius);
    }

    /**
     * Finds tourists that are available for mounting
     */
    private List<Villager> findAvailableTourists(Level level, AABB bounds, UUID townId) {
        return level.getEntitiesOfClass(Villager.class, bounds,
                villager -> villager.onGround() &&
                        !villager.isPassenger() &&
                        PlatformAccess.getTouristHelper().isTourist(villager) &&
                        townId.toString().equals(PlatformAccess.getTouristHelper().getOriginTownId(villager)));
    }

    /**
     * Seats tourists in stopped Create carriages
     */
    private int mountTouristsToCreateTrains(Level level, AABB bounds, List<Villager> tourists) {
        int mountedCount = 0;
        for (Entity carriage : level.getEntitiesOfClass(Entity.class, bounds, createTrains::isCarriage)) {
            if (!isStopped(carriage)) {
                continue;
            }
            List<Villager> waiting = tourists.stream().filter(tourist -> !tourist.isPassenger()).toList();
            if (waiting.isEmpty()) {
                break;
            }
            mountedCount += createTrains.board(carriage, waiting);
        }
        return mountedCount;
    }

    /**
     * True when the vehicle has barely moved since it was last seen
     */
    private boolean isStopped(Entity vehicle) {
        Vec3 currentPos = vehicle.position();
        Vec3 lastPos = rememberPosition(vehicle, currentPos);
        return lastPos != null && currentPos.distanceTo(lastPos) < ConfigLoader.minecartStopThreshold;
    }

    private Vec3 rememberPosition(Entity vehicle, Vec3 position) {
        return lastVehiclePositions.update(vehicle.getUUID(), position, vehicle.level().getGameTime(),
                ConfigLoader.vehiclePositionRetentionSeconds * 20L, ConfigLoader.maxTrackedVehicles);
    }

    /**
     * Only the plain rideable minecart carries tourists; chest, hopper, TNT,
     * furnace, spawner and command block carts do not.
     */
    static boolean isTouristMinecartType(Class<?> type) {
        return type == Minecart.class;
    }

    /**
     * Mounts tourists to vanilla minecarts
     */
    private int mountTouristsToMinecarts(Level level, AABB bounds, List<Villager> tourists) {
        int mountedCount = 0;
        List<Minecart> minecarts = level.getEntitiesOfClass(Minecart.class, bounds,
                cart -> isTouristMinecartType(cart.getClass()));

        for (Minecart minecart : minecarts) {
            // Skip if minecart already has a passenger
            if (minecart.hasPassenger(passenger -> true)) {
                continue;
            }

            Vec3 currentPos = minecart.position();
            // Stores the current position for the next check
            Vec3 lastPos = rememberPosition(minecart, currentPos);

            // Skip if this is the first time we've seen this minecart
            if (lastPos == null) {
                DebugConfig.debug(LOGGER, DebugConfig.ENTITY_SYSTEM, "First time seeing minecart {}",
                        minecart.getUUID().toString().substring(0, 8));
                continue;
            }

            // Calculate position change
            double positionChange = currentPos.distanceTo(lastPos);
            DebugConfig.debug(LOGGER, DebugConfig.ENTITY_SYSTEM, "Minecart {} position change: {} (Threshold: {})",
                    minecart.getUUID().toString().substring(0, 8),
                    String.format("%.6f", positionChange),
                    String.format("%.6f", ConfigLoader.minecartStopThreshold));

            // Only board if position change is LESS than threshold (minecart is stopped)
            if (positionChange < ConfigLoader.minecartStopThreshold) {
                Optional<Villager> touristOpt = tourists.stream()
                        .filter(tourist -> !tourist.isPassenger())
                        .findFirst();

                if (touristOpt.isPresent()) {
                    Villager tourist = touristOpt.get();
                    DebugConfig.debug(LOGGER, DebugConfig.ENTITY_SYSTEM, "Mounting tourist {} to minecart {}",
                            tourist.getStringUUID().toString().substring(0, 8),
                            minecart.getUUID().toString().substring(0, 8));
                    tourist.startRiding(minecart);
                    mountedCount++;
                }
            }
        }

        return mountedCount;
    }

    /**
     * Clears the tracked vehicle positions
     * Should be called when a world is unloaded or server stops
     */
    public void clearTrackedVehicles() {
        lastVehiclePositions.clear();
    }
}
