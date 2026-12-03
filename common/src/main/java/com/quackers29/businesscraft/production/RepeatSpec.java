package com.quackers29.businesscraft.production;

import com.quackers29.businesscraft.data.parsers.DataParser;

import java.util.HashSet;
import java.util.Set;

/**
 * The {@code repeat} column of {@code upgrades.csv}: empty for a one-shot node, otherwise named
 * parts such as {@code max=5;cost=1.1;benefit=1.2} or {@code max=infinite;cost=1.2}.
 *
 * @param maxRepeats        1 for one-shot, -1 for infinite
 * @param costMultiplier    compounds cost and research time per level already held
 * @param benefitMultiplier compounds effect values per level; 1 means effects add up linearly
 */
public record RepeatSpec(int maxRepeats, float costMultiplier, float benefitMultiplier) {
    public static final RepeatSpec ONCE = new RepeatSpec(1, 1.0f, 1.0f);
    private static final String FORM = "max=<count|infinite>[;cost=<multiplier>][;benefit=<multiplier>]";

    /** @throws IllegalArgumentException for unknown, repeated or unparsable parts, or no {@code max} */
    public static RepeatSpec parse(String cell) {
        if (cell == null || cell.trim().isEmpty()) {
            return ONCE;
        }
        Integer max = null;
        float cost = 1.0f;
        float benefit = 1.0f;
        Set<String> seen = new HashSet<>();
        for (String part : DataParser.tokens(cell)) {
            String[] kv = part.split("=", -1);
            if (kv.length != 2) {
                throw invalid(cell, "'" + part + "' is not name=value");
            }
            String name = kv[0].trim();
            String value = kv[1].trim();
            if (!seen.add(name)) {
                throw invalid(cell, "'" + name + "' appears twice");
            }
            switch (name) {
                case "max" -> max = parseMax(cell, value);
                case "cost" -> cost = parseMultiplier(cell, name, value);
                case "benefit" -> benefit = parseMultiplier(cell, name, value);
                default -> throw invalid(cell, "unknown part '" + name + "'");
            }
        }
        if (max == null) {
            throw invalid(cell, "max is required");
        }
        return new RepeatSpec(max, cost, benefit);
    }

    private static int parseMax(String cell, String value) {
        if (value.equals("infinite")) {
            return -1;
        }
        try {
            int max = Integer.parseInt(value);
            if (max >= 1) {
                return max;
            }
        } catch (NumberFormatException e) {
            // reported below
        }
        throw invalid(cell, "max '" + value + "' is not a count of 1 or more, or infinite");
    }

    private static float parseMultiplier(String cell, String name, String value) {
        float multiplier = DataParser.number(value, "repeat part " + name);
        if (multiplier <= 0) {
            throw invalid(cell, name + " must be above 0");
        }
        return multiplier;
    }

    private static IllegalArgumentException invalid(String cell, String reason) {
        return new IllegalArgumentException("repeat '" + cell + "': " + reason + " (expected " + FORM + ")");
    }
}
