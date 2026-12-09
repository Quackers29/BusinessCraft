---
tags:
  - economy
  - production
---
# Needs

**TL;DR**: What villagers use up lives in `needs.csv`. Each need lists tiers in order of preference; every cycle the town pays the first tier it holds enough of. A need gives happiness from its best tier the town keeps in stock, and costs happiness when it is missing. A town that cannot pay a starving need loses villagers. The bundled needs are diet, heating, housing and civic upkeep, which together use every good of the three-tier supply chain ([[Economy/Supply Chain|Supply Chain]]).

## needs.csv
`need_id,display_name,min_pop,cycle_minutes,tiers,unmet,unmet_happiness`

| Column | Meaning |
|---|---|
| `need_id` | letters, digits and `_`; also the id of the upkeep recipe the need runs as |
| `min_pop` | the need counts for happiness once population reaches it and is paid while population is above it; blank uses `production.minPopForUpkeep` (5) |
| `cycle_minutes` | how often it is paid; scaled by `production.speedMultiplier` like every recipe |
| `tiers` | `resource:amount=happiness;...`, best first, e.g. `meals:1*pop=28;rations:1*pop=18;food:1*pop=10`. Amounts take the `productions.csv` forms (`pop` = villagers) |
| `unmet` | `starve`: an unpaid cycle costs `production.starvationPopulationLoss` villagers, never below `min_pop`. Blank: the cycle is only missed |
| `unmet_happiness` | happiness of the need when the town holds none of any tier (usually negative); blank is 0 |

### Bundled needs
| Need | min_pop | Tiers per 20 minutes (happiness) | Unmet |
|---|---|---|---|
| `diet` | 5 | meals 1/villager (28), rations 1 (18), food 1 (10) | starve, -40 |
| `heating` | 10 | coal 0.2 (7), wood 0.5 (3) | -12 |
| `housing` | 15 | bricks 0.15 (7), planks 0.25 (4) | -12 |
| `civic` | 25 | tools 0.05 (6), paper 0.1 (3) | -8 |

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
- **Planned tier:** a town plans on (rates, reserves, wanted goods, the production screen) the first tier whose resource it holds a cycle of or has a recipe for, else the last tier. It keeps `economy.needFallbackShare` (0.5) of the next tier it can get in reserve too, so a late shipment does not leave it with nothing. A desert town's `input:diet:*:1.25` makes every diet tier dearer.
- A batchable recipe that makes something a need uses, while the town holds less than `economy.upkeepEmergencyHours` (12) of reserve, gets labour first ([[Economy/Labour|Labour]]).

## Happiness
A tier is worth `unmet + (happiness - unmet) x share`, where share is the town's stock of the tier's resource against its buy target ([[Economy/Reserves|Reserves]]), at most 1; a need gives its best tier. The needs add up with Basic Settlement's 55; taxes take `production.taxHappinessPenalty` (3) while collected, and visiting tourists add on top. Growth needs more than 60 and speeds up with happiness (`pop:0.0004*happiness` a minute: 0.024 at 60, 0.04 at 100). With no needs at all happiness is left as it is.

Worked examples (bundled):
- Starter hamlet of 5 on raw food at its buy target: 55 + 10 - 3 = **62**, so it grows. `/bc validate` warns when a kit would not.
- 30 villagers on rations, wood, planks and paper: 55 + 18 + 3 + 4 + 3 - 3 = **80**.
- 30 villagers on meals, coal, bricks and tools: 55 + 28 + 7 + 7 + 6 - 3 = **100**.
- The same town with no fuel at all: heating gives -12 instead of 7, so 81.
- Food at half its buy target and nothing better: diet gives -40 + 50 x 0.5 = -15.

## Related
[[Production/Production Overview|Production]], [[Economy/Reserves|Reserves]], [[Economy/Labour|Labour]], [[Config/Config Overview|Config]]
