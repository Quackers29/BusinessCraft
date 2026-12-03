# CSV format and tourist trade catalog assessment (`M2.20`)

This is a decision gate. It changes no code. Gareth chooses one option under
[Decision needed](#decision-needed) before PR-15 (`M2.1`, `M2.2`) is built.

It answers two questions from `docs/VERIFIED_MASTER_PLAN.md` (Q2 and Q4):

1. Should `productions.csv` and `upgrades.csv` move to a typed format (a `conditions` column,
   explicit effect verbs, named `repeat`) or keep the current cell syntax?
2. Should `TouristTradeCatalog` deals stay in Java, or move to a CSV or datapack?

## 1. CSV format

### 1.1 Current cell syntax

The bundled files are small: 9 recipes and 12 upgrade nodes. The meaning of a token depends on
its shape.

| Cell | Token | Meaning | How the loader decides |
|---|---|---|---|
| `inputs` | `wood:25` | consumed resource | `key:value` with no operator |
| `inputs` | `food:1*pop` | consumed, scaled by population | same |
| `inputs` | `wood:>min` | condition | contains `>`, `<` or `=` |
| `inputs` | `surplus:food` | condition | key is `surplus`, `happiness` or `pop` |
| `inputs` | `min`, `excess`, `10%` | condition on every input in the row | bare word or ends in `%` |
| `effects` | `pop_cap:100` | add to a stat | has `:` |
| `effects` | `farming` | unlock a recipe | bare name that is a recipe |
| `effects` | `farming_basic` | also raise another node | bare name that is a node |
| `effects` | `farming*0.5` | add recipe speed | bare name with `*` |
| `repeat` | `5:1.1:1.2` | max levels, cost multiplier, benefit multiplier | position |

### 1.2 Problems found in the current parsers

`ConfigValidator` and `ConfigWarnings` already catch unknown resources, effect targets,
prerequisites and condition values. These cases still get through or mislead
(`DataParser`, `ProductionRegistry`, `UpgradeNode`):

| Typed by the author | What happens | Reported in `ConfigWarnings`? |
|---|---|---|
| repeat `infinte:1.2` | node silently becomes one-shot | No |
| repeat `5:abc` | cost multiplier silently becomes 1.0 | No |
| effect `pop_cap:1OO` (letter O) | effect dropped | No, log line only |
| condition `happiness:>60:x` | condition dropped, so the recipe runs without it | No, log line only |
| input `pop:5` | read as the condition "population equals 5", not a cost | No |
| condition `pop:=5` | the `=` stays in the value, so it is not a number | Yes, but the message does not explain why |
| effect `research:25%` | `%` only changes the label; the bonus added is 25, not 0.25 | No |

Several of these can be fixed without changing the format (route every `DataParser` and
`UpgradeNode` problem into `ConfigWarnings`). The ambiguity itself (`pop:5`, a bare name that may
be a recipe or a node, positional `repeat`) cannot.

### 1.3 Proposed typed format

Only the way rows are written changes. Evaluation rules, `AmountExpression`, `ProductionRecipe`
and runtime behaviour stay the same.

**`productions.csv`**: `inputs` holds only consumed `resource:amount` pairs. A new `conditions`
column holds `target<op>value` (`>`, `<`, `>=`, `<=`, `=`) or `surplus:<resource>`. The row-wide
`min` / `excess` / `10%` modifiers are removed; no bundled row uses them.

```csv
prod_id,display_name,base_cycle_time_minutes,inputs,conditions,outputs
population_growth,Natural Population Growth,0.6,,happiness>60;surplus:food;pop<pop_cap,pop:1
sawmill,Sawmill,0.01,wu:20;wood:25;money:1,wood>min,planks:100
border_expansion_production,Expand Border,0.5,,pop>80%pop_cap;crowding>1,border:1
```

**`upgrades.csv` effects**: every token starts with a verb.

| Verb | Form | Replaces | Meaning |
|---|---|---|---|
| `stat:` | `stat:pop_cap:100` | `pop_cap:100` | add to a town stat |
| `unlock:` | `unlock:farming` | `farming` (recipe) | turn a recipe on |
| `grant:` | `grant:farming_basic` | `farming_basic` (node) | raise another node by one level |
| `speed:` | `speed:farming:0.5` | `farming*0.5` | add to a recipe's speed |

A verb pointing at the wrong kind of thing (`unlock:` on a node, `grant:` on a recipe) is an
error. Percent values are rejected until something actually reads them as percentages.

One existing behaviour to keep in mind: a recipe counts as unlocked when its modifier is above 0,
so `speed:` on a locked recipe also unlocks it. The loader should warn when a `speed:` node has no
prerequisite path to the matching `unlock:`.

**`upgrades.csv` repeat** (`M2.2`): empty means one-shot. Otherwise named parts:
`max=5;cost=1.1;benefit=1.2` or `max=infinite;cost=1.2`. `max` is required; `cost` and `benefit`
default to 1.0. Unknown, repeated or unparsable parts are errors.

```csv
node_id,category,display_name,repeat,prereq_nodes,benefit_description,research_minutes,required_items,effects
basic_settlement,housing,Basic Settlement,,,Unlocks basic survival,0,,stat:pop_cap:100;stat:tourist_cap:5;stat:storage_cap_all:2000;stat:happiness:50;unlock:tourism;unlock:population_maintenance;unlock:population_growth;unlock:taxes;grant:farming_basic
farming_advanced,farming,Farming Advanced,max=5;cost=1.2,farming_basic,Improved food production,0.5,planks:150,speed:farming:0.5
work_unit_upgrade,general,Work Unit Upgrade,max=5;cost=1.2;benefit=1.2,work_units,Work Unit Upgrade,0.5,wood:200,speed:work_unit_production:0.2;stat:wu_cap:1000
```

`items.csv`, `biomes.csv` and the `required_items` column do not change.

### 1.4 Comparison

| | Keep current syntax | Typed format |
|---|---|---|
| Reading a row | Needs the parser rules in 1.1 | Says what it does |
| Silent mistakes | Fixable in part, with warnings | Removed: each column and verb has one grammar |
| Row length | Short | `effects` cells get longer |
| Code work | Small (warnings only, not currently a plan item) | PR-15, about 85 min: two registries, `DataParser`, `UpgradeNode`, `ConfigValidator`, `ValidationReport`, two bundled files, CSV test fixtures |
| `/bc validate` (`M2.3`) | Reports the incomplete `ConfigWarnings` list | Reports a complete `ValidationReport` |
| Timing | Nothing to do | Cheapest now: `M2.7`, `M2.8` and `M2.17` rewrite these rows anyway |
| Existing config folders | Keep working | Old files must be deleted to regenerate |

### 1.5 Existing installs

`CsvConfig.ensureInstalled` never overwrites a file, and `readRows` skips the header without
reading it. Under pre-alpha rules there is no converter or legacy parser. PR-15 should instead
check the header line and, if it does not match, report one clear error naming the file and
telling the owner to delete it. Without that check an old `productions.csv` would fail row by row,
or load wrongly.

### 1.6 Recommendation

**Adopt the typed format.** The files are small, nothing has shipped publicly, the M2 retune
edits the same rows next, and P8 asks for files that server owners and pack makers can edit.
This confirms `M2.1` and `M2.2`.

## 2. Tourist trade catalog

### 2.1 What is there today

- `TouristTradeCatalog` is 618 lines. Only about 140 are deal data: 103 deals plus the shared
  travel ticket, in 15 lists (5 tourist types and 10 look overrides). The rest is offer building,
  ticket lore, row states and screen text. Moving the data does not remove the class.
- Tourist looks are already datapack JSON (`data/businesscraft/tourist_looks/`) with reload
  listeners on Forge and Fabric. A datapack can add a look with a type, and it gets that type's
  deals, but it cannot give the look its own deals.
- **The client reads the Java catalog directly.** `TouristScreen` and `TouristMenu` call
  `forLook(lookId)`, and trade buttons and the used-trade bitmask are indexes into that list. If
  deals become server-editable, the server must send the resolved rows in the menu open data. A
  dedicated-server client does not have the server's files.
- The bitmask limits a list to 31 rows. The longest bundled list has 9, including the ticket.
- `TouristTradeCatalogTest` checks that no deal, or chain of deals, makes a profit, using a value
  table kept in the test. That protects bundled deals only.
- Titles are literal English. Most follow "N result for M cost" and could be built from the items.

### 2.2 Options

| | Java (today) | CSV in the config folder | Datapack JSON |
|---|---|---|---|
| Who can edit | Mod developers | Server owner, for all worlds | Pack makers and server owners, per world or modpack |
| Fits nested lists (per type, per look) | Yes | Poorly: flat rows keyed by list name | Yes |
| Modded items | Needs code | Item id strings | Item ids; a pack can ship them with its looks |
| Reload | Rebuild | Needs `M2.4` watching a fifth file | Vanilla `/reload` |
| Precedent in the mod | Current | 4 economy files | Tourist looks, keyed by the same ids |
| Typo safety | Compiler | New validator | JSON parse plus new validator |
| Menu sync work | None | Required | Required |
| Profit-loop protection | Unit test | Bundled file tested; user edits unchecked | Same as CSV |
| Estimated effort | None | About 0.5–1 day | About 0.5–1 day |

### 2.3 Recommendation

**Keep the deals in Java for 0.9.0-beta. When they move, move them to datapack JSON, not CSV.**

- No M2 retune item needs the deals to be editable, and the beta is already carrying the M2 and
  pre-beta `MA` work.
- The move is more than a loader: it needs menu sync, validation and loader registration on both
  platforms. Doing it after `MA.5`, `MA.6` and the `M6` port avoids writing that code twice.
- Datapack JSON matches tourist looks and the list-per-look shape. CSV would need a second way to
  join deals to looks.

The cost of waiting: until the move, tourist deals are an exception to P8 ("full economy
configurable ... via TOML settings and editable CSV data files"). Choosing datapack JSON also
means P8's wording covers datapacks for this one data set. This does not propose moving the four
existing CSV files to datapacks.

If the move is wanted, it needs a new master-plan item. A suggested shape:

- `data/<namespace>/tourist_trades/<id>.json`, naming a tourist type or look ids, with rows of
  `id`, cost item and count, result item and count, and `min_level`.
- The travel ticket and its lore stay in Java and are always the first row.
- The server resolves the list and sends it with the tourist menu; the client stops calling
  `forLook`.
- Reject lists over 31 rows (ticket included) and unknown items; keep the profit-loop test on the bundled JSON.

## Decision needed

| | CSV format | Tourist deals | Effect on the plan |
|---|---|---|---|
| **A** (recommended) | Typed (`M2.1`, `M2.2`) | Stay in Java for 0.9.0-beta; datapack JSON later | PR-15 runs as planned. Optionally add a post-beta item for the datapack move. |
| **B** | Typed (`M2.1`, `M2.2`) | Move to datapack JSON before 0.9.0-beta | PR-15 runs as planned, plus a new item and PR (about 0.5–1 day) before the beta. |
| **C** | Keep current cell syntax | Stay in Java | PR-15 is skipped (`M2.1`, `M2.2` not done). PR-16 and PR-18 depend on PR-14 directly. The silent mistakes in 1.2 remain unless a small warnings fix is added to PR-16. |

**Recommendation: A.**

Please reply with a letter. If you choose A, also say whether to add the post-beta datapack item
now, and for which milestone.
