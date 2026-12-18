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
    void visitLogRejectsUnscheduledArrivalsAndShortFares() throws Exception {
        rows.add(row(0, "", "", ProductionEvent.RUN_INFO, "run",
                "source=live;routes=A>B;minimum_fare_distance=100", ""));
        snapshot(0, "A", "a", "money=0", "money:100", "");
        snapshot(0, "B", "b", "money=0", "money:100", "");
        rows.add(Csv.row("", "1", "A", "a", ProductionEvent.TOURIST_ARRIVAL, "b", "2",
                "distance=25;fare=1;credit=0", ""));
        var result = write();
        assertFailed(result, "tourist_routes");
        assertFailed(result, "tourist_fares");
    }

    @Test
    void aBatchCountsEachRiderButCreditsTheTownOnlyOnce() throws Exception {
        rows.add(row(0, "", "", ProductionEvent.RUN_INFO, "run",
                "network=CHAIN;source=headless;routes=A>B;minimum_fare_distance=100", ""));
        snapshot(0, "A", "a", "money=0", "money:100", "");
        snapshot(0, "B", "b", "money=5", "money:100", "");
        rows.add(Csv.row("", "1", "B", "b", ProductionEvent.TOURIST_ARRIVAL, "a", "3",
                "distance=500;fare=15;credit=1", ""));
        snapshot(100, "B", "b", "money=6", "money:100", "");
        var result = write();
        assertTrue(result.allPassed(), result.failures().toString());
        assertEquals(3, result.metrics().get("visits.route.A.B"));
        assertEquals(1500, result.metrics().get("visits.distance"));
        assertEquals(15, result.metrics().get("visits.fares"));
        assertEquals(1, result.metrics().get("visits.treasury"));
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

    @Test
    void stockThatDisappearsFails() throws Exception {
        snapshot(0, "A", "a", "food=100", "food:1000", "");
        recipe(10, "A", "a", "diet", "food:10", "");
        snapshot(1000, "A", "a", "food=80", "food:1000", "");

        assertFailed(write(), "stock_reconciles");
    }

    @Test
    void aWonAuctionMovesGoodsFromSellerToBuyer() throws Exception {
        snapshot(0, "Seller", "s", "food=40;money=0", "food:1000,money:1000", "food:10");
        snapshot(0, "Buyer", "b", "food=0;money=100", "food:1000,money:1000", "");
        contract(50, "Buyer", "b", ProductionEvent.CONTRACT_WON, "c1", "food", 10, "2", "s", "Seller");
        contract(90, "Buyer", "b", ProductionEvent.CONTRACT_DELIVERED, "c1", "food", 10, "2", "s", "Seller");
        snapshot(1000, "Seller", "s", "food=40;money=20", "food:1000,money:1000", "");
        snapshot(1000, "Buyer", "b", "food=10;money=80", "food:1000,money:1000", "");

        ProductionReport.Result result = write();
        assertTrue(result.allPassed(), result.failures().toString());

        rows.clear();
        snapshot(0, "Seller", "s", "food=40", "food:1000", "food:10");
        contract(50, "Buyer", "b", ProductionEvent.CONTRACT_WON, "c1", "food", 10, "2", "s", "Seller");
        snapshot(1000, "Seller", "s", "food=40", "food:1000", "food:10");
        assertFailed(write(), "stock_reconciles");
    }

    @Test
    void aPlayerTradeIsFollowed() throws Exception {
        snapshot(0, "A", "a", "wood=0;money=100", "wood:1000,money:1000", "");
        rows.add(row(10, "A", "a", ProductionEvent.PLAYER_TRADE, "wood", "delta=wood:64,money:-30", ""));
        snapshot(1000, "A", "a", "wood=64;money=70", "wood:1000,money:1000", "");

        ProductionReport.Result result = write();
        assertTrue(result.allPassed(), result.failures().toString());
        assertEquals(-30.0, result.metrics().get("town.A.money_end") - 100.0);
    }

    @Test
    void theReportNamesWhatHeldARecipeBack() throws Exception {
        snapshot(0, "A", "a", "food=0", "food:1000", "");
        rows.add(row(100, "A", "a", ProductionEvent.RECIPE_STALLED, "population_growth",
                "reason=condition:happiness>60", ""));
        snapshot(1000, "A", "a", "food=0", "food:1000", "");

        ProductionReport.Result result = write();
        String report = Files.readString(result.report());
        assertTrue(report.contains("## What holds each town back"));
        assertTrue(report.contains("`condition:happiness>60` 90.0%"), report);
        assertEquals(0.9, result.metrics().get("blocked.population_growth.condition:happiness>60"));
        assertTrue(result.warnings().stream().anyMatch(w -> w.contains("population growth held back")),
                result.warnings().toString());
        assertTrue(Files.exists(result.metricsFile()));
        assertEquals(result.metrics().get("run.events_rows"),
                ProductionMetrics.read(result.metricsFile()).get("run.events_rows"));
    }

    @Test
    void anAuctionSoldAgainAndAgainWithNoBuyerIsAWarning() throws Exception {
        for (int i = 0; i < ReportInsights.WARN_UNSOLD_RUN; i++) {
            String id = "c" + i;
            contract(10L * i, "A", "a", ProductionEvent.CONTRACT_LISTED, id, "food", 5, "1", "", "");
            contract(10L * i + 5, "A", "a", ProductionEvent.CONTRACT_EXPIRED, id, "food", 5, "1", "", "");
        }
        ProductionReport.Result result = write();

        assertEquals((double) ReportInsights.WARN_UNSOLD_RUN, result.metrics().get("market.food.longest_unsold_run"));
        assertEquals(1.0, result.metrics().get("market.food.unsold_share"));
        assertTrue(result.warnings().stream().anyMatch(w -> w.contains("times in a row with no sale")),
                result.warnings().toString());
        assertTrue(Files.readString(result.report()).contains("## Market health"));
    }

    @Test
    void anUnsoldRunFollowsListingTimeNotLogOrder() throws Exception {
        // Named in the log late, early, middle: by time it is unsold, sold, unsold, a longest run of 1
        contract(30, "A", "a", ProductionEvent.CONTRACT_LISTED, "late", "food", 5, "1", "", "");
        contract(35, "A", "a", ProductionEvent.CONTRACT_EXPIRED, "late", "food", 5, "1", "", "");
        contract(10, "A", "a", ProductionEvent.CONTRACT_LISTED, "early", "food", 5, "1", "", "");
        contract(15, "A", "a", ProductionEvent.CONTRACT_EXPIRED, "early", "food", 5, "1", "", "");
        contract(20, "A", "a", ProductionEvent.CONTRACT_LISTED, "middle", "food", 5, "1", "", "");
        contract(25, "B", "b", ProductionEvent.CONTRACT_WON, "middle", "food", 5, "1", "a", "A");

        assertEquals(1.0, write().metrics().get("market.food.longest_unsold_run"));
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
