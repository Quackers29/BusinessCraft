import csv
from pathlib import Path
import tempfile
import unittest

from economy_checks import config_coverage


class CoverageTests(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.out = Path(tmp.name)
        (self.out / "settings.csv").write_text(
            "key,accepted\nnew,1|2\nconditional,3\nuntested,4\nflag,\n", encoding="utf-8")
        (self.out / "scenarios.csv").write_text(
            "key,scenario,resultA,resultB,connection\nconditional,active,5,6,game reads setting\n"
            "untested,invariant,5,5,game reads setting\n", encoding="utf-8")
        self.ranking = self.out / "ranking.csv"
        self.ranking.write_text(
            "phase,candidate,individualKey,individualValue,casesAffected\ntrain,0,,,0\n"
            "train,1,new,1,0\ntrain,2,new,2,1\ntrain,3,conditional,3,0\n"
            "train,4,untested,4,0\nholdout,4,untested,4,2\n", encoding="utf-8")

    def test_coverage_counts_keys_once_and_records_only_paired_effects(self):
        result = config_coverage(self.out, self.ranking)
        self.assertEqual(2, result["focusedKeys"])
        self.assertEqual(["conditional"], result["conditional"])
        self.assertEqual(["untested"], result["unresolved"])
        self.assertEqual(1, result["status"]["world effect"])
        with (self.out / "coverage.csv").open(encoding="utf-8") as stream:
            rows = list(csv.DictReader(stream))
        self.assertEqual("2", rows[0]["worldEffectValues"])
        self.assertEqual("outside sweep", rows[-1]["status"])

    def test_diagnosis_never_imports_an_old_sweep(self):
        result = config_coverage(self.out)
        self.assertEqual(2, result["status"]["awaiting sweep"])
        self.assertEqual([], result["unresolved"])
        self.assertEqual([], result["conditional"])

    def test_manually_wired_component_is_not_a_game_read(self):
        with (self.out / "scenarios.csv").open("a", encoding="utf-8") as stream:
            stream.write("untested,parameter,5,6,component input\n")
        result = config_coverage(self.out, self.ranking)
        self.assertEqual(["untested"], result["componentOnly"])
        self.assertEqual(["conditional"], result["conditional"])

    def test_missing_or_duplicate_trials_are_not_zero_effects(self):
        with self.ranking.open("a", encoding="utf-8") as stream:
            stream.write("train,5,conditional,3,0\n")
        with self.assertRaisesRegex(ValueError, "conditional"):
            config_coverage(self.out, self.ranking)
        self.ranking.write_text("", encoding="utf-8")
        with self.assertRaisesRegex(ValueError, "missing evidence"):
            config_coverage(self.out, self.ranking)


if __name__ == "__main__":
    unittest.main()
