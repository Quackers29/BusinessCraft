---
tags:
  - economy
  - production
---
# Labour

**TL;DR**: Work units (WU) are a town's labour. Every producing recipe costs WU. Recipes with `max_batches` above 1 are **batchable**: each step the town gives its WU to them in order of value per work unit, runs as many batches per cycle as it can pay for, and stops a recipe whose goods it already holds plenty of and cannot sell. A recipe whose goods cost the town more to make than to buy gets none ([[Economy/Make or Buy|Make or Buy]]). Labour left over is simply not used.

## Batches
- `max_batches` in `productions.csv` (blank = 1) is how many batches one cycle may run. A batch is the recipe's inputs and outputs once; three batches use and make three times as much.
- Recipes that already scale with population or fire once (food upkeep, growth, work units, taxes, tourism, border) leave it blank so they never multiply population or money.
- Bundled `max_batches`: farming 40, woodcutting 40, quarrying 40, iron mining 40, bakery 40, coal mining 30, sawmill 30, brickworks 30, charcoal kiln 25, paper mill 25, kitchen 60, toolsmith 60.

## The allocator (each production step)
1. Recipes outside the allocator run first, in file order: work units are made, taxes collected, food eaten.
2. **Upkeep first (emergency)** — a batchable recipe that makes something a need uses ([[Economy/Needs|Needs]], e.g. food for `diet`) while the town holds less than `economy.upkeepEmergencyHours` (12) of it gets labour before anything else, whatever it costs, and may use every work unit. Between 12 hours and the buy target ([[Economy/Reserves|Reserves]]) the town buys it or makes it as the market says.
3. **Stocked** — a batchable recipe whose item outputs are all above the sell target, and not on sale (an open auction that is not paused), gets no labour. It waits with its progress. The production screen shows it as "Stocked".
4. **Cheaper to buy** — a batchable recipe whose batch costs more than `economy.makeOrBuyMargin` (1.1) times what its goods are worth at the town's local prices gets no labour while the town already holds its buy target or another town has the good on auction (or a purchase is in transit); the town bids for the goods instead. The production screen shows it as "Buying". As the town runs short its local price rises (up to 1.5x), so it makes the goods again once nobody sells them cheaper.
5. **Ranked** — the rest are ranked by value added per work unit at the town's own prices: `(price of one batch's outputs - price of its item inputs) / its work units`. A recipe that takes no work units ranks first. The ranking is worked out fresh every step.
6. In that order each recipe completing a cycle runs as many batches as it can pay for, up to `max_batches`. The first batch may use any work unit; batches past the first leave `production.labourReservePercent` (25%) of the work unit cap unspent, for upkeep, taxes and research.

```mermaid
flowchart TD
  A[Production step] --> B[Non-batchable recipes, file order]
  B --> C{Makes a short upkeep input?}
  C -- "under 12 h" --> D[Run first, any work units]
  C -- no --> E{All outputs above sell target and not on sale?}
  E -- yes --> F[Stocked: no labour, keeps progress]
  E -- no --> I{Batch costs more than 1.1x its goods?}
  I -- yes --> J[Buying: no labour, bid instead]
  I -- no --> G[Rank by value per work unit]
  G --> H[Batches up to max_batches, extras keep the labour reserve]
```

## Waiting for labour
A recipe short of work units keeps its progress and finishes the cycle when labour comes back, like a recipe with a full store. A recipe short of a material still starts its cycle again when the material arrives.

## Rates
Use and production rates (reserves, `surplus:`, the Resources tab) count each batchable recipe at the batches it ran in its latest allocation, a step behind, so the allocation and the reserves do not chase each other. A recipe never allocated counts as one batch; a stocked or labour-starved one as none. The batches are saved with the town.

## Biome labour
`input:<recipe|#group>:wu:<factor>` in `biomes.csv` makes labour cheaper or dearer by land ([[Economy/Biomes and Kits|Biomes and Kits]]). Bundled:

| Land | Farming | Woodcutting | Mining | Crafting |
|---|---|---|---|---|
| Plains, sunflower plains | x0.4 | x2.5 | x3 | x1 |
| Forests | x2.5 | x0.4 | x2.5 | x1 |
| Mountains | x3 | x1 | x0.4 | x1 |
| Desert, badlands | x3 | x3 | x2 | x0.4 |

## Taxes
Taxes (`money:0.5*pop` every 20 minutes) cost a little labour (`wu:0.05*pop`, the collectors) and, while collected, `production.taxHappinessPenalty` (3) happiness. They are only collected while money is under 75% of its cap (`money<75%`), so a town with nothing to spend does not tax.

## Settings
| Setting | Default | Meaning |
|---|---|---|
| `production.labourAllocation` | true | false runs one batch of every recipe in file order, as before |
| `production.labourReservePercent` | 25 | percent of the work unit cap extra batches leave unspent |
| `production.taxHappinessPenalty` | 3 | happiness lost while taxes are collected |
| `economy.upkeepEmergencyHours` | 12 | hours of reserve below which a need's input is made first, whatever it costs |
| `economy.buyWhenCheaper` | true | false makes every good the town can make, whatever it costs |
| `economy.makeOrBuyMargin` | 1.1 | how much dearer than its local price a batch may be before the town buys instead |
| `economy.idleWageShare` | 0.5 | share of the best recipe's value per work unit that idle labour is worth |

## Shadow wage
The value per work unit of the last recipe the allocator funds each step sets the town's shadow wage, the price of its labour in its own costs ([[Economy/Make or Buy|Make or Buy]]). When work units sit at the cap the labour is idle, and it is worth `economy.idleWageShare` (0.5) of the value per work unit of the town's best unlocked recipe: what the town gives up by not using it. So the best recipe always pays, and a recipe that turns labour into much less than the best one costs more than buying.

## Without buyers
Work units are `wu:0.2*pop` every 2 minutes. Before economy step 6b a town's idle labour was worth the 0.1 floor, so making anything cost less than buying it and every town made everything. Valuing idle labour at the best recipe, buying what costs more to make, and the wider land differences above push towns to make what their land is good at and buy the rest.
