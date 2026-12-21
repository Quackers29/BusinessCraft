"""Verifier regressions. Use temporary receipts, never the active checkout's evidence."""
import json
from pathlib import Path
import tempfile
import unittest

from verification_runs import (WALKS, RunBusy, collect_walks, exclusive_run, publish,
                               trace_scenario, xml_fingerprint)


class RunTests(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        self.summary = {"status": "pass", "actions": 4, "transitions": {"A.list.B": 4}}

    def put(self, scenario, doc):
        path = self.root / scenario / "run-1" / "summary.json"
        path.parent.mkdir(parents=True, exist_ok=True)
        publish(path, doc)
        return path

    def test_busy_writer_cannot_truncate_the_current_receipt(self):
        verdict = self.root / "result.json"
        with exclusive_run(self.root):
            publish(verdict, self.summary)
            with self.assertRaises(RunBusy):
                with exclusive_run(self.root):
                    publish(verdict, {"status": "incomplete"})
        with exclusive_run(self.root):
            self.assertEqual(self.summary, json.loads(verdict.read_text()))

    def test_corrupt_missing_or_partial_coverage_never_passes(self):
        for scenario in WALKS:
            self.put(scenario, self.summary)
        for bad in [None, {}, dict(self.summary, actions=5), dict(self.summary, transitions={}),
                    dict(self.summary, transitions={"A.tick.B": -2, "B.drop.C": 6})]:
            self.put("tourism", bad)
            result = collect_walks(self.root, self.root, "run-1", WALKS)
            self.assertEqual("incomplete", result["tourism"]["status"])
            self.assertEqual("pass", result["contracts"]["status"])
        self.assertTrue(all(r["status"] == "incomplete"
                            for r in collect_walks(self.root, self.root, "run-2", WALKS).values()))

    def test_scenario_drives_replay_including_failure_hint(self):
        for scenario in WALKS:
            path = self.put(scenario, {"status": "fail", "rule": "fault"})
            trace = path.with_name("reduced.json")
            publish(trace, dict(version=1, scenario=scenario, actions=["tick"]))
            self.assertEqual(scenario, trace_scenario(trace))
            row = collect_walks(self.root, self.root, "run-1", [scenario])[scenario]
            self.assertEqual(f"./bc-test replay {scenario}/run-1/reduced.json", row["replay"])
        for bad in [dict(version=2, scenario="contracts", actions=["tick"]),
                    dict(version=1, scenario="../escape", actions=["tick"]),
                    dict(version=1, scenario="tourism", actions=[])]:
            publish(trace, bad)
            with self.assertRaises(ValueError):
                trace_scenario(trace)

    def test_exploration_requires_an_equal_budget_and_runnable_witnesses(self):
        stats = dict(actionsPerArm=2, prefixActions=0, control=1, guided=1, union=1,
                     cases=1, replayActions=1, controlOnly=[], guidedOnly=[])
        path = self.put("contracts", dict(self.summary, exploration=stats))
        folder = path.parent / "corpus"
        folder.mkdir()
        case = folder / "case-1.json"
        index = folder / "index.json"

        def status(budget=2):
            return collect_walks(self.root, self.root, "run-1", ["contracts"], budget)["contracts"]["status"]

        publish(index, {case.name: ["A.list.B"]})
        self.assertEqual("incomplete", status())
        publish(case, dict(version=1, scenario="tourism", actions=["poll"]))
        self.assertEqual("incomplete", status())
        publish(case, dict(version=1, scenario="contracts", actions=["list:5"]))
        self.assertEqual("pass", status())
        self.assertEqual("incomplete", status(3))
        for bad in [{"../case.json": ["A.list.B"]}, {case.name: ["unseen"]}, {case.name: ["A.list.B"] * 2}]:
            publish(index, bad)
            self.assertEqual("incomplete", status())
        self.put("contracts", self.summary)
        self.assertEqual("incomplete", status())

    def test_equal_sized_replacement_results_have_different_identities(self):
        path = self.root / "TEST-one.xml"
        path.write_text('<testsuite name="one" tests="3"/>')
        before = xml_fingerprint(self.root)
        path.write_text('<testsuite name="two" tests="3"/>')
        self.assertNotEqual(before, xml_fingerprint(self.root))
