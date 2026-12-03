package com.quackers29.businesscraft.config;

/** Limits on the platforms of a town. */
public final class PlatformConfig implements ConfigDomain {
    private static volatile PlatformConfig current = new PlatformConfig();

    /** The settings in force. */
    public static PlatformConfig get() {
        return current;
    }

    /** Publishes a new set of settings. */
    public static void use(PlatformConfig config) {
        current = config;
    }

    /** Highest search radius one platform may use, in blocks. */
    public int maxSearchRadius = 100;
    public int maxPerTown = 10;
    public int minSeparation = 5;

    @Override
    public void read(ConfigReader in) {
        maxSearchRadius = Math.max(1, in.integer("platforms.maxSearchRadius", maxSearchRadius));
        maxPerTown = in.positiveInt("platforms.maxPerTown", maxPerTown);
        minSeparation = in.positiveInt("platforms.minSeparation", minSeparation);
    }

    @Override
    public void write(ConfigWriter out) {
        out.set("platforms.maxSearchRadius", maxSearchRadius,
                " Highest search radius a platform may use, in blocks. Each platform still starts at 10 with spread 0. Spread cannot exceed that platform's own search radius.");
        out.set("platforms.maxPerTown", maxPerTown,
                " Most platforms one town may have.");
        out.set("platforms.minSeparation", minSeparation,
                " Closest two Platform Interfaces of one town may be, in blocks (3D).");
    }
}
