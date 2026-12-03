package com.quackers29.businesscraft.town.ai.priority;

import com.quackers29.businesscraft.data.parsers.Effect;
import com.quackers29.businesscraft.production.UpgradeNode;
import com.quackers29.businesscraft.production.UpgradeRegistry;

import java.util.ArrayList;
import java.util.List;

/**
 * Faster research is worth as much as the time it would be saving: the average research minutes of
 * the higher-priority half of the other available upgrades.
 */
public final class ResearchSpeedRule implements ResearchRule {
    private static final String RESEARCH_SPEED = "research";

    private record Candidate(double score, double minutes) {
    }

    @Override
    public double points(ResearchContext context, UpgradeNode node) {
        double points = 0.0;
        for (Effect effect : node.getEffects()) {
            if (RESEARCH_SPEED.equals(effect.getTarget())) {
                points += topHalfMinutes(context);
            }
        }
        return points;
    }

    private static boolean speedsResearch(UpgradeNode node) {
        return node.getEffects().stream().anyMatch(effect -> RESEARCH_SPEED.equals(effect.getTarget()));
    }

    private double topHalfMinutes(ResearchContext context) {
        List<Candidate> candidates = new ArrayList<>();
        for (UpgradeNode other : UpgradeRegistry.getAll()) {
            // Research speed upgrades are left out, which also keeps the scoring from recursing
            if (speedsResearch(other) || !context.isAvailable(other) || other.getResearchMinutes() <= 0) {
                continue;
            }
            int level = context.town().getUpgradeLevel(other.getId());
            double minutes = other.getResearchMinutes();
            if (other.isRepeatable() && level > 0) {
                minutes *= Math.pow(other.getCostMultiplier(), level);
            }
            candidates.add(new Candidate(context.score(other), minutes));
        }
        if (candidates.isEmpty()) {
            return 0.0;
        }
        candidates.sort((a, b) -> Double.compare(b.score(), a.score()));
        return candidates.stream().limit((candidates.size() + 1) / 2)
                .mapToDouble(Candidate::minutes).average().orElse(0.0);
    }
}
