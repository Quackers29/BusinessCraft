package com.quackers29.businesscraft.town.ai.priority;

import com.quackers29.businesscraft.production.UpgradeNode;

/**
 * A slight lean towards the resource the config files use most: an upgrade raising its production or
 * storage gains a few points. Enough to settle a close call, nothing more. An upgrade with no other
 * reason to be researched gains nothing.
 */
public final class CommonResourceWeight implements ResearchAdjustment {
    /** Against rule points of up to 100 per effect. */
    public static final double BONUS = 3.0;

    @Override
    public double adjust(ResearchContext context, UpgradeNode node, double score) {
        String resource = context.mostUsedResource();
        if (score <= 0 || resource == null) {
            return score;
        }
        boolean raises = ResearchContext.raisedOutputs(node).contains(resource)
                || ResearchContext.raisesStorage(node, resource);
        return raises ? score + BONUS : score;
    }
}
