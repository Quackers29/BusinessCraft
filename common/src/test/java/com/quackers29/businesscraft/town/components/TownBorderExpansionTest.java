package com.quackers29.businesscraft.town.components;

import com.quackers29.businesscraft.config.GeneralConfig;
import com.quackers29.businesscraft.production.UpgradeRegistry;
import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.testutil.ProductionTestEnv;
import com.quackers29.businesscraft.town.Town;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** Regression: border upgrades grew towns straight into their neighbours. */
class TownBorderExpansionTest {

    @TempDir
    Path dir;

    private final int savedRadius = GeneralConfig.get().defaultBorderRadius;
    private ProductionTestEnv env;
    private Town town;

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @BeforeEach
    void setUp() throws Exception {
        env = ProductionTestEnv.install(dir);
        GeneralConfig.get().defaultBorderRadius = 50;
        env.writeCsv("upgrades.csv",
                "node_id,category,display_name,repeat,prereq_nodes,benefit_description,research_minutes,required_items,effects\n"
                        + "grow,general,Grow,max=infinite,,d,0,,stat:border:5;stat:pop_cap:3\n"
                        + "chain,general,Chain,max=infinite,,d,0,,grant:grow\n");
        UpgradeRegistry.load();
        town = new Town(UUID.randomUUID(), new BlockPos(0, 64, 0), "Home");
    }

    @AfterEach
    void tearDown() {
        GeneralConfig.get().defaultBorderRadius = savedRadius;
        env.close();
    }

    /** Neighbour of radius 50, this many blocks east: Home may reach distance - 50. */
    private void neighbourAt(int distance) {
        Town other = new Town(UUID.randomUUID(), new BlockPos(distance, 64, 0), "Neighbour");
        town.getUpgrades().setNeighbourTowns(() -> List.of(town, other));
    }

    @Test
    void completedUpgradeGrowsTheBorderWhenThereIsRoom() {
        neighbourAt(105);
        town.getUpgrades().unlockNode("grow");
        assertEquals(55, town.getBoundaryRadius());
    }

    @Test
    void completedUpgradeCannotGrowIntoANeighbour_butKeepsItsOtherEffects() {
        neighbourAt(104);
        town.getUpgrades().unlockNode("grow");
        assertEquals(50, town.getBoundaryRadius());
        assertEquals(1, town.getUpgrades().getUpgradeLevel("grow"));
        assertEquals(3f, town.getUpgrades().getModifier("pop_cap"), 1e-6f);
    }

    @Test
    void laterLevelsOnlyAddWhatStillFits() {
        neighbourAt(105);
        town.getUpgrades().unlockNode("grow");
        town.getUpgrades().unlockNode("grow");
        assertEquals(55, town.getBoundaryRadius());
    }

    @Test
    void chainedUnlocksAreCheckedToo() {
        neighbourAt(100);
        town.getUpgrades().unlockNode("chain");
        assertEquals(50, town.getBoundaryRadius());
    }

    @Test
    void borderRecipeOutputIsRefusedAtANeighbour() {
        neighbourAt(101);
        town.getUpgrades().accumulateFlatModifier("border", 1f);
        town.getUpgrades().accumulateFlatModifier("border", 1f);
        assertEquals(51, town.getBoundaryRadius());
        assertFalse(town.getUpgrades().canGrowBorderBy(1f));
    }
}
