package com.quackers29.businesscraft.testutil;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * A black-box settings check. The adapter supplies a fresh load/save, input candidates,
 * one malformed sample per axis, and the small set of intended cross-key effects.
 * No game objects, reflection, disk writes or baseline files are needed here.
 */
public record ConfigMatrix(Function<Map<String, Object>, Load> load,
                           Consumer<Map<String, Object>> relationships) {
    public record Load(Map<String, Object> saved, Set<String> rejected) {}
    public record Candidates(List<?> samples, Object malformed) {}
    public record Axis(String key, List<Object> valid, Object malformed,
                       int accepted, int rejected, int normalized) {}
    public record Report(int version, List<Axis> axes, List<String> rows) {}

    public Report exercise(Function<String, Candidates> inputs) {
        var base = load.apply(Map.of());
        if (!base.rejected.isEmpty()) throw new AssertionError("bad defaults " + base.rejected);
        var defaults = new TreeMap<>(base.saved);
        List<Axis> axes = new ArrayList<>();
        for (String key : defaults.keySet()) {
            axes.add(profile(key, defaults, inputs.apply(key)));
        }
        int[] sizes = axes.stream().mapToInt(axis -> axis.valid.size() + 1).toArray();
        List<String> completed = new ArrayList<>();
        for (int[] row : Pairwise.rows(sizes)) {
            Map<String, Object> raw = new LinkedHashMap<>();
            Set<String> bad = new TreeSet<>();
            StringBuilder id = new StringBuilder();
            for (int i = 0; i < row.length; i++) {
                Axis axis = axes.get(i);
                boolean invalid = row[i] == axis.valid.size();
                if (invalid) bad.add(axis.key);
                Object value = axis.valid.get(invalid ? 0 : row[i]);
                raw.put(axis.key, invalid ? axis.malformed : value);
                id.append(invalid ? "x" : Integer.toString(row[i]));
            }
            try {
                checkRow(defaults, raw, bad);
            } catch (Mismatch failure) {
                var reduced = reduce(defaults, raw, bad, failure);
                throw new AssertionError("matrix row " + completed.size() + " " + failure.getMessage()
                        + " inputs " + reduced + " row codes " + id, failure);
            }
            completed.add(id.toString()); // never count a row until all three observations agree
        }
        return new Report(1, axes, completed);
    }

    private void checkRow(Map<String, Object> defaults, Map<String, Object> raw, Set<String> bad) {
        var errors = new TreeSet<>(bad);
        errors.retainAll(raw.keySet());
        var clean = new TreeMap<>(raw);
        errors.forEach(key -> clean.put(key, defaults.get(key)));
        var expected = new TreeMap<>(defaults);
        expected.putAll(clean);
        relationships.accept(expected);
        check("clean", expected, Set.of(), load.apply(clean));
        check("mixed", expected, errors, load.apply(raw));
        check("round trip", expected, Set.of(), load.apply(expected));
    }

    // Keep the phase, violation and affected setting fixed while deleting unrelated inputs.
    // A key absent from the patch falls back to the fresh loader's defaults.
    private Map<String, Object> reduce(Map<String, Object> defaults, Map<String, Object> raw,
                                       Set<String> bad, Mismatch original) {
        var inputs = new TreeMap<>(raw);
        boolean changed;
        do {
            changed = false;
            for (String key : List.copyOf(inputs.keySet())) {
                Object previous = inputs.remove(key);
                try {
                    checkRow(defaults, inputs, bad);
                } catch (Mismatch attempt) {
                    if (original.rule.equals(attempt.rule)) {
                        changed = true;
                        continue;
                    }
                }
                inputs.put(key, previous);
            }
        } while (changed);
        return inputs;
    }

    private Axis profile(String key, Map<String, Object> defaults, Candidates inputs) {
        List<Object> levels = new ArrayList<>();
        levels.add(defaults.get(key));
        int accepted = 0, rejected = 0, normalized = 0;
        for (Object sample : inputs.samples) {
            Load observation = load.apply(Map.of(key, sample));
            Object value = observation.saved.get(key);
            boolean invalid = observation.rejected.contains(key);
            if (invalid) rejected++;
            else if (!Objects.equals(value, sample)) normalized++;
            else accepted++;
            String context = key + " input " + sample;
            Map<String, Object> expected = new TreeMap<>(defaults);
            if (!invalid) expected.put(key, value);
            relationships.accept(expected);
            check(context, expected, invalid ? Set.of(key) : Set.of(), observation);
            check(context + " round trip", expected, Set.of(), load.apply(expected));
            // Pair only independently admissible values. Keep two alternatives to bound growth.
            if (!invalid && levels.size() < 3 && !levels.contains(value)) levels.add(value);
        }
        check(key + " malformed", defaults, Set.of(key), load.apply(Map.of(key, inputs.malformed)));
        return new Axis(key, List.copyOf(levels), inputs.malformed, accepted, rejected, normalized);
    }

    private static final class Mismatch extends AssertionError {
        final String rule;
        Mismatch(String rule, String detail) {
            super(rule + detail);
            this.rule = rule;
        }
    }

    private static void check(String context, Map<String, Object> expected, Set<String> rejected, Load actual) {
        if (!actual.rejected.equals(rejected)) {
            var unexpected = new TreeSet<>(actual.rejected);
            unexpected.removeAll(rejected);
            var missed = new TreeSet<>(rejected);
            missed.removeAll(actual.rejected);
            String issue = unexpected.isEmpty() ? " missed rejection " + missed.first()
                    : " unexpected rejection " + unexpected.first();
            throw new Mismatch(context + issue, " (unexpected " + unexpected + ", missed " + missed + ")");
        }
        if (expected.equals(actual.saved)) return;
        Set<String> keys = new TreeSet<>(expected.keySet());
        keys.addAll(actual.saved.keySet());
        for (String key : keys) {
            if (expected.containsKey(key) != actual.saved.containsKey(key)
                    || !Objects.equals(expected.get(key), actual.saved.get(key))) {
                throw new Mismatch(context + " changed " + key, " expected " + expected.get(key)
                        + " got " + actual.saved.get(key));
            }
        }
        throw new AssertionError(context + " changed key set");
    }
}
