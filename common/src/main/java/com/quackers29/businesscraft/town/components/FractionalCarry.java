package com.quackers29.businesscraft.town.components;

import net.minecraft.nbt.CompoundTag;

import java.util.HashMap;
import java.util.Map;

/**
 * Turns fractional per-cycle amounts into whole units without losing the remainder: 0.4 per
 * cycle yields two units every five cycles rather than none.
 */
final class FractionalCarry {
    /** Absorbs float error, so ten cycles of 0.1 make one unit. */
    private static final double EPSILON = 1.0e-4;

    private final Map<String, Double> remainders = new HashMap<>();

    /** The whole units {@link #take} would return, without consuming them. */
    long peek(String key, double amount) {
        return (long) Math.floor(remainders.getOrDefault(key, 0.0) + amount + EPSILON);
    }

    long take(String key, double amount) {
        long whole = peek(key, amount);
        double rest = Math.max(0.0, remainders.getOrDefault(key, 0.0) + amount - whole);
        if (rest < EPSILON) {
            remainders.remove(key);
        } else {
            remainders.put(key, rest);
        }
        return whole;
    }

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        remainders.forEach(tag::putDouble);
        return tag;
    }

    void load(CompoundTag tag) {
        remainders.clear();
        for (String key : tag.getAllKeys()) {
            remainders.put(key, tag.getDouble(key));
        }
    }
}
