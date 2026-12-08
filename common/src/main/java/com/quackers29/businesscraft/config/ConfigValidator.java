package com.quackers29.businesscraft.config;

import com.quackers29.businesscraft.core.ResourceId;
import com.quackers29.businesscraft.data.parsers.Condition;
import com.quackers29.businesscraft.data.parsers.DataParser.ResourceAmount;
import com.quackers29.businesscraft.data.parsers.Effect;
import com.quackers29.businesscraft.economy.ResourceRegistry;
import com.quackers29.businesscraft.economy.ResourceType;
import com.quackers29.businesscraft.mc.McIds;
import com.quackers29.businesscraft.production.ProductionRecipe;
import com.quackers29.businesscraft.production.ProductionRegistry;
import com.quackers29.businesscraft.production.UpgradeNode;
import com.quackers29.businesscraft.production.UpgradeRegistry;
import com.quackers29.businesscraft.world.BiomeRegistry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Cross-checks the four CSV registries after they have loaded and adds one issue per bad
 * reference to {@link ValidationReport#current()}. Read only: it never changes what the
 * registries hold or how production and upgrades behave.
 */
public final class ConfigValidator {
    private static final String ITEMS = "items.csv";
    private static final String PRODUCTIONS = "productions.csv";
    private static final String UPGRADES = "upgrades.csv";
    private static final String KITS = "kits.csv";
    private static final String BIOMES = "biomes.csv";

    /** Amount and stock ids that are not items but are handled by the town directly. */
    private static final Set<String> TOWN_STATS = Set.of("pop", "wu", "tourist");

    /** Modifier names read by the town code. {@code storage_cap_<resource>} is matched separately. */
    private static final Set<String> KNOWN_MODIFIERS = Set.of(
            "pop_cap", "tourist_cap", "wu_cap", "storage_cap_all", "border", "happiness", "research");

    /** Costs that are checked against a town statistic but never consumed. */
    private static final Set<String> REQUIREMENT_ONLY = Set.of("tourism", "tourism_dist", "pop", "happiness");

    private ConfigValidator() {
    }

    /** Runs every check and returns the report they were added to. */
    public static ValidationReport validate() {
        ValidationReport report = ValidationReport.current();
        for (ResourceType type : ResourceRegistry.getAll()) {
            validateResource(report, type);
        }
        for (ProductionRecipe recipe : ProductionRegistry.getAll()) {
            validateRecipe(report, recipe);
        }
        for (UpgradeNode node : UpgradeRegistry.getAll()) {
            validateNode(report, node);
        }
        for (BiomeRegistry.BiomeKit kit : BiomeRegistry.getAllKits()) {
            validateKit(report, kit);
            checkStarterGrowth(report, kit);
        }
        for (com.quackers29.businesscraft.world.BiomeEffects.Row row
                : com.quackers29.businesscraft.world.BiomeEffects.getAll()) {
            String label = row.displayName().isEmpty() ? String.join(";", row.biomeIds()) : row.displayName();
            for (Effect effect : row.effects()) {
                checkEffect(report, BIOMES, label, effect);
            }
        }
        return report;
    }

    // --- items.csv ---

    private static void validateResource(ValidationReport report, ResourceType type) {
        if (!McIds.exists(type.getCanonicalItemId())) {
            report.error(ITEMS, type.getId(), "mc_item_id '" + type.getCanonicalItemId() + "' is not an item");
        } else if (McIds.maxStackSize(type.getCanonicalItemId()) == 1) {
            report.warning(ITEMS, type.getId(), "mc_item_id '" + type.getCanonicalItemId()
                    + "' does not stack, so trades, payouts and courier cargo carry one per slot; pick an item that stacks");
        }
        for (String entry : type.getListedEquivalents()) {
            if (entry.startsWith(com.quackers29.businesscraft.economy.ResourceType.FOOD_RANGE_PREFIX)) {
                if (McIds.exists(type.getCanonicalItemId()) && !McIds.isFood(type.getCanonicalItemId())) {
                    report.warning(ITEMS, type.getId(), "'" + entry + "' matches food by its score against mc_item_id '"
                            + type.getCanonicalItemId() + "', which is not food, so it adds nothing");
                }
                continue;
            }
            var parsed = com.quackers29.businesscraft.economy.ResourceType.ListedEquivalent.parse(entry);
            if (parsed != null && !parsed.tag() && !McIds.exists(parsed.id())) {
                report.error(ITEMS, type.getId(), "equivalent '" + entry + "' is not an item");
            }
        }
    }

    // --- productions.csv ---

    private static void validateRecipe(ValidationReport report, ProductionRecipe recipe) {
        String id = recipe.getId();
        for (ResourceAmount input : recipe.getInputs()) {
            String resId = baseResourceId(input.resourceId);
            if (!isItem(resId) && !resId.equals("pop") && !resId.equals("wu")) {
                report.error(PRODUCTIONS, id, "input '" + resId + "' is not a resource in " + ITEMS
                        + " (nor pop or wu), so the recipe can never run");
            }
            checkExpression(report, id, "input " + resId, input);
        }
        for (ResourceAmount output : recipe.getOutputs()) {
            String resId = baseResourceId(output.resourceId);
            if (!isItem(resId) && !TOWN_STATS.contains(resId) && !isModifier(resId)) {
                report.error(PRODUCTIONS, id,
                        "output '" + resId + "' is not a resource in " + ITEMS + ", pop, wu, tourist or a known stat");
            }
            checkExpression(report, id, "output " + resId, output);
        }
        for (Condition cond : recipe.getConditions()) {
            checkCondition(report, id, cond);
        }
    }

    /** Mirrors the "pop*" / "*pop" id rewrite done when a recipe runs. */
    private static String baseResourceId(String rawId) {
        if (rawId.startsWith("pop*"))
            return rawId.substring(4);
        if (rawId.endsWith("*pop"))
            return rawId.substring(0, rawId.length() - 4);
        return rawId;
    }

    private static void checkExpression(ValidationReport report, String recipeId, String what,
            ResourceAmount amount) {
        String expr = amount.amountExpression;
        if (expr == null || expr.isEmpty()) {
            report.error(PRODUCTIONS, recipeId, what + " has an empty amount");
            return;
        }
        for (String token : expr.split("\\*")) {
            token = token.trim();
            if (token.isEmpty() || isNumber(token) || isExpressionVariable(token)) {
                continue;
            }
            report.error(PRODUCTIONS, recipeId,
                    what + " amount '" + expr + "' has unknown token '" + token + "' (evaluates as 0)");
        }
    }

    private static boolean isExpressionVariable(String token) {
        return token.equalsIgnoreCase("pop") || token.equalsIgnoreCase("happiness") || token.equalsIgnoreCase("wu")
                || isModifierTarget(token);
    }

    private static void checkCondition(ValidationReport report, String recipeId, Condition cond) {
        if (cond.isAnyOf()) {
            for (Condition alternative : cond.getAlternatives()) {
                checkCondition(report, recipeId, alternative);
            }
            return;
        }
        String target = cond.getTarget();
        if (target.equals("surplus")) {
            String value = cond.getValue();
            if (!isItem(value) && !TOWN_STATS.contains(value)) {
                report.error(PRODUCTIONS, recipeId, "surplus condition names unknown resource '" + value + "'");
            }
            return;
        }
        if (cond.isReserve()) {
            String resource = cond.reserveResource();
            if (!isItem(resource)) {
                report.error(PRODUCTIONS, recipeId, "reserve condition names unknown resource '" + resource + "'");
            }
            return;
        }
        boolean knownTarget = target.equals("happiness") || target.equals("pop") || target.equals("wu")
                || target.equals("crowding") || isItem(target) || isModifierTarget(target);
        if (!knownTarget) {
            report.error(PRODUCTIONS, recipeId, "condition target '" + target + "' is not a resource, pop, "
                    + "happiness, wu or a known stat");
        }
    }

    // --- upgrades.csv ---

    private static void validateNode(ValidationReport report, UpgradeNode node) {
        String id = node.getId();
        for (String pre : node.getPrereqNodes()) {
            if (pre.startsWith(UpgradeNode.BIOME_PREREQ)) {
                String biome = pre.substring(UpgradeNode.BIOME_PREREQ.length());
                String bare = biome.startsWith("#") ? biome.substring(1) : biome;
                if (bare.isEmpty() || com.quackers29.businesscraft.util.BCIds.tryParse(bare) == null) {
                    report.error(UPGRADES, id, "prerequisite '" + pre + "' is not biome:<biome id or #tag>");
                }
                continue;
            }
            if (UpgradeRegistry.get(pre) == null) {
                report.error(UPGRADES, id, "prerequisite '" + pre + "' is not a node");
            }
        }
        List<ResourceAmount> costs = node.getCosts();
        if (costs != null) {
            for (ResourceAmount cost : costs) {
                String resId = cost.resourceId;
                boolean requirement = REQUIREMENT_ONLY.contains(resId) || resId.startsWith("tourism_");
                if (!isItem(resId) && !resId.equals("wu") && !requirement) {
                    report.error(UPGRADES, id, "cost '" + resId + "' is not a resource in " + ITEMS + " (nor wu)");
                }
            }
        }
        for (Effect effect : node.getEffects()) {
            checkEffect(report, UPGRADES, node.getId(), effect);
            if (effect.getVerb() == Effect.Verb.SPEED && ProductionRegistry.get(effect.getTarget()) != null
                    && !unlockedBefore(node, effect.getTarget())) {
                report.warning(UPGRADES, node.getId(), "effect '" + effect + "' also unlocks '" + effect.getTarget()
                        + "', and no prerequisite of this node has unlock:" + effect.getTarget());
            }
        }
        if (node.getResearchMinutes() < 0) {
            report.warning(UPGRADES, id, "research_minutes is negative");
        }
    }

    private static void checkEffect(ValidationReport report, String file, String owner, Effect effect) {
        String target = effect.getTarget();
        if (effect.isRecipeFactor()) {
            checkRecipeFactor(report, file, owner, effect);
            return;
        }
        boolean valid = switch (effect.getVerb()) {
            case STAT -> isModifier(target);
            case UNLOCK, SPEED -> ProductionRegistry.get(target) != null;
            case GRANT -> UpgradeRegistry.get(target) != null;
            case INPUT, OUTPUT -> true;
        };
        if (!valid) {
            String kind = switch (effect.getVerb()) {
                case STAT -> "a known stat";
                case UNLOCK, SPEED -> "a recipe in " + PRODUCTIONS;
                case GRANT -> "a node in " + UPGRADES;
                case INPUT, OUTPUT -> "";
            };
            report.error(file, owner, "effect '" + effect + "': '" + target + "' is not " + kind);
        }
    }

    /**
     * An {@code input:} or {@code output:} effect: the recipe or group exists, and the resource is an input
     * (or output) of at least one recipe it covers.
     */
    private static void checkRecipeFactor(ValidationReport report, String file, String owner, Effect effect) {
        String pattern = effect.getTarget();
        boolean anyRecipe = false;
        boolean resourceFound = false;
        for (ProductionRecipe listed : ProductionRegistry.getAll()) {
            if (!Effect.recipeMatches(pattern, listed.getId(), listed.getGroup())) {
                continue;
            }
            anyRecipe = true;
            for (ProductionRecipe recipe : com.quackers29.businesscraft.production.NeedsRegistry.variants(listed)) {
                List<ResourceAmount> amounts = effect.getVerb() == Effect.Verb.INPUT ? recipe.getInputs()
                        : recipe.getOutputs();
                for (ResourceAmount amount : amounts) {
                    if (Effect.resourceMatches(effect.getResource(), amount.parsed.resourceId())) {
                        resourceFound = true;
                    }
                }
            }
        }
        String side = effect.getVerb() == Effect.Verb.INPUT ? "an input" : "an output";
        if (!anyRecipe) {
            report.error(file, owner, "effect '" + effect + "': '" + pattern + "' is not a recipe or #group in "
                    + PRODUCTIONS);
        } else if (!resourceFound) {
            report.error(file, owner, "effect '" + effect + "': '" + effect.getResource() + "' is not " + side
                    + " of any recipe it covers");
        }
    }

    /** True when the node, a prerequisite of it, or a node one of those grants unlocks the recipe. */
    private static boolean unlockedBefore(UpgradeNode node, String recipeId) {
        Deque<UpgradeNode> open = new ArrayDeque<>();
        Set<String> seen = new HashSet<>();
        open.add(node);
        while (!open.isEmpty()) {
            UpgradeNode next = open.pop();
            if (!seen.add(next.getId())) {
                continue;
            }
            List<String> related = new ArrayList<>(next.getPrereqNodes());
            for (Effect effect : next.getEffects()) {
                if (effect.getVerb() == Effect.Verb.UNLOCK && effect.getTarget().equals(recipeId)) {
                    return true;
                }
                if (effect.getVerb() == Effect.Verb.GRANT) {
                    related.add(effect.getTarget());
                }
            }
            for (String id : related) {
                UpgradeNode other = UpgradeRegistry.get(id);
                if (other != null) {
                    open.add(other);
                }
            }
        }
        return false;
    }

    // --- kits.csv ---

    /**
     * Warns when a kit's town, holding its cheapest diet in full, would not be happy enough to grow: its
     * starting nodes' {@code stat:happiness}, plus every need of needs.csv it is big enough for at its last
     * (cheapest) tier, minus the tax penalty when taxes start unlocked, against each population recipe's
     * {@code happiness>} condition.
     */
    private static void checkStarterGrowth(ValidationReport report, BiomeRegistry.BiomeKit kit) {
        if (com.quackers29.businesscraft.production.NeedsRegistry.getAll().isEmpty()) {
            return;
        }
        float pop = kit.startingValues == null ? 0f : kit.startingValues.getOrDefault("pop", 0f);
        float happiness = 0f;
        boolean taxes = false;
        if (kit.startingNodes != null) {
            for (String entry : kit.startingNodes) {
                String[] parts = entry.split(":");
                UpgradeNode node = UpgradeRegistry.get(parts[0].trim());
                if (node == null) {
                    continue;
                }
                int level = 1;
                if (parts.length > 1) {
                    try {
                        level = Integer.parseInt(parts[1].trim());
                    } catch (NumberFormatException e) {
                        continue;
                    }
                }
                for (Effect effect : node.getEffects()) {
                    if (effect.getVerb() == Effect.Verb.STAT && effect.getTarget().equals("happiness")) {
                        happiness += node.calculateEffectValue(effect, level);
                    }
                    if (effect.isUnlock() && effect.getTarget().equals(
                            com.quackers29.businesscraft.town.components.TownProductionComponent.TAX_RECIPE_ID)) {
                        taxes = true;
                    }
                }
            }
        }
        for (com.quackers29.businesscraft.production.NeedsRegistry.Need need
                : com.quackers29.businesscraft.production.NeedsRegistry.getAll()) {
            int minPop = need.minPop() != null ? need.minPop() : ProductionConfig.get().minPopForUpkeep;
            if (pop >= minPop) {
                happiness += need.tiers().get(need.tiers().size() - 1).happiness();
            }
        }
        if (taxes) {
            happiness -= (float) ProductionConfig.get().taxHappinessPenalty;
        }
        for (ProductionRecipe recipe : ProductionRegistry.getAll()) {
            boolean grows = recipe.getOutputs().stream().anyMatch(o -> o.parsed.resourceId().equals("pop"));
            if (!grows) {
                continue;
            }
            for (Condition cond : recipe.getConditions()) {
                for (Condition way : cond.isAnyOf() ? cond.getAlternatives() : List.of(cond)) {
                    if (!"happiness".equals(way.getTarget())) {
                        continue;
                    }
                    float need;
                    try {
                        need = Float.parseFloat(way.getValue());
                    } catch (NumberFormatException e) {
                        continue;
                    }
                    boolean ok = ">".equals(way.getOperator()) ? happiness > need
                            : ">=".equals(way.getOperator()) ? happiness >= need : true;
                    if (!ok) {
                        report.warning(KITS, kit.variantId, "a town of this kit on its cheapest diet has about "
                                + Math.round(happiness) + " happiness, so '" + recipe.getId() + "' (happiness"
                                + way.getOperator() + way.getValue() + ") never grows it");
                    }
                }
            }
        }
    }

    private static void validateKit(ValidationReport report, BiomeRegistry.BiomeKit kit) {
        String id = kit.variantId;
        for (String entry : kit.startingNodes) {
            String nodeId = entry.contains(":") ? entry.substring(0, entry.indexOf(':')) : entry;
            if (UpgradeRegistry.get(nodeId) == null) {
                report.error(KITS, id, "starting node '" + nodeId + "' is not in " + UPGRADES);
            }
        }
        for (String key : kit.startingValues.keySet()) {
            if (key.equals("border")) {
                report.warning(KITS, id,
                        "starting value 'border' is not used; set general.defaultBorderRadius in businesscraft.toml");
                continue;
            }
            boolean known = key.equals("pop") || key.equals("happiness") || key.equals("tourist")
                    || key.endsWith("_cap") || key.endsWith("_modifier") || isItem(key);
            if (!known) {
                report.error(KITS, id, "starting value '" + key + "' is not a resource or known stat");
            }
        }
        if (kit.weight <= 0) {
            report.warning(KITS, id, "weight " + kit.weight + " means this variant is never chosen");
        }
    }

    // --- helpers ---

    private static boolean isItem(String id) {
        return ResourceRegistry.get(id) != null;
    }

    /** Known town stat or {@code storage_cap_<resource>}. */
    private static boolean isModifier(String id) {
        if (KNOWN_MODIFIERS.contains(id))
            return true;
        return id.startsWith("storage_cap_") && isItem(id.substring("storage_cap_".length()));
    }

    /** Anything an upgrade modifier lookup can meaningfully return: a stat, a recipe or a node. */
    private static boolean isModifierTarget(String id) {
        return isModifier(id) || ProductionRegistry.get(id) != null || UpgradeRegistry.get(id) != null;
    }

    private static boolean isNumber(String s) {
        try {
            Float.parseFloat(s);
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }
}
