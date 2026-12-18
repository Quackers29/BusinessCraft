"""Match sets of witnessed facts to possible paths, independently of the source of events."""
from collections import Counter

from .graph import Analysis, BLOCKED


def representatives(cases):
    """Greedy set cover with deterministic ties, then remove redundant cases."""
    missing = set().union(*cases.values())
    chosen = []
    while missing:
        key = min(cases, key=lambda k: (-len(missing & cases[k]), k))
        chosen.append(key)
        missing.difference_update(cases[key])
    counts = Counter(fact for key in chosen for fact in cases[key])
    keep = []
    for key in reversed(chosen):
        if all(counts[f] > 1 for f in cases[key]):
            counts.subtract(cases[key])
        else:
            keep.append(key)
    return keep[::-1]


def coverage(catalog, targets, cases):
    """Global comparison only. A case need not correspond to any single starting state."""
    targets = set(targets)
    unknown = (targets | set().union(*cases.values())) - set(catalog.facts)
    if unknown:
        raise ValueError(f"unknown observation facts {sorted(unknown)}")
    samples = {key: targets & facts for key, facts in cases.items()}
    subset = representatives(samples)
    analyses = [Analysis(catalog, start) for start in catalog.starts]
    rows = []
    for fact in sorted(targets):
        hits = sum(fact in facts for facts in samples.values())
        possible = [a for a in analyses if a.status[fact] not in BLOCKED]
        counts = Counter(a.status[fact] for a in possible)
        example = next((key for key in subset if fact in samples[key]), "")
        rows.append(dict(fact=fact, observedCases=hits, example=example, possibleStarts=len(possible),
                         local=counts["local"] + counts["initial"], conditional=counts["conditional"],
                         external=counts["external"]))
    return rows, subset
