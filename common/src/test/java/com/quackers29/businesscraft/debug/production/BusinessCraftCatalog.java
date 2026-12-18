package com.quackers29.businesscraft.debug.production;

import com.google.gson.GsonBuilder;
import com.quackers29.businesscraft.config.ProductionConfig;
import com.quackers29.businesscraft.config.ValidationReport;
import com.quackers29.businesscraft.data.parsers.DataParser.ResourceAmount;
import com.quackers29.businesscraft.data.parsers.Effect;
import com.quackers29.businesscraft.economy.ReferencePrices;
import com.quackers29.businesscraft.economy.ResourceRegistry;
import com.quackers29.businesscraft.entity.TouristTradeCatalog;
import com.quackers29.businesscraft.mc.McIds;
import com.quackers29.businesscraft.production.NeedsRegistry;
import com.quackers29.businesscraft.production.ProductionRecipe;
import com.quackers29.businesscraft.production.ProductionRegistry;
import com.quackers29.businesscraft.production.UpgradeNode;
import com.quackers29.businesscraft.production.UpgradeRegistry;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.TownManager;
import com.quackers29.businesscraft.world.BiomeRegistry;
import net.minecraft.core.BlockPos;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;

/** Adapter from loaded game registries to the versioned, game-independent dependency format. */
final class BusinessCraftCatalog {
    record Rule(String id, List<String> requires, List<String> provides, List<String> conditions, boolean external) {}
    record Start(String id, List<String> given, Map<String, ?> details) {}

    final int version = 1;
    final Map<String, Object> facts = new TreeMap<>();
    final List<Rule> rules = new ArrayList<>();
    final List<Start> starts = new ArrayList<>();
    final List<String> notes = new ArrayList<>();
    private final transient Set<String> biomes = new TreeSet<>();
    private final transient Set<String> resources = new TreeSet<>();

    static BusinessCraftCatalog capture() {
        var catalog = new BusinessCraftCatalog();
        catalog.resources.addAll(List.of("pop", "wu", "tourist", "happiness", "tourism", "tourism_dist"));
        ValidationReport.current().issues().forEach(issue -> catalog.notes.add(issue.describe()));
        catalog.trade();
        ProductionRegistry.getAll().forEach(catalog::recipe);
        UpgradeRegistry.getAll().forEach(catalog::upgrade);
        for (String id : List.of("tourism", "tourism_dist")) {
            catalog.rule("visitors:" + id, List.of(), List.of(catalog.resource(id)),
                    List.of("visiting passengers"), true);
        }
        BiomeRegistry.getAllKits().forEach(catalog::kit);
        catalog.starts.sort(java.util.Comparator.comparing(Start::id));
        catalog.rules.sort(java.util.Comparator.comparing(Rule::id));
        catalog.notes.sort(String::compareTo);
        return catalog;
    }

    void write(Path path) throws IOException {
        Files.createDirectories(path.getParent());
        try (var writer = Files.newBufferedWriter(path)) {
            new GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create().toJson(this, writer);
        }
    }

    private String resource(String id) {
        resources.add(id);
        String key = "resource:" + id;
        facts.putIfAbsent(key, Map.of("registered", false));
        return key;
    }

    private void rule(String id, Collection<String> requires, Collection<String> provides,
                      List<String> conditions, boolean external) {
        rules.add(new Rule(id, List.copyOf(new TreeSet<>(requires)), List.copyOf(new TreeSet<>(provides)),
                List.copyOf(conditions), external));
    }

    private void trade() {
        Map<String, Set<String>> offers = new TreeMap<>();
        for (var trade : TouristTradeCatalog.all()) {
            if ("ticket".equals(trade.id())) continue;
            var item = McIds.id(trade.resultItem());
            if (item == null) continue;
            for (var type : ResourceRegistry.getAllFor(item)) {
                offers.computeIfAbsent(type.getId(), k -> new TreeSet<>()).add(trade.id() + " rank "
                        + trade.minLevel() + " " + trade.costCount() + "x" + McIds.id(trade.costItem())
                        + " -> " + trade.resultCount() + "x" + item);
            }
        }
        for (var type : ResourceRegistry.getAll()) {
            String key = resource(type.getId());
            boolean listed = ReferencePrices.find(type.getId()).isPresent();
            var deals = offers.getOrDefault(type.getId(), Set.of());
            facts.put(key, Map.of("registered", true, "item", String.valueOf(type.getCanonicalItemId()),
                    "basePrice", type.getBasePrice(), "playerOffers", deals, "referencePrice", listed));
            // A tourist deal supplies the player. Never infer that a town has received a shipment.
            if (listed) rule("market:" + type.getId(), List.of(), List.of(key),
                    List.of("outside seller and delivery required"), true);
        }
    }

    private void upgrade(UpgradeNode node) {
        String id = "upgrade:" + node.getId();
        Set<String> inputs = new TreeSet<>();
        for (String pre : node.getPrereqNodes()) {
            if (UpgradeNode.isBiomePrereq(pre)) {
                biomes.add(pre);
                inputs.add(pre);
            } else inputs.add("upgrade:" + pre);
        }
        var costs = node.getCosts() == null ? List.<ResourceAmount>of() : node.getCosts();
        for (var cost : costs) if (cost.amount > 0) inputs.add(resource(cost.resourceId));
        facts.put(id, Map.of("costs", amounts(costs), "minutes", node.getResearchMinutes(),
                "effects", node.getEffects().stream().map(Object::toString).toList(),
                "repeats", node.getMaxRepeats(), "costMultiplier", node.getCostMultiplier()));
        rule("research:" + node.getId(), inputs, List.of(id), List.of(), false);
        Set<String> enabled = new TreeSet<>();
        for (var effect : node.getEffects()) {
            String target = effect.getTarget();
            if (effect.getVerb() == Effect.Verb.GRANT) {
                if (UpgradeRegistry.get(target) == null) {
                    notes.add(id + " grants unknown upgrade " + target);
                    continue;
                }
                enabled.add("upgrade:" + target);
            }
            if (effect.getVerb() == Effect.Verb.UNLOCK && ProductionRegistry.get(target) == null) {
                notes.add(id + " unlocks unknown recipe " + target);
            }
            // The current game tests the aggregate numeric modifier for the recipe ID.
            if (!effect.isRecipeFactor() && effect.getValue() > 0 && ProductionRegistry.get(target) != null) {
                enabled.add("enable:" + target);
            }
        }
        if (!enabled.isEmpty()) rule("effects:" + node.getId(), List.of(id), enabled, List.of(), false);
    }

    private static List<String> amounts(List<ResourceAmount> values) {
        return values.stream().map(a -> a.resourceId + ":" + a.amountExpression).toList();
    }

    private void recipe(ProductionRecipe base) {
        String name = base.getId();
        var need = NeedsRegistry.get(name);
        if (need != null) {
            facts.put("need:" + name, Map.of("completion", name, "starves", need.starves(),
                    "unmetHappiness", need.unmetHappiness(), "minPopulation", threshold(need)));
        }
        int tier = 0;
        for (var recipe : NeedsRegistry.variants(base)) {
            String key = need == null ? "recipe:" + name : "tier:" + name + "/" + (++tier);
            Set<String> inputs = new TreeSet<>();
            Set<String> outputs = new TreeSet<>();
            outputs.add(key);
            if (need == null) inputs.add("enable:" + name);
            else outputs.add("need:" + name);
            var conditions = new ArrayList<>(recipe.getConditions().stream().map(Object::toString).toList());
            if (need != null) conditions.add("population > " + threshold(need));
            for (var input : recipe.getInputs()) {
                if (positiveOrDynamic(input, conditions)) inputs.add(resource(input.parsed.resourceId()));
            }
            for (var output : recipe.getOutputs()) {
                if (positiveOrDynamic(output, conditions)) outputs.add(resource(output.parsed.resourceId()));
            }
            Map<String, Object> details = new TreeMap<>();
            details.put("inputs", amounts(recipe.getInputs()));
            details.put("outputs", amounts(recipe.getOutputs()));
            details.put("minutes", recipe.getBaseCycleTimeMinutes());
            details.put("maxBatches", recipe.getMaxBatches());
            // The simulation records a need by its shared recipe ID, without a tier.
            if (need == null) details.put("completion", name);
            else details.put("happiness", need.tiers().get(tier - 1).happiness());
            facts.put(key, details);
            rule("run:" + key, inputs, outputs, conditions, false);
        }
    }

    private static int threshold(NeedsRegistry.Need need) {
        return need.minPop() == null ? ProductionConfig.get().minPopForUpkeep : need.minPop();
    }

    private static boolean positiveOrDynamic(ResourceAmount amount, List<String> conditions) {
        if (amount.amountExpression.contains("*") || !amount.resourceId.equals(amount.parsed.resourceId())) {
            conditions.add("dynamic " + amount.resourceId + ":" + amount.amountExpression);
            return true;
        }
        try {
            return Float.parseFloat(amount.amountExpression) > 0;
        } catch (NumberFormatException variable) {
            conditions.add("dynamic " + amount.resourceId + ":" + amount.amountExpression);
            return true;
        }
    }

    private void kit(BiomeRegistry.BiomeKit kit) {
        for (String selector : new TreeSet<>(kit.biomeIds)) {
            String id = kit.variantId + "@" + selector;
            String biome = selector;
            if (selector.startsWith("#")) {
                biome = SimBiomeTags.VANILLA.keySet().stream().sorted()
                        .filter(b -> BiomeRegistry.isInTag(b, selector)).findFirst().orElse("");
                if (biome.isEmpty()) notes.add(id + " has no matching headless biome sample");
            } else if ("*".equals(selector)) biome = "minecraft:plains";
            Town town = new Town(new UUID(0, 1), BlockPos.ZERO, "Catalog");
            TownManager.applyStartingKit(town, kit);
            town.setBiome(biome);
            town.getUpgrades().refreshModifiers();
            Set<String> given = new TreeSet<>();
            Map<String, Float> stock = new TreeMap<>();
            for (String name : resources) {
                float amount = town.getStock(name);
                if (amount > 0) {
                    given.add("resource:" + name);
                    stock.put(name, amount);
                }
            }
            for (var level : town.getUpgrades().getUpgradeLevels().entrySet()) {
                if (level.getValue() > 0 && UpgradeRegistry.get(level.getKey()) != null) {
                    given.add("upgrade:" + level.getKey());
                } else notes.add(id + " has unknown starting node " + level.getKey());
            }
            for (var recipe : ProductionRegistry.getAll()) {
                if (!NeedsRegistry.isNeed(recipe.getId()) && town.getUpgrades().getModifier(recipe.getId()) > 0) {
                    given.add("enable:" + recipe.getId());
                }
            }
            for (String gate : biomes) if (UpgradeNode.biomeAllows(gate, biome)) given.add(gate);
            starts.add(new Start(id, List.copyOf(given), Map.of("biome", biome, "stock", stock,
                    "levels", new TreeMap<>(town.getUpgrades().getUpgradeLevels()), "weight", kit.weight)));
        }
    }
}
