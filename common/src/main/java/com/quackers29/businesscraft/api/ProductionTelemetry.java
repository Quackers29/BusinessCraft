package com.quackers29.businesscraft.api;

import com.mojang.brigadier.CommandDispatcher;
import com.quackers29.businesscraft.town.Town;
import net.minecraft.commands.CommandSourceStack;

import java.nio.file.Path;
import java.util.Map;
import java.util.ServiceLoader;

/**
 * Runtime SPI for development-only production telemetry (the event CSV and its command).
 *
 * <p>Release JARs ship no implementation, so {@link #get()} resolves to {@link #NO_OP}. Dev runs and
 * tests include the {@code showcase} sourceSet, which registers one through
 * {@code META-INF/services/com.quackers29.businesscraft.api.ProductionTelemetry}.
 */
public interface ProductionTelemetry {
    ProductionTelemetry NO_OP = new ProductionTelemetry() {
    };

    /**
     * {@code COURIER_FEE_PAID} is reported for the winning town when its escrowed courier fee is
     * spent (snail mail postage or a player courier's reward); quantity is the fee.
     */
    enum ContractStage {
        LISTED, BID, WON, COURIER_DISPATCHED, DELIVERED, EXPIRED, CANCELLED, COURIER_FEE_PAID
    }

    default void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher) {
    }

    default void onServerStarted(Path runDirectory) {
    }

    default void onServerStopping() {
    }

    /** Game tick stamped onto the events that follow. */
    default void setGameTick(long tick) {
    }

    default void townCreated(Town town) {
    }

    default void touristArrival(Town destination, java.util.UUID origin, int riders, double distance, int fare,
            long credited) {
    }

    /** Dev-only lifecycle hook fired when a tourist boards a supported transport vehicle. */
    default void touristBoarded(java.util.UUID originId, java.util.UUID destinationId, java.util.UUID riderId,
            int entityId, int vehicleId, double rawDistance) {
    }

    /** Dev-only lifecycle hook fired when a tourist actually exits its vehicle (dismount, eject, or discard). */
    default void touristDismounted(java.util.UUID originId, java.util.UUID destinationId, java.util.UUID riderId,
            int entityId, int vehicleId, double rawDistance) {
    }

    /** Dev-only movement sample hook fired when {@code TouristEntity} updates {@code totalDistanceTraveled}. */
    default void touristDistanceSample(java.util.UUID originId, java.util.UUID destinationId, java.util.UUID riderId,
            int entityId, boolean riding, int vehicleId, double delta, double totalDistance) {
    }

    /** Dev-only lifecycle hook fired when an arrived tourist is accepted into the destination visit buffer. */
    default void touristAccepted(java.util.UUID destinationId, java.util.UUID originId, java.util.UUID riderId,
            int entityId, double rawDistance, double straightLine, double creditedDistance, long tripTicks) {
    }

    /** Dev-only lifecycle hook fired when a queued arrival batch is settled with its exact treasury delta. */
    default void touristBatchPaid(Town destination, java.util.UUID originId, java.util.UUID rewardId,
            int riders, double avgDistance, int fare, long treasuryBefore, long treasuryAfter,
            double treasuryExactBefore, double treasuryExactAfter, int milestoneItems) {
    }

    default void population(Town town, long from, long to) {
    }

    default void border(Town town, int from, int to) {
    }

    default void workUnits(Town town, long from, long to) {
    }

    default void recipeCompleted(Town town, String recipeId, long outputUnits,
            Map<String, Long> inputs, Map<String, Long> outputs) {
    }

    /** @param reason why the recipe stalled, or {@code null} when it resumed */
    default void recipeStall(Town town, String recipeId, String previous, String reason) {
    }

    /** A town has chosen {@code nodeId} and can afford it; its cost is not paid yet. */
    /** A town stopped listing a resource after {@code unsold} auctions in a row found no buyer. */
    /**
     * A town priced against its limit: {@code kind} "ask" (asking {@code price} per unit; {@code limit} its selling
     * floor per unit) or "bid" ({@code price} for the lot; {@code limit} the most it would pay for it).
     * {@code ownCost} is its own cost of making the same amount, NaN when it cannot; {@code reason} names the
     * limit ({@link com.quackers29.businesscraft.contract.PriceLimit}).
     */
    default void priceLimit(Town town, String kind, String contractId, String resourceId, double price,
            double limit, double ownCost, String reason) {
    }

    default void relistPaused(Town town, String resourceId, int unsold) {
    }

    default void researchChosen(Town town, String nodeId) {
    }

    default void researchStarted(Town town, String nodeId, int level, Map<String, Long> cost) {
    }

    default void researchCompleted(Town town, String nodeId, int level) {
    }

    default void upgradeLevel(Town town, String nodeId, int level) {
    }

    /**
     * @param town may be {@code null}; {@code townName} and {@code townId} then identify it
     * @param pricePerUnit the seller's asking price for {@code LISTED}, the bid for {@code BID}, and the
     *                     winning bid from {@code WON} on
     */
    default void contract(Town town, String townName, String townId, ContractStage stage, String contractId,
            String resource, long quantity, double pricePerUnit, String counterpartId, String counterpartName) {
    }

    static ProductionTelemetry get() {
        return Holder.INSTANCE;
    }

    final class Holder {
        static final ProductionTelemetry INSTANCE = load(ProductionTelemetry.class.getClassLoader());

        private Holder() {
        }

        static ProductionTelemetry load(ClassLoader classLoader) {
            for (ProductionTelemetry telemetry : ServiceLoader.load(ProductionTelemetry.class, classLoader)) {
                return telemetry;
            }
            return NO_OP;
        }
    }
}
