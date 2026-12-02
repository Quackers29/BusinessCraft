package com.quackers29.businesscraft.town.components;

import java.util.HashMap;
import java.util.Map;
import java.util.function.ToLongFunction;

/** Remembers an expensive count for the length of one processing pass. */
final class PassMemo<K> {
    private final ToLongFunction<K> source;
    private final Map<K, Long> values = new HashMap<>();

    PassMemo(ToLongFunction<K> source) {
        this.source = source;
    }

    long get(K key) {
        Long known = values.get(key);
        if (known == null) {
            known = source.applyAsLong(key);
            values.put(key, known);
        }
        return known;
    }

    void clear() {
        values.clear();
    }
}
