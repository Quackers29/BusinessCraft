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
import tourism_restart_evidence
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
        for name in ("contract.SellContractTest", "town.data.VisitBufferTest", "production.ProductionRecipeTest"):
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

    def tourism_restart(self, loader, name="a1", change=None, skip=()):
        """Six boots of two worlds that paid once. change(state) edits a snapshot, or drops it by returning False."""
        base = f"common/build/verification/tourism-restarts/{loader}-{name}"
        for case in ("control", "shutdown"):
            for phase in ("seed", "resume", "audit"):
                if f"{case}/{phase}" in skip:
                    (self.root / base / case / f"{phase}.log").unlink(missing_ok=True)
                    continue
                lines = []
                points = ("start", "paid" if case == "control" else "accepted", "stopping") if phase == "seed" \
                    else ("loaded", "settled", "stopping")
                for point in points:
                    state = self.tourism_state(loader, case, phase, point)
                    if change is None or change(state) is not False:
                        lines.append(f"[05:06:32] [Server thread/INFO] [X/]: TOURISM_STATE {json.dumps(state)}")
                self.put(f"{base}/{case}/{phase}.log", "\n".join([*lines, "", "TOURISM_EXIT 0", ""]))
            self.put(f"{base}/{case}/provenance.json", self.stamp())

    @staticmethod
    def tourism_state(loader, case, phase, point):
        waiting = case == "shutdown" and phase == "seed" and point != "start"
        paid = point != "start" and not waiting
        reward = dict(id=f"fare-{case}", source="TOURIST_ARRIVAL", status="UNCLAIMED", emeralds=8, stacks=1, tourists="2",
                      blocks=400)
        return dict(loader=loader, case=case, phase=phase, point=point, tick=1 if point == "loaded" else 261,
                    town=f"town-{case}", origin=f"origin-{case}", centreLinked=True, platformLive=point not in ("start", "loaded"),
                    pendingVisitors=2 if waiting else 0, pendingBlocks=800.0 if waiting else 0.0,
                    standingTourists=2 if point == "start" else 0, visitors=2 if paid else 0, treasury=102 if paid else 100,
                    rewards=[reward] if paid else [], settings=dict(tourism_restart_evidence.SETTINGS))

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
            self.tourism_restart(loader)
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
                            ("tourism", "server restart"), ("production", "unit"), ("production", "codec reload")}, green)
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
                (f"{run}/tourism-restarts/forge-a1/control/resume.log", "tourism", "server restart"),
                (f"{run}/tourism-restarts/fabric-a1/shutdown/seed.log", "tourism", "server restart"),
                (f"{run}/tourism-restarts/fabric-a1/shutdown/provenance.json", "tourism", "server restart"),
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

    def test_production_walk_has_its_own_reload_witness(self):
        for graph, count in [(None, 1), (dict(transactions={"mill": 1}), 2)]:
            for action, outcome in [("reload", "pass"), ("step", "missing")]:
                mill = dict(status="pass", actions=1, transitions={f"partial.{action}.partial": 1})
                self.common_run(runId=WALK, graph=graph, walks={"production": mill})
                self.put(f"common/build/verification/production/{WALK}/summary.json", mill)
                production = report(self.root)["features"]["production"]
                self.assertEqual("pass", production["stateful"]["status"])
                self.assertEqual(outcome, production["codec reload"]["status"])
                self.assertEqual(count, len(production["codec reload"]["evidence"]))

    def test_research_has_distinct_units_and_no_inferred_restart(self):
        self.common_run(runId=WALK, total=12)
        self.suite("town.components.TownUpgradeComponentTest")
        self.walk("research", transitions={"studying.reload.studying": 720})
        self.assertEqual(["pass", "pass", "pass", "missing", "missing"],
                         [self.status("research", kind) for kind in evidence_report.KINDS])
        self.suite("town.components.TownUpgradeComponentTest", skipped=3)
        self.assertEqual("missing", self.status("research", "unit"))
        self.assertEqual("pass", self.status("production", "unit"))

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

    def test_a_walk_alone_cannot_certify_units(self):
        self.common_run(total=10)
        self.suite("contract.SellContractTest", skipped=3)
        self.suite("contract.ContractWalkTest", tests=1)
        self.assertEqual("missing", self.status("contracts", "unit"))

    def test_same_test_total_but_replaced_xml_is_unknown(self):
        self.common_run()
        digest = evidence_report.xml_fingerprint(self.root / "common/build/test-results/test")
        self.common_run(commonXmlDigest=digest)
        self.assertEqual("pass", self.status("contracts", "unit"))
        self.suite("contract.SellContractTest", skipped=1)
        self.assertEqual("unknown", self.status("contracts", "unit"))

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

    # ---- Tourist fares across a restart ---------------------------------------------------------

    def restarted(self, **run):
        """The tourism restart cell with a good Fabric run and this Forge run."""
        self.tourism_restart("fabric")
        self.tourism_restart("forge", **run)
        return self.status("tourism", "server restart")

    def test_other_evidence_is_not_a_tourism_restart(self):
        self.common_run()
        for loader in ("forge", "fabric"):
            self.restart(loader)
            self.put(f"common/build/verification/restarts/{loader}-a1/provenance.json", self.stamp())
        self.assertEqual(("pass", "pass", "missing"), (self.status("contracts", "server restart"),
                         self.status("tourism", "codec reload"), self.status("tourism", "server restart")))
        self.tourism_restart("forge")
        self.assertEqual("missing", self.status("tourism", "server restart"))
        self.assertEqual("pass", self.restarted())

    def test_contract_logs_in_the_tourism_folder_do_not_count(self):
        for case in ("control", "shutdown"):
            for phase in ("seed", "resume", "audit"):
                self.put(f"common/build/verification/tourism-restarts/forge-a1/{case}/{phase}.log",
                         f"RESTART_PASS phase={phase} id=1\nTOURISM_EXIT 0\n")
        self.tourism_restart("fabric")
        self.assertEqual("unknown", self.status("tourism", "server restart"))

    def test_every_phase_and_snapshot_is_needed(self):
        for case in ("control", "shutdown"):
            for phase in ("seed", "resume", "audit"):
                with self.subTest(missing=f"{case}/{phase}"):
                    self.assertEqual("unknown", self.restarted(skip=(f"{case}/{phase}",)))
                for point in ("start", "paid", "accepted", "loaded", "settled", "stopping"):
                    state = self.tourism_state("forge", case, phase, point)
                    if point == "start" and phase != "seed" or point in ("loaded", "settled") and phase == "seed" \
                            or point in ("paid", "accepted") and (phase != "seed" or (point == "paid") != (case == "control")):
                        continue
                    with self.subTest(missing=state["point"], case=case, phase=phase):
                        self.assertEqual("unknown", self.restarted(change=lambda s: (s["case"], s["phase"], s["point"])
                                                                   != (case, phase, point)))

    def test_wrong_money_fails(self):
        def lost(s):
            if s["case"] == "shutdown" and s["phase"] != "seed":
                s.update(rewards=[], visitors=0, treasury=100)

        def late(s):
            if s["phase"] == "audit" and s["point"] != "loaded":
                s["rewards"].append(dict(s["rewards"][0], id="again"))

        def renamed(s):
            if s["phase"] == "audit":
                s["rewards"][0]["id"] = "other"

        def value(**changes):
            return lambda s: s.update(changes) if s["phase"] == "resume" else None

        for name, change in dict(lost=lost, late=late, renamed=renamed, bonus=value(treasury=104), none=value(treasury=100),
                                 visitors=value(visitors=4), town=value(town="t"), unlinked=value(centreLinked=False),
                                 returned=value(standingTourists=2)).items():
            with self.subTest(change=name):
                self.assertEqual("fail", self.restarted(change=change))

    def test_wrong_credited_distance_fails(self):
        self.assertEqual("fail", self.restarted(
            change=lambda s: s.update(pendingBlocks=600.0) if s["pendingVisitors"] else None))

    def test_a_missing_shutdown_hook_fails_even_without_its_snapshot(self):
        def unhooked(s):
            if s["case"] == "shutdown" and s["phase"] != "seed":
                s.update(rewards=[], visitors=0, treasury=100)
            return (s["case"], s["phase"], s["point"]) != ("shutdown", "seed", "stopping")
        self.assertEqual("fail", self.restarted(change=unhooked))

    def test_a_shutdown_that_had_nothing_to_pay_is_not_green(self):
        paid = self.tourism_state("forge", "shutdown", "resume", "settled")

        def early(points):
            def change(s):
                if s["case"] == "shutdown" and s["phase"] == "seed" and s["point"] in points:
                    s.update({key: paid[key] for key in ("rewards", "visitors", "treasury", "pendingVisitors", "pendingBlocks")})
            return change

        def seeded(**changes):
            return lambda s: s.update(changes) if s["pendingVisitors"] else None

        for name, change in dict(timer=early(("accepted", "stopping")), between=early(("stopping",)),
                                 unloaded=seeded(platformLive=False), one=seeded(pendingVisitors=1, pendingBlocks=400.0),
                                 ran_on=lambda s: s.update(tick=300) if s["point"] == "stopping" and s["pendingVisitors"] else None
                                 ).items():
            with self.subTest(change=name):
                self.assertEqual("unknown", self.restarted(change=change))

    def test_mixed_runs_are_not_green(self):
        base = "common/build/verification/tourism-restarts/forge-a1"
        short = lambda s: s.update(tick=20) if s["point"] == "settled" else None
        for name, change in dict(loader=lambda s: s.update(loader="fabric"), case=lambda s: s.update(case="control"),
                                 phase=lambda s: s.update(phase="seed"), world=lambda s: s.update(town="t", origin="o"),
                                 settings=lambda s: s["settings"].update(bonusPercent=10), short=short).items():
            with self.subTest(change=name):
                self.assertEqual("unknown", self.restarted(change=change))
        self.assertEqual("pass", self.restarted())
        for stamp in (dict(self.stamp(), revision="0" * 40), dict(self.stamp(), modified=True)):
            self.put(f"{base}/control/provenance.json", stamp)
            self.assertEqual("unknown", self.status("tourism", "server restart"))

    def test_exit_codes_and_errors(self):
        log = "common/build/verification/tourism-restarts/forge-a1/shutdown/audit.log"
        self.assertEqual("pass", self.restarted())
        good = (self.root / log).read_text(encoding="utf-8")
        for body, expected in ((good.replace("TOURISM_EXIT 0", ""), "unknown"), (good + "TOURISM_EXIT 0\n", "unknown"),
                               (good.replace("TOURISM_EXIT 0", "TOURISM_EXIT 124"), "fail"),
                               (good + "TOURISM_FAIL shutdown:audit\n", "fail")):
            self.put(log, body)
            self.assertEqual(expected, self.status("tourism", "server restart"))

    def test_the_newest_tourism_run_counts_and_a_fault_run_is_ignored(self):
        self.assertEqual("pass", self.restarted())
        base = self.root / "common/build/verification/tourism-restarts"
        self.put("common/build/verification/tourism-restarts/fault-no-flush-forge-x/verdict.txt", "FAIL")
        self.assertEqual("pass", self.status("tourism", "server restart"))
        os.utime(base / "forge-a1", (1, 1))
        self.tourism_restart("forge", name="b2", skip=("shutdown/audit",))
        self.assertEqual("unknown", self.status("tourism", "server restart"))

    def test_the_settings_written_for_the_server_are_the_ones_expected(self):
        shipped = (Path(__file__).resolve().parents[1]
                   / "common/src/main/resources/assets/businesscraft/config/businesscraft.toml").read_text(encoding="utf-8")
        changed = tourism_restart_evidence.configure(shipped)
        self.assertEqual(len(shipped.splitlines()), len(changed.splitlines()))
        self.assertIn("arrivalRewardSize = 25", changed)
        with self.assertRaises(SystemExit):
            tourism_restart_evidence.configure(shipped.replace("arrivalRewardSize", "renamed"))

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
