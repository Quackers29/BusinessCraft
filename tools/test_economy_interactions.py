import json
from pathlib import Path
import tempfile
import unittest

from economy_interactions import explain, interactions


class InteractionTests(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)
        (self.root / "settings.csv").write_text("key,simulated\na,yes\nb,yes\nc,no\n")
        (self.root / "coverage.csv").write_text(
            "key,status,defaultValue\na,focused effect,2\nb,outside sweep,false\nc,outside sweep,1\n")
        (self.root / "scenarios.csv").write_text(
            "key,scenario,resultA,resultB,connection,pinned,metric,valueA,valueB\n"
            "a,inventory,2,3,game reads setting,,stock,2,3\n")
        (self.root / "matrix.json").write_text(json.dumps(dict(axes=[
            dict(key=key, valid=values) for key, values in (("a", [2, 3]), ("b", [False, True]), ("c", [1]))])))
        self.trial = dict(context="b", original=False, alternate=True,
                          observed=dict(a=4, b=6), repeated=dict(a=4, b=6))
        self.obs = dict(control=dict(a=2, b=3), restored=dict(a=2, b=3),
                        trials=[self.trial], skipped={})
        self.data = dict(version=1, contexts=["a", "b"],
                         results=[dict(key="a", scenario="inventory", observations=self.obs)])

    def audit(self):
        (self.root / "interactions.json").write_text(json.dumps(self.data))
        return interactions(self.root)

    def test_detects_a_new_flag_and_distinguishes_the_missing_rule(self):
        summary, index = self.audit()
        self.assertEqual(1, summary["interactions"])
        self.assertEqual(["b"], summary["effectsWithoutScenario"])
        self.assertEqual(["c"], summary["outside"])
        self.assertEqual(["a"], summary["noTrial"])
        snapshot = dict(summary=dict(summary, path="effects.csv"), settings=index)
        self.assertIn("2 without a scenario", explain(snapshot, None)[0])
        text = "\n".join(explain(snapshot, "b"))
        self.assertIn("GAP", text)
        self.assertIn("[2,3]→[4,6]", text)
        self.assertIn("inventory", "\n".join(explain(snapshot, "a")))
        with self.assertRaisesRegex(ValueError, "unknown key"):
            explain(snapshot, "absent")

    def test_a_uniform_offset_is_distinct_from_an_interaction(self):
        self.trial.update(observed=dict(a=4, b=5), repeated=dict(a=4, b=5))
        summary, _ = self.audit()
        self.assertEqual((0, 1), (summary["interactions"], summary["shifts"]))
        self.trial.update(observed=dict(a=2, b=3), repeated=dict(a=2, b=3))
        summary, index = self.audit()
        self.assertEqual((0, 0), (summary["interactions"], summary["shifts"]))
        self.assertEqual([], index["b"]["effects"])
        self.assertEqual(1, index["b"]["trials"])

    def test_lost_duplicate_and_unexplained_trial_fail(self):
        self.obs["trials"] = []
        with self.assertRaisesRegex(ValueError, "missing b"):
            self.audit()
        self.obs["skipped"] = {"b": ""}
        with self.assertRaisesRegex(ValueError, "invalid exclusion"):
            self.audit()
        self.obs["skipped"] = {"b": "not isolated"}
        with self.assertRaisesRegex(ValueError, "no context trials"):
            self.audit()
        self.obs["trials"] = [self.trial]
        with self.assertRaisesRegex(ValueError, "duplicate"):
            self.audit()

    def test_duplicate_malformed_or_wrong_scenario_cannot_be_counted(self):
        self.data["results"] *= 2
        with self.assertRaisesRegex(ValueError, "unexpected"):
            self.audit()
        self.data["results"] = []
        with self.assertRaisesRegex(ValueError, "missing scenario"):
            self.audit()

    def test_reversed_trial_and_control_must_reproduce(self):
        self.trial["repeated"]["a"] = 5
        with self.assertRaisesRegex(ValueError, "repeat"):
            self.audit()
        self.obs["restored"]["a"] = 12
        with self.assertRaisesRegex(ValueError, "control differs"):
            self.audit()
        self.obs["control"]["a"] = 12
        with self.assertRaisesRegex(ValueError, "control differs"):
            self.audit()

    def test_self_comparison_and_non_finite_metrics_rejected(self):
        self.trial.update(alternate=False)
        with self.assertRaisesRegex(ValueError, "missing change"):
            self.audit()
        self.trial.update(alternate=True, observed=dict(a=float("nan"), b=6))
        with self.assertRaisesRegex(ValueError, "invalid observations"):
            self.audit()


if __name__ == "__main__":
    unittest.main()
