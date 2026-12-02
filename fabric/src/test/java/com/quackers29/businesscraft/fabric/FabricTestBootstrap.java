package com.quackers29.businesscraft.fabric;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

/** Vanilla registries for tests that need items. No mod loading, no running game. */
public final class FabricTestBootstrap {
    private static boolean done;

    private FabricTestBootstrap() {
    }

    public static synchronized void init() {
        if (!done) {
            SharedConstants.tryDetectVersion();
            Bootstrap.bootStrap();
            done = true;
        }
    }
}
