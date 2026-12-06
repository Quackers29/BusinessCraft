package com.quackers29.businesscraft.town.components;

import com.quackers29.businesscraft.data.codec.TownCodec;
import com.quackers29.businesscraft.production.ProductionRegistry;
import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.testutil.ProductionTestEnv;
import com.quackers29.businesscraft.town.Town;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** V1 follow-up Phase 3: fractional recipe amounts were truncated to nothing. */
class ProductionFractionTest {

    @TempDir
    Path tempDir;

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @Test
    void carryAccumulatesRemainders() {
        FractionalCarry carry = new FractionalCarry();
        long total = 0;
        for (int i = 0; i < 10; i++) {
            total += carry.take("k", 0.1f);
        }
        assertEquals(1, total);
        assertEquals(0, carry.take("k", 0.5f));
        FractionalCarry reloaded = new FractionalCarry();
        reloaded.restore(carry.snapshot());
        assertEquals(1, reloaded.take("k", 0.5f));
    }

    @Test
    void fractionalOutputsAndInputsAddUpAcrossCyclesAndReload() throws Exception {
        try (ProductionTestEnv env = ProductionTestEnv.install(tempDir)) {
            env.loadBundledItems();
            // 6 steps per cycle
            env.writeCsv("productions.csv", "prod_id,display_name,base_cycle_time_minutes,inputs,conditions,outputs,group,max_batches\n"
                    + "mill,Mill,0.0917,wood:0.5,,planks:1.5\n");
            ProductionRegistry.load();
            Town town = new Town(UUID.randomUUID(), new BlockPos(0, 64, 0), "Mill");
            town.getUpgrades().addFlatModifier("storage_cap_all", 1000f);
            town.getUpgrades().addFlatModifier("mill", 1f);
            town.addResource("wood", 10);

            for (int i = 0; i < 6 * CoarseStep.TICKS; i++) {
                town.getProduction().tick();
            }
            assertEquals(1, town.getResourceCount("planks"));
            assertEquals(10, town.getResourceCount("wood"));

            CompoundTag saved = new CompoundTag();
            TownCodec.writeProduction(town.getProduction(), saved);
            TownCodec.readProduction(town.getProduction(), saved);
            for (int i = 0; i < 6 * CoarseStep.TICKS; i++) {
                town.getProduction().tick();
            }
            assertEquals(3, town.getResourceCount("planks"));
            assertEquals(9, town.getResourceCount("wood"));
        }
    }
}
