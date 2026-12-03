package com.quackers29.businesscraft.block.entity;

import com.quackers29.businesscraft.api.BlockEntityHelper;
import com.quackers29.businesscraft.api.ITouristHelper;
import com.quackers29.businesscraft.api.NetworkMessages;
import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.config.ConfigLoader;
import com.quackers29.businesscraft.platform.Platform;
import com.quackers29.businesscraft.platform.PlatformPlacement;
import com.quackers29.businesscraft.testutil.BareWorld;
import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.TownManager;
import com.quackers29.businesscraft.testutil.RegistryFields;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * MA.2 / MA.3: a loaded Platform Interface drives its town's tourists while the Town Centre chunk is
 * not loaded, and links itself when it was not placed by a player.
 */
class PlatformDrivenTouristsTest {
    private static final BlockPos CENTRE = new BlockPos(1000, 64, 1000);
    private static final BlockPos KIOSK = new BlockPos(1006, 64, 1000);

    private BlockEntityHelper savedBlockEntities;
    private NetworkMessages savedMessages;
    private ITouristHelper savedTouristHelper;
    private boolean savedNotify;
    private BareWorld.BareLevel level;
    private TownManager manager;

    /** A villager that only has a place, an id, and can be removed. */
    private static final class StillVillager extends Villager {
        private UUID id;

        private StillVillager() {
            super(null, null);
        }

        @Override
        public UUID getUUID() {
            return id;
        }

        @Override
        public void remove(Entity.RemovalReason reason) {
            BareWorld.setField(Entity.class, this, "removalReason", reason);
        }
    }

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @BeforeEach
    void setUp() {
        savedBlockEntities = PlatformAccess.blockEntities;
        savedMessages = PlatformAccess.networkMessages;
        savedTouristHelper = PlatformAccess.touristHelper;
        savedNotify = ConfigLoader.notifyOnTouristDeparture;
        PlatformAccess.blockEntities = stub(BlockEntityHelper.class);
        PlatformAccess.networkMessages = stub(NetworkMessages.class);
        ConfigLoader.notifyOnTouristDeparture = false;
        level = BareWorld.level(null);
        manager = TownManager.createHeadless();
        RegistryFields.<Map<ServerLevel, TownManager>>get(TownManager.class, "INSTANCES").put(level, manager);
    }

    @AfterEach
    void tearDown() {
        TownManager.clearInstances();
        PlatformAccess.blockEntities = savedBlockEntities;
        PlatformAccess.networkMessages = savedMessages;
        PlatformAccess.touristHelper = savedTouristHelper;
        ConfigLoader.notifyOnTouristDeparture = savedNotify;
    }

    @Test
    void aLoadedInterfacePaysArrivalsForATownWhoseCentreIsUnloaded() {
        Town town = town(CENTRE);
        PlatformInterfaceEntity kiosk = interfaceAt(KIOSK);
        run(kiosk, 1);
        completePath(town, kiosk);
        Town origin = town(CENTRE.offset(900, 0, 0));
        StillVillager visitor = visitorFrom(origin, town, KIOSK.offset(0, 0, 4));

        for (long time = 40; time <= 40 + ConfigLoader.touristArrivalDwellTicks + 40; time += 40) {
            level.gameTime = time;
            run(kiosk, 1);
        }
        assertTrue(visitor.isRemoved(), "the tourist arrived");

        // The interface chunk unloads: nothing reports, and the buffered arrival is paid at once
        manager.getPlatformTourists().tick(level);

        assertEquals(1, town.getVisitHistory().size());
        assertEquals(1, town.getPaymentBoard().getAllRewards().size());
        assertFalse(level.isLoaded(CENTRE));
    }

    @Test
    void serverStopPaysBufferedArrivals() {
        Town town = town(CENTRE);
        PlatformInterfaceEntity kiosk = interfaceAt(KIOSK);
        run(kiosk, 1);
        completePath(town, kiosk);
        visitorFrom(town(CENTRE.offset(900, 0, 0)), town, KIOSK.offset(0, 0, 4));
        for (long time = 40; time <= 40 + ConfigLoader.touristArrivalDwellTicks + 40; time += 40) {
            level.gameTime = time;
            run(kiosk, 1);
        }

        manager.getPlatformTourists().flushPendingVisits(level);
        manager.getPlatformTourists().flushPendingVisits(level);

        assertEquals(1, town.getVisitHistory().size());
    }

    @Test
    void withoutATickingInterfaceNobodyArrives() {
        Town town = town(CENTRE);
        PlatformInterfaceEntity kiosk = interfaceAt(KIOSK);
        run(kiosk, 1);
        completePath(town, kiosk);
        StillVillager visitor = visitorFrom(town(CENTRE.offset(900, 0, 0)), town, KIOSK.offset(0, 0, 4));

        for (long time = 40; time <= 40 + ConfigLoader.touristArrivalDwellTicks + 80; time += 40) {
            level.gameTime = time;
            manager.getPlatformTourists().tick(level);
        }

        assertFalse(visitor.isRemoved());
    }

    @Test
    void anInterfaceNotPlacedByAPlayerLinksOnce() {
        Town town = town(CENTRE);
        PlatformInterfaceEntity kiosk = interfaceAt(KIOSK);

        run(kiosk, 3);
        PlatformInterfaceEntity reloadedWithoutData = interfaceAt(KIOSK);
        run(reloadedWithoutData, 1);

        assertTrue(kiosk.isActive());
        assertEquals(town.getId(), kiosk.getTownId());
        assertEquals(1, town.getPlatformManager().getPlatformCount());
        assertEquals(kiosk.getPlatformId(), reloadedWithoutData.getPlatformId());
        assertTrue(level.chunkQueries.isEmpty());
    }

    @Test
    void anInterfaceAheadOfItsTownLinksWhenTheTownIsFounded() {
        PlatformInterfaceEntity kiosk = interfaceAt(KIOSK);
        run(kiosk, 2);
        assertFalse(kiosk.isActive());
        assertEquals(PlatformPlacement.Reject.OUTSIDE.translationKey(), kiosk.getInactiveReason());

        Town town = town(CENTRE);
        run(kiosk, 1);

        assertTrue(kiosk.isActive());
        assertEquals(1, town.getPlatformManager().getPlatformCount());
    }

    @Test
    void aRemovedTownDeactivatesItsInterfaceOnTheNextTick() {
        Town town = town(CENTRE);
        PlatformInterfaceEntity kiosk = interfaceAt(KIOSK);
        run(kiosk, 1);

        manager.removeTown(town.getId());
        run(kiosk, 1);

        assertFalse(kiosk.isActive());
        assertEquals(PlatformInterfaceEntity.REASON_TOWN_GONE, kiosk.getInactiveReason());
    }

    @Test
    void aPlatformDroppedFromTheTownIsRestoredWithoutWaiting() {
        Town town = town(CENTRE);
        PlatformInterfaceEntity kiosk = interfaceAt(KIOSK);
        run(kiosk, 2);

        town.getPlatformManager().removePlatform(kiosk.getPlatformId());
        run(kiosk, 1);

        assertNotNull(town.getPlatformManager().getPlatform(kiosk.getPlatformId()));
    }

    private Town town(BlockPos pos) {
        Town town = new Town(UUID.randomUUID(), pos, "Town " + pos.getX());
        manager.addExistingTown(town);
        return town;
    }

    private PlatformInterfaceEntity interfaceAt(BlockPos pos) {
        PlatformInterfaceEntity entity = new PlatformInterfaceEntity(pos, Blocks.AIR.defaultBlockState());
        entity.setLevel(level);
        return entity;
    }

    /** One server tick per count: the interface ticks, then the level's platform service. */
    private void run(PlatformInterfaceEntity entity, int ticks) {
        for (int i = 0; i < ticks; i++) {
            entity.tickServer();
            manager.getPlatformTourists().tick(level);
        }
    }

    private void completePath(Town town, PlatformInterfaceEntity kiosk) {
        Platform platform = town.getPlatformManager().getPlatform(kiosk.getPlatformId());
        platform.setStartPos(KIOSK.offset(0, 0, 2));
        platform.setEndPos(KIOSK.offset(0, 0, 6));
    }

    private StillVillager visitorFrom(Town origin, Town destination, BlockPos at) {
        StillVillager visitor = BareWorld.allocate(StillVillager.class);
        visitor.id = UUID.randomUUID();
        BareWorld.setField(Entity.class, visitor, "position", Vec3.atBottomCenterOf(at));
        level.entities.add(visitor);
        ITouristHelper.TouristInfo info = new ITouristHelper.TouristInfo();
        info.originTownId = origin.getId().toString();
        info.originTownName = origin.getName();
        info.originX = origin.getPosition().getX();
        info.originY = origin.getPosition().getY();
        info.originZ = origin.getPosition().getZ();
        info.destinationTownId = destination.getId().toString();
        PlatformAccess.touristHelper = (ITouristHelper) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] { ITouristHelper.class }, (proxy, method, args) -> switch (method.getName()) {
                    case "isTourist" -> true;
                    case "extractTouristInfo" -> info;
                    default -> null;
                });
        return visitor;
    }

    @SuppressWarnings("unchecked")
    private static <T> T stub(Class<T> type) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type },
                (proxy, method, args) -> null);
    }
}
