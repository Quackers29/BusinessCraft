package com.quackers29.businesscraft.config;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.file.CommentedFileConfig;
import com.quackers29.businesscraft.economy.JourneyProgress;
import com.quackers29.businesscraft.platform.DestinationMode;
import com.quackers29.businesscraft.town.data.TouristDestinationLearning;
import org.slf4j.Logger;
import com.mojang.logging.LogUtils;

public class ConfigLoader {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String CONFIG_FILE_NAME = "businesscraft.toml";
    private static final String DEFAULT_CONFIG_RESOURCE = "/assets/businesscraft/config/businesscraft.toml";

    // Vehicle-related config
    public static volatile boolean enableCreateTrains = true;
    public static volatile boolean enableMinecarts = true;
    public static volatile double minecartStopThreshold = 0.001;
    public static volatile int vehiclePositionRetentionSeconds = 60;
    public static volatile int maxTrackedVehicles = 256;

    // Town-related config
    public static volatile List<String> townNames = new ArrayList<>();
    public static volatile int minPopForTourists = 5;
    public static volatile int defaultStartingPopulation = 5;
    /** Starting boundary radius (blocks) of every town; {@code border} upgrades add to it. */
    public static volatile int defaultBorderRadius = 10;
    /**
     * Highest search radius one platform may use, in blocks. Each platform still starts at 10.
     * Spread cannot exceed that platform's own radius.
     */
    public static volatile int maxPlatformSearchRadius = 100;
    public static volatile boolean craftableTownInterface = true;
    public static volatile int maxTouristsPerTown = 1000;

    // Tourist-related config
    public static volatile double touristExpiryMinutes = 120.0;
    public static volatile boolean enableTouristExpiry = true;
    /** Ticks a visitor must stand still in a platform area before the arrival is paid. */
    public static volatile int touristArrivalDwellTicks = 40;
    /** Largest movement (blocks) between arrival checks that still counts as standing still. */
    public static volatile double touristArrivalStillThreshold = 0.001;
    public static volatile boolean notifyOnTouristDeparture = true;
    /**
     * Distance (blocks) required to reach tourist ranks 2, 3, …. Rank 1 is everyone below the first entry.
     * Defaults line up with the linear fare: 500 m ≈ 5 emeralds, 6000 m ≈ 60 emeralds (past the bread milestone).
     */
    public static volatile int[] touristLevelDistances = JourneyProgress.DEFAULT_TOURIST_LEVELS.clone();
    /**
     * Cumulative visitor-blocks required to reach town notoriety tiers 2, 3, ….
     */
    public static volatile int[] notorietyDistances = JourneyProgress.DEFAULT_TOWN_TIERS.clone();

    // Tourism economy config
    /** Blocks traveled per emerald (linear curve: exponent = 1). Default 100 → 1 km ≈ 10 emeralds/tourist. */
    public static volatile int metersPerEmerald = 100;
    // Minimum average travel distance (blocks) for an arrival batch to earn any payment.
    // Blocks the adjacent-town exploit (~55-block spacing farming the 1-emerald floor).
    public static volatile int minPayoutDistance = 100;
    /** Power exponent for the optional non-linear fare curve (1.0 = linear via metersPerEmerald). */
    public static volatile double payoutCurveExponent = 1.0;
    /** Reference distance (blocks) when payoutCurveExponent != 1.0. */
    public static volatile int payoutReferenceBlocks = 1000;
    /** Emeralds per tourist at payoutReferenceBlocks when using a non-linear exponent. */
    public static volatile double payoutEmeraldsPerTouristAtReference = 10.0;

    // Distance milestone config
    public static volatile boolean enableMilestones = true;
    /** Immutable snapshot; a reload publishes a new map. */
    public static volatile Map<Integer, List<String>> milestoneRewards = Map.of();

    // Player tracking config
    public static volatile boolean playerTracking = true;
    public static volatile boolean townBoundaryMessages = true;

    // Trading config
    public static volatile boolean tradingEnabled = false;
    public static volatile int tradingMaxPaymentPerTrade = 2304;
    public static volatile float tradingRestockRate = 0.5f;
    public static volatile float tradingDefaultMaxStock = 1000.0f;
    public static volatile String currencyItem = "minecraft:emerald";

    // Production config
    public static volatile boolean productionEnabled = false;
    public static volatile int dailyTickInterval = 24000;
    public static volatile int minStockPercent = 60;
    public static volatile int excessStockPercent = 80;
    /** Writes the production event CSV. Off unless the toml key or a run override turns it on. */
    public static volatile boolean productionEventLog = false;
    /** Empty uses {@code <server run dir>/businesscraft-debug}. */
    public static volatile String productionEventLogDir = "";
    public static volatile int debugOverlayRefreshTicks = 20;
    public static volatile int debugOverlayScrollStep = 15;

    // Contract Timing Config
    public static volatile double contractAuctionDurationMinutes = 1.0;
    public static volatile double contractCourierAcceptanceMinutes = 2.0;
    public static volatile double contractCourierDeliveryMinutesPerMeter = 0.05;
    public static volatile double contractSnailMailDeliveryMinutesPerMeter = 0.1;
    public static volatile int contractCourierPickupMargin = 10;
    public static volatile int contractPageSize = 20;
    public static volatile int contractHistoryLimit = 50;
    public static volatile int contractMaxStoredHistory = 500;
    public static volatile int contractVisibleBids = 2;
    public static volatile int platformRadiusStep = 1;
    public static volatile int platformRadiusStepFast = 5;
    public static volatile int platformScreenRefreshTicks = 40;

    // Display Config
    public static volatile String displayTimezone = "UTC";

    // Phase 11: Global system toggles
    public static volatile boolean touristSystemEnabled = true;

    /** Default destination mode for newly placed platforms (any, auto, specific). */
    public static volatile DestinationMode defaultDestinationMode = DestinationMode.AUTO;
    /** Max fraction of AUTO spawns that use a learned destination once confidence is full (0–1). */
    public static volatile double touristAutoMaxLearnedShare = 0.7;
    /** Score half-life for learned routes, in in-game minutes (converted to ticks at use). */
    public static volatile double touristAutoScoreHalfLifeMinutes = 10080.0;
    public static volatile double touristAutoScoreHalfLifeTicks = 10080.0 * 60.0 * 20.0;
    public static volatile double touristAutoPruneFloor = 0.05;
    /** Learning results kept per town while its Town Centre chunk is unloaded. */
    public static volatile int touristAutoMaxPendingRouteEvents = 256;
    public static volatile int touristAutoMaxLearnedTowns = 12;
    /** Total learned score required before AUTO prefers learned routes over pure exploration. */
    public static volatile double touristAutoMinScoreForLearning = 2.0;
    /** Score removed when a learned-destination tourist expires without arriving. */
    public static volatile double touristAutoExpiryPenalty = 1.0;
    /** Multiplier applied to average trip duration (ticks) when computing per-route score half-life. */
    public static volatile double touristAutoFadeTripMultiplier = 2.0;
    /** Base probability (0–1) an open-ticket tourist stays on at an intermediate platform stop. */
    public static volatile double touristAutoRideOnBaseChance = 0.45;
    /** Added stay probability per block traveled divided by {@link #touristAutoRideOnDistanceReferenceBlocks}. */
    public static volatile double touristAutoRideOnDistanceBonusScale = 0.35;
    /** Blocks used to normalize traveled distance for ride-on stay chance. */
    public static volatile double touristAutoRideOnDistanceReferenceBlocks = 500.0;
    /** Stay probability subtracted per town already skipped on this trip. */
    public static volatile double touristAutoRideOnSkipPenalty = 0.12;
    /** Upper cap on stay probability at a single stop. */
    public static volatile double touristAutoRideOnMaxStayChance = 0.92;
    /** After this many ride-on skips, the next stop must be an alight. */
    public static volatile int touristAutoRideOnMaxSkips = 4;
    /** Fraction of a full arrival credit when a town is passed without alighting. */
    public static volatile double touristAutoPassReachWeight = 0.35;
    /** Spawn weight multiplier strength for farther learned towns (0 = score-only). */
    public static volatile double touristAutoDistanceBias = 0.75;
    /** Random jitter on spawn weights (0 = none, 1 = up to ±100%). */
    public static volatile double touristAutoRandomness = 0.35;

    public static volatile boolean contractsEnabled = false;
    public static volatile boolean researchEnabled = false;
    /** Ticks between recalculations of what a town wants for its next upgrade. */
    public static volatile int researchWantsIntervalTicks = 100;
    /** Least ticks between client syncs while items drain through a Town Centre's input slot. */
    public static volatile int slotSyncIntervalTicks = 10;

    // Jade tooltip integration (optional mod; these toggles apply when Jade is installed)
    public static volatile boolean jadePlatformInterfaceTooltip = true;
    public static volatile boolean jadeTownInterfaceTooltip = true;
    public static volatile boolean jadeTouristTooltip = true;
    /** Top learned towns shown on Platform Interface tooltips in AUTO mode. */
    public static volatile int jadeMaxLearnedRoutesInTooltip = 3;

    // Network security & validation limits
    /** Maximum reach (blocks) for C2S town/platform/block-entity interactions. */
    public static volatile double maxInteractionReach = 8.0;
    /** Minimum permission level (0-4) required for admin/debug C2S packets. */
    public static volatile int adminPermissionLevel = 2;
    /** Maximum allowed length of a town name submitted via network packets. */
    public static volatile int maxTownNameLength = 30;
    /** Maximum allowed length of a platform name submitted via network packets. */
    public static volatile int maxPlatformNameLength = 32;
    /** Maximum string length accepted when decoding general C2S packet string fields. */
    public static volatile int maxPacketStringLength = 128;
    /** Maximum page size accepted in C2S contract list requests. */
    public static volatile int maxContractPageSize = 100;
    /** Maximum page index accepted in C2S contract list requests. */
    public static volatile int maxContractPageIndex = 10000;
    /** Maximum slot index accepted in C2S storage/trade packets. */
    public static volatile int maxStorageSlotIndex = 64;
    /** Maximum item stack count accepted in a single C2S storage/trade packet. */
    public static volatile int maxItemTransferCount = 64;
    /** Maximum bid amount accepted in C2S contract bid packets. */
    public static volatile float maxBidAmount = 1_000_000.0f;

    /** Most platforms one town may have. Default 10. */
    public static volatile int maxPlatformsPerTown = 10;
    /** Closest two Platform Interfaces of one town may be, in blocks (3D). Default 5. */
    public static volatile int platformMinSeparation = 5;
    /** Players within this many blocks are told when a Platform Interface goes inactive. Default 32.0. */
    public static volatile double platformNoticeRadius = 32.0;
    /** Ticks between Platform Interface re-checks of its town link. Default 40. */
    public static volatile int platformLinkRefreshTicks = 40;
    /** Visit history entries each town keeps. Default 50. */
    public static volatile int maxVisitHistory = 50;
    /** Ticks between a town recalculating the resources it wants. Default 20. */
    /** Ticks between server refreshes of an open town overview menu. Default 20. */
    public static volatile int overviewRefreshTicks = 20;
    /** Largest amount of one item accepted as a new town's initial resources. Default 3456. */
    public static volatile int maxInitialResourceAmount = 3456;
    /** Most different item types accepted as a new town's initial resources. Default 100. */
    public static volatile int maxInitialResourceTypes = 100;
    /** Players within this many blocks of a Town Centre receive its menu data pushes. Default 64.0. */
    public static volatile double townInterfaceSyncRadius = 64.0;
    /** Rewards a town payment board keeps; the oldest are dropped beyond this. Default 100. */
    public static volatile int paymentBoardMaxRewards = 100;
    /** Real days an unclaimed reward waits before it expires. Default 7. */
    public static volatile int paymentRewardExpiryDays = 7;
    /** Real days an expired reward is kept before it is deleted. Default 30. */
    public static volatile int paymentExpiredPurgeDays = 30;
    /** Ticks between a town scanning for contracts to create or bid on. Default 100. */
    public static volatile int contractCheckIntervalTicks = 100;
    /** Most contracts one town may have active at once. Default 3. */
    public static volatile int contractMaxActivePerTown = 3;
    /** A town's total bid budget is at most this times the base price. Default 3.0. */
    public static volatile double contractMaxBidMultiplier = 3.0;
    /** Same as maxBidMultiplier, but for items the town has marked as wanted. Default 5.0. */
    public static volatile double contractWantedBidMultiplier = 5.0;
    /** Most units a town offers in one automatic sell contract. Default 10000. */
    public static volatile int contractMaxSellQuantity = 10000;
    /** A new bid must beat the highest by at least this many emeralds. Default 1.0. */
    public static volatile double contractMinBidIncrement = 1.0;
    /** A new bid must beat the highest by at least this share of it (0-1). Default 0.1. */
    public static volatile double contractMinBidIncrementShare = 0.1;
    /** Lowest unit price a town sets on an automatic sell contract. Default 0.1. */
    public static volatile double contractMinSellPrice = 0.1;
    /** Largest quantity any sell contract may hold. Default 10000000. */
    public static volatile int contractMaxQuantity = 10000000;
    /** Lowest unit price any sell contract may hold. Default 0.01. */
    public static volatile double contractMinUnitPrice = 0.01;
    /** Highest unit price any sell contract may hold. Default 1000000.0. */
    public static volatile double contractMaxUnitPrice = 1000000.0;
    /** Blocks between two towns that cost one emerald of courier fee. Default 10.0. */
    public static volatile double contractCourierBlocksPerEmerald = 10.0;
    /** Lowest global market price an item can fall to. Default 0.0001. */
    public static volatile double marketMinPrice = 0.0001;
    /** Fraction the market price drops when an auction ends without bids (0-1). Default 0.05. */
    public static volatile double marketFailedAuctionDropRate = 0.05;
    /** Weight of a trade's price when the market price moves toward it (0-1). Default 0.1. */
    public static volatile double marketPriceLearningRate = 0.1;
    /** Estimated market price per unit of production effort. Default 20.0. */
    public static volatile double estimatedPricePerEffort = 20.0;
    /** Slowest research speed multiplier a town can be pushed down to. Default 0.1. */
    public static volatile double researchMinSpeedModifier = 0.1;
    /** Ticks between an idle town picking its next research. Default 200. */
    public static volatile int researchAiCheckIntervalTicks = 200;
    /** Base happiness a town gets from food once stock reaches minStockPercent. Default 50.0. */
    public static volatile double baseHappinessAtMinStock = 50.0;
    /** Paid distance is capped at this times the straight-line distance. Default 2.0. */
    public static volatile double touristMaxTravelDistanceMultiplier = 2.0;
    /** Milliseconds without a new arrival before a batch of visits is flushed. Default 1000. */
    public static volatile int visitBufferTimeoutMillis = 1000;
    /** Tries made to find a free standing spot for a new tourist. Default 3. */
    public static volatile int touristSpawnAttempts = 3;
    /** Blocks a tourist must move from its spawn to count as having moved. Default 2.0. */
    public static volatile double touristMovementThreshold = 2.0;
    /** Ticks between tourist speed and movement samples. Default 40. */
    public static volatile int touristPositionUpdateTicks = 40;
    /** Blocks per sample below which a tourist counts as stationary. Default 0.5. */
    public static volatile double touristStationaryThreshold = 0.5;
    /** Blocks per second above which a tourist reacts to its speed. Default 0.5. */
    public static volatile double touristSpeedThreshold = 0.5;
    /** Ticks between a tourist's speed reactions. Default 100. */
    public static volatile int touristSpeedReactionCooldownTicks = 100;
    /** Players within this many blocks receive town and platform notifications. Default 64. */
    public static volatile int notificationRange = 64;
    /** Milliseconds between town boundary messages to one player. Default 2000. */
    public static volatile int boundaryMessageCooldownMillis = 2000;
    /** Ticks between boundary checks for each player. Default 10. */
    public static volatile int boundaryTrackingIntervalTicks = 10;
    /** Blocks a player must move before the boundary is re-checked. Default 4.0. */
    public static volatile double boundaryMinMoveDistance = 4.0;

    /** Ticks a platform path or town boundary outline stays on screen. Default 600. */
    public static volatile int visualizationDurationTicks = 600;
    /** Most outlines of one kind shown at once; the oldest are dropped beyond this. Default 50. */
    public static volatile int visualizationMaxActive = 50;
    /** Platform paths are drawn within this many blocks. Default 128. */
    public static volatile int platformRenderDistance = 128;
    /** Town boundary outlines are drawn within this many blocks. Default 256. */
    public static volatile int boundaryRenderDistance = 256;
    /** Milliseconds between client requests for fresh boundary radii. Default 2000. */
    public static volatile int boundarySyncIntervalMillis = 2000;
    /** Blocks around the player the client searches for a Town Centre block. Default 128. */
    public static volatile int clientTownSearchRadius = 128;

    /** Quiet time after the last file event before a changed config is reloaded. */
    public static volatile int configReloadDebounceMillis = 250;

    private static final Executor DIRECT = Runnable::run;
    /** Where hot reloads run: the server thread while a world is loaded, so a tick never sees a half-applied reload. */
    private static volatile Executor reloadExecutor = DIRECT;

    public static void setReloadExecutor(Executor executor) {
        reloadExecutor = executor == null ? DIRECT : executor;
    }

    private ConfigLoader() {
    }

    /** Called once by each loader at startup: loads the config and starts watching it. */
    public static void initialize() {
        loadConfig();
        registerWithHotReload();
    }

    /** Stops the file watcher. Called when the dedicated server or the client shuts down. */
    public static void shutdownHotReload() {
        ConfigurationService.shutdownInstance();
    }

    private static void registerWithHotReload() {
        try {
            Path configDir = com.quackers29.businesscraft.api.PlatformAccess.platform.getConfigDirectory();
            Path configPath = configDir.resolve(CONFIG_FILE_NAME);
            ConfigurationService.getInstance().registerConfiguration(
                    "businesscraft-main",
                    configPath,
                    filePath -> reloadExecutor.execute(ConfigLoader::loadConfig));
        } catch (Exception e) {
            LOGGER.warn("Failed to register configuration for hot-reloading: {}", e.getMessage());
        }
    }

    public static void loadConfig() {
        try {
            Path configDir = com.quackers29.businesscraft.api.PlatformAccess.platform.getConfigDirectory();
            Path configFile = configDir.resolve(CONFIG_FILE_NAME);

            // Create config directory if it doesn't exist
            if (!Files.exists(configDir)) {
                Files.createDirectories(configDir);
            }

            // Copy default config from resources if file doesn't exist
            if (!Files.exists(configFile)) {
                copyDefaultConfig(configFile);
            }

            // Load config using NightConfig
            try (CommentedFileConfig config = CommentedFileConfig.builder(configFile)
                    .preserveInsertionOrder()
                    .build()) {

                config.load();

                // General settings
                // Town spacing uses boundary radii (TownBoundaryService), not a flat min-distance key
                defaultStartingPopulation = config.getIntOrElse("general.defaultStartingPopulation", 5);
                defaultBorderRadius = config.getIntOrElse("general.defaultBorderRadius", 10);
                craftableTownInterface = config.getOrElse("general.craftableTownInterface", true);
                configReloadDebounceMillis = readPositiveInt(config, "general.configReloadDebounceMillis", 250);
                int configuredMaxRadius = config.getIntOrElse("platforms.maxSearchRadius", 100);
                maxPlatformSearchRadius = Math.max(1, configuredMaxRadius);
                platformRadiusStep = Math.max(1, config.getIntOrElse("platforms.radiusStep", 1));
                platformRadiusStepFast = Math.max(platformRadiusStep, config.getIntOrElse("platforms.radiusStepFast", 5));
                platformScreenRefreshTicks = readPositiveInt(config, "platforms.screenRefreshTicks", 40);
                townNames = config.getOrElse("general.townNames", getDefaultTownNames());

                // Vehicle settings
                enableCreateTrains = config.getOrElse("vehicles.enableCreateTrains", true);
                enableMinecarts = config.getOrElse("vehicles.enableMinecarts", true);
                minecartStopThreshold = readDouble(config, "vehicles.minecartStopThreshold", 0.001);
                vehiclePositionRetentionSeconds = readPositiveInt(config, "vehicles.positionRetentionSeconds", 60);
                maxTrackedVehicles = readPositiveInt(config, "vehicles.maxTrackedVehicles", 256);

                // Tourist settings
                minPopForTourists = config.getIntOrElse("tourists.minPopForTourists", 5);
                maxTouristsPerTown = config.getIntOrElse("tourists.maxTouristsPerTown", 1000);
                touristExpiryMinutes = readDouble(config, "tourists.touristExpiryMinutes", 120.0);
                enableTouristExpiry = config.getOrElse("tourists.enableTouristExpiry", true);
                touristArrivalDwellTicks = readPositiveInt(config, "tourists.arrivalDwellTicks", 40);
                touristArrivalStillThreshold = readPositiveDouble(config, "tourists.arrivalStillThreshold", 0.001);
                notifyOnTouristDeparture = config.getOrElse("tourists.notifyOnTouristDeparture", true);
                touristSystemEnabled = config.getOrElse("tourists.enabled", true);
                defaultDestinationMode = readDestinationMode(config, "tourists.defaultDestinationMode",
                        DestinationMode.AUTO);
                touristAutoMaxLearnedShare = readShare(config, "tourists.autoMaxLearnedShare", 0.7);
                touristAutoScoreHalfLifeMinutes = readPositiveDouble(config, "tourists.autoScoreHalfLifeMinutes",
                        10080.0);
                touristAutoScoreHalfLifeTicks = TouristDestinationLearning.halfLifeMinutesToTicks(
                        touristAutoScoreHalfLifeMinutes);
                touristAutoMaxPendingRouteEvents = readPositiveInt(config, "tourists.autoMaxPendingRouteEvents", 256);
                touristAutoPruneFloor = readNonNegativeDouble(config, "tourists.autoPruneFloor", 0.05);
                touristAutoMaxLearnedTowns = readPositiveInt(config, "tourists.autoMaxLearnedTowns", 12);
                touristAutoMinScoreForLearning = readPositiveDouble(config, "tourists.autoMinScoreForLearning", 2.0);
                touristAutoExpiryPenalty = readNonNegativeDouble(config, "tourists.autoExpiryPenalty", 1.0);
                touristAutoFadeTripMultiplier = readPositiveDouble(config, "tourists.autoFadeTripMultiplier", 2.0);
                touristAutoRideOnBaseChance = readShare(config, "tourists.autoRideOnBaseChance", 0.45);
                touristAutoRideOnDistanceBonusScale = readShare(config, "tourists.autoRideOnDistanceBonusScale", 0.35);
                touristAutoRideOnDistanceReferenceBlocks = readPositiveDouble(config,
                        "tourists.autoRideOnDistanceReferenceBlocks", 500.0);
                touristAutoRideOnSkipPenalty = readShare(config, "tourists.autoRideOnSkipPenalty", 0.12);
                touristAutoRideOnMaxStayChance = readShare(config, "tourists.autoRideOnMaxStayChance", 0.92);
                touristAutoRideOnMaxSkips = readPositiveInt(config, "tourists.autoRideOnMaxSkips", 4);
                touristAutoPassReachWeight = readNonNegativeDouble(config, "tourists.autoPassReachWeight", 0.35);
                touristAutoDistanceBias = readNonNegativeDouble(config, "tourists.autoDistanceBias", 0.75);
                touristAutoRandomness = readShare(config, "tourists.autoRandomness", 0.35);
                touristLevelDistances = readRisingInts(config, "tourists.levelDistances",
                        JourneyProgress.DEFAULT_TOURIST_LEVELS);
                notorietyDistances = readRisingInts(config, "economy.notorietyDistances",
                        JourneyProgress.DEFAULT_TOWN_TIERS);

                // Economy settings
                metersPerEmerald = readPositiveInt(config, "economy.metersPerEmerald", 100);
                minPayoutDistance = config.getIntOrElse("economy.minPayoutDistance", 100);
                payoutCurveExponent = readDouble(config, "economy.payoutCurveExponent", 1.0);
                payoutReferenceBlocks = config.getIntOrElse("economy.payoutReferenceBlocks", 1000);
                payoutEmeraldsPerTouristAtReference = readDouble(config, "economy.payoutEmeraldsPerTouristAtReference", 10.0);
                currencyItem = config.getOrElse("economy.currencyItem", "minecraft:emerald");

                // Milestone settings
                enableMilestones = config.getOrElse("milestones.enabled", true);
                loadMilestoneRewards(config);

                // Contract settings
                contractAuctionDurationMinutes = readDouble(config, "contracts.auctionDurationMinutes", 1.0);
                contractCourierAcceptanceMinutes = readDouble(config, "contracts.courierAcceptanceMinutes", 2.0);
                contractCourierDeliveryMinutesPerMeter = readDouble(config, "contracts.courierDeliveryMinutesPerMeter", 0.05);
                contractSnailMailDeliveryMinutesPerMeter = readDouble(config, "contracts.snailMailDeliveryMinutesPerMeter", 0.1);
                contractCourierPickupMargin = Math.max(0, config.getIntOrElse("contracts.courierPickupMargin", 10));
                contractsEnabled = config.getOrElse("contracts.enabled", false);
                contractPageSize = Math.max(1, config.getIntOrElse("contracts.pageSize", 20));
                contractHistoryLimit = Math.max(1, config.getIntOrElse("contracts.historyLimit", 50));
                contractMaxStoredHistory = Math.max(1, config.getIntOrElse("contracts.maxStoredHistory", 500));
                contractVisibleBids = Math.max(1, config.getIntOrElse("contracts.visibleBids", 2));

                // Production settings
                productionEnabled = config.getOrElse("production.enabled", false);
                dailyTickInterval = readPositiveInt(config, "production.dailyTickInterval", 24000);
                minStockPercent = config.getIntOrElse("production.minStockPercent", 60);
                excessStockPercent = config.getIntOrElse("production.excessStockPercent", 80);
                researchEnabled = config.getOrElse("research.enabled", false);
                researchWantsIntervalTicks = readPositiveInt(config, "research.wantsIntervalTicks", 100);
                productionEventLog = config.getOrElse("debug.productionEventLog", false);
                productionEventLogDir = config.getOrElse("debug.productionEventLogDir", "");
                debugOverlayRefreshTicks = readPositiveInt(config, "debug.overlayRefreshTicks", 20);
                debugOverlayScrollStep = readPositiveInt(config, "debug.overlayScrollStep", 15);

                // Trading settings
                tradingEnabled = config.getOrElse("trading.enabled", false);
                tradingMaxPaymentPerTrade = readPositiveInt(config, "trading.maxPaymentPerTrade", 2304);
                tradingRestockRate = config.<Number>getOrElse("trading.restockRate", 0.5).floatValue();
                tradingDefaultMaxStock = config.<Number>getOrElse("trading.defaultMaxStock", 1000.0).floatValue();

                // Display settings
                displayTimezone = config.getOrElse("display.timezone", "UTC");
                com.quackers29.businesscraft.util.BCTimeUtils.setTimezone(displayTimezone);

                // Player settings
                playerTracking = config.getOrElse("player.playerTracking", true);
                townBoundaryMessages = config.getOrElse("player.townBoundaryMessages", true);

                // Jade tooltips (ignored when Jade mod is not installed)
                jadePlatformInterfaceTooltip = config.getOrElse("jade.platformInterface", true);
                jadeTownInterfaceTooltip = config.getOrElse("jade.townInterface", true);
                jadeTouristTooltip = config.getOrElse("jade.tourist", true);
                jadeMaxLearnedRoutesInTooltip = Math.max(1,
                        config.getIntOrElse("jade.maxLearnedRoutesInTooltip", 3));

                // Network security & validation limits
                maxInteractionReach = readPositiveDouble(config, "network.maxInteractionReach", 8.0);
                adminPermissionLevel = Math.max(0, Math.min(4,
                        config.getIntOrElse("network.adminPermissionLevel", 2)));
                maxTownNameLength = readPositiveInt(config, "network.maxTownNameLength", 30);
                maxPlatformNameLength = readPositiveInt(config, "network.maxPlatformNameLength", 32);
                maxPacketStringLength = readPositiveInt(config, "network.maxPacketStringLength", 128);
                maxContractPageSize = readPositiveInt(config, "network.maxContractPageSize", 100);
                maxContractPageIndex = Math.max(0, config.getIntOrElse("network.maxContractPageIndex", 10000));
                maxStorageSlotIndex = Math.max(0, config.getIntOrElse("network.maxStorageSlotIndex", 64));
                maxItemTransferCount = readPositiveInt(config, "network.maxItemTransferCount", 64);
                maxBidAmount = (float) readPositiveDouble(config, "network.maxBidAmount", 1_000_000.0);
                slotSyncIntervalTicks = readPositiveInt(config, "network.slotSyncIntervalTicks", 10);

                // Externalized limits and tunables
                maxPlatformsPerTown = readPositiveInt(config, "platforms.maxPerTown", 10);
                platformMinSeparation = readPositiveInt(config, "platforms.minSeparation", 5);
                platformNoticeRadius = readPositiveDouble(config, "platforms.inactiveNoticeRadius", 32.0);
                platformLinkRefreshTicks = readPositiveInt(config, "platforms.linkRefreshTicks", 40);
                maxVisitHistory = readPositiveInt(config, "general.maxVisitHistory", 50);
                overviewRefreshTicks = readPositiveInt(config, "general.overviewRefreshTicks", 20);
                maxInitialResourceAmount = readPositiveInt(config, "network.maxInitialResourceAmount", 3456);
                maxInitialResourceTypes = readPositiveInt(config, "network.maxInitialResourceTypes", 100);
                townInterfaceSyncRadius = readPositiveDouble(config, "network.townInterfaceSyncRadius", 64.0);
                paymentBoardMaxRewards = readPositiveInt(config, "payment.maxRewards", 100);
                paymentRewardExpiryDays = readPositiveInt(config, "payment.rewardExpiryDays", 7);
                paymentExpiredPurgeDays = readPositiveInt(config, "payment.expiredPurgeDays", 30);
                contractCheckIntervalTicks = readPositiveInt(config, "contracts.checkIntervalTicks", 100);
                contractMaxActivePerTown = readPositiveInt(config, "contracts.maxActivePerTown", 3);
                contractMaxBidMultiplier = readPositiveDouble(config, "contracts.maxBidMultiplier", 3.0);
                contractWantedBidMultiplier = readPositiveDouble(config, "contracts.wantedBidMultiplier", 5.0);
                contractMaxSellQuantity = readPositiveInt(config, "contracts.maxSellQuantity", 10000);
                contractMinBidIncrement = readPositiveDouble(config, "contracts.minBidIncrement", 1.0);
                contractMinBidIncrementShare = readShare(config, "contracts.minBidIncrementShare", 0.1);
                contractMinSellPrice = readPositiveDouble(config, "contracts.minSellPrice", 0.1);
                contractMaxQuantity = readPositiveInt(config, "contracts.maxQuantity", 10000000);
                contractMinUnitPrice = readPositiveDouble(config, "contracts.minUnitPrice", 0.01);
                contractMaxUnitPrice = readPositiveDouble(config, "contracts.maxUnitPrice", 1000000.0);
                contractCourierBlocksPerEmerald = readPositiveDouble(config, "contracts.courierBlocksPerEmerald", 10.0);
                marketMinPrice = readPositiveDouble(config, "economy.marketMinPrice", 0.0001);
                marketFailedAuctionDropRate = readShare(config, "economy.marketFailedAuctionDropRate", 0.05);
                marketPriceLearningRate = readShare(config, "economy.marketPriceLearningRate", 0.1);
                estimatedPricePerEffort = readPositiveDouble(config, "economy.estimatedPricePerEffort", 20.0);
                researchMinSpeedModifier = readPositiveDouble(config, "research.minSpeedModifier", 0.1);
                researchAiCheckIntervalTicks = readPositiveInt(config, "research.aiCheckIntervalTicks", 200);
                baseHappinessAtMinStock = readPositiveDouble(config, "production.baseHappinessAtMinStock", 50.0);
                touristMaxTravelDistanceMultiplier = readPositiveDouble(config, "tourists.maxTravelDistanceMultiplier", 2.0);
                visitBufferTimeoutMillis = readPositiveInt(config, "tourists.visitBufferTimeoutMillis", 1000);
                touristSpawnAttempts = readPositiveInt(config, "tourists.spawnAttempts", 3);
                touristMovementThreshold = readPositiveDouble(config, "tourists.movementThreshold", 2.0);
                touristPositionUpdateTicks = readPositiveInt(config, "tourists.positionUpdateTicks", 40);
                touristStationaryThreshold = readPositiveDouble(config, "tourists.stationaryThreshold", 0.5);
                touristSpeedThreshold = readPositiveDouble(config, "tourists.speedThreshold", 0.5);
                touristSpeedReactionCooldownTicks = readPositiveInt(config, "tourists.speedReactionCooldownTicks", 100);
                notificationRange = readPositiveInt(config, "player.notificationRange", 64);
                boundaryMessageCooldownMillis = readPositiveInt(config, "player.boundaryMessageCooldownMillis", 2000);
                boundaryTrackingIntervalTicks = readPositiveInt(config, "player.trackingIntervalTicks", 10);
                boundaryMinMoveDistance = readPositiveDouble(config, "player.minMoveDistance", 4.0);
                visualizationDurationTicks = readPositiveInt(config, "visualization.durationTicks", 600);
                visualizationMaxActive = readPositiveInt(config, "visualization.maxActive", 50);
                platformRenderDistance = readPositiveInt(config, "visualization.platformRenderDistance", 128);
                boundaryRenderDistance = readPositiveInt(config, "visualization.boundaryRenderDistance", 256);
                boundarySyncIntervalMillis = readPositiveInt(config, "visualization.boundarySyncIntervalMillis", 2000);
                clientTownSearchRadius = readPositiveInt(config, "visualization.townSearchRadius", 128);
            }

            // Load registries after config
            loadRegistries();

            LOGGER.info("Loaded BusinessCraft configuration from {}", configFile);

        } catch (Exception e) {
            LOGGER.error("Failed to load config: {}", e.getMessage(), e);
            // Use defaults on error
        } finally {
            applyRunOverrides();
        }
    }

    /**
     * System properties set for one process (the showcase launcher) win over the toml file
     * and are not written back, so the next run stays at the file's values.
     */
    private static void applyRunOverrides() {
        productionEnabled = flag("businesscraft.production.enabled", productionEnabled);
        researchEnabled = flag("businesscraft.research.enabled", researchEnabled);
        contractsEnabled = flag("businesscraft.contracts.enabled", contractsEnabled);
        productionEventLog = flag("businesscraft.debug.productionEventLog", productionEventLog);
        String dir = System.getProperty("businesscraft.debug.productionEventLogDir");
        if (dir != null) {
            productionEventLogDir = dir;
        }
    }

    private static boolean flag(String key, boolean current) {
        String value = System.getProperty(key);
        return value == null ? current : Boolean.parseBoolean(value);
    }

    private static void copyDefaultConfig(Path targetPath) {
        try (InputStream is = ConfigLoader.class.getResourceAsStream(DEFAULT_CONFIG_RESOURCE)) {
            if (is != null) {
                Files.copy(is, targetPath);
                LOGGER.info("Created default configuration file: {}", targetPath);
            } else {
                LOGGER.warn("Default config resource not found, creating minimal config");
                saveConfig();
            }
        } catch (IOException e) {
            LOGGER.error("Failed to copy default config: {}", e.getMessage());
        }
    }

    private static void loadMilestoneRewards(CommentedFileConfig config) {
        Map<Integer, List<String>> loaded = new HashMap<>();

        List<CommentedConfig> rewards = config.getOrElse("milestones.rewards", new ArrayList<>());
        if (rewards.isEmpty()) {
            // Tourism-only beta defaults: 1000m apple, 5000m bread
            loaded.put(1000, List.of("minecraft:apple:1"));
            loaded.put(5000, List.of("minecraft:bread:1"));
        }

        for (CommentedConfig reward : rewards) {
            int distance = reward.<Number>getOrElse("distance", 0).intValue();
            List<String> items = reward.getOrElse("items", new ArrayList<>());
            if (distance > 0 && !items.isEmpty()) {
                loaded.put(distance, List.copyOf(items));
            }
        }
        milestoneRewards = Collections.unmodifiableMap(loaded);
    }

    private static void loadRegistries() {
        ConfigWarnings.clear();
        // Load registries for both integrated servers and display mapping
        com.quackers29.businesscraft.economy.ResourceRegistry.load();
        com.quackers29.businesscraft.production.ProductionRegistry.load();
        com.quackers29.businesscraft.production.UpgradeRegistry.load();
        com.quackers29.businesscraft.world.BiomeRegistry.load();
        ConfigValidator.validate();
    }

    private static List<String> getDefaultTownNames() {
        return List.of("Riverside", "Hillcrest", "Meadowbrook", "Oakville", "Stonebridge",
                "Willowglen", "Sunnyvale", "Cedarwood", "Maplehaven", "Brookside",
                "Fairview", "Pinehurst", "Elmwood", "Greystone");
    }

    public static void saveConfig() {
        try {
            Path configDir = com.quackers29.businesscraft.api.PlatformAccess.platform.getConfigDirectory();
            Path configFile = configDir.resolve(CONFIG_FILE_NAME);

            if (!Files.exists(configDir)) {
                Files.createDirectories(configDir);
            }

            try (CommentedFileConfig config = CommentedFileConfig.builder(configFile)
                    .preserveInsertionOrder()
                    .build()) {

                // General settings
                config.set("general.defaultStartingPopulation", defaultStartingPopulation);
                config.setComment("general.defaultStartingPopulation", " Default starting population for new towns");
                config.set("general.defaultBorderRadius", defaultBorderRadius);
                config.setComment("general.defaultBorderRadius", " Starting boundary radius in blocks of every town; border upgrades add to it. A new town must be at least this plus the existing town's radius away.");
                config.set("general.craftableTownInterface", craftableTownInterface);
                config.setComment("general.craftableTownInterface", " When false: the Town Centre crafting recipe is disabled and placed Town Centres are nearly indestructible in survival (creative players can still break them). When true (default): craftable and breakable. The recipe follows a change after /reload or a restart.");
                config.set("general.configReloadDebounceMillis", configReloadDebounceMillis);
                config.setComment("general.configReloadDebounceMillis",
                        " Milliseconds of quiet after the last change to this file before it is reloaded");
                config.set("general.townNames", townNames);
                config.setComment("general.townNames", " List of random town names for auto-naming");

                config.set("platforms.maxSearchRadius", maxPlatformSearchRadius);
                config.setComment("platforms.maxSearchRadius",
                        " Highest search radius a platform may use, in blocks. Default 100. "
                                + "Each platform still starts at 10 with spread 0. "
                                + "Spread cannot exceed that platform's own search radius.");
                config.set("platforms.radiusStep", platformRadiusStep);
                config.setComment("platforms.radiusStep",
                        " Blocks added or removed per click on a platform radius or spread control. Default 1.");
                config.set("platforms.radiusStepFast", platformRadiusStepFast);
                config.setComment("platforms.radiusStepFast",
                        " Blocks added or removed per click while Shift is held. Default 5.");
                config.set("platforms.screenRefreshTicks", platformScreenRefreshTicks);
                config.setComment("platforms.screenRefreshTicks",
                        " Client ticks between data requests while the Platform Interface screen is open. Default 40.");

                // Vehicle settings
                config.set("vehicles.enableCreateTrains", enableCreateTrains);
                config.setComment("vehicles.enableCreateTrains", " Enable Create mod train integration");
                config.set("vehicles.enableMinecarts", enableMinecarts);
                config.setComment("vehicles.enableMinecarts", " Enable minecart detection for tourists");
                config.set("vehicles.minecartStopThreshold", minecartStopThreshold);
                config.setComment("vehicles.minecartStopThreshold", " Minecart stop velocity threshold");
                config.set("vehicles.positionRetentionSeconds", vehiclePositionRetentionSeconds);
                config.setComment("vehicles.positionRetentionSeconds",
                        " Seconds a vehicle's last position is remembered after it was last seen. Default 60.");
                config.set("vehicles.maxTrackedVehicles", maxTrackedVehicles);
                config.setComment("vehicles.maxTrackedVehicles",
                        " Most vehicle positions each Town Centre remembers. Default 256.");

                // Tourist settings
                config.set("tourists.minPopForTourists", minPopForTourists);
                config.setComment("tourists.minPopForTourists", " Minimum population required to spawn tourists");
                config.set("tourists.maxTouristsPerTown", maxTouristsPerTown);
                config.setComment("tourists.maxTouristsPerTown", " Maximum tourists per town");
                config.set("tourists.touristExpiryMinutes", touristExpiryMinutes);
                config.setComment("tourists.touristExpiryMinutes", " Tourist expiry time in minutes (0 = never expire)");
                config.set("tourists.enableTouristExpiry", enableTouristExpiry);
                config.setComment("tourists.enableTouristExpiry", " Enable tourist expiry system");
                config.set("tourists.arrivalDwellTicks", touristArrivalDwellTicks);
                config.setComment("tourists.arrivalDwellTicks",
                        " Ticks a tourist must stand still on a platform before the arrival is paid (checked every 40 ticks)");
                config.set("tourists.arrivalStillThreshold", touristArrivalStillThreshold);
                config.setComment("tourists.arrivalStillThreshold",
                        " Largest movement in blocks between arrival checks that still counts as standing still");
                config.set("tourists.notifyOnTouristDeparture", notifyOnTouristDeparture);
                config.setComment("tourists.notifyOnTouristDeparture", " Notify origin town when tourist departs");
                config.set("tourists.enabled", touristSystemEnabled);
                config.setComment("tourists.enabled", "Master switch - completely disables tourist spawning globally");
                config.set("tourists.defaultDestinationMode", defaultDestinationMode.toConfigValue());
                config.setComment("tourists.defaultDestinationMode",
                        " Default destination mode for newly placed platforms: any, auto, or specific");
                config.set("tourists.autoMaxLearnedShare", touristAutoMaxLearnedShare);
                config.setComment("tourists.autoMaxLearnedShare",
                        " AUTO: max fraction of spawns using learned destinations once confidence is full (0.0–1.0)");
                config.set("tourists.autoScoreHalfLifeMinutes", touristAutoScoreHalfLifeMinutes);
                config.setComment("tourists.autoScoreHalfLifeMinutes",
                        " AUTO: half-life for learned route scores, in in-game minutes (decays on world time, not wall clock)");
                config.set("tourists.autoMaxPendingRouteEvents", touristAutoMaxPendingRouteEvents);
                config.setComment("tourists.autoMaxPendingRouteEvents",
                        " AUTO: learned-route results kept per town while its Town Centre chunk is unloaded; the oldest are dropped");
                config.set("tourists.autoPruneFloor", touristAutoPruneFloor);
                config.setComment("tourists.autoPruneFloor", " AUTO: learned scores below this are removed");
                config.set("tourists.autoMaxLearnedTowns", touristAutoMaxLearnedTowns);
                config.setComment("tourists.autoMaxLearnedTowns", " AUTO: maximum learned destination towns kept per platform");
                config.set("tourists.autoMinScoreForLearning", touristAutoMinScoreForLearning);
                config.setComment("tourists.autoMinScoreForLearning",
                        " AUTO: total learned score before learned destinations are preferred over exploration");
                config.set("tourists.autoExpiryPenalty", touristAutoExpiryPenalty);
                config.setComment("tourists.autoExpiryPenalty",
                        " AUTO: score penalty when a learned-destination tourist expires without arriving");
                config.set("tourists.autoFadeTripMultiplier", touristAutoFadeTripMultiplier);
                config.setComment("tourists.autoFadeTripMultiplier",
                        " AUTO: per-route score half-life is at least (average trip ticks × this multiplier), "
                                + "but never below autoScoreHalfLifeMinutes");
                config.set("tourists.autoRideOnBaseChance", touristAutoRideOnBaseChance);
                config.setComment("tourists.autoRideOnBaseChance",
                        " AUTO: base chance (0–1) an Any-Town tourist stays on at an intermediate platform stop");
                config.set("tourists.autoRideOnDistanceBonusScale", touristAutoRideOnDistanceBonusScale);
                config.setComment("tourists.autoRideOnDistanceBonusScale",
                        " AUTO: added stay chance per (blocks traveled ÷ autoRideOnDistanceReferenceBlocks)");
                config.set("tourists.autoRideOnDistanceReferenceBlocks", touristAutoRideOnDistanceReferenceBlocks);
                config.setComment("tourists.autoRideOnDistanceReferenceBlocks",
                        " AUTO: block distance that counts as 1.0 for ride-on distance bonus");
                config.set("tourists.autoRideOnSkipPenalty", touristAutoRideOnSkipPenalty);
                config.setComment("tourists.autoRideOnSkipPenalty",
                        " AUTO: stay chance reduction per town already skipped on this trip");
                config.set("tourists.autoRideOnMaxStayChance", touristAutoRideOnMaxStayChance);
                config.setComment("tourists.autoRideOnMaxStayChance", " AUTO: cap on stay probability at one stop");
                config.set("tourists.autoRideOnMaxSkips", touristAutoRideOnMaxSkips);
                config.setComment("tourists.autoRideOnMaxSkips",
                        " AUTO: after this many skipped stops, the tourist must alight at the next stop");
                config.set("tourists.autoPassReachWeight", touristAutoPassReachWeight);
                config.setComment("tourists.autoPassReachWeight",
                        " AUTO: learned score added when a town is passed without alighting (fraction of arrival)");
                config.set("tourists.autoDistanceBias", touristAutoDistanceBias);
                config.setComment("tourists.autoDistanceBias",
                        " AUTO: spawn weight boost for farther learned towns (0 = score only)");
                config.set("tourists.autoRandomness", touristAutoRandomness);
                config.setComment("tourists.autoRandomness",
                        " AUTO: random jitter on learned spawn weights (0–1, fraction of weight)");
                config.set("tourists.levelDistances", toList(touristLevelDistances));
                config.setComment("tourists.levelDistances",
                        " Blocks traveled to reach tourist ranks 2, 3, ... (rank 1 is below the first number). "
                                + "Default 500/1500/3000/6000 lines up with the linear fare "
                                + "(about 5/15/30/60 emeralds per tourist at metersPerEmerald=100).");
                config.set("economy.notorietyDistances", toList(notorietyDistances));
                config.setComment("economy.notorietyDistances",
                        " Cumulative visitor-blocks to reach town notoriety tiers 2, 3, ... "
                                + "(Wayside below the first number, then Halt, Station, Destination, Landmark). "
                                + "Default 2000/10000/40000/120000.");

                // Economy settings
                config.set("economy.metersPerEmerald", metersPerEmerald);
                config.setComment("economy.metersPerEmerald",
                        " Blocks traveled per emerald per tourist when payoutCurveExponent = 1.0 (linear). "
                                + "Default 100 → ~10 emeralds/tourist at 1 km; 300/500/1500 blocks pay 3/5/15.");
                config.set("economy.minPayoutDistance", minPayoutDistance);
                config.setComment("economy.minPayoutDistance",
                        " Minimum average travel distance (blocks) before an arrival batch earns any payment");
                config.set("economy.payoutCurveExponent", payoutCurveExponent);
                config.setComment("economy.payoutCurveExponent",
                        " Fare curve exponent. 1.0 = linear (distance ÷ metersPerEmerald). "
                                + "Other values use (distance ÷ payoutReferenceBlocks)^exponent × payoutEmeraldsPerTouristAtReference.");
                config.set("economy.payoutReferenceBlocks", payoutReferenceBlocks);
                config.setComment("economy.payoutReferenceBlocks",
                        " Reference distance (blocks) for non-linear curves (ignored when exponent = 1.0)");
                config.set("economy.payoutEmeraldsPerTouristAtReference", payoutEmeraldsPerTouristAtReference);
                config.setComment("economy.payoutEmeraldsPerTouristAtReference",
                        " Emeralds per tourist at payoutReferenceBlocks for non-linear curves (ignored when exponent = 1.0)");
                config.set("economy.currencyItem", currencyItem);
                config.setComment("economy.currencyItem", " Currency item for trading (format: modid:item)");

                // Milestone settings
                config.set("milestones.enabled", enableMilestones);
                config.setComment("milestones.enabled", " Enable distance milestone rewards");
                saveMilestoneRewards(config);

                // Contract settings
                config.set("contracts.auctionDurationMinutes", contractAuctionDurationMinutes);
                config.setComment("contracts.auctionDurationMinutes", " Auction duration in minutes");
                config.set("contracts.courierAcceptanceMinutes", contractCourierAcceptanceMinutes);
                config.setComment("contracts.courierAcceptanceMinutes", " Courier acceptance window in minutes");
                config.set("contracts.courierDeliveryMinutesPerMeter", contractCourierDeliveryMinutesPerMeter);
                config.setComment("contracts.courierDeliveryMinutesPerMeter", " Courier delivery time per meter (minutes)");
                config.set("contracts.courierPickupMargin", contractCourierPickupMargin);
                config.setComment("contracts.courierPickupMargin",
                        " Blocks beyond the seller town's boundary within which a courier may accept a job");
                config.set("contracts.snailMailDeliveryMinutesPerMeter", contractSnailMailDeliveryMinutesPerMeter);
                config.setComment("contracts.snailMailDeliveryMinutesPerMeter", " Snail mail delivery time per meter (minutes)");
                config.set("contracts.enabled", contractsEnabled);
                config.setComment("contracts.enabled", "Enable contract system (auction, bidding, delivery)");
                config.set("contracts.pageSize", contractPageSize);
                config.setComment("contracts.pageSize", " Contracts shown per page on the contract board. Default 20.");
                config.set("contracts.historyLimit", contractHistoryLimit);
                config.setComment("contracts.historyLimit",
                        " History rows shown before Show All. Default 50.");
                config.set("contracts.maxStoredHistory", contractMaxStoredHistory);
                config.setComment("contracts.maxStoredHistory",
                        " Delivered contracts kept in the world save; the oldest are pruned beyond this. Default 500.");
                config.set("contracts.visibleBids", contractVisibleBids);
                config.setComment("contracts.visibleBids",
                        " Bid rows drawn on the contract detail screen before the remainder is summarised. Default 2.");

                // Production settings
                config.set("production.enabled", productionEnabled);
                config.setComment("production.enabled", " Run the production recipes in productions.csv for every town");
                config.set("production.dailyTickInterval", dailyTickInterval);
                config.setComment("production.dailyTickInterval", " Ticks that count as one day. Sets how long the research AI waits for resources before settling for a cheaper upgrade, and the per-hour rates shown in the Resources tab");
                config.set("production.minStockPercent", minStockPercent);
                config.setComment("production.minStockPercent", " Stock level (percent of storage cap) a town tries to keep. Food at this level gives full base happiness, the min recipe condition tests against it, and contracts treat stock below it as a need");
                config.set("production.excessStockPercent", excessStockPercent);
                config.setComment("production.excessStockPercent", " Stock level (percent of storage cap) above which stock counts as excess. Used by the excess recipe condition and when contracts decide what a town can sell");

                // Trading settings
                config.set("trading.enabled", tradingEnabled);
                config.setComment("trading.enabled", " Enable trading system");
                config.set("trading.maxPaymentPerTrade", tradingMaxPaymentPerTrade);
                config.setComment("trading.maxPaymentPerTrade",
                        " Most currency items a town pays for a single manual trade. Overflow past the output slot goes to the player's inventory");
                config.set("trading.restockRate", (double) tradingRestockRate);
                config.setComment("trading.restockRate", " Restock rate multiplier");
                config.set("trading.defaultMaxStock", (double) tradingDefaultMaxStock);
                config.setComment("trading.defaultMaxStock", " Default max stock for items");

                // Display settings
                config.set("display.timezone", displayTimezone);
                config.setComment("display.timezone", " Timezone for time display (UTC, SYSTEM, or timezone ID like America/New_York)");

                // Player settings
                config.set("player.playerTracking", playerTracking);
                config.setComment("player.playerTracking", " Enable player tracking system");
                config.set("player.townBoundaryMessages", townBoundaryMessages);
                config.setComment("player.townBoundaryMessages", " Show town boundary entry/exit messages");

                config.set("research.wantsIntervalTicks", researchWantsIntervalTicks);
                config.setComment("research.wantsIntervalTicks",
                        " Ticks between recalculations of what each town wants for its next upgrade");
                config.set("research.enabled", researchEnabled);
                config.setComment("research.enabled", " Let towns research upgrades from upgrades.csv automatically (research is chosen by the town AI, not by players)");

                config.set("debug.productionEventLog", productionEventLog);
                config.setComment("debug.productionEventLog",
                        " Write a CSV of production, research, and contract stage changes");
                config.set("debug.productionEventLogDir", productionEventLogDir);
                config.setComment("debug.productionEventLogDir",
                        " Directory for the event CSV. Empty uses <run dir>/businesscraft-debug");
                config.set("debug.overlayRefreshTicks", debugOverlayRefreshTicks);
                config.setComment("debug.overlayRefreshTicks",
                        " Client ticks between data requests while the F4 town debug overlay is open. Default 20.");
                config.set("debug.overlayScrollStep", debugOverlayScrollStep);
                config.setComment("debug.overlayScrollStep",
                        " Pixels the F4 town debug overlay moves per mouse wheel notch. Default 15.");

                config.set("jade.platformInterface", jadePlatformInterfaceTooltip);
                config.setComment("jade.platformInterface",
                        " Show Platform Interface block tooltips when Jade is installed");
                config.set("jade.townInterface", jadeTownInterfaceTooltip);
                config.setComment("jade.townInterface", " Show Town Centre block tooltips when Jade is installed");
                config.set("jade.tourist", jadeTouristTooltip);
                config.setComment("jade.tourist", " Show tourist entity tooltips when Jade is installed");
                config.set("jade.maxLearnedRoutesInTooltip", jadeMaxLearnedRoutesInTooltip);
                config.setComment("jade.maxLearnedRoutesInTooltip",
                        " Top learned towns listed on Platform Interface tooltips in AUTO mode");

                // Network security & validation limits
                config.set("network.maxInteractionReach", maxInteractionReach);
                config.setComment("network.maxInteractionReach",
                        " Maximum interaction reach in blocks for C2S town/platform/block-entity packets");
                config.set("network.adminPermissionLevel", adminPermissionLevel);
                config.setComment("network.adminPermissionLevel",
                        " Minimum permission level (0-4) required for admin/debug packets");
                config.set("network.maxTownNameLength", maxTownNameLength);
                config.setComment("network.maxTownNameLength",
                        " Maximum character length of a town name");
                config.set("network.slotSyncIntervalTicks", slotSyncIntervalTicks);
                config.setComment("network.slotSyncIntervalTicks",
                        " Least ticks between client updates while items drain through a Town Centre's input slot");
                config.set("network.maxPlatformNameLength", maxPlatformNameLength);
                config.setComment("network.maxPlatformNameLength",
                        " Maximum character length of a platform name");
                config.set("network.maxPacketStringLength", maxPacketStringLength);
                config.setComment("network.maxPacketStringLength",
                        " Maximum character length for general C2S packet strings");
                config.set("network.maxContractPageSize", maxContractPageSize);
                config.setComment("network.maxContractPageSize",
                        " Maximum page size a client may request from the contract board");
                config.set("network.maxContractPageIndex", maxContractPageIndex);
                config.setComment("network.maxContractPageIndex",
                        " Maximum page index a client may request from the contract board");
                config.set("network.maxStorageSlotIndex", maxStorageSlotIndex);
                config.setComment("network.maxStorageSlotIndex",
                        " Maximum slot index accepted in C2S storage and trade packets");
                config.set("network.maxItemTransferCount", maxItemTransferCount);
                config.setComment("network.maxItemTransferCount",
                        " Maximum item stack count accepted in a single C2S storage/trade packet");
                config.set("network.maxBidAmount", (double) maxBidAmount);
                config.setComment("network.maxBidAmount",
                        " Maximum bid amount accepted in C2S contract bid packets");

                // Externalized limits and tunables
                config.set("platforms.maxPerTown", maxPlatformsPerTown);
                config.setComment("platforms.maxPerTown",
                        " Most platforms one town may have. Default 10.");
                config.set("platforms.minSeparation", platformMinSeparation);
                config.setComment("platforms.minSeparation",
                        " Closest two Platform Interfaces of one town may be, in blocks (3D). Default 5.");
                config.set("platforms.inactiveNoticeRadius", platformNoticeRadius);
                config.setComment("platforms.inactiveNoticeRadius",
                        " Players within this many blocks are told when a Platform Interface goes inactive. Default 32.0.");
                config.set("platforms.linkRefreshTicks", platformLinkRefreshTicks);
                config.setComment("platforms.linkRefreshTicks",
                        " Ticks between Platform Interface re-checks of its town link. Default 40.");
                config.set("general.maxVisitHistory", maxVisitHistory);
                config.setComment("general.maxVisitHistory",
                        " Visit history entries each town keeps. Default 50.");
                config.set("general.overviewRefreshTicks", overviewRefreshTicks);
                config.setComment("general.overviewRefreshTicks",
                        " Ticks between server refreshes of an open town overview menu. Default 20.");
                config.set("network.maxInitialResourceAmount", maxInitialResourceAmount);
                config.setComment("network.maxInitialResourceAmount",
                        " Largest amount of one item accepted as a new town's initial resources. Default 3456.");
                config.set("network.maxInitialResourceTypes", maxInitialResourceTypes);
                config.setComment("network.maxInitialResourceTypes",
                        " Most different item types accepted as a new town's initial resources. Default 100.");
                config.set("network.townInterfaceSyncRadius", townInterfaceSyncRadius);
                config.setComment("network.townInterfaceSyncRadius",
                        " Players within this many blocks of a Town Centre receive its menu data pushes. Default 64.0.");
                config.set("payment.maxRewards", paymentBoardMaxRewards);
                config.setComment("payment.maxRewards",
                        " Rewards a town payment board keeps; the oldest are dropped beyond this. Default 100.");
                config.set("payment.rewardExpiryDays", paymentRewardExpiryDays);
                config.setComment("payment.rewardExpiryDays",
                        " Real days an unclaimed reward waits before it expires. Default 7.");
                config.set("payment.expiredPurgeDays", paymentExpiredPurgeDays);
                config.setComment("payment.expiredPurgeDays",
                        " Real days an expired reward is kept before it is deleted. Default 30.");
                config.set("contracts.checkIntervalTicks", contractCheckIntervalTicks);
                config.setComment("contracts.checkIntervalTicks",
                        " Ticks between a town scanning for contracts to create or bid on. Default 100.");
                config.set("contracts.maxActivePerTown", contractMaxActivePerTown);
                config.setComment("contracts.maxActivePerTown",
                        " Most contracts one town may have active at once. Default 3.");
                config.set("contracts.maxBidMultiplier", contractMaxBidMultiplier);
                config.setComment("contracts.maxBidMultiplier",
                        " A town's total bid budget is at most this times the base price. Default 3.0.");
                config.set("contracts.wantedBidMultiplier", contractWantedBidMultiplier);
                config.setComment("contracts.wantedBidMultiplier",
                        " Same as maxBidMultiplier, but for items the town has marked as wanted. Default 5.0.");
                config.set("contracts.maxSellQuantity", contractMaxSellQuantity);
                config.setComment("contracts.maxSellQuantity",
                        " Most units a town offers in one automatic sell contract. Default 10000.");
                config.set("contracts.minBidIncrement", contractMinBidIncrement);
                config.setComment("contracts.minBidIncrement",
                        " A new bid must beat the highest by at least this many emeralds. Default 1.0.");
                config.set("contracts.minBidIncrementShare", contractMinBidIncrementShare);
                config.setComment("contracts.minBidIncrementShare",
                        " A new bid must beat the highest by at least this share of it (0-1). Default 0.1.");
                config.set("contracts.minSellPrice", contractMinSellPrice);
                config.setComment("contracts.minSellPrice",
                        " Lowest unit price a town sets on an automatic sell contract. Default 0.1.");
                config.set("contracts.maxQuantity", contractMaxQuantity);
                config.setComment("contracts.maxQuantity",
                        " Largest quantity any sell contract may hold. Default 10000000.");
                config.set("contracts.minUnitPrice", contractMinUnitPrice);
                config.setComment("contracts.minUnitPrice",
                        " Lowest unit price any sell contract may hold. Default 0.01.");
                config.set("contracts.maxUnitPrice", contractMaxUnitPrice);
                config.setComment("contracts.maxUnitPrice",
                        " Highest unit price any sell contract may hold. Default 1000000.0.");
                config.set("contracts.courierBlocksPerEmerald", contractCourierBlocksPerEmerald);
                config.setComment("contracts.courierBlocksPerEmerald",
                        " Blocks between two towns that cost one emerald of courier fee. Default 10.0.");
                config.set("economy.marketMinPrice", marketMinPrice);
                config.setComment("economy.marketMinPrice",
                        " Lowest global market price an item can fall to. Default 0.0001.");
                config.set("economy.marketFailedAuctionDropRate", marketFailedAuctionDropRate);
                config.setComment("economy.marketFailedAuctionDropRate",
                        " Fraction the market price drops when an auction ends without bids (0-1). Default 0.05.");
                config.set("economy.marketPriceLearningRate", marketPriceLearningRate);
                config.setComment("economy.marketPriceLearningRate",
                        " Weight of a trade's price when the market price moves toward it (0-1). Default 0.1.");
                config.set("economy.estimatedPricePerEffort", estimatedPricePerEffort);
                config.setComment("economy.estimatedPricePerEffort",
                        " Estimated market price per unit of production effort. Default 20.0.");
                config.set("research.minSpeedModifier", researchMinSpeedModifier);
                config.setComment("research.minSpeedModifier",
                        " Slowest research speed multiplier a town can be pushed down to. Default 0.1.");
                config.set("research.aiCheckIntervalTicks", researchAiCheckIntervalTicks);
                config.setComment("research.aiCheckIntervalTicks",
                        " Ticks between an idle town picking its next research. Default 200.");
                config.set("production.baseHappinessAtMinStock", baseHappinessAtMinStock);
                config.setComment("production.baseHappinessAtMinStock",
                        " Base happiness a town gets from food once stock reaches minStockPercent. Default 50.0.");
                config.set("tourists.maxTravelDistanceMultiplier", touristMaxTravelDistanceMultiplier);
                config.setComment("tourists.maxTravelDistanceMultiplier",
                        " Paid distance is capped at this times the straight-line distance. Default 2.0.");
                config.set("tourists.visitBufferTimeoutMillis", visitBufferTimeoutMillis);
                config.setComment("tourists.visitBufferTimeoutMillis",
                        " Milliseconds without a new arrival before a batch of visits is flushed. Default 1000.");
                config.set("tourists.spawnAttempts", touristSpawnAttempts);
                config.setComment("tourists.spawnAttempts",
                        " Tries made to find a free standing spot for a new tourist. Default 3.");
                config.set("tourists.movementThreshold", touristMovementThreshold);
                config.setComment("tourists.movementThreshold",
                        " Blocks a tourist must move from its spawn to count as having moved. Default 2.0.");
                config.set("tourists.positionUpdateTicks", touristPositionUpdateTicks);
                config.setComment("tourists.positionUpdateTicks",
                        " Ticks between tourist speed and movement samples. Default 40.");
                config.set("tourists.stationaryThreshold", touristStationaryThreshold);
                config.setComment("tourists.stationaryThreshold",
                        " Blocks per sample below which a tourist counts as stationary. Default 0.5.");
                config.set("tourists.speedThreshold", touristSpeedThreshold);
                config.setComment("tourists.speedThreshold",
                        " Blocks per second above which a tourist reacts to its speed. Default 0.5.");
                config.set("tourists.speedReactionCooldownTicks", touristSpeedReactionCooldownTicks);
                config.setComment("tourists.speedReactionCooldownTicks",
                        " Ticks between a tourist's speed reactions. Default 100.");
                config.set("player.notificationRange", notificationRange);
                config.setComment("player.notificationRange",
                        " Players within this many blocks receive town and platform notifications. Default 64.");
                config.set("player.boundaryMessageCooldownMillis", boundaryMessageCooldownMillis);
                config.setComment("player.boundaryMessageCooldownMillis",
                        " Milliseconds between town boundary messages to one player. Default 2000.");
                config.set("player.trackingIntervalTicks", boundaryTrackingIntervalTicks);
                config.setComment("player.trackingIntervalTicks",
                        " Ticks between boundary checks for each player. Default 10.");
                config.set("player.minMoveDistance", boundaryMinMoveDistance);
                config.setComment("player.minMoveDistance",
                        " Blocks a player must move before the boundary is re-checked. Default 4.0.");
                config.set("visualization.durationTicks", visualizationDurationTicks);
                config.setComment("visualization.durationTicks",
                        " Ticks a platform path or town boundary outline stays on screen. Default 600.");
                config.set("visualization.maxActive", visualizationMaxActive);
                config.setComment("visualization.maxActive",
                        " Most outlines of one kind shown at once; the oldest are dropped beyond this. Default 50.");
                config.set("visualization.platformRenderDistance", platformRenderDistance);
                config.setComment("visualization.platformRenderDistance",
                        " Platform paths are drawn within this many blocks. Default 128.");
                config.set("visualization.boundaryRenderDistance", boundaryRenderDistance);
                config.setComment("visualization.boundaryRenderDistance",
                        " Town boundary outlines are drawn within this many blocks. Default 256.");
                config.set("visualization.boundarySyncIntervalMillis", boundarySyncIntervalMillis);
                config.setComment("visualization.boundarySyncIntervalMillis",
                        " Milliseconds between client requests for fresh boundary radii. Default 2000.");
                config.set("visualization.townSearchRadius", clientTownSearchRadius);
                config.setComment("visualization.townSearchRadius",
                        " Blocks around the player the client searches for a Town Centre block. Default 128.");

                config.save();
            }

            LOGGER.info("Saved BusinessCraft configuration to {}", configFile);

        } catch (Exception e) {
            LOGGER.error("Failed to save config: {}", e.getMessage(), e);
        }
    }

    private static void saveMilestoneRewards(CommentedFileConfig config) {
        List<CommentedConfig> rewardsList = new ArrayList<>();

        for (Map.Entry<Integer, List<String>> entry : milestoneRewards.entrySet()) {
            CommentedConfig reward = config.createSubConfig();
            reward.set("distance", entry.getKey());
            reward.set("items", entry.getValue());
            rewardsList.add(reward);
        }

        config.set("milestones.rewards", rewardsList);
        config.setComment("milestones.rewards", " Milestone rewards - distance in meters, items as \"modid:item:count\"");
    }

    /** Rising positive ints. A missing, empty, or unsorted list keeps {@code fallback}. */
    private static int[] readRisingInts(CommentedFileConfig config, String key, int[] fallback) {
        if (!config.contains(key)) {
            return fallback.clone();
        }
        Object raw = config.get(key);
        if (!(raw instanceof List<?> list) || list.isEmpty()) {
            return fallback.clone();
        }
        int[] parsed = new int[list.size()];
        int previous = 0;
        for (int i = 0; i < list.size(); i++) {
            Object value = list.get(i);
            int number;
            if (value instanceof Number numeric) {
                number = numeric.intValue();
            } else {
                try {
                    number = Integer.parseInt(String.valueOf(value));
                } catch (NumberFormatException e) {
                    return fallback.clone();
                }
            }
            if (number <= previous) {
                return fallback.clone();
            }
            parsed[i] = number;
            previous = number;
        }
        return parsed;
    }

    private static List<Integer> toList(int[] values) {
        List<Integer> list = new ArrayList<>();
        if (values != null) {
            for (int value : values) {
                list.add(value);
            }
        }
        return list;
    }

    private static DestinationMode readDestinationMode(CommentedFileConfig config, String key,
            DestinationMode fallback) {
        if (!config.contains(key)) {
            return fallback;
        }
        return DestinationMode.fromConfig(config.getOrElse(key, fallback.toConfigValue()), fallback);
    }

    private static double readShare(CommentedFileConfig config, String key, double fallback) {
        double value = readDouble(config, key, fallback);
        if (value < 0 || value > 1) {
            LOGGER.warn("Config {}={} out of range [0,1], using {}", key, value, fallback);
            return fallback;
        }
        return value;
    }

    private static double readPositiveDouble(CommentedFileConfig config, String key, double fallback) {
        double value = readDouble(config, key, fallback);
        if (value <= 0) {
            LOGGER.warn("Config {}={} must be positive, using {}", key, value, fallback);
            return fallback;
        }
        return value;
    }

    private static double readNonNegativeDouble(CommentedFileConfig config, String key, double fallback) {
        double value = readDouble(config, key, fallback);
        if (value < 0) {
            LOGGER.warn("Config {}={} must be non-negative, using {}", key, value, fallback);
            return fallback;
        }
        return value;
    }

    private static int readPositiveInt(CommentedFileConfig config, String key, int fallback) {
        if (!config.contains(key)) {
            return fallback;
        }
        int value = config.getIntOrElse(key, fallback);
        if (value <= 0) {
            LOGGER.warn("Config {}={} must be positive, using {}", key, value, fallback);
            return fallback;
        }
        return value;
    }

    private static double readDouble(CommentedFileConfig config, String key, double fallback) {
        if (!config.contains(key)) {
            return fallback;
        }
        Object raw = config.get(key);
        if (raw instanceof Number numeric) {
            return numeric.doubleValue();
        }
        try {
            return Double.parseDouble(String.valueOf(raw));
        } catch (NumberFormatException e) {
            LOGGER.warn("Config {} invalid, using {}", key, fallback);
            return fallback;
        }
    }
}
