package com.quackers29.businesscraft.config;

/** Town production, stock thresholds and the production event log. */
public final class ProductionConfig implements ConfigDomain {
    private static volatile ProductionConfig current = new ProductionConfig();

    /** The settings in force. */
    public static ProductionConfig get() {
        return current;
    }

    /** Publishes a new set of settings. */
    public static void use(ProductionConfig config) {
        current = config;
    }

    public boolean enabled = false;
    public int dailyTickInterval = 24000;
    public int minStockPercent = 60;
    public int excessStockPercent = 80;
    public double baseHappinessAtMinStock = 50.0;
    /** Writes the production event CSV. Off unless the toml key or a run override turns it on. */
    public boolean eventLog = false;
    /** Empty uses {@code <server run dir>/businesscraft-debug}. */
    public String eventLogDir = "";

    @Override
    public void read(ConfigReader in) {
        enabled = in.bool("production.enabled", enabled);
        dailyTickInterval = in.positiveInt("production.dailyTickInterval", dailyTickInterval);
        minStockPercent = in.integer("production.minStockPercent", minStockPercent);
        excessStockPercent = in.integer("production.excessStockPercent", excessStockPercent);
        baseHappinessAtMinStock = in.positiveDecimal("production.baseHappinessAtMinStock", baseHappinessAtMinStock);
        eventLog = in.bool("debug.productionEventLog", eventLog);
        eventLogDir = in.string("debug.productionEventLogDir", eventLogDir);
    }

    @Override
    public void write(ConfigWriter out) {
        out.set("production.enabled", enabled,
                " Run the production recipes in productions.csv for every town");
        out.set("production.dailyTickInterval", dailyTickInterval,
                " Ticks that count as one day. Sets how long the research AI waits for resources before settling for a cheaper upgrade, and the per-hour rates shown in the Resources tab");
        out.set("production.minStockPercent", minStockPercent,
                " Stock level (percent of storage cap) a town tries to keep. Food at this level gives full base happiness, the min recipe condition tests against it, and contracts treat stock below it as a need");
        out.set("production.excessStockPercent", excessStockPercent,
                " Stock level (percent of storage cap) above which stock counts as excess. Used by the excess recipe condition and when contracts decide what a town can sell");
        out.set("production.baseHappinessAtMinStock", baseHappinessAtMinStock,
                " Base happiness a town gets from food once stock reaches minStockPercent.");
        out.set("debug.productionEventLog", eventLog,
                " Write a CSV of production, research, and contract stage changes");
        out.set("debug.productionEventLogDir", eventLogDir,
                " Directory for the event CSV. Empty uses <run dir>/businesscraft-debug");
    }
}
