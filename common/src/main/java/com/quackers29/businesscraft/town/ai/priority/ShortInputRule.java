package com.quackers29.businesscraft.town.ai.priority;

import com.quackers29.businesscraft.production.UpgradeNode;

/** An unlocked recipe is waiting for an input right now: upgrades making that input gain points. */
public final class ShortInputRule implements ResearchRule {
    static final double POINTS_PER_INPUT = 50.0;

    @Override
    public double points(ResearchContext context, UpgradeNode node) {
        long relieved = ResearchContext.raisedOutputs(node).stream()
                .filter(context.shortInputs()::contains)
                .count();
        return POINTS_PER_INPUT * relieved;
    }
}
