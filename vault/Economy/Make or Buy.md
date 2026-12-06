---
tags:
  - economy
  - trade
---
# Make or Buy

**TL;DR**: Every town knows what it costs **it** to make a good: its labour at its **shadow wage**, the money a recipe uses, and every material at its own cost of making it (or the market price when it cannot). It never sells below that cost and never bids above it. A town that holds enough but could buy a lot for less than making it bids anyway. Unsold lots are relisted a little cheaper each time, down to the seller's cost.

## Shadow wage
A work unit is worth what the town's last funded recipe adds per work unit: each production step the [[Economy/Labour|labour allocator]] gives labour to recipes in order of value per work unit, and the value of the last one that ran a batch is the **margin**. The shadow wage moves `economy.wageSmoothing` (10%) of the way towards the margin each step, within `economy.wage` (0.1) and `economy.maxWage` (10) emeralds per work unit.
- Work units sitting at their cap mean labour is idle: the wage moves towards the `economy.wage` floor.
- A step where nothing finished a cycle and labour is not idle leaves the wage where it is.
- The wage is saved with the town.

## Own cost
`own cost of one unit = (work units x shadow wage + money used + each material x its price) / units made`, for the cheapest unlocked recipe that makes it. Biome and research `input:`/`output:` factors are included ([[Economy/Biomes and Kits|Biomes and Kits]]). A material the town can make is priced at its own cost of making it, worked out through the recipe chain; one it cannot make, or a recipe loop, at the global market price. A town with no unlocked recipe for a good has no own cost for it.

## Selling
The asking price is worked out as before (5% above market with little excess to 40% below with full storage, [[Trade/Trade Overview|Trade]]), then:
- lowered by `contracts.relistPriceDrop` (10%) for each unsold auction of that resource since its last sale;
- never below the town's own cost of making a unit (the **seller floor**) or `contracts.minSellPrice`.

A sale resets the drop. The count is saved with the town. The relist pause (`contracts.relistMaxFailures`, `relistPauseMinutes`) still applies.

## Buying
- **The asking price is the least a bid may be.** A town that cannot pay the asking total plus the courier fee does not bid.
- **Its own cost is the most it bids.** The ceiling is its own cost of making the whole lot. A town that cannot make the good has no ceiling of its own, only its budget (`contracts.maxBidMultiplier` and half its emeralds).
- **Short** (below its buy target) or wanting it for research: it bids if a bid fits between the two.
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
  E --> F{A bid between the ask and own cost?}
  F -- no --> X
  F -- yes --> G[Bid: need sets the opening, raises stay under own cost]
```

## Settings
| Setting | Default | Meaning |
|---|---|---|
| `economy.wage` | 0.1 | emeralds a work unit is worth while labour is idle; the wage floor |
| `economy.maxWage` | 10 | highest shadow wage |
| `economy.wageSmoothing` | 0.1 | share of the gap to the margin the wage closes each step |
| `contracts.relistPriceDrop` | 0.1 | share the asking price falls per unsold auction since the last sale |

## In the production test
The report fails a run when a town asks less than its own cost or bids more than its own cost (`prices_within_own_cost`), or an auction is won below its asking price (`winning_bids_meet_ask`). It records `labour.wage_mean` and `labour.wu_at_cap_share_mean`.

## With idle labour
While a town's work units sit at their cap its wage is at the floor, so its own cost of anything it can make is low and it rarely buys that good. Trade comes from goods a town cannot make, and from towns whose labour is busy.
