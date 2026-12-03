package com.quackers29.businesscraft.town.data;

import com.quackers29.businesscraft.config.ConfigLoader;
import com.quackers29.businesscraft.platform.DestinationMode;
import com.quackers29.businesscraft.platform.Platform;
import com.quackers29.businesscraft.testutil.BareWorld;
import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.testutil.RegistryFields;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.TownManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TouristDestinationLearningTest {
    private static final UUID ANY_TOWN = new UUID(0, 0);

    private int savedMinPayout;
    private double savedPassWeight;
    private double savedMaxShare;
    private double savedMinScore;
    private TownManager manager;
    private BareWorld.BareLevel level;
    private Town origin;
    private Town destination;
    private Platform platform;

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @BeforeEach
    void setUp() {
        savedMinPayout = ConfigLoader.minPayoutDistance;
        savedPassWeight = ConfigLoader.touristAutoPassReachWeight;
        savedMaxShare = ConfigLoader.touristAutoMaxLearnedShare;
        savedMinScore = ConfigLoader.touristAutoMinScoreForLearning;
        ConfigLoader.minPayoutDistance = 100;
        ConfigLoader.touristAutoPassReachWeight = 0.5;
        ConfigLoader.touristAutoMaxLearnedShare = 1.0;
        ConfigLoader.touristAutoMinScoreForLearning = 1.0;

        level = BareWorld.level(null);
        manager = TownManager.createHeadless();
        RegistryFields.<Map<ServerLevel, TownManager>>get(TownManager.class, "INSTANCES").put(level, manager);
        origin = town("Origin", 0);
        destination = town("Destination", 400);
        platform = new Platform();
        platform.setDestinationMode(DestinationMode.AUTO);
    }

    @AfterEach
    void tearDown() {
        TownManager.clearInstances();
        ConfigLoader.minPayoutDistance = savedMinPayout;
        ConfigLoader.touristAutoPassReachWeight = savedPassWeight;
        ConfigLoader.touristAutoMaxLearnedShare = savedMaxShare;
        ConfigLoader.touristAutoMinScoreForLearning = savedMinScore;
    }

    private Town town(String name, int x) {
        Town town = new Town(UUID.randomUUID(), new BlockPos(x, 64, 0), name);
        manager.addExistingTown(town);
        return town;
    }

    private double score(UUID townId) {
        var entry = platform.getLearnedRoutes().snapshotEntries().get(townId);
        return entry == null ? 0 : platform.getLearnedRoutes().totalScoreFor(Set.of(townId), origin.getId());
    }

    @Test
    void arrivalsCountByDistanceAndShortTripsDoNotCount() {
        TouristDestinationLearning.onArrival(level, platform, destination.getId(), 99, 100);
        assertEquals(0, score(destination.getId()));

        TouristDestinationLearning.onArrival(level, platform, destination.getId(), 200, 100);
        assertEquals(3.0, score(destination.getId()), 1e-6, "base 1 plus two payout distances");

        TouristDestinationLearning.onArrival(level, platform, ANY_TOWN, 500, 100);
        assertEquals(1, platform.getLearnedRoutes().snapshotEntries().size());
    }

    @Test
    void onlyAutoPlatformsLearn() {
        platform.setDestinationMode(DestinationMode.SPECIFIC);
        TouristDestinationLearning.onArrival(level, platform, destination.getId(), 400, 100);
        TouristDestinationLearning.onPassedStop(level, platform, destination.getId());
        assertTrue(platform.getLearnedRoutes().snapshotEntries().isEmpty());
    }

    @Test
    void passingGivesPartialCreditAndExpiryTakesItAway() {
        TouristDestinationLearning.onPassedStop(level, platform, destination.getId());
        assertEquals(0.5, score(destination.getId()), 1e-6);

        TouristDestinationLearning.onArrival(level, platform, destination.getId(), 100, 100);
        double before = score(destination.getId());
        TouristDestinationLearning.onExpiredWithoutArrival(level, platform, destination.getId());
        assertTrue(score(destination.getId()) < before);
    }

    @Test
    void anUnlearnedPlatformSellsOpenTicketsAndALearnedOneAimsAtExistingTowns() {
        Random random = new Random(29);
        assertEquals(ANY_TOWN,
                TouristDestinationLearning.selectAutoDestination(level, platform, origin.getId(), random));

        UUID removed = UUID.randomUUID();
        for (int i = 0; i < 20; i++) {
            TouristDestinationLearning.onArrival(level, platform, destination.getId(), 400, 100);
            TouristDestinationLearning.onArrival(level, platform, removed, 400, 100);
        }
        Set<UUID> picked = new HashSet<>();
        for (int i = 0; i < 50; i++) {
            picked.add(TouristDestinationLearning.selectAutoDestination(level, platform, origin.getId(), random));
        }

        assertTrue(picked.contains(destination.getId()), picked.toString());
        assertTrue(Set.of(destination.getId(), ANY_TOWN).containsAll(picked), picked.toString());
    }

    @Test
    void aResultForAnUnloadedOriginAppliesAtOnceWithoutLoadingIt() {
        UUID platformId = origin.getPlatformManager().addInterfacePlatform(new BlockPos(3, 64, 0));
        Platform own = origin.getPlatformManager().getPlatform(platformId);
        own.setDestinationMode(DestinationMode.AUTO);
        int revision = origin.getRevision();

        Platform found = TouristDestinationLearning.originPlatform(level, origin.getId(), platformId.toString());
        TouristDestinationLearning.onArrival(level, found, destination.getId(), 400, 100);

        assertTrue(own.getLearnedRoutes().snapshotEntries().containsKey(destination.getId()));
        assertTrue(origin.getRevision() > revision, "learning marks the town for saving");
        assertTrue(level.chunkQueries.isEmpty());
    }

    @Test
    void unknownOriginPlatformsAreIgnored() {
        assertNull(TouristDestinationLearning.originPlatform(level, origin.getId(), "not-a-uuid"));
        assertNull(TouristDestinationLearning.originPlatform(level, origin.getId(), null));
        assertNull(TouristDestinationLearning.originPlatform(level, origin.getId(), UUID.randomUUID().toString()));
        assertNull(TouristDestinationLearning.originPlatform(level, UUID.randomUUID(), UUID.randomUUID().toString()));
        TouristDestinationLearning.onArrival(level, null, destination.getId(), 400, 100);
        TouristDestinationLearning.onPassedStop(level, null, destination.getId());
        TouristDestinationLearning.onExpiredWithoutArrival(level, null, destination.getId());
    }

    @Test
    void removingATownPurgesItFromEveryTownsPlatformsWithoutLoadingChunks() {
        UUID platformId = origin.getPlatformManager().addInterfacePlatform(new BlockPos(3, 64, 0));
        Platform own = origin.getPlatformManager().getPlatform(platformId);
        own.enableDestination(destination.getId());
        own.getLearnedRoutes().recordSuccess(destination.getId(), 10, 1.0, 0, 12, 0.05);

        manager.removeTown(level, destination.getId());

        assertTrue(own.getEnabledDestinations().isEmpty());
        assertTrue(own.getLearnedRoutes().snapshotEntries().isEmpty());
        assertTrue(level.chunkQueries.isEmpty());
    }

    @Test
    void halfLifeMinutesConvertToTicksWithAOneMinuteFloor() {
        assertEquals(12_000, TouristDestinationLearning.halfLifeMinutesToTicks(10));
        assertEquals(1_200, TouristDestinationLearning.halfLifeMinutesToTicks(0));
    }
}
