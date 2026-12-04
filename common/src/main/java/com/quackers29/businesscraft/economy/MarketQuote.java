package com.quackers29.businesscraft.economy;

/**
 * Everything that prices one item at one town, before the spread. The server prices trades with it
 * and the client previews them with the same numbers.
 * <p>
 * A town pays more for what it holds less of than its target range and less for what it holds more
 * of. A trade of several items is priced half-way through its own effect on the global price and the
 * town's stock, so buying and then selling the same goods always loses the spread.
 *
 * @param basePrice    town-driven global price of one resource unit
 * @param playerOffset current effect of player trades ({@link MarketImpact})
 * @param stock        units the town holds
 * @param cap          units the town can store; 0 gives the town no target range
 * @param targetLow    bottom of the town's target range, in units
 * @param targetHigh   top of the town's target range, in units
 * @param unitsPerItem resource units one item is worth
 */
public record MarketQuote(double basePrice, double playerOffset, double stock, double cap, double targetLow,
        double targetHigh, double unitsPerItem) {
    /** Share of the global price a town overflowing with an item values it at. */
    public static final double MIN_TOWN_FACTOR = 0.5;
    /** Share of the global price a town with none of an item values it at. */
    public static final double MAX_TOWN_FACTOR = 1.5;

    /** The town's price as a multiple of the global price when it holds {@code held} units. */
    public static double townFactor(double held, double cap, double targetLow, double targetHigh) {
        if (!(cap > 0) || cap >= Float.MAX_VALUE) {
            return 1.0;
        }
        if (held < targetLow) {
            return 1.0 + (MAX_TOWN_FACTOR - 1.0) * (targetLow - Math.max(0, held)) / targetLow;
        }
        if (held > targetHigh) {
            double over = cap > targetHigh ? Math.min(1.0, (held - targetHigh) / (cap - targetHigh)) : 1.0;
            return 1.0 - (1.0 - MIN_TOWN_FACTOR) * over;
        }
        return 1.0;
    }

    /** The global price of one item. */
    public double globalPrice() {
        return unitPrice(playerOffset) * unitsPerItem;
    }

    /** This town's price of one item. */
    public double townPrice() {
        return globalPrice() * townFactor(stock, cap, targetLow, targetHigh);
    }

    /** The town value of {@code count} items sold to the town, before the spread. */
    public double saleValue(int count) {
        return tradeValue(count, true);
    }

    /** The town value of {@code count} items bought from the town, before the spread. */
    public double purchaseValue(int count) {
        return tradeValue(count, false);
    }

    private double tradeValue(int count, boolean sale) {
        double units = count * unitsPerItem;
        double offset = (playerOffset + MarketImpact.afterTrade(playerOffset, units, sale)) / 2;
        double held = stock + (sale ? units : -units) / 2;
        return units * unitPrice(offset) * townFactor(held, cap, targetLow, targetHigh);
    }

    private double unitPrice(double offset) {
        return Math.max(basePrice * Math.exp(offset), GlobalMarket.MIN_PRICE);
    }
}
