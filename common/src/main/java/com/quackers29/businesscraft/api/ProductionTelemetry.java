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
    /** A town bid {@code bidTotal} on an auction; {@code ceilingTotal} is the most it would pay. */
    default void bidLimit(Town town, String contractId, String resourceId, double bidTotal, double ceilingTotal) {
    }

    /** A town listed at {@code askPerUnit}; {@code floorPerUnit} is its own cost of making a unit. */
    default void askLimit(Town town, String resourceId, double askPerUnit, double floorPerUnit) {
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
