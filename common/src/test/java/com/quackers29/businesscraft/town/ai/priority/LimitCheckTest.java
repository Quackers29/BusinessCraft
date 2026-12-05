package com.quackers29.businesscraft.town.ai.priority;

import com.quackers29.businesscraft.data.parsers.Effect;
import com.quackers29.businesscraft.production.ProductionRecipe;
import com.quackers29.businesscraft.town.ai.ITownState;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Which limits hold a town back, without a world: a stub town state. */
class LimitCheckTest {
    private final Map<String, Float> stock = new HashMap<>();
    private final Map<String, Float> statCaps = new HashMap<>();
    private final Set<String> shortInputs = new HashSet<>();
    private final Set<String> running = new HashSet<>();
    private boolean borderFree = true;
    private long workUnits;
    private final long workUnitCap = 100;

    private final ITownState town = new ITownState() {
        public float getStock(String id) { return stock.getOrDefault(id, 0f); }
        public float getStorageCap(String id) { return 0f; }
        public float getProductionRate(String id) { return 0f; }
        public float getConsumptionRate(String id) { return 0f; }
        public int getBoundaryRadius() { return 10; }
        public boolean isUnlocked(String nodeId) { return false; }
        public int getUpgradeLevel(String nodeId) { return 0; }
        public long getWorkUnits() { return workUnits; }
        public long getWorkUnitCap() { return workUnitCap; }
        public float getStatCap(String id) { return statCaps.getOrDefault(id, 0f); }
        public Set<String> getShortInputs() { return shortInputs; }
        public boolean meetsConditions(ProductionRecipe recipe) { return true; }
        public boolean canGrowBorderBy(float growth) { return borderFree; }
        public boolean isRecipeRunning(String recipeId) { return running.contains(recipeId); }
    };

    @Test
    void popCapBindsFromEightyPercent() {
        statCaps.put("pop", 100f);
        stock.put("pop", 79f);
        assertFalse(LimitCheck.binds(town, Effect.stat("pop_cap", 10)));
        stock.put("pop", 80f);
        assertTrue(LimitCheck.binds(town, Effect.stat("pop_cap", 10)));
    }

    @Test
    void aBlockedBorderDoesNotBind() {
        assertTrue(LimitCheck.binds(town, Effect.stat("border", 2)));
        borderFree = false;
        assertFalse(LimitCheck.binds(town, Effect.stat("border", 2)));
    }

    @Test
    void workUnitsBindOnlyWhileARecipeWaitsForThem() {
        workUnits = 100; // full, nobody waiting
        assertFalse(LimitCheck.binds(town, Effect.stat("wu_cap", 300)));
        assertFalse(LimitCheck.binds(town, Effect.speed("work_unit_production", 0.2f)));

        shortInputs.add("wu");
        assertTrue(LimitCheck.binds(town, Effect.speed("work_unit_production", 0.2f)), "faster work units help");
        assertTrue(LimitCheck.binds(town, Effect.stat("wu_cap", 300)), "a cycle needs more than the full cap");
        workUnits = 10;
        assertFalse(LimitCheck.binds(town, Effect.stat("wu_cap", 300)), "short, but the cap is not the reason");
    }

    @Test
    void touristCapBindsWhenFull() {
        statCaps.put("tourist", 5f);
        stock.put("tourist", 4f);
        assertFalse(LimitCheck.binds(town, Effect.stat("tourist_cap", 2)));
        stock.put("tourist", 5f);
        assertTrue(LimitCheck.binds(town, Effect.stat("tourist_cap", 2)));
    }

    @Test
    void unlockingARunningRecipeDoesNotBind() {
        assertTrue(LimitCheck.binds(town, Effect.unlock("nothing_loaded")));
        running.add("nothing_loaded");
        assertFalse(LimitCheck.binds(town, Effect.unlock("nothing_loaded")));
    }

    @Test
    void otherStatsAlwaysBind() {
        assertTrue(LimitCheck.binds(town, Effect.stat("research", 0.25f)));
        assertTrue(LimitCheck.binds(town, Effect.grant("anything")));
    }
}
