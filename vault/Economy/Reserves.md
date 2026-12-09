---
tags:
  - economy
  - trade
---
# Reserves

**TL;DR**: A town judges how much of a resource it has by how long it lasts, not by how full its store is. Its **reserve** is stock divided by what it uses per in-game hour. It bids below a buy target, may sell above a sell target, and stops listing a resource for a while after several auctions in a row find no buyer.

## Measures
- **Use per hour** — The steady consumption of the town's unlocked recipes (food upkeep, sawmill wood, ...) as the production screen shows it, in in-game hours at the default pace: one hour is `production.dailyTickInterval / 24` ticks (50 seconds with the bundled 20-minute day). Research costs are one-off and are not use.
- **Reserve** — Stock / use per hour, in hours. A resource held but not used has an endless reserve.
- **Net rate** — Made per hour minus used per hour. A town only sells a resource whose stock is not running down.

## Targets
| Target | Used resource | Resource the town does not use |
|---|---|---|
| Buy target | `use per hour x economy.reserveBuyHours` (48) | `economy.reserveFloorLow` (100) |
| Sell target | `use per hour x economy.reserveSellHours` (120) | `economy.reserveFloorHigh` (300) |

Both stay within `economy.reserveMaxCapPercent` (90%) of the storage cap, and the buy target never sits above the sell target.

## Where they are used
- **Bidding** — A town bids for a resource below its buy target, or one it wants ([[Trade/Trade Overview|Trade]]).
- **Selling** — It lists stock above its sell target while the net rate is not negative, down to halfway between the two targets.
- **Town prices** — The town's price factor is 1.0 between the buy and sell targets, rising to 1.5 at empty and falling to 0.5 at the cap.
- **Need happiness** — Each need of `needs.csv` gives its best tier's happiness once the town holds the buy target of that tier's resource, proportionally less below it ([[Economy/Needs|Needs]]).
- **Recipe conditions** — `reserve:<resource>>Nh` passes while the reserve is above N hours (`productions.csv`, [[Config/Config Overview|Config]]). `min` and `excess` in a condition mean the buy and sell targets. Bundled: the sawmill runs while more than 24 hours of wood are held (`reserve:wood>24h`).

## Relist pause
An auction that ends with no bid counts as unsold. After `contracts.relistMaxFailures` (3) unsold auctions of one resource in a row, the town stops listing it for `contracts.relistPauseMinutes` (20), doubling the pause on consecutive unsold pauses (`1x -> 2x -> 4x -> 8x -> 16x`). Any sale resets the count and backoff. Counts and pauses are saved with the town. 0 failures turns the pause off.

## Treasury
Money is not in the shared store: a full treasury never makes the research AI buy `storage_cap_all`. Only `storage_cap_money` raises the money cap.
