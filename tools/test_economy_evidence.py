"""Evidence reader checks on synthetic files. No Gradle, no Minecraft.

    python3 tools/test_economy_evidence.py

The name matches the pattern ./bc-test verify uses for its own runner checks.
"""
import contextlib
import io
import json
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest

sys.path.insert(0, str(Path(__file__).resolve().parent))
import evidence_report
from evidence_report import report, text

WALK = "0123abcd"
PACKAGE = "com.quackers29.businesscraft."


class EvidenceTest(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.root = Path(folder.name)
        self.git("init", "-q")
        self.put(".gitignore", "build/\nshowcase-output/\n")
        self.put("common/src/Code.java", "one")
        self.put("README.md", "words")
        self.commit()

    # ---- A small checkout with a full set of evidence -------------------------------------------

    def git(self, *args):
        command = ["git", "-c", "user.name=t", "-c", "user.email=t@example.invalid", "-c", "commit.gpgsign=false", *args]
        return subprocess.run(command, cwd=self.root, capture_output=True, text=True, check=True).stdout.strip()

    def commit(self):
        self.git("add", "-A")
        self.git("commit", "-qm", "x")
        self.revision = self.git("rev-parse", "HEAD")

    def put(self, name, body):
        path = self.root / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(body if isinstance(body, str) else json.dumps(body), encoding="utf-8")
        return path

    def stamp(self):
        return dict(revision=self.revision, modified=False)

    def common_run(self, **changes):
        walk = f"common/build/verification/contracts/{WALK}/summary.json"
        doc = dict(status="pass", total=9, skipped=0, contracts=dict(status="pass", evidence=walk),
                   graph=dict(transactions={"recipe:bakery": 3}), **self.stamp())
        doc.update(changes)
        self.put("common/build/verification/result.json", {k: v for k, v in doc.items() if v is not None})
        for name in ("contract.SellContractTest", "town.data.VisitBufferTest", "production.UpgradeNodeTest"):
            self.suite(name)
        for feature in ("contracts", "tourism"):
            self.walk(feature)

    def suite(self, name, tests=3, skipped=0, failures=0):
        self.put(f"common/build/test-results/test/TEST-{PACKAGE}{name}.xml",
                 f'<testsuite name="{PACKAGE}{name}" tests="{tests}" skipped="{skipped}" failures="{failures}" errors="0"/>')

    def walk(self, feature, **changes):
        reload = "OPEN.reload.OPEN" if feature == "contracts" else "WAITING.stop.IDLE"
        self.put(f"common/build/verification/{feature}/{WALK}/summary.json",
                 dict(dict(status="pass", actions=720, transitions={reload: 4, "SOLD.assign.COURIER": 2}), **changes))

    def restart(self, loader, phases=("seed", "resume", "audit"), name="a1"):
        for phase in phases:
            self.put(f"common/build/verification/restarts/{loader}-{name}/{phase}.log", f"RESTART_PASS phase={phase} id=1")

    def smoke(self, folder, when="2026-01-01_000000", overall="PASS", **changes):
        run = f"{when}_mp-smoke_{folder}"
        doc = dict(evidence="multiplayer", feature="contracts", status="pass", loader=folder, run=run,
                   rounds=[dict(id="alpha-first")], failures=[], knownGaps=[], **self.stamp())
        doc.update(changes)
        self.put(f"showcase-output/{run}/courier.json", doc)
        self.put(f"showcase-output/{run}/result.json", dict(status=overall))

    def everything(self):
        self.common_run()
        for loader in ("forge", "fabric"):
            self.restart(loader)
            self.put(f"common/build/verification/restarts/{loader}-a1/provenance.json", self.stamp())
            self.smoke(loader)

    def status(self, feature, kind):
        return report(self.root)["features"][feature][kind]["status"]

    def statuses(self):
        return {(feature, kind): cell["status"] for feature, kinds in report(self.root)["features"].items()
                for kind, cell in kinds.items()}

    # ---- Green, and what must not be green ------------------------------------------------------

    def test_complete_evidence_is_green_and_gaps_stay_visible(self):
        self.everything()
        green = {key for key, status in self.statuses().items() if status == "pass"}
        self.assertEqual({("contracts", kind) for kind in evidence_report.KINDS}
                         | {("tourism", "unit"), ("tourism", "stateful"), ("tourism", "codec reload"),
                            ("production", "unit"), ("production", "codec reload")}, green)
        self.assertEqual({"pass", "missing"}, set(self.statuses().values()))

    def test_nothing_is_green_without_files(self):
        self.assertEqual({"missing"}, set(self.statuses().values()))

    def test_each_missing_or_broken_file_costs_its_own_cell(self):
        run = "common/build/verification"
        smoke = "showcase-output/2026-01-01_000000_mp-smoke_forge"
        for name, feature, kind in (
                (f"{run}/result.json", "contracts", "unit"),
                (f"{run}/contracts/{WALK}/summary.json", "contracts", "stateful"),
                (f"{run}/contracts/{WALK}/summary.json", "contracts", "codec reload"),
                (f"{run}/tourism/{WALK}/summary.json", "tourism", "stateful"),
                (f"{run}/result.json", "production", "codec reload"),
                (f"{run}/restarts/fabric-a1/audit.log", "contracts", "server restart"),
                (f"{smoke}/courier.json", "contracts", "multiplayer"),
                (f"{smoke}/result.json", "contracts", "multiplayer")):
            for body in (None, "", "{", "[]", "{}"):
                with self.subTest(name=name, body=body):
                    self.everything()
                    self.assertEqual("pass", self.status(feature, kind))
                    if body is None:
                        (self.root / name).unlink()
                    else:
                        self.put(name, body)
                    self.assertIn(self.status(feature, kind), ("missing", "unknown"))

    def test_code_committed_since_is_stale_but_documentation_is_not(self):
        self.everything()
        self.put("README.md", "new words")
        self.commit_keeping_evidence()
        self.assertEqual("pass", self.status("contracts", "multiplayer"))
        self.put("common/src/Code.java", "two")
        self.commit_keeping_evidence()
        self.assertEqual({"stale", "missing"}, set(self.statuses().values()))

    def commit_keeping_evidence(self):
        self.git("add", "-A")
        self.git("commit", "-qm", "later")

    def test_uncommitted_code_makes_evidence_stale(self):
        self.everything()
        self.put("README.md", "draft")
        self.assertEqual("pass", self.status("contracts", "unit"))
        self.put("common/src/New.java", "draft")
        self.assertEqual({"stale", "missing"}, set(self.statuses().values()))

    def test_unrecorded_provenance_is_unknown_or_stale(self):
        self.common_run(revision=None, modified=None)
        path = self.root / "common/build/verification/result.json"
        row = report(self.root)["features"]["contracts"]["unit"]["evidence"][0]
        self.assertEqual(("unknown", "unknown"), (row["status"], row["revision"]))
        os.utime(path, (1, 1))
        self.assertEqual("stale", self.status("contracts", "unit"))

    def test_a_dirty_or_foreign_revision_is_unknown(self):
        for change in (dict(modified=True), dict(modified=None), dict(revision="0" * 40), dict(revision="--help")):
            with self.subTest(change=change):
                self.common_run(**change)
                self.assertEqual("unknown", self.status("contracts", "unit"))

    def test_without_git_nothing_is_green(self):
        self.everything()
        (self.root / ".git").rename(self.root / "gone")
        self.assertNotIn("pass", self.statuses().values())

    # ---- One kind of evidence never stands in for another ---------------------------------------

    def test_scripted_assignment_is_not_multiplayer(self):
        self.common_run()
        self.restart("forge")
        self.restart("fabric")
        self.assertEqual("missing", self.status("contracts", "multiplayer"))
        # Even a file in the right place has to say it came from two clients, and show the rounds.
        for change in (dict(evidence="scripted"), dict(evidence=None), dict(rounds=[]), dict(loader="forge2"),
                       dict(run="copied"), dict(feature="tourism")):
            with self.subTest(change=change):
                self.smoke("fabric")
                self.smoke("forge", **change)
                self.assertEqual("unknown", self.status("contracts", "multiplayer"))

    def test_an_old_smoke_without_a_race_is_not_multiplayer_evidence(self):
        self.smoke("forge")
        self.smoke("fabric")
        self.assertEqual("pass", self.status("contracts", "multiplayer"))
        self.put("showcase-output/2026-02-01_000000_mp-smoke_forge/result.json", dict(status="PASS"))
        self.assertEqual("unknown", self.status("contracts", "multiplayer"))

    def test_the_newest_run_counts_and_one_loader_cannot_cover_the_other(self):
        self.smoke("forge")
        self.assertEqual("missing", self.status("contracts", "multiplayer"))
        self.smoke("fabric")
        self.smoke("forge", when="2026-03-01_000000", status="fail", failures=["two winners"])
        cell = report(self.root)["features"]["contracts"]["multiplayer"]
        self.assertEqual(["fail", "pass"], [row["status"] for row in cell["evidence"]])
        self.assertEqual(("fail", "two winners"), (cell["status"], cell["evidence"][0]["note"]))

    def test_a_walk_from_an_earlier_run_does_not_count(self):
        self.common_run()
        os.rename(self.root / f"common/build/verification/tourism/{WALK}", self.root / "common/build/verification/tourism/old")
        self.assertEqual("missing", self.status("tourism", "stateful"))

    def test_a_walk_without_reloads_is_not_reload_evidence(self):
        self.common_run()
        self.walk("contracts", transitions={"OPEN.a.OPEN": 5})
        self.assertEqual(("pass", "missing"),
                         (self.status("contracts", "stateful"), self.status("contracts", "codec reload")))

    # ---- Failures and partial runs --------------------------------------------------------------

    def test_failures_show_where_they_belong(self):
        self.common_run(status="fail")
        self.suite("contract.SellContractTest", failures=1)
        self.walk("tourism", status="fail", rule="fare.total")
        self.assertEqual("fail", self.status("contracts", "unit"))
        self.assertEqual("unknown", self.status("production", "unit"))
        self.assertEqual("fail", self.status("tourism", "stateful"))

    def test_skipped_mixed_or_unfinished_tests_are_not_green(self):
        self.common_run()
        self.suite("contract.SellContractTest", skipped=3)
        self.assertEqual("missing", self.status("contracts", "unit"))
        self.suite("contract.SellContractTest", tests=4)
        self.assertEqual("unknown", self.status("contracts", "unit"))
        self.common_run(status="incomplete")
        self.assertEqual("unknown", self.status("contracts", "unit"))

    def test_an_interrupted_or_failed_restart(self):
        self.restart("fabric")
        self.restart("forge", phases=("seed",))
        self.assertEqual("unknown", self.status("contracts", "server restart"))
        self.put("common/build/verification/restarts/forge-a1/resume.log", "RESTART_FAIL phase=resume")
        self.assertEqual("fail", self.status("contracts", "server restart"))

    def test_a_rejected_candidate_leaves_passing_checks_alone(self):
        self.everything()
        before = self.statuses()
        rejected = dict(finalist="{economy.reserveFloorLow=125}", suggestion=None, violations=[dict(seed="97")])
        self.put("common/build/verification/deep.json", dict(status="pass", lab=rejected))
        body = report(self.root)
        self.assertEqual("candidate rejected", body["balance"]["status"])
        self.assertEqual(before, self.statuses())
        self.assertEqual("pass", body["features"]["contracts"]["unit"]["status"])
        self.assertIn("advice, not a check", text(body))

    # ---- Output ---------------------------------------------------------------------------------

    def test_text_json_and_exit_code(self):
        self.everything()
        code, printed = self.run_main()
        self.assertEqual(0, code)
        self.assertIn(self.revision[:12], printed)
        self.assertLess(max(len(line) for line in printed.splitlines()[:5]), 100)
        saved = json.loads((self.root / "common/build/verification/evidence.json").read_text(encoding="utf-8"))
        row = saved["features"]["contracts"]["multiplayer"]["evidence"][0]
        self.assertEqual(("forge", "2026-01-01_000000_mp-smoke_forge", self.revision,
                          "showcase-output/2026-01-01_000000_mp-smoke_forge/courier.json"),
                         (row["loader"], row["run"], row["revision"], row["path"]))
        self.assertEqual(saved, json.loads(self.run_main("--json")[1]))
        self.smoke("forge", status="fail")
        self.assertEqual(1, self.run_main()[0])

    def run_main(self, *args):
        printed = io.StringIO()
        before = sys.argv
        sys.argv = ["evidence_report.py", "--root", str(self.root), *args]
        try:
            with contextlib.redirect_stdout(printed):
                return evidence_report.main(), printed.getvalue()
        finally:
            sys.argv = before


if __name__ == "__main__":
    unittest.main()
