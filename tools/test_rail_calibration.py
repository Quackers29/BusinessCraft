#!/usr/bin/env python3
"""Unit tests for tools/rail_calibration.py (no Gradle or Minecraft required)."""

from __future__ import annotations

import json
from pathlib import Path
import tempfile
import unittest

import rail_calibration as rc


def base_info(source: str = "forge", mode: str = "single-link", links=None) -> dict:
    return {
        "schema_version": 1,
        "seq": 1,
        "event": "run_info",
        "tick": 0,
        "sim_ms": 0,
        "run_id": f"{source}-test-1",
        "source": source,
        "case_id": "120-chain",
        "plan": "120-chain",
        "mode": mode,
        "revision": "deadbeef",
        "seed": 29 if source == "headless" else None,
        "towns": [
            {"key": "a", "name": "Starterton", "x": 0, "z": 0},
            {"key": "b", "name": "Timbermill", "x": 0, "z": -120},
            {"key": "c", "name": "Highpeak", "x": 0, "z": -240},
        ],
        "links": links if links is not None else [
            {"from_key": "a", "to_key": "b", "straight_line": 120.0, "track_length": 106.0, "active_initially": True},
        ],
        "settings": {
            "metersPerEmerald": 100,
            "minPayoutDistance": 100,
            "payoutCurveExponent": 1.0,
            "payoutReferenceBlocks": 1000,
            "payoutEmeraldsPerTouristAtReference": 10,
            "maxTravelDistanceMultiplier": 2.0,
            "arrivalReward": "TREASURY",
            "arrivalRewardSize": 25,
            "timeScale": 20.0,
        },
        "unmatched_inputs": ["test_fixture"],
        "scripted_steps": ["synthetic"],
    }


def write_jsonl(directory: Path, name: str, events: list[dict]) -> Path:
    path = directory / name
    path.write_text("\n".join(json.dumps(e) for e in events) + "\n", encoding="utf-8")
    return path


class RailCalibrationTest(unittest.TestCase):
    def setUp(self) -> None:
        self.tmp = tempfile.TemporaryDirectory()
        self.dir = Path(self.tmp.name)

    def tearDown(self) -> None:
        self.tmp.cleanup()

    def test_passing_control_and_log_extraction(self) -> None:
        events = [
            base_info("forge", "single-link"),
            {"seq": 2, "event": "board", "tick": 100, "sim_ms": 5000, "rider_id": "r1",
             "origin_key": "a", "dest_key": "b", "link": "a>b"},
            {"seq": 3, "event": "dismount", "tick": 450, "sim_ms": 22500, "rider_id": "r1",
             "origin_key": "a", "dest_key": "b", "link": "a>b", "distance_raw": 106.5},
            {"seq": 4, "event": "accept", "tick": 490, "sim_ms": 24500, "rider_id": "r1",
             "origin_key": "a", "dest_key": "b", "link": "a>b",
             "raw_distance": 106.5, "straight_line": 120.0, "credited_distance": 106.5,
             "from_origin_observed": True},
            {"seq": 5, "event": "batch_paid", "tick": 520, "sim_ms": 26000, "batch_id": "b1",
             "reward_id": "rew1", "origin_key": "a", "dest_key": "b", "link": "a>b",
             "riders": 1, "member_ids": ["r1"], "avg_distance": 106.5,
             "board_fare": 1, "treasury_before": 0, "treasury_after": 0, "treasury_delta_whole": 0,
             "treasury_exact_before": 0.0, "treasury_exact_after": 0.25},
            {"seq": 6, "event": "run_end", "tick": 1000, "sim_ms": 50000},
        ]
        log = self.dir / "server.log"
        log.write_text("[INFO] noise\n" + "\n".join(f"[INFO] CAL_EVENT {json.dumps(e)}" for e in events) + "\n",
                       encoding="utf-8")
        res = rc.analyze_run(log)
        self.assertEqual(res["status"], "pass", res)
        self.assertEqual(res["totals"]["paid_riders"], 1)
        self.assertEqual(res["totals"]["board_fare"], 1)
        self.assertAlmostEqual(res["totals"]["treasury_exact"], 0.25)

    def test_batched_riders_counted_once_with_fractional_bonus(self) -> None:
        events = [
            base_info("forge", "single-link"),
            {"seq": 2, "event": "board", "tick": 10, "sim_ms": 500, "rider_id": "r1",
             "origin_key": "a", "dest_key": "b", "link": "a>b"},
            {"seq": 3, "event": "board", "tick": 12, "sim_ms": 600, "rider_id": "r2",
             "origin_key": "a", "dest_key": "b", "link": "a>b"},
            {"seq": 10, "event": "dismount", "tick": 390, "sim_ms": 19500, "rider_id": "r1",
             "origin_key": "a", "dest_key": "b", "link": "a>b"},
            {"seq": 11, "event": "dismount", "tick": 395, "sim_ms": 19750, "rider_id": "r2",
             "origin_key": "a", "dest_key": "b", "link": "a>b"},
            {"seq": 4, "event": "accept", "tick": 400, "sim_ms": 20000, "rider_id": "r1",
             "origin_key": "a", "dest_key": "b", "link": "a>b",
             "raw_distance": 150.0, "straight_line": 120.0, "credited_distance": 150.0,
             "from_origin_observed": True},
            {"seq": 5, "event": "accept", "tick": 405, "sim_ms": 20250, "rider_id": "r2",
             "origin_key": "a", "dest_key": "b", "link": "a>b",
             "raw_distance": 150.0, "straight_line": 120.0, "credited_distance": 150.0,
             "from_origin_observed": True},
            # 2 * 1.5 = 3 emeralds; 25% bonus = 0.75
            {"seq": 6, "event": "batch_paid", "tick": 430, "sim_ms": 21500, "batch_id": "b1",
             "reward_id": "rew1", "origin_key": "a", "dest_key": "b", "link": "a>b",
             "riders": 2, "member_ids": ["r1", "r2"], "avg_distance": 150.0,
             "board_fare": 3, "treasury_before": 0, "treasury_after": 0, "treasury_delta_whole": 0,
             "treasury_exact_before": 0.0, "treasury_exact_after": 0.75},
            {"seq": 7, "event": "run_end", "tick": 600, "sim_ms": 30000},
        ]
        res = rc.analyze_run(write_jsonl(self.dir, "batch.jsonl", events))
        self.assertEqual(res["status"], "pass", res)
        self.assertEqual(res["totals"]["paid_riders"], 2)
        self.assertEqual(res["totals"]["batches"], 1)

    def test_catches_duplicate_fare(self) -> None:
        events = [
            base_info("forge", "single-link"),
            {"seq": 2, "event": "board", "tick": 10, "sim_ms": 500, "rider_id": "r1",
             "origin_key": "a", "dest_key": "b", "link": "a>b"},
            {"seq": 3, "event": "accept", "tick": 400, "sim_ms": 20000, "rider_id": "r1",
             "origin_key": "a", "dest_key": "b", "link": "a>b",
             "raw_distance": 110.0, "straight_line": 120.0, "credited_distance": 110.0,
             "from_origin_observed": True},
            {"seq": 4, "event": "batch_paid", "tick": 420, "sim_ms": 21000, "batch_id": "b1",
             "reward_id": "rew1", "origin_key": "a", "dest_key": "b", "link": "a>b",
             "riders": 1, "member_ids": ["r1"], "avg_distance": 110.0,
             "board_fare": 1, "treasury_exact_before": 0.0, "treasury_exact_after": 0.25},
            {"seq": 5, "event": "batch_paid", "tick": 440, "sim_ms": 22000, "batch_id": "b2",
             "reward_id": "rew2", "origin_key": "a", "dest_key": "b", "link": "a>b",
             "riders": 1, "member_ids": ["r1"], "avg_distance": 110.0,
             "board_fare": 1, "treasury_exact_before": 0.25, "treasury_exact_after": 0.50},
            {"seq": 6, "event": "run_end", "tick": 600, "sim_ms": 30000},
        ]
        res = rc.analyze_run(write_jsonl(self.dir, "dup.jsonl", events))
        self.assertEqual(res["status"], "fail")
        self.assertTrue(any("duplicate fare payment" in f for f in res["failures"]), res["failures"])

    def test_catches_dropped_accepted_fare(self) -> None:
        events = [
            base_info("forge", "single-link"),
            {"seq": 2, "event": "board", "tick": 10, "sim_ms": 500, "rider_id": "r1",
             "origin_key": "a", "dest_key": "b", "link": "a>b"},
            {"seq": 3, "event": "accept", "tick": 400, "sim_ms": 20000, "rider_id": "r1",
             "origin_key": "a", "dest_key": "b", "link": "a>b",
             "raw_distance": 120.0, "straight_line": 120.0, "credited_distance": 120.0,
             "from_origin_observed": True},
            {"seq": 4, "event": "run_end", "tick": 600, "sim_ms": 30000},
        ]
        res = rc.analyze_run(write_jsonl(self.dir, "drop.jsonl", events))
        self.assertEqual(res["status"], "fail")
        self.assertTrue(any("lost accepted fare" in f for f in res["failures"]), res["failures"])

    def test_missing_boarding_observation_is_inconclusive(self) -> None:
        events = [
            base_info("forge", "single-link"),
            {"seq": 2, "event": "accept", "tick": 400, "sim_ms": 20000, "rider_id": "r1",
             "origin_key": "a", "dest_key": "b", "link": "a>b",
             "raw_distance": 110.0, "straight_line": 120.0, "credited_distance": 110.0,
             "from_origin_observed": False},
            {"seq": 3, "event": "batch_paid", "tick": 420, "sim_ms": 21000, "batch_id": "b1",
             "reward_id": "rew1", "origin_key": "a", "dest_key": "b", "link": "a>b",
             "riders": 1, "member_ids": ["r1"], "avg_distance": 110.0,
             "board_fare": 1, "treasury_exact_before": 0.0, "treasury_exact_after": 0.25},
            {"seq": 4, "event": "run_end", "tick": 600, "sim_ms": 30000},
        ]
        res = rc.analyze_run(write_jsonl(self.dir, "noboard.jsonl", events))
        self.assertEqual(res["status"], "inconclusive")
        self.assertTrue(any("without observed boarding" in i for i in res["inconclusives"]), res["inconclusives"])

    def test_catches_wrong_fare_and_distance_cap(self) -> None:
        events = [
            base_info("headless", "single-link"),
            {"seq": 2, "event": "board", "tick": 10, "sim_ms": 500, "rider_id": "r1",
             "origin_key": "a", "dest_key": "b", "link": "a>b"},
            {"seq": 3, "event": "accept", "tick": 400, "sim_ms": 20000, "rider_id": "r1",
             "origin_key": "a", "dest_key": "b", "link": "a>b",
             "raw_distance": 300.0, "straight_line": 120.0, "credited_distance": 260.0},
            {"seq": 4, "event": "batch_paid", "tick": 420, "sim_ms": 21000, "batch_id": "b1",
             "origin_key": "a", "dest_key": "b", "link": "a>b",
             "riders": 1, "member_ids": ["r1"], "avg_distance": 260.0,
             "board_fare": 9, "treasury_exact_before": 0.0, "treasury_exact_after": 2.25},
            {"seq": 5, "event": "run_end", "tick": 600, "sim_ms": 30000},
        ]
        res = rc.analyze_run(write_jsonl(self.dir, "wrong.jsonl", events))
        self.assertEqual(res["status"], "fail")
        self.assertTrue(any("exceeds cap" in f for f in res["failures"]))
        self.assertTrue(any("expected board fare 2" in f for f in res["failures"]))

    def test_disconnect_restore_lifecycle(self) -> None:
        links = [
            {"from_key": "a", "to_key": "b", "straight_line": 120.0, "track_length": 106.0, "active_initially": True},
            {"from_key": "b", "to_key": "c", "straight_line": 120.0, "track_length": 106.0, "active_initially": True},
        ]
        events = [
            base_info("headless", "disconnect-restore", links=links),
            {"seq": 2, "event": "board", "tick": 10, "sim_ms": 500, "rider_id": "r1",
             "origin_key": "a", "dest_key": "b", "link": "a>b"},
            {"seq": 20, "event": "dismount", "tick": 390, "sim_ms": 19500, "rider_id": "r1",
             "origin_key": "a", "dest_key": "b", "link": "a>b"},
            {"seq": 3, "event": "accept", "tick": 400, "sim_ms": 20000, "rider_id": "r1",
             "origin_key": "a", "dest_key": "b", "link": "a>b",
             "raw_distance": 106.0, "straight_line": 120.0, "credited_distance": 106.0},
            {"seq": 4, "event": "batch_paid", "tick": 420, "sim_ms": 21000, "batch_id": "b1",
             "origin_key": "a", "dest_key": "b", "link": "a>b",
             "riders": 1, "member_ids": ["r1"], "avg_distance": 106.0,
             "board_fare": 1, "treasury_exact_before": 0.0, "treasury_exact_after": 0.25},
            {"seq": 5, "event": "service_change", "tick": 500, "sim_ms": 25000, "link": "a>b", "state": "disconnected"},
            # Unaffected link b>c runs during disconnect
            {"seq": 6, "event": "board", "tick": 550, "sim_ms": 27500, "rider_id": "r2",
             "origin_key": "b", "dest_key": "c", "link": "b>c"},
            {"seq": 21, "event": "dismount", "tick": 890, "sim_ms": 44500, "rider_id": "r2",
             "origin_key": "b", "dest_key": "c", "link": "b>c"},
            {"seq": 7, "event": "accept", "tick": 900, "sim_ms": 45000, "rider_id": "r2",
             "origin_key": "b", "dest_key": "c", "link": "b>c",
             "raw_distance": 106.0, "straight_line": 120.0, "credited_distance": 106.0},
            {"seq": 8, "event": "batch_paid", "tick": 920, "sim_ms": 46000, "batch_id": "b2",
             "origin_key": "b", "dest_key": "c", "link": "b>c",
             "riders": 1, "member_ids": ["r2"], "avg_distance": 106.0,
             "board_fare": 1, "treasury_exact_before": 0.0, "treasury_exact_after": 0.25},
            {"seq": 9, "event": "service_change", "tick": 1000, "sim_ms": 50000, "link": "a>b", "state": "restored"},
            {"seq": 10, "event": "board", "tick": 1050, "sim_ms": 52500, "rider_id": "r3",
             "origin_key": "a", "dest_key": "b", "link": "a>b"},
            {"seq": 22, "event": "dismount", "tick": 1390, "sim_ms": 69500, "rider_id": "r3",
             "origin_key": "a", "dest_key": "b", "link": "a>b"},
            {"seq": 11, "event": "accept", "tick": 1400, "sim_ms": 70000, "rider_id": "r3",
             "origin_key": "a", "dest_key": "b", "link": "a>b",
             "raw_distance": 106.0, "straight_line": 120.0, "credited_distance": 106.0},
            {"seq": 12, "event": "batch_paid", "tick": 1420, "sim_ms": 71000, "batch_id": "b3",
             "origin_key": "a", "dest_key": "b", "link": "a>b",
             "riders": 1, "member_ids": ["r3"], "avg_distance": 106.0,
             "board_fare": 1, "treasury_exact_before": 0.25, "treasury_exact_after": 0.50},
            {"seq": 13, "event": "run_end", "tick": 1500, "sim_ms": 75000},
        ]
        res = rc.analyze_run(write_jsonl(self.dir, "disc.jsonl", events))
        self.assertEqual(res["status"], "pass", res)

        # Now prove boarding during disconnect fails.
        bad = list(events)
        disc_idx = next(i for i, e in enumerate(bad) if e.get("event") == "service_change" and e.get("state") == "disconnected")
        bad.insert(disc_idx + 1, {"seq": 99, "event": "board", "tick": 600, "sim_ms": 30000, "rider_id": "rbad",
                                  "origin_key": "a", "dest_key": "b", "link": "a>b"})
        bad_res = rc.analyze_run(write_jsonl(self.dir, "disc_bad.jsonl", bad))
        self.assertEqual(bad_res["status"], "fail")
        self.assertTrue(any("boarded disconnected link" in f for f in bad_res["failures"]))

    def test_compare_reports_drift_without_failing_correctness(self) -> None:
        h_events = [
            base_info("headless", "single-link"),
            {"seq": 2, "event": "board", "tick": 0, "sim_ms": 0, "rider_id": "h1",
             "origin_key": "a", "dest_key": "b", "link": "a>b"},
            {"seq": 10, "event": "dismount", "tick": 390, "sim_ms": 19500, "rider_id": "h1",
             "origin_key": "a", "dest_key": "b", "link": "a>b"},
            {"seq": 3, "event": "accept", "tick": 400, "sim_ms": 20000, "rider_id": "h1",
             "origin_key": "a", "dest_key": "b", "link": "a>b",
             "raw_distance": 106.0, "straight_line": 120.0, "credited_distance": 106.0},
            {"seq": 4, "event": "batch_paid", "tick": 400, "sim_ms": 20000, "batch_id": "hb1",
             "origin_key": "a", "dest_key": "b", "link": "a>b",
             "riders": 1, "member_ids": ["h1"], "avg_distance": 106.0,
             "board_fare": 1, "treasury_exact_before": 0.0, "treasury_exact_after": 0.25},
            {"seq": 5, "event": "run_end", "tick": 2000, "sim_ms": 100000},
        ]
        f_events = [
            base_info("forge", "single-link"),
            {"seq": 2, "event": "board", "tick": 0, "sim_ms": 0, "rider_id": "f1",
             "origin_key": "a", "dest_key": "b", "link": "a>b"},
            {"seq": 10, "event": "dismount", "tick": 480, "sim_ms": 24000, "rider_id": "f1",
             "origin_key": "a", "dest_key": "b", "link": "a>b"},
            {"seq": 3, "event": "accept", "tick": 500, "sim_ms": 25000, "rider_id": "f1",
             "origin_key": "a", "dest_key": "b", "link": "a>b",
             "raw_distance": 112.0, "straight_line": 120.0, "credited_distance": 112.0,
             "from_origin_observed": True},
            {"seq": 4, "event": "batch_paid", "tick": 520, "sim_ms": 26000, "batch_id": "fb1",
             "origin_key": "a", "dest_key": "b", "link": "a>b",
             "riders": 1, "member_ids": ["f1"], "avg_distance": 112.0,
             "board_fare": 1, "treasury_exact_before": 0.0, "treasury_exact_after": 0.25},
            {"seq": 5, "event": "run_end", "tick": 2000, "sim_ms": 100000},
        ]
        h_path = write_jsonl(self.dir, "h.jsonl", h_events)
        f_path = write_jsonl(self.dir, "f.jsonl", f_events)
        rep = rc.compare_runs({"headless": [h_path], "forge": [f_path]})
        self.assertEqual(rep["correctness_status"], "pass")
        self.assertEqual(len(rep["route_discrepancies"]), 1)
        d = rep["route_discrepancies"][0]
        self.assertAlmostEqual(d["mean_credited_distance"]["delta"], 6.0)
        # Headless events use economy ms. Legacy live events use 20x game time.
        self.assertAlmostEqual(d["mean_journey_sim_s"]["delta"], 25.0 * 20 - 20.0)

    def test_scheduled_rates_exclude_settlement_drain_and_match_headway(self) -> None:
        events = self._v2_physical()
        events[0]["settings"]["headwayTicks"] = 600
        events[-1].update(tick=1920, ticks=1920, window_ticks=1800, drain_ticks=120, sim_ms=96000,
                          slot_summary={"a>b": {"offered": 3}})
        old = write_jsonl(self.dir, "legacy-clock.jsonl", events)
        result = rc.analyze_run(old)
        self.assertEqual(result["window_ticks"], 1800)
        self.assertEqual(result["window_sim_s"], 1800)
        self.assertEqual(result["totals"]["arrivals_per_sim_hour"], 2.0)
        self.assertEqual(result["routes"]["a>b"]["fare_per_sim_hour"], 2.0)
        events[0]["run_id"] = "repeat"
        for event in events:
            event["sim_ms"] = event["tick"] * 1000
        new = write_jsonl(self.dir, "economy-clock.jsonl", events)
        self.assertTrue(rc.compare_runs({"forge": [old, new]})["comparison_eligible"])
        events[0]["settings"]["headwayTicks"] = 300
        different = write_jsonl(self.dir, "other-headway.jsonl", events)
        self.assertFalse(rc.compare_runs({"forge": [old, different]})["comparison_eligible"])
        events[0]["settings"]["headwayTicks"] = 600
        events[-1]["slot_summary"]["a>b"]["offered"] = 2
        fewer = write_jsonl(self.dir, "fewer-slots.jsonl", events)
        self.assertFalse(rc.compare_runs({"forge": [old, fewer]})["comparison_eligible"])

    def test_reboard_different_vehicle_noted_same_vehicle_fails(self) -> None:
        events = [
            base_info("forge", "single-link"),
            {"seq": 2, "event": "board", "tick": 10, "sim_ms": 500, "rider_id": "r1",
             "origin_key": "a", "dest_key": "b", "link": "a>b", "vehicle_id": 10},
            {"seq": 3, "event": "board", "tick": 80, "sim_ms": 4000, "rider_id": "r1",
             "origin_key": "a", "dest_key": "b", "link": "a>b", "vehicle_id": 20},
            {"seq": 10, "event": "dismount", "tick": 490, "sim_ms": 24500, "rider_id": "r1",
             "origin_key": "a", "dest_key": "b", "link": "a>b", "vehicle_id": 20},
            {"seq": 4, "event": "accept", "tick": 500, "sim_ms": 25000, "rider_id": "r1",
             "origin_key": "a", "dest_key": "b", "link": "a>b",
             "raw_distance": 112.0, "straight_line": 120.0, "credited_distance": 112.0,
             "from_origin_observed": True},
            {"seq": 5, "event": "batch_paid", "tick": 520, "sim_ms": 26000, "batch_id": "b1",
             "origin_key": "a", "dest_key": "b", "link": "a>b",
             "riders": 1, "member_ids": ["r1"], "avg_distance": 112.0,
             "board_fare": 1, "treasury_exact_before": 0.0, "treasury_exact_after": 0.25},
            {"seq": 6, "event": "run_end", "tick": 600, "sim_ms": 30000},
        ]
        res = rc.analyze_run(write_jsonl(self.dir, "reboard.jsonl", events))
        self.assertEqual(res["status"], "pass", res)
        self.assertEqual(res["totals"]["reboards"], 1)
        self.assertTrue(any("re-board" in n for n in res["notes"]))

        dup_same = list(events)
        dup_same.insert(3, {"seq": 99, "event": "board", "tick": 90, "sim_ms": 4500, "rider_id": "r1",
                            "origin_key": "a", "dest_key": "b", "link": "a>b", "vehicle_id": 10})
        bad_res = rc.analyze_run(write_jsonl(self.dir, "reboard_same.jsonl", dup_same))
        self.assertEqual(bad_res["status"], "fail")
        self.assertTrue(any("same vehicle" in f for f in bad_res["failures"]))

    def _good_control(self, source: str = "forge", run_id: str | None = None,
                      revision: str = "a" * 40, dirty: bool = False) -> list[dict]:
        info = base_info(source, "single-link", links=[
            {"from_key": "a", "to_key": "b", "straight_line": 120.0, "track_length": 106.0, "active_initially": True},
            {"from_key": "b", "to_key": "c", "straight_line": 120.0, "track_length": 106.0, "active_initially": True},
        ])
        info["run_id"] = run_id or f"{source}-ctrl-1"
        info["full_revision"] = revision
        info["dirty"] = dirty
        info["target_link"] = "a>b"
        return [
            info,
            {"seq": 2, "event": "board", "tick": 10, "sim_ms": 500, "rider_id": "r1",
             "origin_key": "a", "dest_key": "b", "link": "a>b", "vehicle_id": 42, "distance_raw": 0.0},
            {"seq": 3, "event": "dismount", "tick": 482, "sim_ms": 24100, "rider_id": "r1",
             "origin_key": "a", "dest_key": "b", "link": "a>b", "vehicle_id": 42, "distance_raw": 101.0},
            {"seq": 4, "event": "accept", "tick": 530, "sim_ms": 26500, "rider_id": "r1",
             "origin_key": "a", "dest_key": "b", "link": "a>b", "entity_id": 10,
             "raw_distance": 108.0, "straight_line": 120.0, "credited_distance": 108.0,
             "from_origin_observed": True},
            {"seq": 5, "event": "batch_paid", "tick": 570, "sim_ms": 28500, "batch_id": "b1",
             "reward_id": "rew1", "origin_key": "a", "dest_key": "b", "link": "a>b",
             "riders": 1, "member_ids": ["r1"], "avg_distance": 108.0,
             "board_fare": 1, "treasury_exact_before": 0.0, "treasury_exact_after": 0.25},
            {"seq": 6, "event": "run_end", "tick": 700, "sim_ms": 35000},
        ]

    def test_false_pass_1_missing_dismount_is_inconclusive(self) -> None:
        events = [e for e in self._good_control() if e.get("event") != "dismount"]
        res = rc.analyze_run(write_jsonl(self.dir, "no_dismount.jsonl", events))
        self.assertEqual(res["status"], "inconclusive", res)
        self.assertTrue(any("dismount" in i for i in res["inconclusives"]), res["inconclusives"])
        self.assertEqual(res["first_divergent"]["rider_id"], "r1")

    def test_false_pass_2_wrong_dismount_vehicle_id_fails(self) -> None:
        events = [dict(e) for e in self._good_control()]
        events[2]["vehicle_id"] = 999
        res = rc.analyze_run(write_jsonl(self.dir, "bad_vid.jsonl", events))
        self.assertEqual(res["status"], "fail", res)
        self.assertTrue(any("vehicle" in f for f in res["failures"]), res["failures"])
        self.assertEqual(res["first_divergent"]["rider_id"], "r1")

    def test_false_pass_3_contradictory_boarding_route_fails(self) -> None:
        events = [dict(e) for e in self._good_control()]
        events[1]["origin_key"] = "b"
        events[1]["dest_key"] = "c"
        events[1]["link"] = "b>c"
        res = rc.analyze_run(write_jsonl(self.dir, "bad_board_link.jsonl", events))
        self.assertEqual(res["status"], "fail", res)
        self.assertTrue(any("route" in f or "link" in f for f in res["failures"]), res["failures"])
        self.assertEqual(res["first_divergent"]["rider_id"], "r1")

    def test_v2_journey_events_and_valid_multi_boarding(self) -> None:
        info = base_info("forge", "single-link")
        info["schema_version"] = 2
        events = [
            info,
            # First leg: bounced onto empty arriving cart 10 and dismounted
            {"seq": 2, "event": "board", "tick": 10, "sim_ms": 500, "rider_id": "r1",
             "origin_key": "a", "dest_key": "b", "link": "a>b", "vehicle_id": 10, "distance_raw": 0.0},
            {"seq": 3, "event": "dismount", "tick": 50, "sim_ms": 2500, "rider_id": "r1",
             "origin_key": "a", "dest_key": "b", "link": "a>b", "vehicle_id": 10, "distance_raw": 4.0},
            # Second leg: real outgoing cart 20
            {"seq": 4, "event": "board", "tick": 80, "sim_ms": 4000, "rider_id": "r1",
             "origin_key": "a", "dest_key": "b", "link": "a>b", "vehicle_id": 20, "distance_raw": 4.0},
            {"seq": 5, "event": "depart", "tick": 100, "sim_ms": 5000, "rider_id": "r1",
             "origin_key": "a", "dest_key": "b", "link": "a>b", "vehicle_id": 20, "direction": "NORTH"},
            {"seq": 6, "event": "cart_arrive", "tick": 572, "sim_ms": 28600, "rider_id": "r1",
             "origin_key": "a", "dest_key": "b", "link": "a>b", "vehicle_id": 20, "distance_raw": 110.0},
            {"seq": 7, "event": "dismount", "tick": 580, "sim_ms": 29000, "rider_id": "r1",
             "origin_key": "a", "dest_key": "b", "link": "a>b", "vehicle_id": 20, "distance_raw": 110.5},
            {"seq": 8, "event": "accept", "tick": 620, "sim_ms": 31000, "rider_id": "r1",
             "origin_key": "a", "dest_key": "b", "link": "a>b",
             "raw_distance": 112.0, "straight_line": 120.0, "credited_distance": 112.0,
             "from_origin_observed": True},
            {"seq": 9, "event": "batch_paid", "tick": 660, "sim_ms": 33000, "batch_id": "b1",
             "origin_key": "a", "dest_key": "b", "link": "a>b",
             "riders": 1, "member_ids": ["r1"], "avg_distance": 112.0,
             "board_fare": 1, "treasury_exact_before": 0.0, "treasury_exact_after": 0.25},
            {"seq": 10, "event": "run_end", "tick": 700, "sim_ms": 35000},
        ]
        res = rc.analyze_run(write_jsonl(self.dir, "v2_multi.jsonl", events))
        self.assertEqual(res["status"], "pass", res)
        self.assertEqual(res["totals"]["reboards"], 1)
        self.assertEqual(res["unknown_claims"], [])
        self.assertEqual(res["routes"]["a>b"]["mean_prior_ticks"], 70)
        self.assertEqual(res["routes"]["a>b"]["mean_wait_ticks"], 20)

    def test_compare_eligibility_rejects_duplicate_id_dirty_and_mixed_cases(self) -> None:
        r1 = write_jsonl(self.dir, "r1.jsonl", self._good_control("forge", "same-id", "a" * 40, False))
        r2 = write_jsonl(self.dir, "r2.jsonl", self._good_control("forge", "same-id", "a" * 40, False))
        dup = rc.compare_runs({"forge": [r1, r2]})
        self.assertEqual(dup["correctness_status"], "pass")
        self.assertFalse(dup["comparison_eligible"])
        self.assertTrue(any("duplicate run_id" in x for x in dup["ineligible_reasons"]))

        d1 = write_jsonl(self.dir, "d1.jsonl", self._good_control("forge", "dirty-1", "a" * 40, True))
        dirty = rc.compare_runs({"forge": [d1]})
        self.assertFalse(dirty["comparison_eligible"])
        self.assertTrue(any("dirty" in x for x in dirty["ineligible_reasons"]))

        m1 = self._good_control("forge", "mix-1", "a" * 40, False)
        m2 = self._good_control("fabric", "mix-2", "b" * 40, False)
        mixed = rc.compare_runs({
            "forge": [write_jsonl(self.dir, "m1.jsonl", m1)],
            "fabric": [write_jsonl(self.dir, "m2.jsonl", m2)],
        })
        self.assertFalse(mixed["comparison_eligible"])
        self.assertTrue(any("revision" in x for x in mixed["ineligible_reasons"]))

    def _v2_physical(self, run_id: str = "v2-phys-1", source: str = "forge",
                     inbound_cart: str = "hold", depart_delay: int = 20,
                     window_ticks: int = 1800, revision: str | None = "a" * 40,
                     dirty: bool | None = False) -> list[dict]:
        info = base_info(source, "single-link")
        info["schema_version"] = 2
        info["run_id"] = run_id
        info["inbound_cart"] = inbound_cart
        info["depart_delay_ticks"] = depart_delay
        info["settings"]["windowTicks"] = window_ticks
        if revision is None:
            info.pop("revision", None)
        else:
            info["full_revision"] = revision
            info["revision"] = revision[:8]
        if dirty is not None:
            info["dirty"] = dirty
        return [
            info,
            {"seq": 2, "event": "board", "tick": 10, "sim_ms": 500, "rider_id": "r1",
             "origin_key": "a", "dest_key": "b", "link": "a>b", "vehicle_id": 10, "distance_raw": 0.0},
            {"seq": 3, "event": "depart", "tick": 30, "sim_ms": 1500, "rider_id": "r1",
             "origin_key": "a", "dest_key": "b", "link": "a>b", "vehicle_id": 10, "direction": "NORTH"},
            {"seq": 4, "event": "cart_arrive", "tick": 502, "sim_ms": 25100, "rider_id": "r1",
             "origin_key": "a", "dest_key": "b", "link": "a>b", "vehicle_id": 10, "distance_raw": 103.0},
            {"seq": 5, "event": "accept", "tick": 550, "sim_ms": 27500, "rider_id": "r1",
             "origin_key": "a", "dest_key": "b", "link": "a>b",
             "raw_distance": 110.0, "straight_line": 120.0, "credited_distance": 110.0,
             "from_origin_observed": True,
             "distance_breakdown": {"riding_blocks": 110.0, "on_foot_blocks": 0.0,
                                    "riding_samples": 12, "on_foot_samples": 0}},
            # Same-tick exit fired inside tourist.remove(DISCARDED) right after accept
            {"seq": 6, "event": "dismount", "tick": 550, "sim_ms": 27500, "rider_id": "r1",
             "origin_key": "a", "dest_key": "b", "link": "a>b", "vehicle_id": 10, "distance_raw": 110.0},
            {"seq": 7, "event": "batch_paid", "tick": 590, "sim_ms": 29500, "batch_id": "b1",
             "origin_key": "a", "dest_key": "b", "link": "a>b",
             "riders": 1, "member_ids": ["r1"], "avg_distance": 110.0,
             "board_fare": 1, "treasury_exact_before": 0.0, "treasury_exact_after": 0.25},
            {"seq": 8, "event": "run_end", "tick": 700, "sim_ms": 35000},
        ]

    def test_journey_components_use_the_final_cart_and_economy_clock(self):
        for source, multiplier in (("forge", 1), ("fabric", 1)):
            with self.subTest(source=source):
                events = self._v2_physical(source=source)
                result = rc.analyze_run(write_jsonl(self.dir, "timing.jsonl", events))
                self.assertEqual(result["status"], "pass", result.get("failures"))
                row = result["routes"]["a>b"]
                self.assertEqual(row["timed_riders"], 1)
                for segment, seconds in (("wait", 20), ("ride", 472), ("dwell", 48), ("prior", 0)):
                    self.assertAlmostEqual(row[f"mean_{segment}_sim_s"], seconds * multiplier)
                    self.assertAlmostEqual(row[f"mean_{segment}_ticks"], seconds * multiplier)
                self.assertAlmostEqual(sum(row[f"mean_{name}_sim_s"] for name in ("wait", "ride", "dwell")),
                                       row["mean_journey_sim_s"])

    def test_duplicate_or_backwards_journey_events_are_contradictions(self):
        for index in (2, 3, 5):
            events = self._v2_physical()
            events.insert(index + 1, dict(events[index], seq=99))
            result = rc.analyze_run(write_jsonl(self.dir, "duplicate.jsonl", events))
            self.assertEqual(result["status"], "fail", events[index]["event"])
            self.assertIn("duplicate", " ".join(result["failures"]))
        for index, bad_tick in ((2, 9), (3, 21), (4, 490), (5, 560)):
            events = self._v2_physical()
            events[index]["tick"] = bad_tick
            result = rc.analyze_run(write_jsonl(self.dir, "backward.jsonl", events))
            self.assertEqual(result["status"], "fail", events[index]["event"])
            self.assertEqual(result["first_divergent"]["rider_id"], "r1")
        events = self._v2_physical()
        events[2], events[3] = events[3], events[2]
        self.assertEqual(rc.analyze_run(write_jsonl(self.dir, "order.jsonl", events))["status"], "fail")

    def test_missing_clocks_do_not_turn_into_zero_duration(self):
        for source, clock in (("forge", "tick"), ("headless", "sim_ms")):
            events = self._v2_physical(source=source)
            events[2].pop(clock)
            result = rc.analyze_run(write_jsonl(self.dir, "missing-clock.jsonl", events))
            self.assertEqual(result["status"], "inconclusive")
            self.assertEqual(result["routes"]["a>b"]["timed_riders"], 0)
            self.assertIsNone(result["routes"]["a>b"]["mean_wait_sim_s"])
        events = self._v2_physical(source="headless")
        events.pop(2)
        self.assertEqual(rc.analyze_run(write_jsonl(self.dir, "missing-depart.jsonl", events))["status"],
                         "inconclusive")

    def test_legacy_duration_remains_readable_without_inventing_component_times(self):
        result = rc.analyze_run(write_jsonl(self.dir, "v1.jsonl", self._good_control()))
        self.assertEqual(result["status"], "pass")
        row = result["routes"]["a>b"]
        self.assertEqual(row["timed_riders"], 0)
        self.assertIsNotNone(row["mean_journey_sim_s"])
        self.assertIsNone(row["mean_ride_sim_s"])

    def test_ambiguous_clocks_and_lost_vehicle_identity_never_pass(self):
        for field, value in (("tick", "not a tick"), ("tick", float("nan")), ("vehicle_id", None)):
            events = self._v2_physical()
            events[2][field] = value
            path = write_jsonl(self.dir, "corrupt.jsonl", events)
            report = rc.compare_runs({"forge": [path]})
            self.assertEqual(report["correctness_status"], "inconclusive")
            self.assertFalse(report["comparison_eligible"])
            self.assertIn("INCONCLUSIVE", rc.format_compare(report))
        path = write_jsonl(self.dir, "duplicate-key.jsonl", self._v2_physical())
        path.write_text(path.read_text().replace('"tick": 30', '"tick": 9, "tick": 30'))
        self.assertEqual(rc.analyze_run(path)["status"], "inconclusive")
        dirty = write_jsonl(self.dir, "dirty.jsonl", self._v2_physical(dirty="false"))
        self.assertFalse(rc.compare_runs({"forge": [dirty]})["comparison_eligible"])

    def test_late_acceptance_is_separate_from_unfinished_service(self):
        events = self._v2_physical()
        events[-1].update(ticks=700, window_ticks=520, drain_ticks=180)
        events.insert(3, dict(events[1], rider_id="r2", vehicle_id=20, tick=40, seq=98))
        result = rc.analyze_run(write_jsonl(self.dir, "drain.jsonl", events))
        self.assertEqual(result["status"], "pass", result.get("failures"))
        self.assertEqual(result["routes"]["a>b"]["accepted_after_window"], 1)
        self.assertEqual(result["routes"]["a>b"]["unfinished"], 1)

    def _virtual(self):
        events = self._v2_physical(run_id="a", source="headless")
        events[0]["settings"].update(timingModel="scheduled_v1", arrivalDwellTicks=40, cartSpeedBlocksPerSec=5)
        events[2].update(sim_ms=500, scheduled_ride_ms=21200, scheduled_dwell_ms=2000)
        events[3].update(sim_ms=27500)
        return events

    def test_virtual_budget_is_checked_and_legacy_coalesced_events_stay_unknown(self):
        path = write_jsonl(self.dir, "virtual.jsonl", self._virtual())
        result = rc.analyze_run(path)
        self.assertEqual(result["status"], "pass")
        self.assertEqual(result["timing_kind"], "scheduled_v1")
        self.assertEqual([result["totals"][m] for m in rc.TIMING_METRICS], [0, 0, 21.2, 2, 3.8])
        for field in ("scheduled_ride_ms", "scheduled_dwell_ms"):
            events = self._virtual()
            events[2][field] += 1
            self.assertEqual(rc.analyze_run(write_jsonl(self.dir, "bad.jsonl", events))["status"], "fail")
            events[2].pop(field)
            self.assertEqual(rc.analyze_run(write_jsonl(self.dir, "missing.jsonl", events))["status"], "inconclusive")
        old = self._v2_physical(source="headless")
        result = rc.analyze_run(write_jsonl(self.dir, "old.jsonl", old))
        self.assertEqual(result["timing_kind"], "combined")
        self.assertEqual(result["totals"]["timed_riders"], 0)
        self.assertIsNone(result["totals"]["mean_dwell_sim_s"])

    def test_compared_components_explain_journey_delta(self):
        a = self._virtual()
        b = self._v2_physical(run_id="b")
        report = rc.compare_runs({"headless": [write_jsonl(self.dir, "a.jsonl", a)],
                                  "forge": [write_jsonl(self.dir, "b.jsonl", b)]})
        self.assertTrue(report["comparison_eligible"], report.get("ineligible_reasons"))
        row = report["route_discrepancies"][0]
        self.assertAlmostEqual(row["mean_ride_sim_s"]["delta"], 450.8)
        self.assertAlmostEqual(sum(row[f"mean_{name}_sim_s"]["delta"] for name in ("wait", "ride", "dwell", "step_delay")),
                               row["mean_journey_sim_s"]["delta"])
        self.assertIn("ride_s=", rc.format_compare(report))

    def test_v2_missing_depart_and_cart_arrive_are_inconclusive(self) -> None:
        ok = rc.analyze_run(write_jsonl(self.dir, "v2_ok.jsonl", self._v2_physical()))
        self.assertEqual(ok["status"], "pass", ok)

        no_dep = [e for e in self._v2_physical("v2-nodep") if e.get("event") != "depart"]
        res_dep = rc.analyze_run(write_jsonl(self.dir, "v2_nodep.jsonl", no_dep))
        self.assertEqual(res_dep["status"], "inconclusive", res_dep)
        self.assertTrue(any("depart" in i for i in res_dep["inconclusives"]))

        no_arr = [e for e in self._v2_physical("v2-noarr") if e.get("event") != "cart_arrive"]
        res_arr = rc.analyze_run(write_jsonl(self.dir, "v2_noarr.jsonl", no_arr))
        self.assertEqual(res_arr["status"], "inconclusive", res_arr)
        self.assertTrue(any("cart_arrive" in i for i in res_arr["inconclusives"]))

    def test_v2_corrupted_riding_subtotal_fails(self) -> None:
        evs = [dict(e) for e in self._v2_physical("v2-bad-bd")]
        evs[4]["distance_breakdown"] = {"riding_blocks": 210.0, "on_foot_blocks": 0.0,
                                        "riding_samples": 12, "on_foot_samples": 0}
        res = rc.analyze_run(write_jsonl(self.dir, "v2_bad_bd.jsonl", evs))
        self.assertEqual(res["status"], "fail", res)
        self.assertTrue(any("distance_breakdown" in f for f in res["failures"]))
        self.assertEqual(res["first_divergent"]["rider_id"], "r1")

    def test_v2_detects_same_tick_inbound_seat_reuse(self) -> None:
        info = base_info("forge", "control", links=[
            {"from_key": "a", "to_key": "b", "straight_line": 120.0, "track_length": 106.0, "active_initially": True},
            {"from_key": "b", "to_key": "c", "straight_line": 120.0, "track_length": 106.0, "active_initially": True},
        ])
        info["schema_version"] = 2
        evs = [
            info,
            # r1 rides a>b on cart 10, accepted and exits at tick 550
            {"seq": 2, "event": "board", "tick": 10, "sim_ms": 500, "rider_id": "r1",
             "origin_key": "a", "dest_key": "b", "link": "a>b", "vehicle_id": 10, "distance_raw": 0.0},
            {"seq": 3, "event": "depart", "tick": 30, "sim_ms": 1500, "rider_id": "r1",
             "origin_key": "a", "dest_key": "b", "link": "a>b", "vehicle_id": 10, "direction": "NORTH"},
            {"seq": 4, "event": "cart_arrive", "tick": 502, "sim_ms": 25100, "rider_id": "r1",
             "origin_key": "a", "dest_key": "b", "link": "a>b", "vehicle_id": 10, "distance_raw": 103.0},
            {"seq": 5, "event": "accept", "tick": 550, "sim_ms": 27500, "rider_id": "r1",
             "origin_key": "a", "dest_key": "b", "link": "a>b",
             "raw_distance": 110.0, "straight_line": 120.0, "credited_distance": 110.0, "from_origin_observed": True},
            {"seq": 6, "event": "dismount", "tick": 550, "sim_ms": 27500, "rider_id": "r1",
             "origin_key": "a", "dest_key": "b", "link": "a>b", "vehicle_id": 10, "distance_raw": 110.0},
            {"seq": 7, "event": "batch_paid", "tick": 590, "sim_ms": 29500, "batch_id": "b1",
             "origin_key": "a", "dest_key": "b", "link": "a>b",
             "riders": 1, "member_ids": ["r1"], "avg_distance": 110.0,
             "board_fare": 1, "treasury_exact_before": 0.0, "treasury_exact_after": 0.25},
            # r2 reuses cart 10 on tick 550, bounces (+6m), then rides cart 20 b>c
            {"seq": 8, "event": "board", "tick": 550, "sim_ms": 27500, "rider_id": "r2",
             "origin_key": "b", "dest_key": "c", "link": "b>c", "vehicle_id": 10, "distance_raw": 0.0},
            {"seq": 9, "event": "dismount", "tick": 662, "sim_ms": 33100, "rider_id": "r2",
             "origin_key": "b", "dest_key": "c", "link": "b>c", "vehicle_id": 10, "distance_raw": 6.0},
            {"seq": 10, "event": "board", "tick": 700, "sim_ms": 35000, "rider_id": "r2",
             "origin_key": "b", "dest_key": "c", "link": "b>c", "vehicle_id": 20, "distance_raw": 7.0},
            {"seq": 11, "event": "depart", "tick": 720, "sim_ms": 36000, "rider_id": "r2",
             "origin_key": "b", "dest_key": "c", "link": "b>c", "vehicle_id": 20, "direction": "NORTH"},
            {"seq": 12, "event": "cart_arrive", "tick": 1192, "sim_ms": 59600, "rider_id": "r2",
             "origin_key": "b", "dest_key": "c", "link": "b>c", "vehicle_id": 20, "distance_raw": 113.0},
            {"seq": 13, "event": "accept", "tick": 1240, "sim_ms": 62000, "rider_id": "r2",
             "origin_key": "b", "dest_key": "c", "link": "b>c",
             "raw_distance": 120.0, "straight_line": 120.0, "credited_distance": 120.0, "from_origin_observed": True},
            {"seq": 14, "event": "dismount", "tick": 1240, "sim_ms": 62000, "rider_id": "r2",
             "origin_key": "b", "dest_key": "c", "link": "b>c", "vehicle_id": 20, "distance_raw": 120.0},
            {"seq": 15, "event": "batch_paid", "tick": 1280, "sim_ms": 64000, "batch_id": "b2",
             "origin_key": "b", "dest_key": "c", "link": "b>c",
             "riders": 1, "member_ids": ["r2"], "avg_distance": 120.0,
             "board_fare": 1, "treasury_exact_before": 0.0, "treasury_exact_after": 0.25},
            {"seq": 16, "event": "run_end", "tick": 1300, "sim_ms": 65000},
        ]
        res = rc.analyze_run(write_jsonl(self.dir, "reuse.jsonl", evs))
        self.assertEqual(res["status"], "pass", res)
        self.assertEqual(res["totals"]["inbound_seat_reuses"], 1)
        self.assertEqual(res["totals"]["inbound_seat_reuses_accepted"], 1)
        self.assertEqual(res["totals"]["multi_board_accepted"], 1)
        self.assertAlmostEqual(res["totals"]["max_bounce_accepted"], 7.0)

    def test_strict_eligibility_catches_policy_delay_window_rev_clean_and_loader(self) -> None:
        base = write_jsonl(self.dir, "base.jsonl", self._v2_physical("r1", "forge", "hold", 20, 1800, "a" * 40, False))
        alt_policy = write_jsonl(self.dir, "pol.jsonl", self._v2_physical("r2", "forge", "protect-inbound", 20, 1800, "a" * 40, False))
        alt_delay = write_jsonl(self.dir, "dly.jsonl", self._v2_physical("r3", "forge", "hold", 60, 1800, "a" * 40, False))
        alt_win = write_jsonl(self.dir, "win.jsonl", self._v2_physical("r4", "forge", "hold", 20, 2400, "a" * 40, False))
        no_rev = write_jsonl(self.dir, "norev.jsonl", self._v2_physical("r5", "forge", "hold", 20, 1800, None, False))
        no_clean = write_jsonl(self.dir, "noclean.jsonl", self._v2_physical("r6", "forge", "hold", 20, 1800, "a" * 40, None))
        fabric_run = write_jsonl(self.dir, "fab.jsonl", self._v2_physical("r7", "fabric", "hold", 20, 1800, "a" * 40, False))

        self.assertFalse(rc.compare_runs({"forge": [base, alt_policy]})["comparison_eligible"])
        self.assertTrue(rc.compare_runs({"forge": [base, alt_policy]}, allow_policy_diff=True)["comparison_eligible"])
        self.assertFalse(rc.compare_runs({"forge": [base, alt_delay]})["comparison_eligible"])
        self.assertFalse(rc.compare_runs({"forge": [base, alt_win]})["comparison_eligible"])
        self.assertFalse(rc.compare_runs({"forge": [no_rev]})["comparison_eligible"])
        self.assertFalse(rc.compare_runs({"forge": [no_clean]})["comparison_eligible"])
        mis = rc.compare_runs({"forge": [fabric_run]})
        self.assertFalse(mis["comparison_eligible"])
        self.assertTrue(any("mislabeled loader" in x for x in mis["ineligible_reasons"]))


if __name__ == "__main__":
    unittest.main()
