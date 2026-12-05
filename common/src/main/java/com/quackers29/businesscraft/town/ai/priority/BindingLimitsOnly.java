package com.quackers29.businesscraft.town.ai.priority;

import com.quackers29.businesscraft.production.UpgradeNode;

/**
 * An upgrade whose every effect raises a limit that is not holding the town back is worth nothing:
 * a population cap far above the population, storage nobody is filling, a border the neighbours block,
 * a recipe that already runs. See {@link LimitCheck}.
 */
public final class BindingLimitsOnly implements ResearchAdjustment {
    @Override
    public double adjust(ResearchContext context, UpgradeNode node, double score) {
        return LimitCheck.anyBinds(context.town(), node) ? score : 0.0;
    }
}
