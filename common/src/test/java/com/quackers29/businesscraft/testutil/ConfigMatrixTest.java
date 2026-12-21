package com.quackers29.businesscraft.testutil;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.BiConsumer;

import static org.junit.jupiter.api.Assertions.*;

class ConfigMatrixTest {
    private static final ConfigMatrix.Candidates LEVELS = new ConfigMatrix.Candidates(List.of(1, 2), "bad");
    private static final List<String> KEYS = List.of("limit", "mode", "newOption", "noise", "target");

    private static ConfigMatrix.Report run(List<String> keys,
                                            BiConsumer<Map<String, Object>, ConfigMatrix.Load> fault) {
        return new ConfigMatrix(inputs -> {
            var values = new TreeMap<String, Object>();
            var errors = new TreeSet<String>();
            for (String key : keys) {
                Object value = inputs.getOrDefault(key, 0);
                if ("bad".equals(value)) {
                    errors.add(key);
                    value = 0;
                }
                values.put(key, value);
            }
            var load = new ConfigMatrix.Load(values, errors);
            fault.accept(inputs, load);
            return load;
        }, ignored -> {}).exercise(key -> LEVELS);
    }

    @Test void aNewSavedFieldGetsProbesAndInteractionChecksWithoutRegistration() {
        var old = run(List.of("limit", "mode"), (input, load) -> {});
        var next = run(KEYS, (input, load) -> {});
        assertEquals(2, old.axes().size());
        assertEquals(KEYS, next.axes().stream().map(ConfigMatrix.Axis::key).toList());
        assertEquals(List.of(0, 1, 2), next.axes().get(2).valid());
        assertEquals(16, next.rows().stream().map(row -> row.substring(1, 3)).distinct().count());
        assertEquals(next, run(KEYS, (input, load) -> {}));
    }

    @Test void twoValidInputsCanCorruptAnUnrelatedField() {
        var failure = assertThrows(AssertionError.class, () -> run(KEYS, (input, load) -> {
            if (Integer.valueOf(2).equals(input.get("limit")) && Integer.valueOf(1).equals(input.get("newOption"))) {
                load.saved().put("target", 42);
            }
        }));
        assertTrue(failure.getMessage().contains("clean changed target"), failure::getMessage);
        assertTrue(failure.getMessage().contains("inputs {limit=2, newOption=1}"), failure::getMessage);
    }

    @Test void anInvalidNeighbourMayNotWipeAnAcceptedValue() {
        var failure = assertThrows(AssertionError.class, () -> run(KEYS, (input, load) -> {
            if ("bad".equals(input.get("limit")) && Integer.valueOf(1).equals(input.get("mode"))) {
                load.saved().put("mode", 0);
            }
        }));
        assertTrue(failure.getMessage().contains("mixed changed mode"), failure::getMessage);
        assertTrue(failure.getMessage().contains("inputs {limit=bad, mode=1}"), failure::getMessage);
    }

    @Test void twoFailuresMustBothBeReported() {
        var failure = assertThrows(AssertionError.class, () -> run(KEYS, (input, load) -> {
            if (load.rejected().contains("limit")) load.rejected().remove("mode");
        }));
        assertTrue(failure.getMessage().contains("mixed missed rejection mode"), failure::getMessage);
        assertTrue(failure.getMessage().contains("inputs {limit=bad, mode=bad}"), failure::getMessage);
    }
}
