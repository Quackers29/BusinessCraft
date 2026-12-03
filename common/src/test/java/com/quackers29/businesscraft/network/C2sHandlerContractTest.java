package com.quackers29.businesscraft.network;

import com.quackers29.businesscraft.network.packets.storage.BuyResourcePacket;
import com.quackers29.businesscraft.config.EconomyConfig;
import com.quackers29.businesscraft.config.ContractConfig;
import com.quackers29.businesscraft.api.NetworkMessages;
import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.network.packets.debug.RequestTownDataPacket;
import com.quackers29.businesscraft.network.packets.debug.TownDataResponsePacket;
import com.quackers29.businesscraft.network.packets.storage.TradeResourcePacket;
import com.quackers29.businesscraft.network.packets.town.SetTownNamePacket;
import com.quackers29.businesscraft.testutil.BareWorld;
import com.quackers29.businesscraft.testutil.McBootstrap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Runs every client-to-server {@code handle()} against a player standing in a world where no chunk
 * is loaded. No handler may act off the network thread, throw, load a chunk or send anything.
 */
class C2sHandlerContractTest {
    private NetworkMessages savedMessages;
    private boolean savedContracts;
    private boolean savedTrading;
    private final List<Object[]> sent = new ArrayList<>();

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @BeforeEach
    void setUp() {
        savedMessages = PlatformAccess.networkMessages;
        savedContracts = ContractConfig.get().enabled;
        savedTrading = EconomyConfig.get().tradingEnabled;
        ContractConfig.get().enabled = true;
        EconomyConfig.get().tradingEnabled = true;
        PlatformAccess.networkMessages = (NetworkMessages) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] { NetworkMessages.class }, (proxy, method, args) -> {
                    sent.add(args);
                    return null;
                });
    }

    @AfterEach
    void restore() {
        PlatformAccess.networkMessages = savedMessages;
        ContractConfig.get().enabled = savedContracts;
        EconomyConfig.get().tradingEnabled = savedTrading;
    }

    /** Handlers that read saved data directly and so need a real level behind the player. */
    private static final List<String> NEEDS_SAVED_DATA =
            List.of("request_contract_list", "request_contract_detail", "leaderboard_data_request");

    private static final class QueuedContext implements PacketContext {
        private final ServerPlayer sender;
        final List<Runnable> queued = new ArrayList<>();

        QueuedContext(ServerPlayer sender) {
            this.sender = sender;
        }

        @Override
        public ServerPlayer sender() {
            return sender;
        }

        @Override
        public PacketDescriptor.Direction direction() {
            return PacketDescriptor.Direction.C2S;
        }

        @Override
        public void enqueueWork(Runnable work) {
            queued.add(work);
        }
    }

    @SuppressWarnings("unchecked")
    private static <T extends BCPacket> void handle(PacketDescriptor<T> descriptor, PacketContext context) {
        T packet = (T) PacketCodecRoundTripTest.buildSamples().get(descriptor.type()).factory().get();
        descriptor.handler().accept(packet, context);
    }

    private static List<PacketDescriptor<?>> c2s() {
        return CommonPackets.ALL.stream()
                .filter(d -> d.direction() == PacketDescriptor.Direction.C2S)
                .toList();
    }

    @Test
    void everyHandlerDefersToTheMainThreadAndIgnoresAMissingSender() {
        List<String> failures = new ArrayList<>();
        for (PacketDescriptor<?> descriptor : c2s()) {
            QueuedContext context = new QueuedContext(null);
            try {
                handle(descriptor, context);
                if (context.queued.isEmpty()) {
                    failures.add(descriptor.id() + " did not enqueue its work");
                }
                context.queued.forEach(Runnable::run);
            } catch (Throwable t) {
                failures.add(descriptor.id() + ": " + t);
            }
        }
        assertEquals(List.of(), failures);
        assertTrue(sent.isEmpty());
    }

    @Test
    void noHandlerActsOnAnUnloadedChunkOrWithoutAnOpenMenu() {
        List<String> failures = new ArrayList<>();
        for (PacketDescriptor<?> descriptor : c2s()) {
            if (NEEDS_SAVED_DATA.contains(descriptor.id().getPath())) {
                continue;
            }
            QueuedContext context = new QueuedContext(BareWorld.player(BareWorld.level(null)));
            try {
                handle(descriptor, context);
                context.queued.forEach(Runnable::run);
            } catch (Throwable t) {
                StackTraceElement at = t.getStackTrace().length > 0 ? t.getStackTrace()[0] : null;
                failures.add(descriptor.id().getPath() + ": " + t + " at " + at);
            }
        }
        assertEquals(List.of(), failures);
        assertTrue(sent.isEmpty(), "nothing may be sent back");
    }

    private static BCPacket sample(Class<?> type) {
        return (BCPacket) PacketCodecRoundTripTest.buildSamples().get(type).factory().get();
    }

    private static void run(BCPacket packet, ServerPlayer player) {
        @SuppressWarnings("unchecked")
        PacketDescriptor<BCPacket> descriptor = (PacketDescriptor<BCPacket>) CommonPackets.descriptorFor(packet);
        QueuedContext context = new QueuedContext(player);
        descriptor.handler().accept(packet, context);
        context.queued.forEach(Runnable::run);
    }

    @Test
    void townDebugDataGoesOnlyToPlayersAtTheAdminLevel() {
        BareWorld.BarePlayer player = BareWorld.player(BareWorld.level(null));
        player.permissionLevel = ServerPacketGuards.adminPermissionLevel() - 1;
        run(sample(RequestTownDataPacket.class), player);
        assertTrue(sent.isEmpty());

        player.permissionLevel = ServerPacketGuards.adminPermissionLevel();
        run(sample(RequestTownDataPacket.class), player);
        assertEquals(1, sent.size());
        assertTrue(sent.get(0)[0] instanceof TownDataResponsePacket);
    }

    @Test
    void aTradeOnAServerWithTradingOffIsRefusedWithAMessage() {
        EconomyConfig.get().tradingEnabled = false;
        BareWorld.BarePlayer player = BareWorld.player(BareWorld.level(null));

        run(new TradeResourcePacket(BlockPos.ZERO, new ItemStack(Items.BREAD, 1), 0), player);

        assertEquals(List.of("Trading is disabled on this server."), player.messages);
        assertTrue(sent.isEmpty());
    }

    @Test
    void aPurchaseOnAServerWithTradingOffIsRefusedWithAMessage() {
        EconomyConfig.get().tradingEnabled = false;
        BareWorld.BarePlayer player = BareWorld.player(BareWorld.level(null));

        run(new BuyResourcePacket(BlockPos.ZERO, "minecraft:bread", 1), player);

        assertEquals(List.of("Trading is disabled on this server."), player.messages);
        assertTrue(sent.isEmpty());
    }

    @Test
    void renamingATownInAnUnloadedChunkOnlyAsksWhetherItIsLoaded() {
        BareWorld.BareLevel level = BareWorld.level(null);

        run(new SetTownNamePacket(new BlockPos(3, 64, 3), "Elsewhere"), BareWorld.player(level));

        assertEquals(List.of(new BlockPos(3, 64, 3)), level.chunkQueries);
        assertTrue(sent.isEmpty());
    }
}
