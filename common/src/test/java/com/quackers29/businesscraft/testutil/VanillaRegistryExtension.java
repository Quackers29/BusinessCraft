package com.quackers29.businesscraft.testutil;

import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.api.RegistryHelper;
import org.junit.jupiter.api.extension.AfterEachCallback;
import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

/** Backs {@link PlatformAccess#registry} with the vanilla item registry for each test. */
public final class VanillaRegistryExtension implements BeforeEachCallback, AfterEachCallback {
    private RegistryHelper saved;

    @Override
    public void beforeEach(ExtensionContext context) {
        McBootstrap.init();
        saved = PlatformAccess.registry;
        PlatformAccess.registry = new ProductionTestEnv.VanillaItemRegistry();
    }

    @Override
    public void afterEach(ExtensionContext context) {
        PlatformAccess.registry = saved;
    }
}
