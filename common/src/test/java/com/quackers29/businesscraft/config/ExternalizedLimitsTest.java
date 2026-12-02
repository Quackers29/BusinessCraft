package com.quackers29.businesscraft.config;

import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.api.PlatformHelper;
import com.quackers29.businesscraft.client.render.world.VisualizationManager;
import com.quackers29.businesscraft.contract.ContractBoard;
import com.quackers29.businesscraft.contract.SellContract;
import com.quackers29.businesscraft.economy.GlobalMarket;
import com.quackers29.businesscraft.platform.PlatformPlacement;
import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.data.PlatformManager;
import com.quackers29.businesscraft.town.data.PlatformManagerTestFixtures;
import com.quackers29.businesscraft.town.data.RewardSource;
import com.quackers29.businesscraft.town.data.TownPaymentBoard;
import com.quackers29.businesscraft.town.data.VisitBuffer;
import com.quackers29.businesscraft.town.data.VisitorProcessingHelper;
import com.quackers29.businesscraft.town.service.TownValidationService;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Limits that used to be literals in the code: each default equals the old literal, the key survives
 * a load/save round trip, and the former literal sites follow the configured value.
 */
class ExternalizedLimitsTest {

    private record Limit(String key, String field, Number oldLiteral, Number custom) {
    }

    private static final List<Limit> LIMITS = List.of(
            new Limit("platforms.maxPerTown", "maxPlatformsPerTown", 10, 4),
            new Limit("platforms.minSeparation", "platformMinSeparation", 5, 9),
            new Limit("platforms.inactiveNoticeRadius", "platformNoticeRadius", 32.0, 12.5),
            new Limit("platforms.linkRefreshTicks", "platformLinkRefreshTicks", 40, 41),
            new Limit("general.maxVisitHistory", "maxVisitHistory", 50, 3),
            new Limit("general.overviewRefreshTicks", "overviewRefreshTicks", 20, 7),
            new Limit("network.maxTownNameLength", "maxTownNameLength", 30, 12),
            new Limit("network.maxInitialResourceAmount", "maxInitialResourceAmount", 3456, 100),
            new Limit("network.maxInitialResourceTypes", "maxInitialResourceTypes", 100, 2),
            new Limit("network.townInterfaceSyncRadius", "townInterfaceSyncRadius", 64.0, 20.0),
            new Limit("payment.maxRewards", "paymentBoardMaxRewards", 100, 6),
            new Limit("payment.rewardExpiryDays", "paymentRewardExpiryDays", 7, 2),
            new Limit("payment.expiredPurgeDays", "paymentExpiredPurgeDays", 30, 4),
            new Limit("contracts.checkIntervalTicks", "contractCheckIntervalTicks", 100, 33),
            new Limit("contracts.maxActivePerTown", "contractMaxActivePerTown", 3, 8),
            new Limit("contracts.maxBidMultiplier", "contractMaxBidMultiplier", 3.0, 2.5),
            new Limit("contracts.wantedBidMultiplier", "contractWantedBidMultiplier", 5.0, 6.5),
            new Limit("contracts.minBidIncrement", "contractMinBidIncrement", 1.0, 2.0),
            new Limit("contracts.minBidIncrementShare", "contractMinBidIncrementShare", 0.1, 0.25),
            new Limit("contracts.maxSellQuantity", "contractMaxSellQuantity", 10000, 500),
            new Limit("contracts.minSellPrice", "contractMinSellPrice", 0.1, 0.5),
            new Limit("contracts.maxQuantity", "contractMaxQuantity", 10_000_000, 1000),
            new Limit("contracts.minUnitPrice", "contractMinUnitPrice", 0.01, 0.25),
            new Limit("contracts.maxUnitPrice", "contractMaxUnitPrice", 1_000_000.0, 50.0),
            new Limit("contracts.courierBlocksPerEmerald", "contractCourierBlocksPerEmerald", 10.0, 25.0),
            new Limit("economy.marketMinPrice", "marketMinPrice", 0.0001, 0.5),
            new Limit("economy.marketFailedAuctionDropRate", "marketFailedAuctionDropRate", 0.05, 0.5),
            new Limit("economy.marketPriceLearningRate", "marketPriceLearningRate", 0.1, 0.5),
            new Limit("economy.estimatedPricePerEffort", "estimatedPricePerEffort", 20.0, 4.0),
            new Limit("research.minSpeedModifier", "researchMinSpeedModifier", 0.1, 0.3),
            new Limit("research.aiCheckIntervalTicks", "researchAiCheckIntervalTicks", 200, 60),
            new Limit("production.baseHappinessAtMinStock", "baseHappinessAtMinStock", 50.0, 35.0),
            new Limit("tourists.maxTravelDistanceMultiplier", "touristMaxTravelDistanceMultiplier", 2.0, 3.5),
            new Limit("tourists.visitBufferTimeoutMillis", "visitBufferTimeoutMillis", 1000, 250),
            new Limit("tourists.spawnAttempts", "touristSpawnAttempts", 3, 11),
            new Limit("tourists.movementThreshold", "touristMovementThreshold", 2.0, 4.0),
            new Limit("tourists.positionUpdateTicks", "touristPositionUpdateTicks", 40, 15),
            new Limit("tourists.stationaryThreshold", "touristStationaryThreshold", 0.5, 0.75),
            new Limit("tourists.speedThreshold", "touristSpeedThreshold", 0.5, 1.25),
            new Limit("tourists.speedReactionCooldownTicks", "touristSpeedReactionCooldownTicks", 100, 45),
            new Limit("player.notificationRange", "notificationRange", 64, 24),
            new Limit("player.boundaryMessageCooldownMillis", "boundaryMessageCooldownMillis", 2000, 750),
            new Limit("player.trackingIntervalTicks", "boundaryTrackingIntervalTicks", 10, 5),
            new Limit("player.minMoveDistance", "boundaryMinMoveDistance", 4.0, 1.5),
            new Limit("visualization.durationTicks", "visualizationDurationTicks", 600, 90),
            new Limit("visualization.maxActive", "visualizationMaxActive", 50, 2),
            new Limit("visualization.platformRenderDistance", "platformRenderDistance", 128, 48),
            new Limit("visualization.boundaryRenderDistance", "boundaryRenderDistance", 256, 96),
            new Limit("visualization.boundarySyncIntervalMillis", "boundarySyncIntervalMillis", 2000, 500),
            new Limit("visualization.townSearchRadius", "clientTownSearchRadius", 128, 64));

    @TempDir
    Path configDir;

    private PlatformHelper savedPlatform;
    private final Map<Field, Object> saved = new LinkedHashMap<>();

    @BeforeAll
    static void bootstrap() {
        McBootstrap.init();
    }

    @BeforeEach
    void setUp() throws Exception {
        savedPlatform = PlatformAccess.platform;
        PlatformAccess.platform = new TestPlatformHelper(configDir);
        for (Limit limit : LIMITS) {
            Field field = field(limit);
            saved.put(field, field.get(null));
        }
    }

    @AfterEach
    void tearDown() throws Exception {
        PlatformAccess.platform = savedPlatform;
        for (Map.Entry<Field, Object> entry : saved.entrySet()) {
            entry.getKey().set(null, entry.getValue());
        }
        VisualizationManager.getInstance().clearAll();
    }

    @Test
    void generatedDefaultConfigContainsEveryKeyWithTheOldLiteral() throws Exception {
        setAll(true);
        ConfigLoader.loadConfig(); // no file yet: the bundled one is copied

        String toml = Files.readString(configDir.resolve("businesscraft.toml"));
        for (Limit limit : LIMITS) {
            String name = limit.key().substring(limit.key().indexOf('.') + 1);
            assertTrue(toml.contains(name + " = "), "bundled config lacks " + limit.key());
            assertValue(limit, limit.oldLiteral());
        }
    }

    @Test
    void missingKeysFallBackToTheOldLiteral() throws Exception {
        Files.writeString(configDir.resolve("businesscraft.toml"), "[general]\n");
        setAll(true);

        ConfigLoader.loadConfig();

        for (Limit limit : LIMITS) {
            assertValue(limit, limit.oldLiteral());
        }
    }

    @Test
    void customValuesSurviveSaveAndLoad() throws Exception {
        Files.writeString(configDir.resolve("businesscraft.toml"), "[general]\n");
        setAll(true);
        ConfigLoader.saveConfig();
        setAll(false);

        ConfigLoader.loadConfig();

        for (Limit limit : LIMITS) {
            assertValue(limit, limit.custom());
        }
    }

    @Test
    void platformCapAndSeparationFollowConfig() {
        ConfigLoader.maxPlatformsPerTown = 2;
        ConfigLoader.platformMinSeparation = 9;
        PlatformManager manager = new PlatformManager();

        assertNotNull(manager.addInterfacePlatform(new BlockPos(0, 0, 0)));
        assertNull(manager.addInterfacePlatform(new BlockPos(8, 0, 0)), "closer than the separation");
        assertTrue(PlatformManagerTestFixtures.addSyntheticPlatform(manager));
        assertFalse(manager.canAddMorePlatforms());
        assertEquals(2, manager.getMaxPlatforms());
    }

    @Test
    void placementMessagesTakeTheConfiguredNumbers() throws IOException {
        ConfigLoader.maxPlatformsPerTown = 4;
        ConfigLoader.platformMinSeparation = 9;

        assertArrayEquals(new Object[] {4}, args(PlatformPlacement.Reject.AT_CAP));
        assertArrayEquals(new Object[] {9}, args(PlatformPlacement.Reject.TOO_CLOSE));
        try (InputStream in = getClass().getResourceAsStream("/assets/businesscraft/lang/en_us.json")) {
            String lang = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            assertTrue(lang.contains("This town already has %s platforms"));
            assertTrue(lang.contains("at least %s blocks apart"));
        }
    }

    @Test
    void townNameLengthHasOneSource() {
        ConfigLoader.maxTownNameLength = 12;
        TownValidationService validator = new TownValidationService();

        assertTrue(validator.validateTownName("a".repeat(12)).isSuccess());
        assertFalse(validator.validateTownName("a".repeat(13)).isSuccess());

        ConfigLoader.maxTownNameLength = 40;
        assertTrue(validator.validateTownName("a".repeat(40)).isSuccess());
    }

    @Test
    void visitHistoryIsTrimmedToTheConfiguredSize() {
        ConfigLoader.maxVisitHistory = 3;
        Town town = new Town(UUID.randomUUID(), BlockPos.ZERO, "History");

        for (int i = 0; i < 6; i++) {
            town.recordVisit(UUID.randomUUID(), 1, BlockPos.ZERO);
        }

        assertEquals(3, town.getVisitHistory().size());
    }

    @Test
    void sellContractClampsFollowConfig() {
        ConfigLoader.contractMaxQuantity = 1000;
        ConfigLoader.contractMinUnitPrice = 0.25;
        ConfigLoader.contractMaxUnitPrice = 50.0;

        SellContract high = new SellContract(UUID.randomUUID(), "A", 1000L, "food", 5000L, 900f);
        SellContract low = new SellContract(UUID.randomUUID(), "A", 1000L, "food", 5L, 0.001f);

        assertEquals(1000L, high.getQuantity());
        assertEquals(50f, high.getPricePerUnit());
        assertEquals(0.25f, low.getPricePerUnit());
    }

    @Test
    void courierCostFollowsConfig() {
        Town from = new Town(UUID.randomUUID(), new BlockPos(0, 64, 0), "From");
        Town to = new Town(UUID.randomUUID(), new BlockPos(100, 64, 0), "To");

        ConfigLoader.contractCourierBlocksPerEmerald = 10.0;
        assertEquals(10, ContractBoard.calculateCourierCost(from, to));
        ConfigLoader.contractCourierBlocksPerEmerald = 25.0;
        assertEquals(4, ContractBoard.calculateCourierCost(from, to));
    }

    @Test
    void marketPriceRulesFollowConfig() {
        ConfigLoader.marketMinPrice = 0.5;
        ConfigLoader.marketFailedAuctionDropRate = 0.5;
        ConfigLoader.marketPriceLearningRate = 0.5;
        GlobalMarket market = GlobalMarket.get();
        market.unload();
        try {
            market.setPrice("food", 4f);
            market.recordTrade("food", 1f, 8f);
            assertEquals(6f, market.getPrice("food"), 1e-6f);
            market.recordFailedAuction("food");
            assertEquals(3f, market.getPrice("food"), 1e-6f);
            market.setPrice("food", 0.01f);
            assertEquals(0.5f, market.getPrice("food"), 1e-6f);
        } finally {
            market.unload();
        }
    }

    @Test
    void paidTravelDistanceCapFollowsConfig() {
        ConfigLoader.touristMaxTravelDistanceMultiplier = 3.5;

        assertEquals(350.0, VisitorProcessingHelper.clampTraveledDistance(1000.0, 100.0), 1e-9);
    }

    @Test
    void paymentBoardCapAndExpiryFollowConfig() {
        ConfigLoader.paymentBoardMaxRewards = 6;
        ConfigLoader.paymentRewardExpiryDays = 2;
        TownPaymentBoard board = new TownPaymentBoard();
        long before = System.currentTimeMillis();

        for (int i = 0; i < 9; i++) {
            board.addReward(RewardSource.TOURIST_PAYMENT, List.of(new ItemStack(Items.EMERALD)), "ALL");
        }

        assertEquals(6, board.getAllRewards().size());
        long lifetime = board.getAllRewards().get(0).getExpirationTime() - before;
        assertEquals(2 * 24 * 60 * 60 * 1000L, lifetime, 60_000L);
    }

    @Test
    void visitBufferWaitsForTheConfiguredQuietTime() {
        VisitBuffer buffer = new VisitBuffer();
        buffer.addVisitor(UUID.randomUUID(), BlockPos.ZERO);

        ConfigLoader.visitBufferTimeoutMillis = Integer.MAX_VALUE;
        assertFalse(buffer.shouldProcess());
        ConfigLoader.visitBufferTimeoutMillis = -1;
        assertTrue(buffer.shouldProcess());
    }

    @Test
    void visualizationLimitsFollowConfig() {
        ConfigLoader.visualizationMaxActive = 2;
        ConfigLoader.visualizationDurationTicks = 90;
        VisualizationManager manager = VisualizationManager.getInstance();
        manager.clearAll();

        for (int i = 0; i < 4; i++) {
            manager.showVisualization(VisualizationManager.TYPE_PLATFORM, new BlockPos(i, 0, 0), null);
        }

        assertEquals(2, manager.getActiveCount(VisualizationManager.TYPE_PLATFORM));
        assertEquals(90, manager.getTypeConfig(VisualizationManager.TYPE_PLATFORM).getDefaultDuration());
    }

    private static Object[] args(PlatformPlacement.Reject reject) {
        return ((TranslatableContents) PlatformPlacement.message(reject.translationKey()).getContents()).getArgs();
    }

    private static Field field(Limit limit) throws NoSuchFieldException {
        return ConfigLoader.class.getField(limit.field());
    }

    private static void setAll(boolean custom) throws Exception {
        for (Limit limit : LIMITS) {
            // custom == true writes the test value; false scrambles back to the old literal
            Number value = custom ? limit.custom() : limit.oldLiteral();
            Field field = field(limit);
            if (field.getType() == int.class) {
                field.setInt(null, value.intValue());
            } else {
                field.setDouble(null, value.doubleValue());
            }
        }
    }

    private static void assertValue(Limit limit, Number expected) throws Exception {
        assertEquals(expected.doubleValue(), ((Number) field(limit).get(null)).doubleValue(), 1e-9, limit.key());
    }

    private record TestPlatformHelper(Path configDir) implements PlatformHelper {
        @Override public Path getConfigDirectory() { return configDir; }
        @Override public String getModId() { return "businesscraft"; }
        @Override public boolean isClientSide() { return false; }
        @Override public boolean isServerSide() { return true; }
        @Override public String getPlatformName() { return "test"; }
    }
}
