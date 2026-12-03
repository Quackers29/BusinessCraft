package com.quackers29.businesscraft.contract;

import com.quackers29.businesscraft.config.ProductionConfig;
import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.testutil.ProductionTestEnv;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.TownManager;
import com.quackers29.businesscraft.util.GameClock;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** The board's in-transit totals follow each contract transition. */
class ContractBoardInTransitIndexTest {

    @TempDir
    Path tempDir;

    private ProductionTestEnv env;
    private ContractBoard board;
    private Town seller;
    private Town buyer;
    private final long[] now = { 10_000_000L };
    private boolean savedLog;

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @BeforeEach
    void setUp() {
        env = ProductionTestEnv.install(tempDir);
        env.loadBundledItems();
        savedLog = ProductionConfig.get().eventLog;
        ProductionConfig.get().eventLog = false;
        GameClock.set(() -> now[0]);
        TownManager.clearInstances();
        TownManager manager = TownManager.createHeadless();
        board = ContractBoard.headless(manager::getTown);
        manager.attachHeadlessContracts(board);
        seller = new Town(UUID.randomUUID(), new BlockPos(0, 64, 0), "Seller");
        buyer = new Town(UUID.randomUUID(), new BlockPos(100, 64, 0), "Buyer");
        manager.addExistingTown(seller);
        manager.addExistingTown(buyer);
        buyer.addResource("money", 10_000);
    }

    @AfterEach
    void tearDown() {
        TownManager.clearInstances();
        GameClock.reset();
        ProductionConfig.get().eventLog = savedLog;
        env.close();
    }

    private SellContract listed(String resourceId, long quantity) {
        SellContract sc = new SellContract(seller.getId(), seller.getName(), 60_000L, resourceId, quantity, 1f);
        board.addContract(sc);
        seller.addEscrowResource(resourceId, quantity);
        return sc;
    }

    /** Lists a lot, has the buyer bid on it and closes the auction. */
    private SellContract won(String resourceId, long quantity) {
        SellContract sc = listed(resourceId, quantity);
        board.addBid(sc.getId(), buyer.getId(), 20f, null);
        sc.expireNow();
        board.tick(null);
        assertEquals(buyer.getId(), sc.getWinningTownId());
        return sc;
    }

    private long incoming(String resourceId) {
        return buyer.getInTransitResourceCount(resourceId);
    }

    @Test
    void listingAndBiddingAddNothing_winningDoes_andTotalsAreSummedPerResource() {
        SellContract open = listed("wood", 5);
        board.addBid(open.getId(), buyer.getId(), 20f, null);
        assertEquals(0, incoming("wood"));

        won("wood", 10);
        won("wood", 7);
        won("food", 3);

        // the first auction was still open and keeps contributing nothing
        assertEquals(17, incoming("wood"));
        assertEquals(3, incoming("food"));
        assertEquals(0, seller.getInTransitResourceCount("wood"));
    }

    @Test
    void courierHandInsReduceTheTotal_andFullDeliveryClearsIt() {
        SellContract sc = won("wood", 10);
        sc.setCourierId(UUID.randomUUID());

        assertTrue(board.processCourierDelivery(sc.getId(), 4));
        assertEquals(6, incoming("wood"));
        assertEquals(4, buyer.getResourceCount("wood"));

        assertTrue(board.processCourierDelivery(sc.getId(), 6));
        assertEquals(0, incoming("wood"));
        board.tick(null);
        assertEquals(0, incoming("wood"));
        assertEquals(10, buyer.getResourceCount("wood"));
    }

    @Test
    void snailMailStaysInTransitUntilItArrives() {
        SellContract sc = won("wood", 10);

        sc.expireNow();
        assertEquals(10, incoming("wood"), "an expired courier window does not lose the cargo");
        for (int i = 0; i < 4 && !sc.isDelivered(); i++) {
            board.tick(null);
            if (!sc.isDelivered()) {
                assertEquals(10, incoming("wood"));
                sc.expireNow();
            }
        }

        assertTrue(sc.isDelivered());
        assertEquals(0, incoming("wood"));
        assertEquals(10, buyer.getResourceCount("wood"));
    }

    @Test
    void removalAndClearingDropTheTotal() {
        SellContract first = won("wood", 10);
        won("wood", 5);

        board.removeContract(first.getId());
        assertEquals(5, incoming("wood"));

        board.clearAndRefund();
        assertEquals(0, incoming("wood"));
    }

    @Test
    void contractsChangedOutsideTheBoardAreReindexed() {
        SellContract sc = new SellContract(seller.getId(), seller.getName(), 60_000L, "wood", 10, 1f);
        sc.setWinningTown(buyer.getId(), buyer.getName());
        board.addContract(sc);
        assertEquals(10, incoming("wood"), "a contract added already won counts at once");

        sc.setDeliveredAmount(3);
        board.updateContract(sc);
        board.updateContract(sc);
        assertEquals(7, incoming("wood"));

        sc.setDelivered(true);
        board.updateContract(sc);
        assertEquals(0, incoming("wood"));
    }

    @Test
    void incomingGoodsCountTowardsStorageRoom() {
        buyer.getUpgrades().addFlatModifier("storage_cap_all", 100f);
        won("wood", 60);

        assertTrue(buyer.getStockService().fits("wood", 40, incoming("wood")));
        assertFalse(buyer.getStockService().fits("wood", 41, incoming("wood")));
    }
}
