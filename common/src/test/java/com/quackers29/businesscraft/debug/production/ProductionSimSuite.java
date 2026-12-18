package com.quackers29.businesscraft.debug.production;

import com.quackers29.businesscraft.client.showcase.ShowcaseProductionLayout;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What {@code productionSim} and {@code productionSimCompare} do with a {@link ProductionSimulation}: one
 * run checked against its saved baseline, several seeds side by side, a sweep of one setting, every
 * profile, or a comparison of two finished runs. Each writes a markdown table next to the runs.
 */
public final class ProductionSimSuite {
    public static final String SEEDS_PROPERTY = "businesscraft.productionSim.seeds";
    public static final String SWEEP_PROPERTY = "businesscraft.productionSim.sweep";
    public static final String BASELINE_DIR_PROPERTY = "businesscraft.productionSim.baselineDir";
    public static final String UPDATE_BASELINE_PROPERTY = "businesscraft.productionSim.updateBaseline";
    public static final String BEFORE_PROPERTY = "businesscraft.productionSim.before";
    public static final String AFTER_PROPERTY = "businesscraft.productionSim.after";
    /** Profile value that runs every profile. */
    public static final String ALL_PROFILES = "all";
    /** Separates sweep values, which may themselves hold {@code ,}, {@code ;} or {@code |}. */
    public static final String SWEEP_SEPARATOR = "~";

    private ProductionSimSuite() {
    }

    /** One run's outcome: what failed, and where the files are. */
    public record Outcome(List<String> failures, List<Path> tables) {
        public boolean passed() {
            return failures.isEmpty();
        }
    }

    // ---- single run with baseline ----------------------------------------------------------------

    public static Path baselineFile(Path dir, ProductionSimulation.Request request) {
        String suffix = "";
        int spacing = request.profile() == ProductionSimulation.Profile.WIDE
                ? ProductionSimulation.WIDE_SPACING : ShowcaseProductionLayout.SPACING;
        if (request.effectiveSpacing() != spacing) {
            suffix += "-spacing" + request.effectiveSpacing();
        }
        if (request.reloadAtHours() != request.productionHours() / 2) {
            suffix += "-reload" + Double.toString(request.reloadAtHours());
        }
        if (!request.overrides().isEmpty()) {
            suffix += "-" + java.util.UUID.nameUUIDFromBytes(new java.util.TreeMap<>(request.overrides())
                    .toString().getBytes(StandardCharsets.UTF_8));
        }
        return dir.resolve(request.profile().id() + "-" + Detail.number(request.productionHours()) + "h-t"
                + Detail.number(request.timeScale()) + "-s" + request.seed() + suffix + ".csv");
    }

    /**
     * Runs {@code request}; fails on a hard check, and on drift from the saved baseline when there is one.
     * With {@code update} the run becomes the baseline instead.
     */
    public static Outcome runWithBaseline(ProductionSimulation.Request request, Path baselineDir, boolean update,
            boolean requireBaseline) throws IOException {
        ProductionSimulation.Result result = ProductionSimulation.run(request);
        List<String> failures = new ArrayList<>();
        result.report().failures().forEach(c -> failures.add("hard check " + c.name() + ": " + c.detail()));
        List<Path> tables = new ArrayList<>(List.of(result.report().report()));
        if (baselineDir == null) {
            return new Outcome(failures, tables);
        }
        Path baseline = baselineFile(baselineDir, request);
        if (update) {
            if (!failures.isEmpty()) {
                return new Outcome(failures, tables);
            }
            ProductionMetrics.writeBaseline(baseline, result.report().metrics(), describe(request));
            System.out.println("Production baseline written: " + baseline.toAbsolutePath());
            return new Outcome(failures, tables);
        }
        if (!Files.exists(baseline)) {
            if (requireBaseline) {
                failures.add("no baseline at " + baseline + "; run with -D" + UPDATE_BASELINE_PROPERTY + "=true");
            }
            return new Outcome(failures, tables);
        }
        Map<String, ProductionMetrics.Tolerance> saved = ProductionMetrics.readBaseline(baseline);
        Map<String, Double> savedValues = new LinkedHashMap<>();
        saved.forEach((k, v) -> savedValues.put(k, v.value()));
        Path compare = request.outputDir().resolve("production-baseline-compare.md");
        Files.writeString(compare, ProductionMetrics.compareMarkdown(baseline.getFileName().toString(), savedValues,
                result.report().metricsFile().getFileName().toString(), result.report().metrics()),
                StandardCharsets.UTF_8);
        tables.add(compare);
        List<String> drift = ProductionMetrics.drift(result.report().metrics(), saved);
        if (!drift.isEmpty()) {
            failures.add("drift from baseline " + baseline.getFileName() + " (" + drift.size() + "): "
                    + String.join("; ", drift.subList(0, Math.min(12, drift.size())))
                    + (drift.size() > 12 ? "; ..." : "") + ". If intended, rerun with -D" + UPDATE_BASELINE_PROPERTY
                    + "=true and commit the baseline. Table: " + compare.toAbsolutePath());
        }
        return new Outcome(failures, tables);
    }

    private static String describe(ProductionSimulation.Request r) {
        return r.profile().id() + " profile, " + Detail.number(r.productionHours()) + " production-hours at time scale "
                + Detail.number(r.timeScale()) + ", seed " + r.seed() + ", spacing " + r.effectiveSpacing()
                + (r.reloadAtHours() > 0 ? ", saved and reloaded at hour " + Detail.number(r.reloadAtHours()) : "");
    }

    // ---- many runs -------------------------------------------------------------------------------

    /** The same run under each seed; every hard check must pass in each. */
    public static Outcome seeds(ProductionSimulation.Request request, List<Long> seeds) throws IOException {
        Map<String, Map<String, Double>> runs = new LinkedHashMap<>();
        List<String> failures = new ArrayList<>();
        for (long seed : seeds) {
            ProductionSimulation.Result result = ProductionSimulation.run(request.withSeed(seed)
                    .withOutputDir(request.outputDir().resolve("seed-" + seed)));
            runs.put("seed " + seed, result.report().metrics());
            result.report().failures().forEach(c -> failures.add("seed " + seed + ": " + c.name() + ": " + c.detail()));
        }
        Path table = request.outputDir().resolve("production-seeds.md");
        Files.writeString(table, ProductionMetrics.tableMarkdown("Production seeds",
                "Same run under " + seeds.size() + " seeds. *Spread* is (max - min) / median: large spreads are "
                        + "luck, small ones are the economy.", runs, true), StandardCharsets.UTF_8);
        return new Outcome(failures, List.of(table));
    }

    /** The same run with one setting at each value; rows that never change are left out. */
    public static Outcome sweep(ProductionSimulation.Request request, String key, List<String> values)
            throws IOException {
        Map<String, Map<String, Double>> runs = new LinkedHashMap<>();
        List<String> failures = new ArrayList<>();
        for (int i = 0; i < values.size(); i++) {
            String value = values.get(i);
            Map<String, String> overrides = new LinkedHashMap<>(request.overrides());
            overrides.put(key, value);
            ProductionSimulation.Result result = ProductionSimulation.run(request.withOverrides(overrides)
                    .withOutputDir(request.outputDir().resolve("sweep-" + (i + 1))));
            runs.put(value, result.report().metrics());
            result.report().failures().forEach(c -> failures.add(value + ": " + c.name() + ": " + c.detail()));
        }
        Path table = request.outputDir().resolve("production-sweep.md");
        Files.writeString(table, ProductionMetrics.tableMarkdown("Production sweep: `" + key + "`",
                "One column per value; metrics equal in every column are left out.", runs, false),
                StandardCharsets.UTF_8);
        return new Outcome(failures, List.of(table));
    }

    /** Every profile, side by side. */
    public static Outcome profiles(ProductionSimulation.Request request) throws IOException {
        Map<String, Map<String, Double>> runs = new LinkedHashMap<>();
        List<String> failures = new ArrayList<>();
        for (ProductionSimulation.Profile profile : ProductionSimulation.Profile.values()) {
            ProductionSimulation.Result result = ProductionSimulation.run(request.withProfile(profile)
                    .withOutputDir(request.outputDir().resolve("profile-" + profile.id())));
            runs.put(profile.id(), result.report().metrics());
            result.report().failures().forEach(c -> failures.add(profile.id() + ": " + c.name() + ": " + c.detail()));
        }
        Path table = request.outputDir().resolve("production-profiles.md");
        Files.writeString(table, ProductionMetrics.tableMarkdown("Production profiles",
                "One column per profile; metrics equal in every column are left out.", runs, false),
                StandardCharsets.UTF_8);
        return new Outcome(failures, List.of(table));
    }

    // ---- compare ---------------------------------------------------------------------------------

    /** Compares two finished runs (metrics files, or the directories holding them). */
    public static Path compare(Path before, Path after) throws IOException {
        Path beforeFile = ProductionMetrics.find(before);
        Path afterFile = ProductionMetrics.find(after);
        Path out = (Files.isDirectory(after) ? after : afterFile.getParent()).resolve("production-compare.md");
        Files.writeString(out, ProductionMetrics.compareMarkdown(beforeFile.toString(),
                ProductionMetrics.read(beforeFile), afterFile.toString(), ProductionMetrics.read(afterFile)),
                StandardCharsets.UTF_8);
        return out;
    }

    // ---- property parsing ------------------------------------------------------------------------

    static List<Long> parseSeeds(String raw) {
        List<Long> out = new ArrayList<>();
        if (raw == null || raw.isBlank()) {
            return out;
        }
        for (String part : raw.split(",")) {
            String p = part.trim();
            if (p.contains("..")) {
                long from = Long.parseLong(p.substring(0, p.indexOf("..")).trim());
                long to = Long.parseLong(p.substring(p.indexOf("..") + 2).trim());
                for (long s = from; s <= to; s++) {
                    out.add(s);
                }
            } else if (!p.isEmpty()) {
                out.add(Long.parseLong(p));
            }
        }
        return out;
    }

    /** {@code key=value1~value2~...}; the key is an override key of {@link SimOverrides}. */
    static Map.Entry<String, List<String>> parseSweep(String raw) {
        int eq = raw.indexOf('=');
        if (eq <= 0) {
            throw new IllegalArgumentException("Sweep needs key=value1" + SWEEP_SEPARATOR + "value2, got " + raw);
        }
        List<String> values = new ArrayList<>();
        for (String v : raw.substring(eq + 1).split(java.util.regex.Pattern.quote(SWEEP_SEPARATOR))) {
            if (!v.isBlank()) {
                values.add(v.trim());
            }
        }
        return Map.entry(raw.substring(0, eq).trim(), values);
    }
}
