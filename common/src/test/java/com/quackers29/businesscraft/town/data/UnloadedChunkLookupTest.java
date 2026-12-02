package com.quackers29.businesscraft.town.data;

import com.quackers29.businesscraft.config.ConfigLoader;
import com.quackers29.businesscraft.platform.DestinationMode;
import com.quackers29.businesscraft.platform.Platform;
import com.quackers29.businesscraft.platform.PlatformLamp;
import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.util.LoadedBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** Platform ticks and tourist learning must never load a Town Centre or Platform Interface chunk. */
class UnloadedChunkLookupTest {
    private static final BlockPos POS = new BlockPos(1000, 64, 1000);
    private static final UUID DEST = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID GONE = UUID.fromString("22222222-2222-2222-2222-222222222222");

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @Test
    void lookup_isNotAttemptedForAnUnloadedPosition() {
        assertNull(LoadedBlockEntities.get(POS, pos -> false, pos -> fail("would load the chunk"), String.class));
        assertNull(LoadedBlockEntities.get(null, pos -> true, pos -> fail("no position"), String.class));
    }

    @Test
    void lookup_returnsOnlyTheRequestedTypeWhenLoaded() {
        assertEquals("be", LoadedBlockEntities.get(POS, pos -> true, pos -> "be", String.class));
        assertNull(LoadedBlockEntities.get(POS, pos -> true, pos -> 5, String.class));
    }

    @Test
    void learningTownLookup_isGuarded() {
        assertNull(TouristDestinationLearning.townInterfaceAt(POS, pos -> false,
                pos -> fail("would load the chunk")));
    }

    @Test
    void lamp_isUnknownWhileTheTownCentreIsUnloaded() {
        assertEquals(Optional.empty(),
                PlatformLamp.resolve(true, POS, pos -> false, pos -> fail("would load the chunk")));
        assertEquals(Optional.of(true), PlatformLamp.resolve(true, POS, pos -> true, pos -> true));
        assertEquals(Optional.of(false), PlatformLamp.resolve(true, POS, pos -> true, pos -> false));
        assertEquals(Optional.of(false), PlatformLamp.resolve(false, POS, pos -> false, pos -> true));
    }

    @Test
    void queuedArrival_survivesSaveAndIsAppliedWhenTheTownLoads() {
        Platform platform = new Platform();
        platform.setDestinationMode(DestinationMode.AUTO);
        Town town = new Town(UUID.randomUUID(), POS, "Origin");
        town.getPendingRouteEvents().add(new PendingRouteEvents.Event(PendingRouteEvents.Type.ARRIVAL,
                platform.getId(), DEST, ConfigLoader.minPayoutDistance + 100.0, 400, 1000), 10);

        CompoundTag tag = new CompoundTag();
        town.save(tag);
        Town loaded = Town.load(tag);

        assertTrue(TouristDestinationLearning.drainPending(loaded,
                id -> id.equals(platform.getId()) ? platform : null));
        assertTrue(platform.getLearnedRoutes().snapshotEntries().containsKey(DEST));
        assertTrue(loaded.getPendingRouteEvents().isEmpty());
        assertFalse(TouristDestinationLearning.drainPending(loaded, id -> platform));
    }

    @Test
    void pendingQueue_dropsTheOldestWhenFull() {
        PendingRouteEvents queue = new PendingRouteEvents();
        for (int tick = 1; tick <= 3; tick++) {
            queue.add(new PendingRouteEvents.Event(PendingRouteEvents.Type.PASS, DEST, DEST, 0, 0, tick), 2);
        }
        assertEquals(List.of(2L, 3L), queue.drain().stream().map(PendingRouteEvents.Event::tick).toList());
    }

    @Test
    void removedTowns_arePrunedFromAPlatformWhenItsTownLoads() {
        Platform platform = new Platform();
        platform.enableDestination(DEST);
        platform.enableDestination(GONE);
        platform.getLearnedRoutes().recordSuccess(GONE, 10, 1.0, 0, 12, 0.05);

        assertTrue(TouristDestinationLearning.pruneRemovedTowns(List.of(platform), Set.of(DEST)));
        assertEquals(Set.of(DEST), platform.getEnabledDestinations());
        assertTrue(platform.getLearnedRoutes().snapshotEntries().isEmpty());
        assertFalse(TouristDestinationLearning.pruneRemovedTowns(List.of(platform), Set.of(DEST)));
    }
}
