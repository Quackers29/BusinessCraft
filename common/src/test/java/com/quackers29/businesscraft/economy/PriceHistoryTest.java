package com.quackers29.businesscraft.economy;

import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.testutil.ProductionTestEnv;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PriceHistoryTest {
    @TempDir
    Path configDir;

    private ProductionTestEnv env;
    private final GlobalMarket market = GlobalMarket.get();

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @BeforeEach
    void setUp() {
        env = ProductionTestEnv.install(configDir);
        env.loadBundledRegistries();
        market.reset();
    }

    @AfterEach
    void tearDown() {
        market.reset();
        env.close();
    }

    @Test
    void onlyListedResourcesAreOnTheMarket() {
        assertTrue(market.isListed("wood"));
        assertFalse(market.isListed("minecraft:stick"));
        market.setPrice("minecraft:stick", 1f);
        assertFalse(market.isListed("minecraft:stick"), "a stored price does not list an item");
    }
}
