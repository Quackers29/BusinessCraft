package com.quackers29.businesscraft.contract;

import com.quackers29.businesscraft.config.ContractConfig;
import com.quackers29.businesscraft.config.EconomyConfig;
import com.quackers29.businesscraft.data.codec.MarketCodec;
import com.quackers29.businesscraft.economy.GlobalMarket;
import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.testutil.ProductionTestEnv;
import com.quackers29.businesscraft.testutil.RegistryFields;
import com.quackers29.businesscraft.testutil.StatefulWalk;
import com.quackers29.businesscraft.testutil.WalkCampaign;
import com.quackers29.businesscraft.util.GameClock;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.LongSupplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Lots that share one buyer's stock and escrow. See "Several lots for one buyer" in tools/contract-testing.md. */
class SharedInventoryWalkTest {
    private final WalkCampaign campaign = new WalkCampaign("shared-inventory", SharedInventoryWalk::new);
    private final ContractConfig contracts = ContractConfig.get();
    private final EconomyConfig economy = EconomyConfig.get();
    private final LongSupplier clock = RegistryFields.get(GameClock.class, "source");
    private final CompoundTag market = new CompoundTag();
    private Runnable marketCallback;
    private ProductionTestEnv env;

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @BeforeEach
    void setup(@TempDir Path root) throws IOException, ReflectiveOperationException {
        var callback = GlobalMarket.class.getDeclaredField("dirtyCallback");
        callback.setAccessible(true);
        marketCallback = (Runnable) callback.get(GlobalMarket.get());
        MarketCodec.write(GlobalMarket.get(), market);
        GameClock.set(() -> ContractWalk.NOW);
        ContractConfig.use(new ContractConfig());
        ContractConfig.get().courierBlocksPerEmerald = 10;
        EconomyConfig.use(new EconomyConfig());
        // Long walks must not push unclaimed rewards off the board. Eviction has its own test.
        EconomyConfig.get().paymentBoardMaxRewards = 100_000;
        env = ProductionTestEnv.install(root);
        env.writeCsv("items.csv", "item_id,display_name,mc_item_id,equivalents,base_price\n"
                + "iron,Iron,minecraft:iron_ingot,,1\nmoney,Money,minecraft:emerald,,1\n");
        env.loadBundledItems();
    }

    @AfterEach
    void close() {
        env.close();
        ContractConfig.use(contracts);
        EconomyConfig.use(economy);
        GameClock.set(clock);
        MarketCodec.read(GlobalMarket.get(), market);
        GlobalMarket.get().setDirtyCallback(marketCallback);
    }

    @Test
    void campaign() throws IOException {
        campaign.run(List.of("OPEN.sell.SOLD", "OPEN.cancel.CANCELLED", "COURIER.drop.COURIER", "COURIER.drop.PAID",
                "COURIER.expire.MAIL", "MAIL.expire.DONE", "MAIL.drop.MAIL", "DONE.drop.DONE",
                "INCOMING_2.reload.INCOMING_2", "INCOMING_2.clear.INCOMING_0"));
    }

    /** The quest's own numbers: 20 and 12 iron for one buyer. */
    @Test
    void refusedActionsStillHaveTransitionWitnesses() {
        assertNull(campaign.replay("sell:1 assign:2 cancel:1 drop:1:2 expire:2 list:1:5 assign:1"));
    }

    @Test
    void incomingIronFollowsBothLots() {
        assertIncoming(List.of(0L, 0L, 20L, 32L, 32L, 25L, 25L, 25L, 13L, 13L, 13L, 0L, 0L),
                "list:1:20 list:2:12 sell:1 sell:2 assign:1 drop:1:7 reload assign:2 drop:2:12 expire:1 drop:1:13 expire:1 drop:1:13");
    }

    @Test
    void settlingInTheOtherOrderEndsTheSame() {
        assertIncoming(List.of(0L, 0L, 12L, 32L, 32L, 25L, 25L, 12L, 12L, 12L, 12L, 0L, 0L),
                "list:1:20 list:2:12 sell:2 sell:1 assign:1 drop:1:7 reload drop:1:13 drop:1:1 expire:2 drop:2:12 expire:2 drop:2:12");
    }

    @Test
    void aLotCancelledBeforeSaleLeavesTheOtherAlone() {
        assertIncoming(List.of(0L, 0L, 0L, 12L, 12L, 12L, 12L, 0L, 0L),
                "list:1:20 list:2:12 cancel:1 sell:2 assign:2 reload drop:1:7 drop:2:12 tick");
    }

    @Test
    void clearingTheBoardDeliversEachLotOnce() {
        assertIncoming(List.of(0L, 0L, 0L, 20L, 32L, 32L, 25L, 0L, 0L),
                "list:1:20 list:2:12 list:3:5 sell:1 sell:2 assign:1 drop:1:7 clear drop:1:13");
    }

    private void assertIncoming(List<Long> expected, String trace) {
        assertNull(campaign.replay(trace), trace);
        var machine = new SharedInventoryWalk(ignored -> {});
        List<Long> seen = new ArrayList<>();
        long bought = 0;
        for (String action : trace.split(" ")) {
            machine.apply(action);
            seen.add(machine.incoming());
            bought = Math.max(bought, machine.incoming() + machine.stock());
        }
        assertEquals(expected, seen);
        assertEquals(bought, machine.stock(), "everything bought has arrived");
    }

    /** A disposable copy whose deliveries are booked on the first lot that still accepts them. */
    private static SharedInventoryWalk bookingOnTheWrongLot() {
        return new SharedInventoryWalk(ignored -> {}) {
            @Override
            boolean deliver(ContractBoard board, UUID contract, int amount) {
                for (Contract other : List.copyOf(board.getContracts())) {
                    if (board.processCourierDelivery(other.getId(), amount)) return true;
                }
                return false;
            }
        };
    }

    @Test
    void aDeliveryBookedOnTheWrongLotIsFoundAndReduced() {
        var failure = StatefulWalk.generate(SharedInventoryWalkTest::bookingOnTheWrongLot, 29, WalkCampaign.STEPS,
                WalkCampaign.BUDGET);

        assertNotNull(failure);
        assertTrue(failure.repeatable());
        assertTrue(failure.reduced().size() <= 7, () -> failure.reduced().toString());
        assertNotNull(StatefulWalk.replay(SharedInventoryWalkTest::bookingOnTheWrongLot, failure.reduced(), 0));
        assertNull(campaign.replay(String.join(" ", failure.reduced())), "the real code passes the same trace");
        System.out.println("SHARED_FAULT seed=29 after=" + failure.original().size() + " rule=" + failure.rule()
                + " reduced=" + String.join(" ", failure.reduced()) + " detail=" + failure.detail());
    }
}
