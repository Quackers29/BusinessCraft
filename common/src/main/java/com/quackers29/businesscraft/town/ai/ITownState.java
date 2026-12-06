package com.quackers29.businesscraft.town.ai;

import com.quackers29.businesscraft.production.ProductionRecipe;

import java.util.Set;

/**
 * Interface defining the town state access required by the AI.
 */
public interface ITownState {
    float getStock(String resourceId);

    float getStorageCap(String resourceId);

    float getProductionRate(String resourceId);

    float getConsumptionRate(String resourceId);

    int getBoundaryRadius();

    boolean isUnlocked(String nodeId);

    int getUpgradeLevel(String nodeId);

    long getWorkUnits();

    long getWorkUnitCap();

    /** The {@code <statId>_cap} modifier of a town statistic; 0 when it has no cap. */
    float getStatCap(String statId);

    /** Inputs that unlocked recipes cannot pay for their next cycle. */
    Set<String> getShortInputs();

    /** True when the recipe's conditions hold right now. */
    boolean meetsConditions(ProductionRecipe recipe);

    /** True when the border can grow by {@code growth} without reaching a neighbouring town. */
    default boolean canGrowBorderBy(float growth) {
        return true;
    }

    /** True when the recipe is unlocked for this town. */
    default boolean isRecipeRunning(String recipeId) {
        return false;
    }
}
