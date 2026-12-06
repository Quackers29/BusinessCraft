package com.quackers29.businesscraft.town.service;

import com.quackers29.businesscraft.data.parsers.DataParser.ResourceAmount;
import com.quackers29.businesscraft.economy.GlobalMarket;
import com.quackers29.businesscraft.economy.ReferencePrices;
import com.quackers29.businesscraft.economy.ResourceRegistry;
import com.quackers29.businesscraft.mc.Currency;
import com.quackers29.businesscraft.production.ProductionRecipe;
import com.quackers29.businesscraft.production.ProductionRegistry;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.components.TownProductionComponent;

import java.util.HashSet;
import java.util.Set;

/**
 * A town's own cost of making one unit of a resource, in emeralds: its reservation price. Per batch of its
 * cheapest unlocked recipe, labour at the town's shadow wage plus money inputs plus every item input at the
 * town's own cost of making it (or the market price when it cannot), divided by the units the batch makes.
 * Biome and research factors are included. A town never sells below this cost and never bids above it.
 */
public final class TownCostService {
    private final Town town;

    public TownCostService(Town town) {
        this.town = town;
    }

    /** Whether an unlocked recipe of this town makes the resource. */
    public boolean canMake(String resourceId) {
        for (ProductionRecipe recipe : ProductionRegistry.getAll()) {
            if (unlocked(recipe) && makes(recipe, resourceId)) {
                return true;
            }
        }
        return false;
    }

    /** Emeralds one batch of the recipe costs this town: every input at {@link #inputPrice}. */
    public double batchCost(ProductionRecipe recipe) {
        TownProductionComponent production = town.getProduction();
        double batch = 0;
        for (ResourceAmount input : recipe.getInputs()) {
            batch += production.resolveInputAmount(recipe, input) * inputPrice(input.parsed.resourceId(), new HashSet<>());
        }
        return batch;
    }

    /** Emeralds per unit to make the resource here; NaN when no unlocked recipe makes it. */
    public double unitCost(String resourceId) {
        return cost(resourceId, new HashSet<>());
    }

    private double cost(String resourceId, Set<String> visiting) {
        if (!visiting.add(resourceId)) {
            return Double.NaN; // a recipe loop: price this input at the market instead
        }
        double cheapest = Double.NaN;
        TownProductionComponent production = town.getProduction();
        for (ProductionRecipe recipe : ProductionRegistry.getAll()) {
            if (!unlocked(recipe)) {
                continue;
            }
            double made = 0;
            for (ResourceAmount output : recipe.getOutputs()) {
                if (output.parsed.resourceId().equals(resourceId)) {
                    made += production.resolveOutputAmount(recipe, output);
                }
            }
            if (made <= 0) {
                continue;
            }
            double batch = 0;
            for (ResourceAmount input : recipe.getInputs()) {
                batch += production.resolveInputAmount(recipe, input) * inputPrice(input.parsed.resourceId(), visiting);
            }
            double perUnit = batch / made;
            if (!(perUnit >= cheapest)) {
                cheapest = perUnit;
            }
        }
        visiting.remove(resourceId);
        return cheapest;
    }

    /** Labour at the shadow wage, money at 1, an item at the town's own cost or the market, whichever is lower. */
    private double inputPrice(String resourceId, Set<String> visiting) {
        if (resourceId.equals("wu")) {
            return town.getProduction().getShadowWage();
        }
        if (resourceId.equals(Currency.ledgerId())) {
            return 1.0;
        }
        if (ResourceRegistry.get(resourceId) == null) {
            return 0.0; // population and other town stats are not bought
        }
        double own = cost(resourceId, visiting);
        double market = marketPrice(resourceId);
        return Double.isNaN(own) ? market : Math.min(own, market);
    }

    /** The global market price, or the reference price before the market lists the resource. */
    public static double marketPrice(String resourceId) {
        float price = GlobalMarket.get().getPrice(resourceId);
        return price > 0 ? price : ReferencePrices.unitPrice(resourceId);
    }

    private boolean unlocked(ProductionRecipe recipe) {
        return town.getUpgrades().getModifier(recipe.getId()) > 0;
    }

    private static boolean makes(ProductionRecipe recipe, String resourceId) {
        for (ResourceAmount output : recipe.getOutputs()) {
            if (output.parsed.resourceId().equals(resourceId)) {
                return true;
            }
        }
        return false;
    }
}
