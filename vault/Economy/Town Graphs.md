---
tags:
  - economy
  - trade
  - ui
---
# Town Graphs

**TL;DR**: The server samples every town's stats, stock and market prices every `general.historySampleSeconds` (60 real seconds by default), keeps each line at three resolutions (every sample, hourly, daily) for about 90 real days, and sends a line only to players who have the graph screen open.

## Opening the graphs
| From | Button | Opens on |
|---|---|---|
| Town Centre, Overview tab | **Graphs** | Stats |
| Town Centre, Resources tab | **Graphs** | Stock |
| Trade window | **Market** | Prices |

The graph screen has three tabs: **Stats**, **Stock** and **Prices**. Prices is greyed out when `trading.enabled` is false; Stats and Stock always work. Back `<` and Esc return to where you came from.

Range buttons show the last `1h`, `6h`, `1d`, `7d`, `30d` or `All`. Times are real play time: X-axis and hover labels read `now`, `-15m`, `-3h`, `-2d`. A closed world's time does not count, so there are no gaps for time the server was off.

**Other Towns** adds every other town's line for the same metric. Your own town is marked `★ <name>` in the legend and tooltip.

## What is graphed
| Tab | Id | Line | Unit |
|---|---|---|---|
| Stats | `stat:money` | Town Treasury: held + escrowed currency | currency |
| Stats | `stat:population` | Population | count |
| Stats | `stat:tourists` | Tourists waiting in town | count |
| Stats | `stat:arrivals` | Total tourists ever arrived | count |
| Stats | `stat:happiness` | Happiness, 0–100 | % |
| Stats | `stat:border` | Border radius | m |
| Stats | `stat:wu` | Work units | WU |
| Stats | `stat:research_speed` | Research speed (100% = normal) | % |
| Stock | `stock:<id>` | Held + escrowed units of each `items.csv` resource except the currency | count |
| Prices | `price:<id>` | The town's mid price (before the 125% buy / 75% sell spread), plus the global price index as a second line | currency |

A stock line starts the first time the town holds some of that resource, so resources a town never had take no space. The Stock list shows resources the town holds now or has history for.

## Sampling and storage
- **One clock:** `GraphHistoryService.tick` runs on every overworld tick from `TownManager.tick()` and takes a sample when `general.historySampleSeconds × 20` ticks have passed (`GraphHistorySampler`). It does not depend on the market, so stats and stock are recorded with trading off or nothing listed. Changing the setting with `/bc reload` keeps existing history.
- **Three tiers per line** (`TieredHistoryBuffer`):

| Tier | Slots | Holds | Covers at 60 s |
|---|---|---|---|
| Fine | 180 | every sample | 3 hours |
| Hourly | 168 | last value of each real hour | 7 days |
| Daily | 90 | last value of each real day | 90 days |

  A line is read oldest first as daily points older than the hourly tier, then hourly points older than the fine tier, then every fine point: at most 438 points.
- **Where it lives:** `GraphHistory` holds global lines (prices) and per-town lines, saved with the market in `MarketSavedData` under `graphHistory`. Prices keep positive values only; stats and stock keep zeros.
- **Size:** at most about 160 KB per town with every line full (about 30 lines × 438 points × 12 bytes).
- **Cleanup:** a town's lines are removed when the town is deleted and pruned against live towns on each sample. Everything is cleared on server stop (`WorldStateReset`), so worlds never share history.
- **Updating:** history saved by versions before the graph rework is not read; graphs start fresh.

## Network
History goes only to players with the graph screen open:
1. **Open:** `MarketGraphRequestPacket(OPEN, townPos, category, window)`. The server checks reach and loaded chunk (`LoadedTownAccess.getIfLoadedInReach`), the town, and a rate limit of 12 requests per second (`MarketGraphSessionManager`), then sends `MarketGraphCatalogPacket` (every metric with its tab, icon, unit and flags) and `MarketGraphSeriesPacket` for the opening tab's first metric.
2. **Select or change range:** `MarketGraphRequestPacket(SELECT, townPos, metricId, window)`. The id is checked against `TownGraphMetrics.find` (prices need trading on). The reply holds only the visible window (at most 438 points per line, up to 64 other towns).
3. **Live and close:** each new sample pushes the newest point of the viewed metric. Closing the screen sends `CLOSE`; `ClientMarketGraphCache` clears on disconnect.

## Related
- [[Economy/Economy Overview|Economy Overview]]
- [[Trade/Trade Overview|Trade Overview]]
- [[Core/Core Overview|Core Overview]]
