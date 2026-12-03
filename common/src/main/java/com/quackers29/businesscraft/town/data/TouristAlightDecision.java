package com.quackers29.businesscraft.town.data;

import com.quackers29.businesscraft.config.TouristConfig;

import java.util.UUID;

import net.minecraft.util.RandomSource;

/**
 * Whether an open-ticket tourist should get off at a platform stop or ride on toward a farther town.
 * Uses the same "stationary at platform" moment as arrival detection ({@code VisitorProcessingHelper}).
 */
public final class TouristAlightDecision {
    public static final double DISTANCE_BONUS_SCALE = 0.35;
    public static final double DISTANCE_REFERENCE_BLOCKS = 500.0;
    public static final double SKIP_PENALTY = 0.12;
    public static final double MAX_STAY_CHANCE = 0.92;

    private TouristAlightDecision() {
    }

    /**
     * @return {@code true} if the tourist should alight (process arrival); {@code false} to stay on the train.
     */
    public static boolean shouldAlightAtOpenStop(UUID stopTownId, UUID originTownId, double traveledBlocks,
            int rideOnSkipsUsed, RandomSource random) {
        if (stopTownId == null || stopTownId.equals(originTownId)) {
            return false;
        }
        if (rideOnSkipsUsed >= TouristConfig.get().autoRideOnMaxSkips) {
            return true;
        }
        double stayProbability = rideOnStayProbability(traveledBlocks, rideOnSkipsUsed);
        return random.nextDouble() >= stayProbability;
    }

    /**
     * Probability the tourist stays on at this stop (does not alight).
     */
    public static double rideOnStayProbability(double traveledBlocks, int rideOnSkipsUsed) {
        double base = TouristConfig.get().autoRideOnBaseChance;
        double distBonus = DISTANCE_BONUS_SCALE * (traveledBlocks / DISTANCE_REFERENCE_BLOCKS);
        double skipPenalty = SKIP_PENALTY * rideOnSkipsUsed;
        double raw = base + distBonus - skipPenalty;
        return Math.min(MAX_STAY_CHANCE, Math.max(0.0, raw));
    }
}
