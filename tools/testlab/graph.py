"""Structural reachability over opaque facts. A rule requires all its inputs.
Multiple rules providing a fact are alternatives. Quantities are descriptive only.
"""
from collections import defaultdict, deque
from dataclasses import dataclass
import json
from pathlib import Path


def _names(values, label):
    if not isinstance(values, list) or any(not isinstance(v, str) or not v.strip() for v in values):
        raise ValueError(f"{label} must be a list of names")
    return tuple(sorted(set(values)))


def _indexed(rows, label):
    if not isinstance(rows, list):
        raise ValueError(f"{label} must be a list")
    index = {}
    for row in rows:
        key = row.get("id") if isinstance(row, dict) else None
        if not isinstance(key, str) or not key.strip() or key in index:
            raise ValueError(f"invalid or duplicate {label} ID {key!r}")
        index[key] = row
    return dict(sorted(index.items()))


@dataclass(frozen=True)
class Rule:
    id: str
    requires: tuple
    provides: tuple
    conditions: tuple
    external: bool

    @classmethod
    def parse(cls, row):
        name = row["id"]
        outputs = _names(row.get("provides"), name)
        if not outputs or not isinstance(row.get("external"), bool):
            raise ValueError(f"{name} needs outputs and a boolean external flag")
        return cls(name, _names(row.get("requires"), name), outputs,
                   _names(row.get("conditions", []), name), row["external"])


class Catalog:
    def __init__(self, data):
        if not isinstance(data, dict) or type(data.get("version")) is not int or data["version"] != 1:
            raise ValueError("expected a version 1 dependency snapshot")
        self.metadata = data.get("facts", {})
        if not isinstance(self.metadata, dict):
            raise ValueError("facts must be a map")
        self.notes = _names(data.get("notes", []), "notes")
        self.starts = _indexed(data.get("starts"), "start")
        if not self.starts:
            raise ValueError("no starting states")
        self.rules = {k: Rule.parse(row) for k, row in _indexed(data.get("rules"), "rule").items()}
        self.given = {k: _names(v.get("given"), k) for k, v in self.starts.items()}
        self.providers = defaultdict(list)
        self.consumers = defaultdict(list)
        facts = set(_names(list(self.metadata), "facts"))
        for values in self.given.values():
            facts.update(values)
        for rule in self.rules.values():
            for fact in rule.provides:
                self.providers[fact].append(rule)
                facts.add(fact)
            for fact in rule.requires:
                self.consumers[fact].append(rule)
                facts.add(fact)
        self.facts = tuple(sorted(facts))

    @classmethod
    def load(cls, path):
        return cls(json.loads(Path(path).read_text(encoding="utf-8")))


def cycles(edges):
    """Iterative strongly connected components, restricted to unsatisfied alternatives."""
    reverse = defaultdict(set)
    for node, deps in edges.items():
        for dep in deps:
            reverse[dep].add(node)
    seen = set()
    order = []
    for root in edges:
        stack = [(root, False)]
        while stack:
            node, done = stack.pop()
            if done:
                order.append(node)
            elif node not in seen:
                seen.add(node)
                stack.append((node, True))
                stack.extend((dep, False) for dep in edges[node] if dep not in seen)
    seen.clear()
    result = []
    for root in reversed(order):
        if root in seen:
            continue
        component = set()
        todo = [root]
        while todo:
            node = todo.pop()
            if node not in seen:
                seen.add(node)
                component.add(node)
                todo.extend(reverse[node])
        if len(component) > 1 or root in edges[root]:
            result.append(tuple(sorted(component)))
    return sorted(result)


class Analysis:
    """Accept initial facts, then saturate local, conditional and external rules in order.

    A proof only references facts settled earlier. A cycle cannot justify itself.
    An external rule is never preferred to a longer local route.
    """
    def __init__(self, catalog, start, *, disable=(), remove=(), assume=(), external=True):
        self.catalog = catalog
        self.start = start
        if start not in catalog.given:
            raise ValueError(f"unknown starting state {start}")
        self.disabled = set(disable)
        invalid = (self.disabled - catalog.rules.keys()) | ((set(remove) | set(assume)) - set(catalog.facts))
        if invalid:
            raise ValueError(f"unknown rule or fact {sorted(invalid)}")
        self.status = {k: "initial" for k in sorted(set(catalog.given[start]) - set(remove))}
        self.status.update({k: "assumed" for k in sorted(assume)})
        self.via = {}
        remaining = {r: len(set(r.requires) - self.status.keys()) for r in catalog.rules.values()
                     if r.id not in self.disabled and (external or not r.external)}
        self.external = external
        self._expand(remaining, "local", False, False)
        self._expand(remaining, "conditional", True, False)
        self.local_cycles = cycles(self._blocked_edges(False))
        if external:
            self._expand(remaining, "external", True, True)
        blocked = self._blocked_edges(external)
        self.cycles = cycles(blocked) if external else self.local_cycles
        circular = {name for group in self.cycles for name in group}
        for fact, deps in blocked.items():
            self.status[fact] = "cycle" if fact in circular else "blocked" if deps else "no source"

    def _expand(self, remaining, label, gates, external):
        def allowed(rule):
            return (gates or not rule.conditions) and (external or not rule.external)

        ready = deque(r for r, count in remaining.items() if count == 0 and allowed(r))
        while ready:
            rule = ready.popleft()
            for fact in rule.provides:
                if fact in self.status:
                    continue
                self.status[fact] = label
                self.via[fact] = rule
                for dependent in self.catalog.consumers[fact]:
                    if dependent in remaining:
                        remaining[dependent] -= 1
                        if remaining[dependent] == 0 and allowed(dependent):
                            ready.append(dependent)

    def providers(self, fact, external=None):
        include = self.external if external is None else external
        return [r for r in self.catalog.providers.get(fact, ())
                if r.id not in self.disabled and (include or not r.external)]

    def _blocked_edges(self, external):
        return {f: {req for r in self.providers(f, external) for req in r.requires if req not in self.status}
                for f in self.catalog.facts if f not in self.status}

    def explain(self, fact, limit=24):
        if fact not in self.status:
            raise ValueError(f"unknown fact {fact}")
        lines = []
        pending = deque([fact])
        seen = set()
        while pending and len(lines) < limit:
            item = pending.popleft()
            if item in seen:
                continue
            seen.add(item)
            chosen = self.via.get(item)
            label = self.status[item]
            if chosen:
                extra = f" if {', '.join(chosen.conditions)}" if chosen.conditions else ""
                source = f" needs {', '.join(chosen.requires)}" if chosen.requires else ""
                lines.append(f"{item} [{label}] via {chosen.id}{source}{extra}")
                pending.extend(chosen.requires)
            elif label in {"cycle", "blocked"}:
                for rule in self.providers(item):
                    missing = [k for k in rule.requires if self.status[k] in BLOCKED]
                    lines.append(f"{item} [{label}] {rule.id} missing {', '.join(missing)}")
                    pending.extend(missing)
                    if len(lines) >= limit:
                        break
            else:
                lines.append(f"{item} [{label}]")
        return lines


BLOCKED = {"cycle", "blocked", "no source"}


def compare(before, after):
    """Preserve direct edits as well as consequences, including when an alternate producer takes over."""
    def delta(a, b):
        return dict(added=sorted(b.keys() - a.keys()), removed=sorted(a.keys() - b.keys()),
                    changed=sorted(k for k in a.keys() & b.keys() if a[k] != b[k]))
    return dict(starts=delta(before.starts, after.starts), rules=delta(before.rules, after.rules),
                facts=delta({k: before.metadata.get(k) for k in before.facts},
                            {k: after.metadata.get(k) for k in after.facts}))


def transitions(before, after):
    result = []
    for name in sorted(before.status.keys() | after.status.keys()):
        old, new = before.status.get(name, "absent"), after.status.get(name, "absent")
        left, right = before.via.get(name), after.via.get(name)
        left, right = left.id if left else "", right.id if right else ""
        if old != new or left != right:
            result.append(dict(start=before.start, fact=name, before=old, after=new, oldRule=left, newRule=right))
    return result


def sensitivity(catalog, starts):
    """Remove one rule at a time. Include only losses of access, distinct from pure rerouting."""
    counts = defaultdict(lambda: defaultdict(int))
    for start in starts:
        baseline = Analysis(catalog, start)
        # A rule absent from every witness cannot invalidate any witness.
        for rule in sorted(set(baseline.via.values()), key=lambda r: r.id):
            trial = Analysis(catalog, start, disable=[rule.id])
            for change in transitions(baseline, trial):
                old, new = change["before"], change["after"]
                if new in BLOCKED and old not in BLOCKED:
                    counts[rule.id]["lost"] += 1
                elif new == "external" and old != "external":
                    counts[rule.id]["requiresExternal"] += 1
                elif new == "conditional" and old == "local":
                    counts[rule.id]["requiresCondition"] += 1
    return sorted((dict(rule=name, lost=c["lost"], requiresExternal=c["requiresExternal"],
                        requiresCondition=c["requiresCondition"]) for name, c in counts.items()),
                  key=lambda row: (-row["lost"], -row["requiresExternal"], -row["requiresCondition"], row["rule"]))
