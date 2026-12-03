package com.quackers29.businesscraft.town.ai.priority;

import com.quackers29.businesscraft.production.UpgradeNode;

/**
 * One reason to research an upgrade. The points of every rule are added up. A rule reads effects,
 * recipes and stock from the loaded data and never names a particular resource or upgrade.
 */
@FunctionalInterface
public interface ResearchRule {
    double points(ResearchContext context, UpgradeNode node);
}
