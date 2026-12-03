---
tags:
  - overview
  - production
---
# Production Overview

**TL;DR**: Towns produce and consume resources via configurable recipes (farming, crafting, population maintenance); upgrade nodes apply tiered effects (scaled by level) to town stats such as population caps, tourist capacity, storage, happiness, and tax rates.

## Systems in this area
- **CSV Config Data** — Production recipes (`productions.csv`), upgrades (`upgrades.csv`), items (`items.csv`), and biome kits (`biomes.csv`) are installed from the mod jar on first run and validated on load. Recipes keep consumed inputs and conditions in separate columns; upgrade effects start with `stat:`, `unlock:`, `grant:` or `speed:`, and repeats are named (`max=5;cost=1.2`). Format details are in [[Config/Config Overview|Config]].
- **Default Pace** — The bundled CSVs are slow and meant for towns nobody tends: one in-game day is 20 real minutes, each villager above the upkeep minimum eats 1 food and pays 1 emerald a day, an upgrade takes 1 to 4 days or more at higher levels, and an isolated town takes days to reach woodcutting and months to fill out its tree. Owners and players speed this up with the pace dials.

| Recipe | Cycle (minutes) | Per cycle |
|---|---|---|
| Food consumption | 20 | eats 1 food per villager |
| Population growth | 1 | +0.025 villagers (1 per 2 days) while happy, fed and under `pop_cap` |
| Tourism | 3 | 1 visitor |
| Work units | 2 | 0.4 per villager |
| Farming | 2 | 1 work unit into 8 food (feeds about 80 villagers) |
| Woodcutting | 4 | 8 wood |
| Sawmill | 10 | 4 work units, 8 wood, 1 emerald into 8 planks, while wood is above 20% of cap |
| Taxes | 20 | 1 emerald per villager |
| Expand border | 60 | +1, only while crowded |

- **No Deadlocks** — `basic_settlement` makes work units as well as granting farming, so a town with empty stores and no trade can always farm again. Population growth uses a one-minute cycle with a fractional output so that a nearly full food store only slows it. Every upgrade cost fits in the base storage of 2000 (the first ten levels of the endless pop cap upgrade included).
- **Work Units** — `farming` and `sawmill` consume them. A work unit recipe fills up to `wu_cap` and stalls only when the cap is full.
- **Fractional Amounts** — Recipes with fractional inputs or outputs carry the remainder between cycles (saved with the town), so 0.4 per cycle yields two units every five cycles. A fractional upgrade cost is rounded up to a whole unit; costs in `wu` are paid from work units.
- **Cadence** — Recipes, tourist generation and research advance once every 20 ticks with the elapsed time credited at once. Time past a completed recipe cycle carries into the next, and a cycle shorter than a step completes several times in it (inputs, conditions and output room are checked for each); cycles that could not run are not banked. A `surplus:` condition is answered once per resource per step. Partial steps are not saved.
- **Pace Dials** — `production.speedMultiplier` scales every recipe in `productions.csv` (food use and tourist generation included) on top of upgrade speed. `research.speedMultiplier` scales research on top of the town's own speed, after the `research.minSpeedModifier` floor.
- **Food Upkeep and Starvation** — `population_maintenance` runs only while population is above `production.minPopForUpkeep`; smaller towns use no food, and it counts as no consumption for rates and `surplus:` conditions. A town that cannot pay a cycle eats what is left and loses `production.starvationPopulationLoss` villagers, never dropping below that minimum. A minimum of 0 lets a town starve empty.
- **Stock and Caps** — Recipes and research read and spend the town's stock by resource id, and a recipe stalls while an output would not fit its storage cap ([[Economy/Economy Overview|Economy]]).
- **Upgrade Registry & Scaling** — Upgrade nodes define research time, resource costs, prerequisites, repeatability, and effects. Repeatable upgrades multiply resource costs and research minutes by their cost multiplier per unlock; effect values scale linearly or compound by level and replace the previous level's value, except `storage_cap_*`, where every level's capacity adds up, and drive both gameplay and UI display.
- **Estimated Effort & Baseline Pricing** — Production recipes are walked recursively to estimate effort in minutes per unit output (cycle time plus input efforts divided by yield, cheapest path wins). Baseline emerald prices come from effort and are overridden by live Global Market trading activity.
- **Production Screen** — The server words everything the client shows. Each recipe gets a live status judged by the same checks a production step makes (locked, not needed, starving, waiting on a condition, missing input, blocked output, or active), its effective cycle in minutes and seconds, amounts resolved for the town's size, and its rate in units per minute (marked "when running" while it is not advancing). The Resources tab quotes the same per-minute rates.
- **Upgrade Screen** — Each level is described by what it adds, with the node total from level 2. Cost lines naming population, happiness, tourists or tourism totals are requirements: checked, shown apart from costs, and never spent.
- **Disabled Subsystems** — The view-models say whether production and research are on. When off, the screen shows one "disabled" row; only tourist generation (owned by the tourist system) and upgrades already held are still listed.
- **Production Event Log** — Development-only CSV log of completed production (one row per recipe per step), research, and contract events, enabled with the `-Dbusinesscraft.debug.productionEventLog=true` JVM property or `tools/showcase-play.sh start --production`. It is not part of release JARs.

- **Chained upgrades** — An upgrade with a `grant:` effect raises the named upgrade too; a cycle in `upgrades.csv` stops when it returns to a node already being raised.

## How it connects
Production recipes run on a town's progress clock, scaling outputs with population, happiness, and upgrades ([[Town/Town Overview|Town]]). Upgrade nodes unlock permanent or repeatable stat improvements. Feature toggles in [[Config/Config Overview|Config]] gate research shopping lists and biome-kit starting production stock when disabled.
