---
tags:
  - economy
  - production
---
# Labour

**TL;DR**: Work units (WU) are a town's labour. Every producing recipe costs WU. Recipes with `max_batches` above 1 are **batchable**: each step the town gives its WU to them in order of value per work unit, runs as many batches per cycle as it can pay for, and stops a recipe whose goods it already holds plenty of and cannot sell. Labour left over is simply not used.

## Batches
- `max_batches` in `productions.csv` (blank = 1) is how many batches one cycle may run. A batch is the recipe's inputs and outputs once; three batches use and make three times as much.
- Recipes that already scale with population or fire once (food upkeep, growth, work units, taxes, tourism, border) leave it blank so they never multiply population or money.
- Bundled: farming 40, woodcutting 40, sawmill 20.

## The allocator (each production step)
1. Recipes outside the allocator run first, in file order: work units are made, taxes collected, food eaten.
2. **Upkeep first** — a batchable recipe that makes something a need uses ([[Economy/Needs|Needs]], e.g. food for `diet`) while the town holds less of it than its buy target ([[Economy/Reserves|Reserves]]) gets labour before anything else, and may use every work unit.
3. **Stocked** — a batchable recipe whose item outputs are all above the sell target, and not on sale (an open auction that is not paused), gets no labour. It waits with its progress. The production screen shows it as "Stocked".
4. **Ranked** — the rest are ranked by value added per work unit at the town's own prices: `(price of one batch's outputs - price of its item inputs) / its work units`. A recipe that takes no work units ranks first. The ranking is worked out fresh every step.
5. In that order each recipe completing a cycle runs as many batches as it can pay for, up to `max_batches`. The first batch may use any work unit; batches past the first leave `production.labourReservePercent` (25%) of the work unit cap unspent, for upkeep, taxes and research.

```mermaid
flowchart TD
  A[Production step] --> B[Non-batchable recipes, file order]
  B --> C{Makes a short upkeep input?}
  C -- yes --> D[Run first, any work units]
  C -- no --> E{All outputs above sell target and not on sale?}
  E -- yes --> F[Stocked: no labour, keeps progress]
  E -- no --> G[Rank by value per work unit]
  G --> H[Batches up to max_batches, extras keep the labour reserve]
```

## Waiting for labour
A recipe short of work units keeps its progress and finishes the cycle when labour comes back, like a recipe with a full store. A recipe short of a material still starts its cycle again when the material arrives.

## Rates
Use and production rates (reserves, `surplus:`, the Resources tab) count each batchable recipe at the batches it ran in its latest allocation, a step behind, so the allocation and the reserves do not chase each other. A recipe never allocated counts as one batch; a stocked or labour-starved one as none. The batches are saved with the town.

## Biome labour
`input:<recipe|#group>:wu:<factor>` in `biomes.csv` makes labour cheaper or dearer by land ([[Economy/Biomes and Kits|Biomes and Kits]]). Bundled:

| Land | Farming | Woodcutting |
|---|---|---|
| Plains, sunflower plains, meadow | x0.75 | x1.5 |
| Forests | x1.5 | x0.5 |
| Desert, badlands | x2 | x2 |
| Mountains | x2 | x1 |

## Taxes
Taxes cost a little labour (`wu:0.05*pop`, the collectors) and, while the tax recipe is unlocked, `production.taxHappinessPenalty` (3) happiness.

## Settings
| Setting | Default | Meaning |
|---|---|---|
| `production.labourAllocation` | true | false runs one batch of every recipe in file order, as before |
| `production.labourReservePercent` | 25 | percent of the work unit cap extra batches leave unspent |
| `production.taxHappinessPenalty` | 3 | happiness lost while taxes are collected |

## Shadow wage
The value per work unit of the last recipe the allocator funds each step sets the town's shadow wage, the price of its labour in its own costs ([[Economy/Make or Buy|Make or Buy]]).

## Without buyers
In a world where no town buys, towns make what they need, fill to the sell target, list the surplus, pause after unsold auctions and then stop that recipe. Their work units mostly sit at the cap and their wage at the floor. Demand from other towns comes with make-or-buy pricing (economy step 3) and population needs (step 5).
