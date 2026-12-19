package com.quackers29.businesscraft.town.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.quackers29.businesscraft.config.EconomyConfig;
import com.quackers29.businesscraft.config.TouristConfig;
import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.testutil.ProductionTestEnv;
import com.quackers29.businesscraft.testutil.RegistryFields;
import com.quackers29.businesscraft.testutil.StatefulWalk;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.util.GameClock;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.LongSupplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Generated and pinned tourist payment sequences. See "Tourist payments" in tools/contract-testing.md. */
class TourismWalkTest {
    private static final Gson JSON = new GsonBuilder().setPrettyPrinting().create();
    private static final int BUDGET = 96;
    private static final int STEPS = 180;

    private final Map<String, Integer> coverage = new TreeMap<>();
    private final TouristConfig tourists = TouristConfig.get();
    private final EconomyConfig economy = EconomyConfig.get();
    private final LongSupplier clock = RegistryFields.get(GameClock.class, "source");
    private ProductionTestEnv env;

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @BeforeEach
    void setup(@TempDir Path root) throws IOException {
        env = ProductionTestEnv.install(root);
        env.writeCsv("items.csv", "item_id,display_name,mc_item_id,equivalents,base_price\n"
                + "money,Money,minecraft:emerald,,1\n");
        env.loadBundledItems();
        TouristConfig.use(new TouristConfig());
        TouristConfig.get().arrivalRewardSize = TourismWalk.BONUS_PERCENT;
        TouristConfig.get().maxTravelDistanceMultiplier = 2;
        EconomyConfig.use(new EconomyConfig());
        EconomyConfig.get().metersPerEmerald = TourismWalk.BLOCKS_PER_EMERALD;
        EconomyConfig.get().minPayoutDistance = TourismWalk.MIN_PAID_BLOCKS;
        EconomyConfig.get().payoutCurveExponent = 1;
        EconomyConfig.get().milestonesEnabled = false;
        // Long walks must not push unclaimed fares off the board. Eviction has its own test.
        EconomyConfig.get().paymentBoardMaxRewards = 100_000;
    }

    @AfterEach
    void close() {
        TouristConfig.use(tourists);
        EconomyConfig.use(economy);
        GameClock.set(clock);
        env.close();
    }

    private record Trace(int version, String scenario, List<String> actions) {}

    private TourismWalk fresh() {
        return new TourismWalk(coverage);
    }

    private StatefulWalk.Failure replay(String trace) {
        return StatefulWalk.replay(this::fresh, List.of(trace.split(" ")), BUDGET);
    }

    @Test
    void campaign() throws IOException {
        String replay = System.getProperty("walk.replay");
        String seed = System.getProperty("walk.seed");
        int steps = Integer.getInteger("walk.steps", STEPS);
        long[] seeds = seed == null ? new long[]{29, 97, 101, 751} : new long[]{Long.parseLong(seed)};
        int actions = 0;
        if (replay != null) {
            Trace trace = JSON.fromJson(Files.readString(Path.of(replay)), Trace.class);
            if (trace.version != 1 || !"tourism".equals(trace.scenario)) {
                throw new IllegalArgumentException("expected a version 1 tourism trace");
            }
            verify("replay", StatefulWalk.replay(this::fresh, trace.actions, BUDGET));
            actions = trace.actions.size();
        } else {
            for (long s : seeds) {
                verify("seed " + s, StatefulWalk.generate(this::fresh, s, steps, BUDGET));
                actions += steps;
            }
        }
        if (replay == null && seed == null && steps == STEPS) {
            for (String key : List.of("WAITING.poll.WAITING", "WAITING.wait.IDLE", "WAITING.flush.IDLE",
                    "IDLE.flush.IDLE", "WAITING.stop.IDLE", "WAITING.crash.IDLE", "IDLE.crash.IDLE",
                    "WAITING_NOBONUS.wait.IDLE_NOBONUS")) {
                assertTrue(coverage.containsKey(key), "default campaign covers " + key);
            }
        }
        write("summary.json", Map.of("status", "pass", "actions", actions, "transitions", coverage,
                "source", replay == null ? Arrays.toString(seeds) : "replay"));
    }

    @Test
    void workedExamples() {
        for (String trace : List.of(
                // Two origins are separate batches: 800 blocks pay 8, 1500 pay 15.
                "near:800 far:1500 wait wait",
                // The limit is twice the straight line: 400 blocks away is paid for 800 at most.
                "near:5000 wait",
                // The average trip decides whether the batch is paid at all.
                "near:50 near:100 wait near:50 near:150 wait",
                // Flushing again pays nothing. The same origin's next trip pays again.
                "far:1500 flush flush poll wait far:1500 flush",
                // A save in the middle of a batch, then an ordinary stop, then one more trip.
                "far:700 poll stop stop far:700 wait crash wait",
                // Arrivals that were waiting when the server crashed are gone. Nothing pays later.
                "far:900 crash flush wait far:900 wait",
                // No bonus, and a bonus paid in happiness, leave the fares alone.
                "bonus:none far:1500 wait bonus:happiness far:1500 wait bonus:treasury far:1500 wait claim flush",
                // 3 + 3 quarters: the part emerald is still there after a save.
                "near:300 wait stop near:300 wait stop near:200 wait")) {
            StatefulWalk.Failure failure = replay(trace);
            assertNull(failure, () -> trace + " broke " + failure);
        }
    }

    /** 1000 + 1000 + 1100 blocks are worth exactly 31 emeralds. */
    @Test
    void wholeFaresAreNotCutShortByRounding() {
        assertNull(replay("far:1000 far:1000 far:1100 wait"));
    }

    /** A disposable copy of the machine whose flush credits the last payment again when nothing is waiting. */
    private TourismWalk payingTwice() {
        return new TourismWalk(new TreeMap<>()) {
            @Override
            void pay(VisitBuffer visits, Town town) {
                boolean idle = visits.getVisitorCount() == 0;
                super.pay(visits, town);
                var rewards = town.getPaymentBoard().getUnclaimedRewards();
                if (idle && !rewards.isEmpty()) {
                    town.getPaymentBoard().addReward(RewardSource.TOURIST_ARRIVAL,
                            new ArrayList<>(rewards.get(0).getRewards()), "ALL");
                }
            }
        };
    }

    @Test
    void aDuplicatedCreditIsFoundAndReduced() {
        var failure = StatefulWalk.generate(this::payingTwice, 29, STEPS, BUDGET);

        assertNotNull(failure);
        assertEquals("fare.total", failure.rule());
        assertTrue(failure.repeatable());
        // One paid arrival and the flush that repeats it. Payment itself takes one action in between.
        assertEquals(3, failure.reduced().size(), () -> failure.reduced().toString());
        assertTrue(List.of("flush", "stop").contains(failure.reduced().get(2)));
        assertNotNull(StatefulWalk.replay(this::payingTwice, failure.reduced(), 0));
        assertNull(StatefulWalk.replay(this::fresh, failure.reduced(), 0), "the real code passes the same trace");
        System.out.println("TOURISM_FAULT seed=29 after=" + failure.original().size()
                + " reduced=" + String.join(" ", failure.reduced()) + " detail=" + failure.detail());
    }

    private void verify(String source, StatefulWalk.Failure failure) throws IOException {
        if (failure == null) return;
        write("original.json", new Trace(1, "tourism", failure.original()));
        write("reduced.json", new Trace(1, "tourism", failure.reduced()));
        write("summary.json", Map.of("status", "fail", "rule", failure.rule(), "source", source,
                "actions", failure.original().size(), "reduced", failure.reduced().size(),
                "repeatable", failure.repeatable(), "detail", String.valueOf(failure.detail()),
                "action", failure.action()));
        throw new AssertionError(source + " " + failure.rule() + " " + failure.detail() + " after "
                + failure.original().size() + " actions, reduced to " + failure.reduced(), failure.cause());
    }

    /** {@code walk.output} names this run's contract directory; tourism gets the same run ID beside it. */
    private static void write(String name, Object value) throws IOException {
        String contracts = System.getProperty("walk.output");
        if (contracts == null) return;
        Path run = Path.of(contracts);
        Path directory = run.getParent().resolveSibling("tourism").resolve(run.getFileName());
        Files.createDirectories(directory);
        Files.writeString(directory.resolve(name), JSON.toJson(value) + "\n");
    }
}
