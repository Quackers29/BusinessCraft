"""Small evidence joins for verify-economy. A loader probe and a gameplay effect are different claims."""
from collections import Counter, defaultdict
import csv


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
                  conditional=conditional, componentOnly=component_only, unresolved=unresolved)
    if probe is not None:
        result["probe"] = next(s for s in settings if s["key"] == probe)
        result["observations"] = focused.get(probe, [])
    return result
