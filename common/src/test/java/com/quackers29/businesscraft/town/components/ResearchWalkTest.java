package com.quackers29.businesscraft.town.components;

import com.quackers29.businesscraft.config.ResearchConfig;
import com.quackers29.businesscraft.production.UpgradeRegistry;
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

class ResearchWalkTest {
    private ProductionTestEnv env;
    private ResearchConfig previous;

    @BeforeAll static void boot() { McBootstrap.init(); }

    @BeforeEach void academy(@TempDir Path dir) throws IOException {
        previous = ResearchConfig.get();
        ResearchConfig.use(new ResearchConfig());
        env = ProductionTestEnv.install(dir);
        env.loadBundledItems();
        env.writeCsv("upgrades.csv", "node_id,category,display_name,repeat,prereq_nodes,benefit_description,"
                + "research_minutes,required_items,effects\n"
                + "school,cat,School,,,Access,0.05,wood:2;pop:2,\n"
                + "storage,cat,Storage,max=3;cost=2;benefit=2,school,Capacity,0.05,wood:1;planks:2,stat:storage_cap_all:5\n");
        UpgradeRegistry.load();
    }

    @AfterEach void restore() {
        if (env != null) env.close();
        ResearchConfig.use(previous);
    }

    private WalkCampaign academy(Consumer<CompoundTag> fault) {
        return new WalkCampaign("research", record -> new ResearchWalk(record, fault));
    }

    @Test void campaign() throws IOException {
        academy(tag -> {}).run(List.of("locked.school.locked", "ready.school.studying", "studying.reload.studying",
                "studying.step.level0", "building1.step.level1", "building2.step.level2",
                "building3.reload.building3", "building3.step.level3", "level3.found.locked"));
    }

    @Test void prerequisitesAndMaxLevelAreEnforcedEvenWithSpareMaterials() {
        String finish = "step step step ";
        assertNull(academy(tag -> {}).replay("supply school storage move storage school move reload " + finish
                + "school storage " + finish + "storage supply storage " + finish.repeat(2)
                + "supply supply storage " + finish.repeat(4) + "reload supply storage school reload"));
    }

    @Test void losingThePaidProjectFailsImmediatelyOnReload() {
        var fault = academy(tag -> tag.getCompound("upgrades").remove("currentResearch"));
        var failure = fault.replay("supply storage move school step reload step");
        assertNotNull(failure);
        assertTrue(failure.repeatable());
        assertEquals("research.active", failure.rule());
        assertEquals(List.of("supply", "move", "school", "reload"), failure.reduced());
    }
}
