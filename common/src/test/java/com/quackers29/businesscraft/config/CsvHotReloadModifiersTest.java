package com.quackers29.businesscraft.config;

import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.testutil.ProductionTestEnv;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.TownManager;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** M2.4: a hot-reloaded CSV changes the modifiers of towns that are already loaded. */
class CsvHotReloadModifiersTest {
    private static final String HEADER =
            "node_id,category,display_name,repeat,prereq_nodes,benefit_description,research_minutes,required_items,effects\n";

    @TempDir
    Path dir;

    private ProductionTestEnv env;

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @BeforeEach
    void setUp() {
        env = ProductionTestEnv.install(dir);
        TownManager.clearInstances();
    }

    @AfterEach
    void tearDown() {
        TownManager.clearInstances();
        env.close();
        DomainConfigs.reset();
    }

    private void upgrades(String effects) throws IOException {
        env.writeCsv("upgrades.csv", HEADER + "homes,cat,Homes,,,d,1,," + effects + "\n");
    }

    @Test
    void editingUpgradesCsvRecalculatesLoadedTowns() throws Exception {
        upgrades("stat:pop_cap:5;stat:happiness:3");
        ConfigLoader.loadConfig();

        TownManager manager = TownManager.createHeadless();
        Town town = new Town(UUID.randomUUID(), new BlockPos(0, 64, 0), "Reloaded");
        manager.addExistingTown(town);
        town.getUpgrades().addFlatModifier("pop_cap", 10f);
        town.getUpgrades().unlockNode("homes");
        assertEquals(15f, town.getUpgrades().getModifier("pop_cap"));
        int revision = town.getRevision();

        // Exercise a single real filesystem edit. A synthetic second notification can cancel
        // the watcher task between scheduling and execution. Run the callback on this thread.
        var queue = new LinkedBlockingQueue<Runnable>();
        var previous = DomainConfigs.reloadExecutor();
        ConfigurationService service = new ConfigurationService();
        try {
            DomainConfigs.setReloadExecutor(queue::add);
            ConfigLoader.registerWithHotReload(service, dir);
            upgrades("stat:pop_cap:20");
            Runnable reload = queue.poll(20, TimeUnit.SECONDS);
            assertNotNull(reload, "upgrades.csv edit did not schedule a reload");
            assertEquals(15f, town.getUpgrades().getModifier("pop_cap"), "reload waits for the game thread");
            reload.run();
        } finally {
            service.shutdown();
            DomainConfigs.setReloadExecutor(previous);
        }

        assertEquals(30f, town.getUpgrades().getModifier("pop_cap"), "flat bonus kept, node effect replaced");
        assertEquals(0f, town.getUpgrades().getModifier("happiness"), "a removed effect is dropped");
        assertEquals(1, town.getUpgrades().getUpgradeLevel("homes"));
        assertTrue(town.getRevision() > revision, "views are told to resync");
    }

    @Test
    void aRemovedNodeStopsApplyingAndComesBackWithTheRow() throws IOException {
        upgrades("stat:pop_cap:5");
        ConfigLoader.loadConfig();
        TownManager manager = TownManager.createHeadless();
        Town town = new Town(UUID.randomUUID(), new BlockPos(0, 64, 0), "Reloaded");
        manager.addExistingTown(town);
        town.getUpgrades().unlockNode("homes");

        env.writeCsv("upgrades.csv", HEADER);
        assertEquals(1, ConfigLoader.loadConfig().townsRefreshed());
        assertEquals(0f, town.getUpgrades().getModifier("pop_cap"));

        upgrades("stat:pop_cap:7");
        ConfigLoader.loadConfig();
        assertEquals(7f, town.getUpgrades().getModifier("pop_cap"));
    }
}
