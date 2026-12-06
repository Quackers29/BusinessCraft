package com.quackers29.businesscraft.config;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.electronwill.nightconfig.toml.TomlParser;
import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.api.PlatformHelper;
import com.quackers29.businesscraft.platform.DestinationMode;
import com.quackers29.businesscraft.town.data.ArrivalRewardMode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.*;

/** MA.6 / K1: the bundled file, the domain holders and the TOML adapter describe the same settings. */
class ConfigSurfaceTest {

    @TempDir
    Path configDir;

    private PlatformHelper savedPlatform;

    @BeforeEach
    void setUp() {
        savedPlatform = PlatformAccess.platform;
        PlatformAccess.platform = new TestPlatformHelper(configDir);
        DomainConfigs.reset();
    }

    @AfterEach
    void tearDown() {
        PlatformAccess.platform = savedPlatform;
        DomainConfigs.reset();
    }

    @Test
    void bundledFileListsExactlyTheKeysTheHoldersReadAndWrite() throws IOException {
        Set<String> bundled = keys(bundledToml());

        Set<String> read = new TreeSet<>();
        DomainConfigs.load(new ConfigReader(key -> {
            read.add(key);
            return null;
        }));
        Set<String> written = new TreeSet<>();
        DomainConfigs.save((key, value, comment) -> written.add(key));

        assertEquals(bundled, read);
        assertEquals(bundled, written);
        // The economy plan (#127) keeps its tuning numbers in the config, so the surface grows with it
        assertTrue(bundled.size() >= 60 && bundled.size() <= 100, "owner-facing keys: " + bundled.size());
    }

    @Test
    void bundledValuesEqualTheJavaDefaults() throws Exception {
        Files.writeString(configDir.resolve("businesscraft.toml"), "");
        ConfigLoader.loadConfig();
        Map<String, Object> defaults = snapshot();

        Files.writeString(configDir.resolve("businesscraft.toml"), bundledToml());
        ConfigLoader.loadConfig();

        assertEquals(defaults, snapshot());
    }

    @Test
    void everySettingSurvivesSaveAndLoad() throws Exception {
        for (ConfigDomain domain : DomainConfigs.current()) {
            for (Field field : settings(domain)) {
                field.set(domain, changed(field.get(domain)));
            }
        }
        Map<String, Object> custom = snapshot();

        ConfigLoader.saveConfig();
        DomainConfigs.reset();
        assertNotEquals(custom, snapshot());
        ConfigLoader.loadConfig();

        assertEquals(custom, snapshot());
    }

    private static Object changed(Object value) {
        if (value instanceof Boolean flag) {
            return !flag;
        }
        if (value instanceof Integer number) {
            return number + 1;
        }
        if (value instanceof Double number) {
            return number / 2;
        }
        if (value instanceof String text) {
            return text + "x";
        }
        if (value instanceof int[] numbers) {
            return java.util.Arrays.stream(numbers).map(n -> n + 1).toArray();
        }
        if (value instanceof DestinationMode) {
            return DestinationMode.ANY;
        }
        if (value instanceof ArrivalRewardMode) {
            return ArrivalRewardMode.NONE;
        }
        if (value instanceof List<?>) {
            return List.of("Alpha", "Beta");
        }
        if (value instanceof Map<?, ?>) {
            return Map.of(25, List.of("minecraft:emerald:3"));
        }
        throw new AssertionError("unhandled setting type " + value);
    }

    private static Map<String, Object> snapshot() throws IllegalAccessException {
        Map<String, Object> values = new LinkedHashMap<>();
        for (ConfigDomain domain : DomainConfigs.current()) {
            for (Field field : settings(domain)) {
                Object value = field.get(domain);
                if (value instanceof int[] numbers) {
                    value = java.util.Arrays.toString(numbers);
                }
                values.put(domain.getClass().getSimpleName() + "." + field.getName(), value);
            }
        }
        return values;
    }

    private static List<Field> settings(ConfigDomain domain) {
        List<Field> fields = new ArrayList<>();
        for (Field field : domain.getClass().getDeclaredFields()) {
            if (!Modifier.isStatic(field.getModifiers())) {
                fields.add(field);
            }
        }
        return fields;
    }

    private static Set<String> keys(String toml) {
        Set<String> keys = new TreeSet<>();
        for (var section : new TomlParser().parse(toml).entrySet()) {
            UnmodifiableConfig table = section.getValue();
            table.valueMap().keySet().forEach(key -> keys.add(section.getKey() + "." + key));
        }
        return keys;
    }

    private static String bundledToml() throws IOException {
        try (InputStream in = ConfigSurfaceTest.class
                .getResourceAsStream("/assets/businesscraft/config/businesscraft.toml")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private record TestPlatformHelper(Path configDir) implements PlatformHelper {
        @Override public Path getConfigDirectory() { return configDir; }
        @Override public String getModId() { return "businesscraft"; }
        @Override public boolean isClientSide() { return false; }
        @Override public boolean isServerSide() { return true; }
        @Override public String getPlatformName() { return "test"; }
    }
}
