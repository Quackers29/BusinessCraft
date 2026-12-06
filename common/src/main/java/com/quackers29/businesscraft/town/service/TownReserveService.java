package com.quackers29.businesscraft.town.service;

import com.quackers29.businesscraft.config.EconomyConfig;
import com.quackers29.businesscraft.config.ProductionConfig;
import com.quackers29.businesscraft.town.Town;

/**
 * How much of a resource a town holds measured against what it uses: its <b>reserve</b>, in in-game hours.
 * Buying, selling, the town's market prices, food happiness and the {@code reserve:} recipe condition all
 * read it, so a town's needs follow its use instead of a share of its storage cap.
 *
 * <ul>
 * <li>Use per hour is the steady consumption of its unlocked recipes (food upkeep included) as the
 * production screen shows it, converted to in-game hours of {@code production.dailyTickInterval}. One-off
 * research costs are not use; they reach the market through the town's wanted resources.</li>
 * <li>The buy target is {@code use x economy.reserveBuyHours}, the sell target {@code use x
 * economy.reserveSellHours}. A resource the town does not use falls back to {@code reserveFloorLow} and
 * {@code reserveFloorHigh} units. Both stay within {@code reserveMaxCapPercent} of the storage cap, buy
 * target at or below sell target.</li>
 * <li>Net rate is made minus used per hour: a town only sells what is not running down.</li>
 * </ul>
 */
public final class TownReserveService {
    /** Ticks in an in-game day of 24 hours at the default {@code dailyTickInterval}. */
    private static final double HOURS_PER_DAY = 24.0;
    private static final double TICKS_PER_MINUTE = 1200.0;

    private final Town town;

    public TownReserveService(Town town) {
        this.town = town;
    }

    /** Real minutes in one in-game hour. */
    public static double minutesPerHour() {
        return ProductionConfig.get().dailyTickInterval / HOURS_PER_DAY / TICKS_PER_MINUTE;
    }

    /** Units the town's unlocked recipes use per in-game hour. */
    public double usePerHour(String resourceId) {
        return (town.getProduction().getConsumptionRate(resourceId)
                + town.getProduction().getNeedFallbackRate(resourceId)) * minutesPerHour();
    }

    /** Units the town's unlocked recipes make per in-game hour. */
    public double madePerHour(String resourceId) {
        return town.getProduction().getProductionRate(resourceId) * minutesPerHour();
    }

    /**
     * In-game hours the town needs to make up its shortfall of a resource (its gap to the buy target) at its net
     * refill rate: what it can make per hour within its labour minus what it uses. 0 at or above the buy target,
     * infinite when it can never refill.
     */
    public double refillHours(String resourceId) {
        double gap = buyTarget(resourceId) - town.getResourceCount(resourceId);
        if (gap <= 0) {
            return 0;
        }
        double net = town.getProduction().getRefillCapacity(resourceId) * minutesPerHour() - usePerHour(resourceId);
        return net <= 0 ? Double.POSITIVE_INFINITY : gap / net;
    }

    /**
     * How urgently the town needs a resource, 0 to 1: its refill hours over {@code economy.refillHours}. 0 at
     * the buy target, small when short but quick to refill, 1 when slow or unable to refill.
     */
    public double urgency(String resourceId) {
        double hours = refillHours(resourceId);
        return hours <= 0 ? 0 : Math.min(1.0, hours / EconomyConfig.get().refillHours);
    }

    /** Made minus used per in-game hour. */
    public double netPerHour(String resourceId) {
        return madePerHour(resourceId) - usePerHour(resourceId);
    }

    /**
     * Hours the stock would last at the current use. Infinite for a resource held but not used, 0 for one
     * neither held nor used.
     */
    public double reserveHours(String resourceId) {
        return hours(town.getResourceCount(resourceId), usePerHour(resourceId));
    }

    static double hours(double stock, double usePerHour) {
        if (usePerHour > 0) {
            return Math.max(0, stock) / usePerHour;
        }
        return stock > 0 ? Double.POSITIVE_INFINITY : 0;
    }

    /** Stock below which the town wants more. */
    public double buyTarget(String resourceId) {
        return targets(resourceId)[0];
    }

    /** Stock above which the town may sell. */
    public double sellTarget(String resourceId) {
        return targets(resourceId)[1];
    }

    /** {buy target, sell target} for a resource. */
    public double[] targets(String resourceId) {
        return targets(usePerHour(resourceId), town.getStorageCap(resourceId), EconomyConfig.get());
    }

    static double[] targets(double usePerHour, double cap, EconomyConfig config) {
        double low = Math.max(config.reserveFloorLow, usePerHour * config.reserveBuyHours);
        double high = Math.max(low, Math.max(config.reserveFloorHigh, usePerHour * config.reserveSellHours));
        if (cap > 0 && cap < Float.MAX_VALUE) {
            double ceiling = cap * config.reserveMaxCapPercent / 100.0;
            high = Math.min(high, ceiling);
            low = Math.min(low, high);
        }
        return new double[] {low, Math.max(low, high)};
    }
}
