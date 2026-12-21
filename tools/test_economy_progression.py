"""Synthetic three-boot controls and deliberate corruptions. No Minecraft or Gradle."""
import json
from pathlib import Path
import tempfile
from types import SimpleNamespace
import unittest
from uuid import UUID

import progression_restart_evidence as checker
from evidence_report import report


class ProgressionRestartTests(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        self.path = self.root / "common/build/verification/progression-restarts/forge-example"
        self.path.mkdir(parents=True)
        start = dict(wood=10, planks=0, woodCarry=0, planksCarry=0, project="", level=0, capacity=20,
                     linked=True, researchSeconds=0, millSeconds=0)
        paid = dict(start, wood=7, project="lab_store")
        partial = dict(paid, planks=1, woodCarry=.5, planksCarry=.5, researchSeconds=4, millSeconds=1.0000002)
        done = dict(start, wood=6, planks=3, level=1, capacity=25)

        def row(boot, phase, point, frame, control, interrupted):
            return dict(loader="forge", phase=phase, point=point, frame=frame, boot=str(UUID(int=boot)), count=2,
                        control=dict(control, id=str(UUID(int=11))), interrupted=dict(interrupted, id=str(UUID(int=12))))

        self.states = {
            "seed": [row(1, "seed", "start", 0, start, start), row(1, "seed", "charged", 0, paid, paid),
                     row(1, "seed", "end", 120, done, partial)],
            "resume": [row(2, "resume", "loaded", 0, done, partial), row(2, "resume", "end", 40, done, done)],
            "audit": [row(3, "audit", "loaded", 0, done, done), row(3, "audit", "end", 40, done, done)]}

    def run_fixture(self, code=0):
        for phase, rows in self.states.items():
            log = "".join(f"[INFO] PROGRESSION_STATE {json.dumps(row)}\n" for row in rows)
            (self.path / f"{phase}.log").write_text(f"{log}PROGRESSION_EXIT {code}\n")
        return checker.judge(self.path, "forge")["status"]

    def test_control_and_two_real_restart_boundaries_are_required(self):
        self.assertEqual("pass", self.run_fixture())
        self.assertEqual("fail", checker.judge(self.path, "fabric")["status"])
        self.assertEqual("unknown", self.run_fixture(124))
        self.assertEqual("fail", self.run_fixture(1))
        self.run_fixture()
        (self.path / "audit.log").unlink()
        self.assertEqual("unknown", checker.judge(self.path, "forge")["status"])

    def test_each_lost_balance_or_project_is_caught_where_it_happens(self):
        for phase, frame, key, value in [
                ("seed", 1, "wood", 8), ("seed", 2, "millSeconds", 0), ("resume", 0, "researchSeconds", 0),
                ("resume", 0, "project", ""), ("resume", 0, "woodCarry", 0), ("resume", 0, "planksCarry", 0),
                ("resume", 1, "wood", 3), ("resume", 1, "planks", 4), ("audit", 0, "level", 2),
                ("audit", 1, "capacity", 30), ("audit", 1, "linked", False), ("audit", 1, "linked", 1),
                ("audit", 1, "id", str(UUID(int=11))), ("audit", 1, "id", str(UUID(int=13))),
                ("audit", 0, "millSeconds", float("nan"))]:
            with self.subTest(phase=phase, frame=frame, key=key, value=value):
                state = self.states[phase][frame]["interrupted"]
                original, state[key] = state[key], value
                self.assertEqual("fail", self.run_fixture())
                state[key] = original
        self.states["resume"][0]["control"]["planks"] = 1
        self.assertEqual("fail", self.run_fixture())

    def test_missing_duplicate_reordered_or_reused_observations_cannot_pass(self):
        original = self.states["resume"]
        for rows in (original[1:], [*original, original[1]], original[::-1],
                     [dict(row, boot=self.states["seed"][0]["boot"]) for row in original]):
            self.states["resume"] = rows
            self.assertEqual("unknown", self.run_fixture())
        self.states["resume"] = original
        original[0]["interrupted"].pop("woodCarry")
        self.assertEqual("unknown", self.run_fixture())

    def test_both_loaders_and_consistent_provenance_are_required_for_both_domains(self):
        checkout = SimpleNamespace(revision="abc", changed_since=lambda _: False, edits=[], newest=None)

        def status():
            features = report(self.root, checkout)["features"]
            values = [features[k]["server restart"]["status"] for k in ("research", "production")]
            self.assertEqual(values[0], values[1])
            return values[0]

        self.run_fixture()
        stamp = dict(revision="abc", modified=False)
        (self.path / "provenance.json").write_text(json.dumps(stamp))
        (self.path / "result.json").write_text(json.dumps(dict(stamp, status="pass")))
        self.assertEqual("missing", status())
        self.path = self.path.with_name("fabric-example")
        self.path.mkdir()
        for rows in self.states.values():
            for row in rows:
                row["loader"] = "fabric"
        self.run_fixture()
        self.assertEqual("unknown", status())
        (self.path / "provenance.json").write_text(json.dumps(stamp))
        for edited, expected in [(True, "unknown"), (False, "pass")]:
            (self.path / "result.json").write_text(json.dumps(dict(stamp, status="pass", modified=edited)))
            self.assertEqual(expected, status())
        # A successful cached verdict cannot replace the raw audit.
        self.states["resume"][0]["interrupted"]["woodCarry"] = 0
        self.run_fixture()
        self.assertEqual("fail", status())

    def test_can_only_prepare_fresh_configuration(self):
        folder = self.path / "config"
        checker.prepare(folder)
        stock = (folder / "businesscraft/upgrades.csv").read_text()
        self.assertEqual(1, stock.count("lab_store,"))
        with self.assertRaises(FileExistsError):
            checker.prepare(folder)


if __name__ == "__main__":
    unittest.main()
