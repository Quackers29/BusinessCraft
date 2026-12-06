package com.quackers29.businesscraft.town.components;

import com.quackers29.businesscraft.config.ContractConfig;
import com.quackers29.businesscraft.config.EconomyConfig;
import com.quackers29.businesscraft.config.ProductionConfig;
import com.quackers29.businesscraft.contract.ContractBoard;
import com.quackers29.businesscraft.contract.ContractPricing;
import com.quackers29.businesscraft.contract.SellContract;
import com.quackers29.businesscraft.data.codec.TownCodec;
import com.quackers29.businesscraft.economy.GlobalMarket;
import com.quackers29.businesscraft.production.ProductionRegistry;
import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.testutil.ProductionTestEnv;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.TownManager;
import com.quackers29.businesscraft.town.service.TownCostService;
import com.quackers29.businesscraft.util.GameClock;
import com.quackers29.businesscraft.world.BiomeEffects;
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
 * Economy step 3: the shadow wage, a town's own cost of making a resource, the seller floor and relist price
 * drop, and make-or-buy bids that never go above the bidder's own cost or below the asking price.
 */
class MakeOrBuyTest {
    private static final String HEADER =
            "prod_id,display_name,base_cycle_time_minutes,inputs,conditions,outputs,group,max_batches\n";
    /** Six coarse steps per cycle. */
    private static final String SIX = "0.1";
    private static final String RECIPES = "farm,Farm," + SIX + ",wu:1,,food:8,farming,5\n"
            + "cut,Cut," + SIX + ",wu:1,,wood:8,woodcutting,5\n"
            + "mill,Mill," + SIX + ",wu:2;wood:4;money:1,,planks:4,crafting,5\n";

    @TempDir
    Path tempDir;

    private ProductionTestEnv env;
    private Town town;
    private TownProductionComponent comp;

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @BeforeEach
    void setUp() throws Exception {
        env = ProductionTestEnv.install(tempDir);
        env.loadBundledItems();
        GlobalMarket.get().unload();
        ProductionConfig.get().minPopForUpkeep = 0;
        ProductionConfig.get().labourAllocation = true;
        ProductionConfig.get().labourReservePercent = 0;
        EconomyConfig.get().reserveFloorLow = 100;
        EconomyConfig.get().reserveFloorHigh = 300;
        EconomyConfig.get().wage = 0.1;
        EconomyConfig.get().maxWage = 10.0;
        EconomyConfig.get().wageSmoothing = 1.0;
        ContractConfig.get().relistPriceDrop = 0.1;
        recipes(RECIPES);
        town = new Town(UUID.fromString("77777777-7777-7777-7777-777777777777"), new BlockPos(0, 64, 0), "Maker");
        comp = town.getProduction();
        town.getUpgrades().addFlatModifier("storage_cap_all", 5000f);
        town.getUpgrades().addFlatModifier("wu_cap", 100f);
    }

    @AfterEach
    void tearDown() {
        GlobalMarket.get().unload();
        env.close();
    }

    private void recipes(String rows) throws Exception {
        env.writeCsv("productions.csv", HEADER + rows);
        ProductionRegistry.load();
    }

    private void unlock(Town t, String... ids) {
        for (String id : ids) {
            t.getUpgrades().addFlatModifier(id, 1f);
        }
    }

    private void tick(int steps) {
        for (int i = 0; i < steps * CoarseStep.TICKS; i++) {
            comp.tick();
        }
    }

    // --- shadow wage ---

    @Test
    void theShadowWageStartsAtTheWageFloor() {
        assertTrue(Double.isNaN(comp.getStoredShadowWage()));
        assertEquals(0.1, comp.getShadowWage(), 1e-9);
    }

    @Test
    void theShadowWageFollowsTheLastRecipeGivenLabour() {
        unlock(town, "farm");
        town.addWorkUnits(50);
        double farmValue = comp.valuePerWorkUnit(ProductionRegistry.get("farm"));
        assertTrue(farmValue > 0.1 && farmValue < 10.0, "value per work unit " + farmValue);

        tick(6);

        assertEquals(farmValue, comp.getShadowWage(), 1e-6, "smoothing 1: the margin itself");
    }

    @Test
    void theShadowWageMovesBySmoothing() {
        EconomyConfig.get().wageSmoothing = 0.5;
        unlock(town, "farm");
        town.addWorkUnits(50);
        double farmValue = comp.valuePerWorkUnit(ProductionRegistry.get("farm"));

        tick(6);

        assertEquals(0.1 + (farmValue - 0.1) * 0.5, comp.getShadowWage(), 1e-6);
    }

    @Test
    void idleLabourPullsTheWageToTheFloor() {
        EconomyConfig.get().wageSmoothing = 0.5;
        unlock(town, "farm");
        town.addResource("food", 400); // above its sell target: stocked, no labour wanted
        town.addWorkUnits(100); // at the cap
        comp.restoreShadowWage(5.0);

        tick(1);

        assertEquals(5.0 + (0.1 - 5.0) * 0.5, comp.getShadowWage(), 1e-6);
    }

    @Test
    void theShadowWageStaysWithinItsLimits() {
        EconomyConfig.get().maxWage = 0.5;
        unlock(town, "farm");
        town.addWorkUnits(50);

        tick(6);

        assertEquals(0.5, comp.getShadowWage(), 1e-9);
        comp.restoreShadowWage(0.01);
        assertEquals(0.1, comp.getShadowWage(), 1e-9, "never below the floor");
    }

    @Test
    void theShadowWageIsSaved() {
        comp.restoreShadowWage(2.5);

        Town copy = TownCodec.read(TownCodec.write(town));

        assertEquals(2.5, copy.getProduction().getStoredShadowWage(), 1e-9);
    }

    // --- own cost ---

    @Test
    void ownCostCountsLabourMoneyAndInputsMadeHere() {
        unlock(town, "cut", "mill");
        TownCostService costs = town.getCosts();

        assertEquals(0.1 / 8, costs.unitCost("wood"), 1e-9);
        assertEquals((2 * 0.1 + 1 + 4 * (0.1 / 8)) / 4, costs.unitCost("planks"), 1e-9);
    }

    @Test
    void anInputTheTownCannotMakeIsPricedAtTheMarket() {
        unlock(town, "mill");

        double wood = TownCostService.marketPrice("wood");
        assertEquals((2 * 0.1 + 1 + 4 * wood) / 4, town.getCosts().unitCost("planks"), 1e-6);
    }

    @Test
    void aTownWithNoRecipeForAResourceHasNoOwnCost() {
        unlock(town, "cut");

        assertFalse(town.getCosts().canMake("planks"));
        assertTrue(Double.isNaN(town.getCosts().unitCost("planks")));
        assertEquals(Double.POSITIVE_INFINITY, town.getContracts().bidCeiling("planks", 10));
        assertEquals(0.0, town.getContracts().sellerFloor("planks"));
    }

    @Test
    void biomeFactorsChangeTheCost() throws Exception {
        env.writeCsv("biomes.csv", "biome_ids,display_name,effects\nminecraft:plains,Plains,input:#woodcutting:wu:0.5\n");
        BiomeEffects.load();
        town.setBiome("minecraft:plains");
        unlock(town, "cut");

        assertEquals(0.5 * 0.1 / 8, town.getCosts().unitCost("wood"), 1e-9);
    }

    @Test
    void theShadowWagePricesLabour() {
        unlock(town, "cut");
        comp.restoreShadowWage(4.0);

        assertEquals(4.0 / 8, town.getCosts().unitCost("wood"), 1e-9);
    }

    @Test
    void aRecipeLoopEndsAtTheMarketPrice() throws Exception {
        recipes("a,A," + SIX + ",wu:1;wood:1,,planks:1,crafting,1\n"
                + "b,B," + SIX + ",wu:1;planks:1,,wood:1,crafting,1\n");
        unlock(town, "a", "b");

        double planks = town.getCosts().unitCost("planks");
        assertEquals(0.1 + (0.1 + TownCostService.marketPrice("planks")), planks, 1e-6,
                "planks <- wood <- planks: the inner planks is priced at the market");
    }

    // --- asking price ---

    @Test
    void theAskingPriceDropsWithEachUnsoldAuctionDownToTheSellersCost() {
        unlock(town, "cut");
        comp.restoreShadowWage(4.0); // wood costs 0.5 a unit to make here
        TownContractComponent contracts = town.getContracts();

        assertEquals(1.0f, contracts.askingPrice("wood", 1.0f), 1e-6f);
        contracts.recordAuctionResult("wood", false);
        assertEquals(0.9f, contracts.askingPrice("wood", 1.0f), 1e-6f);
        contracts.recordAuctionResult("wood", false);
        assertEquals(0.81f, contracts.askingPrice("wood", 1.0f), 1e-6f);
        for (int i = 0; i < 10; i++) {
            contracts.recordAuctionResult("wood", false);
        }
        assertEquals(0.5f, contracts.askingPrice("wood", 1.0f), 1e-6f, "never below its own cost");

        contracts.recordAuctionResult("wood", true);
        assertEquals(1.0f, contracts.askingPrice("wood", 1.0f), 1e-6f, "a sale resets the drop");
    }

    @Test
    void thePriceDropIsSaved() {
        town.getContracts().recordAuctionResult("wood", false);
        town.getContracts().recordAuctionResult("wood", false);
        CompoundTag tag = new CompoundTag();
        TownCodec.writeContracts(town.getContracts(), tag);

        Town other = new Town(UUID.randomUUID(), new BlockPos(0, 64, 0), "Other");
        TownCodec.readContracts(other.getContracts(), tag);

        assertEquals(2, other.getContracts().getUnsoldSinceSale().get("wood"));
    }

    // --- bids ---

    @Test
    void aBidStaysBetweenTheAskingTotalAndTheBiddersOwnCost() {
        // Opening bid on a lot worth 100 lands inside [ask 90, own cost 110]
        int open = ContractPricing.bid(100f, 0f, false, 0f, 0, 10_000, 0f, 90, 110);
        assertTrue(open >= 90 && open <= 110, "opening " + open);
        // A low opening is lifted to the asking total
        assertEquals(95, ContractPricing.bid(100f, 0f, false, 0f, 0, 10_000, -0.5f, 95, 200));
        // A raise above the own cost is not made
        assertEquals(0, ContractPricing.bid(100f, 1f, false, 109f, 0, 10_000, 0f, 90, 110));
        // Own cost below the ask: no bid at all
        assertEquals(0, ContractPricing.bid(100f, 1f, false, 0f, 0, 10_000, 0f, 90, 80));
    }

    // --- make or buy, end to end ---

    private static final class Market implements AutoCloseable {
        final long[] now = {1_000_000L};
        final ContractBoard board;
        final Town seller;
        final Town buyer;

        Market() {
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
            seller.addResource("wood", 2000);
            seller.getContracts().tick();
            buyer.addResource("money", 500);
        }

        /** The seller's auction (a buyer above its sell target lists its own as well). */
        SellContract listing() {
            return board.getContracts().stream()
                    .filter(c -> c instanceof SellContract && c.getIssuerTownId().equals(seller.getId()))
                    .map(SellContract.class::cast).findFirst().orElseThrow();
        }

        void buyerBids() {
            buyer.getContracts().tick();
            now[0] += 1_100;
            buyer.getContracts().tick();
        }

        @Override
        public void close() {
            TownManager.clearInstances();
            GameClock.reset();
        }
    }

    @Test
    void aTownStockedEnoughBuysWhenBuyingIsCheaperThanMaking() {
        try (Market market = new Market()) {
            unlock(market.buyer, "cut");
            market.buyer.addResource("wood", 200); // between its buy (100) and sell (300) targets
            market.buyer.getProduction().restoreShadowWage(10.0); // wood costs 1.25 a unit to make there

            market.buyerBids();

            SellContract sc = market.listing();
            assertEquals(market.buyer.getId(), sc.getHighestBidder());
            double ask = (double) sc.getPricePerUnit() * sc.getQuantity();
            assertTrue(sc.getHighestBid() >= Math.ceil(ask - 1e-4), "bid " + sc.getHighestBid() + " ask " + ask);
            assertTrue(sc.getHighestBid() <= 1.25 * sc.getQuantity());
        }
    }

    @Test
    void aTownThatMakesItCheaplyDoesNotBuyEvenWhenShort() {
        try (Market market = new Market()) {
            unlock(market.buyer, "cut"); // wood costs 0.0125 a unit at the wage floor

            market.buyerBids();

            assertTrue(market.listing().getBids().isEmpty());
        }
    }

    @Test
    void aTownThatCannotMakeItStillBuysWhenShort() {
        try (Market market = new Market()) {
            market.buyerBids();

            assertEquals(market.buyer.getId(), market.listing().getHighestBidder());
        }
    }

    @Test
    void aTownAboveItsSellTargetNeverBuys() {
        try (Market market = new Market()) {
            unlock(market.buyer, "cut");
            market.buyer.addResource("wood", 400);
            market.buyer.getProduction().restoreShadowWage(10.0);

            market.buyerBids();

            assertTrue(market.listing().getBids().isEmpty());
        }
    }
}
