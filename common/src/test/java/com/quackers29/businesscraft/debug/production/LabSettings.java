package com.quackers29.businesscraft.debug.production;

import com.quackers29.businesscraft.config.ConfigReader;
import com.quackers29.businesscraft.config.DomainConfigs;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** Search the actual TOML surface. Never apply an unvalidated reflective field override. */
final class LabSettings {
    private static final Set<String> SECTIONS = Set.of("economy", "contracts", "research", "production", "tourists");
    private LabSettings() {}

    static Map<String, Object> read() {
        var result = new TreeMap<String, Object>();
        DomainConfigs.save((key, value, comment) -> result.put(key, value));
        return result;
    }

    static void install(Map<String, Number> patch) {
        DomainConfigs.load(new ConfigReader(key -> null));
        var expected = read();
        expected.putAll(patch);
        ConfigReader reader = new ConfigReader(patch::get);
        DomainConfigs.load(reader);
        Map<String, Object> loaded = read();
        if (!reader.problems().isEmpty() || !loaded.equals(expected)) {
            DomainConfigs.reset();
            throw new IllegalArgumentException("Config rejected or clamped " + patch + " " + reader.problems());
        }
    }

    /** Vary one saved number at a time. Ignore invalid neighbours, including coupled limits. */
    static List<Map<String, Number>> probe(String selector) {
        install(Map.of());
        List<Map<String, Number>> rows = new ArrayList<>();
        rows.add(Map.of());
        try {
            for (var pair : read().entrySet()) {
                String key = pair.getKey();
                String section = key.split("\\.")[0];
                if (!SECTIONS.contains(section) || !(pair.getValue() instanceof Number n)
                        || !(selector.equals("*") || selector.equals(section + ".*") || selector.equals(key))) {
                    continue;
                }
                for (int sign : List.of(-1, 1)) {
                    double base = n.doubleValue();
                    double sample = base + sign * (base == 0 ? 0.25 : base / 4);
                    Number value;
                    if (n instanceof Integer) {
                        value = n.intValue() + sign * Math.max(1, n.intValue() / 4);
                    } else {
                        value = sample;
                    }
                    if (value.doubleValue() <= 0) {
                        continue;
                    }
                    Map<String, Number> patch = Map.of(key, value);
                    try {
                        install(patch);
                        rows.add(patch);
                    } catch (IllegalArgumentException rejected) {
                        // An upper/lower bound or linked default prevents this particular probe.
                    }
                }
            }
            if (rows.size() == 1) {
                throw new IllegalArgumentException("No valid numeric neighbours for " + selector);
            }
            return rows;
        } finally {
            DomainConfigs.reset();
        }
    }

    /** Candidate zero always uses the control values. Cross-product order is stable for replay. */
    static List<Map<String, Number>> grid(String spec) {
        install(Map.of());
        var defaults = read();
        Map<String, Number> control = new TreeMap<>();
        List<Map<String, Number>> rows = List.of(Map.of());
        if (spec.isBlank()) {
            return rows;
        }
        for (String axis : spec.split("/", -1)) {
            String[] parts = axis.split("=", 2);
            String key = parts[0].trim();
            if (parts.length != 2 || !SECTIONS.contains(key.split("\\.")[0]) || !(defaults.get(key) instanceof Number initial)
                    || control.put(key, initial) != null) {
                throw new IllegalArgumentException("Expected a unique numeric economy setting, got " + axis);
            }
            List<Map<String, Number>> expanded = new ArrayList<>();
            for (String text : parts[1].split(",", -1)) {
                Number value;
                if (initial instanceof Integer) {
                    value = Integer.valueOf(text.trim());
                } else {
                    value = Double.valueOf(text.trim());
                }
                if (!Double.isFinite(value.doubleValue()) || value.doubleValue() < 0) {
                    throw new IllegalArgumentException("Invalid candidate " + axis);
                }
                for (var partial : rows) {
                    var row = new TreeMap<>(partial);
                    row.put(key, value);
                    if (!expanded.contains(row)) {
                        expanded.add(row);
                    }
                    if (expanded.size() > 128) {
                        throw new IllegalArgumentException("Use a grid of at most 128 combinations");
                    }
                }
            }
            rows = expanded;
        }
        rows.remove(control);
        rows.add(0, control);
        try {
            rows.forEach(LabSettings::install);
            return rows;
        } finally {
            DomainConfigs.reset();
        }
    }

    static String toml(Map<String, Number> patch) {
        StringBuilder result = new StringBuilder("# Review and merge these keys into the existing sections.\n");
        String section = "";
        for (var pair : new TreeMap<>(patch).entrySet()) {
            String[] path = pair.getKey().split("\\.", 2);
            if (!section.equals(path[0])) {
                section = path[0];
                result.append("\n[").append(section).append("]\n");
            }
            result.append(path[1]).append(" = ").append(pair.getValue()).append('\n');
        }
        return result.toString();
    }

    static Map<String, Double> weights(String spec) {
        var result = new LinkedHashMap<String, Double>();
        for (String term : spec.split(",", -1)) {
            String[] parts = term.split("=", 2);
            if (parts.length != 2 || !parts[0].matches("[A-Za-z0-9_.:-]+") || ProductionMetrics.ungated(parts[0])) {
                throw new IllegalArgumentException("Expected stable metric=weight, got " + term);
            }
            double weight = Double.parseDouble(parts[1]);
            if (!Double.isFinite(weight) || weight == 0 || result.put(parts[0], weight) != null) {
                throw new IllegalArgumentException("Invalid or duplicate weight " + term);
            }
        }
        return result;
    }
}
