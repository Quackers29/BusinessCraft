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

    @Override
    public void read(ConfigReader in) {
        enabled = in.bool("research.enabled", enabled);
        minSpeedModifier = in.positiveDecimal("research.minSpeedModifier", minSpeedModifier);
    }

    @Override
    public void write(ConfigWriter out) {
        out.set("research.enabled", enabled,
                " Let towns research upgrades from upgrades.csv automatically (research is chosen by the town AI, not by players)");
        out.set("research.minSpeedModifier", minSpeedModifier,
                " Slowest research speed multiplier a town can be pushed down to.");
    }
}
