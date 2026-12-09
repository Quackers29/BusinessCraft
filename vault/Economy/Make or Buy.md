---
tags:
  - economy
  - trade
---
# Make or Buy

**TL;DR**: Every town knows what it costs **it** to make a good: its labour at its **shadow wage**, the money a recipe uses, and every material at its own cost of making it (or the market price when it cannot). While comfortable it never sells below that cost and never bids above it. A town short of a good it cannot make fast enough pays more (**urgency**); a town with a nearly full store or short of money sells for less (**pressure**). A town that holds enough but could buy a lot for less than making it bids anyway. Unsold lots are relisted a little cheaper each time, down to the seller's floor.

## Shadow wage
A work unit is worth what the town's last funded recipe adds per work unit: each production step the [[Economy/Labour|labour allocator]] gives labour to recipes in order of value per work unit, and the value of the last one that ran a batch is the **margin**. The shadow wage moves `economy.wageSmoothing` (10%) of the way towards the margin each step, within `economy.wage` (0.1) and `economy.maxWage` (10) emeralds per work unit.
- Work units sitting at their cap mean labour is idle: the wage moves towards `economy.idleWageShare` (0.5) of the value per work unit of the town's best unlocked recipe, what the idle labour could earn, never below the `economy.wage` floor.
- A step where nothing finished a cycle and labour is not idle leaves the wage where it is.
- The wage is saved with the town.

## Own cost
`own cost of one unit = (work units x shadow wage + money used + each material x its price) / units made`, for the cheapest unlocked recipe that makes it. Biome and research `input:`/`output:` factors are included ([[Economy/Biomes and Kits|Biomes and Kits]]). A material the town can make is priced at its own cost of making it or the global market price, whichever is lower, worked out through the recipe chain; one it cannot make, or a recipe loop, at the market price. A town with no unlocked recipe for a good has no own cost for it.

## Making or buying
The same costs decide what a town makes ([[Economy/Labour|Labour]]). A recipe whose batch costs more than `economy.makeOrBuyMargin` (1.1) times what its goods are worth at the town's local prices gets no labour ("Buying" on the production screen) while the town already holds its buy target or another town has the goods on auction (or a purchase is in transit); the town bids for the goods instead (see Buying). Its local price rises up to 1.5x as it runs short, so it starts making the goods again when nobody sells them cheaper. A need's input under `economy.upkeepEmergencyHours` (12) of reserve is made anyway. `economy.buyWhenCheaper = false` turns this off.

```mermaid
flowchart LR
  W[Idle labour worth 0.5 x best recipe's value per WU] --> C[Batch cost]
  C --> Q{Cost > 1.1 x goods at local price?}
  Q -- yes --> B[Buy: bid at auction]
  Q -- no --> M[Make]
  B -- town runs short, local price rises --> Q
```

## Selling
**Pressure**, 0 to 1, is the larger of:
- **Storage**: 0 until stock (held and escrowed) reaches the higher of the sell target and `contracts.distressStoragePercent` (80%) of the storage cap, rising to 1 at the cap. Goods it has no room for are worth nothing to keep.
- **Cash**: how short of money it is, 0 at its money buy target ([[Economy/Reserves|Reserves]]) rising to 1 with none, or 1 when it wants money for research. The bundled kits start with 500 to 1,500 emeralds against a buy target of 100, so this is quiet until research costs money.

**Selling floor** = `own cost x (1 - pressure)`, never below `contracts.minSellPrice`. A town that cannot make the good has a floor of `minSellPrice`.

The asking price is worked out as before (5% above market with little excess to 40% below with full storage, [[Trade/Trade Overview|Trade]]), with cash pressure counting like excess storage, so a town short of money opens lower at once. Then it is lowered by `contracts.relistPriceDrop` (10%) for each unsold auction of that resource since its last sale, never below the floor.

A sale resets the drop. The count is saved with the town. The relist pause (`contracts.relistMaxFailures`, `relistPauseMinutes`) still applies.

## Buying
**Refill time** = the gap to its buy target / its net refill rate, in in-game hours. The net rate is what its unlocked recipes could make per hour within the work units it makes (up to `max_batches`), minus what it uses. A recipe short of a material counts nothing. A town that cannot out-make its use never refills.

**Urgency** = `refill time / economy.refillHours` (6), at most 1: 0 at the buy target, small when short but quick to refill, 1 when slow or never. A good wanted for research is fully urgent.

**Market budget** = the lot's value times `contracts.maxBidMultiplier` (`wantedBidMultiplier` for wanted goods), at most half its emeralds, after the courier fee.

**Most it pays** = `max(own cost, own cost + (market budget - own cost) x urgency)`, never more than it can spend. A town that cannot make the good pays up to its market budget.

- **The asking price is the least a bid may be.** A town that cannot pay the asking total plus the courier fee does not bid.
- **Short** (below its buy target) or wanting it for research: it bids if a bid fits between the ask and its most.
- **Make or buy**: below its sell target, it also bids when the asking total is less than its own cost of making the lot.
- Above its sell target it never buys.

```mermaid
flowchart TD
  A[Auction of a good] --> B{Stock above sell target?}
  B -- yes --> X[No bid]
  B -- no --> C{Short or wanted?}
  C -- no --> D{Ask cheaper than making it here?}
  D -- no --> X
  D -- yes --> E[Bid]
  C -- yes --> E
  E --> U[Most = own cost raised towards market budget by urgency]
  U --> F{A bid between the ask and the most?}
  F -- no --> X
  F -- yes --> G[Bid: need sets the opening, raises stay under the most]
```

## Wanted: materials a stalled recipe lacks
Every 100 ticks a town works out its **wanted resources**: the costs of the research it would pick next, and (economy step 4) each material a stalled recipe lacks that the town cannot make faster than it uses (its net refill rate is 0 or less). Work units, town stats and goods its own production out-makes are left out; those stalls end by themselves. The amount wanted is its stock minus the larger of one batch's need and its buy target.

A wanted good is fully urgent: the town bids for it even above its buy target, up to its market budget (`contracts.wantedBidMultiplier`). This catches a recipe whose batch needs more than the buy target, which would otherwise wait forever. `production.wantStalledInputs` (true) switches it off. The report's `stalls.material_share` is the time recipes spent short of a material, summed over recipes.

## Settings
| Setting | Default | Meaning |
|---|---|---|
| `economy.wage` | 0.1 | emeralds a work unit is worth while labour is idle; the wage floor |
| `economy.maxWage` | 10 | highest shadow wage |
| `economy.wageSmoothing` | 0.1 | share of the gap to the margin the wage closes each step |
| `contracts.relistPriceDrop` | 0.1 | share the asking price falls per unsold auction since the last sale |
| `economy.refillHours` | 6 | refill hours at which a shortfall is fully urgent |
| `economy.urgencyBuying` | true | false keeps own cost as a hard bid limit |
| `economy.distressSelling` | true | false keeps own cost as a hard selling floor |
| `production.wantStalledInputs` | true | materials stalled recipes lack join the wanted resources |
| `contracts.distressStoragePercent` | 80 | percent of the storage cap (or the sell target, if higher) where storage pressure starts |

## In the production test
The report fails a run when a town asks below the floor or bids above the most it worked out itself (`prices_within_limits`), or an auction is won below its asking price (`winning_bids_meet_ask`). It records `contracts.distress_sales` (asks below own cost), `contracts.urgent_bids` (bids above own cost), `labour.wage_mean` and `labour.wu_at_cap_share_mean`.

## With idle labour
Before economy step 6b idle labour was worth the 0.1 floor, so a town's own cost of anything it could make was low and it made everything itself. Now idle labour is worth a share of its best recipe, so goods its land makes badly cost more than buying them, and it buys them.
