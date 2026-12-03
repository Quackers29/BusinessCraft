package com.quackers29.businesscraft.town.service;

import com.quackers29.businesscraft.config.GeneralConfig;
import com.quackers29.businesscraft.town.Town;

import com.quackers29.businesscraft.debug.DebugConfig;
import net.minecraft.core.BlockPos;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Collection;
import java.util.Optional;

/**
 * Town boundary calculations and validation.
 * A radius is {@link GeneralConfig#defaultBorderRadius} plus the {@code border}
 * bonus from upgrades and recipes — never derived from population.
 * Optional population-linked border growth belongs in production recipes
 * (e.g. {@code pop:>80%pop_cap;crowding:>1} → {@code border:1}), not this service.
 * Crowding compares the town to its biome starting density so the recipe stops
 * once the town has its room back.
 */
public class TownBoundaryService {
    private static final Logger LOGGER = LoggerFactory.getLogger(TownBoundaryService.class);

    /**
     * Boundary radius for a town (delegates to {@link Town#getBoundaryRadius()}).
     */
    public int calculateBoundaryRadius(Town town) {
        if (town == null) {
            DebugConfig.debug(LOGGER, DebugConfig.TOWN_DATA_SYSTEMS, "Cannot calculate boundary for null town");
            return GeneralConfig.get().defaultBorderRadius;
        }

        int radius = town.getBoundaryRadius();
        DebugConfig.debug(LOGGER, DebugConfig.TOWN_DATA_SYSTEMS,
                "Boundary radius for town {}: {} blocks (border modifier)",
                town.getName(), radius);
        return radius;
    }

    /**
     * Validates new town placement: distance must be &gt;= defaultBorder + existing border.
     *
     * @return why the position is refused, or empty if a town can be placed there
     */
    public Optional<String> checkTownPlacement(BlockPos newTownPos, Collection<Town> existingTowns) {
        if (newTownPos == null) {
            return Optional.of("Town position cannot be null");
        }

        if (existingTowns == null || existingTowns.isEmpty()) {
            DebugConfig.debug(LOGGER, DebugConfig.TOWN_DATA_SYSTEMS,
                    "No existing towns to check placement against at {}", newTownPos);
            return Optional.empty();
        }

        int newTownBoundary = GeneralConfig.get().defaultBorderRadius;

        for (Town existingTown : existingTowns) {
            double distance = Math.sqrt(newTownPos.distSqr(existingTown.getPosition()));
            double requiredDistance = newTownBoundary + existingTown.getBoundaryRadius();

            if (distance < requiredDistance) {
                String errorMessage = String.format(
                        "Town too close to existing town '%s' - distance: %.1f, required: %.1f (your boundary: %d + their boundary: %d)",
                        existingTown.getName(), distance, requiredDistance, newTownBoundary,
                        existingTown.getBoundaryRadius());

                DebugConfig.debug(LOGGER, DebugConfig.TOWN_DATA_SYSTEMS,
                        "Town placement blocked: {}", errorMessage);

                return Optional.of(errorMessage);
            }
        }

        DebugConfig.debug(LOGGER, DebugConfig.TOWN_DATA_SYSTEMS,
                "Town placement validated successfully at {} with {} existing towns checked",
                newTownPos, existingTowns.size());

        return Optional.empty();
    }

    /**
     * Minimum distance required between two towns (sum of border radii).
     * Null sides use {@link GeneralConfig#defaultBorderRadius}.
     */
    public double getMinimumDistanceRequired(Town town1, Town town2) {
        if (town1 == null && town2 == null) {
            return GeneralConfig.get().defaultBorderRadius * 2.0;
        }

        if (town1 == null) {
            return GeneralConfig.get().defaultBorderRadius + town2.getBoundaryRadius();
        }

        if (town2 == null) {
            return town1.getBoundaryRadius() + GeneralConfig.get().defaultBorderRadius;
        }

        double minDistance = town1.getBoundaryRadius() + town2.getBoundaryRadius();
        DebugConfig.debug(LOGGER, DebugConfig.TOWN_DATA_SYSTEMS,
                "Minimum distance between '{}' and '{}': {} blocks ({}+{})",
                town1.getName(), town2.getName(), minDistance,
                town1.getBoundaryRadius(), town2.getBoundaryRadius());

        return minDistance;
    }

    /**
     * Checks whether growing a town's border to {@code proposedBorderRadius} would
     * overlap another town. {@code TownUpgradeComponent} calls it before any upgrade
     * or recipe adds to the border bonus.
     *
     * @return why the expansion is refused, or empty if it is allowed
     */
    public Optional<String> checkBorderExpansion(Town expandingTown, int proposedBorderRadius,
            Collection<Town> existingTowns) {
        if (expandingTown == null) {
            return Optional.of("Expanding town cannot be null");
        }

        int currentBoundaryRadius = expandingTown.getBoundaryRadius();
        if (proposedBorderRadius <= currentBoundaryRadius) {
            return Optional.empty(); // Not actually expanding
        }

        DebugConfig.debug(LOGGER, DebugConfig.TOWN_DATA_SYSTEMS,
                "Checking border expansion for '{}': {} -> {}",
                expandingTown.getName(), currentBoundaryRadius, proposedBorderRadius);

        if (existingTowns != null) {
            for (Town otherTown : existingTowns) {
                if (otherTown.getId().equals(expandingTown.getId())) {
                    continue;
                }

                double distance = Math.sqrt(expandingTown.getPosition().distSqr(otherTown.getPosition()));
                double requiredDistance = proposedBorderRadius + otherTown.getBoundaryRadius();

                if (distance < requiredDistance) {
                    String errorMessage = String.format(
                            "Border expansion would conflict with town '%s' - distance: %.1f, would require: %.1f",
                            otherTown.getName(), distance, requiredDistance);

                    DebugConfig.debug(LOGGER, DebugConfig.TOWN_DATA_SYSTEMS,
                            "Border expansion blocked: {}", errorMessage);

                    return Optional.of(errorMessage);
                }
            }
        }

        DebugConfig.debug(LOGGER, DebugConfig.TOWN_DATA_SYSTEMS,
                "Border expansion validated for '{}' - no conflicts detected", expandingTown.getName());

        return Optional.empty();
    }
}
