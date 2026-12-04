package com.quackers29.businesscraft.client.network;

import com.quackers29.businesscraft.api.ClientHelper;
import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.network.BCPacket;
import com.quackers29.businesscraft.network.ClientPacketDispatcher;
import com.quackers29.businesscraft.network.CommonPackets;
import com.quackers29.businesscraft.network.PacketContext;
import com.quackers29.businesscraft.network.PacketDescriptor;
import com.quackers29.businesscraft.network.packets.storage.BufferSlotStorageResponsePacket;
import com.quackers29.businesscraft.network.packets.storage.PaymentBoardResponsePacket;
import com.quackers29.businesscraft.network.packets.ui.ClientMarketGraphCache;
import com.quackers29.businesscraft.network.packets.ui.ClientTownMapCache;
import com.quackers29.businesscraft.network.packets.ui.MarketGraphCatalogPacket;
import com.quackers29.businesscraft.network.packets.ui.MarketGraphSeriesPacket;
import com.quackers29.businesscraft.network.packets.ui.TownMapDataResponsePacket;
import com.quackers29.businesscraft.network.packets.ui.TownPlatformDataResponsePacket;
import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.town.data.SlotBasedStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/** The client reactions that go through {@link ClientHelper}, with no screen open and no world. */
class ClientPacketHandlerTest {
    private static final UUID TOWN = UUID.fromString("55555555-5555-5555-5555-555555555555");

    private ClientHelper savedClient;
    private final List<String> calls = new ArrayList<>();

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @BeforeEach
    void setUp() {
        savedClient = PlatformAccess.client;
        PlatformAccess.client = (ClientHelper) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] { ClientHelper.class }, (proxy, method, args) -> {
                    calls.add(method.getName());
                    if (method.getName().equals("executeOnClientThread")) {
                        ((Runnable) args[0]).run();
                    }
                    return method.getReturnType() == boolean.class ? false : null;
                });
        ClientTownMapCache.getInstance().clear();
    }

    @AfterEach
    void tearDown() {
        PlatformAccess.client = savedClient;
        ClientPacketDispatcher.setHandler(null);
        ClientTownMapCache.getInstance().clear();
    }

    @Test
    void storageRepliesAreAppliedOnTheClientThreadAndIgnoredWithoutTheirScreen() {
        ClientPacketHandler.handle(new BufferSlotStorageResponsePacket(new SlotBasedStorage(1)));
        ClientPacketHandler.handle(new PaymentBoardResponsePacket(List.of()));

        assertEquals(2, calls.stream().filter("executeOnClientThread"::equals).count());
        assertEquals(2, calls.stream().filter("getCurrentScreen"::equals).count());
    }

    @Test
    void mapAndPlatformRepliesFillTheClientCacheEvenWithNoScreenOrLevel() {
        TownMapDataResponsePacket map = new TownMapDataResponsePacket();
        map.addTown(TOWN, "Mapton", new BlockPos(1, 2, 3), 7, 1);
        ClientPacketHandler.handle(map);
        ClientPacketHandler.handle(new TownPlatformDataResponsePacket(TOWN));

        assertNotNull(ClientTownMapCache.getInstance().getTown(TOWN));
        assertNotNull(ClientTownMapCache.getInstance().getTownPlatformData(TOWN));
    }

    @Test
    void registeringInstallsTheHandlerBehindTheDispatcher() {
        BCPacket packet = new PaymentBoardResponsePacket(List.of());
        ClientPacketDispatcher.dispatch(packet);
        assertEquals(List.of(), calls, "nothing installed, as on a dedicated server");

        ClientPacketHandler.register();
        ClientPacketDispatcher.dispatch(packet);

        assertEquals(List.of("executeOnClientThread", "getCurrentScreen"), calls);
    }

    /** Packets with client reactions must reach them through the dispatcher, never by direct class use. */
    @Test
    void screenBoundRepliesGoThroughTheDispatcher() {
        List<BCPacket> seen = new ArrayList<>();
        ClientPacketDispatcher.setHandler(seen::add);
        List<BCPacket> packets = List.of(new BufferSlotStorageResponsePacket(new SlotBasedStorage(1)),
                new PaymentBoardResponsePacket(List.of()),
                new TownMapDataResponsePacket(),
                new TownPlatformDataResponsePacket(TOWN),
                new MarketGraphCatalogPacket(BlockPos.ZERO, "Oakville", "Emerald", 1000L, List.of()),
                new MarketGraphSeriesPacket(BlockPos.ZERO, "wood", 1000L, false, 0.25f, 0.25f,
                        new long[0], new float[0], new long[0], new float[0]));

        for (BCPacket packet : packets) {
            @SuppressWarnings("unchecked")
            PacketDescriptor<BCPacket> descriptor = (PacketDescriptor<BCPacket>) CommonPackets.descriptorFor(packet);
            descriptor.handler().accept(packet, new PacketContext() {
                @Override
                public ServerPlayer sender() {
                    return null;
                }

                @Override
                public PacketDescriptor.Direction direction() {
                    return PacketDescriptor.Direction.S2C;
                }

                @Override
                public void enqueueWork(Runnable work) {
                    work.run();
                }
            });
        }

        assertEquals(packets, seen);
    }
}
