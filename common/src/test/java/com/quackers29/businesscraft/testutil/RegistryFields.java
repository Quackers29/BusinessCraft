package com.quackers29.businesscraft.testutil;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Reflective access to the registries' private snapshot fields. Production code only ever
 * publishes immutable snapshots; tests that seed entries by hand publish a mutable copy.
 */
public final class RegistryFields {
    private RegistryFields() {
    }

    @SuppressWarnings("unchecked")
    public static <T> T get(Class<?> owner, String name) {
        try {
            return (T) field(owner, name).get(null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(owner.getSimpleName() + "." + name, e);
        }
    }

    public static void set(Class<?> owner, String name, Object value) {
        try {
            field(owner, name).set(null, value);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(owner.getSimpleName() + "." + name, e);
        }
    }

    public static <K, V> Map<K, V> mutableMap(Class<?> owner, String name) {
        Map<K, V> copy = new HashMap<>(RegistryFields.<Map<K, V>>get(owner, name));
        set(owner, name, copy);
        return copy;
    }

    public static <E> List<E> mutableList(Class<?> owner, String name) {
        List<E> copy = new ArrayList<>(RegistryFields.<List<E>>get(owner, name));
        set(owner, name, copy);
        return copy;
    }

    private static Field field(Class<?> owner, String name) throws NoSuchFieldException {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }
}
