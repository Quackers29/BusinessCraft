---
tags:
  - overview
  - production
---
# Production Overview

**TL;DR**: Towns produce and consume resources via configurable recipes (farming, crafting, population maintenance); upgrade nodes apply tiered effects (scaled by level) to town stats such as population caps, tourist capacity, storage, happiness, and tax rates.

## Systems in this area
- **CSV Config Data** — Production recipes (`productions.csv`), upgrades (`upgrades.csv`), items (`items.csv`), and biome kits (`biomes.csv`) are installed from the mod jar on first run and validated on load. Recipes keep consumed inputs and conditions in separate columns; upgrade effects start with `stat:`, `unlock:`, `grant:` or `speed:`, and repeats are named (`max=5;cost=1.2`). Format details are in [[Config/Config Overview|Config]].
- **Fractional Amounts** — Recipes with fractional inputs or outputs carry the remainder between cycles (saved with the town), so 0.4 per cycle yields two units every five cycles. A fractional upgrade cost is rounded up to a whole unit; costs in `wu` are paid from work units.
- **Cadence** — Recipes, tourist generation and research advance once every 20 ticks with the elapsed time credited at once. Time past a completed recipe cycle carries into the next, and a cycle shorter than a step completes several times in it (inputs, conditions and output room are checked for each); cycles that could not run are not banked. A `surplus:` condition is answered once per resource per step. Partial steps are not saved.
- **Pace Dials** — `production.speedMultiplier` scales every recipe in `productions.csv` (food use and tourist generation included) on top of upgrade speed. `research.speedMultiplier` scales research on top of the town's own speed, after the `research.minSpeedModifier` floor.
- **Food Upkeep and Starvation** — `population_maintenance` runs only while population is above `production.minPopForUpkeep`; smaller towns use no food, and it counts as no consumption for rates and `surplus:` conditions. A town that cannot pay a cycle eats what is left and loses `production.starvationPopulationLoss` villagers, never dropping below that minimum. A minimum of 0 lets a town starve empty.
- **Stock and Caps** — Recipes and research read and spend the town's stock by resource id, and a recipe stalls while an output would not fit its storage cap ([[Economy/Economy Overview|Economy]]).
- **Upgrade Registry & Scaling** — Upgrade nodes define research time, resource costs, prerequisites, repeatability, and effects. Repeatable upgrades multiply resource costs and research minutes by their cost multiplier per unlock; effect values scale linearly or compound by level and replace the previous level's value, except `storage_cap_*`, where every level's capacity adds up, and drive both gameplay and UI display.
- **Estimated Effort & Baseline Pricing** — Production recipes are walked recursively to estimate effort in minutes per unit output (cycle time plus input efforts divided by yield, cheapest path wins). Baseline emerald prices come from effort and are overridden by live Global Market trading activity.
- **Production Event Log** — Development-only CSV log of completed production (one row per recipe per step), research, and contract events, enabled with the `-Dbusinesscraft.debug.productionEventLog=true` JVM property or `tools/showcase-play.sh start --production`. It is not part of release JARs.

- **Chained upgrades** — An upgrade with a `grant:` effect raises the named upgrade too; a cycle in `upgrades.csv` stops when it returns to a node already being raised.

## How it connects
Production recipes run on a town's progress clock, scaling outputs with population, happiness, and upgrades ([[Town/Town Overview|Town]]). Upgrade nodes unlock permanent or repeatable stat improvements. Feature toggles in [[Config/Config Overview|Config]] gate research shopping lists and biome-kit starting production stock when disabled.
