package com.quackers29.businesscraft.town.ai.priority;

import com.quackers29.businesscraft.production.UpgradeNode;

import java.util.List;

/** The research priority of an upgrade: the sum of the rules, then each adjustment in order. */
public record ResearchPipeline(List<ResearchRule> rules, List<ResearchAdjustment> adjustments) {

    private static final ResearchPipeline STANDARD = new ResearchPipeline(
            List.of(new StorageCapRule(), new ProductionNeedRule(), new ShortInputRule(), new ResearchSpeedRule()),
            List.of(new BindingLimitsOnly(), new NeedsBeforeGrowth(), new CommonResourceWeight()));

    public ResearchPipeline {
        rules = List.copyOf(rules);
        adjustments = List.copyOf(adjustments);
    }

    /** The rules town AI runs on. */
    public static ResearchPipeline standard() {
        return STANDARD;
    }

    public double score(ResearchContext context, UpgradeNode node) {
        double score = 0.0;
        for (ResearchRule rule : rules) {
            score += rule.points(context, node);
        }
        score = Math.max(0.0, score);
        for (ResearchAdjustment adjustment : adjustments) {
            score = Math.max(0.0, adjustment.adjust(context, node, score));
        }
        return score;
    }
}
