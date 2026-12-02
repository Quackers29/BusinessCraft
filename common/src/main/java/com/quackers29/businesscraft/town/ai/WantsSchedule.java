package com.quackers29.businesscraft.town.ai;

import java.util.Objects;

/**
 * Throttles the want calculation, which re-scores every upgrade. It runs once per interval, and at
 * once when the research in progress changes so finished or started research is reflected.
 */
public final class WantsSchedule {
    private int ticksLeft;
    private String lastResearch;

    /** Call once per town tick. */
    public boolean takeDue(String currentResearch, int intervalTicks) {
        if (ticksLeft > 0 && Objects.equals(lastResearch, currentResearch)) {
            ticksLeft--;
            return false;
        }
        lastResearch = currentResearch;
        ticksLeft = Math.max(1, intervalTicks) - 1;
        return true;
    }
}
