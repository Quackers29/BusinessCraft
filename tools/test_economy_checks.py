import csv
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

from economy_checks import config_coverage
from economy_selection import checkout_state, run_provenance, selection


class ProvenanceTests(unittest.TestCase):
    @patch("economy_selection.subprocess.check_output")
    def test_clean_requires_same_revision_and_no_edits_at_either_end(self, git):
        head = b"a" * 40
        for before, after, end, dirty in [
            (b"", b"", head, False),
            (b"M  a.java", b"", head, True),
            (b"", b"?? b.java", head, True),
            (b"", b"", b"b" * 40, True),
        ]:
            with self.subTest(before=before, after=after, end=end):
                git.side_effect = [head, before, end, after]
                self.assertEqual(run_provenance(".", checkout_state(".")),
                                 dict(revision=head.decode(), modified=dirty))

    @patch("economy_selection.subprocess.check_output", side_effect=FileNotFoundError)
    def test_git_unavailable_cannot_certify_a_clean_run(self, git):
        self.assertEqual(run_provenance(".", checkout_state(".")), dict(revision=None, modified=None))
        self.assertIsNone(run_provenance(".", ("a" * 40, False))["modified"])


class SelectionTests(unittest.TestCase):
    def test_change_follows_test_helpers_and_includes_new_tests(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            folder = root / "common/src/test/java"
            folder.mkdir(parents=True)
            (folder / "Fixture.java").write_text("class Fixture { Fare fare; }", encoding="utf-8")
            (folder / "TripTest.java").write_text("class TripTest { @Test void trip() { new Fixture(); } }",
                                                encoding="utf-8")
            (folder / "NewTest.java").write_text("class NewTest { @TestFactory Object cases() {} }",
                                               encoding="utf-8")
            paths = ["common/src/main/java/Fare.java", "common/src/test/java/NewTest.java"]
            plan = selection(root, paths, ["*SmokeTest"])
            self.assertEqual({"*.NewTest", "*.TripTest", "*SmokeTest"}, set(plan["filters"]))
            unknown = selection(root, ["common/src/main/java/Unknown.java"], ["*SmokeTest"])
            self.assertEqual("all common", unknown["scope"])
            self.assertEqual([], unknown["filters"])

    def test_csv_adds_simulation_and_build_files_widen_to_all(self):
        csv_path = "common/src/main/resources/pack/new.csv"
        self.assertIn("*.debug.production.*", selection(Path(), [csv_path], [])["filters"])
        self.assertEqual("all common", selection(Path(), ["build.gradle"], [])["scope"])
        self.assertTrue(selection(Path(), ["fabric/build.gradle"], [])["notes"])
        self.assertEqual(["*SmokeTest"], selection(Path(), ["TESTING_PLAN.md"], ["*SmokeTest"])["filters"])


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

    def test_single_setting_does_not_claim_the_rest_were_tested(self):
        self.ranking.write_text("phase,candidate,individualKey,individualValue,casesAffected\n"
                                "train,1,conditional,3,0\n", encoding="utf-8")
        coverage = config_coverage(self.out, self.ranking, "conditional")
        self.assertEqual("focused effect", coverage["probe"]["status"])
        self.assertEqual(2, coverage["status"]["awaiting sweep"])
        self.assertEqual([], coverage["unresolved"])
        with self.assertRaisesRegex(ValueError, "unknown setting"):
            config_coverage(self.out, self.ranking, "removed")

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
