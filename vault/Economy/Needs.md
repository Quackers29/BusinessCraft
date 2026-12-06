---
tags:
  - economy
  - production
---
# Needs

**TL;DR**: What villagers use up lives in `needs.csv`. Each need lists tiers in order of preference; every cycle the town pays the first tier it holds enough of. A need gives happiness from its best tier the town keeps in stock. A town that cannot pay a starving need loses villagers. The bundled file has one need, `diet` (1 food per villager every 20 minutes, 50 happiness, starves), which replaces the old `population_maintenance` recipe and the fixed food happiness.

## needs.csv
`need_id,display_name,min_pop,cycle_minutes,tiers,unmet`

| Column | Meaning |
|---|---|
| `need_id` | letters, digits and `_`; also the id of the upkeep recipe the need runs as |
| `min_pop` | a town with this many villagers or fewer does not pay it; blank uses `production.minPopForUpkeep` (5) |
| `cycle_minutes` | how often it is paid; scaled by `production.speedMultiplier` like every recipe |
| `tiers` | `resource:amount=happiness;...`, best first, e.g. `meals:1*pop=28;rations:1*pop=18;food:1*pop=10`. Amounts take the `productions.csv` forms (`pop` = villagers) |
| `unmet` | `starve`: an unpaid cycle costs `production.starvationPopulationLoss` villagers, never below `min_pop`. Blank: the cycle is only missed |

```mermaid
flowchart LR
  C[Need cycle ends] --> T1{Tier 1 in stock?}
  T1 -- yes --> P1[Pay tier 1]
  T1 -- no --> T2{Tier 2 in stock?}
  T2 -- yes --> P2[Pay tier 2]
  T2 -- no --> U[Unmet: use what is left of tier 1]
  U --> S{unmet = starve?}
  S -- yes --> L[Lose villagers, down to min_pop]
  S -- no --> M[Cycle missed]
```

## How needs run
- Every need runs as an upkeep recipe named `need_id` (group `upkeep`) before every recipe of `productions.csv`. It needs no research. `input:`/`speed:` effects can target it (`input:diet:food:1.5`, `input:#upkeep:*:0.9`), and it counts in rates, reserves, `surplus:` conditions and the production report like any recipe.
- Rates, reserves and the production screen plan on the first tier.
- A batchable recipe that makes something a need uses, while the town holds less than its buy target, gets labour first ([[Economy/Labour|Labour]]).

## Happiness
Each need gives the happiness of its best tier, scaled by the town's stock of that tier's resource against its buy target ([[Economy/Reserves|Reserves]]): full at the buy target, half at half of it. The needs add up; taxes take `production.taxHappinessPenalty` (3) while collected, and upgrades and visiting tourists add on top. With no needs at all happiness is left as it is.

Worked example (bundled): a town holding its food buy target has 50 from `diet` + 50 from Basic Settlement - 3 for taxes = 97 happiness; at half its food target, 25 + 50 - 3 = 72.

## Related
[[Production/Production Overview|Production]], [[Economy/Reserves|Reserves]], [[Economy/Labour|Labour]], [[Config/Config Overview|Config]]
