package com.quackers29.businesscraft.debug.production;

import com.quackers29.businesscraft.config.ContractConfig;
import com.quackers29.businesscraft.config.EconomyConfig;
import com.quackers29.businesscraft.config.GeneralConfig;
import com.quackers29.businesscraft.config.ProductionConfig;
import com.quackers29.businesscraft.config.ResearchConfig;
import com.quackers29.businesscraft.config.TouristConfig;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Setting changes for a sweep or a one-off run, keyed like this:
 * <ul>
 * <li>{@code csv:productions.csv:taxes:outputs} replaces one cell of a bundled CSV (file, row id, column
 * name from the header)</li>
 * <li>{@code config:economy.reserveBuyHours} sets a public field of a config holder
 * ({@code production}, {@code research}, {@code contracts}, {@code economy}, {@code general},
 * {@code tourists})</li>
 * </ul>
 */
final class SimOverrides {
    static final String CSV = "csv:";
    static final String CONFIG = "config:";

    private SimOverrides() {
    }

    static void applyCsv(Path csvDir, Map<String, String> overrides) throws IOException {
        for (Map.Entry<String, String> entry : overrides.entrySet()) {
            if (!entry.getKey().startsWith(CSV)) {
                continue;
            }
            String[] parts = splitCsvKey(entry.getKey());
            Path file = csvDir.resolve(parts[0]);
            List<String> lines = new ArrayList<>(Files.readAllLines(file, StandardCharsets.UTF_8));
            List<String> header = Csv.parse(lines.get(0));
            int column = header.indexOf(parts[2]);
            if (column < 0) {
                throw new IllegalArgumentException(parts[0] + " has no column " + parts[2] + " (has " + header + ")");
            }
            boolean found = false;
            for (int i = 1; i < lines.size(); i++) {
                List<String> row = new ArrayList<>(Csv.parse(lines.get(i)));
                if (!row.isEmpty() && row.get(0).equals(parts[1])) {
                    while (row.size() <= column) {
                        row.add("");
                    }
                    row.set(column, entry.getValue());
                    lines.set(i, Csv.row(row.toArray(String[]::new)));
                    found = true;
                }
            }
            if (!found) {
                throw new IllegalArgumentException(parts[0] + " has no row " + parts[1]);
            }
            Files.write(file, lines, StandardCharsets.UTF_8);
        }
    }

    /**
     * Splits {@code csv:<file>:<row>:<column>} into file, row and column. The file is up to the first colon
     * and the column after the last, so a row id may itself hold colons ({@code minecraft:plains},
     * {@code #minecraft:is_forest}).
     */
    static String[] splitCsvKey(String key) {
        String spec = key.substring(CSV.length());
        int first = spec.indexOf(':');
        int last = spec.lastIndexOf(':');
        if (first <= 0 || last <= first + 1 || last == spec.length() - 1) {
            throw new IllegalArgumentException("CSV override needs file:row:column, got " + key);
        }
        return new String[] {spec.substring(0, first), spec.substring(first + 1, last), spec.substring(last + 1)};
    }

    /** @return each changed field's previous value, for {@link #restoreConfig} */
    static Map<String, Object> applyConfig(Map<String, String> overrides) {
        Map<String, Object> before = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : overrides.entrySet()) {
            if (!entry.getKey().startsWith(CONFIG)) {
                continue;
            }
            String key = entry.getKey().substring(CONFIG.length());
            try {
                Object holder = holder(key.substring(0, key.indexOf('.')));
                Field field = holder.getClass().getField(key.substring(key.indexOf('.') + 1));
                before.put(key, field.get(holder));
                field.set(holder, convert(field.getType(), entry.getValue()));
            } catch (ReflectiveOperationException | StringIndexOutOfBoundsException e) {
                restoreConfig(before);
                throw new IllegalArgumentException("Unknown config override " + entry.getKey(), e);
            } catch (RuntimeException e) {
                restoreConfig(before);
                throw e;
            }
        }
        return before;
    }

    static void restoreConfig(Map<String, Object> before) {
        for (Map.Entry<String, Object> entry : before.entrySet()) {
            String key = entry.getKey();
            try {
                Object holder = holder(key.substring(0, key.indexOf('.')));
                holder.getClass().getField(key.substring(key.indexOf('.') + 1)).set(holder, entry.getValue());
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("Could not restore " + key, e);
            }
        }
    }

    private static Object holder(String section) {
        return switch (section) {
            case "production" -> ProductionConfig.get();
            case "research" -> ResearchConfig.get();
            case "contracts" -> ContractConfig.get();
            case "economy" -> EconomyConfig.get();
            case "general" -> GeneralConfig.get();
            case "tourists" -> TouristConfig.get();
            default -> throw new IllegalArgumentException("Unknown config section " + section);
        };
    }

    private static Object convert(Class<?> type, String raw) {
        String value = raw.trim();
        if (type == int.class || type == Integer.class) {
            return Integer.parseInt(value);
        }
        if (type == long.class || type == Long.class) {
            return Long.parseLong(value);
        }
        if (type == double.class || type == Double.class) {
            return Double.parseDouble(value);
        }
        if (type == float.class || type == Float.class) {
            return Float.parseFloat(value);
        }
        if (type == boolean.class || type == Boolean.class) {
            return Boolean.parseBoolean(value);
        }
        return value;
    }
}
