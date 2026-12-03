package com.quackers29.businesscraft.town.components;

import com.quackers29.businesscraft.production.UpgradeRegistry;
import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.testutil.ProductionTestEnv;
import com.quackers29.businesscraft.town.Town;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class TownUpgradeCycleTest {
    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @Test
    void cyclicChainedUpgradesRaiseEachNodeOnce(@TempDir Path dir) throws IOException {
        try (ProductionTestEnv env = ProductionTestEnv.install(dir)) {
            env.writeCsv("upgrades.csv",
                    "node_id,category,display_name,repeat,prereq_nodes,benefit_description,research_minutes,"
                            + "required_items,effects\n"
                            + "loop_a,test,A,,,a,1,,grant:loop_b\n"
                            + "loop_b,test,B,,,b,1,,grant:loop_c\n"
                            + "loop_c,test,C,,,c,1,,grant:loop_a\n");
            UpgradeRegistry.load();
            assertNotNull(UpgradeRegistry.get("loop_c"));
            Town town = new Town(UUID.randomUUID(), new BlockPos(0, 64, 0), "Loop");

            town.getUpgrades().unlockNode("loop_a");

            assertEquals(1, town.getUpgrades().getUpgradeLevel("loop_a"));
            assertEquals(1, town.getUpgrades().getUpgradeLevel("loop_b"));
            assertEquals(1, town.getUpgrades().getUpgradeLevel("loop_c"));
        }
    }
}
