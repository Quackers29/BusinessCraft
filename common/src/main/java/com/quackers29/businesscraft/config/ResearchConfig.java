package com.quackers29.businesscraft.config;

/** Automatic town upgrades. */
public final class ResearchConfig implements ConfigDomain {
    private static volatile ResearchConfig current = new ResearchConfig();

    /** The settings in force. */
    public static ResearchConfig get() {
        return current;
    }

    /** Publishes a new set of settings. */
    public static void use(ResearchConfig config) {
        current = config;
    }

    public boolean enabled = false;
    public double minSpeedModifier = 0.1;
    /** Global pace dial, applied on top of each town's research speed. */
    public double speedMultiplier = 1.0;

    @Override
    public void read(ConfigReader in) {
        enabled = in.bool("research.enabled", enabled);
        minSpeedModifier = in.positiveDecimal("research.minSpeedModifier", minSpeedModifier);
        speedMultiplier = in.positiveDecimal("research.speedMultiplier", speedMultiplier);
    }

    @Override
    public void write(ConfigWriter out) {
        out.set("research.enabled", enabled,
                " Let towns research upgrades from upgrades.csv automatically (research is chosen by the town AI, not by players)");
        out.set("research.minSpeedModifier", minSpeedModifier,
                " Slowest research speed multiplier a town can be pushed down to.");
        out.set("research.speedMultiplier", speedMultiplier,
                " Global research pace. 2.0 researches twice as fast, 0.5 half as fast. Applied after minSpeedModifier");
    }
}
