package com.quackers29.businesscraft.town.components;

import com.quackers29.businesscraft.config.ProductionConfig;
import com.quackers29.businesscraft.data.codec.TownCodec;
import com.quackers29.businesscraft.data.parsers.DataParser.ResourceAmount;
import com.quackers29.businesscraft.economy.ResourceRegistry;
import com.quackers29.businesscraft.production.NeedsRegistry;
import com.quackers29.businesscraft.production.ProductionRecipe;
import com.quackers29.businesscraft.production.ProductionRegistry;
import com.quackers29.businesscraft.town.Town;
import net.minecraft.core.BlockPos;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Generated boundary checks for ordinary stock conversions. No assumptions about market access or progression. */
public final class RecipeTransactions {
    private RecipeTransactions() {}

    public record Result(int cases, String unsupported) {}

    public static Map<String, Result> verifyLoaded() {
        boolean allocation = ProductionConfig.get().labourAllocation;
        try {
            ProductionConfig.get().labourAllocation = false;
            Map<String, Result> results = new TreeMap<>();
            for (var recipe : ProductionRegistry.getAll()) results.put(recipe.getId(), verify(recipe));
            return results;
        } finally {
            ProductionConfig.get().labourAllocation = allocation;
        }
    }

    private static Result verify(ProductionRecipe recipe) {
        var need = NeedsRegistry.get(recipe.getId());
        if (need != null) return verifyNeed(need);
        if (TownProductionComponent.TOURISM_RECIPE_ID.equals(recipe.getId())) return new Result(0, "tourism clock");
        if (!recipe.getConditions().isEmpty()) return new Result(0, "guarded");
        Map<String, Long> inputs = new TreeMap<>(), outputs = new TreeMap<>();
        if (!read(recipe.getInputs(), inputs) || !read(recipe.getOutputs(), outputs)) {
            return new Result(0, "requires distinct, literal whole amounts of registered stock or labour");
        }
        if (inputs.isEmpty() || outputs.isEmpty() || !java.util.Collections.disjoint(inputs.keySet(), outputs.keySet())) {
            return new Result(0, "requires disjoint nonempty inputs and outputs");
        }
        exercise(recipe, inputs, outputs, null);
        for (String missing : inputs.keySet()) exercise(recipe, inputs, outputs, missing);
        return new Result(1 + inputs.size(), "");
    }

    private static Result verifyNeed(NeedsRegistry.Need need) {
        int threshold = need.minPop() == null ? ProductionConfig.get().minPopForUpkeep : need.minPop();
        if (threshold < 0 || threshold >= 10_000 || need.cycleMinutes() <= CoarseStep.MINUTES) {
            return new Result(0, "need threshold or time outside fixture range");
        }
        // At a multiple of 100 villagers, hundredths per person resolve to whole units.
        int population = (threshold / 100 + 1) * 100;
        Map<String, Long> costs = new TreeMap<>();
        for (var tier : need.tiers()) {
            var amount = tier.amount();
            String expression = amount.amountExpression;
            if (ResourceRegistry.get(amount.resourceId) == null ||
                    !expression.matches("[0-9]{1,6}([.][0-9]{1,2})?([*]pop)?")) {
                return new Result(0, "need requires item amounts, optionally per villager to hundredths");
            }
            double units = Double.parseDouble(expression.replace("*pop", "")) *
                    (expression.endsWith("*pop") ? population : 1);
            long cost = Math.round(units);
            if (cost <= 0 || cost > 999_999 || Math.abs(cost - units) > 1e-6 ||
                    costs.put(amount.resourceId, cost) != null) {
                return new Result(0, "need requires distinct stocks with whole charges at sample population");
            }
        }
        Town exempt = needTown(threshold, costs);
        assertEquals(TownProductionComponent.RecipeState.NOT_NEEDED,
                exempt.getProduction().getRecipeStatus(need.recipe()).state(), need.id());
        // Supply all lower tiers, then short each preferred one to force the next choice.
        for (var tier : need.tierRecipes()) {
            String item = tier.getInputs().get(0).resourceId;
            String label = need.id() + " tier " + item;
            Town town = needTown(population, costs);
            var active = town.getProduction().activeTier(need.recipe());
            assertEquals(item, active.getInputs().get(0).resourceId, label + " stock " + costs);
            Map<String, Long> expected = new TreeMap<>(costs);
            expected.put(item, 0L);
            completeStep(town, tier, expected, label);
            costs.compute(item, (key, value) -> value - 1);
        }
        Town shortfall = needTown(population, costs);
        assertEquals(TownProductionComponent.RecipeState.STARVING,
                shortfall.getProduction().getRecipeStatus(need.recipe()).state(), need.id());
        return new Result(need.tiers().size() + 2, "");
    }

    private static Town needTown(int population, Map<String, Long> stock) {
        Town town = new Town(new UUID(0, 22), BlockPos.ZERO, "Upkeep");
        town.getUpgrades().addFlatModifier("storage_cap_all", 1_000_000);
        town.getUpgrades().addFlatModifier("pop_cap", 10_000);
        town.setPopulation(population);
        stock.forEach(town::addResource);
        return town;
    }

    private static boolean read(List<ResourceAmount> amounts, Map<String, Long> result) {
        for (var amount : amounts) {
            String id = amount.resourceId;
            if (!"wu".equals(id) && ResourceRegistry.get(id) == null) return false;
            // Bound the fixture's stock to exact integers in float-backed caps.
            if (!amount.amountExpression.matches("[1-9][0-9]{0,5}")) return false;
            if (result.put(id, Long.parseLong(amount.amountExpression)) != null) return false;
        }
        return true;
    }

    private static void exercise(ProductionRecipe recipe, Map<String, Long> inputs, Map<String, Long> outputs,
                                 String missing) {
        String id = recipe.getId();
        String label = id + (missing == null ? " funded" : " short " + missing);
        Town town = new Town(new UUID(0, 21), BlockPos.ZERO, "Transaction");
        town.getUpgrades().addFlatModifier("storage_cap_all", 1_000_000);
        town.getUpgrades().addFlatModifier("wu_cap", 1_000_000);
        town.getUpgrades().addFlatModifier(id, 1);
        Map<String, Long> expected = new TreeMap<>(inputs);
        if (missing != null) expected.compute(missing, (key, value) -> value - 1);
        expected.forEach((key, value) -> {
            if ("wu".equals(key)) town.addWorkUnits(value);
            else town.addResource(key, value);
        });
        outputs.keySet().forEach(key -> expected.put(key, 0L));
        checkStock(town, expected, label + " setup");
        var production = town.getProduction();
        var status = production.getRecipeStatus(recipe);
        if (missing == null) {
            assertEquals(TownProductionComponent.RecipeState.RUNNING, status.state(), label);
            expected.replaceAll((key, value) -> outputs.getOrDefault(key, 0L));
        } else {
            assertEquals(TownProductionComponent.RecipeState.MISSING_INPUT, status.state(), label);
            assertEquals(missing, status.detail(), label);
        }
        completeStep(town, recipe, expected, label);
    }

    private static void completeStep(Town town, ProductionRecipe recipe, Map<String, Long> expected, String label) {
        var production = town.getProduction();
        float progress = Math.max(0, production.getCycleMinutes(recipe) - CoarseStep.MINUTES / 2);
        production.restore(Map.of(recipe.getId(), progress), Map.of());
        for (int tick = 0; tick < CoarseStep.TICKS; tick++) production.tick();
        checkStock(town, expected, label);
        checkStock(TownCodec.read(TownCodec.write(town)), expected, label + " reload");
    }

    private static void checkStock(Town town, Map<String, Long> expected, String label) {
        expected.forEach((id, value) -> assertEquals(value.longValue(),
                "wu".equals(id) ? town.getWorkUnits() : town.getResourceCount(id), label + " stock " + id));
    }
}
