package com.quackers29.businesscraft.debug.production;

import com.quackers29.businesscraft.data.parsers.Effect;
import com.quackers29.businesscraft.production.UpgradeNode;
import com.quackers29.businesscraft.production.UpgradeRegistry;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.ai.priority.LimitCheck;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Why a town started a research: the chosen node's AI score, the next best alternatives, which limits
 * the node raises, and whether any of those limits was holding the town back when it was bought.
 *
 * <p>Whether a limit binds is {@link LimitCheck}, the same answer the research AI scores on.
 */
public final class ResearchReason {
    private static final int ALTERNATIVES = 2;

    private ResearchReason() {
    }

    /** Detail pairs for the {@code research_started} event: score, alt, raises, binding. */
    public static Map<String, String> describe(Town town, String nodeId) {
        Map<String, String> out = new LinkedHashMap<>();
        Map<String, Float> scores = town.getUpgrades().getAiScores();
        Float chosen = scores.get(nodeId);
        out.put("score", chosen == null ? "" : Detail.number(round(chosen)));
        List<Map.Entry<String, Float>> others = new ArrayList<>();
        for (Map.Entry<String, Float> entry : scores.entrySet()) {
            if (!entry.getKey().equals(nodeId)) {
                others.add(entry);
            }
        }
        others.sort((a, b) -> {
            int byScore = Float.compare(b.getValue(), a.getValue());
            return byScore != 0 ? byScore : a.getKey().compareTo(b.getKey());
        });
        StringBuilder alt = new StringBuilder();
        for (int i = 0; i < Math.min(ALTERNATIVES, others.size()); i++) {
            if (alt.length() > 0) {
                alt.append(',');
            }
            alt.append(others.get(i).getKey()).append(':').append(Detail.number(round(others.get(i).getValue())));
        }
        out.put("alt", alt.toString());

        UpgradeNode node = UpgradeRegistry.get(nodeId);
        Set<String> raises = new LinkedHashSet<>();
        boolean binding = false;
        if (node != null) {
            for (Effect effect : node.getEffects()) {
                String target = effect.getTarget();
                if (effect.getVerb() == Effect.Verb.GRANT) {
                    continue;
                }
                String label = effect.getVerb() == Effect.Verb.STAT ? target
                        : effect.getVerb().name().toLowerCase(java.util.Locale.ROOT) + ":" + target;
                raises.add(label);
                if (binds(town, effect)) {
                    binding = true;
                }
            }
        }
        out.put("raises", String.join(",", raises));
        out.put("binding", raises.isEmpty() ? "" : (binding ? "yes" : "no"));
        return out;
    }

    static boolean binds(Town town, Effect effect) {
        return LimitCheck.binds(town, effect);
    }

    private static double round(float value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
