package com.quackers29.businesscraft.town.data;

import com.quackers29.businesscraft.config.EconomyConfig;
import com.quackers29.businesscraft.config.TouristConfig;
import com.quackers29.businesscraft.economy.JourneyProgress;
import com.quackers29.businesscraft.mc.Currency;
import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.testutil.ProductionTestEnv;
import com.quackers29.businesscraft.town.Town;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Measures how extra bounce/re-board distance affects fares, fractional treasury bonuses,
 * distance caps, and town cumulative distance progression under current defaults.
 */
class BounceDistanceConsequenceTest {
    private TouristConfig savedTourists;
    private EconomyConfig savedEconomy;
    private ProductionTestEnv env;

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @BeforeEach
    void saveConfig(@TempDir Path root) throws IOException {
        savedTourists = TouristConfig.get();
        savedEconomy = EconomyConfig.get();
        env = ProductionTestEnv.install(root);
        env.writeCsv("items.csv", "item_id,display_name,mc_item_id,equivalents,base_price\n"
                + "money,Money,minecraft:emerald,,1\n");
        env.loadBundledItems();

        EconomyConfig.use(new EconomyConfig());
        EconomyConfig.get().metersPerEmerald = 100;
        EconomyConfig.get().minPayoutDistance = 100;
        EconomyConfig.get().payoutCurveExponent = 1.0;
        EconomyConfig.get().milestonesEnabled = false;
        TouristConfig.use(new TouristConfig());
        TouristConfig.get().maxTravelDistanceMultiplier = 2.0;
        TouristConfig.get().arrivalReward = ArrivalRewardMode.TREASURY;
        TouristConfig.get().arrivalRewardSize = 10;
    }

    @AfterEach
    void restoreConfig() {
        EconomyConfig.use(savedEconomy);
        TouristConfig.use(savedTourists);
        if (env != null) {
            env.close();
        }
    }

    private record Outcome(long boardFare, double treasuryExact, double recordedDistance) {}

    private Outcome settleTrip(double straightLine, double rawDistance) {
        Town town = new Town(new UUID(0, 99), new BlockPos(0, 64, 0), "Dest");
        town.getUpgrades().addFlatModifier("storage_cap_all", 10_000);
        UUID originId = new UUID(0, 1);
        BlockPos originPos = new BlockPos((int) Math.round(straightLine), 64, 0);
        double clamped = VisitorProcessingHelper.clampTraveledDistance(rawDistance, straightLine);

        VisitBuffer buffer = new VisitBuffer();
        buffer.addVisitor(originId, originPos);
        buffer.updateVisitorDistance(originId, clamped);
        new VisitorProcessingHelper().flushVisitBuffer(buffer, town, null, town.getPosition());

        long fare = town.getPaymentBoard().getUnclaimedRewards().stream()
                .flatMap(r -> r.getRewards().stream())
                .filter(Currency::is)
                .mapToLong(ItemStack::getCount)
                .sum();
        double treasury = town.getResourceCount("money")
                + town.getEconomy().getResources().getFractions().getOrDefault("money", 0.0);
        return new Outcome(fare, treasury, town.getTotalTouristDistance());
    }

    @Test
    void bounceCrossingMinPayoutThresholdCreatesFreeEmeraldAndBonus() {
        Outcome base = settleTrip(120.0, 95.0);
        Outcome bounced = settleTrip(120.0, 95.0 + 8.0);

        assertEquals(0L, base.boardFare());
        assertEquals(0.0, base.treasuryExact(), 1e-6);
        assertEquals(1L, bounced.boardFare());
        assertEquals(0.1, bounced.treasuryExact(), 1e-6);
        assertEquals(8.0, bounced.recordedDistance() - base.recordedDistance(), 1e-6);
    }

    @Test
    void bounceCrossingStepThresholdDoublesFareAndBonus() {
        Outcome base = settleTrip(120.0, 195.0);
        Outcome bounced = settleTrip(120.0, 195.0 + 8.0);

        assertEquals(1L, base.boardFare());
        assertEquals(0.1, base.treasuryExact(), 1e-6);
        assertEquals(2L, bounced.boardFare());
        assertEquals(0.2, bounced.treasuryExact(), 1e-6);
        assertEquals(8.0, bounced.recordedDistance() - base.recordedDistance(), 1e-6);
    }

    @Test
    void distanceCapLimitsBounceInflationAtTwiceStraightLine() {
        Outcome base = settleTrip(120.0, 235.0);
        Outcome bounced = settleTrip(120.0, 235.0 + 10.0);

        assertEquals(240.0, bounced.recordedDistance(), 1e-6);
        assertEquals(5.0, bounced.recordedDistance() - base.recordedDistance(), 1e-6);
        assertEquals(2L, base.boardFare());
        assertEquals(2L, bounced.boardFare());
    }

    @Test
    void extraDistanceCanChangeDisplayedXpWithoutChangingRankOrFare() {
        // The tourist uses raw distance. Only the town's settlement uses the capped distance.
        int[] thresholds = {500, 1500, 3000, 6000};
        double raw = 145.0;
        double extended = raw + 8.0;
        assertEquals(1, JourneyProgress.levelForDistance(raw, thresholds));
        assertEquals(1, JourneyProgress.levelForDistance(extended, thresholds));
        assertEquals(2, JourneyProgress.xpForDistance(raw, 1, thresholds));
        assertEquals(3, JourneyProgress.xpForDistance(extended, 1, thresholds));

        Outcome base = settleTrip(120.0, raw);
        Outcome bounced = settleTrip(120.0, extended);
        assertEquals(1L, base.boardFare());
        assertEquals(base.boardFare(), bounced.boardFare());
        assertEquals(0.1, base.treasuryExact(), 1e-6);
        assertEquals(base.treasuryExact(), bounced.treasuryExact(), 1e-6);
    }

    @Test
    void current120ChainDefaultsLeaveFareUnchangedButInflateCumulativeDistance() {
        Outcome base = settleTrip(120.0, 106.0);
        Outcome bounced = settleTrip(120.0, 106.0 + 8.0);

        assertEquals(1L, base.boardFare());
        assertEquals(1L, bounced.boardFare());
        assertEquals(0.1, base.treasuryExact(), 1e-6);
        assertEquals(0.1, bounced.treasuryExact(), 1e-6);
        assertTrue(bounced.recordedDistance() > base.recordedDistance());
        assertEquals(8.0, bounced.recordedDistance() - base.recordedDistance(), 1e-6);
    }
}
