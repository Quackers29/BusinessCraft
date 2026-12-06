package com.quackers29.businesscraft.data.parsers;

/** One typed token of an {@code effects} column ({@code upgrades.csv}, {@code biomes.csv}). */
public class Effect {
    public enum Verb {
        /** {@code stat:<name>:<number>}: adds to a town stat. */
        STAT,
        /** {@code unlock:<recipe>}: turns a recipe on. */
        UNLOCK,
        /** {@code grant:<node>}: raises another upgrade node by one level. */
        GRANT,
        /** {@code speed:<recipe>:<number>}: adds to a recipe's speed. */
        SPEED,
        /**
         * {@code input:<recipe>:<resource>:<factor>}: multiplies how much of one input a recipe uses per
         * cycle. The recipe may be {@code *} (all) or {@code #group}; the resource may be {@code *}.
         */
        INPUT,
        /** {@code output:<recipe>:<resource>:<factor>}: multiplies how much of one output a recipe makes. */
        OUTPUT
    }

    /** Recipe or resource pattern matching everything. */
    public static final String ANY = "*";
    /** Prefix of a recipe group pattern ({@code #mining}). */
    public static final String GROUP_PREFIX = "#";

    private final Verb verb;
    private final String target;
    private final String resource;
    private final float value;

    private Effect(Verb verb, String target, float value) {
        this(verb, target, "", value);
    }

    private Effect(Verb verb, String target, String resource, float value) {
        this.verb = verb;
        this.target = target;
        this.resource = resource;
        this.value = value;
    }

    public static Effect stat(String name, float value) {
        return new Effect(Verb.STAT, name, value);
    }

    public static Effect unlock(String recipeId) {
        return new Effect(Verb.UNLOCK, recipeId, 1.0f);
    }

    public static Effect grant(String nodeId) {
        return new Effect(Verb.GRANT, nodeId, 1.0f);
    }

    public static Effect speed(String recipeId, float value) {
        return new Effect(Verb.SPEED, recipeId, value);
    }

    /** {@code input:<recipe>:<resource>:<factor>}. */
    public static Effect input(String recipePattern, String resourcePattern, float factor) {
        return new Effect(Verb.INPUT, recipePattern, resourcePattern, factor);
    }

    /** {@code output:<recipe>:<resource>:<factor>}. */
    public static Effect output(String recipePattern, String resourcePattern, float factor) {
        return new Effect(Verb.OUTPUT, recipePattern, resourcePattern, factor);
    }

    /** The resource pattern of an input or output effect; empty for other verbs. */
    public String getResource() {
        return resource;
    }

    /** True for input and output: a factor that multiplies recipe amounts. */
    public boolean isRecipeFactor() {
        return verb == Verb.INPUT || verb == Verb.OUTPUT;
    }

    /** Whether a recipe factor's recipe pattern covers this recipe (id, {@code *} or {@code #group}). */
    public static boolean recipeMatches(String pattern, String recipeId, String group) {
        if (ANY.equals(pattern)) {
            return true;
        }
        if (pattern.startsWith(GROUP_PREFIX)) {
            return group != null && !group.isEmpty() && pattern.substring(GROUP_PREFIX.length()).equals(group);
        }
        return pattern.equals(recipeId);
    }

    /** Whether a recipe factor's resource pattern covers this resource. */
    public static boolean resourceMatches(String pattern, String resourceId) {
        return ANY.equals(pattern) || pattern.equals(resourceId);
    }

    public Verb getVerb() {
        return verb;
    }

    public String getTarget() {
        return target;
    }

    public float getValue() {
        return value;
    }

    /** True for unlock and grant. The value stays at 1 at every level; it is not a bonus. */
    public boolean isUnlock() {
        return verb == Verb.UNLOCK || verb == Verb.GRANT;
    }

    @Override
    public String toString() {
        String text = verb.name().toLowerCase(java.util.Locale.ROOT) + ":" + target;
        if (isRecipeFactor()) {
            text += ":" + resource;
        }
        return isUnlock() ? text : text + ":" + value;
    }
}
