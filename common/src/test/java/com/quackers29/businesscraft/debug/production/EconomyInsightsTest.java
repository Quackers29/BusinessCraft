package com.quackers29.businesscraft.debug.production;

import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.testutil.ProductionTestEnv;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The report's land and trade part: cheapest recipe by town, trade between lands, price spread, need tiers. */
class EconomyInsightsTest {
    @TempDir
    Path temp;

    private ProductionTestEnv env;
    private final List<String> rows = new ArrayList<>();

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @BeforeEach
    void setUp() throws Exception {
        env = ProductionTestEnv.install(temp.resolve("config"));
        env.loadBundledRegistries();
    }

    @AfterEach
    void tearDown() {
        env.close();
    }

    @Test
    void aTownSpecialisesWhenItSpendsMoreLabourOnItsEdgeThanOthers() throws Exception {
        town("Farm", "f", "minecraft:plains");
        town("Wood", "w", "minecraft:forest");
        town("Mid", "m", "minecraft:desert");
        // Farm: farming 1 WU a unit, woodcutting 4; Wood: the other way round; Mid: 2 and 2. Farm makes the
        // most food; Wood makes no more wood than the others
        for (int i = 0; i < 10; i++) {
            recipe(i, "Farm", "f", "farming", "wu:16", "food:16");
            recipe(i, "Wood", "w", "farming", "wu:32", "food:8");
            recipe(i, "Mid", "m", "farming", "wu:16", "food:8");
            recipe(i, "Farm", "f", "woodcutting", "wu:16", "wood:4");
            recipe(i, "Wood", "w", "woodcutting", "wu:4", "wood:4");
            recipe(i, "Mid", "m", "woodcutting", "wu:8", "wood:4");
        }
        ProductionReport.Model model = model();
        List<EconomyInsights.Edge> edges = EconomyInsights.edges(model);

        assertEquals("farming", edge(edges, "Farm").recipe());
        assertEquals("woodcutting", edge(edges, "Wood").recipe());
        assertTrue(edge(edges, "Farm").runsIt(), "160 food against a mean of 106.7");
        assertEquals(1.0, edge(edges, "Wood").unitsRatio(), 1e-6);
        assertTrue(!edge(edges, "Wood").runsIt());
        List<String> warnings = new ArrayList<>();
        EconomyInsights.warnings(model, new java.util.TreeMap<>(), warnings);
        assertTrue(warnings.stream().anyMatch(w -> w.startsWith("Wood: makes woodcutting at x0.429")), warnings.toString());
        assertTrue(warnings.stream().noneMatch(w -> w.startsWith("Farm:")), warnings.toString());
    }

    @Test
    void salesShowFlowsBetweenLandsPriceSpreadAndBoughtShare() throws Exception {
        town("Seller", "s", "minecraft:stony_peaks");
        town("Buyer", "b", "minecraft:plains");
        recipe(1, "Seller", "s", "iron_mining", "wu:4", "iron:4");
        recipe(1, "Buyer", "b", "farming", "wu:1", "food:16");
        sale("c1", "Seller", "s", "Buyer", "b", "iron", 4, "2");
        sale("c2", "Seller", "s", "Buyer", "b", "iron", 4, "3");
        sale("c3", "Seller", "s", "Buyer", "b", "iron", 4, "6");
        ProductionReport.Result result = write();
        String report = Files.readString(result.report());

        assertTrue(report.contains("| stony_peaks -> plains | 3 | 12 | iron 12 |"), report);
        assertTrue(report.contains("| iron | 3 | 2 | 3 | 6 | x3 |"), report);
        assertEquals(3.0, result.metrics().get("market.iron.price_spread"));
        assertEquals(1.0, result.metrics().get("trade.cross_land_share"));
        assertEquals(12 / 28.0 / 2, result.metrics().get("trade.bought_share_mean"), 1e-3, "Buyer 12/28, Seller 0");
    }

    @Test
    void needCyclesAreCountedByTier() throws Exception {
        town("A", "a", "minecraft:plains");
        recipe(1, "A", "a", "diet", "rations:10", "");
        recipe(2, "A", "a", "diet", "rations:10", "");
        recipe(3, "A", "a", "diet", "rations:10", "");
        recipe(4, "A", "a", "diet", "food:10", "");
        ProductionReport.Result result = write();

        assertEquals(0.75, result.metrics().get("needs.diet.rations_share"));
        assertEquals(0.25, result.metrics().get("needs.diet.food_share"));
        assertTrue(Files.readString(result.report()).contains("| diet | meals 0%, rations 75%, food 25% |"));
    }

    @Test
    void theTargetsAreWarned() throws Exception {
        town("A", "a", "minecraft:plains");
        town("B", "b", "minecraft:plains");
        snapshot(0, "A", "a", 20);
        snapshot(100, "A", "a", 10);
        for (int i = 0; i < 25; i++) {
            rows.add(row(i, "A", "a", ProductionEvent.CONTRACT_LISTED, "u" + i,
                    "price_per_unit=1;price_total=1;quantity=1;resource=food", ""));
        }
        List<String> warnings = write().warnings();

        assertTrue(warnings.contains("only 0 goods sold at auction (target 5)"), warnings.toString());
        assertTrue(warnings.contains("0% of 25 auctions sold (target over 35%)"), warnings.toString());
        assertTrue(warnings.contains("A: population ended at 10, below its start of 20"), warnings.toString());
    }

    private static EconomyInsights.Edge edge(List<EconomyInsights.Edge> edges, String town) {
        return edges.stream().filter(e -> e.town().equals(town)).findFirst().orElseThrow();
    }

    private ProductionReport.Model model() throws Exception {
        return ProductionReport.Model.read(events());
    }

    private ProductionReport.Result write() throws Exception {
        return ProductionReport.write(events(), temp.resolve("production-report-x.md"), List.of(), 0, 0);
    }

    private Path events() throws Exception {
        Path events = temp.resolve("production-events-x.csv");
        List<String> lines = new ArrayList<>();
        lines.add(Csv.row(ProductionEventLog.COLUMNS.toArray(String[]::new)));
        lines.addAll(rows);
        Files.write(events, lines);
        return events;
    }

    private void town(String name, String id, String biome) {
        rows.add(row(0, name, id, ProductionEvent.TOWN_CREATED, id, "biome=" + biome, ""));
    }

    private void snapshot(long tick, String town, String id, long pop) {
        rows.add(row(tick, town, id, ProductionEvent.STATE_SNAPSHOT, id,
                "caps=money:1000;escrow=;happiness=50;pop=" + pop + ";pop_cap=100;wu=1;wu_cap=10", "money=0"));
    }

    private void recipe(long tick, String town, String id, String recipe, String inputs, String outputs) {
        rows.add(row(tick, town, id, ProductionEvent.RECIPE_COMPLETED, recipe,
                "inputs=" + inputs + ";outputs=" + outputs, ""));
    }

    private void sale(String contract, String seller, String sellerId, String buyer, String buyerId, String resource,
            long quantity, String perUnit) {
        String total = Detail.number(Double.parseDouble(perUnit) * quantity);
        rows.add(row(10, seller, sellerId, ProductionEvent.CONTRACT_LISTED, contract, "price_per_unit=" + perUnit
                + ";price_total=" + total + ";quantity=" + quantity + ";resource=" + resource, ""));
        rows.add(row(20, buyer, buyerId, ProductionEvent.CONTRACT_WON, contract, "counterpart=" + seller
                + ";counterpart_id=" + sellerId + ";price_per_unit=" + perUnit + ";price_total=" + total
                + ";quantity=" + quantity + ";resource=" + resource, ""));
    }

    private static String row(long tick, String town, String id, String type, String subject, String details,
            String stock) {
        return Csv.row("2026-01-01T00:00:00.000Z", Long.toString(tick), town, id, type, subject, "", details, stock);
    }
}
