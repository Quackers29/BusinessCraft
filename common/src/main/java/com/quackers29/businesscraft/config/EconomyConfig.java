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
    public double marketFailedAuctionDropRate = 0.05;
    public double marketPriceLearningRate = 0.1;
    /** A town buys a resource while its reserve (stock / use per hour) is under this many hours. */
    public double reserveBuyHours = 48.0;
    /** A town sells a resource while its reserve is over this many hours and stock is not falling. */
    public double reserveSellHours = 120.0;
    /** Buy target for a resource the town does not use. */
    public int reserveFloorLow = 100;
    /** Sell target for a resource the town does not use. */
    public int reserveFloorHigh = 300;
    /**
     * Share of a need's next fallback tier use a town keeps in reserve while it plans on a better tier
     * ({@code needs.csv}), so a late shipment does not leave it with nothing.
     */
    public double needFallbackShare = 0.5;
    /** Most of its storage cap a reserve target may reach, in percent. */
    public int reserveMaxCapPercent = 90;
    /** Emeralds a work unit is worth while the town's labour is idle: the shadow wage floor. */
    public double wage = 0.1;
    /** Highest shadow wage, in emeralds per work unit. */
    public double maxWage = 10.0;
    /** Share of the gap to the latest marginal value the shadow wage closes each update (0 to 1). */
    public double wageSmoothing = 0.1;
    /** In-game hours of refill at which a shortfall counts as fully urgent. */
    public double refillHours = 6.0;
    /** Whether urgency lifts a short town's bid above its own cost. */
    public boolean urgencyBuying = true;
    /** Whether a full store or a lack of money lets a town sell below its own cost. */
    public boolean distressSelling = true;
    /**
     * Share (0 to 1) of the value added per work unit of the town's best unlocked recipe that idle labour is
     * worth: what the town gives up by not putting it to its best use. 0 drops idle labour to {@link #wage}.
     */
    public double idleWageShare = 0.5;
    /** Hours of reserve below which a need's input is made before anything else, whatever it costs. */
    public double upkeepEmergencyHours = 12.0;
    /** Whether a town stops making a good its own cost puts above its local price times {@link #makeOrBuyMargin}. */
    public boolean buyWhenCheaper = true;
    /** How much dearer than its local price a good may cost to make before the town buys it instead. */
    public double makeOrBuyMargin = 1.1;
    public boolean milestonesEnabled = true;
    public boolean tradingEnabled = true;
    public int tradingMaxPaymentPerTrade = 2304;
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
        marketFailedAuctionDropRate = in.share("economy.marketFailedAuctionDropRate", marketFailedAuctionDropRate);
        marketPriceLearningRate = in.share("economy.marketPriceLearningRate", marketPriceLearningRate);
        reserveBuyHours = in.positiveDecimal("economy.reserveBuyHours", reserveBuyHours);
        reserveSellHours = Math.max(reserveBuyHours, in.positiveDecimal("economy.reserveSellHours", reserveSellHours));
        reserveFloorLow = in.nonNegativeInt("economy.reserveFloorLow", reserveFloorLow);
        reserveFloorHigh = Math.max(reserveFloorLow, in.nonNegativeInt("economy.reserveFloorHigh", reserveFloorHigh));
        needFallbackShare = Math.max(0, Math.min(1, in.nonNegativeDecimal("economy.needFallbackShare",
                needFallbackShare)));
        reserveMaxCapPercent = Math.max(1, Math.min(100,
                in.positiveInt("economy.reserveMaxCapPercent", reserveMaxCapPercent)));
        wage = in.nonNegativeDecimal("economy.wage", wage);
        maxWage = Math.max(wage, in.nonNegativeDecimal("economy.maxWage", maxWage));
        wageSmoothing = in.share("economy.wageSmoothing", wageSmoothing);
        refillHours = in.positiveDecimal("economy.refillHours", refillHours);
        urgencyBuying = in.bool("economy.urgencyBuying", urgencyBuying);
        distressSelling = in.bool("economy.distressSelling", distressSelling);
        idleWageShare = in.share("economy.idleWageShare", idleWageShare);
        upkeepEmergencyHours = in.nonNegativeDecimal("economy.upkeepEmergencyHours", upkeepEmergencyHours);
        buyWhenCheaper = in.bool("economy.buyWhenCheaper", buyWhenCheaper);
        makeOrBuyMargin = in.positiveDecimal("economy.makeOrBuyMargin", makeOrBuyMargin);
        milestonesEnabled = in.bool("milestones.enabled", milestonesEnabled);
        tradingEnabled = in.bool("trading.enabled", tradingEnabled);
        tradingMaxPaymentPerTrade = in.positiveInt("trading.maxPaymentPerTrade", tradingMaxPaymentPerTrade);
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
        out.set("economy.marketFailedAuctionDropRate", marketFailedAuctionDropRate,
                " Fraction the market price drops when an auction ends without bids (0-1).");
        out.set("economy.marketPriceLearningRate", marketPriceLearningRate,
                " Weight of a trade's price when the market price moves toward it (0-1).");
        out.set("economy.reserveBuyHours", reserveBuyHours,
                " A town's reserve of a resource is its stock divided by what it uses per in-game hour at the default pace. Below this many hours it bids for more, and food below it gives less happiness");
        out.set("economy.reserveSellHours", reserveSellHours,
                " Above this many hours of reserve, and while stock is not falling, a town lists the rest for sale (at least reserveBuyHours)");
        out.set("economy.reserveFloorLow", reserveFloorLow,
                " Buy target (units) for a resource the town has no steady use for");
        out.set("economy.reserveFloorHigh", reserveFloorHigh,
                " Sell target (units) for a resource the town has no steady use for (at least reserveFloorLow)");
        out.set("economy.needFallbackShare", needFallbackShare,
                " Share (0 to 1) of a need's next fallback tier use a town keeps in reserve while it plans on a better tier (needs.csv)");
        out.set("economy.reserveMaxCapPercent", reserveMaxCapPercent,
                " Most of its storage cap (percent) a buy or sell target may reach, so a town with a small store still trades");
        out.set("economy.wage", wage,
                " Emeralds one work unit is worth while a town's labour is idle (the shadow wage floor). Labour prices a town's own cost of making a good: it never sells below that cost and never bids above it");
        out.set("economy.maxWage", maxWage,
                " Highest shadow wage, in emeralds per work unit (at least wage)");
        out.set("economy.wageSmoothing", wageSmoothing,
                " Share (0 to 1) of the gap to the value added per work unit of the last recipe a town gave labour to that its shadow wage closes each time it is updated");
        out.set("economy.refillHours", refillHours,
                " In-game hours to refill a shortfall (its gap to the buy target at its net rate) at which the town treats it as fully urgent and bids up to its market budget instead of its own cost");
        out.set("economy.urgencyBuying", urgencyBuying,
                " A town short of a good it cannot make fast enough bids above its own cost of making it. false keeps own cost as a hard limit");
        out.set("economy.distressSelling", distressSelling,
                " A town with a nearly full store or short of money sells below its own cost. false keeps own cost as a hard floor");
        out.set("economy.idleWageShare", idleWageShare,
                " Share (0 to 1) of the value added per work unit of a town's best recipe that its idle labour is worth: what it gives up by not putting the labour to its best use. 0 drops idle labour to wage");
        out.set("economy.upkeepEmergencyHours", upkeepEmergencyHours,
                " Hours of reserve below which a town makes what its villagers need before anything else, whatever it costs");
        out.set("economy.buyWhenCheaper", buyWhenCheaper,
                " A town stops making a good that costs it more than its local price times makeOrBuyMargin, and buys it instead");
        out.set("economy.makeOrBuyMargin", makeOrBuyMargin,
                " How much dearer than its local price a good may cost a town to make before it buys the good instead (1 = as soon as making it costs more)");
        out.set("milestones.enabled", milestonesEnabled,
                " Enable distance milestone rewards");
        out.set("trading.enabled", tradingEnabled,
                " Enable trading system");
        out.set("trading.maxPaymentPerTrade", tradingMaxPaymentPerTrade,
                " Most currency items a town pays for a single manual trade. Overflow past the output slot goes to the player's inventory");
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
