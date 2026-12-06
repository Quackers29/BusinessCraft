package com.quackers29.businesscraft.config;

import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.testutil.ProductionTestEnv;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Review item A2: one issue per bad reference, nothing else changes. */
class ConfigValidatorTest {

    private static final String ITEMS = "item_id,display_name,mc_item_id,equivalents,base_price\nwood,Wood,minecraft:oak_log\nfood,Food,minecraft:bread\n";
    private static final String PROD_HEADER = "prod_id,display_name,base_cycle_time_minutes,inputs,conditions,outputs,group,max_batches\n";
    private static final String UP_HEADER = "node_id,category,display_name,repeat,prereq_nodes,benefit_description,research_minutes,required_items,effects\n";
    private static final String BIOME_HEADER = "kit_id,kit_name,description,biome_ids,weight,starting_nodes,starting_values\n";

    @TempDir
    Path tempDir;

    private ProductionTestEnv env;

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @BeforeEach
    void setUp() {
        env = ProductionTestEnv.install(tempDir);
    }

    @AfterEach
    void tearDown() {
        env.close();
    }

    private List<String> loadAndValidate(String productions, String upgrades, String biomes) throws Exception {
        env.writeCsv("items.csv", ITEMS);
        env.writeCsv("productions.csv", PROD_HEADER + productions);
        env.writeCsv("upgrades.csv", UP_HEADER + upgrades);
        env.writeCsv("kits.csv", BIOME_HEADER + ProductionTestEnv.kitRows(biomes));
        // No needs unless a test wrote its own: the bundled ones name the bundled goods
        if (!java.nio.file.Files.exists(env.businesscraftDir().resolve("needs.csv"))) {
            env.writeCsv("needs.csv", "need_id,display_name,min_pop,cycle_minutes,tiers,unmet,unmet_happiness\n");
        }
        // No biome effects unless a test wrote its own: the bundled ones name the bundled recipe groups
        if (!java.nio.file.Files.exists(env.businesscraftDir().resolve("biomes.csv"))) {
            env.writeCsv("biomes.csv", "biome_ids,display_name,effects\n*,Anywhere,\n");
        }
        env.loadBundledRegistries(); // reads the files written above
        return ConfigValidator.validate().lines();
    }

    private static void assertOneWarningContaining(List<String> warnings, String... fragments) {
        long hits = warnings.stream().filter(w -> {
            for (String f : fragments) {
                if (!w.contains(f))
                    return false;
            }
            return true;
        }).count();
        assertEquals(1, hits, "expected exactly one warning containing " + List.of(fragments) + " in " + warnings);
    }

    @Test
    void cleanConfig_hasNoWarnings() throws Exception {
        List<String> w = loadAndValidate(
                "farming,Farming,1,,,food:4\ntaxes,Taxes,1,wood:1*pop,,food:2\n"
                        + "run,Run,1,wood:1,happiness>60;surplus:food;wood>min,food:1\n",
                "base,housing,Base,,,d,0,,stat:pop_cap:10;unlock:farming;unlock:taxes;unlock:run\n"
                        + "next,housing,Next,max=5;cost=1.2,base,d,1,wood:5;tourism:2,stat:storage_cap_food:5;speed:farming:0.5\n"
                        + "top,housing,Top,,next,d,1,,grant:next\n",
                "minecraft:plains,a,A,\"Desc, with comma\",10,base;next:2,pop:5;food:100;happiness:70\n");
        assertEquals(List.of(), w);
    }

    @Test
    void unknownResourceInInputOutputAndCost() throws Exception {
        List<String> w = loadAndValidate(
                "bad,Bad,1,irn:2,,gold:1\n",
                "n,housing,N,,,d,1,irn:5,stat:pop_cap:1\n",
                "");
        assertOneWarningContaining(w, "productions.csv", "[bad]", "input 'irn'");
        assertOneWarningContaining(w, "productions.csv", "[bad]", "output 'gold'");
        assertOneWarningContaining(w, "upgrades.csv", "[n]", "cost 'irn'");
        assertEquals(3, ValidationReport.current().errors().size());
    }

    @Test
    void unknownExpressionToken_typoInAmount() throws Exception {
        List<String> w = loadAndValidate("typo,Typo,1,,,food:1*popp\n", "", "");
        assertOneWarningContaining(w, "[typo]", "unknown token 'popp'");
    }

    @Test
    void expressionMayUseUpgradeModifiersRecipeIdsAndNodeIds() throws Exception {
        List<String> w = loadAndValidate(
                "e,E,1,,,food:2*pop*happiness*wu*pop_cap*e\n",
                "base,housing,Base,,,d,0,,unlock:e\n", "");
        assertEquals(List.of(), w);
    }

    @Test
    void verbPointingAtTheWrongKindIsAnError() throws Exception {
        List<String> w = loadAndValidate("r,R,1,,,food:1\n",
                "base,housing,Base,,,d,0,,unlock:r\n"
                        + "n,housing,N,,base,d,1,,stat:pop_capp:5;stat:r:1;unlock:base;grant:r;speed:base:1;speed:ghost:1\n",
                "");
        assertOneWarningContaining(w, "[n]", "'pop_capp' is not a known stat");
        assertOneWarningContaining(w, "[n]", "'r' is not a known stat");
        assertOneWarningContaining(w, "[n]", "effect 'unlock:base'", "not a recipe");
        assertOneWarningContaining(w, "[n]", "effect 'grant:r'", "not a node");
        assertOneWarningContaining(w, "[n]", "'speed:base:1.0'", "not a recipe");
        assertOneWarningContaining(w, "[n]", "'ghost' is not a recipe");
        assertEquals(6, w.size());
        assertEquals(6, ValidationReport.current().errors().size());
    }

    @Test
    void speedWithoutAnUnlockOnThePrerequisitePathIsAWarning() throws Exception {
        List<String> w = loadAndValidate("r,R,1,,,food:1\n",
                "base,housing,Base,,,d,0,,grant:child\n"
                        + "child,housing,Child,,,d,0,,unlock:r\n"
                        + "viaGrant,housing,G,,base,d,1,,speed:r:1\n"
                        + "loose,housing,L,,,d,1,,speed:r:1\n", "");
        assertOneWarningContaining(w, "[loose]", "also unlocks 'r'");
        assertEquals(1, w.size(), w.toString());
        assertEquals(1, ValidationReport.current().warnings().size());
    }

    @Test
    void unknownPrerequisite() throws Exception {
        List<String> w = loadAndValidate("", "n,housing,N,,ghost,d,1,,stat:pop_cap:5\n", "");
        assertOneWarningContaining(w, "[n]", "prerequisite 'ghost'");
    }

    @Test
    void unknownBiomeStartingNode_levelSuffixIgnored_andUnknownValueKey() throws Exception {
        List<String> w = loadAndValidate("",
                "base,housing,Base,,,d,0,,stat:pop_cap:1\n",
                "minecraft:plains,k,K,d,10,base:2;border_basic,pop:5;gold:3\n");
        assertOneWarningContaining(w, "kits.csv", "[k]", "starting node 'border_basic'");
        assertOneWarningContaining(w, "[k]", "starting value 'gold'");
        assertEquals(2, w.size());
    }

    @Test
    void malformedBiomeEntriesAreReported_notDroppedSilently() throws Exception {
        List<String> w = loadAndValidate("",
                "base,housing,Base,,,d,0,,stat:pop_cap:1\n",
                "minecraft:plains;Not A Biome,k,K,d,10,base:x,pop:5;food:1OO;wood\n");
        assertOneWarningContaining(w, "kits.csv line 2", "'Not A Biome'");
        assertOneWarningContaining(w, "line 2", "starting node 'base:x'");
        assertOneWarningContaining(w, "line 2", "'food:1OO'");
        assertOneWarningContaining(w, "line 2", "'wood' is not in resource:amount form");
        assertEquals(4, w.size(), w.toString());
    }

    @Test
    void unknownItemsInItemsCsv() throws Exception {
        env.writeCsv("items.csv", "item_id,display_name,mc_item_id,equivalents,base_price\n"
                + "ghost,Ghost,minecraft:no_such_item\n"
                + "wood,Wood,minecraft:oak_log,#minecraft:logs;minecraft:nope;not valid\n"
                + "tagged,Tagged,#minecraft:logs\n");
        env.writeCsv("productions.csv", PROD_HEADER);
        env.writeCsv("upgrades.csv", UP_HEADER);
        env.writeCsv("kits.csv", BIOME_HEADER);
        env.writeCsv("biomes.csv", "biome_ids,display_name,effects\n");
        env.writeCsv("needs.csv", "need_id,display_name,min_pop,cycle_minutes,tiers,unmet,unmet_happiness\n");
        env.loadBundledRegistries();

        List<String> w = ConfigValidator.validate().lines();

        assertOneWarningContaining(w, "[ghost]", "'minecraft:no_such_item' is not an item");
        assertOneWarningContaining(w, "[wood]", "'minecraft:nope' is not an item");
        assertOneWarningContaining(w, "line 3", "'not valid'");
        assertOneWarningContaining(w, "line 4", "tags go in equivalents");
        assertEquals(4, w.size(), w.toString());
    }

    @Test
    void biomeBorderValue_isReportedAsUnused() throws Exception {
        List<String> w = loadAndValidate("",
                "base,housing,Base,,,d,0,,stat:pop_cap:1\n",
                "minecraft:plains,k,K,d,10,base,pop:5;border:10\n");
        assertOneWarningContaining(w, "[k]", "'border' is not used", "general.defaultBorderRadius");
        assertEquals(1, w.size());
    }

    @Test
    void conditionTargetsAndSurplusResource() throws Exception {
        List<String> w = loadAndValidate(
                "c,C,1,,mood>5;surplus:gold,food:1\n", "", "");
        assertOneWarningContaining(w, "[c]", "condition target 'mood'");
        assertOneWarningContaining(w, "[c]", "surplus condition names unknown resource 'gold'");
        assertEquals(2, w.size());
    }

    @Test
    void eachAlternativeIsChecked() throws Exception {
        List<String> w = loadAndValidate(
                "c,C,1,,surplus:food|mood>5;surplus:gold|food>40%,food:1\n", "", "");
        assertOneWarningContaining(w, "[c]", "condition target 'mood'");
        assertOneWarningContaining(w, "[c]", "surplus condition names unknown resource 'gold'");
        assertEquals(2, w.size());
    }

    @Test
    void aReserveConditionMustNameAResource() throws Exception {
        List<String> w = loadAndValidate("c,C,1,,reserve:food>24h;reserve:gold>2h,food:1\n", "", "");
        assertOneWarningContaining(w, "[c]", "reserve condition names unknown resource 'gold'");
        assertEquals(1, w.size());
    }

    @Test
    void shortRowsAreReportedWithLineNumbers() throws Exception {
        List<String> w = loadAndValidate("ok,Ok,1,,,food:1\nshort,Short,1\n", "n,housing,N\n", "a,b,c\n");
        assertOneWarningContaining(w, "productions.csv line 3", "expected 6 to 8 columns");
        assertOneWarningContaining(w, "upgrades.csv line 2", "expected 9 columns");
        assertOneWarningContaining(w, "kits.csv line 2", "expected 7 columns");
    }

    @Test
    void cycleTimeZeroOrNegative_andInvalid() throws Exception {
        List<String> w = loadAndValidate("zero,Zero,0,,,food:1\nneg,Neg,-2,,,food:1\nbad,Bad,fast,,,food:1\n", "", "");
        assertOneWarningContaining(w, "line 2", "must be above 0");
        assertOneWarningContaining(w, "line 3", "must be above 0");
        assertOneWarningContaining(w, "line 4", "invalid cycle time 'fast'");
    }

    @Test
    void duplicateIds() throws Exception {
        List<String> w = loadAndValidate("a,A,1,,,food:1\na,A2,1,,,food:2\n",
                "n,housing,N,,,d,1,,stat:pop_cap:1\nn,housing,N2,,,d,1,,stat:pop_cap:2\n", "");
        assertOneWarningContaining(w, "productions.csv line 3", "duplicate prod_id 'a'");
        assertOneWarningContaining(w, "upgrades.csv line 3", "duplicate node_id 'n'");
    }

    @Test
    void malformedCellsNameTheRowAndToken() throws Exception {
        List<String> w = loadAndValidate("m,M,1,,,food\nt,T,1,wood,,food:1\n", "n,housing,N,,,d,1,wood,stat:pop_cap:1\n",
                "");
        assertOneWarningContaining(w, "productions.csv line 2", "m: 'food'", "row skipped");
        assertOneWarningContaining(w, "productions.csv line 3", "t: 'wood'", "row skipped");
        assertOneWarningContaining(w, "upgrades.csv line 2", "n: 'wood'", "row skipped");
    }

    @Test
    void validationDoesNotChangeWhatTheRegistriesHold() throws Exception {
        loadAndValidate("bad,Bad,1,irn:2,,gold:1\n", "n,housing,N,,ghost,d,1,,stat:nothing:5\n", "");
        assertNotNull(com.quackers29.businesscraft.production.ProductionRegistry.get("bad"));
        assertNotNull(com.quackers29.businesscraft.production.UpgradeRegistry.get("n"));
    }

    // --- economy step 2a: input:/output: effects, biomes.csv, biome: requirements ---

    @Test
    void recipeFactorsMustNameARecipeOrGroupAndAResourceItUses() throws Exception {
        List<String> w = loadAndValidate("mill,Mill,1,wood:1,,food:1,crafting\n",
                "a,c,A,,,d,0,,input:#crafting:wood:0.5\n"
                        + "b,c,B,,,d,0,,input:#mining:wood:0.5\n"
                        + "c,c,C,,,d,0,,output:mill:wood:2\n", "");

        assertFalse(w.stream().anyMatch(l -> l.contains("[a]")), w.toString());
        assertOneWarningContaining(w, "upgrades.csv", "[b]", "'#mining' is not a recipe or #group");
        assertOneWarningContaining(w, "upgrades.csv", "[c]", "'wood' is not an output");
    }

    @Test
    void biomeEffectsAreChecked() throws Exception {
        env.writeCsv("biomes.csv", "biome_ids,display_name,effects\nminecraft:plains,Plains,input:#nothing:wu:2\n");
        List<String> w = loadAndValidate("r,R,1,,,food:1\n", "", "");

        assertOneWarningContaining(w, "biomes.csv", "[Plains]", "'#nothing' is not a recipe or #group");
    }

    @Test
    void biomeRequirementsMustBeABiomeIdOrTag() throws Exception {
        List<String> w = loadAndValidate("r,R,1,,,food:1\n",
                "ok,c,Ok,,biome:#minecraft:is_mountain,d,0,,stat:pop_cap:1\n"
                        + "bad,c,Bad,,biome:,d,0,,stat:pop_cap:1\n", "");

        assertFalse(w.stream().anyMatch(l -> l.contains("[ok]")), w.toString());
        assertOneWarningContaining(w, "upgrades.csv", "[bad]", "biome:<biome id or #tag>");
    }
}
