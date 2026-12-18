package com.quackers29.businesscraft.config;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Typed, validated access to settings from any source that maps a dotted key to a plain Java value
 * (null when absent). A missing or invalid value yields the fallback.
 */
public final class ConfigReader {
    private static final Logger LOGGER = LoggerFactory.getLogger(ConfigReader.class);

    private final Function<String, Object> source;

    private final List<String> problems = new ArrayList<>();
    public ConfigReader(Function<String, Object> source) {
        this.source = source;
    }

    /** One line for each value that was rejected and replaced by its fallback. */
    public List<String> problems() {
        return List.copyOf(problems);
    }
    public boolean bool(String key, boolean fallback) {
        Object raw = source.apply(key);
        if (raw == null) {
            return fallback;
        }
        if (raw instanceof Boolean value) {
            return value;
        }
        return invalid(key, fallback);
    }

    public String string(String key, String fallback) {
        Object raw = source.apply(key);
        if (raw == null) {
            return fallback;
        }
        if (raw instanceof String value) {
            return value;
        }
        return invalid(key, fallback);
    }

    /** One of the constants of an enum, written in any case. */
    public <E extends Enum<E>> E choice(String key, E fallback) {
        Object raw = source.apply(key);
        if (raw == null) {
            return fallback;
        }
        for (E value : fallback.getDeclaringClass().getEnumConstants()) {
            if (value.name().equalsIgnoreCase(String.valueOf(raw).trim())) {
                return value;
            }
        }
        return reject(key + "=" + raw + " is unknown", fallback);
    }

    public int integer(String key, int fallback) {
        Object raw = source.apply(key);
        if (raw == null) {
            return fallback;
        }
        if (raw instanceof Number value && value.doubleValue() == value.intValue()) {
            return value.intValue();
        }
        return invalid(key, fallback);
    }

    public int positiveInt(String key, int fallback) {
        int value = integer(key, fallback);
        if (value <= 0) {
            return reject(key + "=" + value + " must be positive", fallback);
        }
        return value;
    }

    public int nonNegativeInt(String key, int fallback) {
        int value = integer(key, fallback);
        if (value < 0) {
            return reject(key + "=" + value + " must be non-negative", fallback);
        }
        return value;
    }

    public double decimal(String key, double fallback) {
        Object raw = source.apply(key);
        if (raw == null) {
            return fallback;
        }
        try {
            double value = raw instanceof Number n ? n.doubleValue() : Double.parseDouble(String.valueOf(raw));
            return Double.isFinite(value) ? value : invalid(key, fallback);
        } catch (NumberFormatException e) {
            return invalid(key, fallback);
        }
    }

    public double positiveDecimal(String key, double fallback) {
        double value = decimal(key, fallback);
        if (value <= 0) {
            return reject(key + "=" + value + " must be positive", fallback);
        }
        return value;
    }

    public double nonNegativeDecimal(String key, double fallback) {
        double value = decimal(key, fallback);
        if (value < 0) {
            return reject(key + "=" + value + " must be non-negative", fallback);
        }
        return value;
    }

    /** A fraction in [0, 1]. */
    public double share(String key, double fallback) {
        double value = decimal(key, fallback);
        if (value < 0 || value > 1) {
            return reject(key + "=" + value + " is out of range [0,1]", fallback);
        }
        return value;
    }

    public List<String> stringList(String key, List<String> fallback) {
        Object raw = source.apply(key);
        if (raw == null) {
            return fallback;
        }
        if (raw instanceof List<?> list) {
            return list.stream().map(String::valueOf).toList();
        }
        return invalid(key, fallback);
    }

    /** Rising positive ints. A missing, empty, or unsorted list keeps {@code fallback}. */
    public int[] risingInts(String key, int[] fallback) {
        Object raw = source.apply(key);
        if (raw == null) {
            return fallback.clone();
        }
        if (!(raw instanceof List<?> list) || list.isEmpty()) {
            return invalid(key, fallback.clone());
        }
        int[] parsed = new int[list.size()];
        int previous = 0;
        for (int i = 0; i < list.size(); i++) {
            Object value = list.get(i);
            int number;
            if (value instanceof Number numeric) {
                number = numeric.intValue();
                if (numeric.doubleValue() != number) {
                    return invalid(key, fallback.clone());
                }
            } else {
                try {
                    number = Integer.parseInt(String.valueOf(value));
                } catch (NumberFormatException e) {
                    return invalid(key, fallback.clone());
                }
            }
            if (number <= previous) {
                return invalid(key, fallback.clone());
            }
            parsed[i] = number;
            previous = number;
        }
        return parsed;
    }

    /** The entries of an array of tables; empty when absent. */
    public List<Map<?, ?>> tables(String key) {
        List<Map<?, ?>> tables = new ArrayList<>();
        Object raw = source.apply(key);
        if (raw instanceof List<?> list) {
            for (Object entry : list) {
                if (entry instanceof Map<?, ?> table) {
                    tables.add(table);
                }
            }
        } else if (raw != null) {
            return invalid(key, List.of());
        }
        return tables;
    }

    private <T> T invalid(String key, T fallback) {
        return reject(key + " is invalid", fallback);
    }

    private <T> T reject(String what, T fallback) {
        String shown = fallback instanceof int[] array ? java.util.Arrays.toString(array) : String.valueOf(fallback);
        String problem = what + "; using " + shown;
        LOGGER.warn("Config {}", problem);
        problems.add(problem);
        return fallback;
    }
}
