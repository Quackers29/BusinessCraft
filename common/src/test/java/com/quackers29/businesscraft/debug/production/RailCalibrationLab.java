package com.quackers29.businesscraft.debug.production;

import com.google.gson.Gson;
import com.quackers29.businesscraft.client.showcase.ProductionRailPlan;
import com.quackers29.businesscraft.client.showcase.ShowcaseProductionLayout;
import com.quackers29.businesscraft.config.EconomyConfig;
import com.quackers29.businesscraft.config.TouristConfig;
import com.quackers29.businesscraft.town.data.VisitorProcessingHelper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Opt-in headless calibration emitter matching the JSONL schema emitted by live
 * {@code RailCalibrationScenario} runs on Forge and Fabric.
 *
 * <p>Run via {@code ./gradlew :common:railCalibration -Dcal.mode=control -Dcal.plan=120-chain}.
 */
@EnabledIfSystemProperty(named = "cal.output", matches = ".+")
class RailCalibrationLab {
    private static final Gson GSON = new Gson();

    private final Path output = Path.of(System.getProperty("cal.output", "build/rail-calibration/headless"));
    private final String mode = System.getProperty("cal.mode", "control").trim().toLowerCase(Locale.ROOT);
    private final String planRaw = System.getProperty("cal.plan", "120-chain").trim();
    private final double hours = Double.parseDouble(System.getProperty("cal.hours", "1"));
    private final double scale = Double.parseDouble(System.getProperty("cal.scale", "20"));
    private final long seed = Long.parseLong(System.getProperty("cal.seed", "29"));
    private final String targetRaw = System.getProperty("cal.targetLink", "0>4").trim();
    private final String runId = System.getProperty("cal.runId", "headless-" + mode + "-s" + seed);
    private final String revision = System.getProperty("cal.revision", "unknown");
    private final String fullRevision = System.getProperty("cal.fullRevision", revision);
    private final boolean dirty = Boolean.parseBoolean(System.getProperty("cal.dirty", "false"));
    private final long disconnectMs = Long.parseLong(System.getProperty("cal.disconnectMs", "360000"));
    private final long headwayMs = Long.parseLong(System.getProperty("cal.headwayMs", "120000"));
    private final double speedBlocksPerSec = Double.parseDouble(System.getProperty("cal.speedBlocksPerSec", "6.0"));

    private long seq;
    private long batchSeq;
    private final List<String> lines = new ArrayList<>();
    private final Map<Integer, String> keysByIndex = new LinkedHashMap<>();
    /** [0] offered, [1] empty, [2] blocked, [3] occupied, [4] boarded, [5] completed */
    private final Map<String, int[]> slotStats = new LinkedHashMap<>();

    @Test
    void run() throws IOException {
        Files.createDirectories(output);
        ProductionRailPlan plan = ProductionRailPlan.parse(planRaw);
        String[] tp = targetRaw.split(">");
        int targetFrom = Integer.parseInt(tp[0].trim());
        int targetTo = Integer.parseInt(tp[1].trim());
        for (int i = 0; i < ShowcaseProductionLayout.TOWNS.size(); i++) {
            keysByIndex.put(i, ShowcaseProductionLayout.TOWNS.get(i).name().toLowerCase(Locale.ROOT));
        }
        String targetLinkKey = keysByIndex.get(targetFrom) + ">" + keysByIndex.get(targetTo);

        // Emit events inside the observer; run_info is inserted at index 0 once settings are loaded,
        // or written with current bundled defaults (ProductionSimulation loads the same bundled CSVs/defaults).
        boolean[] disconnected = {false};
        boolean[] restored = {false};
        long[] disconnectAt = {-1L};
        int[] initialTargetPaid = {0};

        seq = 1; // Reserve the first record for run_info.
        List<String> eventLines = new ArrayList<>();
        SimTransit.Observer observer = new SimTransit.Observer() {
            @Override
            public boolean includeLink(int from, int to) {
                if ("single-link".equals(mode)) {
                    return from == targetFrom && to == targetTo;
                }
                return true;
            }

            @Override
            public boolean canDepart(int from, int to, long nowMs) {
                if ("disconnect-restore".equals(mode)) {
                    if (disconnected[0] && nowMs - disconnectAt[0] >= disconnectMs) {
                        disconnected[0] = false;
                        restored[0] = true;
                        Map<String, Object> ev = new LinkedHashMap<>();
                        ev.put("event", "service_change");
                        ev.put("link", targetLinkKey);
                        ev.put("state", "restored");
                        ev.put("reason", "headless_restored_service");
                        addEvent(eventLines, ev, nowMs);
                    }
                    if (disconnected[0] && from == targetFrom && to == targetTo) {
                        return false;
                    }
                }
                return true;
            }

            @Override
            public void onSlot(int from, int to, String outcome, long nowMs) {
                String lkey = keysByIndex.get(from) + ">" + keysByIndex.get(to);
                int[] s = slotStats.computeIfAbsent(lkey, k -> new int[6]);
                s[0]++;
                switch (outcome) {
                    case "empty" -> s[1]++;
                    case "blocked" -> s[2]++;
                    case "occupied" -> s[3]++;
                    default -> {
                    }
                }
            }

            @Override
            public void onBoard(String riderId, int from, int to, long nowMs, double trackLength,
                    long travelMs, long dwellMs) {
                String fk = keysByIndex.get(from);
                String tk = keysByIndex.get(to);
                slotStats.computeIfAbsent(fk + ">" + tk, k -> new int[6])[4]++;
                Map<String, Object> ev = new LinkedHashMap<>();
                ev.put("event", "board");
                ev.put("rider_id", riderId);
                ev.put("origin_key", fk);
                ev.put("dest_key", tk);
                ev.put("link", fk + ">" + tk);
                ev.put("distance_raw", 0.0);
                addEvent(eventLines, ev, nowMs);

                Map<String, Object> dep = new LinkedHashMap<>();
                dep.put("event", "depart");
                dep.put("rider_id", riderId);
                dep.put("origin_key", fk);
                dep.put("dest_key", tk);
                dep.put("link", fk + ">" + tk);
                dep.put("direction", "VIRTUAL");
                dep.put("scheduled_ride_ms", travelMs);
                dep.put("scheduled_dwell_ms", dwellMs);
                dep.put("distance_raw", 0.0);
                addEvent(eventLines, dep, nowMs);
            }

            @Override
            public void onArrive(String riderId, int from, int to, long nowMs, double rawDistance,
                    double straightLine, double creditedDistance, long elapsedMs,
                    int fare, long treasuryBefore, long treasuryAfter,
                    double treasuryExactBefore, double treasuryExactAfter) {
                String fk = keysByIndex.get(from);
                String tk = keysByIndex.get(to);
                String lkey = fk + ">" + tk;
                slotStats.computeIfAbsent(lkey, k -> new int[6])[5]++;

                Map<String, Object> arrive = new LinkedHashMap<>();
                arrive.put("event", "cart_arrive");
                arrive.put("rider_id", riderId);
                arrive.put("origin_key", fk);
                arrive.put("dest_key", tk);
                arrive.put("link", lkey);
                arrive.put("distance_raw", round3(rawDistance));
                addEvent(eventLines, arrive, nowMs);

                Map<String, Object> dismount = new LinkedHashMap<>();
                dismount.put("event", "dismount");
                dismount.put("rider_id", riderId);
                dismount.put("origin_key", fk);
                dismount.put("dest_key", tk);
                dismount.put("link", lkey);
                dismount.put("distance_raw", round3(rawDistance));
                addEvent(eventLines, dismount, nowMs);

                Map<String, Object> accept = new LinkedHashMap<>();
                accept.put("event", "accept");
                accept.put("rider_id", riderId);
                accept.put("origin_key", fk);
                accept.put("dest_key", tk);
                accept.put("link", lkey);
                accept.put("raw_distance", round3(rawDistance));
                accept.put("straight_line", round3(straightLine));
                accept.put("credited_distance", round3(creditedDistance));
                accept.put("trip_ticks", Math.round(elapsedMs / (50.0 * scale)));
                accept.put("from_origin_observed", true);
                addEvent(eventLines, accept, nowMs);

                Map<String, Object> paid = new LinkedHashMap<>();
                paid.put("event", "batch_paid");
                paid.put("batch_id", "hb-" + (++batchSeq));
                paid.put("origin_key", fk);
                paid.put("dest_key", tk);
                paid.put("link", lkey);
                paid.put("riders", 1);
                paid.put("member_ids", List.of(riderId));
                paid.put("avg_distance", round3(creditedDistance));
                paid.put("board_fare", fare);
                paid.put("treasury_before", treasuryBefore);
                paid.put("treasury_after", treasuryAfter);
                paid.put("treasury_delta_whole", treasuryAfter - treasuryBefore);
                paid.put("treasury_exact_before", round4(treasuryExactBefore));
                paid.put("treasury_exact_after", round4(treasuryExactAfter));
                paid.put("milestone_items", 0);
                addEvent(eventLines, paid, nowMs);

                if ("disconnect-restore".equals(mode) && from == targetFrom && to == targetTo
                        && !disconnected[0] && !restored[0]) {
                    initialTargetPaid[0]++;
                    if (initialTargetPaid[0] >= 1) {
                        disconnected[0] = true;
                        disconnectAt[0] = nowMs;
                        Map<String, Object> sc = new LinkedHashMap<>();
                        sc.put("event", "service_change");
                        sc.put("link", targetLinkKey);
                        sc.put("state", "disconnected");
                        sc.put("reason", "headless_removed_service");
                        addEvent(eventLines, sc, nowMs);
                    }
                }
            }
        };

        long wallStartMs = System.currentTimeMillis();
        var request = new ProductionSimulation.Request(hours, scale, seed, plan.spacing(), output.resolve("sim"));
        var result = ProductionSimulation.run(request, new SimTransit(plan, observer, headwayMs, speedBlocksPerSec), true);
        long wallElapsedMs = System.currentTimeMillis() - wallStartMs;

        // Preserve integer clocks and budgets. Decoding untyped JSON converts them to doubles.
        Map<String, Object> info = buildRunInfo(plan, targetFrom, targetTo, targetLinkKey);
        lines.add(GSON.toJson(info));
        lines.addAll(eventLines);
        Map<String, Object> slotSummary = new LinkedHashMap<>();
        for (var link : plan.links()) {
            if ("single-link".equals(mode) && (link.from() != targetFrom || link.to() != targetTo)) {
                continue;
            }
            String lkey = keysByIndex.get(link.from()) + ">" + keysByIndex.get(link.to());
            int[] s = slotStats.getOrDefault(lkey, new int[6]);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("offered", s[0]);
            row.put("empty", s[1]);
            row.put("blocked", s[2]);
            row.put("occupied", s[3]);
            row.put("completed", s[5]);
            row.put("unfinished", Math.max(0, s[4] - s[5]));
            slotSummary.put(lkey, row);
        }
        Map<String, Object> end = new LinkedHashMap<>();
        end.put("seq", ++seq);
        end.put("event", "run_end");
        end.put("tick", result.ticks());
        end.put("ticks", result.ticks());
        end.put("window_ticks", result.ticks());
        end.put("drain_ticks", 0L);
        end.put("real_wall_ms", wallElapsedMs);
        long elapsedEconomyMs = Math.round(result.ticks() * 50.0 * scale);
        end.put("economy_sim_ms", elapsedEconomyMs);
        end.put("sim_ms", elapsedEconomyMs);
        end.put("slot_summary", slotSummary);
        lines.add(GSON.toJson(end));

        Path jsonl = output.resolve("calibration.jsonl");
        Files.write(jsonl, lines, StandardCharsets.UTF_8);
        System.out.println("HEADLESS_CAL_OK " + jsonl.toAbsolutePath() + " events=" + lines.size()
                + " ticks=" + result.ticks());
    }

    private Map<String, Object> buildRunInfo(ProductionRailPlan plan, int targetFrom, int targetTo,
            String targetLinkKey) {
        List<Map<String, Object>> townsJson = new ArrayList<>();
        for (int i = 0; i < ShowcaseProductionLayout.TOWNS.size(); i++) {
            var spec = ShowcaseProductionLayout.TOWNS.get(i);
            Map<String, Object> t = new LinkedHashMap<>();
            t.put("index", i);
            t.put("key", keysByIndex.get(i));
            t.put("name", spec.name());
            t.put("x", plan.x(i));
            t.put("z", plan.z(i));
            t.put("biome", spec.biome());
            t.put("kit", spec.kit());
            townsJson.add(t);
        }

        List<Map<String, Object>> linksJson = new ArrayList<>();
        for (var link : plan.links()) {
            if ("single-link".equals(mode) && (link.from() != targetFrom || link.to() != targetTo)) {
                continue;
            }
            int dx = plan.x(link.from()) - plan.x(link.to());
            int dz = plan.z(link.from()) - plan.z(link.to());
            double straight = Math.sqrt((double) dx * dx + (double) dz * dz);
            double track = plan.length(link) - (plan.network().physical() ? 2.0 * ProductionRailPlan.STOP_OFFSET : 0.0);
            Map<String, Object> l = new LinkedHashMap<>();
            l.put("from_index", link.from());
            l.put("to_index", link.to());
            l.put("from_key", keysByIndex.get(link.from()));
            l.put("to_key", keysByIndex.get(link.to()));
            l.put("straight_line", round3(straight));
            l.put("track_length", round3(track));
            l.put("active_initially", true);
            linksJson.add(l);
        }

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
        settings.put("timeScale", scale);
        settings.put("headwayMs", headwayMs);
        settings.put("cartSpeedBlocksPerSec", speedBlocksPerSec);
        settings.put("timingModel", "scheduled_v1");
        settings.put("boardingMode", "headless_instant_headway");

        List<String> unmatched = new ArrayList<>();
        unmatched.add("headless_instant_boarding_on_" + (headwayMs / 1000L) + "s_sim_headway");
        unmatched.add("headless_per_origin_round_robin_vs_live_per_link_slot");
        unmatched.add("headless_flushes_immediately_1_rider_batches");
        unmatched.add("headless_scaled_clock_vs_realtime_cart");
        unmatched.add("scheduled_specific_destination_no_route_choice");
        if ("disconnect-restore".equals(mode)) {
            unmatched.add("disconnect_target_link_" + targetLinkKey);
        }

        Map<String, Object> info = new LinkedHashMap<>();
        info.put("schema_version", 2);
        info.put("seq", 1);
        info.put("event", "run_info");
        info.put("tick", 0);
        info.put("sim_ms", 0);
        info.put("run_id", runId);
        info.put("source", "headless");
        info.put("case_id", plan + "-" + mode);
        info.put("plan", plan.toString());
        info.put("mode", mode);
        info.put("target_link", targetLinkKey);
        info.put("revision", revision);
        info.put("full_revision", fullRevision);
        info.put("dirty", dirty);
        info.put("seed", seed);
        info.put("towns", townsJson);
        info.put("links", linksJson);
        info.put("settings", settings);
        info.put("unmatched_inputs", unmatched);
        info.put("scripted_steps", List.of("scheduled_virtual_trip", "headless_biome_kits"));
        info.put("replay_command", "./gradlew :common:railCalibration -Dcal.mode=" + mode
                + " -Dcal.plan=" + plan + " -Dcal.seed=" + seed + " -Dcal.hours=" + hours + " -Dcal.scale=" + scale);
        return info;
    }

    private void addEvent(List<String> out, Map<String, Object> payload, long simMs) {
        payload.put("seq", ++seq);
        payload.put("tick", Math.round(simMs / (50.0 * scale)));
        payload.put("sim_ms", simMs);
        out.add(GSON.toJson(payload));
    }

    private static double round3(double v) {
        return Math.round(v * 1000.0) / 1000.0;
    }

    private static double round4(double v) {
        return Math.round(v * 10000.0) / 10000.0;
    }
}
