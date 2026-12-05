---
tags:
  - economy
  - trade
  - ui
---
# Market Price History

**TL;DR**: The server records one price snapshot per in-game hour for the last 7 in-game days (168 samples) — globally in `GlobalMarket` and per town in `MarketPriceHistory` — and streams selected item series on demand to players viewing the Market graph screen.

## Sampling cadence & retention
- **Interval:** 1 in-game hour = `GlobalMarket.SAMPLE_INTERVAL_TICKS` (`1,000` server game ticks, derived from 24,000 ticks per in-game day). Because it uses server game time, sleeping and `/time` do not shift or skip samples.
- **Retention:** 7 in-game days = `GlobalMarket.MAX_SAMPLES` (`168` samples per series).
- **Single tick hook:** `GlobalMarket.advanceTo(gameTime)` runs once per overworld tick from `TownManager.tick()`. Whenever it crosses an hourly bucket and appends a global `PriceSample`, it returns `true` and `MarketHistoryService.onGlobalSample(overworld, gameTime)` immediately records the matching per-town samples at the exact same timestamp. There is no second timer.
- **Listed items only:** Only resources where `GlobalMarket.isListed(resourceId)` is true (present in `items.csv` with a market or reference price, excluding the currency, the `money` resource) are sampled and shown in the catalog.

## What "town price index" means
Each town's series records `TownMarket.unitPrice(town, resourceId)` — the town's **mid price** for one unit of that resource **before** the player buy/sell spread (125% buy / 75% sell). That reflects the global price adjusted by where the town's current stock (including escrow) sits relative to its target range (`production.minStockPercent` to `production.excessStockPercent` of storage cap: 1.5x when empty, 1.0x inside range, 0.5x when full).

## Storage, persistence & lifecycle
- **Global series:** Owned by `GlobalMarket` (`List<PriceSample>`), read through `GlobalMarket.historyOf(resourceId)` and `GlobalMarket.latestHistoryOf(resourceId)` without duplicating storage. Saved under `"history"` in `MarketSavedData` / `MarketCodec`.
- **Per-town series:** Owned by `MarketPriceHistory`, using compact primitive `PriceHistoryBuffer` ring buffers (`long[] ticks`, `float[] prices`) per `(townId, resourceId)`. Saved alongside the global market under `"townHistory"` in `MarketCodec` (missing `"townHistory"` starts empty without throwing).
- **Bounded memory:** Town buffers are removed when a town is deleted (`TownManager.removeTown` / `clearAllTowns`) and pruned against live towns on hourly samples. Both `GlobalMarket.unload()` and `MarketPriceHistory.unload()` clear all in-memory history on server stop (`WorldStateReset.onServerStopped`) so worlds never leak history into each other.

## Network & security
History is sent only to players who currently have the Market screen open:
1. **Open:** Opening `MarketGraphScreen` from the trade window sends `MarketGraphRequestPacket(OPEN, townPos)`. The server checks `trading.enabled`, reach/loaded chunk (`LoadedTownAccess.getIfLoadedInReach`), town existence, and per-player rate limit (`MarketGraphSessionManager`: 12 requests/sec), opens a viewer session, and replies with `MarketGraphCatalogPacket` (all listed items + live global/town prices) followed by `MarketGraphSeriesPacket` for the first item.
2. **Select:** Clicking another item sends `MarketGraphRequestPacket(SELECT, townPos, resourceId)`. The server validates the item id against listed market resources and replies with `MarketGraphSeriesPacket` (delta-varlong timestamps + IEEE-754 floats, bounded to `168` samples per series).
3. **Live updates & close:** While a viewer session is open and the player remains online and in reach, new hourly samples push a 1-sample append `MarketGraphSeriesPacket` for the viewed item. Closing the screen (Back `<`, Esc, or forced close) sends `MarketGraphRequestPacket(CLOSE)` so no further packets are sent; `ClientMarketGraphCache` clears on disconnect via `ClientStateReset`.

## Related
- [[Economy/Economy Overview|Economy Overview]]
- [[Trade/Trade Overview|Trade Overview]]
- [[Core/Core Overview|Core Overview]]
