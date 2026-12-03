package com.quackers29.businesscraft.data.parsers;

/** One typed token of the {@code effects} column in {@code upgrades.csv}. */
public class Effect {
    public enum Verb {
        /** {@code stat:<name>:<number>}: adds to a town stat. */
        STAT,
        /** {@code unlock:<recipe>}: turns a recipe on. */
        UNLOCK,
        /** {@code grant:<node>}: raises another upgrade node by one level. */
        GRANT,
        /** {@code speed:<recipe>:<number>}: adds to a recipe's speed. */
        SPEED
    }

    private final Verb verb;
    private final String target;
    private final float value;

    private Effect(Verb verb, String target, float value) {
        this.verb = verb;
        this.target = target;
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
        return isUnlock() ? text : text + ":" + value;
    }
}
