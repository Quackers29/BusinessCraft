package com.quackers29.businesscraft.economy;

import com.quackers29.businesscraft.config.ProductionConfig;
import com.quackers29.businesscraft.town.Town;

/**
 * Read access to prices at a town. The global price per unit is {@link GlobalMarket#getPrice}; a
 * town adjusts it by where its stock sits in its target range, which runs from
 * {@code production.minStockPercent} to {@code production.excessStockPercent} of its storage cap.
 */
public final class TownMarket {
    private TownMarket() {
    }

    /** This town's quote for an item worth {@code unitsPerItem} units of a resource. */
    public static MarketQuote quote(Town town, String resourceId, float unitsPerItem) {
        GlobalMarket market = GlobalMarket.get();
        double cap = town.getStorageCap(resourceId);
        double low = cap * ProductionConfig.get().minStockPercent / 100.0;
        double high = Math.max(low, cap * ProductionConfig.get().excessStockPercent / 100.0);
        return new MarketQuote(market.getBasePrice(resourceId), market.getPlayerOffset(resourceId),
                town.getTotalResourceCount(resourceId), cap, low, high, unitsPerItem);
    }

    /** This town's current price of one unit of a resource, before the spread. */
    public static float unitPrice(Town town, String resourceId) {
        return (float) quote(town, resourceId, 1.0f).townPrice();
    }
}
