package com.quackers29.businesscraft.town.ai.priority;

import com.quackers29.businesscraft.data.parsers.DataParser.ResourceAmount;
import com.quackers29.businesscraft.data.parsers.Effect;
import com.quackers29.businesscraft.production.ProductionRecipe;
import com.quackers29.businesscraft.production.UpgradeNode;

/**
 * Values unlocking or speeding up a recipe by how much the town needs each output, 0 to 100:
 * <ul>
 * <li>an output something consumes: 100 when none is made, 50 when balanced, 0 at twice the use;</li>
 * <li>an unconsumed output filling a stat cap: the emptier the cap, the higher;</li>
 * <li>an unconsumed stored resource: 0 when already made, otherwise 50;</li>
 * <li>an open-ended stat: 50 while a recipe growing it meets its conditions, otherwise 0.</li>
 * </ul>
 * A recipe whose outputs are all but full is redundant and costs points instead. A {@code stat:}
 * effect on an open-ended stat that recipes also grow is valued like growing it.
 */
public final class ProductionNeedRule implements ResearchRule {
    private static final double BALANCED = 50.0;
    private static final double REDUNDANT_PENALTY = 50.0;
    private static final double FULL_OUTPUT = 0.95;
    private static final float NO_FLOW = 0.0001f;

    @Override
    public double points(ResearchContext context, UpgradeNode node) {
        double points = 0.0;
        for (Effect effect : node.getEffects()) {
            ProductionRecipe recipe = ResearchContext.raisedRecipe(effect);
            if (recipe != null) {
                points += recipePoints(context, recipe);
            } else if (context.recipesGrowing(effect).stream().anyMatch(context.town()::meetsConditions)) {
                points += BALANCED;
            }
        }
        return points;
    }

    private double recipePoints(ResearchContext context, ProductionRecipe recipe) {
        double points = 0.0;
        boolean allFull = true;
        for (ResourceAmount output : recipe.getOutputs()) {
            String id = output.parsed.resourceId();
            if (context.fullness(id) < FULL_OUTPUT) {
                allFull = false;
            }
            points += Math.max(0.0, Math.min(100.0, outputNeed(context, recipe, id)));
        }
        return allFull ? -REDUNDANT_PENALTY : points;
    }

    private double outputNeed(ResearchContext context, ProductionRecipe recipe, String id) {
        if (context.isOpenEndedStat(id)) {
            return context.town().meetsConditions(recipe) ? BALANCED : 0.0;
        }
        float made = context.town().getProductionRate(id);
        float used = context.town().getConsumptionRate(id);
        if (used > NO_FLOW) {
            return BALANCED * (2.0 - made / used);
        }
        if (!context.isStoredResource(id)) {
            return 100.0 * (1.0 - context.fullness(id));
        }
        return made > 0 ? 0.0 : BALANCED;
    }
}
