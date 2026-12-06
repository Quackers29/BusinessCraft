package com.quackers29.businesscraft.town.components;

import com.quackers29.businesscraft.config.EconomyConfig;
import com.quackers29.businesscraft.config.ProductionConfig;
import com.quackers29.businesscraft.config.ValidationReport;
import com.quackers29.businesscraft.production.NeedsRegistry;
import com.quackers29.businesscraft.production.ProductionRecipe;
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
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** Villager needs from {@code needs.csv}: loading, tiers, starvation, min_pop and happiness. */
class NeedsTest {
    private static final String HEADER =
            "prod_id,display_name,base_cycle_time_minutes,inputs,conditions,outputs,group,max_batches\n";
    /** 6 steps. */
    private static final String SIX = "0.1";

    @TempDir
    Path tempDir;

    private ProductionTestEnv env;
    private Town town;

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @BeforeEach
    void setUp() throws Exception {
        env = ProductionTestEnv.install(tempDir);
        env.loadBundledItems();
        ProductionConfig.get().minPopForUpkeep = 0;
        env.writeCsv("productions.csv", HEADER + "farm,Farm," + SIX + ",,,food:1,farming,\n");
        ProductionRegistry.load();
        town = new Town(UUID.fromString("55555555-5555-5555-5555-555555555555"), new BlockPos(0, 64, 0), "NeedTown");
        town.getUpgrades().addFlatModifier("storage_cap_all", 1000f);
    }

    @AfterEach
    void tearDown() {
        env.close();
    }

    private void tick(int steps) {
        for (int i = 0; i < steps * CoarseStep.TICKS; i++) {
            town.getProduction().tick();
        }
    }

    @Test
    void needsLoadAndRunBeforeEveryRecipe() throws Exception {
        env.writeNeeds("diet,Food,5,20,planks:1*pop=30;food:1*pop=10,starve\n"
                + "warmth,Warmth,,20,wood:0.5*pop=5,\n");

        NeedsRegistry.Need diet = NeedsRegistry.get("diet");
        assertEquals(5, diet.minPop());
        assertEquals(2, diet.tiers().size());
        assertTrue(diet.starves());
        assertNull(NeedsRegistry.get("warmth").minPop(), "blank min_pop uses production.minPopForUpkeep");
        assertFalse(NeedsRegistry.get("warmth").starves());

        List<String> order = new ArrayList<>();
        for (ProductionRecipe recipe : ProductionRegistry.getAll()) {
            order.add(recipe.getId());
        }
        assertEquals(List.of("diet", "warmth", "farm"), order);
        assertEquals("upkeep", ProductionRegistry.get("diet").getGroup());
        assertEquals(1f, town.getUpgrades().getModifier("diet"), "a need needs no research");
        assertEquals(0f, town.getUpgrades().getModifier("farm"));
    }

    @Test
    void badRowsAreReportedAndSkipped() throws Exception {
        ValidationReport.reset();
        env.writeNeeds("bad id,X,,20,food:1=1,\n"
                + "notier,X,,20,,\n"
                + "unknown,X,,20,unobtainium:1=5,\n"
                + "nohappy,X,,20,food:1,\n"
                + "slow,X,,0,food:1=5,\n"
                + "ok,X,,20,food:1=5,later\n");

        assertEquals(List.of("ok"), NeedsRegistry.getAll().stream().map(NeedsRegistry.Need::id).toList());
        assertFalse(NeedsRegistry.get("ok").starves(), "an unknown unmet value is reported and left blank");
        assertTrue(ValidationReport.current().errors().size() >= 6, ValidationReport.current().errors().toString());
    }

    @Test
    void aCycleUsesTheFirstTierTheTownCanPay() throws Exception {
        env.writeNeeds("diet,Food,," + SIX + ",planks:1*pop=30;food:1*pop=10,starve\n");
        town.setPopulation(4);
        town.addResource("planks", 5);
        town.addResource("food", 10);

        tick(6);
        assertEquals(1, town.getResourceCount("planks"), "planks first");
        assertEquals(10, town.getResourceCount("food"));

        tick(6);
        assertEquals(1, town.getResourceCount("planks"), "not enough planks: food instead");
        assertEquals(6, town.getResourceCount("food"));
        assertEquals(4, town.getPopulation());
    }

    @Test
    void aStarvingNeedCostsVillagersAndAnotherIsOnlyMissed() throws Exception {
        env.writeNeeds("diet,Food,," + SIX + ",food:1*pop=10,starve\n"
                + "warmth,Warmth,," + SIX + ",wood:1*pop=5,\n");
        town.setPopulation(4);
        town.addResource("food", 100);
        town.addResource("wood", 2);

        tick(6);

        assertEquals(4, town.getPopulation(), "fed; the cold only misses its cycle");
        assertEquals(0, town.getResourceCount("wood"), "a missed cycle uses what is left");
        assertEquals(TownProductionComponent.RecipeState.STARVING, town.getProduction().getRecipeStatus(
                ProductionRegistry.get("warmth")).state());

        town.addResource("food", -town.getResourceCount("food"));
        tick(6);
        assertEquals(3, town.getPopulation());
    }

    @Test
    void aTownAtOrBelowMinPopDoesNotPay() throws Exception {
        env.writeNeeds("diet,Food,4," + SIX + ",food:1*pop=10,starve\n");
        town.setPopulation(4);

        tick(12);

        assertEquals(4, town.getPopulation());
        assertEquals(TownProductionComponent.RecipeState.NOT_NEEDED, town.getProduction().getRecipeStatus(
                ProductionRegistry.get("diet")).state());

        town.setPopulation(6);
        tick(6);
        assertEquals(5, town.getPopulation(), "above min_pop it starves, down to min_pop at most");
        tick(30);
        assertEquals(4, town.getPopulation());
    }

    @Test
    void happinessAddsEachNeedsBestTier() throws Exception {
        // Nothing is eaten (min_pop), so every buy target is the floor
        EconomyConfig.get().reserveFloorLow = 100;
        town.setPopulation(0);
        env.writeNeeds("diet,Food,,20,planks:1*pop=30;food:1*pop=10,starve\n"
                + "warmth,Warmth,,20,wood:1*pop=5,\n");
        town.addResource("food", 100);

        tick(1);
        assertEquals(10f, town.getHappiness(), 1e-3f, "food only: the lower tier");

        town.addResource("planks", 50);
        tick(1);
        assertEquals(15f, town.getHappiness(), 1e-3f, "half the planks target: half of 30 beats food's 10");

        town.addResource("planks", 50);
        town.addResource("wood", 100);
        tick(1);
        assertEquals(35f, town.getHappiness(), 1e-3f, "30 + 5");
    }

    @Test
    void noNeedsMeansNoUpkeepAndHappinessIsLeftAlone() throws Exception {
        env.writeNeeds("");
        town.setPopulation(10);
        town.addResource("food", 100);
        town.setHappiness(42f);

        tick(12);

        assertEquals(10, town.getPopulation());
        assertEquals(100, town.getResourceCount("food"));
        assertEquals(42f, town.getHappiness(), 1e-3f);
    }

    @Test
    void theTownPlansOnTheBestTierItCanMakeAndKeepsAFallbackBuffer() throws Exception {
        env.writeCsv("productions.csv", HEADER + "bakery,Bakery,1,food:1,,rations:1,cooking,\n");
        ProductionRegistry.load();
        env.writeNeeds("diet,Food,,20,meals:1*pop=28;rations:1*pop=18;food:1*pop=10,starve,-40\n");
        EconomyConfig.get().needFallbackShare = 0.5;
        town.setPopulation(10);
        TownProductionComponent production = town.getProduction();

        assertEquals("food", production.plannedRecipe(ProductionRegistry.get("diet")).getInputs().get(0).resourceId,
                "it can make nothing better");
        assertEquals(0.5f, production.getConsumptionRate("food"), 1e-4f);
        assertEquals(0f, production.getNeedFallbackRate("food"), 1e-4f, "the last tier has no fallback");

        town.getUpgrades().addFlatModifier("bakery", 1f);
        assertEquals("rations", production.plannedRecipe(ProductionRegistry.get("diet")).getInputs().get(0)
                .resourceId, "meals it cannot get, rations it can make");
        assertEquals(0.5f, production.getConsumptionRate("rations"), 1e-4f);
        assertEquals(0.25f, production.getNeedFallbackRate("food"), 1e-4f, "half of eating raw food");

        town.addResource("meals", 10);
        assertEquals("meals", production.plannedRecipe(ProductionRegistry.get("diet")).getInputs().get(0).resourceId,
                "a cycle of meals in stock");
        assertEquals(0.25f, production.getNeedFallbackRate("rations"), 1e-4f, "the next tier it can get");
        assertEquals(0f, production.getNeedFallbackRate("food"), 1e-4f);
    }

    @Test
    void anUnmetNeedCostsHappinessAndCountsFromMinPop() throws Exception {
        EconomyConfig.get().reserveFloorLow = 100;
        env.writeNeeds("diet,Food,1000,20,food:1*pop=10,starve,-40\n"
                + "warmth,Warmth,,20,wood:1*pop=5,,-12\n");
        town.setPopulation(0);
        town.setHappiness(0f);

        tick(1);
        assertEquals(0f, town.getHappiness(), 1e-3f, "-12 for no warmth, clamped at 0; diet not counted yet");

        town.getUpgrades().addFlatModifier("happiness", 50f);
        tick(1);
        assertEquals(38f, town.getHappiness(), 1e-3f);

        town.addResource("wood", 50);
        tick(1);
        assertEquals(46.5f, town.getHappiness(), 1e-3f, "-12 + 17 x half");
    }

    @Test
    void validationWarnsOfUnstackableItemsAndKitsThatCannotGrow() throws Exception {
        java.nio.file.Files.delete(env.businesscraftDir().resolve("productions.csv")); // the bundled one
        env.loadBundledRegistries();
        ValidationReport.reset();
        List<String> bundled = com.quackers29.businesscraft.config.ConfigValidator.validate().lines();
        assertTrue(bundled.isEmpty(), bundled.toString());

        env.writeCsv("items.csv", "item_id,display_name,mc_item_id,equivalents,base_price\n"
                + "food,Food,minecraft:apple,,0.2\ntools,Tools,minecraft:iron_pickaxe,,8\n");
        env.writeCsv("productions.csv", HEADER + "grow,Grow,1,,happiness>60,pop:1,growth,\n");
        env.writeCsv("upgrades.csv", "node_id,category,display_name,repeat,prereq_nodes,benefit_description,"
                + "research_minutes,required_items,effects\nbase,housing,Base,,,d,0,,stat:happiness:45;unlock:grow\n");
        env.writeCsv("kits.csv", "kit_id,kit_name,description,biome_ids,weight,starting_nodes,starting_values\n"
                + "small,Small,d,*,10,base,pop:5\n");
        env.writeCsv("biomes.csv", "biome_ids,display_name,effects\n*,Anywhere,\n");
        env.writeCsv("needs.csv", "need_id,display_name,min_pop,cycle_minutes,tiers,unmet,unmet_happiness\n"
                + "diet,Food,,20,food:1*pop=10,starve,-40\n");
        env.loadBundledRegistries();
        List<String> lines = com.quackers29.businesscraft.config.ConfigValidator.validate().lines();

        assertTrue(lines.stream().anyMatch(l -> l.contains("[tools]") && l.contains("does not stack")),
                lines.toString());
        assertTrue(lines.stream().anyMatch(l -> l.contains("[small]") && l.contains("55 happiness")),
                lines.toString());
    }
}
