package com.quackers29.businesscraft.town;

import com.quackers29.businesscraft.config.GeneralConfig;
import com.quackers29.businesscraft.mc.McCoords;
import com.quackers29.businesscraft.api.DevShowcaseHooks;
import com.quackers29.businesscraft.block.entity.PlatformInterfaceEntity;
import com.quackers29.businesscraft.block.entity.TownInterfaceEntity;

import com.quackers29.businesscraft.debug.DebugConfig;
import com.quackers29.businesscraft.platform.Platform;
import com.quackers29.businesscraft.platform.PlatformPlacement;
import com.quackers29.businesscraft.util.LoadedBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

/**
 * Founds towns and links platforms for Town Centre and Platform Interface blocks, however they got
 * into the world. Player placement calls these at once; a block that arrives any other way (commands,
 * structures) calls them from its first server tick. Both are keyed on the block position, so running
 * them again changes nothing, and neither loads a chunk.
 */
public final class TownLifecycleHooks {
    private static final Logger LOGGER = LoggerFactory.getLogger(TownLifecycleHooks.class);

    private TownLifecycleHooks() {
    }

    /**
     * Binds a Town Centre to the town at its position, founding one if there is none.
     *
     * @return the town id, or null when a town may not be founded there
     */
    public static UUID foundTown(ServerLevel level, TownInterfaceEntity centre) {
        TownManager manager = TownManager.get(level);
        BlockPos pos = centre.getBlockPos();
        UUID townId = null;
        for (Town town : manager.getAllTowns().values()) {
            if (pos.equals(town.getPosition())) {
                townId = town.getId();
                break;
            }
        }
        if (townId == null) {
            if (!manager.canPlaceTownAt(pos)) {
                DebugConfig.debug(LOGGER, DebugConfig.TOWN_MANAGER, "No town founded at {}: {}", pos,
                        manager.getTownPlacementError(pos));
                return null;
            }
            townId = manager.registerTown(pos, newTownName());
        }
        if (townId != null && !townId.equals(centre.getTownId())) {
            centre.setTownId(townId);
        }
        return townId;
    }

    /**
     * Links a Platform Interface to the platform registered at its position, adding one to the
     * surrounding town if there is none.
     *
     * @return null when linked, otherwise why no town would take the platform
     */
    public static PlatformPlacement.Reject linkPlatform(ServerLevel level, PlatformInterfaceEntity entity) {
        TownManager manager = TownManager.get(level);
        BlockPos pos = entity.getBlockPos();
        for (Town town : manager.getAllTowns().values()) {
            for (Platform platform : town.getPlatformManager().getPlatforms()) {
                if (McCoords.coord(pos).equals(platform.getInterfacePos())) {
                    entity.link(town.getId(), platform.getId(), town.getPosition());
                    return null;
                }
            }
        }

        PlatformPlacement.Decision decision = PlatformPlacement.evaluate(pos, platformCandidates(level, pos));
        Town town = decision.accepted() ? manager.getTown(decision.townId()) : null;
        if (town == null) {
            return decision.reject() == null ? PlatformPlacement.Reject.OUTSIDE : decision.reject();
        }
        UUID platformId = town.getPlatformManager().addInterfacePlatform(pos);
        if (platformId == null) {
            return town.getPlatformManager().canAddMorePlatforms()
                    ? PlatformPlacement.Reject.TOO_CLOSE
                    : PlatformPlacement.Reject.AT_CAP;
        }
        entity.link(town.getId(), platformId, town.getPosition());
        TownInterfaceEntity centre = LoadedBlockEntities.get(level, town.getPosition(), TownInterfaceEntity.class);
        if (centre != null) {
            centre.syncPlatforms();
        }
        return null;
    }

    /** The towns whose boundary reaches {@code pos}. */
    public static List<PlatformPlacement.TownCandidate> platformCandidates(ServerLevel level, BlockPos pos) {
        List<PlatformPlacement.TownCandidate> list = new ArrayList<>();
        for (Town town : TownManager.get(level).getAllTowns().values()) {
            if (town == null || town.getPosition() == null) {
                continue;
            }
            double distance = Math.sqrt(pos.distSqr(town.getPosition()));
            if (distance > town.getBoundaryRadius()) {
                continue;
            }
            list.add(new PlatformPlacement.TownCandidate(
                    town.getId(), town.getPosition(), town.getBoundaryRadius(),
                    town.getPlatformManager().getPlatformCount(),
                    town.getPlatformManager().getInterfacePositions()));
        }
        return list;
    }

    private static String newTownName() {
        String pinned = DevShowcaseHooks.get().nextTownNameOrNull();
        if (pinned != null) {
            return pinned;
        }
        if (GeneralConfig.get().townNames == null || GeneralConfig.get().townNames.isEmpty()) {
            return "DefaultTown";
        }
        return GeneralConfig.get().townNames.get(new Random().nextInt(GeneralConfig.get().townNames.size()));
    }
}
