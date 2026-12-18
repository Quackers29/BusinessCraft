#!/usr/bin/env python3
"""Inspect, perturb or compare a dependency snapshot. No Gradle invocation or game installation required."""
import argparse
from collections import Counter
import csv
import json
from pathlib import Path
from math import isfinite

from testlab.observations import coverage

from testlab.graph import Analysis, BLOCKED, Catalog, compare, sensitivity, transitions

DEFAULT = Path(__file__).resolve().parents[1] / "common/build/verification/prototype/catalog.json"


def verify_fixture(directory):
    """Cross the adapter boundary. The matching Java test executes the new route in an actual town."""
    old, new = (Catalog.load(directory / f"fixture-{suffix}.json") for suffix in ("before", "after"))
    start = "example@minecraft:plains"
    before, after = Analysis(old, start), Analysis(new, start)
    expected = {"resource:tools": "local", "upgrade:cycle_a": "cycle", "upgrade:cycle_b": "cycle",
                "recipe:local": "local", "resource:wood": "initial", "upgrade:gift": "initial"}
    if before.status.get("resource:tools") != "external" or "recipe:local" in before.status:
        raise ValueError("fixture did not identify outside supply before adding the recipe")
    for name, status in expected.items():
        if after.status.get(name) != status:
            raise ValueError(f"fixture expected {name} {status}, got {after.status.get(name)}")
    if after.via["resource:tools"].id != "run:recipe:local":
        raise ValueError("fixture chose a circular or external source over the new recipe")


def completion_targets(catalog):
    targets = {}
    for fact, details in catalog.metadata.items():
        if isinstance(details, dict) and "completion" in details:
            name = details["completion"]
            if name in targets:
                raise ValueError(f"ambiguous completion {name}")
            targets[name] = fact
    return targets


def write_report(directory):
    catalog = Catalog.load(directory / "catalog.json")
    verify_fixture(directory)
    targets = completion_targets(catalog)
    checks = json.loads((directory / "transactions.json").read_text(encoding="utf-8"))
    if checks.keys() != targets.keys():
        raise ValueError("transaction inventory differs from catalog completion IDs")
    cases = {targets[k]: row["cases"] for k, row in checks.items() if row["cases"]}
    unsupported = {targets[k]: row["unsupported"] for k, row in checks.items() if not row["cases"]}
    counts = Counter()
    gaps, loops = set(), set()
    with (directory / "paths.csv").open("w", encoding="utf-8", newline="") as stream:
        writer = csv.writer(stream, lineterminator="\n")
        writer.writerow(["start", "fact", "status", "via", "directInputs", "directConditions",
                         "alternativeProviders", "localCycle", "remainingCycle"])
        for start in catalog.starts:
            analysis = Analysis(catalog, start)
            local = {item: group for group in analysis.local_cycles for item in group}
            closed = {item: group for group in analysis.cycles for item in group}
            loops.update(analysis.cycles)
            for fact in catalog.facts:
                label = analysis.status[fact]
                counts[label] += 1
                if label in BLOCKED:
                    gaps.add(fact)
                via = analysis.via.get(fact)
                writer.writerow([start, fact, label, via.id if via else "",
                                 " | ".join(via.requires) if via else "", " | ".join(via.conditions) if via else "",
                                 " | ".join(r.id for r in analysis.providers(fact) if r != via),
                                 " | ".join(local.get(fact, ())), " | ".join(closed.get(fact, ()))])
    return dict(starts=len(catalog.starts), facts=len(catalog.facts), rules=len(catalog.rules),
                status=counts, gaps=sorted(gaps), cycles=sorted(loops), notes=list(catalog.notes),
                transactions=cases, unsupported=unsupported)


def observed_report(directory, lab, transactions):
    """BusinessCraft's metrics adapter. Count completions in unmodified controls only."""
    catalog = Catalog.load(directory / "catalog.json")
    targets = completion_targets(catalog)
    cases = {}
    unknown = set()
    with (lab / "trials.csv").open(encoding="utf-8") as stream:
        for trial in csv.DictReader(stream):
            if trial["candidate"] != "0":
                continue
            path = Path(trial["report"]).with_name("production-metrics-compact.csv")
            if path.is_absolute() or ".." in path.parts or str(path) in cases:
                raise ValueError(f"invalid or duplicate control path {path}")
            events = set()
            with (lab / path).open(encoding="utf-8") as metrics:
                rows = csv.DictReader(metrics)
                if rows.fieldnames != ["metric", "value"]:
                    raise ValueError(f"invalid metric columns in {path}")
                for row in rows:
                    if not row["metric"].startswith("completions."):
                        continue
                    count = float(row["value"])
                    if not isfinite(count) or count < 0 or not count.is_integer():
                        raise ValueError(f"invalid completion count in {path}")
                    if count:
                        events.add(row["metric"].split(".", 1)[1])
            unknown.update(events - targets.keys())
            cases[str(path)] = {targets[event] for event in events if event in targets}
    if not cases:
        raise ValueError("no control worlds in the experiment")
    rows, subset = coverage(catalog, targets.values(), cases)
    for row in rows:
        row["transactionCases"] = transactions.get(row["fact"], 0)
    with (directory / "observed.csv").open("w", encoding="utf-8", newline="") as stream:
        writer = csv.DictWriter(stream, fieldnames=["fact", "observedCases", "example", "possibleStarts",
                                                  "local", "conditional", "external", "transactionCases"],
                                lineterminator="\n")
        writer.writeheader()
        writer.writerows(rows)
    unseen = [r["fact"] for r in rows if not r["observedCases"]]
    conflicts = [r["fact"] for r in rows if r["observedCases"] and not r["possibleStarts"]]
    return dict(controls=len(cases), targets=len(rows), observed=len(rows) - len(unseen), unseen=unseen,
                unmapped=sorted(unknown), outsideModel=conflicts, representatives=subset,
                neither=sorted(set(unseen) - transactions.keys()))


def query(args, catalog):
    starts = [args.start] if args.start else list(catalog.starts)
    if args.start and args.start not in catalog.starts:
        raise ValueError(f"unknown start {args.start}. Choose from {', '.join(catalog.starts)}")
    if args.risks:
        return {"risks": sensitivity(catalog, starts)}
    old = Catalog.load(args.against) if args.against else catalog
    output = {}
    if args.against:
        output["edits"] = compare(old, catalog)
    options = dict(disable=args.disable, remove=args.remove, assume=args.assume, external=not args.no_imports)
    changes = bool(args.against or args.disable or args.remove or args.assume or args.no_imports)
    if changes:
        output["changes"] = []
    output["starts"] = {}
    for start in starts:
        result = Analysis(catalog, start, **options)
        if changes and start in old.starts:
            delta = transitions(Analysis(old, start), result)
            output["changes"].extend(row for row in delta if not args.why or row["fact"] == args.why)
        if args.why:
            output["starts"][start] = result.explain(args.why, args.limit)
        elif not changes:
            output["starts"][start] = dict(status=Counter(result.status.values()), cycles=result.cycles)
    if catalog.notes:
        output["notes"] = catalog.notes
    return output


def compact(output):
    if "risks" in output:
        for row in output["risks"]:
            yield (f"{row['rule']}  lost={row['lost']}  newly external={row['requiresExternal']}  "
                   f"new conditions={row['requiresCondition']}")
    for category, kinds in output.get("edits", {}).items():
        for kind, ids in kinds.items():
            for name in ids:
                yield f"{category} {kind}  {name}"
    if "changes" in output:
        yield f"{len(output['changes'])} route changes across shared starts"
    for row in output.get("changes", []):
        yield (f"{row['start']}  {row['fact']}  {row['before']} -> {row['after']}  "
               f"{row['oldRule']} -> {row['newRule']}")
    for start, result in output.get("starts", {}).items():
        if isinstance(result, list):
            yield start
            yield from result
        else:
            yield f"{start}  {dict(result['status'])}  cycles={len(result['cycles'])}"
    for note in output.get("notes", []):
        yield f"Advisory  {note}"


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--input", type=Path, default=DEFAULT)
    parser.add_argument("--start", help="exact start ID, e.g. standard@*")
    parser.add_argument("--why", metavar="FACT", help="show one dependency path or missing requirements")
    parser.add_argument("--against", type=Path, help="compare current snapshot with an older JSON snapshot")
    parser.add_argument("--disable", action="append", default=[], metavar="RULE")
    parser.add_argument("--remove", action="append", default=[], metavar="FACT", help="remove a starting fact")
    parser.add_argument("--assume", action="append", default=[], metavar="FACT", help="supply a starting fact")
    parser.add_argument("--no-imports", action="store_true", help="disable all external sources")
    parser.add_argument("--risks", action="store_true", help="rank single rule removals by lost access")
    parser.add_argument("--limit", type=int, default=20, help="maximum console lines or explanation steps per start")
    parser.add_argument("--json", action="store_true", help="machine-readable result, including all changes")
    args = parser.parse_args()
    if args.limit < 1:
        parser.error("use a positive limit")
    if args.risks and (args.why or args.against or args.disable or args.remove or args.assume or args.no_imports):
        parser.error("--risks evaluates the original snapshot, use --start to narrow it")
    if set(args.remove) & set(args.assume):
        parser.error("a fact cannot be removed and assumed together")
    try:
        output = query(args, Catalog.load(args.input))
    except (OSError, ValueError) as exc:
        parser.error(str(exc))
    if args.json:
        print(json.dumps(output, indent=2, sort_keys=True))
    else:
        lines = list(compact(output))
        print("\n".join(lines[:args.limit]) or "No changes in access")
        if len(lines) > args.limit:
            print(f"... {len(lines) - args.limit} more lines, use --json or raise --limit")


if __name__ == "__main__":
    main()
