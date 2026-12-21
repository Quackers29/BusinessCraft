package com.quackers29.businesscraft.config;

import com.google.gson.GsonBuilder;
import com.quackers29.businesscraft.testutil.ConfigMatrix;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

/** The only mod-specific parts are the read/write boundary and three ordered pairs. */
class ConfigInteractionTest {
    private record Bounds(String low, String high) {}
    private static final List<Bounds> BOUNDS = List.of(
            new Bounds("economy.reserveBuyHours", "economy.reserveSellHours"),
            new Bounds("economy.reserveFloorLow", "economy.reserveFloorHigh"),
            new Bounds("economy.wage", "economy.maxWage"));

    @Test void generatedPairsPreserveIndependentSettings() throws IOException {
        try {
            var defaults = load(Map.of()).saved();
            var matrix = new ConfigMatrix(ConfigInteractionTest::load, ConfigInteractionTest::applyBounds);
            var report = matrix.exercise(key -> candidates(key, defaults));
            String output = System.getProperty("businesscraft.configEvidence");
            if (output != null) {
                Files.createDirectories(Path.of(output));
                Files.writeString(Path.of(output, "matrix.json"), new GsonBuilder().disableHtmlEscaping().create()
                        .toJson(report) + "\n");
            }
        } finally {
            DomainConfigs.reset();
        }
    }

    private static ConfigMatrix.Load load(Map<String, Object> patch) {
        var reader = new ConfigReader(patch::get);
        DomainConfigs.load(reader);
        var values = new TreeMap<String, Object>();
        DomainConfigs.save((key, value, comment) -> {
            if (values.put(key, value) != null) throw new AssertionError("duplicate setting " + key);
        });
        var problems = new TreeSet<String>();
        for (String problem : reader.problems()) {
            problems.add(problem.split("[ =]", 2)[0]);
        }
        return new ConfigMatrix.Load(values, problems);
    }

    private static void applyBounds(Map<String, Object> values) {
        for (var bounds : BOUNDS) {
            if (values.get(bounds.low) instanceof Number low && values.get(bounds.high) instanceof Number high
                    && low.doubleValue() > high.doubleValue()) {
                values.put(bounds.high, low);
            }
        }
    }

    private static ConfigMatrix.Candidates candidates(String key, Map<String, Object> defaults) {
        Object value = defaults.get(key);
        var samples = new ArrayList<Object>();
        // Force each supported pair across its ordering boundary, even after defaults change.
        for (var bounds : BOUNDS) {
            if (key.equals(bounds.low) && defaults.get(bounds.high) instanceof Number high) {
                if (value instanceof Integer) samples.add(high.intValue() + 1);
                else samples.add(high.doubleValue() + 1.0);
            }
        }
        if (value instanceof Integer n) {
            samples.addAll(List.of(0, 1, n - 1, n + 1, -1, 100, 101, Integer.MIN_VALUE, Integer.MAX_VALUE));
        } else if (value instanceof Double n) {
            samples.addAll(List.of(0.0, 1.0, .5, Math.nextDown(n), Math.nextUp(n),
                    -1.0, Double.MIN_VALUE, Math.nextUp(1.0), Double.MAX_VALUE));
        } else {
            samples.addAll(ConfigSamples.nonNumeric(value));
        }
        return new ConfigMatrix.Candidates(samples.stream().distinct().toList(),
                GeneratedConfigTest.invalidSamples(value).get(0));
    }
}
