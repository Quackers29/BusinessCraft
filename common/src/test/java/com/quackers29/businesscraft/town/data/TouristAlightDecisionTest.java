package com.quackers29.businesscraft.town.data;

import com.quackers29.businesscraft.config.TouristConfig;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class TouristAlightDecisionTest {

    private static final UUID ORIGIN = UUID.randomUUID();
    private static final UUID STOP = UUID.randomUUID();

    @AfterEach
    void tearDown() {
        TouristConfig.use(new TouristConfig());
    }

    @Test
    void maxSkipsForcesAlightEvenWithHighStayChance() {
        TouristConfig.get().autoRideOnMaxSkips = 2;
        TouristConfig.get().autoRideOnBaseChance = 1.0;
        assertTrue(TouristAlightDecision.shouldAlightAtOpenStop(STOP, ORIGIN, 100, 2, RandomSource.create(0)));
        assertFalse(TouristAlightDecision.shouldAlightAtOpenStop(STOP, ORIGIN, 100, 1, RandomSource.create(0)));
    }

    @Test
    void zeroStayChanceAlwaysAlights() {
        TouristConfig.get().autoRideOnBaseChance = 0.0;
        assertTrue(TouristAlightDecision.shouldAlightAtOpenStop(
                STOP, ORIGIN, 0, 0, RandomSource.create(1)));
    }

    @Test
    void stayChanceGrowsWithDistanceFallsWithSkipsAndIsCapped() {
        TouristConfig.get().autoRideOnBaseChance = 0.45;
        assertEquals(0.68, TouristAlightDecision.rideOnStayProbability(500, 1), 1e-9);
        assertEquals(0.92, TouristAlightDecision.rideOnStayProbability(50_000, 0), 1e-9);
    }
}
