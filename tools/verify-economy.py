#!/usr/bin/env python3
"""Run the JVM checks locally. Keep full logs and a small machine-readable verdict."""
import argparse
import csv
import json
from pathlib import Path
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

from economy_checks import config_coverage

ROOT = Path(__file__).resolve().parents[1]
BUILD = ROOT / "common" / "build"
OUT = BUILD / "verification"
QUICK = ("*.config.*", "*.debug.production.*", "*.economy.*", "*.contract.*", "*.production.*",
         "*.town.components.*", "*.town.data.*")
LAB = BUILD / "economy-lab" / "verification"
DIAGNOSE = ("*GeneratedConfigTest", "*BundledBalanceTest", "*AdaptiveCoverageTest", "*EconomyLabTest")


def lab_result():
    """Only report a completed experiment. The training workload adapts to newly saved settings."""
    with (LAB / "ranking.csv").open(encoding="utf-8") as stream:
        variants = [row for row in csv.DictReader(stream)
                    if row["phase"] == "train" and row["candidate"] != "0"]
    finalist = None
    violations = []
    runs = 0
    with (LAB / "trials.csv").open(encoding="utf-8") as stream:
        for row in csv.DictReader(stream):
            runs += 1
            if row["phase"] == "holdout" and row["candidate"] != "0":
                finalist = row["settings"]
                if row["violations"]:
                    violations.append({key: row[key] for key in ("seed", "world", "violations")})
    suggestion = LAB / "suggested.toml"
    return dict(runs=runs, alternatives=len(variants), finalist=finalist, violations=violations,
                suggestion=str(suggestion.relative_to(ROOT)) if suggestion.is_file() else None,
                unchanged=sum(row["casesAffected"] == "0" for row in variants),
                summary=str((LAB / "summary.txt").relative_to(ROOT)))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument("--quick", action="store_true", help="focus on config and economy packages")
    mode.add_argument("--diagnose", action="store_true", help="discover settings and test conditional effects")
    mode.add_argument("--mutations", action="store_true", help="verify targeted checks against isolated faults")
    mode.add_argument("--deep", action="store_true", help="run the full suite and probe numeric economy settings")
    mode.add_argument("--tests", action="append", help="pass a Gradle test filter, repeat as needed")
    parser.add_argument("--offline", action="store_true", help="require cached dependencies")
    args = parser.parse_args()
    filters = DIAGNOSE if args.diagnose else QUICK if args.quick else args.tests or []
    command = ["bash", "./gradlew", ":common:test", "--console=plain"]
    if args.offline:
        command.append("--offline")
    if args.quick:
        command.append("-PquickEconomy")
    if args.diagnose or args.deep:
        command.append("-PdiagnoseEconomy")
        directory = OUT / "config"
        directory.mkdir(parents=True, exist_ok=True)
        for name in ("settings.csv", "scenarios.csv", "coverage.csv"):
            (directory / name).write_text("", encoding="utf-8")
    if args.deep:
        command.extend([":common:economyLab", "-Dlab.name=verification", "-Dlab.probe=*",
                        "-Dlab.hours=1", "-Dlab.worlds=26c-chain,120-direct", "-Dlab.holdout=97,101",
                        "-Dlab.holdoutHours=4", "-Dlab.holdoutWorlds=26-none,26c-chain,120-direct,300-direct"])
    for pattern in filters:
        command.extend(["--tests", pattern])

    OUT.mkdir(parents=True, exist_ok=True)
    if args.mutations:
        command.extend(["--tests", "*AdaptiveCoverageTest", "-PeconomyMutations", ":common:economyMutationChecks"])
        (OUT / "mutations.json").write_text("[]\n", encoding="utf-8")
    log = OUT / "gradle.log"
    verdict = OUT / "result.json"
    verdict.write_text('{"status":"incomplete"}\n', encoding="utf-8")
    start = time.monotonic()
    with log.open("wb") as stream:
        status = subprocess.run(command, cwd=ROOT, stdout=stream, stderr=subprocess.STDOUT).returncode
    elapsed = round(time.monotonic() - start, 1)
    # On compile / launcher failure Gradle may have left another invocation's XML.
    output = log.read_text(encoding="utf-8", errors="replace")
    completed = status == 0 or "tests completed," in output
    total = skipped = 0
    failures = []
    if completed:
        tasks = ["test"]
        if args.deep and "> Task :common:economyLab" in output:
            tasks.append("economyLab")
        for path in sorted(p for task in tasks for p in (BUILD / "test-results" / task).glob("TEST-*.xml")):
            root = ET.parse(path).getroot()
            total += int(root.attrib["tests"])
            skipped += int(root.attrib.get("skipped", "0"))
            for case in root.findall("testcase"):
                for error in case.findall("failure") + case.findall("error"):
                    failures.append(dict(test=case.get("classname"), name=case.get("name"),
                                         reason=error.get("message", "").split("\n")[0][:300],
                                         evidence=str(path.relative_to(ROOT))))
    ok = status == 0 and not failures and total > skipped
    result = dict(status="pass" if ok else "fail", total=total, skipped=skipped, failures=failures,
                  seconds=elapsed, command=command, log=str(log.relative_to(ROOT)))
    if args.mutations:
        evidence = OUT / "mutations.json"
        faults = json.loads(evidence.read_text(encoding="utf-8"))
        missed = {f["id"]: f["status"] for f in faults if f["status"] != "detected"}
        result["mutations"] = dict(total=len(faults), missed=missed, evidence=str(evidence.relative_to(ROOT)))
        if not faults or missed:
            ok = False
            result["status"] = "fail"
    if ok and (args.diagnose or args.deep):
        try:
            if args.deep:
                result["lab"] = lab_result()
            coverage = config_coverage(directory, LAB / "ranking.csv" if args.deep else None)
            coverage["path"] = str((directory / "coverage.csv").relative_to(ROOT))
            result["coverage"] = coverage
        except (OSError, KeyError, ValueError, csv.Error) as exc:
            ok = False
            result.update(status="fail", evidenceError=str(exc))
            print(f"EVIDENCE ERROR  {exc}")
    verdict.write_text(json.dumps(result, indent=2) + "\n", encoding="utf-8")
    print(f"{result['status'].upper()}  {total} tests  {len(failures)} failures  {skipped} skipped  "
          f"{elapsed}s  {verdict.relative_to(ROOT)}")
    if "mutations" in result:
        m = result["mutations"]
        print(f"MUTATIONS  {m['total'] - len(m['missed'])}/{m['total']} detected  {m['evidence']}")
        for name, outcome in m["missed"].items():
            print(f"FAULT  {name}  {outcome}")
    if "coverage" in result:
        c = result["coverage"]
        print(f"CONFIG  {c['keys']} keys  {c['eligible']} eligible  "
              f"{c['scenarios']} scenarios on {c['focusedKeys']} keys  {c['path']}")
        if args.deep:
            print(f"EFFECT  {c['status']['world effect']} in sweep  {len(c['conditional'])} only in focused "
                  f"checks  {len(c['componentOnly'])} component only  {len(c['unresolved'])} unresolved")
    if "lab" in result:
        lab = result["lab"]
        print(f"LAB  {lab['runs']} runs  {lab['alternatives']} alternatives  "
              f"{lab['unchanged']} unchanged  {lab['summary']}")
        decision = f"review {lab['suggestion']}" if lab["suggestion"] else "keep defaults"
        print(f"TUNING  {lab['finalist'] or 'no finalist'}  {decision}")
        for item in lab["violations"][:2]:
            print(f"GUARD  seed={item['seed']}  {item['world']}  {item['violations']}")
    for item in failures[:5]:
        print(f"{item['test']}.{item['name']}  {item['reason']}")
    if not ok:
        if not failures:
            lines = [line for line in output.splitlines() if "error:" in line or line.startswith("> ")]
            print("\n".join((lines or output.splitlines())[-6:]))
        print(f"Log  {log.relative_to(ROOT)}")
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main())
