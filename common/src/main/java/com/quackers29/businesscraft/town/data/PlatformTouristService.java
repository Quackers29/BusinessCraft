package com.quackers29.businesscraft.town.data;

import com.quackers29.businesscraft.mc.McCoords;
import com.quackers29.businesscraft.block.entity.TownInterfaceEntity;
import com.quackers29.businesscraft.config.ConfigLoader;
import com.quackers29.businesscraft.platform.Platform;
import com.quackers29.businesscraft.service.TouristVehicleManager;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.TownManager;
import com.quackers29.businesscraft.util.LoadedBlockEntities;
import net.minecraft.server.level.ServerLevel;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * Tourist spawning, boarding and arrivals for one level, driven by its loaded Platform Interfaces.
 * Each ticking interface reports its platform; {@link #tick} then runs once per town over the
 * platforms reported that game tick. Platforms and town state are read from the {@link Town}, so the
 * Town Centre chunk does not need to be loaded.
 */
public final class PlatformTouristService {

    /** Spawns one tourist of {@code town} on {@code platform}; true when one was added. */
    interface Spawner {
        boolean spawn(ServerLevel level, Town town, Platform platform);
    }

    /** Working state for a town while at least one of its Platform Interfaces is ticking. */
    private static final class TownRuntime {
        private final VisitBuffer visitBuffer = new VisitBuffer();
        private final VisitorProcessingHelper visitors = new VisitorProcessingHelper();
        private final TouristVehicleManager vehicles = new TouristVehicleManager();
    }

    private static final int SPAWN_AND_BOARD_INTERVAL_TICKS = 20;
    private static final int ARRIVAL_INTERVAL_TICKS = 40;

    private final Spawner spawner;
    private final Random random = new Random();
    /** Platforms reported since the last {@link #tick}, by town. */
    private final Map<UUID, Set<UUID>> reported = new HashMap<>();
    private final Map<UUID, TownRuntime> runtimes = new HashMap<>();

    public PlatformTouristService() {
        TouristSpawningHelper helper = new TouristSpawningHelper();
        this.spawner = (level, town, platform) ->
                helper.spawnTouristOnPlatform(level, town, platform, town.getId());
    }

    PlatformTouristService(Spawner spawner) {
        this.spawner = spawner;
    }

    /** Called by a linked Platform Interface from its own block entity tick. */
    public void platformTicked(UUID townId, UUID platformId) {
        reported.computeIfAbsent(townId, id -> new HashSet<>()).add(platformId);
    }

    /** Runs after the level's block entities have ticked. */
    public void tick(ServerLevel level) {
        TownManager manager = TownManager.get(level);
        flushUnreported(level, manager);

        if (ConfigLoader.touristSystemEnabled) {
            reported.forEach((townId, platformIds) -> {
                Town town = manager.getTown(townId);
                if (town != null) {
                    tickTown(level, town, platformIds);
                }
            });
        }
        reported.clear();
    }

    private void tickTown(ServerLevel level, Town town, Set<UUID> platformIds) {
        TownRuntime runtime = runtimes.computeIfAbsent(town.getId(), id -> new TownRuntime());
        List<Platform> platforms = new ArrayList<>(town.getPlatformManager().getEnabledPlatforms());
        platforms.removeIf(platform -> !platformIds.contains(platform.getId()));
        long time = level.getGameTime();

        if (time % SPAWN_AND_BOARD_INTERVAL_TICKS == 0 && !platforms.isEmpty()
                && town.getPendingTouristSpawns() > 0 && town.canSpawnTourists()) {
            Platform platform = platforms.get(random.nextInt(platforms.size()));
            if (spawner.spawn(level, town, platform)) {
                town.addPendingTouristSpawns(-1);
            }
        }

        if (time % ARRIVAL_INTERVAL_TICKS == 0) {
            runtime.visitors.processVisitors(level, town, platforms, runtime.visitBuffer,
                    () -> refreshTownCentre(level, town));
        }

        if (time % SPAWN_AND_BOARD_INTERVAL_TICKS == 0 && !platforms.isEmpty() && town.canSpawnTourists()) {
            for (Platform platform : platforms) {
                runtime.vehicles.mountTouristsToVehicles(level, McCoords.pos(platform.getStartPos()), McCoords.pos(platform.getEndPos()),
                        platform.getSearchRadius(), town.getId());
            }
        }
    }

    /** A town whose last Platform Interface stopped ticking is paid what it is owed and forgotten. */
    private void flushUnreported(ServerLevel level, TownManager manager) {
        Iterator<Map.Entry<UUID, TownRuntime>> entries = runtimes.entrySet().iterator();
        while (entries.hasNext()) {
            Map.Entry<UUID, TownRuntime> entry = entries.next();
            if (!reported.containsKey(entry.getKey())) {
                flush(level, manager.getTown(entry.getKey()), entry.getValue());
                entries.remove();
            }
        }
    }

    /** Pays out every buffered arrival. Run while the server is stopping. */
    public void flushPendingVisits(ServerLevel level) {
        TownManager manager = TownManager.get(level);
        runtimes.forEach((townId, runtime) -> flush(level, manager.getTown(townId), runtime));
    }

    /** A removed town (null) is paid nothing. */
    private static void flush(ServerLevel level, Town town, TownRuntime runtime) {
        if (town != null) {
            runtime.visitors.flushVisitBuffer(runtime.visitBuffer, town, level, town.getPosition());
        }
    }

    private static void refreshTownCentre(ServerLevel level, Town town) {
        TownInterfaceEntity centre = LoadedBlockEntities.get(level, town.getPosition(), TownInterfaceEntity.class);
        if (centre != null) {
            centre.setChanged();
        }
    }
}
