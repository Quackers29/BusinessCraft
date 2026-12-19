package com.quackers29.businesscraft.debug.production;

import com.mojang.brigadier.CommandDispatcher;
import com.quackers29.businesscraft.api.ProductionTelemetry;
import com.quackers29.businesscraft.town.Town;
import net.minecraft.commands.CommandSourceStack;

import java.nio.file.Path;
import java.util.Map;

/**
 * {@link ProductionTelemetry} implementation shipped only in the dev {@code showcase} sourceSet.
 *
 * <p>Loaded via {@code META-INF/services/com.quackers29.businesscraft.api.ProductionTelemetry}.
 */
public final class ProductionTelemetryDevHooks implements ProductionTelemetry {
    @Override
    public void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher) {
        ProductionDebugCommand.register(dispatcher);
    }

    @Override
    public void onServerStarted(Path runDirectory) {
        ProductionEventLog.onServerStarted(runDirectory);
    }

    @Override
    public void onServerStopping() {
        com.quackers29.businesscraft.client.showcase.TourismRestartScenario.onServerStopping();
        ProductionEventLog.onServerStopping();
    }

    @Override
    public void setGameTick(long tick) {
        ProductionEventContext.setGameTick(tick);
    }

    @Override
    public void townCreated(Town town) {
        ProductionEvents.townCreated(town);
    }

    @Override
    public void touristArrival(Town destination, java.util.UUID origin, int riders, double distance, int fare,
            long credited) {
        ProductionEvents.touristArrival(destination, origin, riders, distance, fare, credited);
    }

    @Override
    public void touristBoarded(java.util.UUID originId, java.util.UUID destinationId, java.util.UUID riderId,
            int entityId, int vehicleId, double rawDistance) {
        com.quackers29.businesscraft.client.showcase.RailCalibrationScenario.onTouristBoarded(
                originId, destinationId, riderId, entityId, vehicleId, rawDistance);
    }

    @Override
    public void touristDismounted(java.util.UUID originId, java.util.UUID destinationId, java.util.UUID riderId,
            int entityId, int vehicleId, double rawDistance) {
        com.quackers29.businesscraft.client.showcase.RailCalibrationScenario.onTouristDismounted(
                originId, destinationId, riderId, entityId, vehicleId, rawDistance);
    }

    @Override
    public void touristDistanceSample(java.util.UUID originId, java.util.UUID destinationId, java.util.UUID riderId,
            int entityId, boolean riding, int vehicleId, double delta, double totalDistance) {
        com.quackers29.businesscraft.client.showcase.RailCalibrationScenario.onTouristDistanceSample(
                originId, destinationId, riderId, entityId, riding, vehicleId, delta, totalDistance);
    }

    @Override
    public void touristAccepted(java.util.UUID destinationId, java.util.UUID originId, java.util.UUID riderId,
            int entityId, double rawDistance, double straightLine, double creditedDistance, long tripTicks) {
        com.quackers29.businesscraft.client.showcase.RailCalibrationScenario.onTouristAccepted(
                destinationId, originId, riderId, entityId, rawDistance, straightLine, creditedDistance, tripTicks);
    }

    @Override
    public void touristBatchPaid(Town destination, java.util.UUID originId, java.util.UUID rewardId,
            int riders, double avgDistance, int fare, long treasuryBefore, long treasuryAfter,
            double treasuryExactBefore, double treasuryExactAfter, int milestoneItems) {
        com.quackers29.businesscraft.client.showcase.RailCalibrationScenario.onTouristBatchPaid(
                destination, originId, rewardId, riders, avgDistance, fare,
                treasuryBefore, treasuryAfter, treasuryExactBefore, treasuryExactAfter, milestoneItems);
    }

    @Override
    public void population(Town town, long from, long to) {
        ProductionEvents.population(town, from, to);
    }

    @Override
    public void border(Town town, int from, int to) {
        ProductionEvents.border(town, from, to);
    }

    @Override
    public void workUnits(Town town, long from, long to) {
        ProductionEvents.workUnits(town, from, to);
    }

    @Override
    public void recipeCompleted(Town town, String recipeId, long outputUnits,
            Map<String, Long> inputs, Map<String, Long> outputs) {
        ProductionEvents.recipeCompleted(town, recipeId, outputUnits, inputs, outputs);
    }

    @Override
    public void recipeStall(Town town, String recipeId, String previous, String reason) {
        ProductionEvents.recipeStall(town, recipeId, previous, reason);
    }

    @Override
    public void priceLimit(Town town, String kind, String contractId, String resourceId, double price, double limit,
            double ownCost, String reason) {
        ProductionEvents.priceLimit(town, kind, contractId, resourceId, price, limit, ownCost, reason);
    }

    @Override
    public void relistPaused(Town town, String resourceId, int unsold) {
        ProductionEvents.relistPaused(town, resourceId, unsold);
    }

    @Override
    public void researchChosen(Town town, String nodeId) {
        ProductionEvents.researchChosen(town, nodeId);
    }

    @Override
    public void researchStarted(Town town, String nodeId, int level, Map<String, Long> cost) {
        ProductionEvents.researchStarted(town, nodeId, level, cost);
    }

    @Override
    public void researchCompleted(Town town, String nodeId, int level) {
        ProductionEvents.researchCompleted(town, nodeId, level);
    }

    @Override
    public void upgradeLevel(Town town, String nodeId, int level) {
        ProductionEvents.upgradeLevel(town, nodeId, level);
    }

    @Override
    public void contract(Town town, String townName, String townId, ContractStage stage, String contractId,
            String resource, long quantity, double pricePerUnit, String counterpartId, String counterpartName) {
        ProductionEvents.contract(town, townName, townId, eventType(stage), contractId, resource, quantity,
                pricePerUnit, counterpartId, counterpartName);
    }

    static String eventType(ContractStage stage) {
        return switch (stage) {
            case LISTED -> ProductionEvent.CONTRACT_LISTED;
            case BID -> ProductionEvent.CONTRACT_BID;
            case WON -> ProductionEvent.CONTRACT_WON;
            case COURIER_DISPATCHED -> ProductionEvent.CONTRACT_COURIER_DISPATCHED;
            case DELIVERED -> ProductionEvent.CONTRACT_DELIVERED;
            case EXPIRED -> ProductionEvent.CONTRACT_EXPIRED;
            case CANCELLED -> ProductionEvent.CONTRACT_CANCELLED;
            case COURIER_FEE_PAID -> ProductionEvent.CONTRACT_COURIER_FEE_PAID;
        };
    }
}
