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
import com.quackers29.businesscraft.network.ServerPacketGuards;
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
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Limits that used to be literals in the code: each default equals the old literal, the key survives
 * a load/save round trip, and the former literal sites follow the configured value.
 */
class ExternalizedLimitsTest {

    private record Limit(String key, Supplier<ConfigDomain> domain, String field, Number oldLiteral, Number custom) {
    }

    private static final List<Limit> LIMITS = List.of(
            new Limit("platforms.maxPerTown", PlatformConfig::get, "maxPerTown", 10, 4),
            new Limit("platforms.minSeparation", PlatformConfig::get, "minSeparation", 5, 9),
            new Limit("payment.maxRewards", EconomyConfig::get, "paymentBoardMaxRewards", 100, 6),
            new Limit("payment.rewardExpiryDays", EconomyConfig::get, "paymentRewardExpiryDays", 7, 2),
            new Limit("payment.expiredPurgeDays", EconomyConfig::get, "paymentExpiredPurgeDays", 30, 4),
            new Limit("contracts.maxActivePerTown", ContractConfig::get, "maxActivePerTown", 3, 8),
            new Limit("contracts.maxBidMultiplier", ContractConfig::get, "maxBidMultiplier", 3.0, 2.5),
            new Limit("contracts.wantedBidMultiplier", ContractConfig::get, "wantedBidMultiplier", 5.0, 6.5),
            new Limit("contracts.maxSellQuantity", ContractConfig::get, "maxSellQuantity", 10000, 500),
            new Limit("contracts.minSellPrice", ContractConfig::get, "minSellPrice", 0.1, 0.5),
            new Limit("contracts.courierBlocksPerEmerald", ContractConfig::get, "courierBlocksPerEmerald", 10.0, 25.0),
            new Limit("economy.marketFailedAuctionDropRate", EconomyConfig::get, "marketFailedAuctionDropRate", 0.05, 0.5),
            new Limit("economy.marketPriceLearningRate", EconomyConfig::get, "marketPriceLearningRate", 0.1, 0.5),
            new Limit("research.minSpeedModifier", ResearchConfig::get, "minSpeedModifier", 0.1, 0.3),
            new Limit("production.speedMultiplier", ProductionConfig::get, "speedMultiplier", 1.0, 0.25),
            new Limit("production.starvationPopulationLoss", ProductionConfig::get, "starvationPopulationLoss", 1, 3),
            new Limit("research.speedMultiplier", ResearchConfig::get, "speedMultiplier", 1.0, 4.0),
            new Limit("production.foodHappiness", ProductionConfig::get, "foodHappiness", 50.0, 35.0),
            new Limit("economy.reserveBuyHours", EconomyConfig::get, "reserveBuyHours", 48.0, 24.0),
            new Limit("economy.reserveFloorLow", EconomyConfig::get, "reserveFloorLow", 100, 40),
            new Limit("contracts.relistMaxFailures", ContractConfig::get, "relistMaxFailures", 3, 5),
            new Limit("contracts.relistPauseMinutes", ContractConfig::get, "relistPauseMinutes", 20.0, 45.0),
            new Limit("tourists.maxTravelDistanceMultiplier", TouristConfig::get, "maxTravelDistanceMultiplier", 2.0, 3.5),
            new Limit("player.notificationRange", GeneralConfig::get, "notificationRange", 64, 24),
            new Limit("visualization.durationTicks", VisualizationConfig::get, "durationTicks", 600, 90),
            new Limit("visualization.platformRenderDistance", VisualizationConfig::get, "platformRenderDistance", 128, 48),
            new Limit("visualization.boundaryRenderDistance", VisualizationConfig::get, "boundaryRenderDistance", 256, 96));

    @TempDir
    Path configDir;

    private PlatformHelper savedPlatform;

    @BeforeAll
    static void bootstrap() {
        McBootstrap.init();
    }

    @BeforeEach
    void setUp() {
        savedPlatform = PlatformAccess.platform;
        PlatformAccess.platform = new TestPlatformHelper(configDir);
        DomainConfigs.reset();
    }

    @AfterEach
    void tearDown() {
        PlatformAccess.platform = savedPlatform;
        DomainConfigs.reset();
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
        PlatformConfig.get().maxPerTown = 2;
        PlatformConfig.get().minSeparation = 9;
        PlatformManager manager = new PlatformManager();

        assertNotNull(manager.addInterfacePlatform(new BlockPos(0, 0, 0)));
        assertNull(manager.addInterfacePlatform(new BlockPos(8, 0, 0)), "closer than the separation");
        assertTrue(PlatformManagerTestFixtures.addSyntheticPlatform(manager));
        assertFalse(manager.canAddMorePlatforms());
        assertEquals(2, manager.getMaxPlatforms());
    }

    @Test
    void placementMessagesTakeTheConfiguredNumbers() throws IOException {
        PlatformConfig.get().maxPerTown = 4;
        PlatformConfig.get().minSeparation = 9;

        assertArrayEquals(new Object[] {4}, args(PlatformPlacement.Reject.AT_CAP));
        assertArrayEquals(new Object[] {9}, args(PlatformPlacement.Reject.TOO_CLOSE));
        try (InputStream in = getClass().getResourceAsStream("/assets/businesscraft/lang/en_us.json")) {
            String lang = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            assertTrue(lang.contains("This town already has %s platforms"));
            assertTrue(lang.contains("at least %s blocks apart"));
        }
    }

    @Test
    void visitHistoryIsTrimmedToItsLimit() {
        Town town = new Town(UUID.randomUUID(), BlockPos.ZERO, "History");

        for (int i = 0; i < Town.MAX_VISIT_HISTORY + 3; i++) {
            town.recordVisit(UUID.randomUUID(), 1, BlockPos.ZERO);
        }

        assertEquals(Town.MAX_VISIT_HISTORY, town.getVisitHistory().size());
    }

    @Test
    void sellContractsAreClampedToTheirBounds() {
        SellContract high = new SellContract(UUID.randomUUID(), "A", 1000L, "food",
                SellContract.MAX_QUANTITY + 1, SellContract.MAX_UNIT_PRICE * 2);
        SellContract low = new SellContract(UUID.randomUUID(), "A", 1000L, "food", 5L, 0.001f);

        assertEquals(SellContract.MAX_QUANTITY, high.getQuantity());
        assertEquals(SellContract.MAX_UNIT_PRICE, high.getPricePerUnit());
        assertEquals(SellContract.MIN_UNIT_PRICE, low.getPricePerUnit());
    }

    @Test
    void courierCostFollowsConfig() {
        Town from = new Town(UUID.randomUUID(), new BlockPos(0, 64, 0), "From");
        Town to = new Town(UUID.randomUUID(), new BlockPos(100, 64, 0), "To");

        ContractConfig.get().courierBlocksPerEmerald = 10.0;
        assertEquals(10, ContractBoard.calculateCourierCost(from, to));
        ContractConfig.get().courierBlocksPerEmerald = 25.0;
        assertEquals(4, ContractBoard.calculateCourierCost(from, to));
    }

    @Test
    void marketPriceRulesFollowConfig() {
        EconomyConfig.get().marketFailedAuctionDropRate = 0.5;
        EconomyConfig.get().marketPriceLearningRate = 0.5;
        GlobalMarket market = GlobalMarket.get();
        market.unload();
        try {
            market.setPrice("food", 4f);
            market.recordTrade("food", 1f, 8f);
            assertEquals(6f, market.getPrice("food"), 1e-6f);
            market.recordFailedAuction("food");
            assertEquals(3f, market.getPrice("food"), 1e-6f);
            market.setPrice("food", 0.00001f);
            assertEquals((float) GlobalMarket.MIN_PRICE, market.getPrice("food"), 1e-6f);
        } finally {
            market.unload();
        }
    }

    @Test
    void paidTravelDistanceCapFollowsConfig() {
        TouristConfig.get().maxTravelDistanceMultiplier = 3.5;

        assertEquals(350.0, VisitorProcessingHelper.clampTraveledDistance(1000.0, 100.0), 1e-9);
    }

    @Test
    void paymentBoardCapAndExpiryFollowConfig() {
        EconomyConfig.get().paymentBoardMaxRewards = 6;
        EconomyConfig.get().paymentRewardExpiryDays = 2;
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
    void visualizationLimitsFollowConfig() {
        VisualizationConfig.get().durationTicks = 90;
        VisualizationManager manager = VisualizationManager.getInstance();
        manager.clearAll();

        for (int i = 0; i < VisualizationManager.MAX_ACTIVE + 2; i++) {
            manager.showVisualization(VisualizationManager.TYPE_PLATFORM, new BlockPos(i, 0, 0), null);
        }

        assertEquals(VisualizationManager.MAX_ACTIVE, manager.getActiveCount(VisualizationManager.TYPE_PLATFORM));
        assertEquals(90, manager.getTypeConfig(VisualizationManager.TYPE_PLATFORM).getDefaultDuration());
    }

    private static Object[] args(PlatformPlacement.Reject reject) {
        return ((TranslatableContents) PlatformPlacement.message(reject.translationKey()).getContents()).getArgs();
    }

    private static Field field(Limit limit) throws NoSuchFieldException {
        return limit.domain().get().getClass().getField(limit.field());
    }

    private static void setAll(boolean custom) throws Exception {
        for (Limit limit : LIMITS) {
            // custom == true writes the test value; false scrambles back to the old literal
            Number value = custom ? limit.custom() : limit.oldLiteral();
            Field field = field(limit);
            if (field.getType() == int.class) {
                field.setInt(limit.domain().get(), value.intValue());
            } else {
                field.setDouble(limit.domain().get(), value.doubleValue());
            }
        }
    }

    private static void assertValue(Limit limit, Number expected) throws Exception {
        Number actual = (Number) field(limit).get(limit.domain().get());
        assertEquals(expected.doubleValue(), actual.doubleValue(), 1e-9, limit.key());
    }

    private record TestPlatformHelper(Path configDir) implements PlatformHelper {
        @Override public Path getConfigDirectory() { return configDir; }
        @Override public String getModId() { return "businesscraft"; }
        @Override public boolean isClientSide() { return false; }
        @Override public boolean isServerSide() { return true; }
        @Override public String getPlatformName() { return "test"; }
    }
}
