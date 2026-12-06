package com.quackers29.businesscraft.data.parsers;

import java.util.List;
import java.util.stream.Collectors;

/**
 * One typed token of the {@code conditions} column in {@code productions.csv}. A token of
 * alternatives joined by {@code |}, such as {@code surplus:food|food>40%}, passes when any of them
 * does; its target is {@code any}.
 */
public class Condition {
    public static final String ANY_OF = "any";
    public static final String SEPARATOR = "|";
    /** Target prefix of {@code reserve:<resource>>Nh}: hours of stock at the town's current use. */
    public static final String RESERVE_PREFIX = "reserve:";
    public static final String HOURS_SUFFIX = "h";

    private final String target;
    private final String operator;
    private final String value;
    private final boolean isPercentage;
    private final List<Condition> alternatives;

    public Condition(String target, String operator, String value, boolean isPercentage) {
        this.target = target;
        this.operator = operator;
        this.value = value;
        this.isPercentage = isPercentage;
        this.alternatives = List.of();
    }

    private Condition(List<Condition> alternatives) {
        this.target = ANY_OF;
        this.operator = "";
        this.value = "";
        this.isPercentage = false;
        this.alternatives = List.copyOf(alternatives);
    }

    /** A condition that passes when any of {@code alternatives} passes; none of them may be one itself. */
    public static Condition anyOf(List<Condition> alternatives) {
        if (alternatives.size() < 2 || alternatives.stream().anyMatch(Condition::isAnyOf)) {
            throw new IllegalArgumentException("an either-or condition needs two or more plain conditions");
        }
        return new Condition(alternatives);
    }

    public String getTarget() {
        return target;
    }

    public String getOperator() {
        return operator;
    }

    public String getValue() {
        return value;
    }

    public boolean isPercentage() {
        return isPercentage;
    }

    /** True for {@code reserve:<resource>>Nh}. */
    public boolean isReserve() {
        return target.startsWith(RESERVE_PREFIX);
    }

    /** The resource of a reserve condition. */
    public String reserveResource() {
        return isReserve() ? target.substring(RESERVE_PREFIX.length()) : "";
    }

    /** Hours named by a reserve condition's value ({@code 24h} or {@code 24}). */
    public static double reserveHours(String value) {
        String digits = value.endsWith(HOURS_SUFFIX) ? value.substring(0, value.length() - 1) : value;
        return Double.parseDouble(digits.trim());
    }

    /** True for {@code a|b}: it passes when any alternative passes. */
    public boolean isAnyOf() {
        return !alternatives.isEmpty();
    }

    /** The alternatives of an either-or condition; empty for a plain one. */
    public List<Condition> getAlternatives() {
        return alternatives;
    }

    @Override
    public String toString() {
        if (isAnyOf()) {
            return alternatives.stream().map(Condition::toString).collect(Collectors.joining(SEPARATOR));
        }
        return target.equals("surplus") ? "surplus:" + value : target + operator + value;
    }
}
