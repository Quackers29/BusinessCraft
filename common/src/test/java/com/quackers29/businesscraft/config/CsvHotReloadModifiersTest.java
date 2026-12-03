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
import java.nio.file.StandardWatchEventKinds;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.FutureTask;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** M2.4: a hot-reloaded CSV changes the modifiers of towns that are already loaded. */
class CsvHotReloadModifiersTest {
    private static final String HEADER =
            "node_id,category,display_name,repeat,prereq_nodes,benefit_description,research_minutes,required_items,effects\n";

    @TempDir
    Path dir;

    private ProductionTestEnv env;
    private final List<FutureTask<?>> scheduled = Collections.synchronizedList(new ArrayList<>());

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
    void editingUpgradesCsvRecalculatesLoadedTowns() throws IOException {
        upgrades("stat:pop_cap:5;stat:happiness:3");
        ConfigLoader.loadConfig();

        TownManager manager = TownManager.createHeadless();
        Town town = new Town(UUID.randomUUID(), new BlockPos(0, 64, 0), "Reloaded");
        manager.addExistingTown(town);
        town.getUpgrades().addFlatModifier("pop_cap", 10f);
        town.getUpgrades().unlockNode("homes");
        assertEquals(15f, town.getUpgrades().getModifier("pop_cap"));
        int revision = town.getRevision();

        ConfigurationService service = new ConfigurationService((task, delay) -> {
            FutureTask<?> future = new FutureTask<>(task, null);
            scheduled.add(future);
            return future;
        });
        try {
            ConfigLoader.registerWithHotReload(service, dir);
            upgrades("stat:pop_cap:20");
            service.fileChanged(env.businesscraftDir().resolve("upgrades.csv"), StandardWatchEventKinds.ENTRY_MODIFY);
            // The live WatchService can schedule another debounce task if loadConfig writes a
            // file (for example installing a missing CSV). Drain by index so that addition
            // does not throw ConcurrentModificationException.
            for (int i = 0; i < scheduled.size() && i < 16; i++) {
                scheduled.get(i).run();
            }
        } finally {
            service.shutdown();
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
