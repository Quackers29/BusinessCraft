package com.quackers29.businesscraft.testutil;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Random;
import java.util.function.Supplier;

/** One fresh machine per attempt. Only generation sees randomness. Traces must name concrete actions. */
public final class StatefulWalk {
    private StatefulWalk() {}

    public interface Machine {
        String choose(Random random);
        void apply(String action);
        void check();
    }

    public static void expect(String rule, Object expected, Object actual) {
        if (!Objects.equals(expected, actual)) {
            throw new Violation(rule, "expected " + expected + ", got " + actual);
        }
    }

    private static final class Violation extends AssertionError {
        final String rule;
        Violation(String rule, String message) {
            super(message);
            this.rule = rule;
        }
    }

    public record Failure(String rule, String action, String detail, List<String> original,
                          List<String> reduced, boolean repeatable, int attempts, Throwable cause) {}

    public static Failure generate(Supplier<? extends Machine> factory, long seed, int steps, int budget) {
        if (steps < 1) throw new IllegalArgumentException("empty walk");
        return run(factory, new Random(seed), steps, null, budget);
    }

    public static Failure replay(Supplier<? extends Machine> factory, List<String> actions, int budget) {
        if (actions.isEmpty()) throw new IllegalArgumentException("empty trace");
        return run(factory, null, actions.size(), actions, budget);
    }

    private static Failure run(Supplier<? extends Machine> factory, Random random, int steps,
                               List<String> actions, int budget) {
        Machine machine = factory.get();
        List<String> trace = new ArrayList<>();
        machine.check();
        for (int i = 0; i < steps; i++) {
            String action = actions == null ? machine.choose(random) : actions.get(i);
            trace.add(action);
            try {
                machine.apply(action);
                machine.check();
            } catch (AssertionError | RuntimeException problem) {
                String rule = identity(problem);
                List<String> original = List.copyOf(trace);
                int tries = 0;
                boolean stable = reproduces(factory, original, rule);
                if (stable) {
                    // Keep the triggering action. Delete chunks of its prefix, then try single actions.
                    for (int size = trace.size() / 2; size > 0 && tries < budget; size /= 2) {
                        for (int start = 0; start + size < trace.size() && tries < budget;) {
                            List<String> trial = new ArrayList<>(trace);
                            trial.subList(start, start + size).clear();
                            tries++;
                            if (reproduces(factory, trial, rule)) trace = trial;
                            else start += size;
                        }
                    }
                }
                return new Failure(rule, action, problem.getMessage(), original, List.copyOf(trace), stable, tries, problem);
            }
        }
        return null;
    }

    private static String identity(Throwable problem) {
        if (problem instanceof Violation v) return v.rule;
        var frames = problem.getStackTrace();
        return problem.getClass().getName() + (frames.length == 0 ? "" : "@" + frames[0]);
    }

    private static boolean reproduces(Supplier<? extends Machine> factory, List<String> trace, String rule) {
        Machine machine = factory.get();
        machine.check();
        for (int i = 0; i < trace.size(); i++) {
            try {
                machine.apply(trace.get(i));
                machine.check();
            } catch (AssertionError | RuntimeException problem) {
                return i == trace.size() - 1 && rule.equals(identity(problem));
            }
        }
        return false;
    }
}
