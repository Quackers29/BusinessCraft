package com.quackers29.businesscraft.debug.production;

import com.quackers29.businesscraft.config.ConfigReader;
import com.quackers29.businesscraft.config.DomainConfigs;
import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.testutil.ProductionTestEnv;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class AdaptiveCoverageTest {
    private static final String OUTPUT = System.getProperty("businesscraft.configEvidence");

    @AfterEach
    void reset() {
        DomainConfigs.reset();
    }

    @Test
    void everyWrittenKeyIsReadAndSurvivesRoundTrip() throws IOException {
        LabSettings.install(Map.of());
        var defaults = LabSettings.read();
        var requested = new HashSet<String>();
        var reader = new ConfigReader(key -> {
            requested.add(key);
            return defaults.get(key);
        });
        DomainConfigs.load(reader);
        assertEquals(List.of(), reader.problems());
        assertEquals(defaults, LabSettings.read());
        StringBuilder report = new StringBuilder("key,type,defaultValue,readBack,exclusion,accepted,skipped,simulated\n");
        for (var entry : defaults.entrySet()) {
            String key = entry.getKey();
            assertTrue(requested.contains(key), "Setting is written but never read: " + key);
            var setting = LabSettings.inspect(key, entry.getValue());
            report.append(Csv.row(key, setting.initial().getClass().getSimpleName(), setting.initial().toString(),
                    "yes", setting.exclusion(), String.join("|", setting.accepted().stream().map(Object::toString).toList()),
                    String.join(" | ", setting.skipped()), LabSettings.simulated(key) ? "yes" : "no")).append('\n');
        }
        if (OUTPUT != null) {
            Files.createDirectories(Path.of(OUTPUT));
            Files.writeString(Path.of(OUTPUT, "settings.csv"), report);
        }
    }

    @TestFactory
    List<DynamicTest> matchedScenarios(@TempDir Path dir) throws IOException {
        McBootstrap.init();
        if (OUTPUT != null) {
            Files.createDirectories(Path.of(OUTPUT));
            Files.writeString(Path.of(OUTPUT, "scenarios.csv"),
                    "key,scenario,conditions,metric,valueA,resultA,valueB,resultB,connection,pinned\n");
        }
        return SettingScenarios.all().stream().map(s -> DynamicTest.dynamicTest(s.key() + " " + s.name(), () -> {
            try (var env = ProductionTestEnv.install(Files.createTempDirectory(dir, "scenario"))) {
                s.setup().prepare(env);
                double a = s.observe(s.before());
                double b = s.observe(s.after());
                if (OUTPUT != null) {
                    Files.writeString(Path.of(OUTPUT, "scenarios.csv"), Csv.row(s.key(), s.name(),
                            new java.util.TreeMap<>(s.conditions()).toString(), s.metric(),
                            s.before().value().toString(), Double.toString(a), s.after().value().toString(),
                            Double.toString(b), s.measure() instanceof SettingScenarios.ComponentInput
                                    ? "component input" : "game reads setting",
                            s.measure() instanceof SettingScenarios.VariableConditions ? "" :
                                    String.join("|", new java.util.TreeSet<>(s.conditions().keySet()))) + "\n", StandardOpenOption.APPEND);
                }
            }
        })).toList();
    }

    @Test
    void missingEffectCannotPassAsAnUnchangedSetting() {
        var faulty = new SettingScenarios.Scenario("injected constant", "tourists.autoDistanceBias",
                Map.of(), "far choices", () -> 310, new SettingScenarios.Sample(0.0, 310),
                new SettingScenarios.Sample(1.0, 400));
        faulty.observe(faulty.before());
        assertThrows(AssertionError.class, () -> faulty.observe(faulty.after()));
    }

    @Test
    void inventoryExplainsSkippedInputsAndNeighbourLimits() {
        assertFalse(LabSettings.inspect("other.count", 20).exclusion().isBlank());
        assertFalse(LabSettings.inspect("production.enabled", true).exclusion().isBlank());
        var bounded = LabSettings.inspect("production.labourReservePercent", 100);
        assertEquals(List.of(75), bounded.accepted());
        assertTrue(bounded.skipped().get(0).contains("125"));
    }
}
