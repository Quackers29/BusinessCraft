package com.quackers29.businesscraft.config;

/**
 * Datapack condition gating the Town Centre recipe on {@code general.craftableTownInterface}.
 * Each loader registers it with its own condition API; the recipe JSON names it for both.
 */
public final class TownInterfaceRecipeCondition {
    public static final String NAMESPACE = "businesscraft";
    public static final String PATH = "craftable_town_interface";

    private TownInterfaceRecipeCondition() {
    }

    public static boolean test() {
        return GeneralConfig.get().craftableTownInterface;
    }
}
