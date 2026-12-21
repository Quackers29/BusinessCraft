package com.quackers29.businesscraft.client.showcase;

import com.google.gson.Gson;
import com.quackers29.businesscraft.config.EconomyConfig;
import com.quackers29.businesscraft.config.TouristConfig;
import com.quackers29.businesscraft.economy.JourneyProgress;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.TownManager;
import com.quackers29.businesscraft.town.data.VisitorProcessingHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.vehicle.Minecart;
import net.minecraft.world.level.block.Blocks;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Opt-in live calibration harness for comparing real Minecraft rail journeys (Forge/Fabric)
 * against the headless {@code SimTransit} model.
 *
 * <p>Enabled only when {@value #MODE_PROPERTY} is set ({@code single-link}, {@code control}, or
 * {@code disconnect-restore}). Emits structured {@code CAL_EVENT {...}} lines consumed by
 * {@code tools/rail_calibration.py} without changing existing {@code production-events-*.csv}
 * logs or {@code verify-network} behavior.
 */
public final class RailCalibrationScenario {
    private static final Logger LOGGER = LoggerFactory.getLogger("BusinessCraft/RailCal");
    private static final Gson GSON = new Gson();

    public static final String MODE_PROPERTY = "businesscraft.calibration.mode";
    public static final String RUN_ID_PROPERTY = "businesscraft.calibration.runId";
    public static final String REVISION_PROPERTY = "businesscraft.calibration.revision";
    public static final String FULL_REVISION_PROPERTY = "businesscraft.calibration.fullRevision";
    public static final String DIRTY_PROPERTY = "businesscraft.calibration.dirty";
    public static final String LOADER_PROPERTY = "businesscraft.calibration.loader";
    public static final String TICKS_PROPERTY = "businesscraft.calibration.ticks";
    public static final String TARGET_LINK_PROPERTY = "businesscraft.calibration.targetLink";
    public static final String MIN_TRIPS_PROPERTY = "businesscraft.calibration.minTrips";
    public static final String DISCONNECT_TICKS_PROPERTY = "businesscraft.calibration.disconnectTicks";
    public static final String INBOUND_CART_PROPERTY = "businesscraft.calibration.inboundCart";
    public static final String DEPART_DELAY_PROPERTY = "businesscraft.calibration.departDelayTicks";
    public static final String HEADWAY_TICKS_PROPERTY = "businesscraft.calibration.headwayTicks";

    private static final int SETTLE_TICKS = 120;
    private static final int PHASE_TIMEOUT_TICKS = 3600;
    private static final int BROKEN_RAIL_COUNT = 3;

    private static final String MODE = System.getProperty(MODE_PROPERTY, "").trim().toLowerCase(Locale.ROOT);
    private static final boolean ENABLED = MODE.equals("single-link") || MODE.equals("control")
            || MODE.equals("disconnect-restore");
    private static final String INBOUND_CART = System.getProperty(INBOUND_CART_PROPERTY, "hold")
            .trim().toLowerCase(Locale.ROOT);
    private static final boolean REMOVE_EMPTY_INBOUND = INBOUND_CART.equals("remove-empty");
    private static final boolean PROTECT_INBOUND = INBOUND_CART.equals("protect-inbound");
    private static final int DEPART_DELAY_TICKS = Integer.parseInt(
            System.getProperty(DEPART_DELAY_PROPERTY, "20").trim());
    private static final int HEADWAY_TICKS = Integer.parseInt(
            System.getProperty(HEADWAY_TICKS_PROPERTY, "0").trim());

    private enum CausalPhase {
        INITIAL,
        DISCONNECTED,
        RESTORED,
        SETTLING,
        DONE
    }

    private static boolean initialized;
    private static long startTick;
    private static long seq;
    private static long batchSeq;
    private static ServerLevel currentLevel;
    private static ProductionRailPlan currentPlan;
    private static final Map<UUID, String> TOWN_KEYS_BY_ID = new HashMap<>();
    private static final Map<Integer, String> TOWN_KEYS_BY_INDEX = new HashMap<>();
    private static final List<UUID> TOWN_IDS = new ArrayList<>();
    private static final List<BlockPos> TOWN_POS = new ArrayList<>();
    private static final Set<String> DECLARED_LINKS = new HashSet<>();
    private static final Map<String, Integer> LINK_PAID_RIDERS = new HashMap<>();
    private static final Map<String, Integer> LINK_RESTORED_PAID = new HashMap<>();
    private static final Map<String, Integer> LINK_BOARDED = new HashMap<>();
    private static final Map<String, Deque<String>> PENDING_ACCEPTED = new HashMap<>();
    private static final Set<String> BOARDED_RIDERS = new HashSet<>();
    private static final Map<String, double[]> DISTANCE_BREAKDOWN = new HashMap<>();
    private static final Map<Integer, Minecart> TERMINATING_CARTS = new HashMap<>();
    /** [0] offered, [1] empty, [2] blocked, [3] occupied, [4] completed */
    private static final Map<String, int[]> SLOT_STATS = new HashMap<>();
    private static long startWallMs;
    private static long drainStartTick;

    private static int targetFrom = 0;
    private static int targetTo = 1;
    private static String targetLinkKey = "";
    private static int windowTicks = 3600;
    private static int minTrips = 1;
    private static int disconnectTicks = 800;
    private static CausalPhase phase = CausalPhase.INITIAL;
    private static long phaseStartTick;
    private static boolean targetDisconnected;
    private static boolean unaffectedBoardedDuringDisconnect;
    private static final List<BlockPos> BROKEN_RAILS = new ArrayList<>();
    private static boolean finished;
    private static int settleRemaining;
    private static int settleElapsed;
    private static long windowEndTick;

    private RailCalibrationScenario() {
    }

    public static boolean enabled() {
        return ENABLED;
    }

    public static boolean active() {
        return ENABLED && initialized && !finished;
    }

    public static boolean isFinished() {
        return finished;
    }

    public static boolean isDraining() {
        return ENABLED && initialized && (phase == CausalPhase.SETTLING || phase == CausalPhase.DONE);
    }

    public static boolean removeEmptyInboundCart() {
        return ENABLED && (REMOVE_EMPTY_INBOUND || PROTECT_INBOUND);
    }

    public static boolean protectInboundCart() {
        return ENABLED && PROTECT_INBOUND;
    }

    public static int headwayTicks() {
        return ENABLED ? HEADWAY_TICKS : 0;
    }

    public static long startTick() {
        return startTick;
    }

    public static void recordSlot(int from, int to, String outcome) {
        if (!active()) {
            return;
        }
        String lkey = TOWN_KEYS_BY_INDEX.get(from) + ">" + TOWN_KEYS_BY_INDEX.get(to);
        int[] s = SLOT_STATS.computeIfAbsent(lkey, k -> new int[5]);
        s[0]++;
        switch (outcome) {
            case "empty" -> s[1]++;
            case "blocked" -> s[2]++;
            case "occupied" -> s[3]++;
            default -> {
            }
        }
    }

    public static int departDelayTicks() {
        return ENABLED ? DEPART_DELAY_TICKS : 20;
    }

    public static boolean isLinkDisconnected(int from, int to) {
        if (!ENABLED || !initialized) {
            return false;
        }
        return targetDisconnected && from == targetFrom && to == targetTo;
    }

    /** Restricts a {@code single-link} run to only the selected link in {@code plan}. */
    static boolean shouldIncludeLink(int from, int to) {
        if (!ENABLED || !MODE.equals("single-link")) {
            return true;
        }
        parseTargetLink();
        return from == targetFrom && to == targetTo;
    }

    private static void parseTargetLink() {
        String raw = System.getProperty(TARGET_LINK_PROPERTY, "0>4").trim();
        String[] parts = raw.split(">");
        if (parts.length == 2) {
            targetFrom = Integer.parseInt(parts[0].trim());
            targetTo = Integer.parseInt(parts[1].trim());
        }
    }

    static void setup(ServerLevel level, ProductionRailPlan plan, List<BlockPos> positions, List<UUID> ids) {
        if (!ENABLED) {
            return;
        }
        parseTargetLink();
        currentLevel = level;
        currentPlan = plan;
        startTick = level.getGameTime();
        phaseStartTick = startTick;
        seq = 0;
        batchSeq = 0;
        finished = false;
        targetDisconnected = false;
        unaffectedBoardedDuringDisconnect = false;
        phase = CausalPhase.INITIAL;
        windowTicks = Integer.parseInt(System.getProperty(TICKS_PROPERTY, MODE.equals("single-link") ? "2400" : "4800"));
        minTrips = Integer.parseInt(System.getProperty(MIN_TRIPS_PROPERTY, MODE.equals("single-link") ? "2" : "1"));
        disconnectTicks = Integer.parseInt(System.getProperty(DISCONNECT_TICKS_PROPERTY, "800"));

        TOWN_KEYS_BY_ID.clear();
        TOWN_KEYS_BY_INDEX.clear();
        TOWN_IDS.clear();
        TOWN_POS.clear();
        DECLARED_LINKS.clear();
        LINK_PAID_RIDERS.clear();
        LINK_RESTORED_PAID.clear();
        LINK_BOARDED.clear();
        PENDING_ACCEPTED.clear();
        BOARDED_RIDERS.clear();
        DISTANCE_BREAKDOWN.clear();
        TERMINATING_CARTS.clear();
        SLOT_STATS.clear();
        BROKEN_RAILS.clear();
        startWallMs = System.currentTimeMillis();
        drainStartTick = -1L;

        TOWN_IDS.addAll(ids);
        TOWN_POS.addAll(positions);

        List<Map<String, Object>> townsJson = new ArrayList<>();
        for (int i = 0; i < ShowcaseProductionLayout.TOWNS.size(); i++) {
            var spec = ShowcaseProductionLayout.TOWNS.get(i);
            String key = spec.name().toLowerCase(Locale.ROOT);
            TOWN_KEYS_BY_ID.put(ids.get(i), key);
            TOWN_KEYS_BY_INDEX.put(i, key);
            Map<String, Object> t = new LinkedHashMap<>();
            t.put("index", i);
            t.put("key", key);
            t.put("name", spec.name());
            t.put("id", ids.get(i).toString());
            t.put("x", positions.get(i).getX());
            t.put("z", positions.get(i).getZ());
            t.put("biome", spec.biome());
            t.put("kit", spec.kit());
            townsJson.add(t);
        }

        targetLinkKey = TOWN_KEYS_BY_INDEX.get(targetFrom) + ">" + TOWN_KEYS_BY_INDEX.get(targetTo);

        List<Map<String, Object>> linksJson = new ArrayList<>();
        for (var link : plan.links()) {
            if (!shouldIncludeLink(link.from(), link.to())) {
                continue;
            }
            String fk = TOWN_KEYS_BY_INDEX.get(link.from());
            String tk = TOWN_KEYS_BY_INDEX.get(link.to());
            String lkey = fk + ">" + tk;
            DECLARED_LINKS.add(lkey);
            LINK_PAID_RIDERS.put(lkey, 0);
            LINK_RESTORED_PAID.put(lkey, 0);
            LINK_BOARDED.put(lkey, 0);
            BlockPos origin = positions.get(link.from());
            BlockPos dest = positions.get(link.to());
            double straight = Math.sqrt(origin.distSqr(dest));
            double track = plan.length(link) - 2.0 * ProductionRailPlan.STOP_OFFSET;
            Map<String, Object> l = new LinkedHashMap<>();
            l.put("from_index", link.from());
            l.put("to_index", link.to());
            l.put("from_key", fk);
            l.put("to_key", tk);
            l.put("from_id", ids.get(link.from()).toString());
            l.put("to_id", ids.get(link.to()).toString());
            l.put("straight_line", round3(straight));
            l.put("track_length", round3(track));
            l.put("active_initially", true);
            linksJson.add(l);
        }

        String loader = System.getProperty(LOADER_PROPERTY, "unknown");
        String runId = System.getProperty(RUN_ID_PROPERTY, loader + "-" + MODE + "-" + System.currentTimeMillis());
        String revision = System.getProperty(REVISION_PROPERTY, "unknown");
        String fullRevision = System.getProperty(FULL_REVISION_PROPERTY, revision);
        boolean dirty = Boolean.parseBoolean(System.getProperty(DIRTY_PROPERTY, "false"));

        Map<String, Object> settings = new LinkedHashMap<>();
        settings.put("metersPerEmerald", EconomyConfig.get().metersPerEmerald);
        settings.put("minPayoutDistance", EconomyConfig.get().minPayoutDistance);
        settings.put("payoutCurveExponent", EconomyConfig.get().payoutCurveExponent);
        settings.put("payoutReferenceBlocks", EconomyConfig.get().payoutReferenceBlocks);
        settings.put("payoutEmeraldsPerTouristAtReference", EconomyConfig.get().payoutEmeraldsPerTouristAtReference);
        settings.put("maxTravelDistanceMultiplier", TouristConfig.get().maxTravelDistanceMultiplier);
        settings.put("arrivalReward", TouristConfig.get().arrivalReward.name());
        settings.put("arrivalRewardSize", TouristConfig.get().arrivalRewardSize);
        settings.put("arrivalDwellTicks", VisitorProcessingHelper.ARRIVAL_DWELL_TICKS);
        settings.put("timeScale", ShowcaseProductionLayout.TIME_SCALE);
        settings.put("cartSpeedBlocksPerSec", 6.0);
        settings.put("windowTicks", windowTicks);
        settings.put("minTrips", minTrips);
        settings.put("inboundCart", INBOUND_CART);
        settings.put("departDelayTicks", DEPART_DELAY_TICKS);
        settings.put("headwayTicks", HEADWAY_TICKS);
        settings.put("boardingMode", HEADWAY_TICKS > 0 ? "live_minecart_scheduled_slots" : "live_minecart_wait_for_spawn");

        List<String> unmatched = new ArrayList<>();
        unmatched.add("live_entity_spawn_timing_not_seeded");
        if (HEADWAY_TICKS > 0) {
            unmatched.add("scheduled_slots_per_link_headway_" + HEADWAY_TICKS + "_ticks");
        } else {
            unmatched.add("live_waits_for_tourist_boarding_vs_headless_instant_headway");
        }
        unmatched.add("economy_time_scale_20x_vs_realtime_cart_0.3bpt");
        unmatched.add("scheduled_specific_destination_no_route_choice");
        if (MODE.equals("disconnect-restore")) {
            unmatched.add("disconnect_target_link_" + targetLinkKey);
        }

        Map<String, Object> info = new LinkedHashMap<>();
        info.put("schema_version", 2);
        info.put("event", "run_info");
        info.put("run_id", runId);
        info.put("source", loader);
        info.put("case_id", plan + "-" + MODE);
        info.put("plan", plan.toString());
        info.put("mode", MODE);
        info.put("target_link", targetLinkKey);
        info.put("inbound_cart", INBOUND_CART);
        info.put("depart_delay_ticks", DEPART_DELAY_TICKS);
        info.put("revision", revision);
        info.put("full_revision", fullRevision);
        info.put("dirty", dirty);
        info.put("seed", null);
        info.put("towns", townsJson);
        info.put("links", linksJson);
        info.put("settings", settings);
        info.put("unmatched_inputs", unmatched);
        info.put("scripted_steps", List.of("scripted_minecart_dispatcher", "forced_chunk_loading",
                "biome_kit_placement"));
        info.put("replay_command", "bash tools/verify-rail-calibration.sh " + loader + " " + MODE + " " + plan);

        initialized = true;
        emit(info, level.getGameTime());
        LOGGER.info("CAL_READY mode={} plan={} links={} target={} windowTicks={}",
                MODE, plan, DECLARED_LINKS.size(), targetLinkKey, windowTicks);
    }

    static void onTick(ServerLevel level) {
        if (!ENABLED || !initialized || finished) {
            return;
        }
        long now = level.getGameTime();
        long elapsed = now - startTick;
        if (!TERMINATING_CARTS.isEmpty()) {
            TERMINATING_CARTS.values().removeIf(c -> c == null || !c.isAlive());
        }

        if (phase == CausalPhase.SETTLING) {
            settleElapsed++;
            boolean pending = PENDING_ACCEPTED.values().stream().anyMatch(q -> !q.isEmpty());
            if (pending && settleElapsed < 600) {
                settleRemaining = Math.max(settleRemaining, 60);
            }
            if (--settleRemaining <= 0) {
                finish(level, now);
            }
            return;
        }

        if (MODE.equals("disconnect-restore")) {
            stepDisconnectRestore(level, now);
            return;
        }

        boolean allHaveMin = DECLARED_LINKS.stream().allMatch(k -> LINK_PAID_RIDERS.getOrDefault(k, 0) >= minTrips);
        if ((MODE.equals("single-link") && allHaveMin)
                || (elapsed >= windowTicks && allHaveMin)
                || elapsed >= windowTicks + PHASE_TIMEOUT_TICKS) {
            beginSettle(now);
        }
    }

    private static void stepDisconnectRestore(ServerLevel level, long now) {
        long phaseElapsed = now - phaseStartTick;
        switch (phase) {
            case INITIAL -> {
                if (LINK_PAID_RIDERS.getOrDefault(targetLinkKey, 0) >= 1) {
                    disconnectTarget(level, now);
                } else if (phaseElapsed >= PHASE_TIMEOUT_TICKS) {
                    LOGGER.warn("CAL_TIMEOUT phase=initial link={}", targetLinkKey);
                    beginSettle(now);
                }
            }
            case DISCONNECTED -> {
                if ((phaseElapsed >= disconnectTicks && unaffectedBoardedDuringDisconnect)
                        || phaseElapsed >= PHASE_TIMEOUT_TICKS) {
                    restoreTarget(level, now);
                }
            }
            case RESTORED -> {
                if (LINK_RESTORED_PAID.getOrDefault(targetLinkKey, 0) >= 1
                        || phaseElapsed >= PHASE_TIMEOUT_TICKS) {
                    beginSettle(now);
                }
            }
            default -> {
            }
        }
    }

    private static void disconnectTarget(ServerLevel level, long now) {
        targetDisconnected = true;
        phase = CausalPhase.DISCONNECTED;
        phaseStartTick = now;
        unaffectedBoardedDuringDisconnect = false;
        BlockPos origin = TOWN_POS.get(targetFrom);
        BlockPos dest = TOWN_POS.get(targetTo);
        Direction dir = Direction.getNearest(dest.getX() - origin.getX(), 0, dest.getZ() - origin.getZ());
        BlockPos start = origin.relative(dir, ProductionRailPlan.STOP_OFFSET);
        BlockPos end = dest.relative(dir.getOpposite(), ProductionRailPlan.STOP_OFFSET);
        int mid = start.distManhattan(end) / 2;
        BROKEN_RAILS.clear();
        for (int i = 0; i < BROKEN_RAIL_COUNT; i++) {
            BlockPos at = start.relative(dir, Math.max(1, mid + i));
            BROKEN_RAILS.add(at);
            level.setBlock(at, Blocks.AIR.defaultBlockState(), 3);
        }
        var entity = MultiplayerSmokeServer.townEntity(level, origin);
        entity.setTouristSpawningEnabled(false);
        entity.setChanged();

        Map<String, Object> ev = new LinkedHashMap<>();
        ev.put("event", "service_change");
        ev.put("link", targetLinkKey);
        ev.put("state", "disconnected");
        ev.put("reason", "removed_" + BROKEN_RAIL_COUNT + "_rail_blocks_and_disabled_spawning");
        emit(ev, now);
    }

    private static void restoreTarget(ServerLevel level, long now) {
        for (BlockPos at : BROKEN_RAILS) {
            level.setBlock(at, Blocks.RAIL.defaultBlockState(), 3);
        }
        BROKEN_RAILS.clear();
        BlockPos origin = TOWN_POS.get(targetFrom);
        var entity = MultiplayerSmokeServer.townEntity(level, origin);
        entity.setTouristSpawningEnabled(true);
        entity.setChanged();
        targetDisconnected = false;
        phase = CausalPhase.RESTORED;
        phaseStartTick = now;

        Map<String, Object> ev = new LinkedHashMap<>();
        ev.put("event", "service_change");
        ev.put("link", targetLinkKey);
        ev.put("state", "restored");
        ev.put("reason", "restored_rail_blocks_and_reenabled_spawning");
        emit(ev, now);
    }

    private static void beginSettle(long now) {
        phase = CausalPhase.SETTLING;
        settleRemaining = SETTLE_TICKS;
        settleElapsed = 0;
        windowEndTick = now;
        drainStartTick = now;
    }

    private static void finish(ServerLevel level, long now) {
        Map<String, Object> townTotals = new LinkedHashMap<>();
        for (int i = 0; i < TOWN_IDS.size(); i++) {
            Town town = TownManager.get(level).getTown(TOWN_IDS.get(i));
            if (town == null) {
                continue;
            }
            String key = TOWN_KEYS_BY_INDEX.get(i);
            long whole = town.getResourceCount("money");
            double exact = whole + town.getEconomy().getResources().getFractions().getOrDefault("money", 0.0);
            Map<String, Object> t = new LinkedHashMap<>();
            t.put("arrivals", town.getTotalTouristsArrived());
            t.put("distance", round3(town.getTotalTouristDistance()));
            t.put("money_whole", whole);
            t.put("money_exact", round4(exact));
            t.put("unclaimed_fares", town.getPaymentBoard().getUnclaimedRewards().size());
            t.put("pending_spawns", town.getPendingTouristSpawns());
            t.put("active_tourists", town.getTouristCount());
            townTotals.put(key, t);
        }
        Map<String, Object> slotSummary = new LinkedHashMap<>();
        for (String lkey : DECLARED_LINKS) {
            int[] s = SLOT_STATS.getOrDefault(lkey, new int[5]);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("offered", s[0]);
            row.put("empty", s[1]);
            row.put("blocked", s[2]);
            row.put("occupied", s[3]);
            row.put("completed", LINK_PAID_RIDERS.getOrDefault(lkey, 0));
            row.put("unfinished", Math.max(0, LINK_BOARDED.getOrDefault(lkey, 0) - LINK_PAID_RIDERS.getOrDefault(lkey, 0)));
            slotSummary.put(lkey, row);
        }
        long drainTicks = drainStartTick >= 0 ? Math.max(0L, now - drainStartTick) : 0L;
        Map<String, Object> end = new LinkedHashMap<>();
        end.put("event", "run_end");
        end.put("ticks", now - startTick);
        end.put("window_ticks", (windowEndTick > 0 ? windowEndTick : now) - startTick);
        end.put("drain_ticks", drainTicks);
        end.put("real_wall_ms", System.currentTimeMillis() - startWallMs);
        end.put("economy_sim_ms", Math.round((now - startTick) * 50.0 * ShowcaseProductionLayout.TIME_SCALE));
        end.put("slot_summary", slotSummary);
        end.put("town_totals", townTotals);
        emit(end, now);
        phase = CausalPhase.DONE;
        finished = true;
        LOGGER.info("CAL_DONE mode={} plan={} ticks={} paid={}", MODE, currentPlan, now - startTick,
                LINK_PAID_RIDERS.values().stream().mapToInt(Integer::intValue).sum());
    }

    public static void onCartDeparted(int from, int to, UUID passenger, Minecart cart,
            String direction, double rawDistance) {
        if (!active() || passenger == null) {
            return;
        }
        String fk = TOWN_KEYS_BY_INDEX.get(from);
        String tk = TOWN_KEYS_BY_INDEX.get(to);
        if (fk == null || tk == null) {
            return;
        }
        String lkey = fk + ">" + tk;
        Map<String, Object> ev = new LinkedHashMap<>();
        ev.put("event", "depart");
        ev.put("rider_id", passenger.toString());
        ev.put("origin_key", fk);
        ev.put("dest_key", tk);
        ev.put("link", lkey);
        ev.put("direction", direction);
        ev.put("vehicle_id", cart == null ? null : cart.getId());
        ev.put("distance_raw", round3(rawDistance));
        emit(ev, currentLevel.getGameTime());
    }

    public static void onCartArrived(int from, int to, UUID passenger, Minecart cart, double rawDistance) {
        if (!active() || passenger == null) {
            return;
        }
        String fk = TOWN_KEYS_BY_INDEX.get(from);
        String tk = TOWN_KEYS_BY_INDEX.get(to);
        if (fk == null || tk == null) {
            return;
        }
        String lkey = fk + ">" + tk;
        if (PROTECT_INBOUND && cart != null) {
            TERMINATING_CARTS.put(cart.getId(), cart);
        }
        Map<String, Object> ev = new LinkedHashMap<>();
        ev.put("event", "cart_arrive");
        ev.put("rider_id", passenger.toString());
        ev.put("origin_key", fk);
        ev.put("dest_key", tk);
        ev.put("link", lkey);
        ev.put("vehicle_id", cart == null ? null : cart.getId());
        ev.put("distance_raw", round3(rawDistance));
        emit(ev, currentLevel.getGameTime());
    }

    public static void onTouristDismounted(UUID originId, UUID destinationId, UUID riderId,
            int entityId, int vehicleId, double rawDistance) {
        if (!active() || originId == null || destinationId == null || riderId == null) {
            return;
        }
        String fk = TOWN_KEYS_BY_ID.get(originId);
        String tk = TOWN_KEYS_BY_ID.get(destinationId);
        if (fk == null || tk == null) {
            return;
        }
        String lkey = fk + ">" + tk;
        Map<String, Object> ev = new LinkedHashMap<>();
        ev.put("event", "dismount");
        ev.put("rider_id", riderId.toString());
        ev.put("origin_key", fk);
        ev.put("dest_key", tk);
        ev.put("link", lkey);
        ev.put("entity_id", entityId);
        ev.put("vehicle_id", vehicleId);
        ev.put("distance_raw", round3(rawDistance));
        emit(ev, currentLevel.getGameTime());
        if (PROTECT_INBOUND) {
            // Discard terminating cart immediately during arrival processing, BEFORE
            // PlatformTouristService.tickTown() runs mountTouristsToVehicles() on the same tick.
            Minecart terminating = TERMINATING_CARTS.remove(vehicleId);
            if (terminating != null && terminating.isAlive()) {
                terminating.discard();
            }
        }
    }

    public static void onTouristDistanceSample(UUID originId, UUID destinationId, UUID riderId,
            int entityId, boolean riding, int vehicleId, double delta, double totalDistance) {
        if (!active() || riderId == null || !(delta > 0.0)) {
            return;
        }
        // [0] riding_blocks, [1] on_foot_blocks, [2] riding_samples, [3] on_foot_samples
        double[] stats = DISTANCE_BREAKDOWN.computeIfAbsent(riderId.toString(), k -> new double[4]);
        if (riding) {
            stats[0] += delta;
            stats[2] += 1;
        } else {
            stats[1] += delta;
            stats[3] += 1;
        }
    }

    public static void onTouristBoarded(UUID originId, UUID destinationId, UUID riderId,
            int entityId, int vehicleId, double rawDistance) {
        if (!active() || originId == null || destinationId == null || riderId == null) {
            return;
        }
        String fk = TOWN_KEYS_BY_ID.get(originId);
        String tk = TOWN_KEYS_BY_ID.get(destinationId);
        if (fk == null || tk == null) {
            return;
        }
        String lkey = fk + ">" + tk;
        BOARDED_RIDERS.add(riderId.toString());
        LINK_BOARDED.merge(lkey, 1, Integer::sum);
        if (phase == CausalPhase.DISCONNECTED && !lkey.equals(targetLinkKey)) {
            unaffectedBoardedDuringDisconnect = true;
        }
        Map<String, Object> ev = new LinkedHashMap<>();
        ev.put("event", "board");
        ev.put("rider_id", riderId.toString());
        ev.put("origin_key", fk);
        ev.put("dest_key", tk);
        ev.put("origin_id", originId.toString());
        ev.put("dest_id", destinationId.toString());
        ev.put("link", lkey);
        ev.put("entity_id", entityId);
        ev.put("vehicle_id", vehicleId);
        ev.put("distance_raw", round3(rawDistance));
        emit(ev, currentLevel.getGameTime());
    }

    public static void onTouristAccepted(UUID destinationId, UUID originId, UUID riderId, int entityId,
            double rawDistance, double straightLine, double creditedDistance, long tripTicks) {
        if (!active() || destinationId == null || originId == null || riderId == null) {
            return;
        }
        String fk = TOWN_KEYS_BY_ID.get(originId);
        String tk = TOWN_KEYS_BY_ID.get(destinationId);
        if (fk == null || tk == null) {
            return;
        }
        String lkey = fk + ">" + tk;
        String rid = riderId.toString();
        PENDING_ACCEPTED.computeIfAbsent(lkey, k -> new ArrayDeque<>()).addLast(rid);
        if (phase == CausalPhase.SETTLING) {
            settleRemaining = Math.max(settleRemaining, 60);
        }

        Map<String, Object> ev = new LinkedHashMap<>();
        ev.put("event", "accept");
        ev.put("rider_id", rid);
        ev.put("origin_key", fk);
        ev.put("dest_key", tk);
        ev.put("origin_id", originId.toString());
        ev.put("dest_id", destinationId.toString());
        ev.put("link", lkey);
        ev.put("entity_id", entityId);
        ev.put("raw_distance", round3(rawDistance));
        ev.put("straight_line", round3(straightLine));
        ev.put("credited_distance", round3(creditedDistance));
        ev.put("trip_ticks", tripTicks);
        ev.put("from_origin_observed", BOARDED_RIDERS.contains(rid));
        int[] thresholds = TouristConfig.get().levelDistances;
        int rank = JourneyProgress.levelForDistance(rawDistance, thresholds);
        int displayedXp = JourneyProgress.xpForDistance(rawDistance, rank, thresholds);
        ev.put("rank_before_accept", rank);
        ev.put("displayed_xp_before_accept", displayedXp);
        double[] bd = DISTANCE_BREAKDOWN.remove(rid);
        if (bd != null) {
            Map<String, Object> distMap = new LinkedHashMap<>();
            distMap.put("riding_blocks", round3(bd[0]));
            distMap.put("on_foot_blocks", round3(bd[1]));
            distMap.put("riding_samples", (int) bd[2]);
            distMap.put("on_foot_samples", (int) bd[3]);
            ev.put("distance_breakdown", distMap);
        }
        emit(ev, currentLevel.getGameTime());
    }

    public static void onTouristBatchPaid(Town destination, UUID originId, UUID rewardId, int riders,
            double avgDistance, int fare, long treasuryBefore, long treasuryAfter,
            double treasuryExactBefore, double treasuryExactAfter, int milestoneItems) {
        if (!active() || destination == null || originId == null) {
            return;
        }
        String fk = TOWN_KEYS_BY_ID.get(originId);
        String tk = TOWN_KEYS_BY_ID.get(destination.getId());
        if (fk == null || tk == null) {
            return;
        }
        String lkey = fk + ">" + tk;
        Deque<String> queue = PENDING_ACCEPTED.computeIfAbsent(lkey, k -> new ArrayDeque<>());
        List<String> members = new ArrayList<>();
        for (int i = 0; i < riders && !queue.isEmpty(); i++) {
            members.add(queue.removeFirst());
        }
        LINK_PAID_RIDERS.merge(lkey, riders, Integer::sum);
        if (phase == CausalPhase.RESTORED && lkey.equals(targetLinkKey)) {
            LINK_RESTORED_PAID.merge(lkey, riders, Integer::sum);
        }

        Map<String, Object> ev = new LinkedHashMap<>();
        ev.put("event", "batch_paid");
        ev.put("batch_id", "b-" + (++batchSeq));
        ev.put("reward_id", rewardId == null ? null : rewardId.toString());
        ev.put("origin_key", fk);
        ev.put("dest_key", tk);
        ev.put("origin_id", originId.toString());
        ev.put("dest_id", destination.getId().toString());
        ev.put("link", lkey);
        ev.put("riders", riders);
        ev.put("member_ids", members);
        ev.put("avg_distance", round3(avgDistance));
        ev.put("board_fare", fare);
        ev.put("treasury_before", treasuryBefore);
        ev.put("treasury_after", treasuryAfter);
        ev.put("treasury_delta_whole", treasuryAfter - treasuryBefore);
        ev.put("treasury_exact_before", round4(treasuryExactBefore));
        ev.put("treasury_exact_after", round4(treasuryExactAfter));
        ev.put("milestone_items", milestoneItems);
        emit(ev, currentLevel.getGameTime());
    }

    private static void emit(Map<String, Object> payload, long gameTick) {
        long relTick = Math.max(0L, gameTick - startTick);
        payload.put("seq", ++seq);
        payload.put("tick", relTick);
        payload.put("sim_ms", Math.round(relTick * 50.0 * ShowcaseProductionLayout.TIME_SCALE));
        LOGGER.info("CAL_EVENT {}", GSON.toJson(payload));
    }

    private static double round3(double v) {
        return Math.round(v * 1000.0) / 1000.0;
    }

    private static double round4(double v) {
        return Math.round(v * 10000.0) / 10000.0;
    }
}
