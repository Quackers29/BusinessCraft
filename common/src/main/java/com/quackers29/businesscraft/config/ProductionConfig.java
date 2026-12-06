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

    public boolean enabled = true;
    /** Global pace dial: every recipe in productions.csv runs this many times as fast. */
    public double speedMultiplier = 1.0;
    /** Towns with this population or less use no food and cannot starve. 0 lets a town starve empty. */
    public int minPopForUpkeep = 5;
    /** Villagers lost for each food cycle a town cannot pay. */
    public int starvationPopulationLoss = 1;
    public int dailyTickInterval = 24000;
    /** Happiness a town gets from food once its food reserve reaches the buy target. */
    public double foodHappiness = 50.0;
    /** Batchable recipes share the town's labour by value per work unit; off runs one batch each, in file order. */
    public boolean labourAllocation = true;
    /** Percent of the work unit cap batchable recipes leave for upkeep, taxes and research. */
    public int labourReservePercent = 25;
    /** Happiness lost while taxes are collected. */
    public double taxHappinessPenalty = 3.0;
    /** Whether materials stalled recipes lack, and the town cannot make fast enough, join its wanted resources. */
    public boolean wantStalledInputs = true;
    /** Writes the production event CSV. Off unless the toml key or a run override turns it on. */
    public boolean eventLog = false;
    /** Empty uses {@code <server run dir>/businesscraft-debug}. */
    public String eventLogDir = "";

    @Override
    public void read(ConfigReader in) {
        enabled = in.bool("production.enabled", enabled);
        speedMultiplier = in.positiveDecimal("production.speedMultiplier", speedMultiplier);
        minPopForUpkeep = in.nonNegativeInt("production.minPopForUpkeep", minPopForUpkeep);
        starvationPopulationLoss = in.nonNegativeInt("production.starvationPopulationLoss", starvationPopulationLoss);
        dailyTickInterval = in.positiveInt("production.dailyTickInterval", dailyTickInterval);
        foodHappiness = in.positiveDecimal("production.foodHappiness", foodHappiness);
        labourAllocation = in.bool("production.labourAllocation", labourAllocation);
        labourReservePercent = Math.min(100, in.nonNegativeInt("production.labourReservePercent",
                labourReservePercent));
        taxHappinessPenalty = in.nonNegativeDecimal("production.taxHappinessPenalty", taxHappinessPenalty);
        wantStalledInputs = in.bool("production.wantStalledInputs", wantStalledInputs);
        eventLog = in.bool("debug.productionEventLog", eventLog);
        eventLogDir = in.string("debug.productionEventLogDir", eventLogDir);
    }

    @Override
    public void write(ConfigWriter out) {
        out.set("production.enabled", enabled,
                " Run the production recipes in productions.csv for every town");
        out.set("production.speedMultiplier", speedMultiplier,
                " Global production pace. 2.0 runs every recipe in productions.csv twice as fast (food use and tourist generation included), 0.5 half as fast");
        out.set("production.minPopForUpkeep", minPopForUpkeep,
                " Towns with this population or less use no food and cannot starve. 0 lets starvation empty a town");
        out.set("production.starvationPopulationLoss", starvationPopulationLoss,
                " Villagers a town loses each time it cannot pay a food cycle. Starvation stops at minPopForUpkeep. 0 turns deaths off");
        out.set("production.dailyTickInterval", dailyTickInterval,
                " Ticks that count as one day. Sets how long the research AI waits for resources before settling for a cheaper upgrade");
        out.set("production.foodHappiness", foodHappiness,
                " Happiness a town gets from food once its food reserve reaches the buy target (economy.reserveBuyHours); less food gives proportionally less");
        out.set("production.labourAllocation", labourAllocation,
                " Recipes with max_batches above 1 share the town's work units: each step they are ranked by value per work unit at the town's own prices and get batches in that order. A recipe whose outputs are all above the sell target gets none unless the town is selling them. false runs one batch of every recipe, in file order");
        out.set("production.labourReservePercent", labourReservePercent,
                " Percent of the work unit cap that batchable recipes leave unspent, for upkeep, taxes and research (0 to 100)");
        out.set("production.taxHappinessPenalty", taxHappinessPenalty,
                " Happiness a town loses while it collects taxes");
        out.set("production.wantStalledInputs", wantStalledInputs,
                " A material a stalled recipe lacks, and the town cannot make faster than it uses it, joins the town's wanted resources: it bids for it at once, up to its market budget");
        out.set("debug.productionEventLog", eventLog,
                " Write a CSV of production, research, and contract stage changes");
        out.set("debug.productionEventLogDir", eventLogDir,
                " Directory for the event CSV. Empty uses <run dir>/businesscraft-debug");
    }
}
