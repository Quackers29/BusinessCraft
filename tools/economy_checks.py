"""Small evidence joins for verify-economy. A loader probe and a gameplay effect are different claims."""
from collections import Counter, defaultdict
import csv
from itertools import combinations, product
import json


def read_rows(path):
    with path.open(encoding="utf-8", newline="") as stream:
        rows = list(csv.DictReader(stream))
    if not rows:
        raise ValueError(f"missing evidence in {path}")
    return rows


def config_coverage(directory, ranking=None, probe=None):
    settings = read_rows(directory / "settings.csv")
    scenarios = read_rows(directory / "scenarios.csv")
    keys = {s["key"] for s in settings}
    if probe is not None and probe not in keys:
        raise ValueError(f"unknown setting {probe}")
    if len(keys) != len(settings):
        raise ValueError("duplicate settings in inventory")
    focused = defaultdict(list)
    for row in scenarios:
        if row["key"] not in keys:
            raise ValueError(f"unknown scenario key {row['key']}")
        focused[row["key"]].append(row)

    tested = defaultdict(list)
    if ranking is not None:
        for row in read_rows(ranking):
            if row["phase"] != "train" or row["candidate"] == "0":
                continue
            key = row["individualKey"]
            if key not in keys:
                raise ValueError(f"unknown sweep key {key}")
            tested[key].append(row)
    counts = Counter()
    unresolved = []
    conditional = []
    component_only = []
    for setting in settings:
        key = setting["key"]
        trials = tested[key]
        accepted = setting["accepted"].split("|") if setting["accepted"] else []
        expected = accepted if probe is None or probe == key else []
        if ranking is not None and sorted(t["individualValue"] for t in trials) != sorted(expected):
            raise ValueError(f"sweep did not match inventory for {key}")
        effects = [t["individualValue"] for t in trials if int(t["casesAffected"]) > 0]
        cases = focused.get(key, [])
        changed = [s for s in cases if float(s["resultA"]) != float(s["resultB"])]
        wired = [s for s in changed if s["connection"] == "game reads setting"]
        if effects:
            status = "world effect"
        elif wired:
            status = "focused effect"
            if trials:
                conditional.append(key)
        elif changed:
            status = "component input only"
            if trials:
                component_only.append(key)
        elif trials:
            status = "unresolved"
            unresolved.append(key)
        elif accepted:
            status = "awaiting sweep"
        else:
            status = "outside sweep"
        counts[status] += 1
        setting.update(status=status, candidates="|".join(t["candidate"] for t in trials),
                       worldEffectValues="|".join(effects), scenarios="|".join(s["scenario"] for s in cases),
                       focusedEffects="|".join(s["scenario"] for s in changed))

    with (directory / "coverage.csv").open("w", encoding="utf-8", newline="") as stream:
        writer = csv.DictWriter(stream, fieldnames=settings[0], lineterminator="\n")
        writer.writeheader()
        writer.writerows(settings)
    result = dict(keys=len(keys), eligible=sum(bool(s["accepted"]) for s in settings),
                  scenarios=len(scenarios), focusedKeys=len(focused), status=counts,
                  conditional=conditional, componentOnly=component_only, unresolved=unresolved,
                  withoutScenario=sorted(keys - focused.keys()))
    if probe is not None:
        result["probe"] = next(s for s in settings if s["key"] == probe)
        result["observations"] = focused.get(probe, [])
    return result


def matrix_coverage(directory):
    """Reconstruct every required pair from the completed rows, independently of the generator."""
    inventory = [row["key"] for row in read_rows(directory / "settings.csv")]
    report = json.loads((directory / "matrix.json").read_text(encoding="utf-8"))
    if (not isinstance(report, dict) or type(report.get("version")) is not int
            or report["version"] != 1 or not isinstance(report.get("axes"), list)):
        raise ValueError("invalid config matrix version or axes")
    axes = report["axes"]
    if (len(inventory) != len(set(inventory)) or not all(inventory)
            or any(not isinstance(a, dict) for a in axes)
            or [a.get("key") for a in axes] != sorted(inventory)):
        raise ValueError("matrix axes do not match settings inventory")
    levels, fixed = [], []
    probes = 0
    for axis in axes:
        valid = axis.get("valid")
        if (not isinstance(valid, list) or not 1 <= len(valid) <= 3
                or axis.get("malformed") is None or None in valid):
            raise ValueError(f"invalid input levels for {axis['key']}")
        values = valid + [axis["malformed"]]
        if len({json.dumps(v, sort_keys=True, allow_nan=False) for v in values}) != len(values):
            raise ValueError(f"duplicate matrix level for {axis['key']}")
        counts = [axis.get(k) for k in ("accepted", "normalized", "rejected")]
        if (any(type(n) is not int or n < 0 for n in counts) or not sum(counts)
                or sum(counts[:2]) < len(valid) - 1):
            raise ValueError(f"inconsistent probe counts for {axis['key']}")
        probes += sum(counts) + 1  # plus the explicitly malformed input
        levels.append(set("012"[:len(valid)] + "x"))
        if len(valid) == 1:
            fixed.append(axis["key"])
    rows = report.get("rows")
    if (not isinstance(rows, list) or not rows
            or any(not isinstance(row, str) or len(row) != len(axes) for row in rows)
            or len(set(rows)) != len(rows)):
        raise ValueError("missing, duplicated or malformed config matrix rows")
    columns = list(zip(*rows))
    for axis, wanted, column in zip(axes, levels, columns):
        if set(column) != wanted:
            raise ValueError(f"wrong choices for {axis['key']}")
    pairs = valid_pairs = 0
    for i, j in combinations(range(len(axes)), 2):
        required = set(product(levels[i], levels[j]))
        missing = required.difference(zip(columns[i], columns[j]))
        if missing:
            left, right = min(missing)
            raise ValueError(f"uncovered matrix pair {axes[i]['key']}={left}, {axes[j]['key']}={right}")
        pairs += len(required)
        valid_pairs += (len(levels[i]) - 1) * (len(levels[j]) - 1)
    return dict(keys=len(axes), alternateKeys=len(axes) - len(fixed), noAlternative=fixed,
                probes=probes, rows=len(rows), pairs=pairs, validPairs=valid_pairs)
