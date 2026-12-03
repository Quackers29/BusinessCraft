package com.quackers29.businesscraft.config;

/** Server-side rules for player requests. */
public final class NetworkConfig implements ConfigDomain {
    private static volatile NetworkConfig current = new NetworkConfig();

    /** The settings in force. */
    public static NetworkConfig get() {
        return current;
    }

    /** Publishes a new set of settings. */
    public static void use(NetworkConfig config) {
        current = config;
    }

    public double maxInteractionReach = 8.0;
    public int adminPermissionLevel = 2;

    @Override
    public void read(ConfigReader in) {
        maxInteractionReach = in.positiveDecimal("network.maxInteractionReach", maxInteractionReach);
        adminPermissionLevel = Math.max(0, Math.min(4, in.integer("network.adminPermissionLevel", adminPermissionLevel)));
    }

    @Override
    public void write(ConfigWriter out) {
        out.set("network.maxInteractionReach", maxInteractionReach,
                " Maximum interaction reach in blocks for C2S town/platform/block-entity packets");
        out.set("network.adminPermissionLevel", adminPermissionLevel,
                " Minimum permission level (0-4) required for admin/debug packets");
    }
}
