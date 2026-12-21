package com.quackers29.businesscraft.testutil;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/** Semantic coverage for a single scenario. Keep a shortest observed prefix per transition. */
final class WalkCorpus {
    record Sample(List<String> actions, List<String> transitions) {
        Sample {
            actions = List.copyOf(actions);
            transitions = List.copyOf(transitions);
            if (actions.isEmpty() || actions.size() != transitions.size()) {
                throw new IllegalArgumentException("each action needs one transition");
            }
        }

        int size() { return actions.size(); }
        Sample prefix(int length) {
            return new Sample(actions.subList(0, length), transitions.subList(0, length));
        }
    }

    private final Map<String, Integer> visits = new TreeMap<>();
    private final Map<String, Sample> shortest = new TreeMap<>();

    void observe(Sample sample) {
        for (int i = 0; i < sample.size(); ++i) {
            String edge = sample.transitions().get(i);
            visits.merge(edge, 1, Integer::sum);
            if (!shortest.containsKey(edge) || shortest.get(edge).size() > i + 1) {
                shortest.put(edge, sample.prefix(i + 1));
            }
        }
    }

    Set<String> edges() { return Set.copyOf(visits.keySet()); }

    /** A guided arm never sees the other arm's examples. Replayed actions also spend its budget. */
    List<String> rarePrefix(int maxActions) {
        int fewest = Integer.MAX_VALUE;
        List<String> best = List.of();
        for (var entry : shortest.entrySet()) {
            int frequency = visits.get(entry.getKey());
            var candidate = entry.getValue();
            if (candidate.size() <= maxActions && (frequency < fewest
                    || (frequency == fewest && candidate.size() < best.size()))) {
                fewest = frequency;
                best = candidate.actions();
            }
        }
        return best;
    }

    /** A deterministic set cover. Prefer more unrepresented edges per action, breaking ties by key. */
    List<Sample> compact() {
        Set<String> uncovered = new TreeSet<>(visits.keySet());
        List<Sample> result = new ArrayList<>();
        while (!uncovered.isEmpty()) {
            Sample best = null;
            int most = 0;
            for (var candidate : shortest.values()) {
                Set<String> additional = new HashSet<>(candidate.transitions());
                additional.retainAll(uncovered);
                if (additional.isEmpty()) continue;
                if (best == null || additional.size() * best.size() > most * candidate.size()) {
                    most = additional.size();
                    best = candidate;
                }
            }
            if (best == null) throw new IllegalStateException("no witness for " + uncovered);
            result.add(best);
            uncovered.removeAll(best.transitions());
        }
        // Later examples may subsume an earlier example.
        Map<String, Integer> uses = new TreeMap<>();
        for (Sample sample : result) {
            for (String edge : Set.copyOf(sample.transitions())) uses.merge(edge, 1, Integer::sum);
        }
        result.removeIf(sample -> {
            Set<String> unique = Set.copyOf(sample.transitions());
            if (unique.stream().anyMatch(edge -> uses.get(edge) == 1)) return false;
            unique.forEach(edge -> uses.merge(edge, -1, Integer::sum));
            return true;
        });
        return List.copyOf(result);
    }
}
