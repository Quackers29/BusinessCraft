package com.quackers29.businesscraft.town.components;

import com.quackers29.businesscraft.data.codec.TownCodec;
import com.quackers29.businesscraft.production.ProductionRegistry;
import com.quackers29.businesscraft.production.UpgradeRegistry;
import com.quackers29.businesscraft.town.ai.TownResearchAI;
import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.testutil.ProductionTestEnv;
import com.quackers29.businesscraft.town.Town;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * TownUpgradeComponent against the bundled upgrades.csv and small custom files: unlocking, the
 * modifier map (caps, speed multipliers, unlock flags), repeatable-node scaling, chained unlocks,
 * flat modifiers, research start / progress / completion, and NBT.
 */
class TownUpgradeModifiersTest {

    private static final String HEADER =
            "node_id,category,display_name,repeat,prereq_nodes,benefit_description,research_minutes,required_items,effects\n";
    /** 6 steps of {@link CoarseStep#TICKS} ticks (half a step short of the sixth). */
    private static final String SIX = "0.0917";

    @TempDir
    Path tempDir;

    private ProductionTestEnv env;
    private Town town;
    private TownUpgradeComponent up;

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @BeforeEach
    void setUp() {
        env = ProductionTestEnv.install(tempDir);
        town = new Town(UUID.fromString("55555555-5555-5555-5555-555555555555"), new BlockPos(0, 64, 0), "UpTown");
        up = town.getUpgrades();
    }

    @AfterEach
    void tearDown() {
        env.close();
    }

    private void bundled() {
        env.loadBundledRegistries();
    }

    private void nodes(String rows) throws Exception {
        env.writeCsv("items.csv", "item_id,display_name,mc_item_id,equivalents,base_price\nwood,Wood,minecraft:oak_log\nfood,Food,minecraft:bread\n");
        env.writeCsv("upgrades.csv", HEADER + rows);
        // A recipe to unlock, so an upgrade naming it scores above the AI's minimum
        env.writeCsv("productions.csv",
                "prod_id,display_name,base_cycle_time_minutes,inputs,conditions,outputs,group,max_batches\nfarming,Farming,1,,,food:1\n");
        env.loadBundledItems();
        com.quackers29.businesscraft.production.ProductionRegistry.load();
        UpgradeRegistry.load();
        up.addFlatModifier("storage_cap_all", 100000f);
    }

    private void tick(int steps) {
        for (int i = 0; i < steps * CoarseStep.TICKS; i++) {
            up.tick();
        }
    }

    // --- bundled design ---

    @Test
    void basicSettlement_setsCapsAndUnlocksRecipesAndChainedFarming() {
        bundled();

        up.unlockNode("basic_settlement");

        assertEquals(100f, up.getModifier("pop_cap"));
        assertEquals(5f, up.getModifier("tourist_cap"));
        assertEquals(2000f, up.getModifier("storage_cap_all"));
        assertEquals(55f, up.getModifier("happiness"));
        for (String recipe : new String[] { "tourism", "diet", "population_growth", "taxes" }) {
            assertEquals(1f, up.getModifier(recipe), recipe);
            assertNotNull(ProductionRegistry.get(recipe), recipe);
        }
        // farming_basic is an effect target that is itself a node: chained unlock, which in turn unlocks farming
        assertTrue(up.isUnlocked("farming_basic"));
        assertEquals(1, up.getUpgradeLevel("farming_basic"));
        assertEquals(1f, up.getModifier("farming"));
        assertEquals(2, up.getUnlockedNodes().size());
    }

    @Test
    void unknownModifier_isZero_andLockedRecipesStayLocked() {
        bundled();
        assertEquals(0f, up.getModifier("nonsense"));
        assertEquals(0f, up.getModifier("woodcutting"));
        assertFalse(up.isUnlocked("woodcutting_basic"));
    }

    @Test
    void repeatableNode_withBenefitMultiplier_replacesRatherThanAdds() {
        bundled();
        // border_expansion: max=5;cost=2;benefit=2, stat:border:2 -> base * 2^(level-1)
        up.unlockNode("border_expansion");
        assertEquals(2f, up.getModifier("border"), 1e-4f);
        up.unlockNode("border_expansion");
        assertEquals(4f, up.getModifier("border"), 1e-4f);
        up.unlockNode("border_expansion");
        assertEquals(8f, up.getModifier("border"), 1e-4f);
    }

    @Test
    void repeatableNode_withoutBenefitMultiplier_accumulatesLinearly() {
        bundled();
        up.unlockNode("basic_settlement");
        up.unlockNode("pop_cap_upgrade"); // infinite:1.2, pop_cap:100
        assertEquals(200f, up.getModifier("pop_cap"));
        up.unlockNode("pop_cap_upgrade");
        up.unlockNode("pop_cap_upgrade");
        assertEquals(400f, up.getModifier("pop_cap"));
        assertEquals(3, up.getUpgradeLevel("pop_cap_upgrade"));
    }

    @Test
    void borderExpansion_unlockStaysOne_whileBorderStatCompounds() {
        bundled();
        // 5:2:2, effects border:2 and bare border_expansion_production.
        // Level 3: border = 2 * 2^(3-1) = 8. The unlock must stay 1, not become 4.
        up.unlockNode("border_expansion");
        assertEquals(1f, up.getModifier("border_expansion_production"), 1e-6f);
        assertEquals(2f, up.getModifier("border"), 1e-6f);

        up.unlockNode("border_expansion");
        up.unlockNode("border_expansion");
        assertEquals(3, up.getUpgradeLevel("border_expansion"));
        assertEquals(1f, up.getModifier("border_expansion_production"), 1e-6f);
        assertEquals(8f, up.getModifier("border"), 1e-4f);
    }

    @Test
    void borderExpansion_purchaseStopsAtCsvMax_andBonusStaysAtThatLevel() throws Exception {
        bundled();
        assertEquals(5, UpgradeRegistry.get("border_expansion").getMaxRepeats());
        up.unlockNode("basic_settlement");
        town.addResource("wood", 5000);

        // Costs are 40, 80, 160, 320, 640 wood. Benefit replaces: 2, 4, 8, 16, 32.
        int[] borderAtLevel = { 2, 4, 8, 16, 32 };
        int wood = 5000;
        for (int level = 1; level <= 5; level++) {
            assertTrue(up.canAffordResearch("border_expansion"), "level " + level + " is still for sale");
            assertTrue(TownResearchAI.calculatePriorities(town).containsKey("border_expansion"));
            up.startResearch("border_expansion");
            assertEquals("border_expansion", up.getCurrentResearchNode());
            up.completeResearch();
            wood -= 40 << (level - 1);
            assertEquals(level, up.getUpgradeLevel("border_expansion"));
            assertEquals(wood, town.getResourceCount("wood"));
            assertEquals(borderAtLevel[level - 1], up.getModifier("border"), 1e-3f);
            assertEquals(1f, up.getModifier("border_expansion_production"), 1e-6f);
        }

        assertEquals(32f, up.getModifier("border"), 1e-3f, "2 * 2^(5-1)");
        assertFalse(up.canAffordResearch("border_expansion"));
        assertFalse(TownResearchAI.calculatePriorities(town).containsKey("border_expansion"));
        up.startResearch("border_expansion");
        assertNull(up.getCurrentResearchNode(), "level 6 is not for sale");
        assertEquals(5, up.getUpgradeLevel("border_expansion"));
        assertEquals(wood, town.getResourceCount("wood"), "a refused purchase deducts nothing");
        assertEquals(32f, up.getModifier("border"), 1e-3f);
    }

    @Test
    void speedEffect_addsToRecipeModifier() {
        bundled();
        up.unlockNode("basic_settlement"); // farming = 1
        up.unlockNode("farming_advanced"); // farming*0.5
        assertEquals(1.5f, up.getModifier("farming"), 1e-6f);
        up.unlockNode("farming_advanced");
        assertEquals(2f, up.getModifier("farming"), 1e-6f);
    }

    @Test
    void researchSpeedEffect_isAModifier() {
        bundled();
        up.unlockNode("research_basic");
        assertEquals(0.25f, up.getModifier("research"), 1e-6f);
    }

    @Test
    void workUnitNodes_unlockRecipeAndRaiseCap() {
        bundled();
        up.unlockNode("basic_settlement");
        assertEquals(1f, up.getModifier("work_unit_production"));
        assertEquals(200f, up.getModifier("wu_cap"));
        up.unlockNode("work_units");
        assertEquals(1.25f, up.getModifier("work_unit_production"), 1e-6f);
        assertEquals(500f, up.getModifier("wu_cap"));
    }

    // --- flat modifiers ---

    @Test
    void flatModifiers_sumWithNodeEffects_andSurviveRecalculation() {
        bundled();
        up.addFlatModifier("border", 10f);
        up.accumulateFlatModifier("border", 2f);
        up.accumulateFlatModifier("border", 3f);
        assertEquals(15f, up.getModifier("border"));

        up.unlockNode("border_expansion"); // border:2 at level 1
        assertEquals(17f, up.getModifier("border"), 1e-6f);
    }

    @Test
    void addFlatModifier_replacesEarlierValue() {
        up.addFlatModifier("pop_cap", 10f);
        up.addFlatModifier("pop_cap", 25f);
        assertEquals(25f, up.getModifier("pop_cap"));
    }

    // --- chained unlocks ---

    @Test
    void chainedUnlock_effectNamingAnotherNodeUnlocksIt() throws Exception {
        nodes("a,cat,A,,,d,0,,grant:b;stat:pop_cap:1\nb,cat,B,,,d,0,,stat:happiness:5\n");
        up.unlockNode("a");
        assertTrue(up.isUnlocked("b"));
        assertEquals(5f, up.getModifier("happiness"));
    }

    @Test
    void unlockNode_unknownIdIsAccepted_currentBehaviour_validatorWarnsInstead() throws Exception {
        nodes("a,cat,A,,,d,0,,stat:pop_cap:1\n");
        up.unlockNode("ghost");
        assertEquals(1, up.getUpgradeLevel("ghost"));
        assertEquals(0f, up.getModifier("ghost"));
    }

    // --- research ---

    private record Receipt(boolean affordable, boolean started, long food, long stock, long population) {}

    private Receipt tryPurchase(String id, String resource, int level, long stock) {
        Town buyer = new Town(new UUID(0, 32), new BlockPos(0, 64, 0), "Buyer");
        var upgrades = buyer.getUpgrades();
        if (level == 1) upgrades.unlockNode(id);
        buyer.setPopulation(6);
        buyer.addResource("food", 3);
        if (resource.equals("wu")) buyer.setWorkUnits(stock);
        else buyer.addResource(resource, stock);

        boolean affordable = upgrades.canAffordResearch(id);
        upgrades.startResearch(id);
        long left = resource.equals("wu") ? buyer.getWorkUnits() : buyer.getResourceCount(resource);
        return new Receipt(affordable, id.equals(upgrades.getCurrentResearchNode()),
                buyer.getResourceCount("food"), left, buyer.getPopulation());
    }

    @Test
    void splittingAndReorderingIntegerCostsCannotDiscountAProject() throws Exception {
        for (String resource : new String[]{"wood", "wu"}) {
            String header = ",cat,Store,max=2;cost=2,,d,1,pop:2;food:1;pop:3;";
            nodes("single" + header + resource + ":5,stat:storage_cap_all:1\n"
                    + "split" + header + resource + ":2;" + resource + ":3,stat:storage_cap_all:1\n"
                    + "reverse" + header + resource + ":3;" + resource + ":2,stat:storage_cap_all:1\n");
            for (int level = 0; level < 2; ++level) {
                int scale = 1 << level;
                for (int stock = 0; stock <= 5 * scale + 1; ++stock) {
                    boolean paid = stock >= 5 * scale;
                    var expected = new Receipt(paid, paid, 3 - (paid ? scale : 0),
                            stock - (paid ? 5L * scale : 0), 6);
                    for (String id : new String[]{"single", "split", "reverse"}) {
                        assertEquals(expected, tryPurchase(id, resource, level, stock),
                                id + " " + resource + " level=" + level + " stock=" + stock);
                    }
                }
            }
        }
    }

    @Test
    void aRoundedFloatCannotStandInForAnExtraUnitOfInventory() throws Exception {
        nodes("large,cat,Large,,,d,1,wood:16777220,stat:storage_cap_all:1\n");
        assertEquals(new Receipt(false, false, 3, 16_777_219L, 6), tryPurchase("large", "wood", 0, 16_777_219L));
        assertEquals(new Receipt(true, true, 3, 0, 6), tryPurchase("large", "wood", 0, 16_777_220L));
    }

    @Test
    void aSplitCostStillRoundsEachLineBeforeCheckingTheTotal() throws Exception {
        nodes("halves,cat,Halves,,,d,1,wood:0.5;wood:0.5,stat:storage_cap_all:1\n");
        assertEquals(new Receipt(false, false, 3, 1, 6), tryPurchase("halves", "wood", 0, 1));
        assertEquals(new Receipt(true, true, 3, 0, 6), tryPurchase("halves", "wood", 0, 2));
    }

    @Test
    void startResearch_deductsCost_andCompletesAfterScaledTime() throws Exception {
        nodes("farm,cat,Farm,,,d," + SIX + ",wood:10,unlock:farming\n");
        town.addResource("wood", 25);

        up.startResearch("farm");

        assertEquals("farm", up.getCurrentResearchNode());
        assertEquals(15, town.getResourceCount("wood"));

        tick(5);
        assertEquals("farm", up.getCurrentResearchNode());
        assertEquals(0, up.getUpgradeLevel("farm"));
        tick(1);
        assertNull(up.getCurrentResearchNode());
        assertEquals(1, up.getUpgradeLevel("farm"));
        assertEquals(1f, up.getModifier("farming"));
        assertEquals(0f, up.getResearchProgress());
    }

    @Test
    void researchSpeedModifier_shortensResearch_andIsFlooredAtTenPercent() throws Exception {
        nodes("farm,cat,Farm,,,d," + SIX + ",,unlock:farming\n");
        up.addFlatModifier("research", 1f); // speed x2 -> 3 steps
        up.startResearch("farm");
        tick(3);
        assertEquals(1, up.getUpgradeLevel("farm"));

        // a big negative modifier cannot stall research completely: speed floor 10% -> 56 steps
        nodes("slow,cat,Slow,,,d,0.0925,,unlock:farming\n");
        up.addFlatModifier("research", -5f);
        up.startResearch("slow");
        tick(55);
        assertEquals("slow", up.getCurrentResearchNode());
        tick(1);
        assertNull(up.getCurrentResearchNode());
    }

    @Test
    void startResearch_refusedWhenPrereqMissing_unaffordable_orMaxed() throws Exception {
        nodes("base,cat,Base,,,d,0,,stat:pop_cap:1\n"
                + "need,cat,Need,,base,d,1,,unlock:farming\n"
                + "pricey,cat,Pricey,,,d,1,wood:100,unlock:farming\n"
                + "twice,cat,Twice,max=2;cost=1.0,,d,1,,stat:pop_cap:1\n");
        town.addResource("wood", 10);

        up.startResearch("need");
        assertNull(up.getCurrentResearchNode(), "prerequisite not unlocked");

        up.startResearch("pricey");
        assertNull(up.getCurrentResearchNode(), "cannot afford");
        assertEquals(10, town.getResourceCount("wood"), "nothing deducted on refusal");

        up.unlockNode("base");
        up.startResearch("base");
        assertNull(up.getCurrentResearchNode(), "non-repeatable node already unlocked");

        up.unlockNode("twice");
        up.unlockNode("twice");
        up.startResearch("twice");
        assertNull(up.getCurrentResearchNode(), "repeat limit reached");

        up.startResearch("missing");
        assertNull(up.getCurrentResearchNode());
    }

    @Test
    void repeatableResearch_costAndTimeScaleWithLevel() throws Exception {
        nodes("rep,cat,Rep,max=3;cost=2.0,,d,0.001,wood:10,stat:pop_cap:5\n");
        town.addResource("wood", 1000);

        up.startResearch("rep");
        assertEquals(990, town.getResourceCount("wood"));
        up.completeResearch();
        up.startResearch("rep");
        assertEquals(970, town.getResourceCount("wood"), "level 2 costs 10 * 2");
        assertEquals(0.002f, up.getScaledResearchMinutes("rep"), 1e-6f);
        up.completeResearch();
        assertEquals(2, up.getUpgradeLevel("rep"));
    }

    @Test
    void idleTick_startsAffordableResearchOnTheAiCooldown() throws Exception {
        nodes("farm,cat,Farm,,,d," + SIX + ",,unlock:farming\n");

        tick(1); // the first idle step runs the AI immediately

        assertEquals("farm", up.getCurrentResearchNode());
        assertTrue(up.getAiScores().containsKey("farm"));
    }

    @Test
    void idleTick_doesNothingWhenNothingAffordable() throws Exception {
        nodes("pricey,cat,Pricey,,,d,1,wood:100,unlock:farming\n");
        tick(5);
        assertNull(up.getCurrentResearchNode());
    }

    // --- coarse cadence ---

    @Test
    void researchAdvancesOnlyOnTheStep() throws Exception {
        nodes("farm,cat,Farm,,,d,1,,unlock:farming\n");
        up.startResearch("farm");

        for (int i = 0; i < CoarseStep.TICKS - 1; i++) {
            up.tick();
        }
        assertEquals(0f, up.getResearchProgress());
        up.tick();
        assertEquals(CoarseStep.MINUTES, up.getResearchProgress(), 1e-6f);

        tick(58);
        assertEquals("farm", up.getCurrentResearchNode());
        tick(1);
        assertNull(up.getCurrentResearchNode(), "one minute is exactly 1200 ticks");
    }

    @Test
    void idleAiRunsAgainAfterTheConfiguredTicks() throws Exception {
        nodes("farm,cat,Farm,,,d,1,wood:10,unlock:farming\n");
        tick(1); // nothing affordable on the first check
        town.addResource("wood", 10);

        // research.aiCheckIntervalTicks is now a fixed 200, rounded up to a 20-tick step
        tick(9);
        assertNull(up.getCurrentResearchNode());
        tick(1);
        assertEquals("farm", up.getCurrentResearchNode(), "next check is 200 ticks after the first");
    }

    @Test
    void repeatedStorageUpgrade_addsEveryLevelToTheStorageCap() throws Exception {
        bundled();
        up.unlockNode("basic_settlement");
        float base = up.getModifier("storage_cap_all");

        up.unlockNode("cap_upgrade");
        up.unlockNode("cap_upgrade");

        assertEquals(base + 4000f + 4800f, up.getModifier("storage_cap_all"), 1e-2f);
    }

    // --- persistence ---

    @Test
    void nbtRoundTrip_restoresLevelsResearchFlatModifiersAndRecomputesModifiers() throws Exception {
        bundled();
        up.unlockNode("basic_settlement");
        up.unlockNode("pop_cap_upgrade");
        up.addFlatModifier("border", 10f);
        town.addResource("wood", 50);
        up.startResearch("pop_cap_upgrade");
        CompoundTag tag = new CompoundTag();
        TownCodec.writeUpgrades(up, tag);

        TownUpgradeComponent restored = new TownUpgradeComponent(town);
        TownCodec.readUpgrades(restored, tag);

        assertEquals(up.getUpgradeLevels(), restored.getUpgradeLevels());
        assertEquals(up.getUnlockedNodes(), restored.getUnlockedNodes());
        assertEquals(200f, restored.getModifier("pop_cap"));
        assertEquals(10f, restored.getModifier("border"));
        assertEquals(up.getCurrentResearchNode(), restored.getCurrentResearchNode());
    }

    @Test
    void nbtRoundTrip_savesResearchProgress() throws Exception {
        nodes("farm,cat,Farm,,,d,1,,unlock:farming\n");
        up.startResearch("farm");
        tick(10);
        CompoundTag tag = new CompoundTag();
        TownCodec.writeUpgrades(up, tag);

        TownUpgradeComponent restored = new TownUpgradeComponent(town);
        TownCodec.readUpgrades(restored, tag);

        assertEquals("farm", restored.getCurrentResearchNode());
        assertEquals(10 * CoarseStep.MINUTES, restored.getResearchProgress(), 1e-6f);
    }

    @Test
    void load_emptyTag_resetsEverything() throws Exception {
        bundled();
        up.unlockNode("basic_settlement");
        TownCodec.readUpgrades(up, new CompoundTag());
        assertTrue(up.getUpgradeLevels().isEmpty());
        assertEquals(0f, up.getModifier("pop_cap"));
        assertNull(up.getCurrentResearchNode());
    }
}
