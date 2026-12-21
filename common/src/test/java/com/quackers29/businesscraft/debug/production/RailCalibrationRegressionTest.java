package com.quackers29.businesscraft.debug.production;

import com.quackers29.businesscraft.client.showcase.ProductionRailPlan;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Fast deterministic regression for {@link SimTransit.Observer} and causal link disconnect/restore. */
class RailCalibrationRegressionTest {

    @TempDir
    Path tempDir;

    @Test
    void singleLinkObserverTracksBoardToSettlementWithoutDuplicates() throws Exception {
        ProductionRailPlan plan = ProductionRailPlan.parse("120-chain");
        List<String> boarded = new ArrayList<>();
        Map<String, Integer> paidCounts = new HashMap<>();
        List<Double> exactDeltas = new ArrayList<>();

        SimTransit.Observer observer = new SimTransit.Observer() {
            @Override
            public boolean includeLink(int from, int to) {
                return from == 0 && to == 4;
            }

            @Override
            public void onBoard(String riderId, int from, int to, long nowMs, double trackLength,
                    long travelMs, long dwellMs) {
                assertEquals(0, from);
                assertEquals(4, to);
                assertEquals(106.0, trackLength, 1e-6);
                assertEquals(17_667L, travelMs);
                assertEquals(2_000L, dwellMs);
                boarded.add(riderId);
            }

            @Override
            public void onArrive(String riderId, int from, int to, long nowMs, double rawDistance,
                    double straightLine, double creditedDistance, long elapsedMs,
                    int fare, long treasuryBefore, long treasuryAfter,
                    double treasuryExactBefore, double treasuryExactAfter) {
                assertTrue(boarded.contains(riderId), "rider arrived without boarding: " + riderId);
                paidCounts.merge(riderId, 1, Integer::sum);
                assertEquals(106.0, creditedDistance, 1e-6);
                assertEquals(1, fare);
                exactDeltas.add(treasuryExactAfter - treasuryExactBefore);
            }
        };

        var request = new ProductionSimulation.Request(0.25, 20.0, 29L, plan.spacing(), tempDir.resolve("sim"));
        var result = ProductionSimulation.run(request, new SimTransit(plan, observer), true);

        assertTrue(result.report().allPassed(), () -> "checks failed: " + result.report().failures());
        assertFalse(paidCounts.isEmpty(), "expected at least one completed ride");
        paidCounts.forEach((rider, count) -> assertEquals(1, count, "duplicate payment for " + rider));
        // Bundled default arrivalRewardSize is 10% of 1 emerald = 0.1 emerald carry-over per arrival.
        for (double delta : exactDeltas) {
            assertEquals(0.1, delta, 1e-4);
        }
    }

    @Test
    void disconnectBlocksTargetLinkWhileOtherLinksContinueThenRestores() throws Exception {
        ProductionRailPlan plan = ProductionRailPlan.parse("120-chain");
        boolean[] disconnected = {false};
        boolean[] restored = {false};
        long[] disconnectAt = {-1L};
        int[] targetBefore = {0};
        int[] targetDuring = {0};
        int[] otherDuring = {0};
        int[] targetAfter = {0};

        SimTransit.Observer observer = new SimTransit.Observer() {
            @Override
            public boolean canDepart(int from, int to, long nowMs) {
                if (disconnected[0] && nowMs - disconnectAt[0] >= 360_000L) {
                    disconnected[0] = false;
                    restored[0] = true;
                }
                return !(disconnected[0] && from == 0 && to == 4);
            }

            @Override
            public void onBoard(String riderId, int from, int to, long nowMs, double trackLength,
                    long travelMs, long dwellMs) {
                if (from == 0 && to == 4) {
                    if (disconnected[0]) {
                        targetDuring[0]++;
                    } else if (restored[0]) {
                        targetAfter[0]++;
                    } else {
                        targetBefore[0]++;
                    }
                } else if (disconnected[0]) {
                    otherDuring[0]++;
                }
            }

            @Override
            public void onArrive(String riderId, int from, int to, long nowMs, double rawDistance,
                    double straightLine, double creditedDistance, long elapsedMs,
                    int fare, long treasuryBefore, long treasuryAfter,
                    double treasuryExactBefore, double treasuryExactAfter) {
                if (from == 0 && to == 4 && !disconnected[0] && !restored[0]) {
                    disconnected[0] = true;
                    disconnectAt[0] = nowMs;
                }
            }
        };

        var request = new ProductionSimulation.Request(0.5, 20.0, 29L, plan.spacing(), tempDir.resolve("disc"));
        var result = ProductionSimulation.run(request, new SimTransit(plan, observer), true);

        assertTrue(result.report().allPassed(), () -> "checks failed: " + result.report().failures());
        assertTrue(targetBefore[0] >= 1, "expected baseline departure on target link");
        assertEquals(0, targetDuring[0], "target link must not depart while disconnected");
        assertTrue(otherDuring[0] >= 1, "unaffected links must keep departing during disconnect");
        assertTrue(targetAfter[0] >= 1, "expected recovery departure after restore");
    }
}
