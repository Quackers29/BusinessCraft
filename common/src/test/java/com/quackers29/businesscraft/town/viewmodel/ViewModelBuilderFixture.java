package com.quackers29.businesscraft.town.viewmodel;

import com.quackers29.businesscraft.config.GeneralConfig;
import com.quackers29.businesscraft.config.ProductionConfig;
import com.quackers29.businesscraft.config.ResearchConfig;
import com.quackers29.businesscraft.economy.GlobalMarket;
import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.testutil.ProductionTestEnv;
import com.quackers29.businesscraft.town.Town;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.UUID;

/** A fresh town over the bundled CSV registries and a reset market. */
abstract class ViewModelBuilderFixture {
    @TempDir
    Path configDir;

    ProductionTestEnv env;
    Town town;
    private int savedPopulation;

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @BeforeEach
    void installTown() {
        savedPopulation = GeneralConfig.get().defaultStartingPopulation;
        GeneralConfig.get().defaultStartingPopulation = 5;
        env = ProductionTestEnv.install(configDir);
        env.loadBundledRegistries();
        ProductionConfig.get().enabled = true; // both restored by env.close()
        ResearchConfig.get().enabled = true;
        GlobalMarket.get().reset();
        town = new Town(UUID.fromString("33333333-3333-3333-3333-333333333333"), new BlockPos(0, 64, 0), "Viewton");
    }

    @AfterEach
    void restore() {
        GlobalMarket.get().reset();
        env.close();
        GeneralConfig.get().defaultStartingPopulation = savedPopulation;
    }
}
