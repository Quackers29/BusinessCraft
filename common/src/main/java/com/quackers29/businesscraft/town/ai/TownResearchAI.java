package com.quackers29.businesscraft.town.ai;

import com.quackers29.businesscraft.config.ProductionConfig;
import com.quackers29.businesscraft.production.UpgradeNode;
import com.quackers29.businesscraft.production.UpgradeRegistry;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.ai.priority.ResearchContext;
import com.quackers29.businesscraft.town.ai.priority.ResearchPipeline;
import com.quackers29.businesscraft.util.BcRandom;

import java.util.*;

/**
 * Picks what a town researches. Priorities come from the rules of {@link ResearchPipeline}; selection
 * only ever takes an affordable upgrade, and waits for a better one until patience runs out.
 */
public class TownResearchAI {
    /**
     * Below this score an upgrade is not worth its cost and the town keeps its stock instead. Rule
     * points run up to 100 per effect.
     */
    public static final float MIN_SCORE = 5.0f;
    /** Random spread on each candidate's score, so near-equal upgrades take turns. */
    static final double NOISE = 0.05;

    /**
     * Calculates priorities for all relevant upgrades.
     * Returns a map of NodeID -> Score.
     * Includes all upgrades that are not maxed out.
     */
    public static Map<String, Float> calculatePriorities(Town town) {
        Map<String, Float> scores = new HashMap<>();
        ResearchPipeline pipeline = ResearchPipeline.standard();
        ResearchContext context = new ResearchContext(town, pipeline);

        for (UpgradeNode node : UpgradeRegistry.getAll()) {
            if (context.isAvailable(node)) {
                scores.put(node.getId(), (float) context.score(node));
            }
        }
        return scores;
    }

    public static String selectBestResearch(Town town, Map<String, Float> scores, long idleTicks) {
        return getBestUpgradeTarget(town, scores, idleTicks);
    }

    /**
     * Identifies the best upgrade target for the town based on priorities.
     * Used by both the AI (to start research) and the Want System (to identify
     * resource needs).
     */
    public static String getBestUpgradeTarget(Town town) {
        // Calculate fresh scores
        Map<String, Float> scores = calculatePriorities(town);
        // Assume 0 idle ticks for "current status" check - we want the absolute best
        // option right now
        // or should we check patience?
        // For "Wants", we probably want the thing the town *would* pick if it had the
        // resources.
        // So we should ignore patience thresholds that might mask high-cost items?
        // Actually, selectBestResearch logic filters OUT items below threshold.
        // But for WANTED resources, we specifically want items we CAN'T afford yet.
        // So let's just pick the highest score that isn't maxed.

        String bestNode = null;
        float maxScore = MIN_SCORE;

        for (Map.Entry<String, Float> entry : scores.entrySet()) {
            if (entry.getValue() >= maxScore) {
                maxScore = entry.getValue();
                bestNode = entry.getKey();
            }
        }
        return bestNode;
    }

    public static String getBestUpgradeTarget(Town town, Map<String, Float> scores, long idleTicks) {
        // 1. Find the absolute best score (unaffordable included) to set the bar
        float maxPossibleScore = 0f;
        for (float s : scores.values()) {
            if (s > maxPossibleScore)
                maxPossibleScore = s;
        }

        // 2. Calculate Patience Threshold
        // We wait up to 1 day for resources to accumulate
        // Threshold decays from MaxScore down to 0 over 1 day.
        float waitProgress = (float) idleTicks
                / (float) ProductionConfig.get().dailyTickInterval;
        if (waitProgress > 1.0f)
            waitProgress = 1.0f;

        // The bar never drops under MIN_SCORE: with nothing worth buying, the town waits
        float threshold = Math.max(MIN_SCORE, maxPossibleScore * (1.0f - waitProgress));

        String bestNode = null;
        double bestBiasedScore = -1.0;

        for (Map.Entry<String, Float> entry : scores.entrySet()) {
            String id = entry.getKey();
            float rawScore = entry.getValue();

            // Patience: Don't settle for low-score upgrades if we are "saving up"
            // But if the upgrade itself is High Score (>= threshold), we take it.
            if (rawScore < threshold)
                continue;

            if (town.getUpgrades().canAffordResearch(id)) {
                // Bias
                double biased = rawScore * (1.0 + (BcRandom.nextDouble() * 2.0 - 1.0) * NOISE);
                if (biased > bestBiasedScore) {
                    bestBiasedScore = biased;
                    bestNode = id;
                }
            }
        }
        return bestNode;
    }

    /** The priority of one upgrade under the standard rules. */
    public static double calculateScore(ITownState town, UpgradeNode node) {
        return new ResearchContext(town, ResearchPipeline.standard()).score(node);
    }
}
