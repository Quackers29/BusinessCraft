package com.quackers29.businesscraft.town.data;

import com.quackers29.businesscraft.block.entity.TownInterfaceEntity;
import com.quackers29.businesscraft.config.ConfigLoader;
import com.quackers29.businesscraft.platform.DestinationMode;
import com.quackers29.businesscraft.platform.Platform;
import com.quackers29.businesscraft.platform.PlatformLearnedRoutes;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.TownManager;
import com.quackers29.businesscraft.util.LoadedBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.Collection;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * AUTO destination learning: spawn selection, arrival credit, expiry penalty, global purge.
 * Never loads a Town Centre chunk: results for an unloaded town wait in {@link PendingRouteEvents}.
 */
public final class TouristDestinationLearning {

    private static final UUID ANY_TOWN = new UUID(0, 0);

    private TouristDestinationLearning() {
    }

    public static UUID selectAutoDestination(ServerLevel level, Platform platform, UUID originTownId, Random random) {
        long tick = level.getGameTime();
        decayPlatform(platform, tick);

        Set<UUID> valid = validDestinationIds(level);
        PlatformLearnedRoutes learned = platform.getLearnedRoutes();
        double share = learned.effectiveLearnedShare(
                ConfigLoader.touristAutoMaxLearnedShare,
                ConfigLoader.touristAutoMinScoreForLearning,
                valid,
                originTownId);

        if (share > 0 && random.nextDouble() < share) {
            BlockPos originPos = townBlockPos(level, originTownId);
            UUID picked = learned.pickWeightedDestination(random, valid, originTownId, destId -> {
                if (originPos == null) {
                    return 0;
                }
                Town town = TownManager.get(level).getTown(destId);
                if (town == null || town.getPosition() == null) {
                    return 0;
                }
                return Math.sqrt(originPos.distSqr(town.getPosition()));
            });
            if (picked != null) {
                return picked;
            }
        }
        return ANY_TOWN;
    }

    /**
     * Partial credit when an open-ticket tourist rides through a town without alighting.
     */
    public static void onPassedStop(ServerLevel level, Platform originPlatform, UUID passedTownId) {
        applyPassedStop(originPlatform, passedTownId, level.getGameTime());
    }

    private static void applyPassedStop(Platform originPlatform, UUID passedTownId, long tick) {
        if (originPlatform == null || passedTownId == null) {
            return;
        }
        if (originPlatform.getDestinationMode() != DestinationMode.AUTO) {
            return;
        }
        if (ANY_TOWN.equals(passedTownId)) {
            return;
        }
        double passWeight = ConfigLoader.touristAutoPassReachWeight;
        if (passWeight <= 0) {
            return;
        }
        decayPlatform(originPlatform, tick);
        originPlatform.getLearnedRoutes().recordSuccess(
                passedTownId,
                tick,
                passWeight,
                0,
                ConfigLoader.touristAutoMaxLearnedTowns,
                ConfigLoader.touristAutoPruneFloor);
    }

    private static BlockPos townBlockPos(ServerLevel level, UUID townId) {
        Town town = TownManager.get(level).getTown(townId);
        return town == null ? null : town.getPosition();
    }

    public static void onArrival(ServerLevel level, Platform originPlatform, UUID arrivalTownId,
            double payableDistance, long tripDurationTicks) {
        applyArrival(originPlatform, arrivalTownId, payableDistance, tripDurationTicks, level.getGameTime());
    }

    private static void applyArrival(Platform originPlatform, UUID arrivalTownId,
            double payableDistance, long tripDurationTicks, long tick) {
        if (originPlatform == null || arrivalTownId == null) {
            return;
        }
        if (originPlatform.getDestinationMode() != DestinationMode.AUTO) {
            return;
        }
        if (payableDistance < ConfigLoader.minPayoutDistance) {
            return;
        }
        if (arrivalTownId.equals(ANY_TOWN)) {
            return;
        }

        decayPlatform(originPlatform, tick);

        double weight = 1.0;
        if (ConfigLoader.minPayoutDistance > 0) {
            weight += Math.min(3.0, payableDistance / ConfigLoader.minPayoutDistance);
        }

        originPlatform.getLearnedRoutes().recordSuccess(
                arrivalTownId,
                tick,
                weight,
                Math.max(0, tripDurationTicks),
                ConfigLoader.touristAutoMaxLearnedTowns,
                ConfigLoader.touristAutoPruneFloor);
    }

    public static void onExpiredWithoutArrival(ServerLevel level, Platform originPlatform,
            UUID spawnedDestinationTownId) {
        applyExpiry(originPlatform, spawnedDestinationTownId, level.getGameTime());
    }

    private static void applyExpiry(Platform originPlatform, UUID spawnedDestinationTownId, long tick) {
        if (originPlatform == null || spawnedDestinationTownId == null) {
            return;
        }
        if (originPlatform.getDestinationMode() != DestinationMode.AUTO) {
            return;
        }
        if (ANY_TOWN.equals(spawnedDestinationTownId)) {
            return;
        }

        decayPlatform(originPlatform, tick);
        originPlatform.getLearnedRoutes().recordFailure(
                spawnedDestinationTownId,
                tick,
                ConfigLoader.touristAutoExpiryPenalty,
                ConfigLoader.touristAutoMaxLearnedTowns,
                ConfigLoader.touristAutoPruneFloor);
    }

    public static void purgeTownFromAllPlatforms(ServerLevel level, UUID removedTownId) {
        if (removedTownId == null) {
            return;
        }
        for (Town town : TownManager.get(level).getAllTowns().values()) {
            TownInterfaceEntity townInterface = townInterfaceAt(town.getPosition(), level::isLoaded,
                    level::getBlockEntity);
            if (townInterface == null) {
                continue;
            }
            for (Platform platform : townInterface.getPlatforms()) {
                platform.disableDestination(removedTownId);
                platform.getLearnedRoutes().removeDestination(removedTownId);
            }
            townInterface.setChanged();
        }
        TownManager.get(level).markDirty();
    }

    /**
     * Credits a learning result to the platform a tourist left from. When the origin Town Centre is
     * not loaded the result is queued on the town instead of loading its chunk.
     */
    public static void report(ServerLevel level, UUID originTownId, String platformIdStr,
            PendingRouteEvents.Type type, UUID otherTownId, double payableDistance, long tripDurationTicks) {
        if (originTownId == null || otherTownId == null || platformIdStr == null || platformIdStr.isBlank()) {
            return;
        }
        Town origin = TownManager.get(level).getTown(originTownId);
        if (origin == null) {
            return;
        }
        UUID platformId;
        try {
            platformId = UUID.fromString(platformIdStr);
        } catch (IllegalArgumentException ignored) {
            return;
        }
        PendingRouteEvents.Event event = new PendingRouteEvents.Event(type, platformId, otherTownId,
                payableDistance, tripDurationTicks, level.getGameTime());
        TownInterfaceEntity townInterface = townInterfaceAt(origin.getPosition(), level::isLoaded,
                level::getBlockEntity);
        if (townInterface == null) {
            origin.getPendingRouteEvents().add(event, ConfigLoader.touristAutoMaxPendingRouteEvents);
            origin.markDirty();
            return;
        }
        apply(townInterface.getPlatform(platformId), event);
    }

    /** Applies one learning result to its platform. A platform that no longer exists is ignored. */
    static void apply(Platform platform, PendingRouteEvents.Event event) {
        switch (event.type()) {
            case PASS -> applyPassedStop(platform, event.otherTownId(), event.tick());
            case ARRIVAL -> applyArrival(platform, event.otherTownId(), event.payableDistance(),
                    event.tripDurationTicks(), event.tick());
            case EXPIRY -> applyExpiry(platform, event.otherTownId(), event.tick());
        }
    }

    /** Applies everything that queued up while the town's chunk was unloaded. */
    public static boolean drainPending(Town town, Function<UUID, Platform> platforms) {
        if (town.getPendingRouteEvents().isEmpty()) {
            return false;
        }
        for (PendingRouteEvents.Event event : town.getPendingRouteEvents().drain()) {
            apply(platforms.apply(event.platformId()), event);
        }
        town.markDirty();
        return true;
    }

    /**
     * Forgets destinations whose town no longer exists. A town removed while this one was unloaded
     * could not be purged at the time.
     *
     * @return true when a platform changed
     */
    public static boolean pruneRemovedTowns(Collection<Platform> platforms, Set<UUID> existingTownIds) {
        boolean changed = false;
        for (Platform platform : platforms) {
            Set<UUID> known = new HashSet<>(platform.getEnabledDestinations());
            known.addAll(platform.getLearnedRoutes().snapshotEntries().keySet());
            for (UUID id : known) {
                if (!ANY_TOWN.equals(id) && !existingTownIds.contains(id)) {
                    platform.disableDestination(id);
                    platform.getLearnedRoutes().removeDestination(id);
                    changed = true;
                }
            }
        }
        return changed;
    }

    /** The Town Centre at {@code pos}, or null when there is none or its chunk is not loaded. */
    static TownInterfaceEntity townInterfaceAt(BlockPos pos, Predicate<BlockPos> isLoaded,
            Function<BlockPos, BlockEntity> lookup) {
        return LoadedBlockEntities.get(pos, isLoaded, lookup, TownInterfaceEntity.class);
    }

    private static Set<UUID> validDestinationIds(ServerLevel level) {
        Set<UUID> valid = new HashSet<>();
        for (UUID id : TownManager.get(level).getAllTowns().keySet()) {
            valid.add(id);
        }
        return valid;
    }

    private static void decayPlatform(Platform platform, long tick) {
        platform.getLearnedRoutes().applyDecay(
                tick,
                ConfigLoader.touristAutoScoreHalfLifeTicks,
                ConfigLoader.touristAutoFadeTripMultiplier,
                ConfigLoader.touristAutoPruneFloor);
    }

    public static double halfLifeMinutesToTicks(double minutes) {
        return Math.max(1.0, minutes) * 60.0 * 20.0;
    }
}
