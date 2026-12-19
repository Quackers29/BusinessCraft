package com.quackers29.businesscraft.town.data;

import com.quackers29.businesscraft.mc.Currency;
import com.quackers29.businesscraft.config.TouristConfig;
import com.quackers29.businesscraft.config.EconomyConfig;
import com.quackers29.businesscraft.mc.McCoords;
import com.quackers29.businesscraft.mc.McIds;
import com.quackers29.businesscraft.api.ITownDataProvider;
import com.quackers29.businesscraft.economy.JourneyProgress;
import com.quackers29.businesscraft.economy.TouristPaymentCalculator;
import com.quackers29.businesscraft.entity.TouristEntity;
import com.quackers29.businesscraft.platform.Platform;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.TownManager;
import com.quackers29.businesscraft.town.utils.TownNotificationUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;

import net.minecraft.world.phys.AABB;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.quackers29.businesscraft.debug.DebugConfig;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Helper class for visitor processing and tourist management.
 * Extracted from TownBlockEntity to improve code organization.
 * 
 * This class handles the complex visitor detection, processing, and reward
 * calculation
 * while maintaining separation from the main block entity.
 */
public class VisitorProcessingHelper {
    /** Ticks a visitor must stand still in a platform area before the arrival is paid. */
    public static final int ARRIVAL_DWELL_TICKS = 40;
    private static final double ARRIVAL_STILL_THRESHOLD = 0.001;

    private static final Logger LOGGER = LoggerFactory.getLogger(VisitorProcessingHelper.class);

    // Constants
    private static final UUID ANY_TOWN_DESTINATION = new UUID(0, 0);

    private final VisitorDwellTracker dwellTracker = new VisitorDwellTracker();

    /**
     * Processes the visitors standing on {@code platforms} and pays out a buffer that is due.
     *
     * @param platforms      the town's enabled platforms that are currently loaded
     * @param visitBuffer    the visit buffer for grouping arrivals
     * @param changeCallback invoked when changes occur
     */
    public void processVisitors(ServerLevel serverLevel, Town thisTown, List<Platform> platforms,
            VisitBuffer visitBuffer, Runnable changeCallback) {
        UUID townId = thisTown.getId();
        BlockPos townBlockPos = thisTown.getPosition();

        // Create a list to collect all nearby villagers across all platforms
        List<TouristEntity> allNearbyTourists = new ArrayList<>();

        // Check each platform for visitors
        for (Platform platform : platforms) {
            BlockPos startPos = McCoords.pos(platform.getStartPos());
            BlockPos endPos = McCoords.pos(platform.getEndPos());

            // Create capsule-shaped AABB around the platform path
            int searchRadius = platform.getSearchRadius();
            AABB platformBounds = new AABB(
                    Math.min(startPos.getX(), endPos.getX()) - searchRadius,
                    Math.min(startPos.getY(), endPos.getY()) - 2,
                    Math.min(startPos.getZ(), endPos.getZ()) - searchRadius,
                    Math.max(startPos.getX(), endPos.getX()) + searchRadius,
                    Math.max(startPos.getY(), endPos.getY()) + 4,
                    Math.max(startPos.getZ(), endPos.getZ()) + searchRadius);

            List<TouristEntity> platformTourists = serverLevel.getEntitiesOfClass(TouristEntity.class, platformBounds);
            allNearbyTourists.addAll(platformTourists);
        }

        // Overlapping platform areas report the same villager more than once
        List<TouristEntity> visitors = VisitorDwellTracker.distinctPresent(
                allNearbyTourists, Entity::getUUID, Entity::isRemoved);

        dwellTracker.retainOnly(visitors.stream().map(Entity::getUUID).collect(Collectors.toSet()));

        // Process visitors that have been standing still long enough
        for (TouristEntity tourist : visitors) {
            if (processIndividualVisitor(tourist, townBlockPos, townId, visitBuffer, serverLevel)) {
                if (changeCallback != null) {
                    changeCallback.run();
                }
            }
        }

        // Process the visit buffer if it's ready
        if (visitBuffer.shouldProcess()) {
            processVisitBuffer(visitBuffer, thisTown, thisTown, serverLevel, townBlockPos, thisTown.getName(),
                    changeCallback);
        }
    }

    /**
     * Pays out buffered arrivals now, without waiting for the batching timeout. Their tourists are
     * already gone, so this must run before the buffer is lost on unload or shutdown.
     *
     * @param serverLevel null when there is no world to notify (tests)
     */
    public void flushVisitBuffer(VisitBuffer visitBuffer, Town thisTown, ServerLevel serverLevel,
            BlockPos townBlockPos) {
        if (thisTown == null || visitBuffer.getVisitorCount() == 0) {
            return;
        }
        // No change callback: the block entity may be unloading and must not push block updates
        processVisitBuffer(visitBuffer, thisTown, thisTown, serverLevel, townBlockPos, thisTown.getName(), null);
    }

    /**
     * Processes an individual visiting tourist
     * 
     * @param tourist      The tourist to process
     * @param townBlockPos The position of the town block
     * @param townId       The UUID of the town
     * @param visitBuffer  The visit buffer for grouping arrivals
     * @param serverLevel  The server level
     * @return true if the villager was processed (removed), false otherwise
     */
    private boolean processIndividualVisitor(TouristEntity tourist, BlockPos townBlockPos, UUID townId,
            VisitBuffer visitBuffer, ServerLevel serverLevel) {

        if (tourist.isRemoved()) {
            return false;
        }

        VisitorDwellTracker.Observation observation = dwellTracker.observe(
                tourist.getUUID(),
                tourist.position(),
                serverLevel.getGameTime(),
                ARRIVAL_DWELL_TICKS,
                ARRIVAL_STILL_THRESHOLD);

        if (observation == VisitorDwellTracker.Observation.MOVED) {
            tourist.clearRideThroughTownId();
        }

        // Moving (likely on transport) or not yet at rest for the dwell time
        if (observation != VisitorDwellTracker.Observation.ARRIVED) {
            return false;
        }

        UUID originTownId = tourist.getOriginTownId();
        UUID destinationTownId = tourist.getDestinationTownId();
        boolean openTicket = tourist.isAnyTownDestination();

        // Process tourists if:
        // 1. This is their specific destination town, OR
        // 2. They have the ANY_TOWN_DESTINATION and this isn't their origin town
        if (originTownId == null || originTownId.equals(townId)
                || !(openTicket || townId.equals(destinationTownId))) {
            return false;
        }

        if (townId.equals(tourist.getRideThroughTownId())) {
            return false;
        }
        String originPlatformId = tourist.getSpawnPlatformId() == null ? null : tourist.getSpawnPlatformId().toString();
        if (openTicket && !TouristAlightDecision.shouldAlightAtOpenStop(
                townId,
                originTownId,
                tourist.getTotalDistanceTraveled(),
                tourist.getRideOnSkips(),
                serverLevel.getRandom())) {
            tourist.setRideThroughTownId(townId);
            tourist.incrementRideOnSkips();
            TouristDestinationLearning.onPassedStop(serverLevel,
                    TouristDestinationLearning.originPlatform(serverLevel, originTownId, originPlatformId),
                    townId);
            return false;
        }

        // Look up the origin town to get its actual current position
        Town originTown = TownManager.get(serverLevel).getTown(originTownId);
        BlockPos originPos;

        if (originTown != null) {
            // Use the actual town's position
            originPos = originTown.getPosition();
        } else {
            // Fallback to where the tourist started if the town is not found
            originPos = tourist.getSpawnPosition();
            LOGGER.warn("Origin town {} not found, using the tourist's spawn position: {}", originTownId, originPos);
        }

        visitBuffer.addVisitor(originTownId, originPos);

        // CORE CHANGE: Use the actual distance the tourist *traveled* (from TouristEntity)
        // instead of the old town A to B Euclidean distance. This is what the user requested.
        double straightLineDistance = Math.sqrt(originPos.distSqr(townBlockPos));
        double distance = clampTraveledDistance(tourist.getTotalDistanceTraveled(), straightLineDistance);
        DebugConfig.debug(LOGGER, DebugConfig.VISITOR_PROCESSING,
                "TOURIST DISTANCE - Town: {}, From: {}, Origin town pos: {}, Destination town pos: {}, raw: {}, straight-line: {}, used: {}",
                townId, tourist.getOriginTownName(), originPos, townBlockPos,
                tourist.getTotalDistanceTraveled(), straightLineDistance, distance);

        // Store the distance in the visitor info for later payment calculation
        visitBuffer.updateVisitorDistance(originTownId, distance);

        long tripDurationTicks = Math.max(0L, serverLevel.getGameTime() - tourist.getSpawnTime());
        com.quackers29.businesscraft.api.ProductionTelemetry.get().touristAccepted(
                townId, originTownId, tourist.getUUID(), tourist.getId(),
                tourist.getTotalDistanceTraveled(), straightLineDistance, distance, tripDurationTicks);
        TouristDestinationLearning.onArrival(serverLevel,
                TouristDestinationLearning.originPlatform(serverLevel, originTownId, originPlatformId),
                townId, distance, tripDurationTicks);

        // Decrement the origin town's tourist count
        if (originTown != null) {
            originTown.removeTourist();

            DebugConfig.debug(LOGGER, DebugConfig.TOWN_DATA_SYSTEMS,
                    "Removed tourist from town {}, count now {}/{}",
                    originTown.getName(), originTown.getTouristCount(), originTown.getMaxTourists());
        }

        com.quackers29.businesscraft.entity.TouristEffects.playArrival(
                serverLevel, tourist.position(), tourist.getTotalDistanceTraveled());

        tourist.remove(Entity.RemovalReason.DISCARDED);
        return true; // Tourist was processed and removed
    }

    /**
     * Processes the visit buffer when ready, handling payments and notifications
     */
    private void processVisitBuffer(VisitBuffer visitBuffer, ITownDataProvider provider, Town thisTown,
            ServerLevel serverLevel, BlockPos townBlockPos, String townName, Runnable changeCallback) {

        List<ITownDataProvider.VisitHistoryRecord> newVisits = visitBuffer.processVisits();
        if (newVisits.isEmpty())
            return;

        // Add to the town data provider (single source of truth)
        for (ITownDataProvider.VisitHistoryRecord record : newVisits) {
            try {
                // Payable path length, before payment clears the buffer's distance map.
                double averageDistance = visitBuffer.getAverageDistance(record.getOriginTownId());
                int tierBefore = JourneyProgress.townLevel(
                        thisTown.getTotalTouristDistance(), EconomyConfig.get().notorietyDistances);
                if (provider == thisTown) {
                    thisTown.recordVisit(record.getOriginTownId(), record.getCount(),
                            record.getOriginPos(), averageDistance);
                } else {
                    provider.recordVisit(record.getOriginTownId(), record.getCount(), record.getOriginPos());
                }
                int tierAfter = JourneyProgress.townLevel(
                        thisTown.getTotalTouristDistance(), EconomyConfig.get().notorietyDistances);

                // Each visitor should be processed by adding them to the town's tally
                for (int i = 0; i < record.getCount(); i++) {
                    thisTown.addVisitor(record.getOriginTownId());
                }

                // Calculate payment based on travel distance
                int payment = calculatePayment(visitBuffer, record);

                long before = thisTown.getResourceCount("money");
                double exactBefore = before + thisTown.getEconomy().getResources().getFractions()
                        .getOrDefault("money", 0.0);
                ArrivalReward.grant(thisTown, record.getOriginTownId(), payment);
                long after = thisTown.getResourceCount("money");
                double exactAfter = after + thisTown.getEconomy().getResources().getFractions()
                        .getOrDefault("money", 0.0);
                com.quackers29.businesscraft.api.ProductionTelemetry.get().touristArrival(thisTown,
                        record.getOriginTownId(), record.getCount(), averageDistance, payment,
                        after - before);

                // Check for milestone achievements and deliver rewards (using distance from
                // before payment clearing)
                DistanceMilestoneHelper.MilestoneResult milestoneResult = DistanceMilestoneHelper
                        .checkMilestones(averageDistance, record.getCount());

                // Create bundled tourist arrival reward (combines fare + milestone rewards)
                String originTownName = resolveTownName(serverLevel, record.getOriginTownId());
                UUID rewardId = null;
                if (payment > 0 || milestoneResult.hasRewards()) {
                    rewardId = addBundledTouristReward(thisTown, originTownName, payment, milestoneResult,
                            record.getCount(), averageDistance);
                    // Trigger callback to update client sync after bundled reward is added
                    if (changeCallback != null) {
                        changeCallback.run();
                    }
                }
                com.quackers29.businesscraft.api.ProductionTelemetry.get().touristBatchPaid(
                        thisTown, record.getOriginTownId(), rewardId, record.getCount(), averageDistance,
                        payment, before, after, exactBefore, exactAfter,
                        milestoneResult.hasRewards() ? milestoneResult.rewards.size() : 0);

                // Send grouped notification with payment and milestone information
                if (serverLevel != null && TouristConfig.get().notifyOnDeparture) {
                    String progress = JourneyProgress.arrivalDetail(
                            averageDistance,
                            TouristConfig.get().levelDistances,
                            thisTown.getTotalTouristDistance(),
                            EconomyConfig.get().notorietyDistances);
                    TownNotificationUtils.notifyTouristArrivals(
                            serverLevel,
                            townBlockPos,
                            originTownName,
                            townName,
                            record.getCount(),
                            payment,
                            averageDistance,
                            milestoneResult,
                            progress);
                    if (tierAfter > tierBefore) {
                        TownNotificationUtils.notifyNotoriety(
                                serverLevel, townBlockPos, townName,
                                JourneyProgress.townTierName(tierAfter));
                    }
                }
            } catch (Exception e) {
                LOGGER.error("Error processing visitor batch: {}", e.getMessage());
            }
        }

        // Ensure data is saved
        thisTown.markDirty();
    }

    /**
     * Clamps a tourist's traveled path distance to at most
     * {@code tourists.maxTravelDistanceMultiplier} × the straight-line
     * origin→destination distance (anti-cheat: loop-back track farming).
     *
     * @param traveledDistance     the accumulated path distance from the tourist entity
     * @param straightLineDistance the straight-line distance between origin town and destination block
     * @return the payable distance
     */
    public static double clampTraveledDistance(double traveledDistance, double straightLineDistance) {
        return Math.min(traveledDistance, TouristConfig.get().maxTravelDistanceMultiplier * straightLineDistance);
    }

    /**
     * Calculates payment for a visit record based on travel distance
     */
    private int calculatePayment(VisitBuffer visitBuffer, ITownDataProvider.VisitHistoryRecord record) {
        double averageDistance = visitBuffer.getAverageDistance(record.getOriginTownId());

        // Add detailed distance debugging
        DebugConfig.debug(LOGGER, DebugConfig.VISITOR_PROCESSING, "PAYMENT CALCULATION - VisitBuffer state: {}",
                visitBuffer.toString());
        DebugConfig.debug(LOGGER, DebugConfig.VISITOR_PROCESSING,
                "PAYMENT CALCULATION - Processing visitor from townId: {}, Visitors stored in buffer: {}, Average distance: {}",
                record.getOriginTownId(), visitBuffer.getVisitorCount(), averageDistance);

        if (averageDistance > 0 && averageDistance < EconomyConfig.get().minPayoutDistance) {
            // Trip too short to earn anything — blocks adjacent-town farming of the
            // 1-emerald floor. Distance is still cleared so it can't linger.
            DebugConfig.debug(LOGGER, DebugConfig.VISITOR_PROCESSING,
                    "Tourist payment skipped: averageDistance={} below minPayoutDistance={}",
                    averageDistance, EconomyConfig.get().minPayoutDistance);
            visitBuffer.clearSavedDistance(record.getOriginTownId());
            return 0;
        }

        if (averageDistance > 0) {
            DebugConfig.debug(LOGGER, DebugConfig.VISITOR_PROCESSING,
                    "Tourist payment calculation: averageDistance={}, metersPerEmerald={}, curveExponent={}, touristCount={}",
                    averageDistance, EconomyConfig.get().metersPerEmerald, EconomyConfig.get().payoutCurveExponent,
                    record.getCount());

            int payment = TouristPaymentCalculator.computeBatchPayment(averageDistance, record.getCount());
            DebugConfig.debug(LOGGER, DebugConfig.VISITOR_PROCESSING,
                    "Calculated payment: {} emeralds (avgDistance={}, emeraldsPerTourist={})",
                    payment, averageDistance,
                    TouristPaymentCalculator.emeraldsPerTouristUnrounded(averageDistance));

            // Clear the saved distance after using it
            visitBuffer.clearSavedDistance(record.getOriginTownId());

            return payment;
        } else {
            LOGGER.warn("No distance recorded for tourists from {}, skipping payment", record.getOriginTownId());
            return 0;
        }
    }

    /**
     * Adds tourist payment to the town's payment board as a reward entry
     */
    private void addPaymentToTown(Town town, int payment) {
        // Add more detailed logging
        DebugConfig.debug(LOGGER, DebugConfig.VISITOR_PROCESSING,
                "TOURIST PAYMENT - Creating reward entry for {} emeralds in town {}",
                payment, town.getName());

        try {
            // Create a reward entry for the tourist payment
            List<net.minecraft.world.item.ItemStack> rewardItems = new ArrayList<>();
            rewardItems.add(Currency.stack(payment));

            UUID rewardId = town.getPaymentBoard().addReward(
                    RewardSource.TOURIST_PAYMENT,
                    rewardItems,
                    "ALL");

            if (rewardId != null) {
                DebugConfig.debug(LOGGER, DebugConfig.VISITOR_PROCESSING,
                        "TOURIST PAYMENT - Created reward entry {} for {} emeralds in town {}",
                        rewardId, payment, town.getName());

                DebugConfig.debug(LOGGER, DebugConfig.VISITOR_PROCESSING,
                        "Added tourist payment reward to town '{}': {} emeralds",
                        town.getName(), payment);
            } else {
                LOGGER.warn("Failed to create tourist payment reward entry for town '{}'", town.getName());
            }

        } catch (Exception e) {
            LOGGER.error("Error creating tourist payment reward for town '{}': {}", town.getName(), e.getMessage(), e);
        }
    }

    /**
     * Resolves a town name from its UUID
     */
    /**
     * Creates a bundled tourist arrival reward combining fare payment and milestone
     * rewards
     */
    private UUID addBundledTouristReward(Town town, String originTownName, int payment,
            DistanceMilestoneHelper.MilestoneResult milestoneResult, int touristCount, double travelDistance) {
        UUID createdId = null;
        DebugConfig.debug(LOGGER, DebugConfig.VISITOR_PROCESSING,
                "BUNDLED TOURIST REWARD - Creating bundled reward for town {} from {} with {} emeralds and {} milestone items",
                town.getName(), originTownName, payment,
                milestoneResult.hasRewards() ? milestoneResult.rewards.size() : 0);

        try {
            // Combine all reward items into a single list
            List<net.minecraft.world.item.ItemStack> rewardItems = new ArrayList<>();

            // Add emerald payment if any
            if (payment > 0) {
                rewardItems.add(Currency.stack(payment));
            }

            // Add milestone rewards if any
            if (milestoneResult.hasRewards()) {
                rewardItems.addAll(milestoneResult.rewards);
            }

            // Create the bundled reward entry
            UUID rewardId = town.getPaymentBoard().addReward(
                    RewardSource.TOURIST_ARRIVAL,
                    rewardItems,
                    "ALL");
            createdId = rewardId;

            if (rewardId != null) {
                // Add metadata about the origin town and reward breakdown
                town.getPaymentBoard().getRewardById(rewardId).ifPresent(rewardEntry -> {
                    rewardEntry.addMetadata("originTown", originTownName);
                    rewardEntry.addMetadata("touristCount", String.valueOf(touristCount));
                    if (payment > 0) {
                        rewardEntry.addMetadata("fareAmount", String.valueOf(payment));
                    }
                    // Always record distance: fare-only arrivals have no milestone result.
                    rewardEntry.setTravelDistance(travelDistance);
                    if (milestoneResult.hasRewards()) {
                        rewardEntry.addMetadata("milestoneDistance",
                                String.valueOf((int) Math.round(milestoneResult.actualDistance)));
                        rewardEntry.addMetadata("milestoneItems", String.valueOf(milestoneResult.rewards.size()));
                    }
                });

                DebugConfig.debug(LOGGER, DebugConfig.VISITOR_PROCESSING,
                        "BUNDLED TOURIST REWARD - Created reward entry {} for {} emeralds + {} milestone items from {} in town {}",
                        rewardId, payment, milestoneResult.hasRewards() ? milestoneResult.rewards.size() : 0,
                        originTownName, town.getName());

                DebugConfig.debug(LOGGER, DebugConfig.VISITOR_PROCESSING,
                        "Added bundled tourist arrival reward to town '{}' from '{}': {} emeralds + {} milestone items",
                        town.getName(), originTownName, payment,
                        milestoneResult.hasRewards() ? milestoneResult.rewards.size() : 0);
            } else {
                LOGGER.warn("Failed to create bundled tourist reward entry for town '{}'", town.getName());
            }

        } catch (Exception e) {
            LOGGER.error("Failed to create bundled tourist reward for town '{}': {}", town.getName(), e.getMessage());
        }
        return createdId;
    }

    private String resolveTownName(ServerLevel serverLevel, UUID townId) {
        if (townId == null || serverLevel == null)
            return "Unknown";

        Town town = TownManager.get(serverLevel).getTown(townId);
        if (town != null) {
            return town.getName();
        }

        return "Unknown Town";
    }

    /**
     * Clears all visitor tracking state (useful for cleanup)
     */
    public void clearAll() {
        dwellTracker.clear();
    }

    /**
     * Gets the number of tracked visitor positions
     * 
     * @return The count of tracked visitors
     */
    public int getTrackedVisitorCount() {
        return dwellTracker.size();
    }
}
