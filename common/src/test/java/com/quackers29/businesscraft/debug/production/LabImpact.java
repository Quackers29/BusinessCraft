package com.quackers29.businesscraft.debug.production;

import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

/** Compare each case to its exact control, even when opposing effects cancel in the objective. */
final class LabImpact {
    static final class Change {
        int differences;
        int appeared;
        int disappeared;
        double sum;
        double min = Double.POSITIVE_INFINITY;
        double max = Double.NEGATIVE_INFINITY;

        void record(Double before, Double after) {
            differences++;
            if (before == null) {
                appeared++;
            } else if (after == null) {
                disappeared++;
            } else {
                double delta = after - before;
                sum += delta;
                min = Math.min(min, delta);
                max = Math.max(max, delta);
            }
        }
    }

    final Map<String, Change> changes = new TreeMap<>();
    int affected;
    int cases;

    void compare(Map<String, Double> control, Map<String, Double> candidate) {
        cases++;
        boolean different = false;
        var keys = new TreeSet<>(control.keySet());
        keys.addAll(candidate.keySet());
        for (String key : keys) {
            Double before = control.get(key);
            Double after = candidate.get(key);
            if (ProductionMetrics.ungated(key) || java.util.Objects.equals(before, after)) continue;
            different = true;
            changes.computeIfAbsent(key, ignored -> new Change()).record(before, after);
        }
        if (different) affected++;
    }

    String csv(String phase, int candidate) {
        StringBuilder out = new StringBuilder();
        changes.forEach((metric, change) -> {
            // An absent metric is not a measured zero. Suppress averages where the keys differed.
            boolean comparable = change.appeared == 0 && change.disappeared == 0;
            double min = change.differences == cases ? change.min : Math.min(change.min, 0);
            double max = change.differences == cases ? change.max : Math.max(change.max, 0);
            out.append(Csv.row(phase, String.valueOf(candidate), metric, String.valueOf(change.differences),
                    String.valueOf(change.appeared), String.valueOf(change.disappeared),
                    comparable ? Detail.number(change.sum / cases) : "",
                    comparable ? Detail.number(min) : "", comparable ? Detail.number(max) : "")).append('\n');
        });
        return out.toString();
    }
}
