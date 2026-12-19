package com.quackers29.businesscraft.testutil;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;

/**
 * Seeds, replay and evidence files for a {@link StatefulWalk} adapter that is not the contract walk.
 * Evidence goes to {@code verification/<scenario>/<run>}, beside the contract walk of the same run.
 *
 * @param fresh makes a new machine that counts its transitions in the given map
 */
public record WalkCampaign(String scenario, Function<Map<String, Integer>, StatefulWalk.Machine> fresh) {
    public static final int BUDGET = 96;
    public static final int STEPS = 180;
    private static final Gson JSON = new GsonBuilder().setPrettyPrinting().create();

    private record Trace(int version, String scenario, List<String> actions) {}

    /** Replays {@code walk.replay} when it is set, else walks the default seeds and requires {@code covered}. */
    public void run(List<String> covered) throws IOException {
        Map<String, Integer> transitions = new TreeMap<>();
        String replay = System.getProperty("walk.replay");
        String seed = System.getProperty("walk.seed");
        int steps = Integer.getInteger("walk.steps", STEPS);
        long[] seeds = seed == null ? new long[]{29, 97, 101, 751} : new long[]{Long.parseLong(seed)};
        int actions = 0;
        if (replay != null) {
            Trace trace = JSON.fromJson(Files.readString(Path.of(replay)), Trace.class);
            if (trace.version != 1 || !scenario.equals(trace.scenario)) {
                throw new IllegalArgumentException("expected a version 1 " + scenario + " trace");
            }
            verify("replay", StatefulWalk.replay(() -> fresh.apply(transitions), trace.actions, BUDGET));
            actions = trace.actions.size();
        } else {
            for (long s : seeds) {
                verify("seed " + s, StatefulWalk.generate(() -> fresh.apply(transitions), s, steps, BUDGET));
                actions += steps;
            }
        }
        if (replay == null && seed == null && steps == STEPS) {
            for (String key : covered) {
                StatefulWalk.expect("default campaign covers " + key, true, transitions.containsKey(key));
            }
        }
        write("summary.json", Map.of("status", "pass", "actions", actions, "transitions", transitions,
                "source", replay == null ? Arrays.toString(seeds) : "replay"));
    }

    /** A pinned sequence, written as it appears in a trace with spaces between the actions. */
    public StatefulWalk.Failure replay(String trace) {
        return StatefulWalk.replay(() -> fresh.apply(new TreeMap<>()), List.of(trace.split(" ")), BUDGET);
    }

    private void verify(String source, StatefulWalk.Failure failure) throws IOException {
        if (failure == null) return;
        write("original.json", new Trace(1, scenario, failure.original()));
        write("reduced.json", new Trace(1, scenario, failure.reduced()));
        write("summary.json", Map.of("status", "fail", "rule", failure.rule(), "source", source,
                "actions", failure.original().size(), "reduced", failure.reduced().size(),
                "repeatable", failure.repeatable(), "detail", String.valueOf(failure.detail()),
                "action", failure.action()));
        throw new AssertionError(source + " " + failure.rule() + " " + failure.detail() + " after "
                + failure.original().size() + " actions, reduced to " + failure.reduced(), failure.cause());
    }

    /** {@code walk.output} names this run's contract directory. */
    private void write(String name, Object value) throws IOException {
        String contracts = System.getProperty("walk.output");
        if (contracts == null) return;
        Path run = Path.of(contracts);
        Path directory = run.getParent().resolveSibling(scenario).resolve(run.getFileName());
        Files.createDirectories(directory);
        Files.writeString(directory.resolve(name), JSON.toJson(value) + "\n");
    }
}
