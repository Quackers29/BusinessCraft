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
    public void bidLimit(Town town, String contractId, String resourceId, double bidTotal, double ceilingTotal) {
        ProductionEvents.priceLimit(town, "bid", contractId, resourceId, bidTotal, ceilingTotal);
    }

    @Override
    public void askLimit(Town town, String resourceId, double askPerUnit, double floorPerUnit) {
        ProductionEvents.priceLimit(town, "ask", null, resourceId, askPerUnit, floorPerUnit);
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
