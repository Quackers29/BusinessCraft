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

    public ConfigReader(Function<String, Object> source) {
        this.source = source;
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

    public int integer(String key, int fallback) {
        Object raw = source.apply(key);
        if (raw == null) {
            return fallback;
        }
        if (raw instanceof Number value) {
            return value.intValue();
        }
        return invalid(key, fallback);
    }

    public int positiveInt(String key, int fallback) {
        int value = integer(key, fallback);
        if (value <= 0) {
            LOGGER.warn("Config {}={} must be positive, using {}", key, value, fallback);
            return fallback;
        }
        return value;
    }

    public double decimal(String key, double fallback) {
        Object raw = source.apply(key);
        if (raw == null) {
            return fallback;
        }
        if (raw instanceof Number value) {
            return value.doubleValue();
        }
        try {
            return Double.parseDouble(String.valueOf(raw));
        } catch (NumberFormatException e) {
            return invalid(key, fallback);
        }
    }

    public double positiveDecimal(String key, double fallback) {
        double value = decimal(key, fallback);
        if (value <= 0) {
            LOGGER.warn("Config {}={} must be positive, using {}", key, value, fallback);
            return fallback;
        }
        return value;
    }

    public double nonNegativeDecimal(String key, double fallback) {
        double value = decimal(key, fallback);
        if (value < 0) {
            LOGGER.warn("Config {}={} must be non-negative, using {}", key, value, fallback);
            return fallback;
        }
        return value;
    }

    /** A fraction in [0, 1]. */
    public double share(String key, double fallback) {
        double value = decimal(key, fallback);
        if (value < 0 || value > 1) {
            LOGGER.warn("Config {}={} out of range [0,1], using {}", key, value, fallback);
            return fallback;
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
        if (!(raw instanceof List<?> list) || list.isEmpty()) {
            return fallback.clone();
        }
        int[] parsed = new int[list.size()];
        int previous = 0;
        for (int i = 0; i < list.size(); i++) {
            Object value = list.get(i);
            int number;
            if (value instanceof Number numeric) {
                number = numeric.intValue();
            } else {
                try {
                    number = Integer.parseInt(String.valueOf(value));
                } catch (NumberFormatException e) {
                    return fallback.clone();
                }
            }
            if (number <= previous) {
                return fallback.clone();
            }
            parsed[i] = number;
            previous = number;
        }
        return parsed;
    }

    /** The entries of an array of tables; empty when absent. */
    public List<Map<?, ?>> tables(String key) {
        List<Map<?, ?>> tables = new ArrayList<>();
        if (source.apply(key) instanceof List<?> list) {
            for (Object entry : list) {
                if (entry instanceof Map<?, ?> table) {
                    tables.add(table);
                }
            }
        }
        return tables;
    }

    private static <T> T invalid(String key, T fallback) {
        LOGGER.warn("Config {} invalid, using {}", key, fallback);
        return fallback;
    }
}
