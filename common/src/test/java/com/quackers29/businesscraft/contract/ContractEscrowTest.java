package com.quackers29.businesscraft.contract;

import com.quackers29.businesscraft.config.GeneralConfig;
import com.quackers29.businesscraft.config.ContractConfig;
import com.quackers29.businesscraft.data.codec.ContractCodec;
import com.quackers29.businesscraft.town.service.TownStockService;
import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.testutil.ProductionTestEnv;
import com.quackers29.businesscraft.town.Town;
import net.minecraft.core.BlockPos;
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

/**
 * Phase 2 Group B regression tests for the {@link ContractBoard} escrow flows (B1, B2, B3),
 * driven through the headless board so no ServerLevel is needed.
 *
 * Towns sit 100 blocks apart, so the courier cost is 10 emeralds.
 */
class ContractEscrowTest {

    private static final String UNREGISTERED_RESOURCE = "phase2_unregistered_resource";
    private static final int COURIER_COST = 10;

    private final Map<UUID, Town> towns = new HashMap<>();
    private ContractBoard board;
    private Town seller;
    private Town bidderA;
    private Town bidderB;

    private int savedPop;
    private double savedAcceptMinutes;
    private double savedSnailMinutes;

    private ProductionTestEnv env;

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @BeforeEach
    void setUp(@TempDir Path tempDir) {
        env = ProductionTestEnv.install(tempDir); // registry helper so Town resource changes work
        savedPop = GeneralConfig.get().defaultStartingPopulation;
        savedAcceptMinutes = ContractConfig.get().courierAcceptanceMinutes;
        savedSnailMinutes = ContractConfig.get().snailMailDeliveryMinutesPerMeter;
        GeneralConfig.get().defaultStartingPopulation = 5;

        seller = town("Seller", 0);
        bidderA = town("BidderA", 100);
        bidderB = town("BidderB", 100);
        board = ContractBoard.headless(towns::get);
    }

    @AfterEach
    void tearDown() {
        GeneralConfig.get().defaultStartingPopulation = savedPop;
        ContractConfig.get().courierAcceptanceMinutes = savedAcceptMinutes;
        ContractConfig.get().snailMailDeliveryMinutesPerMeter = savedSnailMinutes;
        env.close();
    }

    private Town town(String name, int x) {
        Town t = new Town(UUID.randomUUID(), new BlockPos(x, 64, 0), name);
        towns.put(t.getId(), t);
        return t;
    }

    private SellContract listContract() {
        SellContract sc = new SellContract(seller.getId(), seller.getName(), 60_000L, UNREGISTERED_RESOURCE, 10, 1f);
        board.addContract(sc);
        return sc;
    }

    private static long emeralds(Town t) {
        return t.getResourceCount(TownStockService.emeraldId());
    }

    private static long escrowed(Town t) {
        return t.getEscrowResourceCount(TownStockService.emeraldId());
    }

    /** Advances the contract to its next state transition. */
    private void expireAndTick(SellContract sc) {
        sc.expireNow();
        board.tick(null);
    }

    // --- B1: courierCost escrow is released, never leaked ---

    @Test
    void B1_courierCostEscrow_isSpentWhenSnailMailCompletes() {
        bidderA.addResource(TownStockService.emeraldId(), 100);
        SellContract sc = listContract();

        board.addBid(sc.getId(), bidderA.getId(), 10f, null);
        assertEquals(100 - 10 - COURIER_COST, emeralds(bidderA));
        assertEquals(10 + COURIER_COST, escrowed(bidderA));

        expireAndTick(sc); // auction closes, winner pays the bid to the seller
        assertEquals(10, emeralds(seller));
        assertEquals(COURIER_COST, escrowed(bidderA), "courier fee stays escrowed until delivery resolves it");

        expireAndTick(sc); // nobody accepted the courier job -> snail mail
        assertTrue(sc.isSnailMail());
        expireAndTick(sc); // snail mail arrives, no courier earns the fee

        assertEquals(0, escrowed(bidderA), "courier fee escrow must not leak");
        assertEquals(100 - 10 - COURIER_COST, emeralds(bidderA), "snail mail consumes the courier fee");
    }

    @Test
    void B1_outbidBidder_getsExactEscrowBack() {
        bidderA.addResource(TownStockService.emeraldId(), 100);
        bidderB.addResource(TownStockService.emeraldId(), 100);
        SellContract sc = listContract();

        board.addBid(sc.getId(), bidderA.getId(), 10f, null);
        board.addBid(sc.getId(), bidderB.getId(), 20f, null);

        assertEquals(100, emeralds(bidderA));
        assertEquals(0, escrowed(bidderA));
        assertEquals(100 - 20 - COURIER_COST, emeralds(bidderB));
        assertEquals(20 + COURIER_COST, escrowed(bidderB));
    }

    @Test
    void B1_lowerBidFromAnotherTown_isRefundedWhenAuctionCloses() {
        bidderA.addResource(TownStockService.emeraldId(), 100);
        bidderB.addResource(TownStockService.emeraldId(), 100);
        SellContract sc = listContract();

        board.addBid(sc.getId(), bidderB.getId(), 30f, null);
        board.addBid(sc.getId(), bidderA.getId(), 10f, null); // does not beat the leader

        expireAndTick(sc);

        assertEquals(100, emeralds(bidderA), "losing bidder must be refunded in full");
        assertEquals(0, escrowed(bidderA));
        assertEquals(30, emeralds(seller));
    }

    @Test
    void B1_raisingOwnBid_onlyChargesTheDifference() {
        bidderA.addResource(TownStockService.emeraldId(), 100);
        SellContract sc = listContract();

        board.addBid(sc.getId(), bidderA.getId(), 10f, null);
        board.addBid(sc.getId(), bidderA.getId(), 15f, null);

        assertEquals(100 - 15 - COURIER_COST, emeralds(bidderA));
        assertEquals(15 + COURIER_COST, escrowed(bidderA));
        assertEquals(new SellContract.BidEscrow(15, COURIER_COST), sc.getBidEscrow(bidderA.getId()));
    }

    @Test
    void B1_escrowSurvivesNbtRoundTrip() {
        bidderA.addResource(TownStockService.emeraldId(), 100);
        SellContract sc = listContract();
        board.addBid(sc.getId(), bidderA.getId(), 10f, null);

        net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
        tag.merge(ContractCodec.write(sc));
        SellContract loaded = (SellContract) ContractCodec.read(tag);

        assertEquals(new SellContract.BidEscrow(10, COURIER_COST), loaded.getBidEscrow(bidderA.getId()));
    }

    @Test
    void B1_cancelledContract_refundsActiveBidsAndCourierEscrow() {
        // Cancel during auction: active bidder gets bid + courierCost back.
        bidderA.addResource(TownStockService.emeraldId(), 100);
        SellContract openAuction = listContract();
        board.addBid(openAuction.getId(), bidderA.getId(), 15f, null);
        board.removeContract(openAuction.getId());

        assertEquals(100, emeralds(bidderA));
        assertEquals(0, escrowed(bidderA));

        // Cancel during courier phase: winner gets remaining courierCost back.
        SellContract closedAuction = listContract();
        board.addBid(closedAuction.getId(), bidderA.getId(), 10f, null);
        expireAndTick(closedAuction);
        assertEquals(COURIER_COST, escrowed(bidderA));

        board.removeContract(closedAuction.getId());

        assertEquals(100 - 10, emeralds(bidderA));
        assertEquals(0, escrowed(bidderA));
    }

    // --- B2: insolvent bidders cannot mint emeralds ---

    @Test
    void B2_insolventBid_isRejectedAndMintsNothing() {
        bidderA.addResource(TownStockService.emeraldId(), 5);
        bidderB.addResource(TownStockService.emeraldId(), 100);
        SellContract sc = listContract();

        board.addBid(sc.getId(), bidderA.getId(), 50f, null);

        assertTrue(sc.getBids().isEmpty(), "an unaffordable bid must not be accepted");
        assertEquals(5, emeralds(bidderA));
        assertEquals(0, escrowed(bidderA));

        // Outbidding must not pay out a refund for escrow that never existed.
        board.addBid(sc.getId(), bidderB.getId(), 60f, null);
        assertEquals(5, emeralds(bidderA), "no emeralds are minted for the rejected bid");
    }

    @Test
    void B2_bidMustBeAffordableIncludingCourierCost() {
        bidderA.addResource(TownStockService.emeraldId(), 10 + COURIER_COST - 1);
        SellContract sc = listContract();

        board.addBid(sc.getId(), bidderA.getId(), 10f, null);

        assertTrue(sc.getBids().isEmpty());
        assertEquals(10 + COURIER_COST - 1, emeralds(bidderA));
    }

    @Test
    void B2_nonPositiveAndNanBids_areRejected() {
        bidderA.addResource(TownStockService.emeraldId(), 100);
        SellContract sc = listContract();

        board.addBid(sc.getId(), bidderA.getId(), -5f, null);
        board.addBid(sc.getId(), bidderA.getId(), Float.NaN, null);
        board.addBid(sc.getId(), bidderA.getId(), Float.POSITIVE_INFINITY, null);

        assertTrue(sc.getBids().isEmpty());
        assertEquals(100, emeralds(bidderA));
    }

    // --- B3: expired player-courier contracts resolve instead of bricking ---

    @Test
    void B3_playerCourierThatNeverDelivers_fallsBackToSnailMailAndResolves() {
        ContractConfig.get().courierAcceptanceMinutes = 10.0;
        bidderA.addResource(TownStockService.emeraldId(), 100);
        SellContract sc = listContract();
        board.addBid(sc.getId(), bidderA.getId(), 10f, null);
        expireAndTick(sc); // auction closes, courier window opens

        UUID courier = UUID.randomUUID();
        sc.setCourierId(courier); // a player accepts the job...
        sc.extendExpiry(60_000L);
        assertFalse(sc.isSnailMail());

        expireAndTick(sc); // ...and never delivers
        assertTrue(sc.isSnailMail(), "expired player-courier job must fall back to snail mail");

        expireAndTick(sc); // snail mail arrives
        assertTrue(sc.isCompleted());
        assertTrue(sc.isDelivered());
        assertEquals(0, escrowed(bidderA), "escrow must be resolved, not left stuck");
        assertEquals(100 - 10 - COURIER_COST, emeralds(bidderA));
    }

    @Test
    void B3_lateCourierDelivery_isRejectedAfterTheFallback() {
        bidderA.addResource(TownStockService.emeraldId(), 100);
        SellContract sc = listContract();
        board.addBid(sc.getId(), bidderA.getId(), 10f, null);
        expireAndTick(sc);
        sc.setCourierId(UUID.randomUUID());
        sc.extendExpiry(60_000L);
        expireAndTick(sc); // fallback to snail mail

        assertFalse(board.processCourierDelivery(sc.getId(), 1L),
                "cargo from the forfeited courier job must not be delivered a second time");
        assertEquals(0, sc.getDeliveredAmount());
    }

    @Test
    void B3_courierDelivery_releasesTheCourierFeeEscrow() {
        bidderA.addResource(TownStockService.emeraldId(), 100);
        SellContract sc = listContract();
        board.addBid(sc.getId(), bidderA.getId(), 10f, null);
        expireAndTick(sc);
        sc.setCourierId(UUID.randomUUID());
        sc.extendExpiry(60_000L);

        assertTrue(board.processCourierDelivery(sc.getId(), sc.getQuantity()));

        assertEquals(0, escrowed(bidderA), "the courier fee leaves escrow when it is paid to the courier");
        assertEquals(1, bidderA.getPaymentBoard().getUnclaimedRewards().size(), "courier fee is paid out once");
    }

    // --- bidding and courier acceptance are separate operations ---

    @Test
    void aBidOnAClosedAuctionNeverTakesTheCourierJob() {
        bidderA.addResource(TownStockService.emeraldId(), 100);
        SellContract sc = listContract();
        board.addBid(sc.getId(), bidderA.getId(), 10f, null);
        expireAndTick(sc);

        board.addBid(sc.getId(), UUID.randomUUID(), 5f, null);
        board.acceptCourierJob(sc.getId(), UUID.randomUUID(), null);

        assertFalse(sc.isCourierAssigned());
        assertEquals(1, sc.getBids().size());
    }

    // --- clearAll unwinds escrow ---

    private SellContract listWood() {
        env.loadBundledItems();
        SellContract sc = new SellContract(seller.getId(), seller.getName(), 60_000L, "wood", 10, 1f);
        board.addContract(sc);
        seller.addEscrowResource("wood", 10);
        return sc;
    }

    @Test
    void clearingAnOpenAuctionReturnsCargoAndBidEscrow() {
        SellContract sc = listWood(); // loads items.csv, which names the emerald resource
        bidderA.addResource(TownStockService.emeraldId(), 100);
        board.addBid(sc.getId(), bidderA.getId(), 10f, null);

        assertEquals(1, board.clearAndRefund());

        assertTrue(board.getContracts().isEmpty());
        assertEquals(10, seller.getResourceCount("wood"));
        assertEquals(0, seller.getEscrowResourceCount("wood"));
        assertEquals(100, emeralds(bidderA));
        assertEquals(0, escrowed(bidderA));
    }

    @Test
    void clearingASoldContractDeliversTheCargoAndRefundsTheCourierFee() {
        SellContract sc = listWood(); // loads items.csv, which names the emerald resource
        bidderA.addResource(TownStockService.emeraldId(), 100);
        board.addBid(sc.getId(), bidderA.getId(), 10f, null);
        expireAndTick(sc);

        board.clearAndRefund();

        assertEquals(10, bidderA.getResourceCount("wood"));
        assertEquals(0, seller.getResourceCount("wood"));
        assertEquals(100 - 10, emeralds(bidderA));
        assertEquals(0, escrowed(bidderA));
        assertEquals(10, emeralds(seller));
    }
}
