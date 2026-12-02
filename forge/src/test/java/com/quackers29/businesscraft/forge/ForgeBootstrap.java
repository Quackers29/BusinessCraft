package com.quackers29.businesscraft.forge;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

/** Vanilla registries for tests that need items. No mod loading, no running game. */
public final class ForgeBootstrap {
    private static boolean done;

    private ForgeBootstrap() {
    }

    public static synchronized void init() {
        if (!done) {
            SharedConstants.tryDetectVersion();
            Bootstrap.bootStrap();
            done = true;
        }
    }
}
