package com.quackers29.businesscraft.debug.production;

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
        var rows = LabSettings.grid("economy.reserveBuyHours=24,48,48/production.labourReservePercent=25,35");
        assertEquals(4, rows.size());
        assertEquals(Map.of("economy.reserveBuyHours", 48.0, "production.labourReservePercent", 25), rows.get(0));
        assertEquals("# Review and merge these keys into the existing sections.\n\n[economy]\n"
                + "reserveBuyHours = 24.0\n\n[production]\nlabourReservePercent = 35\n",
                LabSettings.toml(rows.get(2)));
    }

    @Test
    void probesDiscoverNumericKeysAndChangeOneAtATime() {
        var rows = LabSettings.probe("economy.*");
        assertTrue(rows.get(0).isEmpty());
        assertTrue(rows.stream().anyMatch(row -> row.containsKey("economy.reserveBuyHours")));
        assertTrue(rows.stream().skip(1).allMatch(row -> row.size() == 1));
        assertEquals(List.of(Map.of(), Map.of("production.labourReservePercent", 19),
                Map.of("production.labourReservePercent", 31)), LabSettings.probe("production.labourReservePercent"));
        assertThrows(IllegalArgumentException.class, () -> LabSettings.probe("unknown.*"));
    }

    @Test
    void willNotScoreClampedUnknownOrNonFiniteValues() {
        for (String spec : List.of("economy.reserveBuyHours=0", "economy.reserveBuyHours=150",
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
    void worldNamesSpecifyNetworkAndGeometry() {
        assertEquals(new EconomyLab.World(26, true, SimTransit.Network.LOCAL), EconomyLab.World.parse("26c-local"));
        assertThrows(IllegalArgumentException.class, () -> EconomyLab.World.parse("19-hub"));
        assertThrows(IllegalArgumentException.class, () -> EconomyLab.World.parse("26c-random"));
    }
}
