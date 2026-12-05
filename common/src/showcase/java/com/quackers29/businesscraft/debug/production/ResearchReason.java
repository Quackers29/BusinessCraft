package com.quackers29.businesscraft.debug.production;

import com.quackers29.businesscraft.data.parsers.DataParser.ResourceAmount;
import com.quackers29.businesscraft.data.parsers.Effect;
import com.quackers29.businesscraft.economy.ResourceRegistry;
import com.quackers29.businesscraft.economy.ResourceType;
import com.quackers29.businesscraft.production.ProductionRecipe;
import com.quackers29.businesscraft.production.ProductionRegistry;
import com.quackers29.businesscraft.production.UpgradeNode;
import com.quackers29.businesscraft.production.UpgradeRegistry;
import com.quackers29.businesscraft.town.Town;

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
 * <p>A limit "binds" when raising it can change what the town does next:
 * <ul>
 *   <li>{@code pop_cap}: population is at 80% of the cap or more;</li>
 *   <li>{@code wu_cap} and the work unit recipe: work units are below half their cap (scarce);</li>
 *   <li>{@code storage_cap_all} / {@code storage_cap_<id>}: some stored resource is at 90% of its cap;</li>
 *   <li>{@code border}: the border can grow without reaching a neighbour;</li>
 *   <li>{@code tourist_cap}: tourists are at the cap;</li>
 *   <li>{@code speed:<recipe>}: something the recipe makes is below 90% of its cap;</li>
 *   <li>{@code unlock:<recipe>}: the recipe is not already running;</li>
 *   <li>anything else: counted as binding.</li>
 * </ul>
 */
public final class ResearchReason {
    static final double POP_NEAR_CAP = 0.8;
    static final double WU_SCARCE = 0.5;
    static final double STORAGE_NEAR_CAP = 0.9;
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
        String target = effect.getTarget();
        switch (effect.getVerb()) {
            case STAT:
                return statBinds(town, target);
            case SPEED:
                if ("work_unit_production".equals(target)) {
                    return workUnitsScarce(town);
                }
                return recipeOutputsHaveRoom(town, target);
            case UNLOCK:
                return town.getUpgrades().getModifier(target) <= 0f;
            default:
                return true;
        }
    }

    private static boolean statBinds(Town town, String target) {
        if ("pop_cap".equals(target)) {
            double cap = town.getStorageCap("pop");
            return cap <= 0 || town.getPopulation() >= POP_NEAR_CAP * cap;
        }
        if ("wu_cap".equals(target)) {
            return workUnitsScarce(town);
        }
        if ("storage_cap_all".equals(target)) {
            for (ResourceType type : ResourceRegistry.getAll()) {
                if (nearCap(town, type.getId())) {
                    return true;
                }
            }
            return false;
        }
        if (target.startsWith("storage_cap_")) {
            return nearCap(town, target.substring("storage_cap_".length()));
        }
        if ("border".equals(target)) {
            return town.getUpgrades().canGrowBorderBy(1f);
        }
        if ("tourist_cap".equals(target)) {
            return town.getTouristCount() + town.getPendingTouristSpawns() >= town.getMaxTourists();
        }
        return true;
    }

    private static boolean workUnitsScarce(Town town) {
        long cap = town.getWorkUnitCap();
        return cap <= 0 || town.getWorkUnits() < WU_SCARCE * cap;
    }

    private static boolean nearCap(Town town, String resourceId) {
        float cap = town.getStorageCap(resourceId);
        return cap > 0 && town.getResourceCount(resourceId) >= STORAGE_NEAR_CAP * cap;
    }

    private static boolean recipeOutputsHaveRoom(Town town, String recipeId) {
        ProductionRecipe recipe = ProductionRegistry.get(recipeId);
        if (recipe == null) {
            return true;
        }
        for (ResourceAmount output : recipe.getOutputs()) {
            String id = output.resourceId;
            if (ResourceRegistry.get(id) == null) {
                return true;
            }
            if (!nearCap(town, id)) {
                return true;
            }
        }
        return false;
    }

    private static double round(float value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
