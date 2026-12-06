package com.quackers29.businesscraft.town.ai.priority;

import com.quackers29.businesscraft.data.parsers.Effect;
import com.quackers29.businesscraft.economy.ResourceRegistry;
import com.quackers29.businesscraft.economy.ResourceType;
import com.quackers29.businesscraft.production.UpgradeNode;

/**
 * The fuller a cap, the more an upgrade raising it is worth: 100 * fullness^2. A shared storage cap
 * is as pressing as its fullest resource.
 */
public final class StorageCapRule implements ResearchRule {
    private static final String CAP_SUFFIX = "_cap";
    private static final String STORAGE_CAP_ALL = "storage_cap_all";
    private static final String STORAGE_CAP_PREFIX = "storage_cap_";

    @Override
    public double points(ResearchContext context, UpgradeNode node) {
        double points = 0.0;
        for (Effect effect : node.getEffects()) {
            if (effect.getVerb() != Effect.Verb.STAT) {
                continue;
            }
            String target = effect.getTarget();
            double fullness;
            if (target.equals(STORAGE_CAP_ALL)) {
                fullness = 0.0;
                for (ResourceType type : ResourceRegistry.getAll()) {
                    if (ResearchContext.inSharedStore(type.getId())) {
                        fullness = Math.max(fullness, context.fullness(type.getId()));
                    }
                }
            } else if (target.startsWith(STORAGE_CAP_PREFIX)) {
                fullness = context.fullness(target.substring(STORAGE_CAP_PREFIX.length()));
            } else if (target.endsWith(CAP_SUFFIX)) {
                String stat = target.substring(0, target.length() - CAP_SUFFIX.length());
                // A cap the town does not have yet has nothing filling it
                fullness = context.town().getStatCap(stat) > 0 ? context.fullness(stat) : 0.0;
            } else {
                continue;
            }
            points += 100.0 * fullness * fullness;
        }
        return points;
    }
}
