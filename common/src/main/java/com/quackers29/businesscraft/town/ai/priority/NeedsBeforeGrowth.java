package com.quackers29.businesscraft.town.ai.priority;

import com.quackers29.businesscraft.production.UpgradeNode;

/**
 * Expansion waits its turn: while the town is short of an input or storage room, and an available
 * upgrade could help, upgrades that only grow open-ended stats are worth half.
 */
public final class NeedsBeforeGrowth implements ResearchAdjustment {
    static final double GROWTH_FACTOR = 0.5;

    @Override
    public double adjust(ResearchContext context, UpgradeNode node, double score) {
        if (context.isPureGrowth(node) && !context.relievesNeed(node) && context.hasRelievableNeed()) {
            return score * GROWTH_FACTOR;
        }
        return score;
    }
}
