#!/usr/bin/env python3
"""Run the JVM checks locally. Keep full logs and a small machine-readable verdict."""
import argparse
import csv
import json
import re
from pathlib import Path
import subprocess
import sys
import time
import uuid
import xml.etree.ElementTree as ET

from verification_runs import (WALKS, RunBusy, collect_walks, exclusive_run, publish, trace_scenario,
                               xml_fingerprint)
from economy_checks import config_coverage, matrix_coverage
from economy_interactions import interactions
from economy_graph import observed_report, write_report
from economy_selection import changed_files, checkout_state, run_provenance, selection

ROOT = Path(__file__).resolve().parents[1]
BUILD = ROOT / "common" / "build"
OUT = BUILD / "verification"
QUICK = ("*.config.*", "*.debug.production.*", "*.economy.*", "*.contract.*", "*.production.*",
         "*.town.components.*", "*.town.data.*")
LAB = BUILD / "economy-lab"
DIAGNOSE = ("*.GeneratedConfigTest", "*.BundledBalanceTest", "*.AdaptiveCoverageTest", "*.EconomyLabTest",
            "*.CatalogTest", "*.ConfigInteractionTest", "*.ConfigMatrixTest", "*.PairwiseTest",
            "*.InteractionProbeTest", "*.SettingInteractionTest")


def lab_result(directory):
    """Only report a completed experiment. The training workload adapts to newly saved settings."""
    with (directory / "ranking.csv").open(encoding="utf-8") as stream:
        variants = [row for row in csv.DictReader(stream)
                    if row["phase"] == "train" and row["candidate"] != "0"]
    finalist = None
    violations = []
    runs = 0
    with (directory / "trials.csv").open(encoding="utf-8") as stream:
        for row in csv.DictReader(stream):
            runs += 1
            if row["phase"] == "holdout" and row["candidate"] != "0":
                finalist = row["settings"]
                if row["violations"]:
                    violations.append({key: row[key] for key in ("seed", "world", "violations")})
    suggestion = directory / "suggested.toml"
    return dict(runs=runs, alternatives=len(variants), finalist=finalist, violations=violations,
                suggestion=str(suggestion.relative_to(ROOT)) if suggestion.is_file() else None,
                unchanged=sum(row["casesAffected"] == "0" for row in variants),
                summary=str((directory / "summary.txt").relative_to(ROOT)))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument("--quick", action="store_true", help="focus on config and economy packages")
    mode.add_argument("--verify", action="store_true", help="common checks and content evidence without tuning or provisional balance policy")
    mode.add_argument("--stateful", action="store_true", help="exercise a stateful scenario with seeded sequences")
    parser.add_argument("--explore", action="store_true", help="compare fresh walks with guided restarts")
    parser.add_argument("--scenario", choices=[*WALKS, "all"], help="walk to generate (default contracts)")
    parser.add_argument("--seed", type=int, help="one signed 64-bit seed for --stateful")
    parser.add_argument("--steps", type=int, help="actions per seed for --stateful")
    parser.add_argument("--replay", type=Path, help="replay a saved action trace with --stateful")
    mode.add_argument("--diagnose", action="store_true", help="discover settings and test conditional effects")
    mode.add_argument("--catalog", action="store_true", help="export and analyse the loaded economy rules only")
    mode.add_argument("--mutations", action="store_true", help="verify targeted checks against isolated faults")
    mode.add_argument("--changed", metavar="REV", nargs="?", const="HEAD",
                      help="select common tests from tracked and new files compared to REV (default HEAD)")
    mode.add_argument("--probe", metavar="KEY", help="measure one numeric setting without ranking for adoption")
    mode.add_argument("--deep", action="store_true", help="run the full suite and probe numeric economy settings")
    mode.add_argument("--tests", action="append", help="pass a Gradle test filter, repeat as needed")
    parser.add_argument("--offline", action="store_true", help="require cached dependencies")
    args = parser.parse_args()
    if (args.seed is not None or args.steps is not None or args.replay) and not args.stateful:
        parser.error("--seed, --steps and --replay require --stateful")
    if args.replay and (args.seed is not None or args.steps is not None):
        parser.error("a replay already specifies all actions")
    if args.seed is not None and not -(2**63) <= args.seed < 2**63:
        parser.error("use a signed 64-bit seed")
    if args.steps is not None and not 1 <= args.steps <= 10000:
        parser.error("use 1 to 10000 actions per seed")
    if args.replay and not args.replay.is_file():
        parser.error(f"missing replay file {args.replay}")
    if args.scenario and not args.stateful:
        parser.error("--scenario requires --stateful")
    if args.explore:
        if not args.stateful or args.replay:
            parser.error("--explore requires generated stateful walks")
        args.scenario = args.scenario or "all"
    if args.replay:
        try:
            scenario = trace_scenario(args.replay)
        except (OSError, ValueError) as exc:
            parser.error(f"cannot replay {args.replay}: {exc}")
        if args.scenario and args.scenario != scenario:
            parser.error("scenario differs from trace")
        args.scenario = scenario
    if args.probe is not None and not re.fullmatch(r"[a-zA-Z0-9_]+\.[a-zA-Z0-9_.-]+", args.probe):
        parser.error("--probe needs one section.key")
    OUT.mkdir(parents=True, exist_ok=True)
    try:
        with exclusive_run(OUT):
            return run(args, parser)
    except RunBusy as exc:
        print(f"BUSY  {exc}. Wait for it or use another worktree.", file=sys.stderr)
        return 3


def run(args, parser):
    run_id = uuid.uuid4().hex
    verdict = OUT / "result.json"
    initial = checkout_state(ROOT)

    def write_verdict(body):
        if body["status"] == "incomplete":
            body.update(revision=initial[0], modified=initial[1])
        else:
            body.update(run_provenance(ROOT, initial))
        body["runId"] = run_id
        publish(verdict, body)
        if args.deep:
            publish(OUT / "deep.json", body)

    write_verdict(dict(status="incomplete"))
    prototype = bool(args.diagnose or args.probe or args.catalog)
    experiment = "probe-key" if args.probe else "verification"
    lab_dir = LAB / experiment
    filters = DIAGNOSE if prototype else QUICK if args.quick else args.tests or []
    if args.catalog:
        filters = ["*.CatalogTest"]
    scenarios = list(WALKS)
    if args.stateful:
        if args.scenario != "all":
            scenarios = [args.scenario or "contracts"]
        filters = [f"*.{WALKS[name]}.campaign" for name in scenarios] + ["*.StatefulWalkTest"]
    plan = None
    if args.changed is not None:
        try:
            revision, paths = changed_files(ROOT, args.changed)
        except (OSError, subprocess.CalledProcessError) as exc:
            parser.error(f"could not read Git changes for {args.changed}: {exc}")
        plan = selection(ROOT, paths, DIAGNOSE)
        plan["base"] = revision
        filters = plan["filters"]
        if filters:
            filters.extend([f"*.{cls}" for cls in WALKS.values()] + ["*.StatefulWalkTest"])
        print(f"CHANGES  {len(paths)} files  {plan['scope']}  {len(filters)} filters", flush=True)
        for note in plan["notes"] + plan["reasons"][:2]:
            print(note, flush=True)
    command = ["bash", "./gradlew", ":common:test", "--console=plain"]
    if args.offline:
        command.append("--offline")
    if args.quick:
        command.append("-PquickEconomy")
    walk = None
    if args.stateful or args.deep or args.verify or plan is not None or args.quick:
        walk = OUT / "contracts" / run_id
        command.extend(["-PcontractWalk", "-Dwalk.id=" + walk.name])
        for key, value in (("seed", args.seed), ("steps", args.steps), ("explore", "true" if args.explore else None),
                           ("replay", args.replay.resolve() if args.replay else None)):
            if value is not None:
                command.append(f"-Dwalk.{key}={value}")
    if prototype or args.deep or args.verify:
        tag = "prototype" if prototype else "verify" if args.verify else "full"
        command.append("-PdiagnoseEconomy=" + tag)
        directory = OUT / ("config" if args.deep else tag)
        directory.mkdir(parents=True, exist_ok=True)
        files = ["catalog.json", "fixture-before.json", "fixture-after.json", "paths.csv", "observed.csv",
                 "transactions.json"]
        if not args.catalog:
            files.extend(["settings.csv", "scenarios.csv", "coverage.csv", "matrix.json",
                          "interactions.json", "effects.csv"])
        for name in files:
            (directory / name).write_text("", encoding="utf-8")
    for pattern in filters:
        command.extend(["--tests", pattern])
    if args.deep or args.probe:
        command.extend([":common:economyLab", "-Dlab.name=" + experiment, "-Dlab.probe=" + (args.probe or "*"),
                        "-Dlab.hours=1", "-Dlab.worlds=26c-chain,120-direct"])
        if args.probe:
            command.append("-Dlab.measureOnly=true")
        else:
            command.extend(["-Dlab.holdout=97,101", "-Dlab.holdoutHours=4",
                            "-Dlab.holdoutWorlds=26-none,26c-chain,120-direct,300-direct"])

    if args.mutations:
        command.extend(["--tests", "*AdaptiveCoverageTest", "-PeconomyMutations", ":common:economyMutationChecks"])
        (OUT / "mutations.json").write_text("[]\n", encoding="utf-8")
    log = OUT / "gradle.log"
    start = time.monotonic()
    python_checks = []
    with log.open("wb") as stream:
        if args.deep or args.verify or prototype or plan is not None:
            for pattern in ("test_economy*.py", "test_rail_calibration.py"):
                checks = [sys.executable, "-m", "unittest", "discover", "-s", "tools", "-p", pattern]
                check_status = subprocess.run(checks, cwd=ROOT, stdout=stream, stderr=subprocess.STDOUT).returncode
                python_checks.append(dict(pattern=pattern, exit=check_status))
                if check_status:
                    error = dict(status="fail", command=checks, python=python_checks, log=str(log.relative_to(ROOT)))
                    write_verdict(error)
                    print(f"FAIL  runner checks  {log.relative_to(ROOT)}")
                    return 1
        status = subprocess.run(command, cwd=ROOT, stdout=stream, stderr=subprocess.STDOUT).returncode
    elapsed = round(time.monotonic() - start, 1)
    # On compile / launcher failure Gradle may have left another invocation's XML.
    output = log.read_text(encoding="utf-8", errors="replace")
    completed = status == 0 or "tests completed," in output
    total = skipped = 0
    failures = []
    if completed:
        tasks = ["test"]
        if (args.deep or args.probe) and "> Task :common:economyLab" in output:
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
                  seconds=elapsed, command=command, python=python_checks, log=str(log.relative_to(ROOT)))
    if completed:
        result["commonXmlDigest"] = xml_fingerprint(BUILD / "test-results/test")
    if plan is not None:
        details = OUT / "selection.json"
        details.write_text(json.dumps(plan, indent=2) + "\n", encoding="utf-8")
        result["selection"] = str(details.relative_to(ROOT))
    if args.mutations:
        evidence = OUT / "mutations.json"
        faults = json.loads(evidence.read_text(encoding="utf-8"))
        missed = {f["id"]: f["status"] for f in faults if f["status"] != "detected"}
        result["mutations"] = dict(total=len(faults), missed=missed, evidence=str(evidence.relative_to(ROOT)))
        if not faults or missed:
            ok = False
            result["status"] = "fail"
    if walk:
        budget = (args.steps or 180) * (1 if args.seed is not None else 4) if args.explore else None
        reports = collect_walks(ROOT, OUT, run_id, scenarios, budget)
        result["walks"] = reports
        if "contracts" in reports:
            result["contracts"] = reports["contracts"]  # compatibility with older readers
        for name, report in reports.items():
            if report["status"] == "pass":
                continue
            ok = False
            result["status"] = "fail"
            print(f"WALK  {name}  {report.get('rule', report['status'])}  {report.get('detail', '')}")
            if "replay" in report:
                print(f"REPLAY  {report['replay']}")
    if ok and (prototype or args.deep or args.verify):
        try:
            ranking = None
            if args.deep or args.probe:
                result["lab"] = lab_result(lab_dir)
                ranking = lab_dir / "ranking.csv"
            if not args.catalog:
                coverage = config_coverage(directory, ranking, args.probe)
                coverage["path"] = str((directory / "coverage.csv").relative_to(ROOT))
                result["coverage"] = coverage
                matrix = matrix_coverage(directory)
                matrix["path"] = str((directory / "matrix.json").relative_to(ROOT))
                result["matrix"] = matrix
                summary, index = interactions(directory)
                summary["path"] = str((directory / "effects.csv").relative_to(ROOT))
                result["interactions"] = summary
            graph = write_report(directory)
            graph["path"] = str((directory / "paths.csv").relative_to(ROOT))
            graph["snapshot"] = str((directory / "catalog.json").relative_to(ROOT))
            result["graph"] = graph
            if ranking:
                observed = observed_report(directory, lab_dir, graph["transactions"])
                observed["path"] = str((directory / "observed.csv").relative_to(ROOT))
                observed["base"] = str(lab_dir.relative_to(ROOT))
                result["observations"] = observed
        except (OSError, KeyError, ValueError, csv.Error) as exc:
            ok = False
            result.update(status="fail", evidenceError=str(exc))
            print(f"EVIDENCE ERROR  {exc}")
    write_verdict(result)
    if ok and "interactions" in result:
        publish(OUT / "settings-index.json", dict(settings=index, summary=summary, runId=run_id,
                                                  revision=result["revision"], modified=result["modified"]))
    print(f"{result['status'].upper()}  {total} tests  {len(failures)} failures  {skipped} skipped  "
          f"{elapsed}s  {verdict.relative_to(ROOT)}")
    if "walks" in result:
        counts = "  ".join(f"{name}={r.get('actions', r['status'])}" for name, r in result["walks"].items())
        print(f"WALKS  {counts}  run={run_id}")
        for name, row in result["walks"].items():
            if ex := row.get("exploration"):
                print(f"EXPLORE  {name}  fresh={ex['control']}  guided={ex['guided']}  union={ex['union']}  "
                      f"retained={ex['cases']} cases/{ex['replayActions']} actions")
        if args.explore:
            print(f"CORPUS  common/build/verification/<scenario>/{run_id}/corpus/index.json")
    if "mutations" in result:
        m = result["mutations"]
        print(f"MUTATIONS  {m['total'] - len(m['missed'])}/{m['total']} detected  {m['evidence']}")
        for name, outcome in m["missed"].items():
            print(f"FAULT  {name}  {outcome}")
    if "graph" in result:
        g = result["graph"]
        print(f"CONTENT  {g['starts']} starts  {g['rules']} rules  {len(g['gaps'])} blocked facts  "
              f"{len(g['cycles'])} cycles  {len(g['notes'])} notes  {g['path']}")
        print(f"TRANSACTIONS  {sum(g['transactions'].values())} cases on {len(g['transactions'])} recipes  "
              f"{len(g['unsupported'])} outside fixture scope")
    if "observations" in result:
        o = result["observations"]
        print(f"OBSERVED  {o['observed']}/{o['targets']} completion IDs  "
              f"{len(o['representatives'])}/{o['controls']} controls cover those IDs  "
              f"{len(o['unmapped']) + len(o['outsideModel'])} discrepancies  {o['path']}")
        if o["neither"]:
            print(f"NO CONTROL OR TRANSACTION  {len(o['neither'])} IDs  {', '.join(o['neither'][:4])}")
    if "matrix" in result:
        m = result["matrix"]
        print(f"MATRIX  {m['alternateKeys']}/{m['keys']} keys with alternatives  {m['probes']} probes  "
              f"{m['rows']} rows  {m['pairs']} input pairs  {m['path']}")
        if m["noAlternative"]:
            print("NO ALTERNATIVE  " + ", ".join(m["noAlternative"][:5]))
    if "interactions" in result:
        i = result["interactions"]
        print(f"CONTEXT  {i['trials']} repeated pairs  {i['interactions']} interactions  {i['shifts']} shifts  "
              f"{i['pinned']} fixed  {len(i['skipped'])} excluded  "
              f"{len(i['effectsWithoutScenario'])} altered keys without focused scenarios")
    if "coverage" in result:
        c = result["coverage"]
        print(f"CONFIG  {c['keys']} keys  {c['eligible']} eligible  "
              f"{c['scenarios']} scenarios on {c['focusedKeys']} keys  "
              f"{len(c['withoutScenario'])} without a scenario  {c['path']}")
        if args.deep:
            print(f"EFFECT  {c['status']['world effect']} in sweep  {len(c['conditional'])} only in focused "
                  f"checks  {len(c['componentOnly'])} component only  {len(c['unresolved'])} unresolved")
        if args.probe:
            p = c["probe"]
            print(f"PROBE  {args.probe}  default={p['defaultValue']}  tried={p['accepted']}  {p['status']}")
            for row in c["observations"][:3]:
                print(f"  {row['scenario']}  {row['metric']}  {row['valueA']}={row['resultA']}  "
                      f"{row['valueB']}={row['resultB']}")
    if "lab" in result:
        lab = result["lab"]
        print(f"LAB  {lab['runs']} runs  {lab['alternatives']} alternatives  "
              f"{lab['unchanged']} unchanged  {lab['summary']}")
        if args.deep:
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
