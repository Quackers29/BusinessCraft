package com.quackers29.businesscraft.town.ai.priority;

import com.quackers29.businesscraft.data.parsers.DataParser.ResourceAmount;
import com.quackers29.businesscraft.data.parsers.Effect;
import com.quackers29.businesscraft.economy.ResourceRegistry;
import com.quackers29.businesscraft.economy.ResourceType;
import com.quackers29.businesscraft.production.ProductionRecipe;
import com.quackers29.businesscraft.production.ProductionRegistry;
import com.quackers29.businesscraft.production.UpgradeNode;
import com.quackers29.businesscraft.production.UpgradeRegistry;
import com.quackers29.businesscraft.town.ai.ITownState;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * What the rules of one scoring pass share: the town, the pipeline and the questions several rules
 * ask about the loaded data. Build a new one for every pass; answers are cached.
 */
public final class ResearchContext {
    /** Share of a storage cap from which a stored resource counts as running out of room. */
    public static final double NEAR_FULL = 0.9;
    private static final String STORAGE_CAP_ALL = "storage_cap_all";
    private static final String STORAGE_CAP_PREFIX = "storage_cap_";

    private final ITownState town;
    private final ResearchPipeline pipeline;
    private Set<String> shortInputs;
    private Boolean relievableNeed;
    private Optional<String> mostUsedResource;

    public ResearchContext(ITownState town, ResearchPipeline pipeline) {
        this.town = town;
        this.pipeline = pipeline;
    }

    public ITownState town() {
        return town;
    }

    public double score(UpgradeNode node) {
        return pipeline.score(this, node);
    }

    /** Not maxed out and every prerequisite is unlocked. */
    public boolean isAvailable(UpgradeNode node) {
        int level = town.getUpgradeLevel(node.getId());
        if (!node.isRepeatable()) {
            if (level >= 1) {
                return false;
            }
        } else if (node.getMaxRepeats() != -1 && level >= node.getMaxRepeats()) {
            return false;
        }
        if (node.getPrereqNodes() != null) {
            for (String prerequisite : node.getPrereqNodes()) {
                if (!town.isUnlocked(prerequisite)) {
                    return false;
                }
            }
        }
        return true;
    }

    /** Held share of a cap; 0 where there is no cap. */
    public double fullness(String id) {
        float cap = town.getStorageCap(id);
        return cap > 0 ? town.getStock(id) / cap : 0.0;
    }

    /** True for an id in items.csv, which is held in storage. */
    public boolean isStoredResource(String id) {
        return ResourceRegistry.get(id) != null;
    }

    /** True for a town statistic with no {@code <id>_cap} to fill, so it only ever grows. */
    public boolean isOpenEndedStat(String id) {
        return !isStoredResource(id) && town.getStatCap(id) <= 0;
    }

    /** The recipe an effect unlocks or speeds up, or null. */
    public static ProductionRecipe raisedRecipe(Effect effect) {
        if (effect.isRecipeFactor() || effect.getVerb() == Effect.Verb.STAT || effect.getVerb() == Effect.Verb.GRANT) {
            return null;
        }
        return ProductionRegistry.get(effect.getTarget());
    }

    /** The recipes that grow the open-ended stat a {@code stat:} effect adds to. */
    public List<ProductionRecipe> recipesGrowing(Effect effect) {
        List<ProductionRecipe> recipes = new ArrayList<>();
        if (effect.getVerb() != Effect.Verb.STAT || !isOpenEndedStat(effect.getTarget())) {
            return recipes;
        }
        for (ProductionRecipe recipe : ProductionRegistry.getAll()) {
            for (ResourceAmount output : recipe.getOutputs()) {
                if (output.parsed.resourceId().equals(effect.getTarget())) {
                    recipes.add(recipe);
                    break;
                }
            }
        }
        return recipes;
    }

    /** The outputs of every recipe the upgrade unlocks or speeds up. */
    public static Set<String> raisedOutputs(UpgradeNode node) {
        Set<String> outputs = new HashSet<>();
        for (Effect effect : node.getEffects()) {
            ProductionRecipe recipe = raisedRecipe(effect);
            if (recipe != null) {
                for (ResourceAmount output : recipe.getOutputs()) {
                    outputs.add(output.parsed.resourceId());
                }
            }
        }
        return outputs;
    }

    /**
     * True for a resource whose room the shared {@code storage_cap_all} store answers for. The currency is
     * not: a full treasury is raised only by {@code storage_cap_<currency>}, so it never makes a town buy
     * general storage.
     */
    public static boolean inSharedStore(String resourceId) {
        return !com.quackers29.businesscraft.mc.Currency.ledgerId().equals(resourceId);
    }

    /** True when the upgrade adds storage room for the resource. */
    public static boolean raisesStorage(UpgradeNode node, String resourceId) {
        for (Effect effect : node.getEffects()) {
            if (effect.getVerb() == Effect.Verb.STAT
                    && ((effect.getTarget().equals(STORAGE_CAP_ALL) && inSharedStore(resourceId))
                    || effect.getTarget().equals(STORAGE_CAP_PREFIX + resourceId))) {
                return true;
            }
        }
        return false;
    }

    /** True when everything the upgrade does is grow open-ended stats. */
    public boolean isPureGrowth(UpgradeNode node) {
        for (Effect effect : node.getEffects()) {
            ProductionRecipe recipe = raisedRecipe(effect);
            if (recipe != null) {
                if (recipe.getOutputs().isEmpty() || !recipe.getOutputs().stream()
                        .allMatch(output -> isOpenEndedStat(output.parsed.resourceId()))) {
                    return false;
                }
            } else if (recipesGrowing(effect).isEmpty()) {
                return false;
            }
        }
        return !node.getEffects().isEmpty();
    }

    /** Inputs that unlocked recipes cannot pay right now. */
    public Set<String> shortInputs() {
        if (shortInputs == null) {
            shortInputs = town.getShortInputs();
        }
        return shortInputs;
    }

    /** True when the upgrade makes room for a nearly full resource or makes more of a short input. */
    public boolean relievesNeed(UpgradeNode node) {
        for (ResourceType type : ResourceRegistry.getAll()) {
            if (fullness(type.getId()) >= NEAR_FULL && raisesStorage(node, type.getId())) {
                return true;
            }
        }
        return raisedOutputs(node).stream().anyMatch(shortInputs()::contains);
    }

    /** True when the town has a need that some available upgrade could relieve. */
    public boolean hasRelievableNeed() {
        if (relievableNeed == null) {
            relievableNeed = UpgradeRegistry.getAll().stream()
                    .anyMatch(node -> isAvailable(node) && relievesNeed(node));
        }
        return relievableNeed;
    }

    /**
     * The stored resource named by the most recipe inputs and upgrade costs, one per row. A tie goes
     * to the one listed first in items.csv; null when nothing uses any resource.
     */
    public String mostUsedResource() {
        if (mostUsedResource == null) {
            Map<String, Integer> uses = new LinkedHashMap<>();
            for (ResourceType type : ResourceRegistry.getAll()) {
                uses.put(type.getId(), 0);
            }
            for (ProductionRecipe recipe : ProductionRegistry.getAll()) {
                countUses(uses, recipe.getInputs());
            }
            for (UpgradeNode node : UpgradeRegistry.getAll()) {
                countUses(uses, node.getCosts());
            }
            String best = null;
            int most = 0;
            for (Map.Entry<String, Integer> entry : uses.entrySet()) {
                if (entry.getValue() > most) {
                    best = entry.getKey();
                    most = entry.getValue();
                }
            }
            mostUsedResource = Optional.ofNullable(best);
        }
        return mostUsedResource.orElse(null);
    }

    private static void countUses(Map<String, Integer> uses, List<ResourceAmount> amounts) {
        if (amounts == null) {
            return;
        }
        amounts.stream().map(amount -> amount.parsed.resourceId()).distinct()
                .forEach(id -> uses.computeIfPresent(id, (key, count) -> count + 1));
    }
}
