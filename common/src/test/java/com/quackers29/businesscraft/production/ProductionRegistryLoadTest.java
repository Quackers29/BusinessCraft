package com.quackers29.businesscraft.production;

import com.quackers29.businesscraft.config.ValidationReport;
import com.quackers29.businesscraft.data.parsers.Condition;
import com.quackers29.businesscraft.data.parsers.DataParser.ResourceAmount;
import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.testutil.ProductionTestEnv;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** ProductionRegistry.load(): install of the bundled file, the typed columns and the header check. */
class ProductionRegistryLoadTest {

    private static final String HEADER = "prod_id,display_name,base_cycle_time_minutes,inputs,conditions,outputs\n";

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

    private ProductionRecipe loadOne(String row, String id) throws Exception {
        env.writeCsv("productions.csv", HEADER + row + "\n");
        ProductionRegistry.load();
        ProductionRecipe r = ProductionRegistry.get(id);
        assertNotNull(r, id);
        return r;
    }

    @Test
    void missingFile_installsBundledNineRecipes() {
        ProductionRegistry.load();

        assertTrue(Files.exists(env.businesscraftDir().resolve("productions.csv")));
        assertEquals(9, ProductionRegistry.getAll().size());
        assertNotNull(ProductionRegistry.get("tourism"));
        assertNull(ProductionRegistry.get("basic_farming"));

        boolean growthStopsAtCap = ProductionRegistry.get("population_growth").getConditions().stream()
                .anyMatch(c -> c.getTarget().equals("pop") && "<".equals(c.getOperator())
                        && "pop_cap".equals(c.getValue()));
        assertTrue(growthStopsAtCap, "population growth is gated on pop < pop_cap");
        boolean borderStopsWhenRoom = ProductionRegistry.get("border_expansion_production").getConditions().stream()
                .anyMatch(c -> c.getTarget().equals("crowding") && ">".equals(c.getOperator())
                        && "1".equals(c.getValue()));
        assertTrue(borderStopsWhenRoom, "expand border is gated on crowding > 1");
    }

    @Test
    void existingFile_isNotOverwritten() throws Exception {
        String custom = HEADER + "only,Only,1,,,food:1\n";
        env.writeCsv("productions.csv", custom);

        ProductionRegistry.load();

        assertEquals(custom, Files.readString(env.businesscraftDir().resolve("productions.csv")));
        assertEquals(1, ProductionRegistry.getAll().size());
    }

    @Test
    void simpleRecipe_resourceInputsAndOutputs() throws Exception {
        ProductionRecipe r = loadOne("sawmill,Sawmill,0.5,wood:4,,planks:16", "sawmill");

        assertEquals("Sawmill", r.getDisplayName());
        assertEquals(0.5f, r.getBaseCycleTimeMinutes(), 1e-6f);
        assertEquals(1, r.getInputs().size());
        assertEquals("wood", r.getInputs().get(0).resourceId);
        assertEquals(4f, r.getInputs().get(0).amount, 1e-6f);
        assertEquals("planks", r.getOutputs().get(0).resourceId);
        assertEquals(16f, r.getOutputs().get(0).amount, 1e-6f);
        assertTrue(r.getConditions().isEmpty());
    }

    @Test
    void conditionsColumn_isReadSeparatelyFromInputs() throws Exception {
        ProductionRecipe r = loadOne("growth,Growth,0.6,wood:25,happiness>60;surplus:food;pop<pop_cap,pop:1", "growth");

        assertEquals(List.of("wood"), r.getInputs().stream().map(a -> a.resourceId).toList());
        List<Condition> c = r.getConditions();
        assertEquals(3, c.size());
        assertEquals("happiness", c.get(0).getTarget());
        assertEquals(">", c.get(0).getOperator());
        assertEquals("60", c.get(0).getValue());
        assertEquals("surplus", c.get(1).getTarget());
        assertEquals("food", c.get(1).getValue());
        assertEquals("pop", c.get(2).getTarget());
        assertEquals("<", c.get(2).getOperator());
        assertEquals("pop_cap", c.get(2).getValue());
    }

    @Test
    void popInInputs_isAConsumedCost_notACondition() throws Exception {
        ProductionRecipe r = loadOne("draft,Draft,1,pop:5,,wu:1", "draft");

        assertEquals("pop", r.getInputs().get(0).resourceId);
        assertTrue(r.getConditions().isEmpty());
    }

    @Test
    void oldStyleTokens_skipTheRowWithAnError_soNoRecipeRunsWithoutItsCondition() throws Exception {
        env.writeCsv("productions.csv", HEADER
                + "a,A,1,wood:25;wood:>min,,planks:1\n"
                + "b,B,1,wood:25;min,,planks:1\n"
                + "c,C,1,,happiness:>60,pop:1\n"
                + "d,D,1,,happiness>60:x,pop:1\n"
                + "ok,Ok,1,wood:25,wood>min,planks:1\n");
        ValidationReport.reset();

        ProductionRegistry.load();

        assertEquals(1, ProductionRegistry.getAll().size());
        assertEquals(4, ValidationReport.current().errors().size(), ValidationReport.current().lines().toString());
    }

    @Test
    void oldFiveColumnFile_loadsNothingAndSaysToDeleteIt() throws Exception {
        env.writeCsv("productions.csv", "prod_id,display_name,base_cycle_time_minutes,inputs,outputs\n"
                + "farm,Farm,1,,food:1\n");
        ValidationReport.reset();

        ProductionRegistry.load();

        assertTrue(ProductionRegistry.getAll().isEmpty());
        assertEquals(1, ValidationReport.current().errors().size());
        assertTrue(ValidationReport.current().lines().get(0).contains("to regenerate the bundled default"));
    }

    @Test
    void headerWithBomAndTrailingCommas_isAccepted() throws Exception {
        env.writeCsv("productions.csv", "\uFEFF" + HEADER.trim() + ",,\nfarm,Farm,1,,,food:1,,\n");
        ValidationReport.reset();

        ProductionRegistry.load();

        assertNotNull(ProductionRegistry.get("farm"));
        assertTrue(ValidationReport.current().isClean(), ValidationReport.current().lines().toString());
    }

    @Test
    void extraColumnFromAnUnquotedComma_isAnError() throws Exception {
        env.writeCsv("productions.csv", HEADER + "q,Mill, big,2,wood:1,,planks:2\n");
        ValidationReport.reset();

        ProductionRegistry.load();

        assertTrue(ProductionRegistry.getAll().isEmpty());
        assertTrue(ValidationReport.current().lines().get(0).contains("expected 6 columns, found 7"));
    }

    @Test
    void expressionAmounts_keepExpressionAndZeroNumericAmount() throws Exception {
        ProductionRecipe r = loadOne("tax,Tax,0.4,food:1*pop,,money:2*pop*happiness", "tax");

        ResourceAmount in = r.getInputs().get(0);
        assertEquals("1*pop", in.amountExpression);
        assertEquals(0f, in.amount, 1e-6f);
        assertEquals("2*pop*happiness", r.getOutputs().get(0).amountExpression);
    }

    @Test
    void outputAliases_populationAndTouristCount() throws Exception {
        ProductionRecipe r = loadOne("a,A,1,,,population:1;tourist_count:2", "a");
        assertEquals("pop", r.getOutputs().get(0).resourceId);
        assertEquals("tourist", r.getOutputs().get(1).resourceId);
    }

    @Test
    void multipleOutputs_andEmptyOutputsAllowed() throws Exception {
        env.writeCsv("productions.csv", HEADER + "two,Two,1,,,food:1;wood:2\neat,Eat,1,food:1,,\n");
        ProductionRegistry.load();
        assertEquals(2, ProductionRegistry.get("two").getOutputs().size());
        assertTrue(ProductionRegistry.get("eat").getOutputs().isEmpty());
        assertTrue(ValidationReport.current().isClean(), ValidationReport.current().lines().toString());
    }

    @Test
    void quotedDisplayNameWithComma_keepsColumnsAligned() throws Exception {
        ProductionRecipe r = loadOne("q,\"Mill, big\",2,wood:1,,planks:2", "q");
        assertEquals("Mill, big", r.getDisplayName());
        assertEquals(2f, r.getBaseCycleTimeMinutes(), 1e-6f);
        assertEquals("planks", r.getOutputs().get(0).resourceId);
    }

    @Test
    void commentAndBlankLinesSkipped_shortRowDroppedWithWarning() throws Exception {
        env.writeCsv("productions.csv", HEADER + "# note\n\nok,Ok,1,,,food:1\nshort,Short,1\n");
        ProductionRegistry.load();

        assertEquals(1, ProductionRegistry.getAll().size());
        assertEquals(1, ValidationReport.current().issues().size());
        assertTrue(ValidationReport.current().lines().get(0).contains("line 5"));
    }

    @Test
    void reload_replacesPreviousRecipes() throws Exception {
        env.writeCsv("productions.csv", HEADER + "one,One,1,,,food:1\n");
        ProductionRegistry.load();
        env.writeCsv("productions.csv", HEADER + "two,Two,1,,,food:1\n");
        ProductionRegistry.load();
        assertNull(ProductionRegistry.get("one"));
        assertNotNull(ProductionRegistry.get("two"));
    }

    @Test
    void estimatedValuesCalculatedFromLoadedRecipes() throws Exception {
        env.writeCsv("productions.csv", HEADER + "farm,Farm,2,,,food:4\n");
        ProductionRegistry.load();
        // effort = cycle / yield = 0.5 min per unit, price = 20 * effort
        assertEquals(0.5f, ProductionRegistry.getEffort("food"), 1e-6f);
        assertEquals(10f, ProductionRegistry.getEstimatedValue("food"), 1e-4f);
    }
}
