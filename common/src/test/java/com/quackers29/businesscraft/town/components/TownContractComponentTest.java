package com.quackers29.businesscraft.town.components;

import com.quackers29.businesscraft.config.ProductionConfig;
import com.quackers29.businesscraft.config.GeneralConfig;
import com.quackers29.businesscraft.config.ContractConfig;
import com.quackers29.businesscraft.contract.ContractBoard;
import com.quackers29.businesscraft.contract.ContractPricing;
import com.quackers29.businesscraft.contract.SellContract;
import com.quackers29.businesscraft.data.codec.TownCodec;
import com.quackers29.businesscraft.economy.GlobalMarket;
import com.quackers29.businesscraft.testutil.ProductionTestEnv;
import com.quackers29.businesscraft.town.TownManager;
import com.quackers29.businesscraft.util.GameClock;
import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.town.Town;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * T-034: Autonomous Bidding and Sell Contract Creation (Test + Docs Loop).
 *
 * Covers the TownContractComponent (autonomous excess detection, sell contract
 * creation with excessRatio pricing, need-based bidding with courier budget,
 * mutual-exclusion guards, in-transit accounting, and the 3-contract cap).
 *
 * The formulas are covered by ContractPricingTest. Listing and bidding run here end
 * to end on a headless TownManager and ContractBoard with a test clock.
 */
class TownContractComponentTest {

    private static final UUID TOWN_ID = UUID.fromString("44444444-4444-4444-4444-444444444444");
    private static final BlockPos TOWN_POS = new BlockPos(100, 64, 200);
    private static final String TOWN_NAME = "ContractTestTown";

    private Town town;
    private TownContractComponent comp;

    private int savedDefaultPop;
    private double savedAuctionMin;

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @BeforeEach
    void setUp() {
        savedDefaultPop = GeneralConfig.get().defaultStartingPopulation;
        savedAuctionMin = ContractConfig.get().auctionDurationMinutes;

        GeneralConfig.get().defaultStartingPopulation = 10;
        // auction duration left at default; not mutated by these tests

        town = new Town(TOWN_ID, TOWN_POS, TOWN_NAME);
        comp = town.getContracts();
    }

    @AfterEach
    void tearDown() {
        GeneralConfig.get().defaultStartingPopulation = savedDefaultPop;
        ContractConfig.get().auctionDurationMinutes = savedAuctionMin;
    }

    @Test
    void construction_viaTown_succeeds() {
        assertNotNull(comp);
    }

    @Test
    void saveLoad_lastContractCheckTime_roundtrips() {
        // Initial value is 0 (from field initializer)
        CompoundTag tag1 = new CompoundTag();
        TownCodec.writeContracts(comp, tag1);
        // The component only persists this one long
        assertTrue(tag1.contains("lastContractCheckTime"));

        // Load a synthetic value and verify it survives a subsequent save
        CompoundTag loadTag = new CompoundTag();
        loadTag.putLong("lastContractCheckTime", 1234567890123L);
        TownCodec.readContracts(comp, loadTag);

        CompoundTag tag2 = new CompoundTag();
        TownCodec.writeContracts(comp, tag2);
        assertEquals(1234567890123L, tag2.getLong("lastContractCheckTime"));
    }

    @Test
    void getInTransitResourceCount_noManagers_returnsZero() {
        // No TownManager instances registered in this test harness → early null guard
        assertEquals(0L, comp.getInTransitResourceCount("iron"));
        assertEquals(0L, comp.getInTransitResourceCount("food"));
    }

    @Test
    void getInTransitResourceCount_nullResource_returnsZero() {
        assertEquals(0L, comp.getInTransitResourceCount(null));
    }

    // --- listing and bidding on a headless world ---

    private static final class Market implements AutoCloseable {
        final ProductionTestEnv env;
        final long[] now = {1_000_000L};
        final ContractBoard board;
        final Town seller;
        final Town buyer;

        Market(Path dir) {
            env = ProductionTestEnv.install(dir);
            env.loadBundledRegistries();
            GlobalMarket.get().unload();
            GameClock.set(() -> now[0]);
            TownManager.clearInstances();
            TownManager manager = TownManager.createHeadless();
            board = ContractBoard.headless(manager::getTown);
            manager.attachHeadlessContracts(board);
            seller = new Town(UUID.randomUUID(), new BlockPos(0, 64, 0), "Seller");
            buyer = new Town(UUID.randomUUID(), new BlockPos(100, 64, 0), "Buyer");
            for (Town t : new Town[] { seller, buyer }) {
                t.getUpgrades().addFlatModifier("storage_cap_all", 2000f);
                manager.addExistingTown(t);
            }
        }

        SellContract onlyListing() {
            assertEquals(1, board.getContracts().size());
            return (SellContract) board.getContracts().get(0);
        }

        /** The buyer notices the auction, then bids after its one second delay. */
        void buyerBids() {
            buyer.getContracts().tick();
            now[0] += 1_100;
            buyer.getContracts().tick();
        }

        @Override
        public void close() {
            TownManager.clearInstances();
            GameClock.reset();
            GlobalMarket.get().unload();
            env.close();
        }
    }

    @Test
    void autonomousLotsStartSmallAndGrowAfterASale(@TempDir Path dir) {
        try (Market market = new Market(dir)) {
            market.seller.addResource("wood", 2000);
            market.seller.getContracts().tick();
            SellContract first = market.onlyListing();
            assertEquals(ContractPricing.STARTER_LOT_QUANTITY, first.getQuantity());
            assertEquals(ContractPricing.STARTER_LOT_QUANTITY, market.seller.getEscrowResourceCount("wood"));

            market.buyer.addResource("money", 500);
            market.buyerBids();
            first.expireNow();
            market.board.tick(null);
            assertEquals(market.buyer.getId(), first.getWinningTownId());
            first.expireNow(); // nobody takes the courier job
            market.board.tick(null);
            first.expireNow(); // snail mail arrives
            market.board.tick(null);

            market.now[0] += 10_000;
            market.seller.getContracts().tick();
            SellContract second = (SellContract) market.board.getContracts().get(1);
            assertEquals(2 * ContractPricing.STARTER_LOT_QUANTITY, second.getQuantity());
        }
    }

    @Test
    void aBuyerThatCannotMeetTheAskingPriceDoesNotBid(@TempDir Path dir) {
        try (Market market = new Market(dir)) {
            // 64 wood is worth 16 emeralds and the courier fee over 100 blocks is 10: 14 emeralds pay at most 4
            market.seller.addResource("wood", 2000);
            market.seller.getContracts().tick();
            market.buyer.addResource("money", 14);

            market.buyerBids();

            SellContract sc = market.onlyListing();
            assertTrue(sc.getBids().isEmpty(), "economy step 3: the asking price is the least a bid may be");
            assertEquals(14, market.buyer.getResourceCount("money"));
        }
    }

    @Test
    void aBuyerThatCannotCoverTheCourierFeeDoesNotBid(@TempDir Path dir) {
        try (Market market = new Market(dir)) {
            market.seller.addResource("wood", 2000);
            market.seller.getContracts().tick();
            market.buyer.addResource("money", 10);

            market.buyerBids();

            assertTrue(market.onlyListing().getBids().isEmpty());
            assertEquals(10, market.buyer.getResourceCount("money"));
        }
    }

    // --- relisting after unsold auctions ---

    /** Lists, lets the auction end with no bid, and returns how many listings the seller now has open. */
    private static void listAndExpireUnsold(Market market) {
        market.now[0] += 10_000;
        market.seller.getContracts().tick();
        SellContract sc = (SellContract) market.board.getContracts().get(market.board.getContracts().size() - 1);
        sc.expireNow();
        market.board.tick(null);
    }

    @Test
    void aSellerPausesAfterUnsoldAuctionsInARowThenListsAgain(@TempDir Path dir) {
        try (Market market = new Market(dir)) {
            ContractConfig.get().relistMaxFailures = 3;
            ContractConfig.get().relistPauseMinutes = 20.0;
            market.seller.addResource("wood", 2000);
            for (int i = 0; i < 3; i++) {
                listAndExpireUnsold(market);
            }
            assertTrue(market.seller.getContracts().isRelistPaused("wood"));
            int before = market.board.getContracts().size();

            market.now[0] += 10_000;
            market.seller.getContracts().tick();
            assertEquals(before, market.board.getContracts().size(), "paused: no new listing");

            market.now[0] += 20 * 60_000L;
            market.seller.getContracts().tick();
            assertFalse(market.seller.getContracts().isRelistPaused("wood"));
            assertEquals(before + 1, market.board.getContracts().size(), "pause over: lists again");
        }
    }

    @Test
    void consecutiveRelistPausesDoubleAndResetOnSale(@TempDir Path dir) {
        try (Market market = new Market(dir)) {
            ContractConfig.get().relistMaxFailures = 3;
            ContractConfig.get().relistPauseMinutes = 20.0;
            TownContractComponent seller = market.seller.getContracts();

            // 1st pause: 20m
            for (int i = 0; i < 3; i++) {
                seller.recordAuctionResult("stone", false);
            }
            assertEquals(market.now[0] + 20 * 60_000L, seller.getRelistPausedUntil().get("stone"));

            // 2nd pause without a sale: 40m
            market.now[0] += 20 * 60_000L;
            assertFalse(seller.isRelistPaused("stone"));
            for (int i = 0; i < 3; i++) {
                seller.recordAuctionResult("stone", false);
            }
            assertEquals(market.now[0] + 40 * 60_000L, seller.getRelistPausedUntil().get("stone"));

            // A sale resets backoff back to 20m
            seller.recordAuctionResult("stone", true);
            for (int i = 0; i < 3; i++) {
                seller.recordAuctionResult("stone", false);
            }
            assertEquals(market.now[0] + 20 * 60_000L, seller.getRelistPausedUntil().get("stone"));
        }
    }

    @Test
    void aSaleClearsTheUnsoldCount(@TempDir Path dir) {
        try (Market market = new Market(dir)) {
            comp.recordAuctionResult("wood", false);
            comp.recordAuctionResult("wood", false);
            comp.recordAuctionResult("wood", true);
            comp.recordAuctionResult("wood", false);
            comp.recordAuctionResult("wood", false);
            assertFalse(comp.isRelistPaused("wood"));
            assertEquals(2, comp.getUnsoldInRow().get("wood"));
        }
    }

    @Test
    void zeroFailuresNeverPauses() {
        int saved = ContractConfig.get().relistMaxFailures;
        try {
            ContractConfig.get().relistMaxFailures = 0;
            for (int i = 0; i < 10; i++) {
                comp.recordAuctionResult("food", false);
            }
            assertFalse(comp.isRelistPaused("food"));
        } finally {
            ContractConfig.get().relistMaxFailures = saved;
        }
    }

    @Test
    void relistCountsAndPausesSurviveASave() {
        int saved = ContractConfig.get().relistMaxFailures;
        try {
            ContractConfig.get().relistMaxFailures = 2;
            comp.recordAuctionResult("food", false);
            comp.recordAuctionResult("food", false);
            comp.recordAuctionResult("wood", false);
            CompoundTag tag = new CompoundTag();
            TownCodec.writeContracts(comp, tag);

            Town other = new Town(UUID.randomUUID(), TOWN_POS, "Other");
            TownCodec.readContracts(other.getContracts(), tag);
            assertEquals(comp.getRelistPausedUntil(), other.getContracts().getRelistPausedUntil());
            assertEquals(comp.getUnsoldInRow(), other.getContracts().getUnsoldInRow());
            assertTrue(other.getContracts().getRelistPausedUntil().containsKey("food"));
            assertEquals(1, other.getContracts().getUnsoldInRow().get("wood"));
        } finally {
            ContractConfig.get().relistMaxFailures = saved;
        }
    }

    @Test
    void aWonAuctionWaitingForItsCourierIsNoLongerOnSale(@TempDir Path dir) {
        try (Market market = new Market(dir)) {
            SellContract sc = new SellContract(market.seller.getId(), "Seller", 60_000L, "wood", 10, 1.0f);
            market.board.addContract(sc);
            assertTrue(market.buyer.getContracts().isOnSaleElsewhere("wood"));
            assertFalse(market.seller.getContracts().isOnSaleElsewhere("wood"), "its own auction");
            assertTrue(market.seller.getContracts().isListingForSale("wood"));

            // Won: the expiry moves on for courier acceptance, but nobody can buy it any more
            sc.setWinningTown(market.buyer.getId(), "Buyer");
            sc.extendExpiry(600_000L);
            assertFalse(sc.isExpired());
            assertFalse(market.buyer.getContracts().isOnSaleElsewhere("wood"));
            assertFalse(market.seller.getContracts().isListingForSale("wood"));
        }
    }
}
