package com.quackers29.businesscraft.economy;

import com.quackers29.businesscraft.mc.Currency;
import com.quackers29.businesscraft.data.parsers.DataParser.ResourceAmount;
import com.quackers29.businesscraft.production.ProductionRecipe;
import com.quackers29.businesscraft.production.ProductionRegistry;
import com.quackers29.businesscraft.town.service.TownStockService;

import java.util.HashSet;
import java.util.OptionalDouble;
import java.util.Set;

/**
 * The emerald value of one unit of a resource before any trade has moved its market price:
 * {@code base_price} from items.csv, or when that is blank the cost of making it with the
 * cheapest recipe in productions.csv.
 */
public final class ReferencePrices {
    /** Price of a resource that has no base price and that nothing makes. */
    private static final double UNKNOWN_PRICE = 1.0;
    private static final double EMERALDS_PER_CYCLE_MINUTE = 0.5;
    /** Town size assumed for amounts that scale with population, such as {@code 0.4*pop}. */
    private static final double TYPICAL_POPULATION = 5.0;

    private ReferencePrices() {
    }

    /** The price of a resource nothing prices: no base price, no recipe. */
    public static float unknownPrice() {
        return (float) UNKNOWN_PRICE;
    }

    public static float unitPrice(String resourceId) {
        return (float) find(resourceId).orElse(UNKNOWN_PRICE);
    }

    /** Empty when the resource has no base price and no recipe to derive one from. */
    public static OptionalDouble find(String resourceId) {
        double price = resolve(resourceId, new HashSet<>());
        return price > 0 ? OptionalDouble.of(price) : OptionalDouble.empty();
    }

    /** NaN when there is nothing to derive a price from, including recipe loops. */
    private static double resolve(String resourceId, Set<String> visiting) {
        ResourceType type = ResourceRegistry.get(resourceId);
        if (type != null && type.getBasePrice() > 0) {
            return type.getBasePrice();
        }
        // Emeralds are the unit prices are counted in
        if (resourceId.equals(Currency.ledgerId())) {
            return 1.0;
        }
        if (!visiting.add(resourceId)) {
            return Double.NaN;
        }
        double cheapest = Double.NaN;
        for (ProductionRecipe recipe : ProductionRegistry.getAll()) {
            double price = priceThrough(recipe, resourceId, visiting);
            if (price > 0 && !(price >= cheapest)) {
                cheapest = price;
            }
        }
        visiting.remove(resourceId);
        return cheapest;
    }

    private static double priceThrough(ProductionRecipe recipe, String resourceId, Set<String> visiting) {
        double made = 0;
        for (ResourceAmount output : recipe.getOutputs()) {
            if (output.resourceId.equals(resourceId)) {
                made += quantity(output);
            }
        }
        if (made <= 0) {
            return Double.NaN;
        }
        double cost = recipe.getBaseCycleTimeMinutes() * EMERALDS_PER_CYCLE_MINUTE;
        for (ResourceAmount input : recipe.getInputs()) {
            cost += quantity(input) * resolve(input.resourceId, visiting);
        }
        return cost / made;
    }

    private static double quantity(ResourceAmount amount) {
        if (amount.amount > 0) {
            return amount.amount;
        }
        String expression = amount.amountExpression;
        String number = expression.split("[^0-9.]", 2)[0];
        double factor = 1.0;
        try {
            if (!number.isEmpty()) {
                factor = Double.parseDouble(number);
            }
        } catch (NumberFormatException e) {
            // not a leading number; count it as one
        }
        return expression.contains("pop") ? factor * TYPICAL_POPULATION : factor;
    }
}
