package com.quackers29.businesscraft.town.service;

import com.quackers29.businesscraft.config.ProductionConfig;
import com.quackers29.businesscraft.config.GeneralConfig;
import com.quackers29.businesscraft.core.ResourceId;
import com.quackers29.businesscraft.mc.McIds;
import com.quackers29.businesscraft.data.codec.TownCodec;
import com.quackers29.businesscraft.contract.ContractBoard;
import com.quackers29.businesscraft.contract.SellContract;
import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.testutil.ProductionTestEnv;
import com.quackers29.businesscraft.testutil.RegistryFields;
import com.quackers29.businesscraft.economy.ResourceRegistry;
import com.quackers29.businesscraft.economy.ResourceType;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.TownManager;
import com.quackers29.businesscraft.util.GameClock;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * MA.7 / MA.8: the ledger is keyed by logical resource id, items are converted at their unit value,
 * and one set of cap and cost rules covers every caller.
 */
class TownStockServiceTest {

    private ProductionTestEnv env;
    private final Map<UUID, Town> towns = new HashMap<>();
    private Town town;
    private TownStockService stock;
    private int savedPop;

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @BeforeEach
    void setUp(@TempDir Path dir) throws Exception {
        env = ProductionTestEnv.install(dir);
        savedPop = GeneralConfig.get().defaultStartingPopulation;
        GeneralConfig.get().defaultStartingPopulation = 5;
        Map<String, ResourceType> resources = new HashMap<>();
        resources.put("wood", type("wood", "oak_log", Map.of("oak_log", 1f, "spruce_log", 1f)));
        resources.put("iron", type("iron", "iron_ingot",
                Map.of("iron_ingot", 1f, "iron_nugget", 1f / 9f, "iron_block", 9f)));
        resources.put("money", type("money", "emerald", Map.of("emerald", 1f)));
        RegistryFields.set(ResourceRegistry.class, "RESOURCES", resources);
        town = town("Seller", 0);
        stock = town.getStockService();
    }

    @AfterEach
    void tearDown() {
        GeneralConfig.get().defaultStartingPopulation = savedPop;
        env.close();
    }

    private static ResourceType type(String id, String canonical, Map<String, Float> equivalents) {
        ResourceType type = new ResourceType(id, ResourceId.parse(canonical));
        equivalents.forEach((item, value) -> type.getEquivalents().put(ResourceId.parse(item), value));
        return type;
    }

    private Town town(String name, int x) {
        Town t = new Town(UUID.randomUUID(), new BlockPos(x, 64, 0), name);
        towns.put(t.getId(), t);
        return t;
    }

    // --- item boundary ---

    @Test
    void equivalentItemsShareOneLedgerEntry() {
        stock.depositItem(McIds.id(Items.OAK_LOG), 3);
        stock.depositItem(McIds.id(Items.SPRUCE_LOG), 4);

        assertEquals(Map.of("wood", 7L), town.getAllResources());
    }

    @Test
    void anItemNoResourceCoversIsStoredUnderItsRegistryName() {
        stock.depositItem(McIds.id(Items.NETHER_STAR), 2);

        assertEquals(2, town.getResourceCount("minecraft:nether_star"));
        assertEquals(McIds.id(Items.NETHER_STAR), TownStockService.itemIdFor("minecraft:nether_star"));
    }

    @Test
    void unitValuesApplyAndFractionsAreNotTruncated() {
        stock.depositItem(McIds.id(Items.IRON_BLOCK), 2);
        assertEquals(18, town.getResourceCount("iron"));

        for (int i = 0; i < 9; i++) {
            stock.depositItem(McIds.id(Items.IRON_NUGGET), 1);
        }
        assertEquals(19, town.getResourceCount("iron"));
    }

    @Test
    void itemViewShowsCanonicalItems() {
        assertEquals(Map.of(McIds.id(Items.OAK_LOG), 5L),
                TownStockService.itemView(Map.of("wood", 5L, "no_such_resource", 3L)));
    }

    // --- the spruce_log corruption ---

    @Test
    void spruceLogsEscrowedForAnAuctionAreRefundedAsWoodWithoutLoss() {
        ContractBoard board = ContractBoard.headless(towns::get);
        stock.depositItem(McIds.id(Items.SPRUCE_LOG), 20);
        SellContract sc = new SellContract(town.getId(), town.getName(), 60_000L, "wood", 15, 1f);
        board.addContract(sc);
        town.addResource("wood", -15);
        town.addEscrowResource("wood", 15);

        board.removeContract(sc.getId());

        assertEquals(20, town.getResourceCount("wood"));
        assertTrue(town.getEscrowedResources().isEmpty());
        assertEquals(0, town.getResourceCount("minecraft:oak_log"));
    }

    @Test
    void spruceLogsSoldAtAuctionLeaveEscrowAndReachTheBuyer() {
        ContractBoard board = ContractBoard.headless(towns::get);
        Town buyer = town("Buyer", 100);
        buyer.addResource("money", 100);
        stock.depositItem(McIds.id(Items.SPRUCE_LOG), 10);
        SellContract sc = new SellContract(town.getId(), town.getName(), 60_000L, "wood", 10, 1f);
        board.addContract(sc);
        town.addResource("wood", -10);
        town.addEscrowResource("wood", 10);
        board.addBid(sc.getId(), buyer.getId(), 20f, null);

        sc.expireNow();
        board.tick(null);
        assertEquals(0, town.getEscrowResourceCount("wood"));
        assertEquals(20, town.getResourceCount("money"));

        for (int i = 0; i < 4 && !sc.isDelivered(); i++) {
            sc.expireNow();
            board.tick(null);
        }
        assertEquals(10, buyer.getResourceCount("wood"));
    }

    @Test
    void aTownOnlyBidsOnAPurchaseThatFitsItsStorage() {
        long[] now = {10_000_000L};
        boolean savedLog = ProductionConfig.get().eventLog;
        ProductionConfig.get().eventLog = false;
        GameClock.set(() -> now[0]);
        TownManager.clearInstances();
        try {
            TownManager manager = TownManager.createHeadless();
            ContractBoard board = ContractBoard.headless(manager::getTown);
            manager.attachHeadlessContracts(board);
            Town buyer = town("Buyer", 100);
            manager.addExistingTown(town);
            manager.addExistingTown(buyer);
            buyer.getUpgrades().addFlatModifier("storage_cap_all", 100f);
            buyer.addResource("money", 10_000);
            SellContract tooBig = new SellContract(town.getId(), town.getName(), 60_000L, "wood", 101, 1f);
            SellContract fitting = new SellContract(town.getId(), town.getName(), 60_000L, "wood", 100, 1f);
            board.addContract(tooBig);
            board.addContract(fitting);

            buyer.getContracts().tick();
            now[0] += 2_000L;
            buyer.getContracts().tick();

            assertTrue(tooBig.getBids().isEmpty());
            assertTrue(fitting.getBids().containsKey(buyer.getId()));
        } finally {
            TownManager.clearInstances();
            GameClock.reset();
            ProductionConfig.get().eventLog = savedLog;
        }
    }

    // --- persistence ---

    @Test
    void stockEscrowAndFractionsSurviveASaveByResourceId() {
        stock.depositItem(McIds.id(Items.SPRUCE_LOG), 5);
        stock.depositItem(McIds.id(Items.IRON_NUGGET), 8);
        town.addEscrowResource("wood", 2);
        CompoundTag tag = new CompoundTag();
        TownCodec.write(town, tag);

        Town loaded = TownCodec.read(tag);
        loaded.getStockService().depositItem(McIds.id(Items.IRON_NUGGET), 1);

        assertEquals(5, loaded.getResourceCount("wood"));
        assertEquals(2, loaded.getEscrowResourceCount("wood"));
        assertEquals(1, loaded.getResourceCount("iron"));
    }

    // --- stock, caps, costs ---

    @Test
    void statisticsAreDerivedFromTheTown() throws Exception {
        town.setPopulation(42);
        town.setHappiness(67.5f);
        town.setTouristCount(7);
        town.setPendingTouristSpawns(3);
        Field arrived = Town.class.getDeclaredField("totalTouristsArrived");
        arrived.setAccessible(true);
        arrived.set(town, 125L);
        Field distance = Town.class.getDeclaredField("totalTouristDistance");
        distance.setAccessible(true);
        distance.set(town, 12345.0);

        assertEquals(42f, stock.getStock("pop"));
        assertEquals(67.5f, stock.getStock("happiness"));
        assertEquals(10f, stock.getStock("tourist"));
        assertEquals(125f, stock.getStock("tourism"));
        assertEquals(12345f, stock.getStock("tourism_dist"));
        assertEquals(0f, stock.getStock("nonexistent"));
    }

    @Test
    void capsComeFromUpgradeModifiers() {
        town.getUpgrades().addFlatModifier("pop_cap", 180f);
        town.getUpgrades().addFlatModifier("tourist_cap", 45f);
        town.getUpgrades().addFlatModifier("wu_cap", 30f);
        town.getUpgrades().addFlatModifier("storage_cap_all", 200f);
        town.getUpgrades().addFlatModifier("storage_cap_iron", 75f);

        assertEquals(180f, stock.getStorageCap("pop"));
        assertEquals(45f, stock.getStorageCap("tourist"));
        assertEquals(30f, stock.getStorageCap("wu"));
        assertEquals(275f, stock.getStorageCap("iron"));
        assertEquals(200f, stock.getStorageCap("wood"));
        assertEquals(Float.MAX_VALUE, stock.getStorageCap("tourism"));
        assertEquals(Float.MAX_VALUE, stock.getStorageCap("tourism_dist"));
    }

    @Test
    void roomCountsHeldEscrowedAndIncomingStock() {
        town.getUpgrades().addFlatModifier("storage_cap_all", 100f);
        town.addResource("wood", 40);
        town.addEscrowResource("wood", 30);

        assertTrue(stock.fits("wood", 20, 10));
        assertFalse(stock.fits("wood", 21, 10));
    }

    @Test
    void depositsAreNeverDiscardedAtTheCap() {
        town.getUpgrades().addFlatModifier("storage_cap_all", 1f);

        stock.depositItem(McIds.id(Items.OAK_LOG), 5);

        assertEquals(5, town.getResourceCount("wood"));
    }

    @Test
    void fractionalCostsRoundUpAndStatisticsAreNeverSpent() {
        town.addResource("wood", 10);
        town.setTouristCount(3);
        town.setPopulation(9);
        town.getUpgrades().addFlatModifier("wu_cap", 100f);
        town.addWorkUnits(40);

        assertEquals(3, stock.payCost("wood", 2.5f));
        assertEquals(7, town.getResourceCount("wood"));
        assertEquals(1, stock.payCost("wood", 0.4f));
        assertEquals(15, stock.payCost("wu", 15f));
        assertEquals(25, town.getWorkUnits());
        assertEquals(0, stock.payCost("pop", 2f));
        assertEquals(0, stock.payCost("tourist", 2f));
        assertEquals(0, stock.payCost("tourism", 2f));
        assertEquals(9, town.getPopulation());
        assertEquals(3, town.getTouristCount());
    }
}
