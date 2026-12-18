"""Exercise the portable contract with synthetic systems unrelated to the bundled economy."""
import json
from pathlib import Path
from random import Random
from tempfile import TemporaryDirectory
import unittest

from economy_graph import observed_report
from testlab.observations import coverage, representatives
from testlab.graph import Analysis, BLOCKED, Catalog, compare, sensitivity, transitions


def rule(key, needs, gives, *, external=False, gate=False):
    return dict(id=key, requires=needs, provides=gives, external=external, conditions=["weather"] if gate else [])


def model(*rules, given=(), facts=None):
    return Catalog(dict(version=1, rules=list(rules), starts=[dict(id="base", given=list(given))], facts=facts or {}))


class ReachabilityTests(unittest.TestCase):
    def test_blocked_cycle_does_not_propagate_cycle_label_to_every_consumer(self):
        result = Analysis(model(rule("first", ["b"], ["a"]), rule("second", ["a"], ["b"]),
                                rule("end", ["a", "missing"], ["out"])), "base")
        self.assertEqual([("a", "b")], result.cycles)
        self.assertEqual("blocked", result.status["out"])
        self.assertEqual("no source", result.status["missing"])
        self.assertIn("missing [no source]", result.explain("out"))

    def test_import_breaks_a_cycle_and_propagates_through_a_guard(self):
        c = model(rule("loop", ["seed"], ["seed"]), rule("market", [], ["seed"], external=True),
                  rule("work", ["seed"], ["end"], gate=True))
        report = Analysis(c, "base")
        self.assertEqual([("seed",)], report.local_cycles)
        self.assertEqual([], report.cycles)
        self.assertEqual("external", report.status["end"])
        self.assertEqual("cycle", Analysis(c, "base", external=False).status["seed"])
        self.assertEqual("conditional", Analysis(c, "base", assume=["seed"]).status["end"])

    def test_local_alternative_wins_even_when_it_is_longer(self):
        c = model(rule("buy", [], ["fruit"], external=True), rule("expensive", [], ["fruit"], gate=True),
                  rule("grow", ["seed"], ["tree"]), rule("harvest", ["tree"], ["fruit"]), given=["seed"])
        report = Analysis(c, "base")
        self.assertEqual("harvest", report.via["fruit"].id)
        disabled = Analysis(c, "base", disable=["grow"])
        self.assertEqual("conditional", disabled.status["fruit"])
        self.assertEqual("no source", Analysis(c, "base", remove=["seed"]).status["seed"])
        self.assertEqual(2, len(transitions(report, disabled)))
        self.assertEqual("grow", sensitivity(c, ["base"])[0]["rule"])
        with self.assertRaises(ValueError):
            Analysis(c, "base", disable=["typo"])

    def test_changed_metadata_and_routes_have_separate_diffs(self):
        a = model(rule("one", [], ["x"]), facts={"x": {"rate": 1}})
        b = model(rule("one", [], ["x"]), facts={"x": {"rate": 2}})
        self.assertEqual(["x"], compare(a, b)["facts"]["changed"])
        self.assertEqual([], transitions(Analysis(a, "base"), Analysis(b, "base")))
        self.assertEqual([], sensitivity(model(rule("one", [], ["x"]), rule("two", [], ["x"])), ["base"]))

    def test_unrecognised_formats_and_ambiguous_identifiers_fail_loudly(self):
        with self.assertRaisesRegex(ValueError, "version"):
            Catalog(dict(version=2))
        with self.assertRaisesRegex(ValueError, "duplicate"):
            model(rule("one", [], ["a"]), rule("one", [], ["b"]))
        with self.assertRaises(ValueError):
            model(rule("invalid", "string", ["a"]))
        with self.assertRaises(ValueError):
            model(dict(id="bad", requires=[], provides=["q"], external="false"))

    def test_long_chain_and_cycle_do_not_recurse(self):
        rules = [rule(str(i), [str(i)], [str(i + 1)]) for i in range(1500)]
        graph = model(*rules, rule("loop", ["1500"], ["0"]))
        self.assertEqual(1501, len(Analysis(graph, "base").cycles[0]))
        self.assertEqual("local", Analysis(graph, "base", assume=["0"]).status["1500"])

    def test_generated_networks_match_an_independent_fixed_point_calculation(self):
        rng = Random(231)
        names = [f"n{i}" for i in range(12)]
        for seed in range(100):
            rules = [rule(f"r{i}", rng.sample(names, rng.randrange(4)), rng.sample(names, 2),
                          external=rng.random() < 0.15, gate=rng.random() < 0.2) for i in range(18)]
            given = rng.sample(names, 2)
            graph = model(*rules, given=given)
            report = Analysis(graph, "base")
            reached = set(given)
            for allowed in ({"initial", "local"}, {"initial", "local", "conditional"},
                            {"initial", "local", "conditional", "external"}):
                for _ in names:
                    for r in reversed(rules):
                        if r["external"] and "external" not in allowed:
                            continue
                        if r["conditions"] and "conditional" not in allowed:
                            continue
                        if set(r["requires"]) <= reached:
                            reached.update(r["provides"])
                self.assertEqual(reached, {k for k, v in report.status.items() if v in allowed}, seed)
            self.assertFalse(any(report.status[k] in BLOCKED for k in report.via))


class ObservationTests(unittest.TestCase):
    def test_shortlist_preserves_all_seen_targets_and_drops_redundant_cases(self):
        rng = Random(181)
        for _ in range(100):
            cases = {str(n): set(rng.sample(range(10), rng.randrange(8))) for n in range(14)}
            subset = representatives(cases)
            self.assertEqual(subset, representatives(dict(reversed(list(cases.items())))))
            union = set().union(*cases.values())
            self.assertEqual(union, set().union(*(cases[key] for key in subset)))
            for key in subset:
                self.assertNotEqual(union, set().union(*(cases[k] for k in subset if k != key)))
        self.assertEqual([], representatives({"empty": set()}))

    def test_unseen_and_unmodelled_are_different(self):
        catalog = model(rule("fuel", [], ["a"], external=True), facts={"b": {}})
        rows, subset = coverage(catalog, {"a", "b"}, {"case": {"b"}})
        self.assertEqual(["case"], subset)
        self.assertEqual((1, 0), (rows[0]["external"], rows[0]["observedCases"]))
        self.assertEqual((0, 1), (rows[1]["possibleStarts"], rows[1]["observedCases"]))

    def test_adapter_excludes_tuning_trials_and_flags_unknown_completions(self):
        with TemporaryDirectory() as root:
            path = Path(root)
            snapshot = dict(version=1, rules=[], starts=[dict(id="example", given=["new"])],
                            facts={"new": {"completion": "a"}, "goal": {"completion": "b"}, "tier": {}})
            (path / "catalog.json").write_text(json.dumps(snapshot), encoding="utf-8")
            (path / "trials.csv").write_text("candidate,report\n0,report.md\n1,other/report.md\n", encoding="utf-8")
            metrics = path / "production-metrics-compact.csv"
            metrics.write_text("metric,value\ncompletions.a,0\ncompletions.b,1\ncompletions.c,3\nlevels.d,1\n",
                               encoding="utf-8")
            report = observed_report(path, path, {"new": 3})
            self.assertEqual(["c"], report["unmapped"])
            self.assertEqual(["goal"], report["outsideModel"])
            self.assertEqual(["new"], report["unseen"])
            self.assertEqual([], report["neither"])
            self.assertEqual(2, report["targets"])
            metrics.write_text("metric,value\ncompletions.a,NaN\n", encoding="utf-8")
            with self.assertRaisesRegex(ValueError, "completion count"):
                observed_report(path, path, {})


if __name__ == "__main__":
    unittest.main()
