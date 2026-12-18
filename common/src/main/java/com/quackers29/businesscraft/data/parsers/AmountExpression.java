package com.quackers29.businesscraft.data.parsers;

import java.util.ArrayList;
import java.util.List;

/**
 * A recipe amount such as {@code 0.5*pop}, parsed once when the data is loaded so evaluating it each
 * tick needs no string work. The result is the product of the factors, taken left to right. A
 * {@code pop*} prefix or {@code *pop} suffix on the resource id multiplies by population.
 */
public final class AmountExpression {

    /** Live values an expression can refer to. */
    public interface Variables {
        float population();

        float happiness();

        float workUnits();

        /** Value of an upgrade modifier such as {@code storage_cap_all}; 0 when unknown. */
        float modifier(String name);
    }

    @FunctionalInterface
    private interface Factor {
        double value(Variables variables);
    }

    private static final String POP_PREFIX = "pop*";
    private static final String POP_SUFFIX = "*pop";

    private final String resourceId;
    /** Null for an empty expression, which is worth nothing. */
    private final Factor[] factors;

    private AmountExpression(String resourceId, Factor[] factors) {
        this.resourceId = resourceId;
        this.factors = factors;
    }

    public static AmountExpression parse(String rawResourceId, String expression) {
        String id = rawResourceId;
        String text = expression;
        if (id.startsWith(POP_PREFIX)) {
            id = id.substring(POP_PREFIX.length());
            text = text + POP_SUFFIX;
        } else if (id.endsWith(POP_SUFFIX)) {
            id = id.substring(0, id.length() - POP_SUFFIX.length());
            text = text + POP_SUFFIX;
        }
        if (text == null || text.isEmpty()) {
            return new AmountExpression(id, null);
        }
        List<Factor> factors = new ArrayList<>();
        for (String part : text.split("\\*")) {
            String term = part.trim();
            if (!term.isEmpty()) {
                factors.add(factor(term));
            }
        }
        return new AmountExpression(id, factors.toArray(new Factor[0]));
    }

    private static Factor factor(String term) {
        if (term.equalsIgnoreCase("pop")) {
            return Variables::population;
        }
        if (term.equalsIgnoreCase("happiness")) {
            return Variables::happiness;
        }
        try {
            double constant = Double.parseDouble(term);
            return variables -> constant;
        } catch (NumberFormatException notANumber) {
            if (term.equalsIgnoreCase("wu")) {
                return Variables::workUnits;
            }
            return variables -> variables.modifier(term);
        }
    }

    /** The resource id with any population marker removed. */
    public String resourceId() {
        return resourceId;
    }

    /** Keep the historical per-factor rounding for accumulating fractional yields over many cycles. */
    public float evaluate(Variables variables) {
        if (factors == null) {
            return 0f;
        }
        float result = 1f;
        for (Factor factor : factors) {
            result *= (float) factor.value(variables);
        }
        return result;
    }

    /** Input costs are compared directly with whole stock before a batch is allowed to start. */
    public float evaluateRequirement(Variables variables) {
        if (factors == null) {
            return 0f;
        }
        // Round only the final product. Rounding 0.15 first makes 100 villagers require more than 15 bricks.
        double result = 1.0;
        for (Factor factor : factors) {
            result *= factor.value(variables);
        }
        return (float) result;
    }
}
