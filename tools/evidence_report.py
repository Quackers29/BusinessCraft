#!/usr/bin/env python3
"""Show what existing test evidence covers, by feature and kind of check. Runs no tests itself.

    python3 tools/evidence_report.py              compact text, plus common/build/verification/evidence.json
    python3 tools/evidence_report.py --json       print the JSON instead

    pass     the evidence passed, and records a revision whose code matches the checkout
    fail     the newest evidence failed
    unknown  it passed or stopped, but what it ran on is not recorded or cannot be trusted
    stale    the code changed after the evidence was made
    missing  no evidence found

Only pass is green. Each kind reads its own source, so a restart run that scripts its courier is never
multiplayer evidence. Balance suggestions are listed apart and never change a check. Exits 1 on a fail.
"""

from __future__ import annotations

import argparse
import json
from pathlib import Path
import re
import subprocess
import sys
import xml.etree.ElementTree as ET

sys.path.insert(0, str(Path(__file__).resolve().parent))
import tourism_restart_evidence
import progression_restart_evidence
from verification_runs import WALKS, xml_fingerprint

ROOT = Path(__file__).resolve().parents[1]
FEATURES = ("contracts", "tourism", "production", "research")
KINDS = ("unit", "stateful", "codec reload", "server restart", "multiplayer")
LOADERS = ("forge", "fabric")
ORDER = ("fail", "stale", "unknown", "missing", "pass")
VERDICT = "common/build/verification/result.json"
# Test classes by feature, matched after com.quackers29.businesscraft.
UNIT = {
    "contracts": re.compile(r"contract\.|data\.ContractSavedDataTest|town\.components\.TownContractComponentTest"),
    "tourism": re.compile(r"entity\.(tourist\.)?Tourist|economy\.TouristPayment|town\.data\.(ArrivalReward|Tourism|Tourist|Visit"
                          r"|PlatformTourist|DistanceMilestone)"),
    "production": re.compile(r"production\.(?!Upgrade|RepeatSpec)|debug\.production\.|town\.components\.(Production|Recipe|TownProduction|Labour|Needs)"),
    "research": re.compile(r"production\.(Upgrade|RepeatSpec)|town\.(components\.TownUpgrade|ai\.(Research|TownResearch)|viewmodel\.Upgrade)"),
}
# Text that cannot change what a check means, and this reader.
NOT_INPUT = re.compile(r"(^|/)[^/]+\.md$|^(docs|vault|tasks)/|^tools/(evidence_report|test_economy_evidence)\.py$")


class Checkout:
    """The code being reported on."""

    def __init__(self, root: Path):
        self.root = root
        self.revision = self._git("rev-parse", "HEAD")
        status = self._git("status", "--porcelain", "--untracked-files=all", "--no-renames")
        self.edits = None if status is None else self._inputs(line[3:] for line in status.splitlines())
        self.newest = self._newest()

    def _git(self, *args: str) -> str | None:
        try:
            return subprocess.run(["git", *args], cwd=self.root, capture_output=True, text=True, check=True).stdout.rstrip()
        except (OSError, subprocess.CalledProcessError):
            return None

    @staticmethod
    def _inputs(paths) -> list[str]:
        return [path for path in (p.strip('"') for p in paths) if path and not NOT_INPUT.search(path)]

    def _newest(self) -> float | None:
        files = self._git("ls-files", "--cached", "--others", "--exclude-standard")
        if files is None:
            return None
        times = [path.stat().st_mtime for path in (self.root / name for name in self._inputs(files.splitlines()))
                 if path.is_file()]
        return max(times, default=None)

    def changed_since(self, revision: str) -> bool | None:
        """Whether committed code differs between revision and HEAD. None when Git cannot tell."""
        if not re.fullmatch(r"[0-9a-f]{40}", revision):
            return None
        names = self._git("diff", "--name-only", "--no-renames", revision, "HEAD")
        return None if names is None else bool(self._inputs(names.splitlines()))


def entry(status: str, note: str = "", path: Path | str | None = None, run=None, revision=None, loader=None) -> dict:
    return dict(status=status, loader=loader, run=run or "unknown", revision=revision or "unknown",
                path=str(path) if path else None, note=note)


def provenance(checkout: Checkout, path: Path, revision, modified) -> tuple[str, str]:
    """Turn 'it passed' into the status it deserves for this checkout."""
    if isinstance(revision, str):
        changed = checkout.changed_since(revision)
        if changed is None:
            return "unknown", "recorded revision is not in this repository"
        if changed:
            return "stale", "code was committed since"
        if modified is not False:
            return "unknown", "ran with uncommitted changes" if modified else "does not say whether the tree was clean"
        if checkout.edits is None:
            return "unknown", "cannot read the working tree"
        if checkout.edits:
            return "stale", f"uncommitted code now, {checkout.edits[0]}"
        return "pass", ""
    if checkout.newest is None:
        return "unknown", "no revision recorded"
    if path.stat().st_mtime < checkout.newest:
        return "stale", "older than the code, no revision recorded"
    return "unknown", "newer than the code, no revision recorded"


def read(path: Path) -> dict | None:
    try:
        value = json.loads(path.read_text(encoding="utf-8"))
        return value if isinstance(value, dict) else None
    except (OSError, ValueError):
        return None


class Reader:
    def __init__(self, root: Path, checkout: Checkout):
        self.root = root
        self.checkout = checkout
        self.verdict_path = root / VERDICT
        self.verdict = read(self.verdict_path)

    def _judge(self, passed: bool, note: str, path: Path, run=None, doc=None, loader=None) -> dict:
        doc = doc or {}
        revision = doc.get("revision")
        shown = path.relative_to(self.root)
        if not passed:
            return entry("fail", note, shown, run, revision, loader)
        status, why = provenance(self.checkout, path, revision, doc.get("modified"))
        return entry(status, ", ".join(filter(None, (note, why))), shown, run, revision, loader)

    def _walk_id(self) -> str | None:
        if (self.verdict or {}).get("runId"):
            return self.verdict["runId"]
        evidence = ((self.verdict or {}).get("contracts") or {}).get("evidence")
        return Path(evidence).parent.name if isinstance(evidence, str) else None

    def _verdict_problem(self) -> dict | None:
        """The common run's own state, before looking at any part of it."""
        if not self.verdict_path.is_file():
            return entry("missing", "no common run")
        if self.verdict is None or self.verdict.get("status") not in ("pass", "fail"):
            return entry("unknown", "common run did not finish", self.verdict_path.relative_to(self.root))
        return None

    def unit(self, feature: str) -> list[dict]:
        problem = self._verdict_problem()
        if problem:
            return [problem]
        results = self.root / "common/build/test-results/test"
        if "commonXmlDigest" in self.verdict:
            if self.verdict["commonXmlDigest"] != xml_fingerprint(results):
                return [entry("unknown", "JUnit files changed since verification", VERDICT, self._walk_id())]
        total = skipped = ran = 0
        failed = []
        try:
            for path in sorted(results.glob("TEST-*.xml")):
                suite = ET.parse(path).getroot()
                count, missed = int(suite.get("tests", 0)), int(suite.get("skipped", 0))
                total, skipped = total + count, skipped + missed
                name = suite.get("name", "").removeprefix("com.quackers29.businesscraft.")
                if UNIT[feature].match(name) and name.split(".")[-1] not in WALKS.values():
                    ran += count - missed
                    if int(suite.get("failures", 0)) + int(suite.get("errors", 0)):
                        failed.append(name)
        except (ET.ParseError, ValueError):
            return [entry("unknown", "unreadable test results", results.relative_to(self.root))]
        run = self._walk_id()
        if failed:
            return [self._judge(False, f"failures in {', '.join(failed)}", self.verdict_path, run, self.verdict)]
        # The lab adds its own tests to the verdict, so compare against the part that is JUnit's common task.
        lab = 1 if "lab" in self.verdict else 0
        if total == 0 or self.verdict.get("total") not in (total, total + lab):
            return [entry("unknown", "test results and verdict come from different runs", VERDICT, run)]
        if not ran:
            return [entry("missing", "no tests ran for this feature in the latest common run", VERDICT, run)]
        if self.verdict["status"] != "pass":
            return [entry("unknown", f"{ran} tests passed inside a failed run", VERDICT, run)]
        return [self._judge(True, f"{ran} tests", self.verdict_path, run, self.verdict)]

    def _walk(self, feature: str) -> tuple[dict | None, dict | None]:
        """The walk of the latest common run. An older walk lying in the build directory does not count."""
        problem = self._verdict_problem()
        run = self._walk_id()
        if problem:
            return None, problem
        if run is None:
            return None, entry("missing", "latest common run had no walks")
        path = self.root / "common/build/verification" / feature / run / "summary.json"
        summary = read(path)
        if summary is None:
            return None, entry("missing", "latest common run did not walk this feature", run=run)
        if "walks" in self.verdict:
            receipt = self.verdict["walks"].get(feature)
            if not receipt or {k: v for k, v in receipt.items() if k not in ("evidence", "replay")} != summary:
                return None, entry("unknown", "summary differs from run receipt", path.relative_to(self.root), run)
        if summary.get("status") == "fail":
            return None, self._judge(False, str(summary.get("rule")), path, run, self.verdict)
        if summary.get("status") != "pass" or not summary.get("actions") or not summary.get("transitions"):
            return None, entry("unknown", "walk did not finish", path.relative_to(self.root), run)
        return dict(summary, path=path, run=run), None

    def stateful(self, feature: str) -> list[dict]:
        return [self._walk_row(name, False) for name in self._adapters(feature)]

    def _adapters(self, feature: str) -> list[str]:
        walks = (self.verdict or {}).get("walks", {})
        if feature == "contracts" and "shared-inventory" in walks:
            return ["contracts", "shared-inventory"]
        return [feature]

    def reload(self, feature: str) -> list[dict]:
        if feature == "production":
            problem = self._verdict_problem()
            if problem:
                return [problem]
            cases = ((self.verdict.get("graph") or {}).get("transactions")) or {}
            walks = [self._walk_row(feature, True)] if feature in self.verdict.get("walks", {}) else []
            if not cases:
                return walks or [entry("missing", "latest common run had no saved transactions")]
            if self.verdict["status"] != "pass":
                return walks + [entry("unknown", "saved transactions inside a failed run", VERDICT, self._walk_id())]
            return walks + [self._judge(True, f"{sum(cases.values())} transactions on {len(cases)} rules, each saved once",
                                self.verdict_path, self._walk_id(), self.verdict)]
        return [self._walk_row(name, True) for name in self._adapters(feature)]

    def _walk_row(self, feature: str, reload: bool) -> dict:
        walk, problem = self._walk(feature)
        if problem:
            return problem
        if not reload:
            return self._judge(True, f"{feature} {walk['actions']} actions", walk["path"], walk["run"], self.verdict)
        reloads = sum(count for key, count in walk["transitions"].items()
                      if key.partition(".")[2].partition(".")[0] in ("reload", "stop", "crash"))
        if not reloads:
            return entry("missing", "the walk never reloaded", walk["path"].relative_to(self.root), walk["run"])
        return self._judge(True, f"{feature} {reloads} reloads", walk["path"], walk["run"], self.verdict)

    def restart(self, feature: str) -> list[dict]:
        if feature in ("production", "research"):
            return [self._progression_restart(loader) for loader in LOADERS]
        if feature == "tourism":
            return [self._tourism_restart(loader) for loader in LOADERS]
        if feature != "contracts":
            return [entry("missing", "no restart scenario")]
        rows = []
        for loader in LOADERS:
            runs = sorted((self.root / "common/build/verification/restarts").glob(f"{loader}-*"),
                          key=lambda path: path.stat().st_mtime)
            if not runs:
                rows.append(entry("missing", loader=loader))
                continue
            latest = runs[-1]
            logs = [latest / f"{phase}.log" for phase in ("seed", "resume", "audit")]
            text = {path.stem: path.read_text(encoding="utf-8", errors="replace") if path.is_file() else "" for path in logs}
            if any("RESTART_FAIL" in body for body in text.values()):
                rows.append(self._judge(False, "a phase failed", latest, latest.name, loader=loader))
            elif not all(f"RESTART_PASS phase={phase} " in body for phase, body in text.items()):
                rows.append(entry("unknown", "did not reach the last phase", latest.relative_to(self.root), latest.name,
                                  loader=loader))
            else:
                rows.append(self._judge(True, "three processes, scripted courier", logs[-1], latest.name,
                                        read(latest / "provenance.json"), loader))
        return rows

    def _progression_restart(self, loader: str) -> dict:
        runs = sorted((self.root / "common/build/verification/progression-restarts").glob(f"{loader}-*"),
                      key=lambda path: path.stat().st_mtime)
        if not runs:
            return entry("missing", loader=loader)
        latest = runs[-1]
        result = progression_restart_evidence.judge(latest, loader)
        if result["status"] == "unknown":
            return entry("unknown", result["note"], latest.relative_to(self.root), latest.name, loader=loader)
        if result["status"] == "fail":
            return self._judge(False, result["note"], latest, latest.name, loader=loader)
        first = read(latest / "provenance.json")
        last = read(latest / "result.json")
        if (not first or not last or last.get("status") != "pass" or not first.get("revision")
                or first.get("revision") != last.get("revision") or first.get("modified") is not False):
            return entry("unknown", "missing or inconsistent provenance across boots", latest.relative_to(self.root),
                         latest.name, loader=loader)
        return self._judge(True, result["note"], latest / "audit.log", latest.name, last, loader)

    def _tourism_restart(self, loader: str) -> dict:
        """The newest pair of worlds, judged again from its logs rather than from a saved verdict."""
        runs = sorted((self.root / "common/build/verification/tourism-restarts").glob(f"{loader}-*"),
                      key=lambda path: path.stat().st_mtime)
        if not runs:
            return entry("missing", loader=loader)
        latest = runs[-1]
        result = tourism_restart_evidence.judge(latest, loader)
        if result["status"] == "unknown":
            return entry("unknown", result["note"], latest.relative_to(self.root), latest.name, loader=loader)
        if result["status"] == "fail":
            return self._judge(False, result["note"], latest, latest.name, loader=loader)
        ran_on = tourism_restart_evidence.provenance(latest)
        if ran_on is None:
            return entry("unknown", "the two worlds do not record the same code", latest.relative_to(self.root),
                         latest.name, loader=loader)
        return self._judge(True, result["note"], latest / "shutdown/audit.log", latest.name, ran_on, loader)

    def multiplayer(self, feature: str) -> list[dict]:
        if feature != "contracts":
            return [entry("missing", "no two-client scenario")]
        rows = []
        for loader in LOADERS:
            runs = sorted(path for path in (self.root / "showcase-output").glob(f"*_mp-smoke_{loader}")
                          if not path.is_symlink())
            if not runs:
                rows.append(entry("missing", loader=loader))
                continue
            latest = runs[-1]
            path = latest / "courier.json"
            doc = read(path)
            overall = read(latest / "result.json") or {}
            if doc is None:
                rows.append(entry("unknown", "latest run has no courier race", latest.relative_to(self.root), latest.name,
                                  loader=loader))
            elif (doc.get("evidence"), doc.get("feature"), doc.get("loader"), doc.get("run")) != \
                    ("multiplayer", feature, loader, latest.name) or not doc.get("rounds"):
                rows.append(entry("unknown", "not a two-client courier race", path.relative_to(self.root), latest.name,
                                  loader=loader))
            elif doc.get("status") == "fail":
                rows.append(self._judge(False, str((doc.get("failures") or ["failed"])[0]), path, latest.name, doc, loader))
            elif doc.get("status") != "pass" or overall.get("status") != "PASS":
                rows.append(entry("unknown", "the rest of the smoke did not pass", path.relative_to(self.root), latest.name,
                                  doc.get("revision"), loader))
            else:
                note = f"{len(doc['rounds'])} rounds"
                if doc.get("knownGaps"):
                    note += f", {len(doc['knownGaps'])} known gap"
                rows.append(self._judge(True, note, path, latest.name, doc, loader))
        return rows

    def balance(self) -> dict:
        """Advice about numbers. Nothing here feeds a check."""
        for path in (self.verdict_path, self.root / "common/build/verification/deep.json"):
            lab = (read(path) or {}).get("lab")
            if isinstance(lab, dict):
                rejected = bool(lab.get("violations")) or not lab.get("suggestion")
                return dict(status="candidate rejected" if rejected else "candidate to review",
                            candidate=lab.get("finalist"), violations=len(lab.get("violations") or []),
                            path=str(path.relative_to(self.root)))
        return dict(status="not run", candidate=None, violations=0, path=None)


def report(root: Path, checkout: Checkout | None = None) -> dict:
    checkout = checkout or Checkout(root)
    reader = Reader(root, checkout)
    read_kind = dict(zip(KINDS, (reader.unit, reader.stateful, reader.reload, reader.restart, reader.multiplayer)))
    features = {}
    for feature in FEATURES:
        features[feature] = {}
        for kind in KINDS:
            rows = read_kind[kind](feature)
            # A kind is only as good as its worst loader.
            features[feature][kind] = dict(status=min((row["status"] for row in rows), key=ORDER.index), evidence=rows)
    return dict(version=1, revision=checkout.revision or "unknown",
                modified=None if checkout.edits is None else bool(checkout.edits),
                features=features, balance=reader.balance())


def text(body: dict) -> str:
    tree = {True: "modified", False: "clean", None: "unknown tree"}[body["modified"]]
    lines = [f"EVIDENCE  {body['revision'][:12]}  {tree}",
             "  ".join([" " * 10] + [f"{kind:<14}" for kind in KINDS]).rstrip()]
    for feature, kinds in body["features"].items():
        lines.append("  ".join([f"{feature:<10}"] + [f"{kinds[kind]['status']:<14}" for kind in KINDS]).rstrip())
    lines.append("")
    for feature, kinds in body["features"].items():
        for kind, cell in kinds.items():
            for row in cell["evidence"]:
                if row["status"] == "missing" and not row["loader"]:
                    continue
                parts = [feature, kind, row["loader"], row["status"], row["note"]]
                if row["path"]:
                    parts += [f"run {row['run'][:40]}", f"rev {row['revision'][:12]}", row["path"]]
                lines.append("  ".join(str(part) for part in parts if part))
    balance = body["balance"]
    lines.append(f"BALANCE  {balance['status']}" + (f"  {balance['candidate']}" if balance["candidate"] else "")
                 + (f"  {balance['path']}" if balance["path"] else "") + "  (advice, not a check)")
    return "\n".join(lines)


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--json", action="store_true", help="print JSON instead of text")
    parser.add_argument("--root", type=Path, default=ROOT, help="checkout to read (default: this one)")
    args = parser.parse_args()
    root = args.root.resolve()
    body = report(root)
    output = root / "common/build/verification/evidence.json"
    output.parent.mkdir(parents=True, exist_ok=True)
    output.write_text(json.dumps(body, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(body, indent=2) if args.json else text(body))
    return int(any(cell["status"] == "fail" for kinds in body["features"].values() for cell in kinds.values()))


if __name__ == "__main__":
    sys.exit(main())
