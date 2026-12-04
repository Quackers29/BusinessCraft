package com.quackers29.businesscraft.contract;

import com.quackers29.businesscraft.economy.Currency;
import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.service.TownStockService;
import com.quackers29.businesscraft.util.GameClock;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Regression tests for 64-item courier contract delivery (single insert and one-by-one hopper
 * feed) so delivery completes cleanly at 64/64 without stalling at 63/64 or taking extra items.
 */
class CourierDeliveryCompletionTest {

    private static final long LOT_SIZE = 64L;

    private AtomicLong clock;
    private Town seller;
    private Town buyer;
    private ContractBoard board;

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @BeforeEach
    void setUp() {
        clock = new AtomicLong(1_000_000L);
        GameClock.set(clock::get);

        seller = new Town(UUID.randomUUID(), new BlockPos(0, 64, 0), "Seller");
        buyer = new Town(UUID.randomUUID(), new BlockPos(20, 64, 0), "Buyer");
        seller.addResource("wood", LOT_SIZE);
        buyer.addResource(Currency.ledgerId(), 100);

        Map<UUID, Town> towns = Map.of(seller.getId(), seller, buyer.getId(), buyer);
        board = ContractBoard.headless(towns::get);
    }

    @AfterEach
    void tearDown() {
        GameClock.reset();
    }

    private SellContract wonWithCourier(long deliveryWindowMillis) {
        SellContract sc = new SellContract(seller.getId(), seller.getName(), 60_000L, "wood", LOT_SIZE, 0.25f);
        seller.addResource("wood", -LOT_SIZE);
        seller.addEscrowResource("wood", LOT_SIZE);
        board.addContract(sc);

        board.addBid(sc.getId(), buyer.getId(), 16f, null);
        sc.expireNow();
        board.tick(null);

        sc.setCourierId(UUID.randomUUID());
        sc.extendExpiry(deliveryWindowMillis);
        return sc;
    }

    @Test
    void delivering64Of64InOneInsertCompletesAndRejectsExtras() {
        SellContract sc = wonWithCourier(120_000L);

        assertTrue(board.processCourierDelivery(sc.getId(), LOT_SIZE));
        assertEquals(LOT_SIZE, sc.getDeliveredAmount());
        assertTrue(sc.isDeliveryComplete());
        assertTrue(sc.isCompleted());
        assertFalse(sc.isSnailMail());
        assertEquals(LOT_SIZE, buyer.getResourceCount("wood"));
        assertEquals(0, buyer.getEscrowResourceCount(Currency.ledgerId()));
        assertEquals(1, buyer.getPaymentBoard().getUnclaimedRewards().size());

        board.tick(null);
        assertTrue(sc.isDelivered());
        assertEquals(LOT_SIZE, buyer.getResourceCount("wood"));

        // Extra items beyond the required 64 must not be taken by the completed contract
        assertFalse(board.processCourierDelivery(sc.getId(), 1L));
        assertEquals(LOT_SIZE, sc.getDeliveredAmount());
        assertEquals(LOT_SIZE, buyer.getResourceCount("wood"));
    }

    @Test
    void delivering64Of64OneByOneCompletesEvenWhenHopperFeedOutlastsShortInitialWindow() {
        // Initial window is shorter than a full 64-item hopper feed (64 * 400ms = 25.6s);
        // active delivery must keep the contract alive through the 64th item instead of
        // falling back to snail mail at 63/64.
        SellContract sc = wonWithCourier(25_000L);

        for (int i = 1; i <= LOT_SIZE; i++) {
            clock.addAndGet(400L); // 8 ticks per hopper transfer
            board.tick(null);
            assertTrue(board.processCourierDelivery(sc.getId(), 1L),
                    "delivery step " + i + " of " + LOT_SIZE + " must be accepted");
            assertEquals(i, sc.getDeliveredAmount());
        }

        assertTrue(sc.isDeliveryComplete());
        assertTrue(sc.isCompleted());
        assertFalse(sc.isSnailMail());
        assertEquals(LOT_SIZE, buyer.getResourceCount("wood"));
        assertEquals(1, buyer.getPaymentBoard().getUnclaimedRewards().size());

        board.tick(null);
        assertTrue(sc.isDelivered());
        assertEquals(LOT_SIZE, buyer.getResourceCount("wood"));

        // 65th item must not be accepted
        assertFalse(board.processCourierDelivery(sc.getId(), 1L));
        assertEquals(LOT_SIZE, sc.getDeliveredAmount());
        assertEquals(LOT_SIZE, buyer.getResourceCount("wood"));
    }

    @Test
    void overInsertCapsAtContractQuantityAndCompletes() {
        SellContract sc = wonWithCourier(120_000L);

        assertTrue(board.processCourierDelivery(sc.getId(), LOT_SIZE + 10));
        assertEquals(LOT_SIZE, sc.getDeliveredAmount());
        assertTrue(sc.isDeliveryComplete());
        assertTrue(sc.isCompleted());
        assertEquals(LOT_SIZE, buyer.getResourceCount("wood"));
        assertFalse(board.processCourierDelivery(sc.getId(), 1L));
    }

    @Test
    void courierDeliveryDurationHasFloorForNearbyTownsAndScalesForFarTowns() {
        long nearby = ContractBoard.courierDeliveryDurationMillis(20.0, LOT_SIZE);
        assertTrue(nearby >= ContractBoard.MIN_COURIER_DELIVERY_MILLIS + LOT_SIZE * 500L,
                "nearby towns must not get a sub-minute delivery window");

        long far = ContractBoard.courierDeliveryDurationMillis(200.0, LOT_SIZE);
        assertEquals(600_000L, far, "distant towns still use distance * courierDeliveryMinutesPerMeter");
    }
}
