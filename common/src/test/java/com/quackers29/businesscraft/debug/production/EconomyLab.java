package com.quackers29.businesscraft.debug.production;

import com.quackers29.businesscraft.client.showcase.ProductionRailPlan;
import com.quackers29.businesscraft.config.DomainConfigs;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** One worker and one game bootstrap per matrix. Keep verbose evidence on disk. */
@EnabledIfSystemProperty(named = "lab.output", matches = ".+")
class EconomyLab {
    private static final String WORLDS = "26-none,120-none,120-hub,120-direct,26c-local,26c-direct,300-direct";
    private static final String OBJECTIVE = "delivery_share=1,stalls.material_share=-1,"
            + "research.wasted_share=-1,money.at_cap_share_mean=-1";

    record Observation(double score, double population, double minimum, double deliveries) {
        boolean safeAgainst(Observation control) {
            return violations(control).isEmpty();
        }

        String violations(Observation control) {
            var issues = new ArrayList<String>();
            if (population < control.population * 0.95) issues.add("population " + control.population + " to " + population);
            if (minimum < control.minimum * 0.95) issues.add("min population " + control.minimum + " to " + minimum);
            if (deliveries < control.deliveries * 0.9) issues.add("deliveries " + control.deliveries + " to " + deliveries);
            return String.join(", ", issues);
        }
    }

    record Trial(int id, double mean, boolean safe, List<Observation> samples) {
        boolean improves(Trial control) {
            return safe && mean > control.mean + 1e-9;
        }
    }

    private final Path output = Path.of(System.getProperty("lab.output", "build/economy-lab"));
    private final double hours = Double.parseDouble(System.getProperty("lab.hours", "2"));
    private final double holdoutHours = Double.parseDouble(System.getProperty("lab.holdoutHours", Double.toString(hours)));
    private final double scale = Double.parseDouble(System.getProperty("lab.scale", "20"));
    private final List<ProductionRailPlan> worlds = Arrays.stream(System.getProperty("lab.worlds", WORLDS).split(",", -1))
            .map(ProductionRailPlan::parse).distinct().toList();
    private final List<ProductionRailPlan> holdoutWorlds = Arrays.stream(System.getProperty("lab.holdoutWorlds",
            System.getProperty("lab.worlds", WORLDS)).split(",", -1)).map(ProductionRailPlan::parse).distinct().toList();
    private final Map<String, Double> weights = LabSettings.weights(System.getProperty("lab.weights", OBJECTIVE));
    private final StringBuilder overview = new StringBuilder();
    private int runs;
    private boolean compact;
    private record Case(long seed, ProductionRailPlan world) {}
    private final Map<Case, Map<String, Double>> controls = new java.util.HashMap<>();
    private int unchanged;

    @Test
    void run() throws IOException {
        Files.createDirectories(output);
        Files.deleteIfExists(output.resolve("suggested.toml"));
        Files.writeString(output.resolve("summary.txt"), "LAB INCOMPLETE\n");
        try {
            experiment();
            Files.deleteIfExists(output.resolve("replay.txt"));
        } catch (RuntimeException | IOException | AssertionError failure) {
            Files.writeString(output.resolve("summary.txt"), "LAB FAIL  " + failure.getMessage() + "\n");
            throw failure;
        } finally {
            DomainConfigs.reset();
        }
    }

    private void experiment() throws IOException {
        if (!(hours > 0 && hours <= 10000 && holdoutHours > 0 && holdoutHours <= 10000 && scale >= 1 && scale <= 20)) {
            throw new IllegalArgumentException("Use 0 < hours <= 10000 and 1 <= scale <= 20");
        }
        var train = seeds("lab.seeds", "29");
        var validation = seeds("lab.holdout", "97");
        if (validation.stream().anyMatch(train::contains)) {
            throw new IllegalArgumentException("Training and holdout seeds overlap");
        }
        String grid = System.getProperty("lab.grid", "");
        String probe = System.getProperty("lab.probe", "");
        if (!grid.isBlank() && !probe.isBlank()) {
            throw new IllegalArgumentException("Choose lab.grid or lab.probe");
        }
        var candidates = probe.isBlank() ? LabSettings.grid(grid) : LabSettings.probe(probe);
        compact = switch (System.getProperty("lab.evidence", candidates.size() > 1 ? "compact" : "full")) {
            case "compact" -> true;
            case "full" -> false;
            default -> throw new IllegalArgumentException("Use lab.evidence=compact or full");
        };
        Path trials = output.resolve("trials.csv");
        Files.writeString(trials, "phase,candidate,settings,seed,world,hours,timeScale,score,safe,violations,population,minPopulation,"
                + "listed,delivered,stalls,research,arrivals,distance,treasury,report\n");
        Files.writeString(output.resolve("ranking.csv"),
                "phase,candidate,settings,meanScore,safe,casesAffected,metricsChanged,individualKey,individualValue\n");
        Files.writeString(output.resolve("impact.csv"),
                "phase,candidate,metric,casesChanged,appeared,disappeared,meanDelta,minDelta,maxDelta\n");
        Files.writeString(output.resolve("experiment.txt"), "hours=" + hours + "\nscale=" + scale + "\nholdoutScale=1"
                + "\nholdoutHours=" + holdoutHours + "\nholdoutWorlds=" + holdoutWorlds
                + "\nworlds=" + worlds + "\nseeds=" + train + "\nholdout=" + validation
                + "\ngrid=" + grid + "\nprobe=" + probe + "\nweights=" + weights + "\ncompact=" + compact + "\n");
        Trial control = evaluate("train", 0, candidates.get(0), train, null);
        Trial best = control;
        for (int i = 1; i < candidates.size(); i++) {
            Trial trial = evaluate("train", i, candidates.get(i), train, control);
            if (trial.improves(best)) {
                best = trial;
            }
        }

        String decision = candidates.size() == 1 ? "matrix only" : "keep defaults";
        boolean measureOnly = Boolean.getBoolean("lab.measureOnly");
        if (candidates.size() > 1) {
            overview.append(unchanged).append(" of ").append(candidates.size() - 1)
                    .append(" alternatives left all tracked gameplay metrics unchanged in training\n");
        }
        if (measureOnly) {
            decision = "measurement only";
        } else if (best.id != 0) {
            Trial reference = evaluate("holdout", 0, candidates.get(0), validation, null);
            Trial finalist = evaluate("holdout", best.id, candidates.get(best.id), validation, reference);
            overview.append(String.format(Locale.ROOT, "Holdout (1x, %sh, %d worlds) %.5f -> %.5f  safe=%s%n",
                    holdoutHours, holdoutWorlds.size(), reference.mean, finalist.mean, finalist.safe));
            if (finalist.improves(reference)) {
                Files.writeString(output.resolve("suggested.toml"), LabSettings.toml(candidates.get(best.id)));
                decision = "candidate " + best.id + " passed holdout, review suggested.toml";
            } else {
                decision = "candidate " + best.id + " failed holdout, keep defaults";
            }
        }
        Files.writeString(output.resolve("summary.txt"), String.format(Locale.ROOT,
                "LAB PASS  %d runs  %d worlds  %d candidates  train %.5f -> %.5f  %s%n%s%s%n",
                runs, worlds.size(), candidates.size(), control.mean, best.mean, decision, overview, trials));
    }

    private Trial evaluate(String phase, int id, Map<String, Number> patch, List<Long> seeds, Trial control)
            throws IOException {
        List<Observation> samples = new ArrayList<>();
        LabImpact impact = new LabImpact();
        if (control == null) controls.clear();
        // Acceleration can change the ordering of production and AI decisions. Always
        // compare both sides of the final decision at the game's native cadence.
        boolean holdout = phase.equals("holdout");
        double runScale = holdout ? 1 : scale;
        double runHours = holdout ? holdoutHours : hours;
        Map<ProductionRailPlan, double[]> totals = new java.util.LinkedHashMap<>();
        boolean safe = true;
        LabSettings.install(patch);
        for (long seed : seeds) {
            for (ProductionRailPlan world : holdout ? holdoutWorlds : worlds) {
                Path dir = output.resolve(phase + "-" + id).resolve(seed + "-" + world);
                String label = "candidate=" + id + " " + patch + " seed=" + seed + " world=" + world;
                Files.writeString(output.resolve("replay.txt"), replay(seed, world, patch, runScale, runHours));
                ProductionReport.Result report;
                try {
                    var request = new ProductionSimulation.Request(runHours, runScale, seed, world.spacing(), dir)
                            .withReloadAt(runHours / 2);
                    report = ProductionSimulation.run(request, new SimTransit(world), compact).report();
                } catch (RuntimeException | IOException failure) {
                    throw new IllegalStateException("LAB ERROR " + label + " " + dir, failure);
                }
                runs++;
                if (!report.allPassed()) {
                    throw new AssertionError("LAB FAIL " + label + " " + report.failures() + " " + report.report());
                }
                var m = report.metrics();
                Case current = new Case(seed, world);
                if (control == null) {
                    controls.put(current, m);
                } else {
                    impact.compare(controls.get(current), m);
                }
                double listed = m.get("contracts.listed");
                double deliveries = m.get("contracts.delivered");
                double score = 0;
                for (var term : weights.entrySet()) {
                    Double value = term.getKey().equals("delivery_share")
                            ? Double.valueOf(deliveries / Math.max(1, listed)) : m.get(term.getKey());
                    if (value == null || !Double.isFinite(value)) {
                        throw new IllegalArgumentException("Missing or invalid metric " + term.getKey() + " " + label);
                    }
                    score += term.getValue() * value;
                }
                if (!Double.isFinite(score)) {
                    throw new IllegalArgumentException("Non-finite score " + label);
                }
                var sample = new Observation(score, m.get("pop.end_total"), m.get("pop.end_min"), deliveries);
                String violations = control == null ? "" : sample.violations(control.samples.get(samples.size()));
                boolean passed = violations.isEmpty();
                if (holdout && safe && !passed) {
                    overview.append("First guard failure  ").append(world).append(" seed ").append(seed)
                            .append("  ").append(violations).append('\n');
                }
                safe &= passed;
                samples.add(sample);
                if (phase.equals("train") && id == 0) {
                    double[] values = totals.computeIfAbsent(world, w -> new double[4]);
                    values[0] += sample.population;
                    values[1] += deliveries;
                    values[2] += m.get("transit.arrivals");
                    values[3] += m.get("transit.treasury");
                }
                append("trials.csv", phase, id, patch, seed, world, runHours, runScale, score, passed, violations,
                        sample.population, sample.minimum,
                        listed, deliveries, m.get("stalls.material_share"), m.get("research.bought"),
                        m.get("transit.arrivals"), m.get("transit.distance"), m.get("transit.treasury"),
                        output.relativize(report.report()));
            }
        }
        if (!totals.isEmpty()) {
            overview.append("Control means       pop  delivered  visitors  treasury\n");
            totals.forEach((world, v) -> overview.append(String.format(Locale.ROOT,
                    "%-16s %6.1f %10.1f %9.1f %9.1f%n", world, v[0] / seeds.size(), v[1] / seeds.size(),
                    v[2] / seeds.size(), v[3] / seeds.size())));
        }
        double mean = samples.stream().mapToDouble(Observation::score).average().orElseThrow();
        if (control != null) {
            if (phase.equals("train") && impact.affected == 0) unchanged++;
            Files.writeString(output.resolve("impact.csv"), impact.csv(phase, id), StandardOpenOption.APPEND);
        }
        append("ranking.csv", phase, id, patch, mean, safe, impact.affected, impact.changes.size(),
                patch.size() == 1 ? patch.keySet().iterator().next() : "",
                patch.size() == 1 ? patch.values().iterator().next() : "");
        return new Trial(id, mean, safe, samples);
    }

    private String replay(long seed, ProductionRailPlan world, Map<String, Number> patch, double runScale, double runHours) {
        String grid = patch.entrySet().stream().map(p -> p.getKey() + "=" + p.getValue())
                .collect(java.util.stream.Collectors.joining("/"));
        return "./gradlew :common:economyLab -Dlab.name=replay -Dlab.evidence=full -Dlab.hours=" + runHours + " -Dlab.scale=" + runScale
                + " -Dlab.worlds=" + world + " -Dlab.seeds=" + seed + " -Dlab.holdout=" + (seed == 97 ? 98 : 97)
                + " -Dlab.weights=" + weights.entrySet().stream().map(p -> p.getKey() + "=" + p.getValue())
                        .collect(java.util.stream.Collectors.joining(","))
                + (grid.isEmpty() ? "" : " -Dlab.grid=" + grid) + "\n";
    }

    private void append(String file, Object... fields) throws IOException {
        Files.writeString(output.resolve(file), Csv.row(Arrays.stream(fields).map(Object::toString)
                .toArray(String[]::new)) + "\n", StandardOpenOption.APPEND);
    }

    private static List<Long> seeds(String key, String fallback) {
        return Arrays.stream(System.getProperty(key, fallback).split(",", -1))
                .map(String::trim).map(Long::valueOf).distinct().toList();
    }
}
