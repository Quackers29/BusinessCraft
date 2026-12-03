package com.quackers29.businesscraft.config;

import java.util.Arrays;
import java.util.Locale;

import com.quackers29.businesscraft.economy.JourneyProgress;
import com.quackers29.businesscraft.platform.DestinationMode;
import com.quackers29.businesscraft.town.data.ArrivalRewardMode;

/** Tourist spawning, travel, learned routes and the vehicles they board. */
public final class TouristConfig implements ConfigDomain {
    private static volatile TouristConfig current = new TouristConfig();

    /** The settings in force. */
    public static TouristConfig get() {
        return current;
    }

    /** Publishes a new set of settings. */
    public static void use(TouristConfig config) {
        current = config;
    }

    public boolean enabled = true;
    public int minPopulation = 5;
    public int maxPerTown = 1000;
    public double expiryMinutes = 120.0;
    public boolean expiryEnabled = true;
    public boolean notifyOnDeparture = true;
    /** Distance (blocks) required to reach tourist ranks 2, 3, and so on. */
    public int[] levelDistances = JourneyProgress.DEFAULT_TOURIST_LEVELS.clone();
    public DestinationMode defaultDestinationMode = DestinationMode.AUTO;
    public double autoMaxLearnedShare = 0.7;
    public double autoScoreHalfLifeMinutes = 10080.0;
    public double autoRideOnBaseChance = 0.45;
    public int autoRideOnMaxSkips = 4;
    public double autoDistanceBias = 0.75;
    public double autoRandomness = 0.35;
    public double maxTravelDistanceMultiplier = 2.0;
    /** What a destination town itself gets when a paying tourist batch arrives. */
    public ArrivalRewardMode arrivalReward = ArrivalRewardMode.TREASURY;
    /** Percent of the fare (treasury) or happiness points (happiness), 0 to 100; 0 turns the reward off. */
    public int arrivalRewardSize = 10;
    public boolean createSeatsEnabled = true;
    public boolean minecartsEnabled = true;
    public boolean boatsEnabled = true;

    @Override
    public void read(ConfigReader in) {
        enabled = in.bool("tourists.enabled", enabled);
        minPopulation = in.integer("tourists.minPopForTourists", minPopulation);
        maxPerTown = in.integer("tourists.maxTouristsPerTown", maxPerTown);
        expiryMinutes = in.decimal("tourists.touristExpiryMinutes", expiryMinutes);
        expiryEnabled = in.bool("tourists.enableTouristExpiry", expiryEnabled);
        notifyOnDeparture = in.bool("tourists.notifyOnTouristDeparture", notifyOnDeparture);
        levelDistances = in.risingInts("tourists.levelDistances", levelDistances);
        defaultDestinationMode = DestinationMode.fromConfig(
                in.string("tourists.defaultDestinationMode", defaultDestinationMode.toConfigValue()), defaultDestinationMode);
        autoMaxLearnedShare = in.share("tourists.autoMaxLearnedShare", autoMaxLearnedShare);
        autoScoreHalfLifeMinutes = in.positiveDecimal("tourists.autoScoreHalfLifeMinutes", autoScoreHalfLifeMinutes);
        autoRideOnBaseChance = in.share("tourists.autoRideOnBaseChance", autoRideOnBaseChance);
        autoRideOnMaxSkips = in.positiveInt("tourists.autoRideOnMaxSkips", autoRideOnMaxSkips);
        autoDistanceBias = in.nonNegativeDecimal("tourists.autoDistanceBias", autoDistanceBias);
        autoRandomness = in.share("tourists.autoRandomness", autoRandomness);
        maxTravelDistanceMultiplier = in.positiveDecimal("tourists.maxTravelDistanceMultiplier", maxTravelDistanceMultiplier);
        arrivalReward = in.choice("tourists.arrivalReward", arrivalReward);
        arrivalRewardSize = Math.min(100, in.nonNegativeInt("tourists.arrivalRewardSize", arrivalRewardSize));
        createSeatsEnabled = in.bool("vehicles.enableCreateSeats", createSeatsEnabled);
        minecartsEnabled = in.bool("vehicles.enableMinecarts", minecartsEnabled);
        boatsEnabled = in.bool("vehicles.enableBoats", boatsEnabled);
    }

    @Override
    public void write(ConfigWriter out) {
        out.set("tourists.enabled", enabled,
                " Master switch - completely disables tourist spawning globally");
        out.set("tourists.minPopForTourists", minPopulation,
                " Minimum population required to spawn tourists");
        out.set("tourists.maxTouristsPerTown", maxPerTown,
                " Maximum tourists per town");
        out.set("tourists.touristExpiryMinutes", expiryMinutes,
                " Tourist expiry time in minutes (0 = never expire)");
        out.set("tourists.enableTouristExpiry", expiryEnabled,
                " Enable tourist expiry system");
        out.set("tourists.notifyOnTouristDeparture", notifyOnDeparture,
                " Notify origin town when tourist departs");
        out.set("tourists.levelDistances", Arrays.stream(levelDistances).boxed().toList(),
                " Blocks traveled to reach tourist ranks 2, 3, ... (rank 1 is below the first number). Default 500/1500/3000/6000 lines up with the linear fare (about 5/15/30/60 emeralds per tourist at metersPerEmerald=100).");
        out.set("tourists.defaultDestinationMode", defaultDestinationMode.toConfigValue(),
                " Default destination mode for newly placed platforms: any, auto, or specific");
        out.set("tourists.autoMaxLearnedShare", autoMaxLearnedShare,
                " AUTO: max fraction of spawns using learned destinations once confidence is full (0.0-1.0)");
        out.set("tourists.autoScoreHalfLifeMinutes", autoScoreHalfLifeMinutes,
                " AUTO: half-life for learned route scores, in in-game minutes (decays on world time, not wall clock)");
        out.set("tourists.autoRideOnBaseChance", autoRideOnBaseChance,
                " AUTO: base chance (0-1) an Any-Town tourist stays on at an intermediate platform stop");
        out.set("tourists.autoRideOnMaxSkips", autoRideOnMaxSkips,
                " AUTO: after this many skipped stops, the tourist must alight at the next stop");
        out.set("tourists.autoDistanceBias", autoDistanceBias,
                " AUTO: spawn weight boost for farther learned towns (0 = score only)");
        out.set("tourists.autoRandomness", autoRandomness,
                " AUTO: random jitter on learned spawn weights (0-1, fraction of weight)");
        out.set("tourists.maxTravelDistanceMultiplier", maxTravelDistanceMultiplier,
                " Paid distance is capped at this times the straight-line distance.");
        out.set("tourists.arrivalReward", arrivalReward.name().toLowerCase(Locale.ROOT),
                " Bonus for a town when paying tourists arrive, on top of the fare on its payment board: treasury (emeralds into the town's own stock), happiness (a boost that fades) or none");
        out.set("tourists.arrivalRewardSize", arrivalRewardSize,
                " Size of the arrival bonus (0-100, 0 = off). treasury: percent of the fare. happiness: points, which do not stack");
        out.set("vehicles.enableCreateSeats", createSeatsEnabled,
                " Tourists board seats on stopped Create contraptions, including trains");
        out.set("vehicles.enableMinecarts", minecartsEnabled,
                " Tourists board stopped, empty minecarts");
        out.set("vehicles.enableBoats", boatsEnabled,
                " Tourists board stopped boats, one per boat");
    }

    /** {@link #autoScoreHalfLifeMinutes} in ticks, with a one-minute floor. */
    public double scoreHalfLifeTicks() {
        return halfLifeMinutesToTicks(autoScoreHalfLifeMinutes);
    }

    public static double halfLifeMinutesToTicks(double minutes) {
        return Math.max(1.0, minutes) * 60.0 * 20.0;
    }
}
