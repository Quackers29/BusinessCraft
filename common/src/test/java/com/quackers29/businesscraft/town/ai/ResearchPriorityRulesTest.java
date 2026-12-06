package com.quackers29.businesscraft.town.ai;

import com.quackers29.businesscraft.config.ProductionConfig;
import com.quackers29.businesscraft.production.ProductionRegistry;
import com.quackers29.businesscraft.production.UpgradeRegistry;
import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.testutil.ProductionTestEnv;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.ai.priority.CommonResourceWeight;
import com.quackers29.businesscraft.town.ai.priority.ResearchContext;
import com.quackers29.businesscraft.town.ai.priority.ResearchPipeline;
import com.quackers29.businesscraft.util.BcRandom;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The modular research rules. The CSV ids are deliberately made up: no rule may depend on what a
 * resource, recipe or upgrade is called.
 */
class ResearchPriorityRulesTest {
    private static final String ITEMS = "item_id,display_name,mc_item_id,equivalents,base_price\n"
            + "alpha,Alpha,minecraft:oak_log\nbeta,Beta,minecraft:bread\n";
    private static final String PROD_HEADER = "prod_id,display_name,base_cycle_time_minutes,inputs,conditions,outputs,group,max_batches\n";
    private static final String UP_HEADER =
            "node_id,category,display_name,repeat,prereq_nodes,benefit_description,research_minutes,required_items,effects\n";

    /** "eat" uses beta, "make_beta" makes it, and "spread" grows the open-ended stat "reach" while crowded. */
    private static final String PRODUCTIONS = "eat,Eat,1,beta:1,,\n"
            + "make_beta,Make beta,1,,,beta:1\n"
            + "spread,Spread,1,,pop>10,reach:1\n";
    private static final String UPGRADES = "grow_reach,c,Reach,,,d,1,,stat:reach:2;unlock:spread\n"
            + "more_beta,c,More beta,,,d,1,,unlock:make_beta\n"
            + "beta_store,c,Beta store,,,d,1,,stat:storage_cap_beta:100\n";

    @TempDir
    Path tempDir;

    private ProductionTestEnv env;
    private Town town;

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @BeforeEach
    void setUp() {
        env = ProductionTestEnv.install(tempDir);
        town = new Town(UUID.fromString("77777777-7777-7777-7777-777777777777"), new BlockPos(0, 64, 0), "RuleTown");
        ProductionConfig.get().dailyTickInterval = 24000;
        ProductionConfig.get().minPopForUpkeep = 5;
    }

    @AfterEach
    void tearDown() {
        BcRandom.reset();
        env.close();
    }

    private void load(String productions, String upgrades) throws Exception {
        env.writeCsv("items.csv", ITEMS);
        env.writeCsv("productions.csv", PROD_HEADER + productions);
        env.writeCsv("upgrades.csv", UP_HEADER + upgrades);
        env.loadBundledItems();
        ProductionRegistry.load();
        UpgradeRegistry.load();
        town.getUpgrades().addFlatModifier("storage_cap_all", 1000f);
    }

    private double score(String nodeId) {
        return TownResearchAI.calculateScore(town, UpgradeRegistry.get(nodeId));
    }

    private ResearchContext context() {
        return new ResearchContext(town, ResearchPipeline.standard());
    }

    private void crowd() {
        town.setPopulation(50);
    }

    @Test
    void openEndedGrowth_countsOnlyWhileItsRecipeConditionsHold() throws Exception {
        load(PRODUCTIONS, UPGRADES);
        town.addResource("beta", 500);
        assertEquals(0.0, score("grow_reach"), 1e-6);
        crowd();
        assertEquals(100.0, score("grow_reach"), 1e-3, "50 for the stat and 50 for the recipe");
    }

    @Test
    void shortInput_raisesItsProducers_andPutsGrowthBehindThem() throws Exception {
        load(PRODUCTIONS, UPGRADES);
        crowd();
        town.getUpgrades().addFlatModifier("eat", 1f); // eat is running with no beta

        assertEquals(java.util.Set.of("beta"), town.getShortInputs());
        assertEquals(150.0 + CommonResourceWeight.BONUS, score("more_beta"), 1e-3);
        assertEquals(50.0, score("grow_reach"), 1e-3, "growth is halved while a need can be met");
        assertEquals("more_beta", TownResearchAI.getBestUpgradeTarget(town));
    }

    @Test
    void nearlyFullStorage_ranksStorageAboveGrowth() throws Exception {
        load(PRODUCTIONS, UPGRADES);
        crowd();
        town.addResource("beta", 1000);

        assertTrue(score("beta_store") > score("grow_reach"));
        assertEquals(50.0, score("grow_reach"), 1e-3);
        assertEquals("beta_store", TownResearchAI.getBestUpgradeTarget(town));
    }

    @Test
    void growthKeepsItsFullScore_whenNoAvailableUpgradeCanMeetTheNeed() throws Exception {
        load(PRODUCTIONS, "grow_reach,c,Reach,,,d,1,,stat:reach:2;unlock:spread\n");
        crowd();
        town.getUpgrades().addFlatModifier("eat", 1f);
        assertEquals(100.0, score("grow_reach"), 1e-3);
    }

    @Test
    void mostUsedResource_isCountedFromRecipeInputsAndUpgradeCosts() throws Exception {
        load("a,A,1,beta:1,,\n", "x,c,X,,,d,1,alpha:5,stat:pop_cap:1\ny,c,Y,,,d,1,alpha:5,stat:pop_cap:1\n");
        assertEquals("alpha", context().mostUsedResource());
    }

    @Test
    void mostUsedResource_isNullWhenNothingIsUsed() throws Exception {
        load("", "");
        assertNull(context().mostUsedResource());
    }

    @Test
    void commonResourceWeight_tipsACloseCallOnly() throws Exception {
        // alpha is the most used resource; the two stores are otherwise equal in kind
        load("", "common,c,Common,,,d,1,alpha:1,stat:storage_cap_alpha:100\n"
                + "other,c,Other,,,d,1,alpha:1,stat:storage_cap_beta:100\n");
        town.addResource("alpha", 900);
        town.addResource("beta", 900);
        assertEquals(CommonResourceWeight.BONUS, score("common") - score("other"), 1e-3);

        town.addResource("beta", 10); // other: 82.81 against common: 81 + bonus
        assertTrue(score("common") > score("other"), "close call tipped");

        town.addResource("beta", 90); // other: 100 against common: 84
        assertTrue(score("other") > score("common"), "a clear need still wins");
    }

    @Test
    void commonResourceWeight_givesNothingToAnUpgradeWithNoOtherReason() throws Exception {
        load("", "common,c,Common,,,d,1,alpha:1,stat:storage_cap_alpha:100\n");
        assertEquals(0.0, score("common"), 1e-6);
    }

    @Test
    void anyCappedStat_scoresOnlyWhileItBinds() throws Exception {
        load("", "wider,c,Wider,,,d,1,,stat:gizmo_cap:5\n");
        assertEquals(0.0, score("wider"), 1e-6, "no cap yet");
        town.getUpgrades().addFlatModifier("wu_cap", 100f);
        load("", "wider,c,Wider,,,d,1,,stat:wu_cap:5\n");
        town.setWorkUnits(100);
        assertEquals(0.0, score("wider"), 1e-6, "full work units nobody is waiting for: no reason to raise the cap");
    }

    @Test
    void pipelineIsComposable() throws Exception {
        load("", "a,c,A,,,d,1,,stat:pop_cap:1\n");
        ResearchPipeline pipeline = new ResearchPipeline(
                List.of((context, node) -> 10, (context, node) -> -30, (context, node) -> 5),
                List.of((context, node, score) -> score + 7));
        assertEquals(7.0, new ResearchContext(town, pipeline).score(UpgradeRegistry.get("a")), 1e-6,
                "rule points add up, are floored at 0, then adjusted");
    }

    @Test
    void nothingAffordable_waits_andAPatientTownStillTakesHalvedGrowth() throws Exception {
        load(PRODUCTIONS, "grow_reach,c,Reach,,,d,1,,stat:reach:2;unlock:spread\n"
                + "beta_store,c,Beta store,,,d,1,alpha:9999,stat:storage_cap_beta:100\n");
        crowd();
        town.addResource("beta", 1000);
        Map<String, Float> scores = TownResearchAI.calculatePriorities(town);

        assertNull(TownResearchAI.selectBestResearch(town, scores, 0), "saves up for the better upgrade");
        assertEquals("grow_reach",
                TownResearchAI.selectBestResearch(town, scores, ProductionConfig.get().dailyTickInterval),
                "but never waits for ever");
    }

    @Test
    void bundledData_scoresEveryAvailableUpgradeFinitely() {
        env.loadBundledRegistries();
        town.getUpgrades().unlockNode("basic_settlement");
        Map<String, Float> scores = TownResearchAI.calculatePriorities(town);
        assertFalse(scores.isEmpty());
        scores.values().forEach(value -> assertTrue(Float.isFinite(value) && value >= 0));
        assertEquals("money", context().mostUsedResource(), "emeralds appear in most upgrade costs");
    }

    @Test
    void bundledData_putsFoodAndStorageBeforeBorders() {
        env.loadBundledRegistries();
        ProductionConfig.get().minPopForUpkeep = 5;
        town.getUpgrades().unlockNode("basic_settlement");
        town.getUpgrades().unlockNode("woodcutting_basic");
        town.setPopulation(100); // at the population cap and crowded: borders are wanted

        float foodShortFarm = TownResearchAI.calculatePriorities(town).get("farming_advanced");
        float foodShortBorder = TownResearchAI.calculatePriorities(town).get("border_expansion");
        assertTrue(foodShortBorder > 0);
        assertTrue(foodShortFarm > foodShortBorder, foodShortFarm + " vs " + foodShortBorder);

        town.addResource("food", (long) town.getStorageCap("food"));
        Map<String, Float> storageFull = TownResearchAI.calculatePriorities(town);
        assertTrue(storageFull.get("cap_upgrade") > storageFull.get("border_expansion"), storageFull.toString());
    }
}
