---
tags:
  - overview
  - production
---
# Production Overview

**TL;DR**: Towns produce and consume resources via configurable recipes (farming, crafting, population maintenance); upgrade nodes apply tiered effects (scaled by level) to town stats such as population caps, tourist capacity, storage, happiness, and tax rates.

## Systems in this area
- **CSV Config Data** — Production recipes (`productions.csv`), upgrades (`upgrades.csv`), items (`items.csv`), biome effects (`biomes.csv`) and starting kits (`kits.csv`) are installed from the mod jar on first run and validated on load. Recipes keep consumed inputs and conditions in separate columns; upgrade effects start with `stat:`, `unlock:`, `grant:`, `speed:`, `input:` or `output:`, and repeats are named (`max=5;cost=1.2`). Format details are in [[Config/Config Overview|Config]].
- **Default Pace** — The bundled CSVs are slow and meant for towns nobody tends: one in-game day is 20 real minutes, each villager above the upkeep minimum eats 1 food and pays 1 emerald a day, an upgrade takes 1 to 4 days or more at higher levels, and an isolated town takes days to reach woodcutting and months to fill out its tree. Owners and players speed this up with the pace dials.

| Recipe | Cycle (minutes) | Per cycle |
|---|---|---|
| Food consumption | 20 | eats 1 food per villager |
| Population growth | 1 | `+0.0004 × happiness` villagers (`+0.024` at 60 to `+0.04` at 100) while happy (`happiness>60`) and under `pop_cap` |
| Tourism | 3 | 1 visitor |
| Work units | 2 | 0.2 per villager |
| Farming | 2 | 1 work unit into 8 food per batch, up to 40 batches ([[Economy/Labour|Labour]]) |
| Woodcutting | 4 | 1 work unit into 8 wood per batch, up to 40 batches |
| Sawmill | 10 | 4 work units, 8 wood, 1 emerald into 8 planks per batch, up to 30 batches, while the town holds more than 24 hours of wood |
| Taxes | 20 | 0.05 work units into 0.5 emerald per villager, only while money is under 75% of its cap; costs 3 happiness while collected |
| Expand border | 60 | +1, only while crowded |

- **No Deadlocks** — `basic_settlement` makes work units as well as granting farming, so a town with empty stores and no trade can always farm again. Population growth uses a one-minute cycle with a fractional output so that a nearly full food store only slows it. Every upgrade cost fits in the base storage of 2000 (the first ten levels of the endless pop cap upgrade included).
- **Farm Ceiling and Bought Food** — One batch of farming feeds about `80 × (1 + 0.5 × farming_advanced level)` villagers, and a cycle runs up to 40 batches when the town has the labour ([[Economy/Labour|Labour]]). While food is under `economy.upkeepEmergencyHours` (12 hours of reserve) farming gets labour before every other batchable recipe. A town short of labour grows on stored and bought food: it bids for food at auction once stock is under its buy target (48 hours of food), and stalls growth when falling food drags happiness to 60 or below ([[Economy/Needs|Needs]]); when food runs out it starves back toward what its farms feed.
- **Work Units** — Every producing recipe consumes them. A work unit recipe fills up to `wu_cap` and stalls only when the cap is full. Batchable recipes share them by value per work unit; one short of labour waits with its progress ([[Economy/Labour|Labour]]).
- **Fractional Amounts** — Recipes with fractional inputs or outputs carry the remainder between cycles (saved with the town), so 0.4 per cycle yields two units every five cycles. A fractional upgrade cost is rounded up to a whole unit; costs in `wu` are paid from work units.
- **Cadence** — Recipes, tourist generation and research advance once every 20 ticks with the elapsed time credited at once. Time past a completed recipe cycle carries into the next, and a cycle shorter than a step completes several times in it (inputs, conditions and output room are checked for each); cycles that could not run are not banked. A `surplus:` condition is answered once per resource per step. Partial steps are not saved.
- **Pace Dials** — `production.speedMultiplier` scales every recipe in `productions.csv` (food use and tourist generation included) on top of upgrade speed. `research.speedMultiplier` scales research on top of the town's own speed, after the `research.minSpeedModifier` floor.
- **Needs and Starvation** — What villagers use up comes from `needs.csv` ([[Economy/Needs|Needs]]); the bundled `diet` need eats 1 food per villager every 20 minutes. A need runs only while population is above its `min_pop` (blank: `production.minPopForUpkeep`); smaller towns pay nothing, and it counts as no consumption for rates and `surplus:` conditions. A town that cannot pay a starving need uses what is left and loses `production.starvationPopulationLoss` villagers, never dropping below that minimum. A minimum of 0 lets a town starve empty.
- **Stock and Caps** — Recipes and research read and spend the town's stock by resource id, and a recipe stalls while an output would not fit its storage cap ([[Economy/Economy Overview|Economy]]).
- **Upgrade Registry & Scaling** — Upgrade nodes define research time, resource costs, prerequisites, repeatability, and effects. Repeatable upgrades multiply resource costs and research minutes by their cost multiplier per unlock; effect values scale linearly or compound by level and replace the previous level's value, except `storage_cap_*`, where every level's capacity adds up, and drive both gameplay and UI display.
- **Production Screen** — The server words everything the client shows. Each recipe gets a live status judged by the same checks a production step makes (locked, not needed, starving, waiting on a condition, missing input, blocked output, or active), its effective cycle in minutes and seconds, amounts resolved for the town's size, and its rate in units per minute (marked "when running" while it is not advancing). The Resources tab quotes the same per-minute rates.
- **Upgrade Screen** — Each level is described by what it adds, with the node total from level 2. Cost lines naming population, happiness, tourists or tourism totals are requirements: checked, shown apart from costs, and never spent.
- **Disabled Subsystems** — The view-models say whether production and research are on. When off, the screen shows one "disabled" row; only tourist generation (owned by the tourist system) and upgrades already held are still listed.
- **Recipe Pricing** — Resources without a `base_price` are priced from their cheapest recipe ([[Economy/Economy Overview|Economy]]); live Global Market trading then moves the price.
- **Production Event Log** — Development-only CSV log of completed production (one row per recipe per step), research, and contract events, enabled with the `-Dbusinesscraft.debug.productionEventLog=true` JVM property or `tools/showcase-play.sh start --production`. It is not part of release JARs. A stalled recipe's row names the reason, down to the condition that failed (`condition:happiness>60`). The headless `productionSim` run, its profiles, baselines, seed and sweep tables are described in `tools/SHOWCASE-TESTBED.md`.

- **Recipe Factors** — `input:` and `output:` effects from the town's biome and its research multiply recipe amounts, by recipe id, `#group` or `*` ([[Economy/Biomes and Kits|Biomes and Kits]]). Every place that reads an amount (a cycle, rates, conditions, the production screen) uses the multiplied amount.
- **Chained upgrades** — An upgrade with a `grant:` effect raises the named upgrade too; a cycle in `upgrades.csv` stops when it returns to a node already being raised.

## Research priorities
Town AI scores every available upgrade through a small pipeline in `town/ai/priority/`. Rules read effects, costs, recipes and stock from the loaded CSVs; none names a resource, recipe or upgrade, and `upgrades.csv` has no priority column. Rule points are added up (never below 0), then adjustments reshape the total.

| Rule (`ResearchRule`) | Points |
|---|---|
| `StorageCapRule` | 100 × fullness² for each cap the upgrade raises (`storage_cap_all` uses the fullest resource; any `<stat>_cap` uses that stat) |
| `ProductionNeedRule` | 0–100 per output of an unlocked or sped-up recipe: high when consumed faster than made, or when a stat cap is empty; 50 for an open-ended stat (one with no cap) while its recipe's conditions hold; −50 when all outputs are full |
| `ShortInputRule` | +50 per input an unlocked recipe cannot pay right now that the upgrade makes |
| `ResearchSpeedRule` | for research speed: average research minutes of the higher-scoring half of the other upgrades |

| Adjustment (`ResearchAdjustment`) | Effect |
|---|---|
| `BindingLimitsOnly` | 0 when no effect of the upgrade lifts a limit holding the town back (`LimitCheck`): `pop_cap` binds from 80% full; storage when a stored resource is at 90% of its cap (money only for `storage_cap_money`, never `storage_cap_all`); `wu_cap` only when a recipe waits for more work units than the full cap holds, and faster work units only while a recipe waits for them; `border` while it can grow without reaching a neighbour; `tourist_cap` when full; a recipe unlock only when it is not running yet; a recipe speed-up while one of its outputs has room. The production report marks purchases wasted by the same rules |
| `NeedsBeforeGrowth` | upgrades that only grow open-ended stats score half while an input is short or a stored resource is at 90% of cap **and** an available upgrade could help. With the bundled data this puts food and storage ahead of borders |
| `CommonResourceWeight` | +3 for raising production or storage of the resource named by the most recipe inputs and upgrade costs (one per row; wood in the bundled files). Only settles close calls; nothing for an upgrade scoring 0 |

- **Waiting** — Only affordable upgrades are started. A town saves up for a higher score, and its threshold falls over `production.dailyTickInterval` idle ticks to a floor of 5 points (`TownResearchAI.MIN_SCORE`). An upgrade under the floor is never bought, so a town with nothing worth researching keeps its stock. Ties between close scores break on a ±5% random spread.
- **Adding a rule** — Implement `ResearchRule` or `ResearchAdjustment` and list it in `ResearchPipeline.standard()`.

## How it connects
Production recipes run on a town's progress clock, scaling outputs with population, happiness, and upgrades ([[Town/Town Overview|Town]]). Upgrade nodes unlock permanent or repeatable stat improvements. Feature toggles in [[Config/Config Overview|Config]] gate research shopping lists and biome-kit starting production stock when disabled. For full economy diagrams, worked math, and modpack snippets, see [[Guides/Configuring the Economy|Configuring the Economy]].
