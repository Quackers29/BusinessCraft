package com.quackers29.businesscraft.town.viewmodel;

import com.quackers29.businesscraft.data.parsers.Condition;
import com.quackers29.businesscraft.production.ProductionRecipe;
import com.quackers29.businesscraft.production.ProductionRegistry;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.components.TownProductionComponent;
import com.quackers29.businesscraft.town.components.TownProductionComponent.RecipeState;
import com.quackers29.businesscraft.town.components.TownProductionComponent.RecipeStatus;
import com.quackers29.businesscraft.data.parsers.DataParser.ResourceAmount;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * SERVER-SIDE ONLY class that builds ProductionStatusViewModel objects.
 *
 * This class contains ALL the business logic for:
 * - Loading production recipes from config files
 * - Evaluating production formulas
 * - Quoting cycle times and per-minute rates
 * - Wording each recipe's status
 *
 * The client NEVER uses this class - it only receives the resulting view-model.
 * This implements the server-authoritative "View-Model" pattern.
 */
public class ProductionStatusViewModelBuilder {

    /**
     * Builds a complete production status view-model for the client.
     * Contains ALL calculations and formatting logic - client performs ZERO
     * operations.
     *
     * @param town The town to generate view-model for
     * @return Complete view-model ready for client display
     */
    public static ProductionStatusViewModel buildProductionViewModel(Town town) {
        if (town == null) {
            return createEmptyViewModel();
        }

        Map<String, ProductionStatusViewModel.ProductionRecipeInfo> productionInfo = new LinkedHashMap<>();

        int activeCount = 0;
        int stalledCount = 0;

        // Process each production recipe from the server's config
        for (ProductionRecipe recipe : ProductionRegistry.getAll()) {
            if (recipe == null)
                continue;

            ProductionStatusViewModel.ProductionRecipeInfo info = describe(town.getProduction(), recipe);
            if (info.isActive()) {
                activeCount++;
            } else if (!info.hasRequirements()) {
                stalledCount++;
            }
            productionInfo.put(recipe.getId(), info);
        }

        // Calculate overall production status (SERVER-SIDE BUSINESS LOGIC)
        String totalActiveProductions = formatTotalProductions(activeCount);
        String overallStatus = calculateOverallStatus(activeCount, stalledCount);
        String economicOutput = calculateEconomicOutput(town);

        return new ProductionStatusViewModel(productionInfo, totalActiveProductions,
                overallStatus, economicOutput);
    }

    // ===== PRIVATE HELPER METHODS (SERVER-SIDE CALCULATIONS) =====

    private static ProductionStatusViewModel createEmptyViewModel() {
        return new ProductionStatusViewModel(
                new LinkedHashMap<>(),
                "No Productions",
                "Inactive",
                "No Output");
    }

    private static ProductionStatusViewModel.ProductionRecipeInfo describe(TownProductionComponent production,
            ProductionRecipe recipe) {
        RecipeStatus status = production.getRecipeStatus(recipe);
        float cycleMinutes = production.getCycleMinutes(recipe);
        float progress = status.state() == RecipeState.LOCKED ? 0f
                : Math.min(Math.max(production.getRecipeProgress().getOrDefault(recipe.getId(), 0f) / cycleMinutes,
                        0f), 1f);
        boolean hasRequirements = status.state() == RecipeState.RUNNING || status.state() == RecipeState.NOT_NEEDED;

        return new ProductionStatusViewModel.ProductionRecipeInfo(
                recipe.getId(), recipe.getDisplayName(), formatStatusText(status), formatListText(status, progress),
                formatProgressText(progress), ViewModelText.duration(cycleMinutes),
                formatResourceAmounts(production, recipe.getInputs()),
                formatResourceAmounts(production, recipe.getOutputs()),
                formatRate(production, recipe, cycleMinutes, status), status.isAdvancing(), hasRequirements,
                progress);
    }

    private static String formatStatusText(RecipeStatus status) {
        return switch (status.state()) {
            case RUNNING -> "Active";
            case STARVING -> "Starving - not enough food";
            case LOCKED -> "Locked - needs an upgrade";
            case NOT_NEEDED -> "Not needed in a town this small";
            case SWITCHED_OFF -> "Tourists are disabled on this server";
            case UNMET_CONDITION -> "Waiting - needs " + formatCondition(status.condition());
            case MISSING_INPUT -> "Missing " + ViewModelText.name(status.detail());
            case OUTPUT_BLOCKED -> formatBlockReason(status.detail());
        };
    }

    /** The one-word state for the narrow list column; a recipe that is advancing shows how far it is. */
    private static String formatListText(RecipeStatus status, float progress) {
        return switch (status.state()) {
            case RUNNING -> percent(progress) + "%";
            case STARVING -> "Starving";
            case LOCKED -> "Locked";
            case NOT_NEEDED -> "Idle";
            case SWITCHED_OFF -> "Off";
            case UNMET_CONDITION -> "Waiting";
            case MISSING_INPUT -> "No input";
            case OUTPUT_BLOCKED -> "Blocked";
        };
    }

    /** Whole percent reached; the margin keeps float drift in summed steps from showing one less. */
    private static int percent(float progress) {
        return (int) (progress * 100f + 0.01f);
    }

    private static String formatBlockReason(String reason) {
        if ("border_blocked".equals(reason)) {
            return "Blocked - a neighbouring town is too close";
        }
        if ("spawning_disabled".equals(reason)) {
            return "Blocked - tourist spawning is off for this town";
        }
        String resource = reason.substring(reason.indexOf(':') + 1);
        return switch (resource) {
            case "pop" -> "Blocked - population is at its cap";
            case "tourist" -> "Blocked - tourist cap reached";
            case "wu" -> "Blocked - work units are full";
            default -> "Blocked - " + ViewModelText.name(resource) + " storage is full";
        };
    }

    private static String formatCondition(Condition condition) {
        String target = condition.getTarget();
        String value = condition.getValue();
        if ("surplus".equals(target)) {
            return "a surplus of " + ViewModelText.name(value);
        }
        String threshold;
        if (value.equalsIgnoreCase("min")) {
            threshold = "minimum stock";
        } else if (value.equalsIgnoreCase("excess")) {
            threshold = "excess stock";
        } else if (value.endsWith("pop_cap")) {
            String share = value.substring(0, value.length() - "pop_cap".length()).trim();
            threshold = share.isEmpty() ? "Population Cap" : share + " of Population Cap";
        } else if (value.endsWith("%")) {
            threshold = value + " of cap";
        } else {
            threshold = value;
        }
        return ViewModelText.name(target) + " " + condition.getOperator() + " " + threshold;
    }

    private static String formatProgressText(float progress) {
        if (progress <= 0) {
            return "Not Started";
        }

        if (progress >= 1.0f) {
            return "Completed";
        }

        return percent(progress) + "% Complete";
    }

    private static String formatResourceAmounts(TownProductionComponent production, List<ResourceAmount> amounts) {
        if (amounts == null || amounts.isEmpty()) {
            return "None";
        }

        return amounts.stream()
                .map(amount -> ViewModelText.name(amount.parsed.resourceId()) + ": "
                        + ViewModelText.amount(production.resolveAmount(amount)))
                .collect(Collectors.joining(", "));
    }

    /** Units per minute at the town's current size and speed: what is made, or else what is used up. */
    private static String formatRate(TownProductionComponent production, ProductionRecipe recipe,
            float cycleMinutes, RecipeStatus status) {
        boolean makes = !recipe.getOutputs().isEmpty();
        List<ResourceAmount> amounts = makes ? recipe.getOutputs() : recipe.getInputs();
        if (amounts.isEmpty()) {
            return "No Output";
        }
        String rate = amounts.stream()
                .map(amount -> (makes ? "+" : "-")
                        + ViewModelText.amount(production.resolveAmount(amount) / cycleMinutes) + " "
                        + ViewModelText.name(amount.parsed.resourceId()) + "/min")
                .collect(Collectors.joining(", "));
        return status.isAdvancing() ? rate : rate + " when running";
    }

    private static String formatTotalProductions(int activeCount) {
        if (activeCount == 0) {
            return "No Active Productions";
        } else if (activeCount == 1) {
            return "1 Active Production";
        } else {
            return activeCount + " Active Productions";
        }
    }

    private static String calculateOverallStatus(int activeCount, int stalledCount) {
        if (activeCount == 0 && stalledCount == 0) {
            return "Inactive";
        } else if (stalledCount > 0) {
            return stalledCount + " Stalled";
        } else {
            return "All Running";
        }
    }

    private static String calculateEconomicOutput(Town town) {
        // This could be enhanced with actual output rate calculations
        // For now, provide a basic assessment based on active productions

        int activeCount = 0;
        Map<String, Float> progress = town.getProduction().getActiveRecipes();

        for (String recipeId : progress.keySet()) {
            if (progress.get(recipeId) > 0) {
                activeCount++;
            }
        }

        if (activeCount == 0) {
            return "No Output";
        } else if (activeCount < 3) {
            return "Low Output";
        } else if (activeCount < 6) {
            return "Medium Output";
        } else {
            return "High Output";
        }
    }
}