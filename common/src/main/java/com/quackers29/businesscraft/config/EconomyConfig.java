package com.quackers29.businesscraft.config;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.quackers29.businesscraft.economy.JourneyProgress;

/** Fares, market prices, milestone rewards, manual trading and the payment board. */
public final class EconomyConfig implements ConfigDomain {
    private static volatile EconomyConfig current = new EconomyConfig();

    /** The settings in force. */
    public static EconomyConfig get() {
        return current;
    }

    /** Publishes a new set of settings. */
    public static void use(EconomyConfig config) {
        current = config;
    }

    /** Blocks traveled per emerald on the linear fare curve. */
    public int metersPerEmerald = 100;
    /** Minimum average travel distance (blocks) for an arrival batch to earn anything. */
    public int minPayoutDistance = 100;
    public double payoutCurveExponent = 1.0;
    public int payoutReferenceBlocks = 1000;
    public double payoutEmeraldsPerTouristAtReference = 10.0;
    public int[] notorietyDistances = JourneyProgress.DEFAULT_TOWN_TIERS.clone();
    public String currencyItem = "minecraft:emerald";
    public double marketFailedAuctionDropRate = 0.05;
    public double marketPriceLearningRate = 0.1;
    public boolean milestonesEnabled = true;
    public boolean tradingEnabled = false;
    public int tradingMaxPaymentPerTrade = 2304;
    public int tradingDailyLimitPerPlayer = 20;
    public int paymentBoardMaxRewards = 100;
    public int paymentRewardExpiryDays = 7;
    public int paymentExpiredPurgeDays = 30;
    /** Distance (blocks) to item rewards; an immutable snapshot. */
    public Map<Integer, List<String>> milestoneRewards = Map.of();

    @Override
    public void read(ConfigReader in) {
        metersPerEmerald = in.positiveInt("economy.metersPerEmerald", metersPerEmerald);
        minPayoutDistance = in.integer("economy.minPayoutDistance", minPayoutDistance);
        payoutCurveExponent = in.decimal("economy.payoutCurveExponent", payoutCurveExponent);
        payoutReferenceBlocks = in.integer("economy.payoutReferenceBlocks", payoutReferenceBlocks);
        payoutEmeraldsPerTouristAtReference = in.decimal("economy.payoutEmeraldsPerTouristAtReference", payoutEmeraldsPerTouristAtReference);
        notorietyDistances = in.risingInts("economy.notorietyDistances", notorietyDistances);
        currencyItem = in.string("economy.currencyItem", currencyItem);
        marketFailedAuctionDropRate = in.share("economy.marketFailedAuctionDropRate", marketFailedAuctionDropRate);
        marketPriceLearningRate = in.share("economy.marketPriceLearningRate", marketPriceLearningRate);
        milestonesEnabled = in.bool("milestones.enabled", milestonesEnabled);
        tradingEnabled = in.bool("trading.enabled", tradingEnabled);
        tradingMaxPaymentPerTrade = in.positiveInt("trading.maxPaymentPerTrade", tradingMaxPaymentPerTrade);
        tradingDailyLimitPerPlayer = in.nonNegativeInt("trading.dailyLimitPerPlayer", tradingDailyLimitPerPlayer);
        paymentBoardMaxRewards = in.positiveInt("payment.maxRewards", paymentBoardMaxRewards);
        paymentRewardExpiryDays = in.positiveInt("payment.rewardExpiryDays", paymentRewardExpiryDays);
        paymentExpiredPurgeDays = in.positiveInt("payment.expiredPurgeDays", paymentExpiredPurgeDays);
        milestoneRewards = readMilestoneRewards(in);
    }

    @Override
    public void write(ConfigWriter out) {
        out.set("economy.metersPerEmerald", metersPerEmerald,
                " Blocks traveled per emerald per tourist when payoutCurveExponent = 1.0 (linear). Default 100: about 10 emeralds/tourist at 1 km; 300/500/1500 blocks pay 3/5/15.");
        out.set("economy.minPayoutDistance", minPayoutDistance,
                " Minimum average travel distance (blocks) before an arrival batch earns any payment");
        out.set("economy.payoutCurveExponent", payoutCurveExponent,
                " Fare curve exponent. 1.0 = linear (distance / metersPerEmerald). Other values use (distance / payoutReferenceBlocks)^exponent x payoutEmeraldsPerTouristAtReference.");
        out.set("economy.payoutReferenceBlocks", payoutReferenceBlocks,
                " Reference distance (blocks) for non-linear curves (ignored when exponent = 1.0)");
        out.set("economy.payoutEmeraldsPerTouristAtReference", payoutEmeraldsPerTouristAtReference,
                " Emeralds per tourist at payoutReferenceBlocks for non-linear curves (ignored when exponent = 1.0)");
        out.set("economy.notorietyDistances", Arrays.stream(notorietyDistances).boxed().toList(),
                " Cumulative visitor-blocks to reach town notoriety tiers 2, 3, ... (Wayside below the first number, then Halt, Station, Destination, Landmark). Default 2000/10000/40000/120000.");
        out.set("economy.currencyItem", currencyItem,
                " Currency item for trading (format: modid:item)");
        out.set("economy.marketFailedAuctionDropRate", marketFailedAuctionDropRate,
                " Fraction the market price drops when an auction ends without bids (0-1).");
        out.set("economy.marketPriceLearningRate", marketPriceLearningRate,
                " Weight of a trade's price when the market price moves toward it (0-1).");
        out.set("milestones.enabled", milestonesEnabled,
                " Enable distance milestone rewards");
        out.set("trading.enabled", tradingEnabled,
                " Enable trading system");
        out.set("trading.maxPaymentPerTrade", tradingMaxPaymentPerTrade,
                " Most currency items a town pays for a single manual trade. Overflow past the output slot goes to the player's inventory");
        out.set("trading.dailyLimitPerPlayer", tradingDailyLimitPerPlayer,
                " Manual trades (each buy or sale) one player may make per in-game day, across all towns. 0 = no limit");
        out.set("payment.maxRewards", paymentBoardMaxRewards,
                " Rewards a town payment board keeps; the oldest are dropped beyond this.");
        out.set("payment.rewardExpiryDays", paymentRewardExpiryDays,
                " Real days an unclaimed reward waits before it expires.");
        out.set("payment.expiredPurgeDays", paymentExpiredPurgeDays,
                " Real days an expired reward is kept before it is deleted.");
        out.set("milestones.rewards", milestoneRewards.entrySet().stream()
                        .map(entry -> Map.of("distance", entry.getKey(), "items", entry.getValue()))
                        .toList(),
                " Milestone rewards - distance in meters, items as \"modid:item:count\"");
    }

    /** No rewards listed installs the defaults; listed entries that are all invalid leave none. */
    private static Map<Integer, List<String>> readMilestoneRewards(ConfigReader in) {
        List<Map<?, ?>> tables = in.tables("milestones.rewards");
        if (tables.isEmpty()) {
            return Map.of(1000, List.of("minecraft:apple:1"), 5000, List.of("minecraft:bread:1"));
        }
        Map<Integer, List<String>> rewards = new HashMap<>();
        for (Map<?, ?> table : tables) {
            if (table.get("distance") instanceof Number distance && distance.intValue() > 0
                    && table.get("items") instanceof List<?> items && !items.isEmpty()) {
                rewards.put(distance.intValue(), items.stream().map(String::valueOf).toList());
            }
        }
        return Collections.unmodifiableMap(rewards);
    }
}
