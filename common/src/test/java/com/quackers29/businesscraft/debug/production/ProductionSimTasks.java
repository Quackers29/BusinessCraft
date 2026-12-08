package com.quackers29.businesscraft.debug.production;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Entry points of the {@code productionSim} and {@code productionSimCompare} Gradle tasks. They only run
 * when a task sets {@value #TASK_PROPERTY}, so {@code :common:test} skips them.
 */
class ProductionSimTasks {
    static final String TASK_PROPERTY = "businesscraft.productionSim.task";

    /**
     * One run checked against its baseline; or, by property, several seeds ({@code .seeds=29,30,31} or
     * {@code 29..33}), a sweep ({@code .sweep=key=v1~v2}) or every profile ({@code .profile=all}).
     */
    @Test
    void run() throws Exception {
        assumeTrue("run".equals(System.getProperty(TASK_PROPERTY)), "only for the productionSim task");
        String profile = System.getProperty(ProductionSimulation.PROFILE_PROPERTY, "");
        boolean all = ProductionSimSuite.ALL_PROFILES.equalsIgnoreCase(profile.trim());
        if (all) {
            System.clearProperty(ProductionSimulation.PROFILE_PROPERTY);
        }
        ProductionSimulation.Request request = ProductionSimulation.Request.fromProperties();
        List<Long> seeds = ProductionSimSuite.parseSeeds(System.getProperty(ProductionSimSuite.SEEDS_PROPERTY));
        String sweep = System.getProperty(ProductionSimSuite.SWEEP_PROPERTY, "");

        ProductionSimSuite.Outcome outcome;
        if (all) {
            outcome = ProductionSimSuite.profiles(request);
        } else if (!sweep.isBlank()) {
            Map.Entry<String, List<String>> parsed = ProductionSimSuite.parseSweep(sweep);
            outcome = ProductionSimSuite.sweep(request, parsed.getKey(), parsed.getValue());
        } else if (seeds.size() > 1) {
            outcome = ProductionSimSuite.seeds(request, seeds);
        } else {
            if (seeds.size() == 1) {
                request = request.withSeed(seeds.get(0));
            }
            String dir = System.getProperty(ProductionSimSuite.BASELINE_DIR_PROPERTY);
            outcome = ProductionSimSuite.runWithBaseline(request, dir == null ? null : Path.of(dir),
                    Boolean.getBoolean(ProductionSimSuite.UPDATE_BASELINE_PROPERTY), false);
        }
        outcome.tables().forEach(t -> System.out.println("Production table: " + t.toAbsolutePath()));
        assertTrue(outcome.passed(), () -> String.join("\n", outcome.failures()));
    }

    @Test
    void compare() throws Exception {
        assumeTrue("compare".equals(System.getProperty(TASK_PROPERTY)), "only for the productionSimCompare task");
        String before = System.getProperty(ProductionSimSuite.BEFORE_PROPERTY);
        String after = System.getProperty(ProductionSimSuite.AFTER_PROPERTY);
        assertTrue(before != null && after != null, "set -D" + ProductionSimSuite.BEFORE_PROPERTY + " and -D"
                + ProductionSimSuite.AFTER_PROPERTY + " to two run directories or metrics files");
        Path out = ProductionSimSuite.compare(Path.of(before), Path.of(after));
        System.out.println("Production comparison: " + out.toAbsolutePath());
        System.out.println(java.nio.file.Files.readString(out));
    }

    @Test
    void viewer() throws Exception {
        assumeTrue("viewer".equals(System.getProperty(TASK_PROPERTY)), "only for the productionViewer task");
        String events = System.getProperty("businesscraft.productionSim.events");
        assertTrue(events != null && java.nio.file.Files.isRegularFile(Path.of(events)),
                "set -Dbusinesscraft.productionSim.events to a production-events-*.csv");
        Path html = ProductionHtmlViewer.writeFor(Path.of(events));
        System.out.println("Production viewer: " + html.toAbsolutePath());
    }
}
