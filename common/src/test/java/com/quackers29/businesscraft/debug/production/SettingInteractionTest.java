package com.quackers29.businesscraft.debug.production;

import com.google.gson.GsonBuilder;
import com.quackers29.businesscraft.config.ConfigSamples;
import com.quackers29.businesscraft.config.DomainConfigs;
import com.quackers29.businesscraft.testutil.InteractionProbe;
import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.testutil.ProductionTestEnv;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Reuse the paired scenarios' metrics without assuming their expected results in new contexts. */
class SettingInteractionTest {
    private record Result(String key, String scenario, InteractionProbe.Report observations) {}
    private record Evidence(int version, List<String> contexts, List<Result> results) {}

    @Test void discoverConditionalResponses(@TempDir Path root) throws IOException {
        McBootstrap.init();
        try {
            LabSettings.install(Map.of());
            var defaults = LabSettings.read();
            var scenarios = SettingScenarios.all();
            var candidates = candidates(defaults, scenarios);
            var results = new ArrayList<Result>();
            for (var scenario : scenarios) {
                DomainConfigs.reset();
                try (var env = ProductionTestEnv.install(Files.createTempDirectory(root, "context"))) {
                    scenario.setup().prepare(env);
                    var options = new TreeMap<>(candidates);
                    if (scenario.measure() instanceof SettingScenarios.VariableConditions) {
                        // A distant default can cross a bound in this fixture. Try neighbours of its local value too.
                        scenario.conditions().forEach((key, value) -> {
                            if (value instanceof Number && options.containsKey(key) && !value.equals(defaults.get(key))) {
                                var choices = new LinkedHashSet<>(options.get(key));
                                choices.addAll(LabSettings.inspect(key, value).accepted());
                                options.put(key, List.copyOf(choices));
                            }
                        });
                    } else {
                        scenario.conditions().keySet().forEach(options::remove);
                    }
                    var probe = new InteractionProbe(patch -> {
                        try {
                            LabSettings.install(patch);
                        } catch (IllegalArgumentException e) {
                            throw new InteractionProbe.Inadmissible("not an isolated change");
                        }
                        return scenario.measure().getAsDouble();
                    });
                    var report = probe.run(defaults, scenario.conditions(), scenario.key(),
                            scenario.before().value(), scenario.after().value(), options);
                    assertEquals(scenario.before().expected(), report.control().a(), 1e-6, scenario.name());
                    assertEquals(scenario.after().expected(), report.control().b(), 1e-6, scenario.name());
                    results.add(new Result(scenario.key(), scenario.name(), report));
                } catch (AssertionError e) {
                    throw new AssertionError(scenario.name() + " " + e.getMessage(), e);
                }
            }
            String output = System.getProperty("businesscraft.configEvidence");
            if (output != null) {
                Files.createDirectories(Path.of(output));
                var evidence = new Evidence(1, List.copyOf(candidates.keySet()), results);
                Files.writeString(Path.of(output, "interactions.json"),
                        new GsonBuilder().disableHtmlEscaping().create().toJson(evidence) + "\n");
            }
        } finally {
            DomainConfigs.reset();
        }
    }

    private static Map<String, List<Object>> candidates(Map<String, Object> defaults,
                                                         List<SettingScenarios.Scenario> scenarios) {
        var options = new TreeMap<String, List<Object>>();
        defaults.forEach((key, initial) -> {
            if (!LabSettings.simulated(key)) return;
            var choices = new LinkedHashSet<Object>();
            choices.add(initial);
            for (var s : scenarios) {
                if (s.key().equals(key)) {
                    choices.add(s.before().value());
                    choices.add(s.after().value());
                }
            }
            if (initial instanceof Number) choices.addAll(LabSettings.inspect(key, initial).accepted());
            else choices.addAll(ConfigSamples.nonNumeric(initial));
            options.put(key, List.copyOf(choices));
        });
        return options;
    }
}
