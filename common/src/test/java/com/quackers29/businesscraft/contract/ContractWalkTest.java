package com.quackers29.businesscraft.contract;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.quackers29.businesscraft.config.ContractConfig;
import com.quackers29.businesscraft.data.codec.MarketCodec;
import com.quackers29.businesscraft.economy.GlobalMarket;
import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.testutil.ProductionTestEnv;
import com.quackers29.businesscraft.testutil.RegistryFields;
import com.quackers29.businesscraft.testutil.StatefulWalk;
import com.quackers29.businesscraft.util.GameClock;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.LongSupplier;

@TestMethodOrder(MethodOrderer.MethodName.class)
class ContractWalkTest {
    private static final Gson JSON = new GsonBuilder().setPrettyPrinting().create();
    private static final int BUDGET = 96;
    private final Map<String, Integer> coverage = new TreeMap<>();
    private final ContractConfig config = ContractConfig.get();
    private final LongSupplier clock = RegistryFields.get(GameClock.class, "source");
    private final CompoundTag market = new CompoundTag();
    private Runnable marketCallback;
    private ProductionTestEnv env;

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @BeforeEach
    void setup(@TempDir Path root) throws IOException, ReflectiveOperationException {
        var callback = GlobalMarket.class.getDeclaredField("dirtyCallback");
        callback.setAccessible(true);
        marketCallback = (Runnable) callback.get(GlobalMarket.get());
        MarketCodec.write(GlobalMarket.get(), market);
        GameClock.set(() -> ContractWalk.NOW);
        ContractConfig.use(new ContractConfig());
        ContractConfig.get().courierBlocksPerEmerald = 10;
        env = ProductionTestEnv.install(root);
        env.writeCsv("items.csv", "item_id,display_name,mc_item_id,equivalents,base_price\n"
                + "iron,Iron,minecraft:iron_ingot,,1\nmoney,Money,minecraft:emerald,,1\n");
        env.loadBundledItems();
    }

    @AfterEach
    void close() {
        env.close();
        ContractConfig.use(config);
        GameClock.set(clock);
        MarketCodec.read(GlobalMarket.get(), market);
        GlobalMarket.get().setDirtyCallback(marketCallback);
    }

    private ContractWalk fresh() {
        return new ContractWalk(coverage);
    }

    private record Trace(int version, String scenario, List<String> actions) {}

    @Test
    void campaign() throws IOException {
        String replay = System.getProperty("walk.replay");
        String seed = System.getProperty("walk.seed");
        int steps = Integer.getInteger("walk.steps", 180);
        long[] seeds = seed == null ? new long[]{29, 97, 101, 751} : new long[]{Long.parseLong(seed)};
        int actions = 0;
        if (replay != null) {
            Trace trace = JSON.fromJson(Files.readString(Path.of(replay)), Trace.class);
            if (trace.version != 1 || !"contracts".equals(trace.scenario)) {
                throw new IllegalArgumentException("expected a version 1 contracts trace");
            }
            verify("replay", StatefulWalk.replay(this::fresh, trace.actions, BUDGET));
            actions = trace.actions.size();
        } else {
            for (long s : seeds) {
                verify("seed " + s, StatefulWalk.generate(this::fresh, s, steps, BUDGET));
                actions += steps;
            }
        }
        if (replay == null && seed == null && steps == 180) {
            for (String key : List.of("OPEN.expire.SOLD", "COURIER.drop.PAID", "COURIER.expire.MAIL",
                    "MAIL.expire.DONE", "COURIER.reload.COURIER", "PAID.reload.PAID")) {
                StatefulWalk.expect("default campaign covers " + key, true, coverage.containsKey(key));
            }
        }
        write("summary.json", Map.of("status", "pass", "actions", actions, "transitions", coverage,
                "source", replay == null ? java.util.Arrays.toString(seeds) : "replay"));
    }

    @Test
    void regressions() throws IOException {
        for (String trace : List.of(
                "list:13 b:32 a:39 withdrawA",
                "list:12 a:7 reload b:20 withdrawB expire",
                "list:20 b:10 a:21 expire assign drop:3 reload expire drop:17 expire drop:1 clear",
                "list:10 a:11 expire assign drop:5 drop:99 reload tick drop:1 clear",
                "list:10 a:11 b:6 expire assign drop:3 reload clear drop:9",
                "list:10 a:11 a:19 b:12 reload cancel cancel tick")) {
            verify("example", StatefulWalk.replay(this::fresh, List.of(trace.split(" ")), BUDGET));
        }
    }

    private void verify(String source, StatefulWalk.Failure failure) throws IOException {
        if (failure == null) return;
        write("original.json", new Trace(1, "contracts", failure.original()));
        write("reduced.json", new Trace(1, "contracts", failure.reduced()));
        write("summary.json", Map.of("status", "fail", "rule", failure.rule(), "source", source,
                "actions", failure.original().size(), "reduced", failure.reduced().size(),
                "repeatable", failure.repeatable(), "attempts", failure.attempts(),
                "detail", String.valueOf(failure.detail()), "action", failure.action()));
        throw new AssertionError(source + " " + failure.rule() + " " + failure.detail() + " after "
                + failure.original().size() + " actions, reduced to " + failure.reduced().size()
                + " " + failure.reduced().stream().limit(12).toList(), failure.cause());
    }

    private static void write(String name, Object value) throws IOException {
        String directory = System.getProperty("walk.output");
        if (directory == null) return;
        Path path = Path.of(directory);
        Files.createDirectories(path);
        Files.writeString(path.resolve(name), JSON.toJson(value) + "\n");
    }
}
