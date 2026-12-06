package com.quackers29.businesscraft.town;

import com.quackers29.businesscraft.data.TownSavedData;
import com.quackers29.businesscraft.production.ProductionRegistry;
import com.quackers29.businesscraft.production.RepeatSpec;
import com.quackers29.businesscraft.production.UpgradeNode;
import com.quackers29.businesscraft.production.UpgradeRegistry;
import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.testutil.ProductionTestEnv;
import com.quackers29.businesscraft.testutil.RegistryFields;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** V1 follow-up Phase 3: town mutations that never reached the save. */
class TownDirtyTrackingTest {

    private Town town;
    private TownSavedData data;

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @BeforeEach
    void setUp() {
        TownManager.clearInstances();
        data = TownSavedData.create();
        TownManager manager = new TownManager(data);
        TownManager.installForTest(manager);
        town = new Town(UUID.randomUUID(), new BlockPos(0, 64, 0), "Dirty");
        manager.addExistingTown(town);
        data.setDirty(false);
    }

    @AfterEach
    void tearDown() {
        TownManager.clearInstances();
    }

    private void assertSaves(Runnable mutation) {
        int revision = town.getRevision();
        data.setDirty(false);
        mutation.run();
        assertTrue(data.isDirty());
        assertTrue(town.getRevision() > revision);
    }

    @Test
    void townMutators_flagTheSave() {
        assertSaves(() -> town.setHappiness(12f));
        assertSaves(() -> town.adjustHappiness(3f));
        assertSaves(() -> town.setName("Renamed"));
        assertSaves(() -> town.setPopulation((int) town.getPopulation() + 1));
        assertSaves(() -> town.setTouristSpawningEnabled(!town.isTouristSpawningEnabled()));
        assertSaves(() -> town.addVisitor(UUID.randomUUID()));
    }

    @Test
    void unchangedValues_doNotBumpTheRevision() {
        town.setHappiness(20f);
        int revision = town.getRevision();

        town.setHappiness(20f);
        town.setName(town.getName());
        town.setPopulation((int) town.getPopulation());
        town.setTouristSpawningEnabled(town.isTouristSpawningEnabled());

        assertEquals(revision, town.getRevision());
    }

    @Test
    void idleResearchClock_isSavedWithoutForcingAClientSync() {
        int revision = town.getRevision();
        data.setDirty(false);

        town.markSaveNeeded();

        assertTrue(data.isDirty());
        assertEquals(revision, town.getRevision());
    }

    @Test
    void idleTown_ticksWithoutDirtyingTheSaveOnceSettled(@TempDir Path dir) {
        try (ProductionTestEnv env = ProductionTestEnv.install(dir)) {
            RegistryFields.set(UpgradeRegistry.class, "NODES", Map.of());
            RegistryFields.set(ProductionRegistry.class, "RECIPES", Map.of());
            for (int i = 0; i < 40; i++) {
                town.tick();
            }
            int revision = town.getRevision();
            data.setDirty(false);

            for (int i = 0; i < 500; i++) {
                town.tick();
            }

            assertFalse(data.isDirty());
            assertEquals(revision, town.getRevision());
        }
    }

    @Test
    void workUnitCosts_areReadAndPaidFromWorkUnits() {
        town.getUpgrades().addFlatModifier("wu_cap", 100f);
        town.addWorkUnits(40);

        assertEquals(40f, town.getStock("wu"));
        assertEquals(100f, town.getStorageCap("wu"));
        town.getStockService().payCost("wu", 15);
        assertEquals(25, town.getWorkUnits());
    }

    @Test
    void directDirtyCallback_worksWithoutTownManagerRegistry() {
        TownManager.clearInstances();

        assertSaves(() -> town.markDirty());
        data.setDirty(false);
        town.markSaveNeeded();
        assertTrue(data.isDirty());

        assertSame(town, data.removeTown(town.getId()));
        data.setDirty(false);
        town.markDirty();
        town.markSaveNeeded();
        assertFalse(data.isDirty());
    }

    @Test
    void replacedAndClearedTowns_stopDirtyingTheSave() {
        Town replacement = new Town(town.getId(), town.getPosition(), "Replacement");
        data.putTown(replacement);
        data.setDirty(false);
        town.markDirty();
        assertFalse(data.isDirty());

        assertEquals(1, data.clearTowns());
        replacement.markDirty();
        assertFalse(data.isDirty());
    }

    @Test
    void loadedTowns_wireDirtyCallbackOnNbtLoad() {
        TownSavedData reloaded = TownSavedData.load(data.save(new CompoundTag()));
        Town loaded = reloaded.getTowns().get(town.getId());
        reloaded.setDirty(false);
        data.setDirty(false);

        loaded.setName("Reloaded");

        assertTrue(reloaded.isDirty());
        assertFalse(data.isDirty());
    }

    @Test
    void idleUpgradeTick_doesNotDirtySavedData(@TempDir Path dir) {
        try (ProductionTestEnv env = ProductionTestEnv.install(dir)) {
            RegistryFields.set(UpgradeRegistry.class, "NODES", Map.of());
            int revision = town.getRevision();
            data.setDirty(false);

            for (int i = 0; i < 500; i++) {
                town.getUpgrades().tick();
            }

            assertFalse(data.isDirty());
            assertEquals(revision, town.getRevision());
        }
    }

    @Test
    void activeResearchTick_dirtiesOnlyOnTransitionsAndCoarseInterval(@TempDir Path dir) {
        try (ProductionTestEnv env = ProductionTestEnv.install(dir)) {
            UpgradeNode node = new UpgradeNode("test_node", "test", "Test Node", RepeatSpec.ONCE, List.of(), "", List.of());
            node.setRequirements(1.0f, List.of()); // 1200 ticks
            RegistryFields.set(UpgradeRegistry.class, "NODES", Map.of("test_node", node));
            data.setDirty(false);

            town.getUpgrades().startResearch("test_node");
            assertTrue(data.isDirty());

            int revision = town.getRevision();
            for (int interval = 0; interval < 2; interval++) {
                data.setDirty(false);
                for (int i = 0; i < 99; i++) {
                    town.getUpgrades().tick();
                }
                assertFalse(data.isDirty());
                town.getUpgrades().tick();
                assertTrue(data.isDirty());
                assertEquals(revision, town.getRevision());
            }

            data.setDirty(false);
            for (int i = 0; i < 1100 && town.getUpgrades().getCurrentResearchNode() != null; i++) {
                town.getUpgrades().tick();
            }
            assertNull(town.getUpgrades().getCurrentResearchNode());
            assertTrue(data.isDirty());
            assertTrue(town.getRevision() > revision);
        }
    }

    @Test
    void advancingRecipe_flagsTheSaveAtACoarseInterval(@TempDir Path dir) throws IOException {
        try (ProductionTestEnv env = ProductionTestEnv.install(dir)) {
            env.writeCsv("productions.csv",
                    "prod_id,display_name,base_cycle_time_minutes,inputs,conditions,outputs,group,max_batches\nslow,Slow,5,,,\n");
            ProductionRegistry.load();
            assertNotNull(ProductionRegistry.get("slow"));
            town.getUpgrades().addFlatModifier("slow", 1f);
            int revision = town.getRevision();

            for (int interval = 0; interval < 2; interval++) {
                data.setDirty(false);
                for (int i = 0; i < 99; i++) {
                    town.getProduction().tick();
                    town.getProduction().markProgressForSave();
                }
                assertFalse(data.isDirty());
                town.getProduction().tick();
                town.getProduction().markProgressForSave();
                assertTrue(data.isDirty());
            }
            assertEquals(revision, town.getRevision());
        }
    }
}
