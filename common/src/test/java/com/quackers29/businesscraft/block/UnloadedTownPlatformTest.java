package com.quackers29.businesscraft.block;

import com.quackers29.businesscraft.mc.McCoords;
import com.quackers29.businesscraft.api.NetworkMessages;
import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.block.entity.PlatformInterfaceEntity;
import com.quackers29.businesscraft.network.PacketContext;
import com.quackers29.businesscraft.network.PacketDescriptor;
import com.quackers29.businesscraft.network.packets.ui.RequestTownPlatformDataPacket;
import com.quackers29.businesscraft.network.packets.ui.TownPlatformDataResponsePacket;
import com.quackers29.businesscraft.platform.PlatformPlacement;
import com.quackers29.businesscraft.testutil.BareWorld;
import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.testutil.RegistryFields;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.TownLifecycleHooks;
import com.quackers29.businesscraft.town.TownManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** MA.1: platform work for a town whose Town Centre chunk is not loaded, without loading it. */
class UnloadedTownPlatformTest {
    private static final BlockPos CENTRE = new BlockPos(1000, 64, 1000);
    private static final BlockPos KIOSK = new BlockPos(1006, 64, 1000);

    private final List<Object> sent = new ArrayList<>();
    private NetworkMessages savedMessages;
    private BareWorld.BareLevel level;
    private Town town;
    private UUID platformId;

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @BeforeEach
    void setUp() {
        savedMessages = PlatformAccess.networkMessages;
        PlatformAccess.networkMessages = (NetworkMessages) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] { NetworkMessages.class }, (proxy, method, args) -> {
                    sent.add(args[0]);
                    return null;
                });
        level = BareWorld.level(null);
        TownManager manager = TownManager.createHeadless();
        RegistryFields.<Map<ServerLevel, TownManager>>get(TownManager.class, "INSTANCES").put(level, manager);
        town = new Town(UUID.randomUUID(), CENTRE, "Faraway");
        manager.addExistingTown(town);
        platformId = town.getPlatformManager().addInterfacePlatform(KIOSK);
    }

    @AfterEach
    void tearDown() {
        TownManager.clearInstances();
        PlatformAccess.networkMessages = savedMessages;
    }

    @Test
    void platformDataIsServedForAnUnloadedTown() {
        ServerPlayer player = BareWorld.player(level);
        List<Runnable> queued = new ArrayList<>();
        new RequestTownPlatformDataPacket(town.getId()).handle(new PacketContext() {
            @Override
            public ServerPlayer sender() {
                return player;
            }

            @Override
            public PacketDescriptor.Direction direction() {
                return PacketDescriptor.Direction.C2S;
            }

            @Override
            public void enqueueWork(Runnable work) {
                queued.add(work);
            }
        });
        queued.forEach(Runnable::run);

        assertEquals(1, sent.size());
        TownPlatformDataResponsePacket response = (TownPlatformDataResponsePacket) sent.get(0);
        assertEquals("Faraway", response.getTownInfo().name);
        assertEquals(KIOSK, response.getPlatforms().get(platformId).interfacePos);
        assertTrue(level.chunkQueries.isEmpty());
    }

    @Test
    void placementSeesAnUnloadedTownsPlatforms() {
        List<PlatformPlacement.TownCandidate> candidates =
                TownLifecycleHooks.platformCandidates(level, KIOSK.offset(1, 0, 0));

        assertEquals(1, candidates.size());
        assertEquals(1, candidates.get(0).platformCount());
        assertEquals(List.of(KIOSK), candidates.get(0).interfacePositions());
        assertTrue(level.chunkQueries.isEmpty());
    }

    @Test
    void breakingTheInterfaceRemovesThePlatformFromAnUnloadedTown() {
        interfaceAt(KIOSK).onBroken(level);

        assertEquals(0, town.getPlatformManager().getPlatformCount());
    }

    @Test
    void aDuplicateInterfaceLeavesTheOwnersPlatform() {
        interfaceAt(KIOSK.offset(0, 0, 9)).onBroken(level);

        assertEquals(1, town.getPlatformManager().getPlatformCount());
    }

    @Test
    void relinkingRestoresAMissingPlatformOnAnUnloadedTown() {
        town.getPlatformManager().removePlatform(platformId);
        PlatformInterfaceEntity entity = interfaceAt(KIOSK);

        entity.refreshLink(level);

        assertTrue(entity.isActive());
        assertEquals(McCoords.coord(KIOSK), town.getPlatformManager().getPlatform(platformId).getInterfacePos());
    }

    private PlatformInterfaceEntity interfaceAt(BlockPos pos) {
        PlatformInterfaceEntity entity = BareWorld.allocate(PlatformInterfaceEntity.class);
        BareWorld.setField(BlockEntity.class, entity, "worldPosition", pos);
        BareWorld.setField(PlatformInterfaceEntity.class, entity, "townId", town.getId());
        BareWorld.setField(PlatformInterfaceEntity.class, entity, "platformId", platformId);
        BareWorld.setField(PlatformInterfaceEntity.class, entity, "townCentre", CENTRE);
        return entity;
    }
}
