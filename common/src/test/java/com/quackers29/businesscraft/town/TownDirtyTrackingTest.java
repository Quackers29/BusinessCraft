package com.quackers29.businesscraft.town;

import com.quackers29.businesscraft.data.TownSavedData;
import com.quackers29.businesscraft.testutil.McBootstrap;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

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
    void virtualTradingStock_flagsTheSave() {
        assertSaves(() -> town.getTrading().adjustStock("unlisted_virtual_stock", 5f));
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
    void workUnitCosts_areReadAndPaidFromWorkUnits() {
        town.getUpgrades().addFlatModifier("wu_cap", 100f);
        town.addWorkUnits(40);

        assertEquals(40f, town.getTrading().getStock("wu"));
        assertEquals(100f, town.getTrading().getStorageCap("wu"));
        town.getTrading().adjustStock("wu", -15);
        assertEquals(25, town.getWorkUnits());
    }
}
