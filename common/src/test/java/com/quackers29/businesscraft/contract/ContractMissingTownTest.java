package com.quackers29.businesscraft.contract;

import com.quackers29.businesscraft.mc.Currency;
import com.quackers29.businesscraft.config.GeneralConfig;
import com.quackers29.businesscraft.town.service.TownStockService;
import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.testutil.ProductionTestEnv;
import com.quackers29.businesscraft.town.Town;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** Escrow handling when a seller or buyer town disappears, or a contract is cancelled. */
class ContractMissingTownTest {
    private static final long QUANTITY = 10;
    private static final int COURIER_COST = 10;

    private final Map<UUID, Town> towns = new HashMap<>();
    private ProductionTestEnv env;
    private ContractBoard board;
    private Town seller;
    private Town bidderA;
    private Town bidderB;
    private String resourceId;
    private Item cargo;
    private int savedPop;

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @BeforeEach
    void setUp(@TempDir Path dir) {
        env = ProductionTestEnv.install(dir);
        env.loadBundledItems();
        savedPop = GeneralConfig.get().defaultStartingPopulation;
        GeneralConfig.get().defaultStartingPopulation = 5;
        resourceId = "iron";
        cargo = com.quackers29.businesscraft.util.ContractItemHelper.getBaseItemForResource(resourceId);
        assertNotEquals(Items.PAPER, cargo, "test needs a real item resource");
        seller = town("Seller", 0);
        bidderA = town("BidderA", 100);
        bidderB = town("BidderB", 100);
        board = ContractBoard.headless(towns::get);
        bidderA.addResource(Currency.ledgerId(), 100);
        bidderB.addResource(Currency.ledgerId(), 100);
    }

    @AfterEach
    void tearDown() {
        GeneralConfig.get().defaultStartingPopulation = savedPop;
        env.close();
    }

    private Town town(String name, int x) {
        Town t = new Town(UUID.randomUUID(), new BlockPos(x, 64, 0), name);
        towns.put(t.getId(), t);
        return t;
    }

    private SellContract list() {
        SellContract sc = new SellContract(seller.getId(), seller.getName(), 60_000L, resourceId, QUANTITY, 1f);
        board.addContract(sc);
        seller.addEscrowResource(resourceId, QUANTITY);
        return sc;
    }

    private void expireAndTick(SellContract sc) {
        sc.expireNow();
        board.tick(null);
    }

    private static long emeralds(Town t) {
        return t.getResourceCount(Currency.ledgerId());
    }

    @Test
    void missingSellerAtAuctionCloseAbortsWithoutFreeCargo() {
        SellContract sc = list();
        board.addBid(sc.getId(), bidderA.getId(), 10f, null);
        towns.remove(seller.getId());
        long cargoBefore = bidderA.getResourceCount(resourceId);

        expireAndTick(sc);
        for (int i = 0; i < 4; i++) {
            expireAndTick(sc);
        }

        assertNull(board.getContract(sc.getId()));
        assertEquals(100, emeralds(bidderA));
        assertEquals(0, bidderA.getEscrowResourceCount(Currency.ledgerId()));
        assertEquals(cargoBefore, bidderA.getResourceCount(resourceId));
    }

    @Test
    void missingWinnerAtAuctionCloseReturnsSellerCargoAndOtherBids() {
        long stock = seller.getResourceCount(resourceId);
        SellContract sc = list();
        board.addBid(sc.getId(), bidderB.getId(), 5f, null);
        board.addBid(sc.getId(), bidderA.getId(), 10f, null);
        towns.remove(bidderA.getId());

        expireAndTick(sc);

        assertNull(board.getContract(sc.getId()));
        assertEquals(stock + QUANTITY, seller.getResourceCount(resourceId));
        assertEquals(0, seller.getEscrowResourceCount(resourceId));
        assertEquals(100, emeralds(bidderB));
        assertEquals(0, emeralds(seller));
    }

    @Test
    void removingAnOpenContractReturnsCargoExactlyOnce() {
        long stock = seller.getResourceCount(resourceId);
        SellContract sc = list();
        board.addBid(sc.getId(), bidderA.getId(), 10f, null);

        board.removeContract(sc.getId());
        board.removeContract(sc.getId());

        assertEquals(stock + QUANTITY, seller.getResourceCount(resourceId));
        assertEquals(0, seller.getEscrowResourceCount(resourceId));
        assertEquals(100, emeralds(bidderA));
    }

    @Test
    void unbidExpiryReturnsCargoExactlyOnce() {
        long stock = seller.getResourceCount(resourceId);
        SellContract sc = list();

        expireAndTick(sc);

        assertNull(board.getContract(sc.getId()));
        assertEquals(stock + QUANTITY, seller.getResourceCount(resourceId));
        assertEquals(0, seller.getEscrowResourceCount(resourceId));
    }

    @Test
    void cancellingARemovedSellerRefundsBidders() {
        SellContract sc = list();
        board.addBid(sc.getId(), bidderA.getId(), 10f, null);

        board.cancelContractsForTown(seller.getId());

        assertNull(board.getContract(sc.getId()));
        assertEquals(100, emeralds(bidderA));
    }

    @Test
    void refundedBidNeverWinsFreeCargoWhenTheLeaderLeaves() {
        SellContract sc = list();
        board.addBid(sc.getId(), bidderB.getId(), 32f, null);
        board.addBid(sc.getId(), bidderA.getId(), 39f, null);
        board.cancelContractsForTown(bidderA.getId());
        assertEquals(100, emeralds(bidderB));
        expireAndTick(sc);
        expireAndTick(sc);
        expireAndTick(sc);
        assertEquals(0, bidderB.getResourceCount(resourceId));
        assertEquals(QUANTITY, seller.getResourceCount(resourceId));
        assertNull(board.getContract(sc.getId()));
    }

    @Test
    void savedUnfundedBidCannotDisplaceAFundedOffer() {
        SellContract sc = list();
        board.addBid(sc.getId(), bidderB.getId(), 15f, null);
        sc.addBid(bidderA.getId(), bidderA.getName(), 30f); // stale record from a previous refund
        expireAndTick(sc);
        assertEquals(bidderB.getId(), sc.getWinningTownId());
        assertEquals(15, emeralds(seller));
    }

    @Test
    void cancellingARemovedBidderWithdrawsOnlyItsBid() {
        SellContract sc = list();
        board.addBid(sc.getId(), bidderB.getId(), 5f, null);
        board.addBid(sc.getId(), bidderA.getId(), 10f, null);

        board.cancelContractsForTown(bidderA.getId());

        assertNotNull(board.getContract(sc.getId()));
        assertFalse(sc.getBids().containsKey(bidderA.getId()));
        assertNull(sc.getBidEscrow(bidderA.getId()));
    }

    @Test
    void cancellingARemovedBuyerDropsItsPurchaseButASaleAlreadyPaidIsStillDelivered() {
        SellContract bought = list();
        board.addBid(bought.getId(), bidderA.getId(), 10f, null);
        expireAndTick(bought);
        assertEquals(bidderA.getId(), bought.getWinningTownId());

        board.cancelContractsForTown(seller.getId());
        assertNotNull(board.getContract(bought.getId()), "the buyer paid, so delivery stands");

        board.cancelContractsForTown(bidderA.getId());
        assertNull(board.getContract(bought.getId()));
        assertEquals(100 - 10, emeralds(bidderA), "only the unused courier fee comes back");
    }
}
