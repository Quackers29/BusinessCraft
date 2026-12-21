package com.quackers29.businesscraft.testutil;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class InteractionProbeTest {
    private static final Map<String, Object> DEFAULTS = Map.of("x", 0, "newFlag", false);

    @Test void aNewFlagCanRevealAnOtherwiseHiddenEffect() {
        var probe = new InteractionProbe(patch -> Boolean.TRUE.equals(patch.get("newFlag"))
                ? (int) patch.get("x") : 0);
        var report = probe.run(DEFAULTS, Map.of(), "x", 1, 5, Map.of("newFlag", List.of(true)));
        assertEquals(new InteractionProbe.Pair(0, 0), report.control());
        assertEquals(new InteractionProbe.Pair(1, 5), report.trials().get(0).observed());
        assertEquals(report.trials().get(0).observed(), report.trials().get(0).repeated());
        assertEquals(report.control(), report.restored());
    }

    @Test void oneValidCornerCannotStandInForAnEntirePair() {
        var probe = new InteractionProbe(patch -> {
            if (Boolean.TRUE.equals(patch.get("newFlag")) && (int) patch.get("x") == 5) {
                throw new InteractionProbe.Inadmissible("clamped");
            }
            return 0;
        });
        var report = probe.run(DEFAULTS, Map.of(), "x", 1, 5, Map.of("newFlag", List.of(true)));
        assertTrue(report.trials().isEmpty());
        assertEquals(Map.of("newFlag", "clamped"), report.skipped());
    }

    @Test void anOrderDependentResultFailsBeforeItCanBecomeEvidence() {
        AtomicInteger calls = new AtomicInteger();
        var probe = new InteractionProbe(patch -> Boolean.TRUE.equals(patch.get("newFlag"))
                ? calls.incrementAndGet() : 0);
        var error = assertThrows(AssertionError.class, () ->
                probe.run(DEFAULTS, Map.of(), "x", 1, 5, Map.of("newFlag", List.of(true))));
        assertTrue(error.getMessage().contains("newFlag=true response changed on replay"));
    }

    @Test void aLeakedSettingFailsEvenWhenChangedPairsAreRepeatable() {
        AtomicInteger state = new AtomicInteger();
        var probe = new InteractionProbe(patch -> {
            if (Boolean.TRUE.equals(patch.get("newFlag"))) state.set(100);
            return state.get();
        });
        var error = assertThrows(AssertionError.class, () ->
                probe.run(DEFAULTS, Map.of(), "x", 1, 5, Map.of("newFlag", List.of(true))));
        assertTrue(error.getMessage().contains("control response changed on replay"));
    }

    @Test void measurementFailuresCannotBeClassifiedAsInvalidSettings() {
        var probe = new InteractionProbe(patch -> {
            if (Boolean.TRUE.equals(patch.get("newFlag"))) throw new IllegalArgumentException("missing stock");
            return 1;
        });
        var error = assertThrows(AssertionError.class, () ->
                probe.run(DEFAULTS, Map.of(), "x", 1, 5, Map.of("newFlag", List.of(true))));
        assertTrue(error.getMessage().contains("missing stock"));
    }
}
