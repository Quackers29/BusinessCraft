package com.quackers29.businesscraft.debug.production;

import com.quackers29.businesscraft.client.showcase.ProductionRailPlan;
import com.quackers29.businesscraft.config.DomainConfigs;
import com.quackers29.businesscraft.config.EconomyConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class EconomyLabTest {
    @AfterEach
    void reset() {
        DomainConfigs.reset();
    }

    @Test
    void buildsUniqueTypedCandidatesAndAlwaysKeepsTheControlFirst() {
        LabSettings.install(Map.of());
        var current = LabSettings.read();
        var rows = LabSettings.grid("economy.payoutCurveExponent=1,2,2/production.labourReservePercent=25,35");
        var control = Map.of("economy.payoutCurveExponent", current.get("economy.payoutCurveExponent"),
                "production.labourReservePercent", current.get("production.labourReservePercent"));
        assertEquals(control, rows.get(0));
        assertEquals(rows.size(), rows.stream().distinct().count());
        var expected = new java.util.HashSet<Map<String, ?>>();
        expected.add(control);
        for (double exponent : List.of(1.0, 2.0)) {
            for (int reserve : List.of(25, 35)) {
                expected.add(Map.of("economy.payoutCurveExponent", exponent, "production.labourReservePercent", reserve));
            }
        }
        assertEquals(expected, new java.util.HashSet<>(rows));
        assertEquals("# Review and merge these keys into the existing sections.\n\n[economy]\n"
                + "payoutCurveExponent = 2.0\n\n[production]\nlabourReservePercent = 35\n",
                LabSettings.toml(Map.of("economy.payoutCurveExponent", 2.0, "production.labourReservePercent", 35)));
    }

    @Test
    void pairedImpactCountsOffsettingEffectsAndIgnoresPerformanceNoise() {
        LabImpact result = new LabImpact();
        var before = Map.of("pop", 10.0, "perf.wall_seconds", 1.0);
        result.compare(before, Map.of("pop", 9.0));
        result.compare(before, Map.of("pop", 11.0, "extra", 0.0));
        result.compare(before, Map.of("pop", 10.0, "perf.wall_seconds", 8.0));
        assertEquals(2, result.affected);
        assertEquals(2, result.changes.size());
        assertEquals("train,1,extra,1,1,0,,,\ntrain,1,pop,2,0,0,0,-1,1\n", result.csv("train", 1));
    }

    @Test
    void probesDiscoverNumericKeysAndChangeOneAtATime() {
        var rows = LabSettings.probe("economy.*");
        assertTrue(rows.get(0).isEmpty());
        assertTrue(rows.stream().anyMatch(row -> row.containsKey("economy.reserveBuyHours")));
        assertTrue(rows.stream().skip(1).allMatch(row -> row.size() == 1));
        assertEquals(List.of(19, 31), LabSettings.inspect("production.labourReservePercent", 25).accepted());
        assertThrows(IllegalArgumentException.class, () -> LabSettings.probe("unknown.*"));
    }

    @Test
    void willNotScoreClampedUnknownOrNonFiniteValues() {
        for (String spec : List.of("economy.reserveBuyHours=0", "economy.reserveBuyHours=150/economy.reserveSellHours=100",
                "economy.wage=NaN", "economy.fake=99", "economy.wage=2/economy.wage=1",
                "production.labourReservePercent=110", "production.labourReservePercent=0.5")) {
            assertThrows(IllegalArgumentException.class, () -> LabSettings.grid(spec), spec);
        }
        assertThrows(IllegalArgumentException.class, () -> LabSettings.weights("perf.wall_seconds=1"));
        assertThrows(IllegalArgumentException.class, () -> LabSettings.weights("pop.end_total=NaN"));
    }

    @Test
    void aHigherMeanCannotHideStarvationOrACollapseInDeliveries() {
        var normal = new EconomyLab.Observation(1, 200, 10, 100);
        assertFalse(new EconomyLab.Observation(2, 200, 9, 100).safeAgainst(normal));
        assertFalse(new EconomyLab.Observation(2, 180, 10, 100).safeAgainst(normal));
        assertFalse(new EconomyLab.Observation(2, 200, 10, 89).safeAgainst(normal));
        assertTrue(new EconomyLab.Observation(2, 190, 10, 90).safeAgainst(normal));
        var trial = new EconomyLab.Trial(0, 1, true, List.of(normal));
        assertFalse(trial.improves(trial));
        assertFalse(new EconomyLab.Trial(1, 2, false, List.of()).improves(trial));
        assertTrue(new EconomyLab.Trial(1, 2, true, List.of()).improves(trial));
    }

    @Test
    void failedLegacyOverridesRestoreEarlierChanges() {
        var overrides = new LinkedHashMap<String, String>();
        overrides.put("config:economy.wage", "0.95");
        overrides.put("config:bad.key", "5");
        double before = EconomyConfig.get().wage;
        assertThrows(IllegalArgumentException.class, () -> SimOverrides.applyConfig(overrides));
        assertEquals(before, EconomyConfig.get().wage);
    }

    @Test
    void physicalLayoutsHaveStraightNonOverlappingLinksAndUniquePlatforms() {
        var sizes = Map.of("chain", 11, "columns", 8, "bypass", 8, "islands", 10);
        for (var topology : sizes.entrySet()) {
            for (String spacing : List.of("26", "26c", "120", "300")) {
                String name = spacing + "-" + topology.getKey();
                var plan = ProductionRailPlan.live(name);
                assertEquals(name, plan.toString());
                var links = plan.links();
                assertEquals(topology.getValue(), links.size());
                assertEquals(links.size(), links.stream().map(ProductionRailPlan.Link::from).distinct().count());
                assertEquals(links.size(), links.stream().map(ProductionRailPlan.Link::to).distinct().count());
                for (var link : links) {
                    assertTrue(plan.x(link.from()) == plan.x(link.to()) ^ plan.z(link.from()) == plan.z(link.to()));
                    assertTrue(plan.length(link) > 2 * ProductionRailPlan.STOP_OFFSET);
                }
            }
        }
        assertThrows(IllegalArgumentException.class, () -> ProductionRailPlan.live("26-direct"));
        assertThrows(IllegalArgumentException.class, () -> ProductionRailPlan.live("120c-chain"));
    }

    @Test
    void worldNamesSpecifyNetworkAndGeometry() {
        assertEquals(new ProductionRailPlan(26, true, ProductionRailPlan.Network.LOCAL), ProductionRailPlan.parse("26c-local"));
        assertThrows(IllegalArgumentException.class, () -> ProductionRailPlan.parse("19-hub"));
        assertThrows(IllegalArgumentException.class, () -> ProductionRailPlan.parse("26c-random"));
    }
}
