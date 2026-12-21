package com.quackers29.businesscraft.config;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;

/** Bounded, type-driven suggestions. Each consumer still validates through the real reader. */
public final class ConfigSamples {
    private ConfigSamples() {}

    public static List<Object> nonNumeric(Object value) {
        var samples = new ArrayList<Object>();
        if (value instanceof Boolean flag) samples.add(!flag);
        else if (value instanceof String) {
            samples.addAll(List.of("", "UTC", "matrix"));
            samples.addAll(enumNames());
        } else if (value instanceof List<?> list) {
            if (!list.isEmpty()) samples.add(List.of(list.get(0)));
            samples.add(List.of());
            samples.add(List.of(1, 3, 5));
            samples.add(List.of("Alpha", "Beta"));
        } else {
            throw new IllegalArgumentException("add config samples for " + value.getClass());
        }
        return samples;
    }

    private static List<String> enumNames() {
        var names = new TreeSet<String>();
        for (var domain : DomainConfigs.current()) {
            for (var field : domain.getClass().getFields()) {
                if (!field.getType().isEnum()) continue;
                for (Object option : field.getType().getEnumConstants()) {
                    names.add(((Enum<?>) option).name().toLowerCase(Locale.ROOT));
                }
            }
        }
        return List.copyOf(names);
    }
}
