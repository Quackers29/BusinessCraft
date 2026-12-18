package com.quackers29.businesscraft.config;

import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/** Discover the saved keys, including aliases, through the same interface as the TOML writer. */
class GeneratedConfigTest {
    private static Map<String, Object> snapshot() {
        Map<String, Object> values = new TreeMap<>();
        DomainConfigs.save((key, value, comment) -> assertNull(values.put(key, value), key));
        return values;
    }

    @TestFactory
    Stream<DynamicTest> everySettingRejectsMalformedInputInIsolation() {
        DomainConfigs.load(new ConfigReader(k -> null));
        var defaults = snapshot();
        DomainConfigs.reset();
        return defaults.entrySet().stream().map(entry -> DynamicTest.dynamicTest(entry.getKey(), () -> {
            String key = entry.getKey();
            try {
                for (Object sample : invalidSamples(entry.getValue())) {
                    ConfigReader reader = new ConfigReader(k -> k.equals(key) ? sample : defaults.get(k));
                    DomainConfigs.load(reader);
                    String context = key + " received " + sample;
                    assertTrue(reader.problems().stream().anyMatch(p -> p.contains(key)), context);
                    assertEquals(defaults, snapshot(), context);
                }
                if (entry.getValue() instanceof Boolean flag) {
                    DomainConfigs.load(new ConfigReader(k -> k.equals(key) ? !flag : defaults.get(k)));
                    var expected = new TreeMap<>(defaults);
                    expected.put(key, !flag);
                    assertEquals(expected, snapshot());
                }
            } finally {
                DomainConfigs.reset();
            }
        }));
    }

    private static List<?> invalidSamples(Object value) {
        if (value instanceof Double) {
            return List.of("bad", "NaN", Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY);
        }
        if (value instanceof Integer) {
            return List.of("bad", Double.NaN, 1.5, 4294967297L);
        }
        if (value instanceof List<?> list && !list.isEmpty() && list.get(0) instanceof Integer) {
            return List.of("bad", List.of(2, 1), List.of(1, 1), List.of(1.5), List.of(4294967297L));
        }
        if (value instanceof Boolean || value instanceof String || value instanceof List<?>) {
            return List.of(42);
        }
        throw new AssertionError("Add probes for new setting type " + value.getClass());
    }
}
