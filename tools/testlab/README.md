# Portable dependency analysis

The core is standard-library Python. It takes a versioned snapshot and optionally a mapping of case IDs to observed fact sets. No Minecraft classes, business rules, file layout or loader dependencies live here.

## Version 1

```json
{
  "version": 1,
  "facts": {"signal": {"duration": 3}},
  "starts": [{"id": "night", "given": ["power"]}],
  "rules": [
    {"id": "switch", "requires": ["power"], "provides": ["signal"], "external": false},
    {"id": "relay", "requires": [], "provides": ["signal"], "external": true,
     "conditions": ["connected"]}
  ]
}
```

- Give each start and rule a stable unique ID within its collection. Use nonempty strings for names. Include at least one start. `given`, `requires` and `provides` are lists interpreted as sets. Each rule must provide at least one fact and declare a boolean `external`.
- All inputs are required. Multiple rules providing a fact are alternatives. Facts persist. A rule can produce multiple facts. Facts can be introduced by reference. Declare isolated facts in the optional `facts` map. Its values are opaque metadata for comparison. Start rows can carry extra details. Optional top-level `notes` is a list of advisory strings.
- Local closure runs first. A rule with a nonempty `conditions` list is only allowed in a second pass. Each condition is a description of an unresolved guard. External rules are admitted last. The label propagates to downstream facts. The witness favours a local path over a conditional path, then either over an external path. It is one possible explanation. There is no cost or shortest-path guarantee.
- Remaining dependencies are checked for strongly connected components before and after admitting external sources. A cycle can coexist with other missing prerequisites. A fact downstream of a cycle can be blocked without belonging to it.
- Inputs are never depleted. Quantity, competition, time, mutually exclusive states, actual guard satisfaction and repeat limits need a separate execution model. Keep these limits visible when adding a new adapter.

## Integrating another implementation

1. Emit the snapshot in tests. Preserve stable facts across implementations only where comparisons remain valid. Add metadata for changing quantities. Use a new schema version for incompatible semantics.
2. Use `Catalog.load(path)` and `Analysis(catalog, start)` from `testlab.graph`. Compare snapshots with `compare` and shared starts with `transitions`. Run `python3 tools/economy_graph.py --input path.json --why signal --start night` for the example above. The CLI can query a standalone snapshot without BusinessCraft's fixture files.
3. Translate real events to fact IDs outside this package. Pass chosen targets and a dictionary of case names to sets of observed facts into `testlab.observations.coverage`. Keep unknown events visible in the adapter. The greedy shortlist preserves the sampled union, with no minimum size guarantee. It says nothing about frequency or other outcomes.
4. Verify a known positive, a blocked case and a new alternative using the real implementation. Keep a separate oracle for the intended outcome. A graph that describes a bug accurately cannot identify it by itself.
5. Run `python3 -m unittest discover -s tools -p 'test_economy*.py'` from the repository root. See the [lab guide](../economy-lab.md#inspect-content-and-change-dependencies) for the current game adapter.
