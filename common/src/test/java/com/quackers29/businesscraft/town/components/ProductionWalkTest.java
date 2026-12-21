package com.quackers29.businesscraft.town.components;

import com.quackers29.businesscraft.config.ProductionConfig;
import com.quackers29.businesscraft.production.ProductionRegistry;
import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.testutil.ProductionTestEnv;
import com.quackers29.businesscraft.testutil.WalkCampaign;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

class ProductionWalkTest {
    private ProductionTestEnv env;

    @BeforeAll static void boot() { McBootstrap.init(); }

    @BeforeEach void mill(@TempDir Path dir) throws IOException {
        env = ProductionTestEnv.install(dir);
        env.loadBundledItems();
        ProductionConfig.get().enabled = true;
        ProductionConfig.get().labourAllocation = false;
        ProductionConfig.get().speedMultiplier = 1.0;
        env.writeCsv("productions.csv",
                "prod_id,display_name,base_cycle_time_minutes,inputs,conditions,outputs,group,max_batches\n"
                + "walk_mill,Mill,0.05,wood:0.5,,planks:1.5\n");
        ProductionRegistry.load();
    }

    @AfterEach void restore() {
        if (env != null) env.close();
    }

    private WalkCampaign millWalk(Consumer<CompoundTag> beforeRead) {
        return new WalkCampaign("production", counts -> new ProductionWalk(counts, beforeRead));
    }

    @Test void campaign() throws IOException {
        millWalk(tag -> {}).run(List.of("partial.step.carry", "partial.step.ready", "short.step.empty",
                "blocked.step.blocked", "blocked.drain.partial", "partial.reload.partial", "carry.reload.carry"));
    }

    @Test void savesBetweenStallAndResumeLeaveBothLedgersIntact() {
        assertNull(millWalk(tag -> {}).replay("supply step fill step reload drain step step reload "
                + "step withdraw step reload supply step step step reload"));
    }

    @Test void forgettingHalfAUnitIsCaughtOnTheReload() {
        var fault = millWalk(tag -> tag.getCompound("production").remove("recipeCarry"));
        var failure = fault.replay("withdraw drain supply step step step reload step");
        assertNotNull(failure);
        assertTrue(failure.repeatable());
        assertEquals("mill.inputCarry", failure.rule());
        assertEquals(List.of("supply", "step", "step", "step", "reload"), failure.reduced());
    }

    @Test void resettingWorkInProgressIsADistinctFailure() {
        var fault = millWalk(tag -> tag.getCompound("production").remove("recipeProgress"));
        var failure = fault.replay("supply step fill step reload");
        assertNotNull(failure);
        assertTrue(failure.repeatable());
        assertEquals("mill.progress", failure.rule());
        assertEquals("reload", failure.action());
    }
}
