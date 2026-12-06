package com.quackers29.businesscraft.town.components;

import com.quackers29.businesscraft.config.ConfigReader;
import com.quackers29.businesscraft.config.ProductionConfig;
import com.quackers29.businesscraft.config.ResearchConfig;
import com.quackers29.businesscraft.production.ProductionRegistry;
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
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** M2.9: global pace dials, the starvation penalty, and the minimum population that owes food (E4). */
class PaceDialsAndUpkeepTest {

    private static final String HEADER = "prod_id,display_name,base_cycle_time_minutes,inputs,conditions,outputs,group,max_batches\n";
    /** 6 steps. */
    private static final String SIX = "0.1";

    @TempDir
    Path tempDir;

    private ProductionTestEnv env;
    private Town town;
    private TownProductionComponent comp;

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @BeforeEach
    void setUp() {
        env = ProductionTestEnv.install(tempDir);
        env.loadBundledItems();
        ProductionConfig.get().speedMultiplier = 1.0;
        ProductionConfig.get().minPopForUpkeep = 5;
        ProductionConfig.get().starvationPopulationLoss = 1;
        ResearchConfig.get().speedMultiplier = 1.0;
        town = new Town(UUID.fromString("55555555-5555-5555-5555-555555555555"), new BlockPos(0, 64, 0), "PaceTown");
        comp = town.getProduction();
        town.getUpgrades().addFlatModifier("storage_cap_all", 1000f);
    }

    @AfterEach
    void tearDown() {
        env.close();
    }

    private void recipe(String row) throws Exception {
        env.writeCsv("productions.csv", HEADER + row + "\n");
        ProductionRegistry.load();
        town.getUpgrades().addFlatModifier(row.substring(0, row.indexOf(',')), 1f);
    }

    private void upkeep() throws Exception {
        recipe(TownProductionComponent.UPKEEP_RECIPE_ID + ",Food Consumption," + SIX + ",food:1*pop,,");
    }

    private void tick(int steps) {
        for (int i = 0; i < steps * CoarseStep.TICKS; i++) {
            comp.tick();
        }
    }

    @Test
    void productionPaceDialShortensCycles() throws Exception {
        recipe("farm,Farm," + SIX + ",,,food:4");
        ProductionConfig.get().speedMultiplier = 2.0;

        tick(3);

        assertEquals(4, town.getResourceCount("food"));
    }

    @Test
    void productionPaceDialLengthensCycles_andShowsInRates() throws Exception {
        recipe("farm,Farm," + SIX + ",,,food:4");
        float normal = comp.getProductionRate("food");
        ProductionConfig.get().speedMultiplier = 0.5;

        assertEquals(normal / 2, comp.getProductionRate("food"), 1e-3f);
        tick(11);
        assertEquals(0, town.getResourceCount("food"));
        tick(1);
        assertEquals(4, town.getResourceCount("food"));
    }

    @Test
    void researchPaceDialMultipliesTownSpeed_afterTheFloor() {
        TownUpgradeComponent upgrades = town.getUpgrades();
        ResearchConfig.get().speedMultiplier = 3.0;
        assertEquals(3.0f, upgrades.getResearchSpeed(), 1e-6f);

        upgrades.addFlatModifier("research", -5f);
        assertEquals((float) ResearchConfig.get().minSpeedModifier * 3.0f, upgrades.getResearchSpeed(), 1e-6f);
    }

    @Test
    void townAtOrBelowTheMinimumUsesNoFoodAndCannotStarve() throws Exception {
        upkeep();
        town.setPopulation(5);
        town.addResource("food", 3);

        tick(30);

        assertEquals(3, town.getResourceCount("food"));
        assertEquals(5, town.getPopulation());
        assertEquals(0f, comp.getConsumptionRate("food"), 1e-6f);
    }

    @Test
    void townAboveTheMinimumEats() throws Exception {
        upkeep();
        town.setPopulation(6);
        town.addResource("food", 10);

        tick(6);

        assertEquals(4, town.getResourceCount("food"));
        assertTrue(comp.getConsumptionRate("food") > 0f);
    }

    @Test
    void starvationLossIsConfigurable_andStopsAtTheMinimum() throws Exception {
        upkeep();
        ProductionConfig.get().starvationPopulationLoss = 3;
        town.setPopulation(10);

        tick(6);
        assertEquals(7, town.getPopulation());
        tick(30);
        assertEquals(5, town.getPopulation());
    }

    @Test
    void zeroStarvationLossKillsNobody_butStillEatsWhatIsLeft() throws Exception {
        upkeep();
        ProductionConfig.get().starvationPopulationLoss = 0;
        town.setPopulation(10);
        town.addResource("food", 4);

        tick(6);

        assertEquals(10, town.getPopulation());
        assertEquals(0, town.getResourceCount("food"));
    }

    @Test
    void minimumOfZeroLetsATownStarveEmpty() throws Exception {
        upkeep();
        ProductionConfig.get().minPopForUpkeep = 0;
        town.setPopulation(2);

        tick(30);

        assertEquals(0, town.getPopulation());
    }

    @Test
    void invalidDialsFallBackToTheDefaults() {
        Map<String, Object> bad = Map.of("production.speedMultiplier", 0, "research.speedMultiplier", -1,
                "production.minPopForUpkeep", -1, "production.starvationPopulationLoss", -2);
        ConfigReader reader = new ConfigReader(bad::get);
        ProductionConfig production = new ProductionConfig();
        ResearchConfig research = new ResearchConfig();

        production.read(reader);
        research.read(reader);

        assertEquals(1.0, production.speedMultiplier);
        assertEquals(1.0, research.speedMultiplier);
        assertEquals(5, production.minPopForUpkeep);
        assertEquals(1, production.starvationPopulationLoss);
        assertEquals(4, reader.problems().size());
    }
}
