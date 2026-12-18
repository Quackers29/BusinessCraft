package com.quackers29.businesscraft.debug.production;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Baselines, comparisons and tables built from metrics files. */
class ProductionMetricsTest {
    @TempDir
    Path temp;

    @Test
    void sharesUsePercentagePointsEvenWhenTheDefaultAbsoluteWindowWouldHideACollapse() throws Exception {
        Path file = temp.resolve("shares.csv");
        var before = Map.of("land.specialised_share", 0.83, "blocked.mill.stocked", 0.0);
        ProductionMetrics.writeBaseline(file, before, "shares");
        var baseline = ProductionMetrics.readBaseline(file);
        assertTrue(ProductionMetrics.drift(Map.of("land.specialised_share", 0.84,
                "blocked.mill.stocked", 0.01), baseline).isEmpty());
        assertEquals(2, ProductionMetrics.drift(Map.of("land.specialised_share", 0.0,
                "blocked.mill.stocked", 0.25), baseline).size());
        assertTrue(!ProductionMetrics.withinTolerance(Double.POSITIVE_INFINITY, 0, 5, 1));
    }

    @Test
    void aBaselineAcceptsSmallChangesAndFlagsLargeOnes() throws Exception {
        Path file = temp.resolve("b.csv");
        ProductionMetrics.writeBaseline(file, Map.of("pop.end_total", 1000.0, "contracts.listed", 10.0,
                "perf.wall_seconds", 3.0), "test");
        Map<String, ProductionMetrics.Tolerance> baseline = ProductionMetrics.readBaseline(file);

        assertTrue(!baseline.containsKey("perf.wall_seconds"), "machine-dependent metrics are not baselined");
        assertEquals(List.of(), ProductionMetrics.drift(Map.of("pop.end_total", 1040.0, "contracts.listed", 11.0,
                "perf.wall_seconds", 90.0), baseline));

        List<String> drift = ProductionMetrics.drift(Map.of("pop.end_total", 1100.0, "research.bought", 3.0),
                baseline);
        assertEquals(3, drift.size(), drift.toString());
        assertTrue(drift.get(0).startsWith("contracts.listed: in the baseline"), drift.toString());
        assertTrue(drift.get(1).startsWith("pop.end_total: 1000 -> 1100 (+10%)"), drift.toString());
        assertTrue(drift.get(2).startsWith("research.bought: new"), drift.toString());
    }

    @Test
    void diagnosticCountsAreShownButNeverGated() throws Exception {
        Path file = temp.resolve("d.csv");
        ProductionMetrics.writeBaseline(file, Map.of("pop.end_total", 100.0, "warnings.count", 2.0,
                "run.events_rows", 500.0, "run.rows.recipe_completed", 400.0, "run.max_open_contracts", 5.0), "test");
        Map<String, ProductionMetrics.Tolerance> baseline = ProductionMetrics.readBaseline(file);

        assertTrue(baseline.containsKey("run.max_open_contracts"), "other run metrics stay baselined");
        assertTrue(!baseline.containsKey("warnings.count") && !baseline.containsKey("run.events_rows")
                && !baseline.containsKey("run.rows.recipe_completed"), baseline.keySet().toString());
        assertEquals(List.of(), ProductionMetrics.drift(Map.of("pop.end_total", 100.0, "run.max_open_contracts", 5.0,
                "warnings.count", 9.0, "run.events_rows", 9000.0, "run.rows.recipe_completed", 1.0), baseline));

        String md = ProductionMetrics.compareMarkdown("a", Map.of("warnings.count", 1.0),
                "b", Map.of("warnings.count", 5.0));
        assertTrue(md.contains("`warnings.count`") && md.contains("0 metrics moved beyond"), md);
    }

    @Test
    void rewritingABaselineKeepsHandEditedTolerances() throws Exception {
        Path file = temp.resolve("b.csv");
        Files.writeString(file, "metric,value,tolerance_pct,tolerance_abs\npop.end_total,1000,50,0\n");
        ProductionMetrics.writeBaseline(file, Map.of("pop.end_total", 1200.0, "x", 1.0), "test");

        Map<String, ProductionMetrics.Tolerance> baseline = ProductionMetrics.readBaseline(file);
        assertEquals(new ProductionMetrics.Tolerance(1200, 50, 0), baseline.get("pop.end_total"));
        assertEquals(new ProductionMetrics.Tolerance(1, ProductionMetrics.DEFAULT_TOLERANCE_PCT,
                ProductionMetrics.DEFAULT_TOLERANCE_ABS), baseline.get("x"));
    }

    @Test
    void aComparisonPutsChangesBeyondToleranceFirst() {
        String md = ProductionMetrics.compareMarkdown("a", Map.of("same", 1.0, "small", 100.0, "big", 10.0),
                "b", Map.of("same", 1.0, "small", 101.0, "big", 20.0, "new", 2.0));

        assertTrue(md.contains("2 metrics moved beyond"), md);
        assertTrue(md.indexOf("`big`") < md.indexOf("`small`"), md);
        assertTrue(md.contains("| `big` | 10 | 20 | +10 | +100% | **yes** |"), md);
        assertTrue(md.contains("1 unchanged"), md);
    }

    @Test
    void aSeedTableShowsMedianAndSpread() {
        Map<String, Map<String, Double>> runs = new LinkedHashMap<>();
        runs.put("seed 1", Map.of("pop", 100.0));
        runs.put("seed 2", Map.of("pop", 110.0));
        runs.put("seed 3", Map.of("pop", 90.0));

        String md = ProductionMetrics.tableMarkdown("t", "n", runs, true);

        assertTrue(md.contains("| `pop` | 100 | 110 | 90 | 100 | 90 | 110 | 20.0% |"), md);
    }

    @Test
    void aSweepTableLeavesOutRowsThatNeverChange() {
        Map<String, Map<String, Double>> runs = new LinkedHashMap<>();
        runs.put("0.5", Map.of("money", 50.0, "towns", 9.0));
        runs.put("1", Map.of("money", 100.0, "towns", 9.0));

        String md = ProductionMetrics.tableMarkdown("t", "n", runs, false);

        assertTrue(md.contains("| `money` | 50 | 100 |"), md);
        assertTrue(!md.contains("`towns`"), md);
    }

    @Test
    void seedsAndSweepsParse() {
        assertEquals(List.of(29L, 30L, 31L, 40L), ProductionSimSuite.parseSeeds("29..31, 40"));
        Map.Entry<String, List<String>> sweep = ProductionSimSuite.parseSweep(
                "csv:productions.csv:taxes:outputs=money:0.5*pop~money:1*pop");
        assertEquals("csv:productions.csv:taxes:outputs", sweep.getKey());
        assertEquals(List.of("money:0.5*pop", "money:1*pop"), sweep.getValue());
    }
}
