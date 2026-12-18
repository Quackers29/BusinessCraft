package com.quackers29.businesscraft.debug.production;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Stream;

/**
 * The flat {@code metric,value} file every production report writes, and what is built from it: the
 * saved baseline a run is checked against, a before/after comparison, the seed table (median and range)
 * and the sweep table (one column per setting). Metrics under {@code perf.} depend on the machine, and
 * the diagnostic counts ({@code warnings.count}, {@code run.events_rows}, {@code run.rows.*}) follow the
 * report's own wording and logging; both are shown but never baselined or flagged.
 */
public final class ProductionMetrics {
    public static final String PERF_PREFIX = "perf.";
    /** Diagnostic counts: shown in reports and comparisons, never baselined. */
    static final java.util.List<String> DIAGNOSTIC_EXACT = java.util.List.of("warnings.count", "run.events_rows");
    static final String DIAGNOSTIC_ROWS_PREFIX = "run.rows.";
    /** A change counts when it is beyond both of these. */
    public static final double DEFAULT_TOLERANCE_PCT = 5.0;
    public static final double DEFAULT_TOLERANCE_ABS = 1.0;
    private static final String HEADER = "metric,value";
    private static final String BASELINE_HEADER = "metric,value,tolerance_pct,tolerance_abs";

    private ProductionMetrics() {
    }

    public record Tolerance(double value, double pct, double abs) {
        boolean accepts(double actual) {
            return withinTolerance(value, actual, pct, abs);
        }
    }

    /** Whether a metric is left out of baselines and never counted as drift. */
    public static boolean ungated(String key) {
        return key.startsWith(PERF_PREFIX) || key.startsWith(DIAGNOSTIC_ROWS_PREFIX) || DIAGNOSTIC_EXACT.contains(key);
    }

    static boolean withinTolerance(double expected, double actual, double pct, double abs) {
        if (!Double.isFinite(expected) || !Double.isFinite(actual)) {
            return false;
        }
        double diff = Math.abs(actual - expected);
        return diff <= abs || diff <= Math.abs(expected) * pct / 100.0;
    }

    private static Tolerance defaults(String key, double value) {
        if (key.contains("share") || key.startsWith("blocked.")) {
            return new Tolerance(value, 0, 0.02);
        }
        return new Tolerance(value, DEFAULT_TOLERANCE_PCT, DEFAULT_TOLERANCE_ABS);
    }

    // ---- files -----------------------------------------------------------------------------------

    public static void write(Path file, Map<String, Double> metrics) throws IOException {
        StringBuilder out = new StringBuilder(HEADER).append('\n');
        for (Map.Entry<String, Double> entry : new TreeMap<>(metrics).entrySet()) {
            out.append(entry.getKey()).append(',').append(Detail.number(entry.getValue())).append('\n');
        }
        Files.writeString(file, out.toString(), StandardCharsets.UTF_8);
    }

    public static Map<String, Double> read(Path file) throws IOException {
        Map<String, Double> out = new TreeMap<>();
        for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
            String[] parts = line.split(",");
            if (parts.length < 2 || parts[0].equals("metric")) {
                continue;
            }
            try {
                out.put(parts[0], Double.parseDouble(parts[1]));
            } catch (NumberFormatException ignored) {
                // Not a number: not a metric.
            }
        }
        return out;
    }

    /** A metrics file, or the newest {@code production-metrics-*.csv} in a directory. */
    public static Path find(Path fileOrDir) throws IOException {
        if (Files.isRegularFile(fileOrDir)) {
            return fileOrDir;
        }
        if (!Files.isDirectory(fileOrDir)) {
            throw new IOException("No metrics at " + fileOrDir);
        }
        try (Stream<Path> files = Files.list(fileOrDir)) {
            return files.filter(p -> p.getFileName().toString().startsWith("production-metrics-")
                            && p.getFileName().toString().endsWith(".csv"))
                    .max((a, b) -> {
                        try {
                            int byTime = Files.getLastModifiedTime(a).compareTo(Files.getLastModifiedTime(b));
                            return byTime != 0 ? byTime : a.getFileName().compareTo(b.getFileName());
                        } catch (IOException e) {
                            return a.getFileName().compareTo(b.getFileName());
                        }
                    })
                    .orElseThrow(() -> new IOException("No production-metrics-*.csv in " + fileOrDir));
        }
    }

    // ---- baseline --------------------------------------------------------------------------------

    public static Map<String, Tolerance> readBaseline(Path file) throws IOException {
        Map<String, Tolerance> out = new TreeMap<>();
        for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith("metric,")) {
                continue;
            }
            String[] parts = trimmed.split(",");
            double value = Double.parseDouble(parts[1]);
            Tolerance fallback = defaults(parts[0], value);
            double pct = parts.length > 2 && !parts[2].isBlank() ? Double.parseDouble(parts[2]) : fallback.pct();
            double abs = parts.length > 3 && !parts[3].isBlank() ? Double.parseDouble(parts[3]) : fallback.abs();
            out.put(parts[0], new Tolerance(value, pct, abs));
        }
        return out;
    }

    /**
     * Writes {@code metrics} as the new baseline, keeping the tolerances an existing baseline gave each
     * metric. Machine-dependent metrics are left out.
     */
    public static void writeBaseline(Path file, Map<String, Double> metrics, String description) throws IOException {
        Map<String, Tolerance> previous = Files.exists(file) ? readBaseline(file) : Map.of();
        StringBuilder out = new StringBuilder();
        out.append("# Production baseline: ").append(description).append('\n');
        out.append("# Regenerate with -Dbusinesscraft.productionSim.updateBaseline=true after an intended change.\n");
        out.append("# Edit tolerance_pct / tolerance_abs per metric to loosen or tighten it; they are kept.\n");
        out.append(BASELINE_HEADER).append('\n');
        for (Map.Entry<String, Double> entry : new TreeMap<>(metrics).entrySet()) {
            if (ungated(entry.getKey())) {
                continue;
            }
            if (!Double.isFinite(entry.getValue())) {
                throw new IllegalArgumentException("Non-finite baseline metric " + entry.getKey());
            }
            Tolerance kept = previous.getOrDefault(entry.getKey(), defaults(entry.getKey(), entry.getValue()));
            out.append(entry.getKey()).append(',').append(Detail.number(entry.getValue())).append(',')
                    .append(Detail.number(kept.pct())).append(',')
                    .append(Detail.number(kept.abs())).append('\n');
        }
        Files.createDirectories(file.getParent());
        Files.writeString(file, out.toString(), StandardCharsets.UTF_8);
    }

    /** Every baselined metric that moved beyond its tolerance, went missing or is new. */
    public static List<String> drift(Map<String, Double> metrics, Map<String, Tolerance> baseline) {
        List<String> out = new ArrayList<>();
        for (Map.Entry<String, Tolerance> entry : baseline.entrySet()) {
            if (ungated(entry.getKey())) {
                continue;
            }
            Double actual = metrics.get(entry.getKey());
            if (actual == null) {
                out.add(entry.getKey() + ": in the baseline (" + Detail.number(entry.getValue().value())
                        + ") but not in this run");
            } else if (!entry.getValue().accepts(actual)) {
                out.add(entry.getKey() + ": " + Detail.number(entry.getValue().value()) + " -> "
                        + Detail.number(actual) + change(entry.getValue().value(), actual));
            }
        }
        for (Map.Entry<String, Double> entry : metrics.entrySet()) {
            if (!ungated(entry.getKey()) && !baseline.containsKey(entry.getKey())
                    && entry.getValue() != 0) {
                out.add(entry.getKey() + ": new in this run (" + Detail.number(entry.getValue()) + ")");
            }
        }
        return out;
    }

    // ---- tables ----------------------------------------------------------------------------------

    /** Before/after table: changed metrics first, those beyond tolerance marked. */
    public static String compareMarkdown(String beforeLabel, Map<String, Double> before, String afterLabel,
            Map<String, Double> after) {
        Set<String> keys = new TreeSet<>(before.keySet());
        keys.addAll(after.keySet());
        List<String[]> flagged = new ArrayList<>();
        List<String[]> changed = new ArrayList<>();
        int same = 0;
        for (String key : keys) {
            Double a = before.get(key);
            Double b = after.get(key);
            if (a != null && b != null && a.doubleValue() == b.doubleValue()) {
                same++;
                continue;
            }
            boolean beyond = !ungated(key) && (a == null || b == null
                    || !defaults(key, a).accepts(b));
            String[] row = {key, a == null ? "-" : Detail.number(a), b == null ? "-" : Detail.number(b),
                    a == null || b == null ? "-" : signed(b - a), a == null || b == null ? "-" : percent(a, b),
                    beyond ? "**yes**" : ""};
            (beyond ? flagged : changed).add(row);
        }
        StringBuilder md = new StringBuilder("# Production comparison\n\n");
        md.append("Before: `").append(beforeLabel).append("`  \nAfter: `").append(afterLabel).append("`\n\n");
        md.append(flagged.size()).append(" metrics moved beyond default tolerance (2 percentage points for shares, ")
                .append("otherwise 5% and 1 absolute), ")
                .append(changed.size()).append(" changed less, ").append(same).append(" unchanged.\n\n");
        md.append("| Metric | Before | After | Change | Change % | Beyond tolerance |\n|---|---|---|---|---|---|\n");
        for (List<String[]> rows : List.of(flagged, changed)) {
            for (String[] row : rows) {
                md.append("| `").append(row[0]).append("` | ").append(row[1]).append(" | ").append(row[2])
                        .append(" | ").append(row[3]).append(" | ").append(row[4]).append(" | ").append(row[5])
                        .append(" |\n");
            }
        }
        return md.toString();
    }

    /** One row per metric, one column per run (seed or sweep value). */
    public static String tableMarkdown(String title, String note, Map<String, Map<String, Double>> runs,
            boolean spread) {
        Set<String> keys = new TreeSet<>();
        runs.values().forEach(m -> keys.addAll(m.keySet()));
        StringBuilder md = new StringBuilder("# ").append(title).append("\n\n").append(note).append("\n\n| Metric |");
        for (String label : runs.keySet()) {
            md.append(' ').append(label).append(" |");
        }
        if (spread) {
            md.append(" Median | Min | Max | Spread |");
        }
        md.append("\n|---|").append("---|".repeat(runs.size() + (spread ? 4 : 0))).append('\n');
        for (String key : keys) {
            List<Double> values = new ArrayList<>();
            StringBuilder row = new StringBuilder("| `").append(key).append("` |");
            for (Map<String, Double> m : runs.values()) {
                Double v = m.get(key);
                row.append(' ').append(v == null ? "-" : Detail.number(v)).append(" |");
                if (v != null) {
                    values.add(v);
                }
            }
            boolean varies = values.stream().distinct().count() > 1;
            if (!varies && values.size() == runs.size() && !spread) {
                continue;
            }
            if (spread) {
                if (values.isEmpty()) {
                    continue;
                }
                Collections.sort(values);
                double median = values.size() % 2 == 1 ? values.get(values.size() / 2)
                        : (values.get(values.size() / 2 - 1) + values.get(values.size() / 2)) / 2;
                double min = values.get(0);
                double max = values.get(values.size() - 1);
                row.append(' ').append(Detail.number(round(median))).append(" | ").append(Detail.number(min))
                        .append(" | ").append(Detail.number(max)).append(" | ")
                        .append(median == 0 ? (max == min ? "0%" : "-")
                                : Math.round((max - min) / Math.abs(median) * 1000.0) / 10.0 + "%")
                        .append(" |");
            }
            md.append(row).append('\n');
        }
        return md.toString();
    }

    private static String change(double before, double after) {
        return " (" + percent(before, after) + ")";
    }

    private static String percent(double before, double after) {
        if (before == 0) {
            return after == 0 ? "0%" : "new";
        }
        return signed(Math.round((after - before) / Math.abs(before) * 1000.0) / 10.0) + "%";
    }

    private static String signed(double value) {
        double r = round(value);
        return (r > 0 ? "+" : "") + Detail.number(r);
    }

    private static double round(double value) {
        return Math.round(value * 1000.0) / 1000.0;
    }
}
