package com.quackers29.businesscraft.debug.production;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The report's hard checks catch what they are meant to, and pass a consistent run. */
class ProductionReportTest {
    @TempDir
    Path temp;

    private final List<String> rows = new ArrayList<>();

    @Test
    void aConsistentRunPassesEveryCheck() throws Exception {
        snapshot(0, "A", "a", "money=100", "money:1000", "");
        recipe(10, "A", "a", "taxes", "", "money:5");
        research(20, "A", "a", "cap_upgrade", "money:3");
        snapshot(1000, "A", "a", "money=102", "money:1000", "");

        ProductionReport.Result result = write();

        assertTrue(result.allPassed(), result.failures().toString());
        assertTrue(Files.readString(result.report()).contains("## Hard checks"));
        assertTrue(Files.exists(result.timeSeries()));
        assertTrue(Files.exists(result.contracts()));
    }

    @Test
    void moneyThatAppearsFromNowhereFails() throws Exception {
        snapshot(0, "A", "a", "money=100", "money:1000", "");
        recipe(10, "A", "a", "taxes", "", "money:5");
        snapshot(1000, "A", "a", "money=150", "money:1000", "");

        assertFailed(write(), "money_reconciles");
    }

    @Test
    void moneyInEscrowStillCounts() throws Exception {
        snapshot(0, "A", "a", "money=100", "money:1000", "");
        snapshot(1000, "A", "a", "money=60", "money:1000", "money:40");

        assertTrue(write().allPassed());
    }

    @Test
    void aSaleMovesMoneyFromBuyerToSeller() throws Exception {
        snapshot(0, "Seller", "s", "money=0", "money:1000", "");
        snapshot(0, "Buyer", "b", "money=100", "money:1000", "");
        contract(50, "Buyer", "b", ProductionEvent.CONTRACT_WON, "c1", "food", 10, "2", "s", "Seller");
        contract(60, "Buyer", "b", ProductionEvent.CONTRACT_COURIER_FEE_PAID, "c1", "money", 4, "1", "s", "Seller");
        snapshot(1000, "Seller", "s", "money=20", "money:1000", "");
        snapshot(1000, "Buyer", "b", "money=76", "money:1000", "");

        assertTrue(write().allPassed());
    }

    @Test
    void deliveryAtTheAskingPriceInsteadOfTheWinningBidFails() throws Exception {
        contract(50, "Buyer", "b", ProductionEvent.CONTRACT_WON, "c1", "food", 10, "2", "s", "Seller");
        contract(90, "Buyer", "b", ProductionEvent.CONTRACT_DELIVERED, "c1", "food", 10, "0.5", "s", "Seller");

        assertFailed(write(), "contract_prices_agree");
    }

    @Test
    void stockOverItsCapFailsUnlessAContractBroughtItIn() throws Exception {
        snapshot(0, "A", "a", "food=120", "food:100", "");
        assertFailed(write(), "stock_within_cap");

        rows.clear();
        contract(5, "A", "a", ProductionEvent.CONTRACT_DELIVERED, "c1", "food", 50, "1", "s", "Seller");
        snapshot(10, "A", "a", "food=120", "food:100", "");
        ProductionReport.Result result = write();
        assertTrue(result.checks().stream().filter(c -> c.name().equals("stock_within_cap")).allMatch(
                ProductionReport.Check::passed));
    }

    @Test
    void negativeStockAndPopulationOverCapFail() throws Exception {
        rows.add(row(5, "A", "a", ProductionEvent.STATE_SNAPSHOT, "a",
                "caps=food:100;pop=9;pop_cap=5;wu=1;wu_cap=1;happiness=50", "food=-1;pop=9"));
        ProductionReport.Result result = write();
        assertFailed(result, "no_negative_stock");
        assertFailed(result, "population_within_cap");
    }

    private static void assertFailed(ProductionReport.Result result, String check) {
        assertFalse(result.checks().stream().filter(c -> c.name().equals(check)).findFirst().orElseThrow().passed(),
                check + " should fail");
    }

    private ProductionReport.Result write() throws Exception {
        Path events = temp.resolve("production-events-x.csv");
        List<String> lines = new ArrayList<>();
        lines.add(Csv.row(ProductionEventLog.COLUMNS.toArray(String[]::new)));
        lines.addAll(rows);
        Files.write(events, lines);
        return ProductionReport.write(events, temp.resolve("production-report-x.md"), List.of(), 0, 0);
    }

    private void snapshot(long tick, String town, String id, String stock, String caps, String escrow) {
        rows.add(row(tick, town, id, ProductionEvent.STATE_SNAPSHOT, id,
                "caps=" + caps + ";escrow=" + escrow + ";happiness=50;pop=5;pop_cap=10;wu=1;wu_cap=10", stock));
    }

    private void recipe(long tick, String town, String id, String recipe, String inputs, String outputs) {
        rows.add(row(tick, town, id, ProductionEvent.RECIPE_COMPLETED, recipe,
                "inputs=" + inputs + ";outputs=" + outputs, ""));
    }

    private void research(long tick, String town, String id, String node, String cost) {
        rows.add(row(tick, town, id, ProductionEvent.RESEARCH_STARTED, node, "cost=" + cost + ";level=1", ""));
    }

    private void contract(long tick, String town, String id, String type, String contract, String resource,
            long quantity, String perUnit, String counterpartId, String counterpart) {
        double total = Double.parseDouble(perUnit) * quantity;
        rows.add(row(tick, town, id, type, contract, "counterpart=" + counterpart + ";counterpart_id=" + counterpartId
                + ";price_per_unit=" + perUnit + ";price_total=" + Detail.number(total) + ";quantity=" + quantity
                + ";resource=" + resource, ""));
    }

    private static String row(long tick, String town, String id, String type, String subject, String details,
            String stock) {
        return Csv.row("2026-01-01T00:00:00.000Z", Long.toString(tick), town, id, type, subject, "", details, stock);
    }

    @Test
    void productionHoursFollowTheTimeScale() throws Exception {
        rows.add(row(0, "", "", ProductionEvent.RUN_INFO, "run", "time_scale=20", ""));
        snapshot(3600, "A", "a", "money=0", "money:10", "");
        String report = Files.readString(write().report());
        assertTrue(report.contains("| Production-hours | 1 |"), report);
        assertEquals(1.0, 3600 * 20 / ProductionReport.TICKS_PER_PRODUCTION_HOUR);
    }
}
