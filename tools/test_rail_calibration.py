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
        self.assertAlmostEqual(d["mean_journey_sim_s"]["delta"], 5.0)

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


if __name__ == "__main__":
    unittest.main()
