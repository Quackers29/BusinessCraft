package com.quackers29.businesscraft.client.showcase;

import com.google.gson.Gson;
import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.block.entity.TownInterfaceEntity;
import com.quackers29.businesscraft.config.ContractConfig;
import com.quackers29.businesscraft.config.EconomyConfig;
import com.quackers29.businesscraft.config.ProductionConfig;
import com.quackers29.businesscraft.config.TouristConfig;
import com.quackers29.businesscraft.entity.TouristEntity;
import com.quackers29.businesscraft.entity.TouristType;
import com.quackers29.businesscraft.init.CommonModEntityTypes;
import com.quackers29.businesscraft.mc.Currency;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.TownManager;
import com.quackers29.businesscraft.town.data.PlatformTouristService;
import com.quackers29.businesscraft.town.data.RewardEntry;
import com.quackers29.businesscraft.util.LoadedBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Field;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Dev-only check that tourists accepted just before a normal server stop are paid, once. Started by
 * {@code tools/verify-tourism-restart.sh}, which boots each world three times and judges the result.
 *
 * <p>This class only acts and reports. It places two standing tourists next to the destination's
 * platform, so dwell time, acceptance, batching and payment are the mod's own. Then it logs what the
 * town holds as {@code TOURISM_STATE} lines. It never pays or flushes anything, writes no file, and
 * reads the waiting batch without changing it. {@code tools/tourism_restart_evidence.py} knows the
 * expected money and compares the boots.
 */
public final class TourismRestartScenario {
    private static final Logger LOGGER = LoggerFactory.getLogger("BusinessCraft/TourismRestart");
    /** {@code control:seed}, {@code shutdown:audit} and so on. */
    private static final String PROPERTY = System.getProperty("businesscraft.tourismRestart");
    private static final String ORIGIN = "Origin", DESTINATION = "Destination";
    private static final int VISITORS = 2, BLOCKS = 400, START_MONEY = 100, BONUS_ROOM = 1000;
    private static final int BUILD_TICK = 40, TIMEOUT_TICKS = 1200;
    /** Long enough for a tourist who wrongly came back to dwell, be accepted and be paid again. */
    private static final int WATCH_TICKS = 260;
    private static final long WATCH_MILLIS = 10_000;

    private static ServerLevel world;
    private static int ticks;
    private static long firstTickAt;
    private static boolean stopping;

    private TourismRestartScenario() {
    }

    static boolean active() {
        return PROPERTY != null;
    }

    /** Runs right after the towns and their platforms have ticked. */
    static void tick(ServerLevel level) {
        if (stopping) {
            return;
        }
        world = level;
        ticks++;
        try {
            if ("seed".equals(phase())) {
                seed(level);
            } else {
                watch(level);
            }
        } catch (RuntimeException problem) {
            fail(problem);
            stop(level);
        }
    }

    /**
     * Both loaders report to the dev telemetry first when the server stops, before the mod pays the
     * waiting arrivals. This is the state the shutdown hook finds.
     */
    public static void onServerStopping() {
        if (active() && world != null) {
            try {
                record("stopping");
            } catch (RuntimeException problem) {
                fail(problem);
            }
        }
    }

    private static void seed(ServerLevel level) {
        if (ticks < BUILD_TICK) {
            return;
        }
        if (ticks == BUILD_TICK) {
            build(level);
            record("start");
            return;
        }
        Town destination = town(level, DESTINATION);
        boolean paid = !destination.getPaymentBoard().getAllRewards().isEmpty() || destination.getTotalTouristsArrived() > 0;
        // The shutdown case leaves in the very tick that accepted both tourists.
        if (caseName().equals("shutdown") && (paid || waiting(level, destination).tourists() >= VISITORS)) {
            record("accepted");
            stop(level);
        } else if (caseName().equals("control") && paid) {
            record("paid");
            stop(level);
        } else if (ticks > BUILD_TICK + TIMEOUT_TICKS) {
            throw new IllegalStateException("the tourists were never accepted");
        }
    }

    private static void watch(ServerLevel level) {
        if (ticks == 1) {
            firstTickAt = System.currentTimeMillis();
            record("loaded");
        } else if (ticks > WATCH_TICKS && System.currentTimeMillis() - firstTickAt >= WATCH_MILLIS) {
            record("settled");
            stop(level);
        }
    }

    private static void build(ServerLevel level) {
        TownManager manager = TownManager.get(level);
        if (!manager.getAllTowns().isEmpty()) {
            throw new IllegalStateException("not an empty world");
        }
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 0, 0);
        BlockPos at = new BlockPos(0, y, 0);
        Town destination = manager.getTown(MultiplayerSmokeServer.placeTown(level, at, DESTINATION));
        Town origin = manager.getTown(MultiplayerSmokeServer.placeTown(level, at.south(BLOCKS), ORIGIN));
        if (!ShowcasePlatformPlacement.ensure(level, at)) {
            throw new IllegalStateException("the platform was not placed");
        }
        for (Town town : List.of(origin, destination)) {
            // No tourists of their own, or they would join the two under test.
            town.setTouristSpawningEnabled(false);
            town.setPendingTouristSpawns(0);
        }
        origin.setTouristCount(VISITORS);
        destination.addResource(Currency.ledgerId(), START_MONEY - destination.getResourceCount(Currency.ledgerId()));
        if (destination.getStorageCap(Currency.ledgerId()) < START_MONEY + BONUS_ROOM) {
            destination.getUpgrades().addFlatModifier("storage_cap_all", START_MONEY + BONUS_ROOM);
        }
        // Without a player, Minecraft stops ticking block entities after 15 s unless a chunk is forced.
        BlockPos platform = ShowcasePlatformPlacement.interfacePos(at);
        for (BlockPos pos : List.of(at, platform, platform.north(4))) {
            level.setChunkForced(pos.getX() >> 4, pos.getZ() >> 4, true);
        }
        for (int i = 0; i < VISITORS; i++) {
            TouristEntity tourist = new TouristEntity(CommonModEntityTypes.TOURIST.get(), level, origin, null,
                    destination.getId(), destination.getName());
            // The journey itself is scripted. Everything after it is not.
            tourist.applyDisplaySample(origin.getName(), destination.getName(), TouristType.SIGHTSEER, BLOCKS);
            tourist.setNoAi(true);
            tourist.setNoGravity(true);
            tourist.setPos(platform.getX() + 0.5, platform.getY(), platform.getZ() - 2.5 - 2 * i);
            level.addFreshEntity(tourist);
        }
    }

    /** The same call as an operator typing {@code stop}. */
    private static void stop(ServerLevel level) {
        stopping = true;
        var server = level.getServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "stop");
    }

    // ---- Looking, without touching ---------------------------------------------------------------

    private record Waiting(boolean platformLive, int tourists, double blocks) {
    }

    private static void record(String point) {
        Town destination = town(world, DESTINATION);
        Waiting waiting = waiting(world, destination);
        TownInterfaceEntity centre = LoadedBlockEntities.get(world, destination.getPosition(), TownInterfaceEntity.class);
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("loader", PlatformAccess.platform.getPlatformName());
        state.put("case", caseName());
        state.put("phase", phase());
        state.put("point", point);
        state.put("tick", ticks);
        state.put("town", destination.getId().toString());
        state.put("origin", town(world, ORIGIN).getId().toString());
        state.put("centreLinked", centre != null && centre.getTown() == destination);
        // The service forgets a town in the first tick without its platform.
        state.put("platformLive", waiting.platformLive());
        state.put("pendingVisitors", waiting.tourists());
        state.put("pendingBlocks", waiting.blocks());
        state.put("standingTourists", world.getEntitiesOfClass(TouristEntity.class,
                new AABB(destination.getPosition()).inflate(64), tourist -> !tourist.isRemoved()).size());
        state.put("visitors", destination.getTotalTouristsArrived());
        state.put("treasury", destination.getResourceCount(Currency.ledgerId()));
        state.put("rewards", destination.getPaymentBoard().getAllRewards().stream().map(TourismRestartScenario::reward).toList());
        state.put("settings", settings());
        LOGGER.info("TOURISM_STATE {}", new Gson().toJson(state));
    }

    private static Map<String, Object> reward(RewardEntry reward) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", reward.getId().toString());
        row.put("source", reward.getSource().name());
        row.put("status", reward.getStatus().name());
        row.put("emeralds", reward.getRewards().stream().filter(Currency::is).mapToInt(stack -> stack.getCount()).sum());
        row.put("stacks", reward.getRewards().size());
        row.put("tourists", reward.getMetadata().get("touristCount"));
        row.put("blocks", reward.getTravelDistanceMeters());
        return row;
    }

    /** What is in force, not what the file says. */
    private static Map<String, Object> settings() {
        Map<String, Object> rows = new LinkedHashMap<>();
        rows.put("blocksPerEmerald", EconomyConfig.get().metersPerEmerald);
        rows.put("minimumBlocks", EconomyConfig.get().minPayoutDistance);
        rows.put("curve", EconomyConfig.get().payoutCurveExponent);
        rows.put("milestones", EconomyConfig.get().milestonesEnabled);
        rows.put("bonus", TouristConfig.get().arrivalReward.name());
        rows.put("bonusPercent", TouristConfig.get().arrivalRewardSize);
        rows.put("production", ProductionConfig.get().enabled);
        rows.put("contracts", ContractConfig.get().enabled);
        return rows;
    }

    /** Reads the private batch, so production code needs no accessor for this check. */
    private static Waiting waiting(ServerLevel level, Town town) {
        PlatformTouristService service = TownManager.get(level).getPlatformTourists();
        Object runtime = ((Map<?, ?>) field(service, "runtimes")).get(town.getId());
        if (runtime == null) {
            return new Waiting(false, 0, 0);
        }
        int tourists = 0;
        double blocks = 0;
        for (Object batch : ((Map<?, ?>) field(field(runtime, "visitBuffer"), "visitors")).values()) {
            tourists += (Integer) field(batch, "count");
            blocks += (Double) field(batch, "totalDistance");
        }
        return new Waiting(true, tourists, blocks);
    }

    private static Object field(Object owner, String name) {
        try {
            Field field = owner.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return field.get(owner);
        } catch (ReflectiveOperationException moved) {
            throw new IllegalStateException(owner.getClass().getSimpleName() + "." + name + " changed, update this scenario", moved);
        }
    }

    private static Town town(ServerLevel level, String name) {
        List<Town> found = TownManager.get(level).getAllTowns().values().stream()
                .filter(town -> name.equals(town.getName())).toList();
        if (found.size() != 1) {
            throw new IllegalStateException(found.size() + " towns are called " + name);
        }
        return found.get(0);
    }

    private static String caseName() {
        return PROPERTY.split(":")[0];
    }

    private static String phase() {
        return PROPERTY.split(":")[1];
    }

    private static void fail(RuntimeException problem) {
        LOGGER.error("TOURISM_FAIL {}", PROPERTY, problem);
    }
}
