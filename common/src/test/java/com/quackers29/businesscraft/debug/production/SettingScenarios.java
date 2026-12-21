package com.quackers29.businesscraft.debug.production;

import com.quackers29.businesscraft.config.DomainConfigs;
import com.quackers29.businesscraft.contract.CourierFixture;
import com.quackers29.businesscraft.config.TouristConfig;
import com.quackers29.businesscraft.entity.TouristExpiry;
import com.quackers29.businesscraft.platform.DestinationMode;
import com.quackers29.businesscraft.platform.Platform;
import com.quackers29.businesscraft.platform.PlatformLearnedRoutes;
import com.quackers29.businesscraft.production.ProductionRegistry;
import com.quackers29.businesscraft.testutil.BareWorld;
import com.quackers29.businesscraft.testutil.ProductionTestEnv;
import com.quackers29.businesscraft.testutil.RegistryFields;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.TownManager;
import com.quackers29.businesscraft.town.data.TouristAlightDecision;
import com.quackers29.businesscraft.town.data.TouristDestinationLearning;
import com.quackers29.businesscraft.town.data.VisitBuffer;
import com.quackers29.businesscraft.town.data.VisitorProcessingHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.DoubleSupplier;

import static org.junit.jupiter.api.Assertions.*;

/** Small, deterministic interventions. Each observation starts from the same explicit conditions. */
final class SettingScenarios {
    private static final UUID ORIGIN = new UUID(0, 1);
    private static final UUID NEAR = new UUID(0, 2);
    private static final UUID FAR = new UUID(0, 3);

    record Sample(Object value, double expected) {}

    interface Setup {
        void prepare(ProductionTestEnv env) throws IOException;
    }

    // This adapter passes the setting to a real component. Its in-game caller still needs separate evidence.
    interface ComponentInput extends DoubleSupplier {}

    // By default explicit setup values are preconditions. Opt in when the measure also works outside them.
    interface VariableConditions extends DoubleSupplier {}

    record Scenario(String name, String key, Map<String, ?> conditions, String metric,
                    DoubleSupplier measure, Sample before, Sample after, Setup setup) {
        Scenario(String name, String key, Map<String, ?> conditions, String metric,
                 DoubleSupplier measure, Sample before, Sample after) {
            this(name, key, conditions, metric, measure, before, after, ProductionTestEnv::loadBundledItems);
        }

        Scenario {
            if (conditions.containsKey(key) || before.value.equals(after.value)) {
                throw new IllegalArgumentException("Expected a single varying setting for " + name);
            }
        }

        // Keep the original first sample and its independently specified expectation as the shared control.
        Scenario varyCondition(String name, String setting, Sample alternative) {
            if (!(measure instanceof VariableConditions) || !conditions.containsKey(setting)) {
                throw new IllegalArgumentException("not a variable condition " + setting);
            }
            var fixed = new TreeMap<String, Object>(conditions);
            Object baseline = fixed.remove(setting);
            fixed.put(key, before.value);
            return new Scenario(name, setting, Map.copyOf(fixed), metric, measure,
                    new Sample(baseline, before.expected), alternative, setup);
        }

        double observe(Sample sample) {
            Map<String, Object> patch = new TreeMap<>(conditions);
            patch.put(key, sample.value);
            try {
                LabSettings.install(patch);
                double result = measure.getAsDouble();
                assertEquals(sample.expected, result, 1e-6, name + " " + key + "=" + sample.value + " " + metric);
                return result;
            } finally {
                DomainConfigs.reset();
            }
        }
    }

    static List<Scenario> all() {
        List<Scenario> cases = new ArrayList<>();
        fares(cases);
        routes(cases);
        research(cases);
        production(cases);
        MarketScenarios.addTo(cases);
        cases.add(new Scenario("long courier trip", "contracts.courierDeliveryMinutesPerMeter", Map.of(),
                "milliseconds", () -> CourierFixture.duration(200, 10),
                new Sample(0.05, 600000), new Sample(0.1, 1200000)));
        cases.add(new Scenario("loading floor", "contracts.courierDeliveryMinutesPerMeter", Map.of(),
                "milliseconds", () -> CourierFixture.duration(1, 10),
                new Sample(0.05, 125000), new Sample(0.1, 125000)));
        return cases;
    }

    private static Map<String, Object> fareConditions(String key, double exponent) {
        Map<String, Object> setup = new TreeMap<>(Map.of(
                "tourists.arrivalReward", "treasury", "tourists.arrivalRewardSize", 100,
                "economy.minPayoutDistance", 1, "economy.metersPerEmerald", 100,
                "economy.payoutCurveExponent", exponent, "economy.payoutReferenceBlocks", 1000,
                "economy.payoutEmeraldsPerTouristAtReference", 10.0));
        setup.remove(key);
        return setup;
    }

    private static void fare(List<Scenario> cases, String name, String key, double exponent,
                             int distance, int riders, Sample a, Sample b) {
        cases.add(new Scenario(name, key, fareConditions(key, exponent), "treasury",
                (VariableConditions) () -> arrival(distance, riders), a, b));
    }

    private static void fares(List<Scenario> cases) {
        String reference = "economy.payoutReferenceBlocks";
        fare(cases, "linear ignores reference", reference, 1, 1000, 1, new Sample(1000, 10), new Sample(500, 10));
        fare(cases, "quadratic reference", reference, 2, 1000, 1, new Sample(1000, 10), new Sample(500, 40));
        fare(cases, "quadratic rate", "economy.payoutEmeraldsPerTouristAtReference", 2, 1000, 1,
                new Sample(10.0, 10), new Sample(20.0, 20));
        fare(cases, "curve selection", "economy.payoutCurveExponent", 1, 2000, 1,
                new Sample(1.0, 20), new Sample(2.0, 40));
        fare(cases, "round after batching", "economy.metersPerEmerald", 1, 150, 3,
                new Sample(100, 4), new Sample(150, 3));
        fare(cases, "inclusive threshold", "economy.minPayoutDistance", 1, 100, 1,
                new Sample(100, 1), new Sample(101, 0));
        fare(cases, "destination share", "tourists.arrivalRewardSize", 1, 2000, 1,
                new Sample(25, 5), new Sample(50, 10));
        fare(cases, "reward mode", "tourists.arrivalReward", 1, 2000, 1,
                new Sample("none", 0), new Sample("treasury", 20));
    }

    static Town town() {
        return new Town(NEAR, new BlockPos(0, 64, 0), "Probe");
    }

    private static double arrival(int distance, int riders) {
        Town town = town();
        town.getUpgrades().accumulateFlatModifier("storage_cap_all", 1000);
        VisitBuffer buffer = new VisitBuffer();
        for (int i = 0; i < riders; i++) {
            buffer.addVisitor(ORIGIN, new BlockPos(distance, 64, 0));
            buffer.updateVisitorDistance(ORIGIN, distance);
        }
        long initial = town.getResourceCount("money");
        var visits = new VisitorProcessingHelper();
        visits.flushVisitBuffer(buffer, town, null, town.getPosition());
        long paid = town.getResourceCount("money");
        visits.flushVisitBuffer(buffer, town, null, town.getPosition());
        assertEquals(paid, town.getResourceCount("money"), "duplicate credit");
        assertEquals(riders, town.getTotalTouristsArrived());
        assertEquals((double) distance * riders, town.getTotalTouristDistance(), 1e-6);
        return paid - initial;
    }

    private static void routes(List<Scenario> cases) {
        cases.add(new Scenario("town limit", "tourists.maxTouristsPerTown",
                Map.of("tourists.minPopForTourists", 1), "can spawn", (VariableConditions) () -> {
                    Town town = town();
                    town.setPopulation(10);
                    town.getUpgrades().addFlatModifier("tourist_cap", 10);
                    town.setTouristCount(3);
                    return town.canAddMoreTourists() ? 1 : 0;
                }, new Sample(3, 0), new Sample(4, 1)));
        cases.add(new Scenario("lifetime", "tourists.touristExpiryMinutes", Map.of(), "initial ticks",
                (ComponentInput) () -> TouristExpiry.initialTicks(TouristConfig.get().expiryMinutes),
                new Sample(0.0, TouristExpiry.NEVER), new Sample(2.0, 2400)));
        cases.add(new Scenario("route memory", "tourists.autoScoreHalfLifeMinutes", Map.of(), "score after 2 min",
                () -> autoRoute(true), new Sample(1.0, 2), new Sample(2.0, 4)));
        cases.add(new Scenario("confident route", "tourists.autoMaxLearnedShare",
                Map.of("tourists.autoRandomness", 0.0), "uses learned destination",
                (VariableConditions) () -> autoRoute(false), new Sample(0.2, 0), new Sample(0.8, 1)));
        cases.add(new Scenario("unequal scores", "tourists.autoRandomness",
                Map.of("tourists.autoDistanceBias", 0.0), "weaker route selected", (VariableConditions) SettingScenarios::weakerChosen,
                new Sample(0.0, 0), new Sample(1.0, 1)));
        cases.add(new Scenario("matched decisions", "tourists.autoDistanceBias",
                Map.of("tourists.autoRandomness", 0.0), "far choices of 620", (VariableConditions) SettingScenarios::farChoices,
                new Sample(0.0, 310), new Sample(1.0, 400)));
        cases.add(new Scenario("detour", "tourists.maxTravelDistanceMultiplier", Map.of(), "credited distance",
                () -> VisitorProcessingHelper.clampTraveledDistance(900, 100),
                new Sample(1.0, 100), new Sample(2.0, 200)));
        cases.add(new Scenario("first stop", "tourists.autoRideOnBaseChance", Map.of(), "stay probability",
                () -> TouristAlightDecision.rideOnStayProbability(0, 0),
                new Sample(0.25, 0.25), new Sample(0.5, 0.5)));
        cases.add(new Scenario("mandatory exit", "tourists.autoRideOnMaxSkips",
                Map.of("tourists.autoRideOnBaseChance", 1.0), "alight",
                (VariableConditions) () -> TouristAlightDecision.shouldAlightAtOpenStop(NEAR, ORIGIN, 1000, 1,
                        RandomSource.create(42)) ? 1 : 0, new Sample(1, 1), new Sample(2, 0)));
    }

    private static double autoRoute(boolean decay) {
        var level = BareWorld.level(null);
        TownManager manager = TownManager.createHeadless();
        try {
            RegistryFields.<Map<ServerLevel, TownManager>>get(TownManager.class, "INSTANCES").put(level, manager);
            manager.addExistingTown(new Town(ORIGIN, new BlockPos(0, 64, 0), "Start"));
            manager.addExistingTown(new Town(FAR, new BlockPos(1000, 64, 0), "End"));
            Platform platform = new Platform();
            platform.setDestinationMode(DestinationMode.AUTO);
            var routes = platform.getLearnedRoutes();
            routes.recordSuccess(FAR, 0, 8, 0, 12, 0.01);
            level.gameTime = decay ? 2400 : 0;
            UUID chosen = TouristDestinationLearning.selectAutoDestination(level, platform, ORIGIN, new Random(42));
            if (decay) return routes.totalScoreFor(Set.of(FAR), ORIGIN);
            if (FAR.equals(chosen)) return 1;
            assertEquals(new UUID(0, 0), chosen);
            return 0;
        } finally {
            TownManager.clearInstances();
        }
    }

    private static double weakerChosen() {
        var routes = new PlatformLearnedRoutes();
        routes.recordSuccess(NEAR, 0, 5, 100, 12, 0.01);
        routes.recordSuccess(FAR, 0, 1, 100, 12, 0.01);
        // No jitter consumes only the first roll (median, stronger wins). With jitter, cover
        // both map orders by suppressing the second route or selecting it at the upper tail.
        for (double second : List.of(0.01, 0.99)) {
            Random random = new Random(0) {
                int i;
                @Override public double nextDouble() {
                    return switch (i++) { case 0 -> 0.5; case 1 -> second; default -> second < 0.5 ? 0.5 : 0.99; };
                }
            };
            UUID pick = routes.pickWeightedDestination(random, Set.of(NEAR, FAR), ORIGIN);
            if (FAR.equals(pick)) return 1;
            assertEquals(NEAR, pick);
        }
        return 0;
    }

    private static int farChoices() {
        PlatformLearnedRoutes routes = new PlatformLearnedRoutes();
        for (UUID id : List.of(NEAR, FAR)) routes.recordSuccess(id, 0, 5.0, 100, 12, 0.01);
        // Sample the centre of each probability interval. Equal scores give 1/2 without bias,
        // and 2/(2+1.1) at bias 1, independent of map iteration order.
        Random draws = new Random(0) {
            int i;
            @Override public double nextDouble() { return (i++ + 0.5) / 620; }
        };
        int far = 0;
        Set<UUID> valid = Set.of(NEAR, FAR);
        for (int i = 0; i < 620; i++) {
            UUID pick = routes.pickWeightedDestination(draws, valid, ORIGIN, id -> id.equals(FAR) ? 1000 : 100);
            assertTrue(valid.contains(pick));
            if (FAR.equals(pick)) far++;
        }
        return far;
    }

    private static void production(List<Scenario> cases) {
        Setup recipe = env -> {
            env.loadBundledItems();
            env.writeCsv("productions.csv",
                    "prod_id,display_name,base_cycle_time_minutes,inputs,conditions,outputs,group,max_batches\n"
                    + "probe_farm,Farm,0.1,wu:10,,food:1,farming,5\n");
            ProductionRegistry.load();
            assertNotNull(ProductionRegistry.get("probe_farm"));
        };
        Setup hunger = env -> {
            recipe.prepare(env);
            env.writeNeeds("diet,Food,,0.1,food:1*pop=10,starve\n");
        };
        cases.add(new Scenario("unfed town", "production.starvationPopulationLoss",
                Map.of("production.speedMultiplier", 1.0, "production.minPopForUpkeep", 2), "population",
                (VariableConditions) SettingScenarios::unfed, new Sample(0, 8), new Sample(3, 5), hunger));
        cases.add(new Scenario("upkeep floor", "production.minPopForUpkeep",
                Map.of("production.speedMultiplier", 1.0, "production.starvationPopulationLoss", 10), "population",
                (VariableConditions) SettingScenarios::unfed, new Sample(3, 3), new Sample(7, 7), hunger));
        var batches = new Scenario("extra batches", "production.labourReservePercent",
                Map.of("production.speedMultiplier", 1.0, "production.labourAllocation", true,
                        "economy.buyWhenCheaper", false, "economy.idleWageShare", 0.0,
                        "economy.reserveFloorLow", 100, "economy.reserveFloorHigh", 300), "food", (VariableConditions) () -> {
                    Town town = town();
                    town.getUpgrades().addFlatModifier("wu_cap", 100);
                    town.getUpgrades().addFlatModifier("storage_cap_all", 1000);
                    town.getUpgrades().addFlatModifier("probe_farm", 1);
                    town.setWorkUnits(45);
                    runSixSeconds(town);
                    long food = town.getResourceCount("food");
                    assertEquals(45, town.getWorkUnits() + food * 10, "work paid for every batch");
                    return food;
                }, new Sample(5, 4), new Sample(25, 2), recipe);
        cases.add(batches);
        // Without allocation the mill runs a single batch, still charging ten work units.
        cases.add(batches.varyCondition("single batch fallback", "production.labourAllocation", new Sample(false, 1)));
        cases.add(new Scenario("recipe pace", "production.speedMultiplier", Map.of(), "cycle minutes",
                () -> town().getProduction().getCycleMinutes(ProductionRegistry.get("probe_farm")),
                new Sample(1.0, 0.1), new Sample(2.0, 0.05), recipe));
    }

    private static void runSixSeconds(Town town) {
        for (int i = 0; i < 120; i++) town.getProduction().tick();
    }

    private static double unfed() {
        Town town = town();
        town.setPopulation(8);
        runSixSeconds(town);
        return town.getPopulation();
    }

    private static void research(List<Scenario> cases) {
        cases.add(new Scenario("penalised research", "research.minSpeedModifier",
                Map.of("research.speedMultiplier", 2.0), "speed", (VariableConditions) () -> {
                    var upgrades = town().getUpgrades();
                    upgrades.addFlatModifier("research", -2f);
                    return upgrades.getResearchSpeed();
                }, new Sample(0.25, 0.5), new Sample(0.5, 1)));
        cases.add(new Scenario("accelerated research", "research.speedMultiplier",
                Map.of("research.minSpeedModifier", 0.1), "speed", (VariableConditions) () -> {
                    var upgrades = town().getUpgrades();
                    upgrades.addFlatModifier("research", 0.5f);
                    return upgrades.getResearchSpeed();
                }, new Sample(1.0, 1.5), new Sample(2.0, 3)));
    }
}
