package com.quackers29.businesscraft.testutil;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.quackers29.businesscraft.testutil.WalkCorpus.Sample;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Seeds, replay, paired exploration and evidence for one stateful adapter.
 * The adapter reports exactly one transition per action to the supplied consumer.
 */
public record WalkCampaign(String scenario, Function<Consumer<String>, StatefulWalk.Machine> fresh) {
    public static final int BUDGET = 96;
    public static final int STEPS = 180;
    private static final int EPISODE = 36;
    private static final Gson JSON = new GsonBuilder().setPrettyPrinting().create();

    private record Trace(int version, String scenario, List<String> actions) {}

    public void run(List<String> covered) throws IOException {
        String replay = System.getProperty("walk.replay");
        String seed = System.getProperty("walk.seed");
        int steps = Integer.getInteger("walk.steps", STEPS);
        long[] seeds = seed == null ? new long[]{29, 97, 101, 751} : new long[]{Long.parseLong(seed)};
        Map<String, Integer> transitions = new TreeMap<>();
        Map<String, Object> report = new TreeMap<>();
        int expected = seeds.length * steps;
        if (replay != null) {
            Trace trace = JSON.fromJson(Files.readString(Path.of(replay)), Trace.class);
            if (trace.version != 1 || !scenario.equals(trace.scenario)) {
                throw new IllegalArgumentException("expected a version 1 " + scenario + " trace");
            }
            count(transitions, execute("replay", 0, 0, List.of(), trace.actions));
            expected = trace.actions.size();
        } else if (Boolean.getBoolean("walk.explore")) {
            report.put("exploration", explore(seeds, steps, transitions));
            expected *= 2;
        } else {
            for (long s : seeds) {
                count(transitions, execute("seed " + s, s, steps, List.of(), null));
            }
            if (seed == null && steps == STEPS) {
                for (String key : covered) {
                    StatefulWalk.expect("default campaign covers " + key, true, transitions.containsKey(key));
                }
            }
        }
        StatefulWalk.expect("coverage.budget", expected, transitions.values().stream().mapToInt(Integer::intValue).sum());
        report.put("status", "pass");
        report.put("actions", expected);
        report.put("transitions", transitions);
        report.put("source", replay == null ? Arrays.toString(seeds) : "replay");
        write("summary.json", report);
    }

    private static void count(Map<String, Integer> counts, Sample sample) {
        sample.transitions().forEach(edge -> counts.merge(edge, 1, Integer::sum));
    }

    /** Prefix choice is the only difference between the two arms. Neither reads the other's history. */
    private Map<String, Object> explore(long[] seeds, int steps, Map<String, Integer> counts) throws IOException {
        WalkCorpus guided = new WalkCorpus();
        WalkCorpus all = new WalkCorpus();
        Set<String> control = new TreeSet<>();
        int reused = 0;
        for (long seed : seeds) {
            Random random = new Random(seed);
            for (int left = steps; left > 0; left -= EPISODE) {
                int size = Math.min(left, EPISODE);
                long episode = random.nextLong();
                var prefix = guided.rarePrefix(size / 3);
                reused += prefix.size();
                Sample plain = execute("control " + episode, episode, size, List.of(), null);
                Sample biased = execute("guided " + episode, episode, size, prefix, null);
                count(counts, plain);
                count(counts, biased);
                control.addAll(plain.transitions());
                guided.observe(biased);
                all.observe(plain);
                all.observe(biased);
            }
        }
        var retained = all.compact();
        var index = new TreeMap<String, List<String>>();
        int replayed = 0;
        for (Sample sample : retained) {
            String file = "case-" + (index.size() + 1) + ".json";
            Sample check = execute(file, 0, 0, List.of(), sample.actions());
            StatefulWalk.expect("corpus.stableTransitions", sample.transitions(), check.transitions());
            replayed += sample.size();
            index.put(file, sample.transitions());
            write("corpus/" + file, new Trace(1, scenario, sample.actions()));
        }
        Set<String> seen = new TreeSet<>();
        index.values().forEach(seen::addAll);
        StatefulWalk.expect("corpus.complete", all.edges(), seen);
        write("corpus/index.json", index);
        return Map.of("actionsPerArm", steps * seeds.length, "prefixActions", reused,
                "control", control.size(), "guided", guided.edges().size(), "union", seen.size(),
                "controlOnly", difference(control, guided.edges()), "guidedOnly", difference(guided.edges(), control),
                "cases", retained.size(), "replayActions", replayed);
    }

    private static Set<String> difference(Set<String> left, Set<String> right) {
        Set<String> result = new TreeSet<>(left);
        result.removeAll(right);
        return result;
    }

    /** Only a successful first attempt contributes to coverage. Reducer attempts get their own recorder. */
    private Sample execute(String source, long seed, int steps, List<String> prefix, List<String> replay)
            throws IOException {
        var factory = new Supplier<Attempt>() {
            Attempt latest;
            public Attempt get() { return latest = new Attempt(prefix); }
        };
        verify(source, replay == null ? StatefulWalk.generate(factory, seed, steps, BUDGET)
                : StatefulWalk.replay(factory, replay, BUDGET));
        return new Sample(factory.latest.actions, factory.latest.transitions);
    }

    private final class Attempt implements StatefulWalk.Machine {
        final List<String> prefix;
        final List<String> actions = new ArrayList<>();
        final List<String> transitions = new ArrayList<>();
        final StatefulWalk.Machine machine = fresh.apply(transitions::add);

        Attempt(List<String> prefix) { this.prefix = prefix; }

        public String choose(Random random) {
            return actions.size() < prefix.size() ? prefix.get(actions.size()) : machine.choose(random);
        }

        public void apply(String action) {
            actions.add(action);
            machine.apply(action);
            StatefulWalk.expect("coverage.oneTransition", actions.size(), transitions.size());
        }

        public void check() { machine.check(); }
    }

    /** A pinned sequence, written as it appears in a trace with spaces between the actions. */
    public StatefulWalk.Failure replay(String trace) {
        return StatefulWalk.replay(() -> new Attempt(List.of()), List.of(trace.split(" ")), BUDGET);
    }

    public void verify(String source, StatefulWalk.Failure failure) throws IOException {
        if (failure == null) return;
        write("original.json", new Trace(1, scenario, failure.original()));
        write("reduced.json", new Trace(1, scenario, failure.reduced()));
        write("summary.json", Map.of("status", "fail", "rule", failure.rule(), "source", source,
                "actions", failure.original().size(), "reduced", failure.reduced().size(),
                "repeatable", failure.repeatable(), "attempts", failure.attempts(),
                "detail", String.valueOf(failure.detail()), "action", failure.action()));
        throw new AssertionError(source + " " + failure.rule() + " " + failure.detail() + " after "
                + failure.original().size() + " actions, reduced to " + failure.reduced().size()
                + " " + failure.reduced().stream().limit(12).toList(), failure.cause());
    }

    /** The original walk.output convention also locates the sibling scenario directories. */
    private void write(String name, Object value) throws IOException {
        String contracts = System.getProperty("walk.output");
        if (contracts == null) return;
        Path run = Path.of(contracts);
        Path path = run.getParent().resolveSibling(scenario).resolve(run.getFileName()).resolve(name);
        Files.createDirectories(path.getParent());
        Files.writeString(path, JSON.toJson(value) + "\n");
    }
}
