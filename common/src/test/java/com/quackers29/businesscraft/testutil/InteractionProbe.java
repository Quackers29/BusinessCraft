package com.quackers29.businesscraft.testutil;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.function.ToDoubleFunction;

/**
 * Change a second setting while measuring the two sides of an existing experiment.
 * Run each changed pair in both orders and recheck the original pair at the end.
 * Only settings with isolated, admissible values participate.
 */
public record InteractionProbe(ToDoubleFunction<Map<String, Object>> measure) {
    public record Pair(double a, double b) {
        public Pair {
            if (!Double.isFinite(a) || !Double.isFinite(b)) throw new AssertionError("non-finite response");
        }
    }

    public record Trial(String context, Object original, Object alternate, Pair observed, Pair repeated) {}
    public record Report(Pair control, Pair restored, List<Trial> trials, Map<String, String> skipped) {}

    /** Only the adapter's pre-measurement validation may signal an inadmissible patch. */
    public static final class Inadmissible extends RuntimeException {
        public Inadmissible(String reason) {
            super(reason);
        }
    }

    public Report run(Map<String, Object> defaults, Map<String, ?> conditions, String key, Object a, Object b,
                      Map<String, List<Object>> options) {
        if (!defaults.containsKey(key) || conditions.containsKey(key) || Objects.equals(a, b)) {
            throw new IllegalArgumentException("expected one varying setting " + key);
        }
        var first = new TreeMap<String, Object>(conditions);
        var second = new TreeMap<String, Object>(conditions);
        first.put(key, a);
        second.put(key, b);
        Pair control = pair(first, second, false);
        List<Trial> trials = new ArrayList<>();
        Map<String, String> skipped = new TreeMap<>();
        for (var entry : new TreeMap<>(options).entrySet()) {
            String context = entry.getKey();
            if (context.equals(key)) continue;
            if (!defaults.containsKey(context)) throw new IllegalArgumentException("unknown setting " + context);
            Object original = first.getOrDefault(context, defaults.get(context));
            String reason = "no distinct option";
            for (Object alternate : entry.getValue()) {
                if (original.equals(alternate)) continue;
                var left = new TreeMap<>(first);
                var right = new TreeMap<>(second);
                left.put(context, alternate);
                right.put(context, alternate);
                Pair observed;
                try {
                    observed = pair(left, right, false);
                } catch (Inadmissible rejected) {
                    reason = rejected.getMessage();
                    continue;
                }
                Pair repeated = pair(left, right, true);
                confirm(context + "=" + alternate, observed, repeated);
                trials.add(new Trial(context, original, alternate, observed, repeated));
                reason = null;
                break;
            }
            if (reason != null) skipped.put(context, reason);
        }
        Pair restored = pair(first, second, true);
        confirm("control", control, restored);
        return new Report(control, restored, List.copyOf(trials), skipped);
    }

    private Pair pair(Map<String, Object> a, Map<String, Object> b, boolean reverse) {
        if (reverse) {
            double resultB = read(b);
            return new Pair(read(a), resultB);
        }
        return new Pair(read(a), read(b));
    }

    private double read(Map<String, Object> patch) {
        try {
            return measure.applyAsDouble(Map.copyOf(patch));
        } catch (Inadmissible validation) {
            throw validation;
        } catch (RuntimeException | AssertionError problem) {
            throw new AssertionError(patch + " failed: " + problem.getMessage(), problem);
        }
    }

    private static void confirm(String context, Pair first, Pair second) {
        if (!first.equals(second)) {
            throw new AssertionError(context + " response changed on replay " + first + " -> " + second);
        }
    }
}
