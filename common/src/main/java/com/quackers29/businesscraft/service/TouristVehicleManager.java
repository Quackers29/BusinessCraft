package com.quackers29.businesscraft.service;

import com.quackers29.businesscraft.compat.vehicle.VehicleBoardingAdapter;
import com.quackers29.businesscraft.compat.vehicle.VehicleBoardingRegistry;
import com.quackers29.businesscraft.config.ConfigLoader;
import com.quackers29.businesscraft.debug.DebugConfig;
import com.quackers29.businesscraft.entity.TouristEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;

/**
 * Boards a town's waiting tourists onto stopped vehicles from the {@link VehicleBoardingRegistry}.
 */
public class TouristVehicleManager {
    private static final Logger LOGGER = LoggerFactory.getLogger(TouristVehicleManager.class);
    // Note: Access config values through ConfigLoader static fields directly to support hot-reloading
    // and avoid class load order issues with static constants that cache values

    private final VehicleBoardingRegistry vehicles;

    // Maps to track vehicle positions for movement detection
    private final VehiclePositionTracker lastVehiclePositions = new VehiclePositionTracker();

    public TouristVehicleManager() {
        this(VehicleBoardingRegistry.shared());
    }

    TouristVehicleManager(VehicleBoardingRegistry vehicles) {
        this.vehicles = vehicles;
    }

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
        List<TouristEntity> tourists = findAvailableTourists(level, searchBounds, townId);
        if (tourists.isEmpty()) {
            return 0;
        }

        for (Entity vehicle : level.getEntitiesOfClass(Entity.class, searchBounds, this::isBoardable)) {
            List<TouristEntity> waiting = tourists.stream().filter(tourist -> !tourist.isPassenger()).toList();
            if (waiting.isEmpty()) {
                break;
            }
            if (isStopped(vehicle)) {
                mountedCount += vehicles.adapterFor(vehicle).orElseThrow().board(vehicle, waiting);
            }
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
    private List<TouristEntity> findAvailableTourists(Level level, AABB bounds, UUID townId) {
        return level.getEntitiesOfClass(TouristEntity.class, bounds,
                tourist -> tourist.onGround() &&
                        !tourist.isPassenger() &&
                        townId.equals(tourist.getOriginTownId()));
    }

    private boolean isBoardable(Entity entity) {
        return vehicles.adapterFor(entity).filter(VehicleBoardingAdapter::isEnabled).isPresent();
    }

    /**
     * True when the vehicle has barely moved since it was seen on an earlier tick
     */
    private boolean isStopped(Entity vehicle) {
        Vec3 currentPos = vehicle.position();
        Vec3 lastPos = rememberPosition(vehicle, currentPos);
        if (lastPos == null) {
            DebugConfig.debug(LOGGER, DebugConfig.ENTITY_SYSTEM, "First time seeing vehicle {}", vehicle.getUUID());
            return false;
        }
        double positionChange = currentPos.distanceTo(lastPos);
        DebugConfig.debug(LOGGER, DebugConfig.ENTITY_SYSTEM, "Vehicle {} position change: {} (Threshold: {})",
                vehicle.getUUID(), positionChange, ConfigLoader.minecartStopThreshold);
        return positionChange < ConfigLoader.minecartStopThreshold;
    }

    private Vec3 rememberPosition(Entity vehicle, Vec3 position) {
        return lastVehiclePositions.update(vehicle.getUUID(), position, vehicle.level().getGameTime(),
                ConfigLoader.vehiclePositionRetentionSeconds * 20L, ConfigLoader.maxTrackedVehicles);
    }

    /**
     * Clears the tracked vehicle positions
     * Should be called when a world is unloaded or server stops
     */
    public void clearTrackedVehicles() {
        lastVehiclePositions.clear();
    }
}
