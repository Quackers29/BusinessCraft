package com.quackers29.businesscraft.town.ai.priority;

import com.quackers29.businesscraft.data.parsers.DataParser.ResourceAmount;
import com.quackers29.businesscraft.data.parsers.Effect;
import com.quackers29.businesscraft.economy.ResourceRegistry;
import com.quackers29.businesscraft.economy.ResourceType;
import com.quackers29.businesscraft.production.ProductionRecipe;
import com.quackers29.businesscraft.production.ProductionRegistry;
import com.quackers29.businesscraft.production.UpgradeNode;
import com.quackers29.businesscraft.town.ai.ITownState;

import java.util.List;

/**
 * Whether a limit an upgrade raises is holding the town back right now. The research AI only values
 * raising a binding limit, and the production report uses the same answers to mark purchases wasted.
 *
 * <ul>
 *   <li>{@code pop_cap}: population is at {@value #POP_NEAR_CAP} of the cap or more;</li>
 *   <li>{@code wu_cap}: a recipe is waiting for work units while they are near the cap, so a cycle
 *       needs more than the cap holds;</li>
 *   <li>{@code speed:work_unit_production}: a recipe is waiting for work units;</li>
 *   <li>{@code storage_cap_all} / {@code storage_cap_<id>}: a stored resource is at
 *       {@value #STORAGE_NEAR_CAP} of its cap or more;</li>
 *   <li>{@code border}: the border can grow without reaching a neighbouring town;</li>
 *   <li>{@code tourist_cap}: tourists are at the cap;</li>
 *   <li>{@code speed:<recipe>}: something the recipe makes is below {@value #STORAGE_NEAR_CAP} of its
 *       cap;</li>
 *   <li>{@code unlock:<recipe>}: the recipe is not running yet and one of its outputs binds (a stored
 *       resource, or a stat that binds by the rules above);</li>
 *   <li>{@code grant:} and anything else: binding.</li>
 * </ul>
 */
public final class LimitCheck {
    public static final double POP_NEAR_CAP = 0.8;
    public static final double STORAGE_NEAR_CAP = 0.9;
    private static final String WORK_UNIT_RECIPE = "work_unit_production";
    private static final String WORK_UNITS = "wu";
    private static final String STORAGE_CAP_ALL = "storage_cap_all";
    private static final String STORAGE_CAP_PREFIX = "storage_cap_";

    private LimitCheck() {
    }

    /** True when at least one effect of the node lifts a binding limit, or it has no effects. */
    public static boolean anyBinds(ITownState town, UpgradeNode node) {
        if (node.getEffects().isEmpty()) {
            return true;
        }
        for (Effect effect : node.getEffects()) {
            if (binds(town, effect)) {
                return true;
            }
        }
        return false;
    }

    public static boolean binds(ITownState town, Effect effect) {
        String target = effect.getTarget();
        return switch (effect.getVerb()) {
            case STAT -> statBinds(town, target);
            case SPEED -> WORK_UNIT_RECIPE.equals(target) ? waitingForWorkUnits(town) : outputsHaveRoom(town, target);
            case UNLOCK -> !town.isRecipeRunning(target) && unlockedOutputsBind(town, target);
            case INPUT, OUTPUT -> recipeFactorBinds(town, effect);
            default -> true;
        };
    }

    /**
     * An {@code input:} factor helps while a recipe it covers runs and uses that input; an {@code output:}
     * factor while a recipe it covers runs and has room for more.
     */
    private static boolean recipeFactorBinds(ITownState town, Effect effect) {
        for (ProductionRecipe recipe : ProductionRegistry.getAll()) {
            if (!Effect.recipeMatches(effect.getTarget(), recipe.getId(), recipe.getGroup())
                    || !town.isRecipeRunning(recipe.getId())) {
                continue;
            }
            for (ProductionRecipe variant : com.quackers29.businesscraft.production.NeedsRegistry.variants(recipe)) {
                List<ResourceAmount> amounts = effect.getVerb() == Effect.Verb.INPUT ? variant.getInputs()
                        : variant.getOutputs();
                for (ResourceAmount amount : amounts) {
                    if (Effect.resourceMatches(effect.getResource(), amount.parsed.resourceId())
                            && (effect.getVerb() == Effect.Verb.INPUT || outputsHaveRoom(town, recipe.getId()))) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** The limit a {@code stat:} effect raises binds, by the rules in the class comment. */
    public static boolean statBinds(ITownState town, String target) {
        if ("pop_cap".equals(target)) {
            float cap = town.getStatCap("pop");
            return cap <= 0 || town.getStock("pop") >= POP_NEAR_CAP * cap;
        }
        if ("wu_cap".equals(target)) {
            return waitingForWorkUnits(town) && town.getWorkUnits() >= STORAGE_NEAR_CAP * town.getWorkUnitCap();
        }
        if (STORAGE_CAP_ALL.equals(target)) {
            for (ResourceType type : ResourceRegistry.getAll()) {
                if (ResearchContext.inSharedStore(type.getId()) && nearCap(town, type.getId())) {
                    return true;
                }
            }
            return false;
        }
        if (target.startsWith(STORAGE_CAP_PREFIX)) {
            return nearCap(town, target.substring(STORAGE_CAP_PREFIX.length()));
        }
        if ("border".equals(target)) {
            return town.canGrowBorderBy(1f);
        }
        if ("tourist_cap".equals(target)) {
            float cap = town.getStatCap("tourist");
            return cap <= 0 || town.getStock("tourist") >= cap;
        }
        return true;
    }

    private static boolean waitingForWorkUnits(ITownState town) {
        return town.getShortInputs().contains(WORK_UNITS);
    }

    private static boolean nearCap(ITownState town, String resourceId) {
        float cap = town.getStorageCap(resourceId);
        return cap > 0 && town.getStock(resourceId) >= STORAGE_NEAR_CAP * cap;
    }

    private static boolean outputsHaveRoom(ITownState town, String recipeId) {
        ProductionRecipe recipe = ProductionRegistry.get(recipeId);
        if (recipe == null || recipe.getOutputs().isEmpty()) {
            return true;
        }
        for (ResourceAmount output : recipe.getOutputs()) {
            String id = output.parsed.resourceId();
            if (ResourceRegistry.get(id) == null || !nearCap(town, id)) {
                return true;
            }
        }
        return false;
    }

    private static boolean unlockedOutputsBind(ITownState town, String recipeId) {
        ProductionRecipe recipe = ProductionRegistry.get(recipeId);
        if (recipe == null || recipe.getOutputs().isEmpty()) {
            return true;
        }
        for (ResourceAmount output : recipe.getOutputs()) {
            String id = output.parsed.resourceId();
            if (ResourceRegistry.get(id) != null || statBinds(town, id)) {
                return true;
            }
        }
        return false;
    }
}
