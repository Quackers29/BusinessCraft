---
tags:
  - overview
  - config
---
# Config Overview

**TL;DR**: The settings a server owner or player would change live in one file (`businesscraft.toml`) that is created automatically on first run, reloads live while the game is running, and feeds every major system — economy rates, town rules, tourist limits, contract timings, and feature toggles.

## Systems in this area
- **Configuration Loading** — Every option in `businesscraft.toml` has a built-in default so a missing or broken file never crashes the game. List-style settings (milestone rewards, town names) fall back safely when malformed, and edits to the file reload live without a restart: a burst of writes reloads once, after 250 ms of quiet. Whole numbers are accepted wherever a decimal is expected; `economy.metersPerEmerald` and `production.dailyTickInterval` must be positive or their defaults are used. A reload publishes new read-only copies of the CSV data and milestone rewards instead of editing the ones in use. The file watcher stops when a dedicated server or the game client shuts down.
- **Domain settings** — Code reads settings from nine plain-Java holders: `GeneralConfig` (town founding, names, timezone, player messages), `PlatformConfig`, `TouristConfig` (including vehicles), `EconomyConfig` (fares, market, milestones, trading, payment board), `ContractConfig`, `ProductionConfig` (including the event log), `ResearchConfig`, `NetworkConfig` and `VisualizationConfig` (including Jade). `ConfigLoader` is only the TOML adapter: a load fills fresh holders and publishes them together, so a key deleted from the file returns to its default, a wrongly typed value falls back with a warning, and an unreadable file leaves the settings in force. Internal technical values are Java constants next to the code that uses them.
- **Town Centre recipe** — `general.craftableTownInterface = false` removes the Town Centre crafting recipe (a datapack condition on both loaders, applied at the next `/reload` or restart) and makes placed Town Centres nearly indestructible in survival.
- **CSV Config Files & Data Parsing** — Five editable game-data files (`items.csv`, `productions.csv`, `upgrades.csv`, `biomes.csv`, `tourist_trades.csv`) are installed from the mod jar on first run and never overwritten. One typed loader checks each file's header and column count, and every problem of a load goes into one validation report, as an error (something was skipped or cannot work) or a warning (loaded with a fallback or a likely mistake).
- **Subsystem Toggles** — Turning off trading, contracts, research, or production in settings gates those systems on the server: player trade/contract actions are refused, towns stop building research shopping lists, and new towns skip production stock and advanced research unlocks — while still keeping the basic settlement unlock so tourism works.

## CSV format
- **Header check** — A file whose first line is not the current header loads nothing; the error names the file to delete so the bundled default is written again. There is no migration.
- **`items.csv`** — `item_id,display_name,mc_item_id,equivalents,base_price`. `mc_item_id` is one item. `equivalents` is a `;` list of item ids and `#item_tags`. Later columns may be left off.
- **`productions.csv`** — `prod_id,display_name,base_cycle_time_minutes,inputs,conditions,outputs`. `inputs` and `outputs` are `resource:amount` (inputs are consumed). `conditions` are `target>value` (also `<`, `>=`, `<=`, `=`) or `surplus:<resource>`; a value is a number, `N%` (of the cap), `min`, `excess`, `pop_cap` or `N%pop_cap`.
- **`upgrades.csv` effects** — `stat:<name>:<number>` adds to a town stat, `unlock:<recipe>` turns a recipe on, `grant:<node>` raises another node by one level, `speed:<recipe>:<number>` adds recipe speed (which also unlocks it; a warning is raised if no prerequisite has the matching `unlock:`). Percent values are rejected.
- **`upgrades.csv` repeat** — Empty means one-shot. Otherwise `max=<count|infinite>`, with optional `cost=` and `benefit=` multipliers, for example `max=5;cost=1.2`.
- **`biomes.csv`** — `biome_ids` takes biome ids, `#biome_tags` (the bundled forest kits use `#minecraft:is_forest`) or `*`. A line starting with a `#namespace:path` tag is data; other lines starting with `#` are comments. A kit with weight 0 is never chosen.
- **`tourist_trades.csv`** — `list,deal_id,cost_item,cost_count,result_item,result_count,min_level`. `list` is `type:<tourist type id>` or `look:<look id>`; the bundled file's header comments name every id. A look with rows replaces its type's deals. `min_level` is the rank 1 to 5; counts run from 1 to the item's stack size. The Travel Ticket is added first and is not listed, so a list holds at most 30 rows. See [[Tourists/Tourists Overview]].
- **Reload** — The CSV files are read when the settings file loads or hot-reloads. Editing a CSV alone does not trigger a reload yet.
- **Bad cells** — A bad token in `inputs`, `conditions`, `outputs`, `repeat`, `required_items` or `effects` skips that whole row, so nothing runs with a condition or cost silently missing.

## How it connects
<<<<<<< HEAD
Settings are read from the domain holders by the systems they tune — tourist lifespans and rank distance thresholds (`tourists.levelDistances`), learned-route and ride-on behaviour (`tourists.auto*`), town naming, starting radius and placement spacing (`general.defaultBorderRadius`), payment rates, market price movement, milestone rewards, contract timings and bidding limits (`[contracts]`), platform limits (`platforms.maxSearchRadius`, `platforms.maxPerTown`, `platforms.minSeparation`), vehicle toggles (`[vehicles]`), production thresholds, research speed floor (`research.minSpeedModifier`), payment board size and expiry (`[payment]`), notification range and boundary messages (`[player]`), outline duration and render distance (`[visualization]`), Jade tooltips (`[jade]`), interaction reach and admin permission level (`[network]`), the production event log (`[debug]`) and the display timezone. Changes apply immediately after a reload.

## Removed keys
These were internal tuning or unused and are no longer read; a line left in an existing file is ignored.

| Removed key | Fixed value |
|---|---|
| `general.configReloadDebounceMillis` | `250` |
| `general.maxVisitHistory` | `50` |
| `platforms.radiusStep` | `1` |
| `platforms.radiusStepFast` | `5` |
| `platforms.inactiveNoticeRadius` | `32.0` |
| `platforms.screenRefreshTicks` | `40` |
| `vehicles.minecartStopThreshold` | `0.001` |
| `vehicles.positionRetentionSeconds` | `60` |
| `vehicles.maxTrackedVehicles` | `256` |
| `tourists.arrivalDwellTicks` | `40` |
| `tourists.arrivalStillThreshold` | `0.001` |
| `tourists.autoPruneFloor` | `0.05` |
| `tourists.autoMaxLearnedTowns` | `12` |
| `tourists.autoMinScoreForLearning` | `2.0` |
| `tourists.autoExpiryPenalty` | `1.0` |
| `tourists.autoFadeTripMultiplier` | `2.0` |
| `tourists.autoRideOnDistanceBonusScale` | `0.35` |
| `tourists.autoRideOnDistanceReferenceBlocks` | `500.0` |
| `tourists.autoRideOnSkipPenalty` | `0.12` |
| `tourists.autoRideOnMaxStayChance` | `0.92` |
| `tourists.autoPassReachWeight` | `0.35` |
| `tourists.visitBufferTimeoutMillis` | `1000` |
| `tourists.spawnAttempts` | `3` |
| `tourists.movementThreshold` | `2.0` |
| `tourists.positionUpdateTicks` | `40` |
| `tourists.stationaryThreshold` | `0.5` |
| `tourists.speedThreshold` | `0.5` |
| `tourists.speedReactionCooldownTicks` | `100` |
| `economy.marketMinPrice` | `0.0001` |
| `economy.estimatedPricePerEffort` | `20.0` (fixed; the estimate it feeds has no reader) |
| `contracts.courierPickupMargin` | `10` |
| `contracts.pageSize` | `20` |
| `contracts.historyLimit` | `50` |
| `contracts.maxStoredHistory` | `500` |
| `contracts.visibleBids` | `2` |
| `contracts.checkIntervalTicks` | `100` |
| `contracts.minBidIncrement` | `1.0` |
| `contracts.minBidIncrementShare` | `0.1` |
| `contracts.maxQuantity` | `10000000` |
| `contracts.minUnitPrice` | `0.01` |
| `contracts.maxUnitPrice` | `1000000.0` |
| `player.playerTracking` | `true` (removed; `player.townBoundaryMessages` alone controls boundary messages) |
| `player.boundaryMessageCooldownMillis` | `2000` |
| `player.trackingIntervalTicks` | `10` |
| `player.minMoveDistance` | `4.0` |
| `visualization.maxActive` | `50` |
| `visualization.boundarySyncIntervalMillis` | `2000` |
| `visualization.townSearchRadius` | `128` |
| `research.wantsIntervalTicks` | `100` |
| `research.aiCheckIntervalTicks` | `200` |
| `jade.maxLearnedRoutesInTooltip` | `3` |
| `debug.overlayRefreshTicks` | `20` |
| `debug.overlayScrollStep` | `15` |
| `network.maxTownNameLength` | `30` |
| `network.maxPlatformNameLength` | `32` (removed; nothing read it) |
| `network.maxPacketStringLength` | `128` |
| `network.maxContractPageSize` | `100` |
| `network.maxContractPageIndex` | `10000` |
| `network.maxStorageSlotIndex` | `64` |
| `network.maxItemTransferCount` | `64` |
| `network.slotSyncIntervalTicks` | `10` |
| `network.maxBidAmount` | `1000000.0` |
| `network.townInterfaceSyncRadius` | `64.0` |
