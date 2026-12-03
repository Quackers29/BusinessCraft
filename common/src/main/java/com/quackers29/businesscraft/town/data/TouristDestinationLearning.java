package com.quackers29.businesscraft.town.data;

import com.quackers29.businesscraft.config.TouristConfig;
import com.quackers29.businesscraft.config.EconomyConfig;
import com.quackers29.businesscraft.platform.DestinationMode;
import com.quackers29.businesscraft.platform.Platform;
import com.quackers29.businesscraft.platform.PlatformLearnedRoutes;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.TownManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * AUTO destination learning: spawn selection, arrival credit, expiry penalty, global purge.
 * Platforms live on the {@link Town}, so results apply at once and no chunk is ever needed.
 */
public final class TouristDestinationLearning {
    public static final double PRUNE_FLOOR = 0.05;
    public static final int MAX_LEARNED_TOWNS = 12;
    public static final double MIN_SCORE_FOR_LEARNING = 2.0;
    private static final double EXPIRY_PENALTY = 1.0;
    public static final double FADE_TRIP_MULTIPLIER = 2.0;
    public static final double PASS_REACH_WEIGHT = 0.35;

    private static final UUID ANY_TOWN = new UUID(0, 0);

    private TouristDestinationLearning() {
    }

    public static UUID selectAutoDestination(ServerLevel level, Platform platform, UUID originTownId, Random random) {
        long tick = level.getGameTime();
        decayPlatform(platform, tick);

        Set<UUID> valid = validDestinationIds(level);
        PlatformLearnedRoutes learned = platform.getLearnedRoutes();
        double share = learned.effectiveLearnedShare(
                TouristConfig.get().autoMaxLearnedShare,
                MIN_SCORE_FOR_LEARNING,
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
        if (originPlatform == null || passedTownId == null) {
            return;
        }
        if (originPlatform.getDestinationMode() != DestinationMode.AUTO) {
            return;
        }
        if (ANY_TOWN.equals(passedTownId)) {
            return;
        }
        double passWeight = PASS_REACH_WEIGHT;
        if (passWeight <= 0) {
            return;
        }
        long tick = level.getGameTime();
        decayPlatform(originPlatform, tick);
        originPlatform.getLearnedRoutes().recordSuccess(
                passedTownId,
                tick,
                passWeight,
                0,
                MAX_LEARNED_TOWNS,
                PRUNE_FLOOR);
    }

    private static BlockPos townBlockPos(ServerLevel level, UUID townId) {
        Town town = TownManager.get(level).getTown(townId);
        return town == null ? null : town.getPosition();
    }

    public static void onArrival(ServerLevel level, Platform originPlatform, UUID arrivalTownId,
            double payableDistance, long tripDurationTicks) {
        if (originPlatform == null || arrivalTownId == null) {
            return;
        }
        if (originPlatform.getDestinationMode() != DestinationMode.AUTO) {
            return;
        }
        if (payableDistance < EconomyConfig.get().minPayoutDistance) {
            return;
        }
        if (arrivalTownId.equals(ANY_TOWN)) {
            return;
        }

        long tick = level.getGameTime();
        decayPlatform(originPlatform, tick);

        double weight = 1.0;
        if (EconomyConfig.get().minPayoutDistance > 0) {
            weight += Math.min(3.0, payableDistance / EconomyConfig.get().minPayoutDistance);
        }

        originPlatform.getLearnedRoutes().recordSuccess(
                arrivalTownId,
                tick,
                weight,
                Math.max(0, tripDurationTicks),
                MAX_LEARNED_TOWNS,
                PRUNE_FLOOR);
    }

    public static void onExpiredWithoutArrival(ServerLevel level, Platform originPlatform,
            UUID spawnedDestinationTownId) {
        if (originPlatform == null || spawnedDestinationTownId == null) {
            return;
        }
        if (originPlatform.getDestinationMode() != DestinationMode.AUTO) {
            return;
        }
        if (ANY_TOWN.equals(spawnedDestinationTownId)) {
            return;
        }

        long tick = level.getGameTime();
        decayPlatform(originPlatform, tick);
        originPlatform.getLearnedRoutes().recordFailure(
                spawnedDestinationTownId,
                tick,
                EXPIRY_PENALTY,
                MAX_LEARNED_TOWNS,
                PRUNE_FLOOR);
    }

    public static void purgeTownFromAllPlatforms(ServerLevel level, UUID removedTownId) {
        if (removedTownId == null) {
            return;
        }
        for (Town town : TownManager.get(level).getAllTowns().values()) {
            for (Platform platform : town.getPlatformManager().getPlatforms()) {
                platform.disableDestination(removedTownId);
                platform.getLearnedRoutes().removeDestination(removedTownId);
            }
        }
    }

    /**
     * The platform a tourist left from, read from the origin town. Null when the town or platform no
     * longer exists, or the tourist carries no readable platform id.
     */
    public static Platform originPlatform(ServerLevel level, UUID originTownId, String platformIdStr) {
        if (originTownId == null || platformIdStr == null || platformIdStr.isBlank()) {
            return null;
        }
        Town origin = TownManager.get(level).getTown(originTownId);
        if (origin == null) {
            return null;
        }
        try {
            return origin.getPlatformManager().getPlatform(UUID.fromString(platformIdStr));
        } catch (IllegalArgumentException ignored) {
            return null;
        }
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
                TouristConfig.get().scoreHalfLifeTicks(),
                FADE_TRIP_MULTIPLIER,
                PRUNE_FLOOR);
    }
}
