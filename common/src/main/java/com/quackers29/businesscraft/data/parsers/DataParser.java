package com.quackers29.businesscraft.data.parsers;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parsers for the typed CSV cells. Each cell is a {@code ;} separated list with exactly one
 * grammar. A bad token throws {@link IllegalArgumentException} naming it; nothing is dropped
 * silently or guessed.
 */
public class DataParser {
    private static final String EFFECT_FORMS =
            "stat:<name>:<number>, unlock:<recipe>, grant:<node>, speed:<recipe>:<number>, "
            + "input:<recipe>:<resource>:<factor> or output:<recipe>:<resource>:<factor> "
            + "(recipe may be * or #group, resource may be *)";
    private static final String CONDITION_FORMS = "target>value (also <, >=, <=, =), surplus:<resource>, "
            + "reserve:<resource>>Nh, or alternatives joined by |";
    private static final Pattern RESERVE = Pattern.compile(
            "reserve:([A-Za-z0-9_]+)\\s*(>=|<=|>|<|=)\\s*([0-9]+(?:\\.[0-9]+)?)h");

    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_]+");
    private static final Pattern COMPARISON = Pattern.compile("([A-Za-z0-9_]+)\\s*(>=|<=|>|<|=)\\s*([^<>=:\\s]+)");
    private static final Pattern RESOURCE_ID = Pattern.compile("[A-Za-z0-9_.*]+");
    private static final Pattern AMOUNT = Pattern.compile("[^<>=%]+");

    /** Non-empty trimmed tokens of a {@code ;} separated cell. */
    public static List<String> tokens(String packed) {
        List<String> tokens = new ArrayList<>();
        if (packed == null)
            return tokens;
        for (String part : packed.split(";")) {
            if (!part.trim().isEmpty())
                tokens.add(part.trim());
        }
        return tokens;
    }

    public static List<Effect> parseEffects(String packed) {
        List<Effect> effects = new ArrayList<>();
        for (String token : tokens(packed)) {
            effects.add(parseEffect(token));
        }
        return effects;
    }

    private static Effect parseEffect(String token) {
        String[] parts = token.split(":", -1);
        for (int i = 0; i < parts.length; i++) {
            parts[i] = parts[i].trim();
        }
        if (parts.length == 4 && (parts[0].equals("input") || parts[0].equals("output"))) {
            String recipe = parts[1];
            boolean recipeOk = recipe.equals(Effect.ANY) || NAME.matcher(recipe).matches()
                    || recipe.startsWith(Effect.GROUP_PREFIX)
                    && NAME.matcher(recipe.substring(Effect.GROUP_PREFIX.length())).matches();
            boolean resourceOk = parts[2].equals(Effect.ANY) || NAME.matcher(parts[2]).matches();
            if (recipeOk && resourceOk) {
                float factor = effectValue(token, parts[3]);
                if (factor < 0) {
                    throw new IllegalArgumentException("effect '" + token + "' has a negative factor");
                }
                return parts[0].equals("input") ? Effect.input(recipe, parts[2], factor)
                        : Effect.output(recipe, parts[2], factor);
            }
        }
        if (parts.length >= 2 && NAME.matcher(parts[1]).matches()) {
            if (parts.length == 2 && parts[0].equals("unlock"))
                return Effect.unlock(parts[1]);
            if (parts.length == 2 && parts[0].equals("grant"))
                return Effect.grant(parts[1]);
            if (parts.length == 3 && parts[0].equals("stat"))
                return Effect.stat(parts[1], effectValue(token, parts[2]));
            if (parts.length == 3 && parts[0].equals("speed"))
                return Effect.speed(parts[1], effectValue(token, parts[2]));
        }
        throw new IllegalArgumentException("effect '" + token + "' is not " + EFFECT_FORMS);
    }

    private static float effectValue(String token, String value) {
        if (value.endsWith("%")) {
            throw new IllegalArgumentException(
                    "effect '" + token + "' uses a percent value, which is not supported; write 0.25 for 25%");
        }
        return number(value, "effect '" + token + "'");
    }

    /** A finite number, or an exception naming {@code what}. */
    public static float number(String value, String what) {
        try {
            float parsed = Float.parseFloat(value.trim());
            if (Float.isFinite(parsed))
                return parsed;
        } catch (NumberFormatException e) {
            // reported below
        }
        throw new IllegalArgumentException(what + " has '" + value + "' where a number is needed");
    }

    public static List<Condition> parseConditions(String packed) {
        List<Condition> conditions = new ArrayList<>();
        for (String token : tokens(packed)) {
            conditions.add(parseCondition(token));
        }
        return conditions;
    }

    private static Condition parseCondition(String token) {
        if (token.contains(Condition.SEPARATOR)) {
            List<Condition> alternatives = new ArrayList<>();
            for (String part : token.split("\\|", -1)) {
                String alternative = part.trim();
                if (alternative.isEmpty()) {
                    throw new IllegalArgumentException("condition '" + token + "' has an empty alternative");
                }
                alternatives.add(parsePlainCondition(alternative));
            }
            return Condition.anyOf(alternatives);
        }
        return parsePlainCondition(token);
    }

    private static Condition parsePlainCondition(String token) {
        if (token.startsWith("surplus:")) {
            String resource = token.substring("surplus:".length()).trim();
            if (NAME.matcher(resource).matches())
                return new Condition("surplus", "=", resource, false);
        }
        if (token.startsWith(Condition.RESERVE_PREFIX)) {
            Matcher r = RESERVE.matcher(token);
            if (!r.matches()) {
                throw new IllegalArgumentException("condition '" + token + "' is not reserve:<resource>>Nh "
                        + "(also <, >=, <=, =; N in in-game hours)");
            }
            return new Condition(Condition.RESERVE_PREFIX + r.group(1), r.group(2), r.group(3) + Condition.HOURS_SUFFIX,
                    false);
        }
        Matcher m = COMPARISON.matcher(token);
        if (!m.matches() || m.group(1).equals("surplus")) {
            throw new IllegalArgumentException("condition '" + token + "' is not " + CONDITION_FORMS);
        }
        String value = m.group(3);
        if (!isThreshold(value)) {
            throw new IllegalArgumentException("condition '" + token + "' has value '" + value
                    + "' that is not a number, N%, min, excess, pop_cap or N%pop_cap");
        }
        return new Condition(m.group(1), m.group(2), value, value.endsWith("%"));
    }

    private static boolean isThreshold(String value) {
        if (value.equalsIgnoreCase("min") || value.equalsIgnoreCase("excess") || value.equals("pop_cap"))
            return true;
        String digits = value;
        if (value.endsWith("%pop_cap"))
            digits = value.substring(0, value.length() - "%pop_cap".length());
        else if (value.endsWith("%"))
            digits = value.substring(0, value.length() - 1);
        try {
            return Float.isFinite(Float.parseFloat(digits));
        } catch (NumberFormatException e) {
            return false;
        }
    }

    public static class ResourceAmount {
        public final String resourceId;
        public final float amount;
        public final String amountExpression; // Stores dynamic expression
        /** {@link #amountExpression} parsed once, for per-tick evaluation. */
        public final AmountExpression parsed;

        public ResourceAmount(String r, float a) {
            this.resourceId = r;
            this.amount = a;
            this.amountExpression = String.valueOf(a);
            this.parsed = AmountExpression.parse(r, this.amountExpression);
        }

        public ResourceAmount(String r, String expr) {
            this.resourceId = r;
            this.amountExpression = expr;
            this.amount = constantOrZero(expr);
            this.parsed = AmountExpression.parse(r, expr);
        }

        private static float constantOrZero(String expr) {
            try {
                return Float.parseFloat(expr);
            } catch (NumberFormatException e) {
                return 0f; // Dynamic
            }
        }
    }

    /** {@code resource:amount} pairs. The amount may be an expression such as {@code 1*pop}. */
    public static List<ResourceAmount> parseResources(String packed) {
        List<ResourceAmount> list = new ArrayList<>();
        for (String token : tokens(packed)) {
            list.add(parseResource(token));
        }
        return list;
    }

    public static ResourceAmount parseResource(String token) {
        String[] kv = token.split(":", -1);
        if (kv.length == 2) {
            String key = kv[0].trim();
            String amount = kv[1].trim();
            if (RESOURCE_ID.matcher(key).matches() && AMOUNT.matcher(amount).matches()) {
                if (key.equals("population"))
                    key = "pop";
                else if (key.equals("population_cap"))
                    key = "pop_cap";
                else if (key.equals("tourist_count"))
                    key = "tourist";
                return new ResourceAmount(key, amount);
            }
        }
        throw new IllegalArgumentException("'" + token + "' is not in resource:amount form");
    }

    /** {@code resource:number} pairs, for costs and starting values that are never expressions. */
    public static List<ResourceAmount> parseFixedResources(String packed) {
        List<ResourceAmount> list = new ArrayList<>();
        for (String token : tokens(packed)) {
            list.add(parseFixedResource(token));
        }
        return list;
    }

    public static ResourceAmount parseFixedResource(String token) {
        ResourceAmount amount = parseResource(token);
        number(amount.amountExpression, "'" + token + "'");
        return amount;
    }
}
