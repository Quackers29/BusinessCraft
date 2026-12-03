package com.quackers29.businesscraft.town.ai.priority;

import com.quackers29.businesscraft.production.UpgradeNode;

/**
 * Reshapes the summed (never negative) score of an upgrade. An adjustment may lower a priority but
 * never removes an upgrade, so a patient town can still research it.
 */
@FunctionalInterface
public interface ResearchAdjustment {
    double adjust(ResearchContext context, UpgradeNode node, double score);
}
