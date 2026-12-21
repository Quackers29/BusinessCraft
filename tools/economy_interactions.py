"""Check the measured corners of each experiment and index small, local setting explanations."""
from collections import Counter, defaultdict
import csv
import json
import math
from pathlib import Path

from economy_checks import read_rows


def _pair(data, where):
    if (not isinstance(data, dict)
            or any(type(data.get(side)) not in (float, int) or not math.isfinite(data[side]) for side in "ab")):
        raise ValueError(f"invalid observations for {where}")
    return data["a"], data["b"]


def _same(a, b):
    return math.isclose(a, b, rel_tol=1e-9, abs_tol=1e-6)


def _classify(original, changed):
    a, b = original
    c, d = changed
    if _same(a, c) and _same(b, d):
        return "unchanged"
    if _same(b - a, d - c):
        return "shift"
    return "interaction"


def interactions(directory):
    """Count only trials actually present. A blocked combination is neither changed nor unchanged."""
    settings = {s["key"]: s for s in read_rows(directory / "settings.csv")}
    scenarios = read_rows(directory / "scenarios.csv")
    expected = {(s["key"], s["scenario"]): s for s in scenarios}
    if len(expected) != len(scenarios):
        raise ValueError("duplicate scenario name for setting")
    contexts = {k for k, s in settings.items() if s["simulated"] == "yes"}
    data = json.loads((directory / "interactions.json").read_text(encoding="utf-8"))
    if (not contexts or not isinstance(data, dict) or type(data.get("version")) is not int
            or data["version"] != 1 or data.get("contexts") != sorted(contexts)
            or not isinstance(data.get("results"), list)):
        raise ValueError("inconsistent setting contexts or version")
    counts = Counter()
    measured = Counter()
    effects = defaultdict(list)
    skipped = []
    pinned = 0
    for result in data["results"]:
        if not isinstance(result, dict) or not all(isinstance(result.get(k), str) for k in ("key", "scenario")):
            raise ValueError("invalid scenario identifier")
        key, name = result["key"], result["scenario"]
        scenario = expected.pop((key, name), None)
        obs = result.get("observations")
        if (scenario is None or not isinstance(obs, dict) or not isinstance(obs.get("trials"), list)
                or not isinstance(obs.get("skipped"), dict)):
            raise ValueError(f"unexpected or incomplete scenario {key} {name}")
        control = _pair(obs["control"], name)
        if (control != _pair(obs["restored"], name)
                or control != (float(scenario["resultA"]), float(scenario["resultB"]))):
            raise ValueError(f"control differs from focused scenario or replay for {name}")
        fixed = set(filter(None, scenario["pinned"].split("|")))
        if key in fixed or not fixed <= settings.keys():
            raise ValueError(f"invalid fixed settings for {name}")
        pinned += len(contexts & fixed)
        remaining = contexts - fixed - {key}
        for context, reason in obs["skipped"].items():
            if context not in remaining or not isinstance(reason, str) or not reason.strip():
                raise ValueError(f"invalid exclusion for {name}")
            skipped.append(dict(key=key, scenario=name, context=context, reason=reason))
            remaining.remove(context)
        for trial in obs["trials"]:
            if not isinstance(trial, dict) or not isinstance(trial.get("context"), str):
                raise ValueError(f"invalid trial for {name}")
            context = trial["context"]
            if context not in remaining:
                raise ValueError(f"duplicate or unexpected context {context} for {name}")
            remaining.remove(context)
            if (trial.get("original") is None or trial.get("alternate") is None
                    or trial["original"] == trial["alternate"]):
                raise ValueError(f"missing change in {context} for {name}")
            pair = _pair(trial["observed"], name)
            if pair != _pair(trial["repeated"], name):
                raise ValueError(f"response did not repeat for {name} under {context}")
            kind = _classify(control, pair)
            counts[kind] += 1
            measured[context] += 1
            if kind != "unchanged":
                effects[context].append(dict(context=context, original=trial["original"], alternate=trial["alternate"],
                                             key=key, scenario=name, metric=scenario["metric"], kind=kind,
                                             controlA=control[0], controlB=control[1], changedA=pair[0], changedB=pair[1],
                                             connection=scenario["connection"]))
        if remaining:
            raise ValueError(f"missing {min(remaining)} in {name}")
    if expected:
        raise ValueError(f"missing scenario {min(expected)}")
    if not measured:
        raise ValueError("no context trials completed")
    with (directory / "effects.csv").open("w", encoding="utf-8", newline="") as stream:
        fields = ("context", "original", "alternate", "key", "scenario", "metric", "kind",
                  "controlA", "controlB", "changedA", "changedB", "connection")
        writer = csv.DictWriter(stream, fieldnames=fields, lineterminator="\n")
        writer.writeheader()
        for context in sorted(effects):
            writer.writerows(effects[context])
    focused = {s["key"] for s in scenarios}
    summary = dict(contexts=len(contexts), measured=len(measured), trials=sum(counts.values()),
                   interactions=counts["interaction"], shifts=counts["shift"], pinned=pinned, skipped=skipped,
                   noTrial=sorted(contexts - measured.keys()), outside=sorted(settings.keys() - contexts),
                   effectsWithoutScenario=sorted(effects.keys() - focused))
    index = {key: dict(trials=measured[key], effects=effects[key]) for key in settings}
    for s in scenarios:
        index[s["key"]].setdefault("scenarios", []).append(s)
    for row in read_rows(directory / "coverage.csv"):
        index[row["key"]]["coverage"] = row
    for axis in json.loads((directory / "matrix.json").read_text(encoding="utf-8"))["axes"]:
        index[axis["key"]]["alternatives"] = axis["valid"][1:]
    return summary, index


def compact(value, size=86):
    text = json.dumps(value, ensure_ascii=False, separators=(",", ":"))
    return text if len(text) <= size else text[:size - 3] + "..."


def explain(snapshot, key):
    settings = snapshot["settings"]
    if not key:
        review = snapshot["summary"]["effectsWithoutScenario"]
        focused = sum("scenarios" in s for s in settings.values())
        return [f"SETTINGS  {len(settings)} keys  {focused} focused  {len(settings) - focused} without a scenario",
                f"EFFECTS WITHOUT FOCUSED SCENARIO  {', '.join(review) or 'none'}",
                "Use ./bc-test explain section.key to inspect a setting."]
    if key not in settings:
        raise ValueError(f"unknown key {key}")
    entry = settings[key]
    row = entry["coverage"]
    lines = [f"{key}  default={row['defaultValue'][:80]}  loader alternatives={compact(entry['alternatives'])}",
             f"{row['status']}  focused={len(entry.get('scenarios', []))}  "
             f"context trials={entry['trials']}  observed changes={len(entry['effects'])}"]
    for case in entry.get("scenarios", [])[:3]:
        lines.append(f"FOCUS  {case['scenario']}  {case['metric']}  {case['valueA']}→{case['resultA']}  "
                     f"{case['valueB']}→{case['resultB']}  {case['connection']}")
    if not entry.get("scenarios"):
        lines.append("GAP  no focused scenario for this key")
    if key in snapshot["summary"]["outside"]:
        lines.append("Outside the simulated sections")
    for item in entry["effects"][:4]:
        lines.append(f"{item['kind'].upper()}  {compact(item['original'])}→{compact(item['alternate'])}  "
                     f"{item['scenario']} ({item['key']})  {item['metric']}  "
                     f"[{item['controlA']:g},{item['controlB']:g}]→[{item['changedA']:g},{item['changedB']:g}]")
    if entry["effects"]:
        lines.append("Observed responses only. Details in " + snapshot["summary"]["path"])
    return lines


def main():
    import argparse
    from economy_selection import checkout_state

    parser = argparse.ArgumentParser(description="Read the last successful settings snapshot. No test run.")
    parser.add_argument("key", nargs="?")
    args = parser.parse_args()
    root = Path(__file__).resolve().parents[1]
    path = root / "common/build/verification/settings-index.json"
    try:
        snapshot = json.loads(path.read_text(encoding="utf-8"))
        lines = explain(snapshot, args.key)
    except FileNotFoundError:
        parser.error("no settings snapshot yet. Run ./bc-test lab --diagnose")
    except (ValueError, KeyError, OSError, TypeError) as exc:
        parser.error(str(exc))
    head, modified = checkout_state(root)
    rev = snapshot.get("revision")
    clean = rev and head == rev and modified is False and snapshot.get("modified") is False
    status = "matching clean revision" if clean else "checkout match unconfirmed"
    print(f"CACHED  {(rev or 'unknown')[:10]}  {status}  run={snapshot['runId']}")
    print("\n".join(lines))


if __name__ == "__main__":
    main()
