package com.quackers29.businesscraft.town.components;

import com.quackers29.businesscraft.client.showcase.testbed.ShowcaseTestbedCheckRegistry;
import com.quackers29.businesscraft.config.ContractConfig;
import com.quackers29.businesscraft.config.ProductionConfig;
import com.quackers29.businesscraft.config.ResearchConfig;
import com.quackers29.businesscraft.config.TouristConfig;
import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.testutil.ProductionTestEnv;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.TownManager;
import com.quackers29.businesscraft.world.BiomeRegistry;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tourism with production off, on the bundled CSVs and their slow timings: an Oasis Settlement
 * starts with population 5 and still produces tourists.
 */
class OasisTourismOnlyTest {
    /** The bundled tourism recipe takes 3 minutes. */
    private static final int TOURISM_CYCLE_TICKS = 3 * 1200;

    @TempDir
    Path tempDir;

    private ProductionTestEnv env;
    private boolean contracts;
    private boolean tourists;

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @BeforeEach
    void setUp() {
        env = ProductionTestEnv.install(tempDir);
        env.loadBundledRegistries();
        contracts = ContractConfig.get().enabled;
        tourists = TouristConfig.get().enabled;
        ContractConfig.get().enabled = false;
        TouristConfig.get().enabled = true;
        ProductionConfig.get().enabled = false;
        ProductionConfig.get().speedMultiplier = 1.0;
        ResearchConfig.get().speedMultiplier = 1.0;
    }

    @AfterEach
    void tearDown() {
        ContractConfig.get().enabled = contracts;
        TouristConfig.get().enabled = tourists;
        env.close();
    }

    private static Town oasis() {
        BiomeRegistry.BiomeKit kit = BiomeRegistry.findExactKit("minecraft:desert", "Oasis Settlement");
        assertNotNull(kit, "bundled biomes.csv has the Oasis Settlement kit");
        Town town = new Town(UUID.nameUUIDFromBytes(new byte[] { 26 }), new BlockPos(0, 64, 0), "Oasis");
        TownManager.applyStartingKit(town, kit);
        return town;
    }

    private static void run(Town town, int ticks) {
        for (int i = 0; i < ticks; i++) {
            town.tick();
        }
    }

    /** With research on the kit's {@code tourism_basic} node applies too, doubling the yield. */
    @ParameterizedTest
    @CsvSource({ "true, 2", "false, 1" })
    void productionOff_oasisStartsAtFiveAndGeneratesTourists(boolean research, int perCycle) {
        ResearchConfig.get().enabled = research;
        Town town = oasis();

        assertEquals(5, (int) town.getPopulation());
        assertTrue(town.canSpawnTourists());
        assertTrue(town.getMaxTourists() > 0);
        assertEquals(0, town.getPendingTouristSpawns());

        run(town, TOURISM_CYCLE_TICKS + 20);

        assertEquals(perCycle, town.getPendingTouristSpawns());
        assertEquals(0, town.getResourceCount("food"), "production off grants no stock");
        assertEquals(0, town.getResourceCount("wood"));
        assertEquals(5, (int) town.getPopulation(), "no upkeep or growth without production");
    }

    @Test
    void productionOff_touristsStopAtTheCap() {
        ResearchConfig.get().enabled = false;
        Town town = oasis();
        long cap = town.getMaxTourists();

        run(town, (int) (cap + 3) * TOURISM_CYCLE_TICKS);

        assertEquals(cap, town.getPendingTouristSpawns());
    }

    @Test
    void oasisCheck_isInTheDefaultTestbedSet() {
        assertTrue(ShowcaseTestbedCheckRegistry.resolve("all").stream()
                .anyMatch(check -> check.name().equals("tourism-oasis")));
    }
}
