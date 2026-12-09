---
tags:
  - overview
  - config
---
# Config Overview

**TL;DR**: The settings a server owner or player would change live in one file (`businesscraft.toml`) that is created automatically on first run, reloads live, together with the CSV files, while the game is running, and feeds every major system — economy rates, town rules, tourist limits, contract timings, and feature toggles.

## Systems in this area
- **Configuration Loading** — Every option in `businesscraft.toml` has a built-in default so a missing or broken file never crashes the game. List-style settings (milestone rewards, town names) fall back safely when malformed, and edits to it or to a CSV file reload live without a restart (see [Reload](#reload-and-validate)). Whole numbers are accepted wherever a decimal is expected; `economy.metersPerEmerald` and `production.dailyTickInterval` must be positive or their defaults are used. A reload publishes new read-only copies of the CSV data and milestone rewards instead of editing the ones in use. The file watcher stops when a dedicated server or the game client shuts down.
- **Domain settings** — Code reads settings from nine plain-Java holders: `GeneralConfig` (town founding, names, timezone, player messages), `PlatformConfig`, `TouristConfig` (including vehicles), `EconomyConfig` (fares, market, milestones, trading, payment board), `ContractConfig`, `ProductionConfig` (including the event log), `ResearchConfig`, `NetworkConfig` and `VisualizationConfig` (including Jade). `ConfigLoader` is only the TOML adapter: a load fills fresh holders and publishes them together, so a key deleted from the file returns to its default, a wrongly typed value falls back with a warning, and an unreadable file leaves the settings in force. Internal technical values are Java constants next to the code that uses them.
- **Town Centre recipe** — `general.craftableTownInterface = false` removes the Town Centre crafting recipe (a datapack condition on both loaders, applied at the next `/reload` or restart) and makes placed Town Centres nearly indestructible in survival.
- **CSV Config Files & Data Parsing** — Seven editable game-data files (`items.csv`, `productions.csv`, `needs.csv`, `upgrades.csv`, `biomes.csv`, `kits.csv`, `tourist_trades.csv`) are installed from the mod jar on first run and never overwritten. One typed loader checks each file's header and column count, and every problem of a load, including rejected `businesscraft.toml` values, goes into one validation report, as an error (something was skipped or cannot work) or a warning (loaded with a fallback or a likely mistake).
- **Subsystem Toggles** — Turning off trading, contracts, research, or production in settings gates those systems on the server: player trade/contract actions are refused, towns stop building research shopping lists, and new towns skip production stock and advanced research unlocks — while still keeping the basic settlement unlock so tourism works. Bundled defaults: `production.enabled`, `research.enabled`, `contracts.enabled` and `trading.enabled` are `true`. With trading on, `trading.maxPaymentPerTrade` caps one sale's payment; the daily emerald budget per player per town is not configurable ([[Trade/Trade Overview|Trade]]).

## CSV format
- **Header check** — A file whose first line is not the current header loads nothing; the error names the file to delete so the bundled default is written again. There is no migration.
- **`items.csv`** — `item_id,display_name,mc_item_id,equivalents,base_price`. `mc_item_id` is one item. `equivalents` is a `;` list of item ids, `#item_tags` (each optionally weighted with `=<decimal or a/b fraction>`, e.g. `minecraft:iron_block=9;minecraft:iron_nugget=1/9`), and `@food:<min>..<max>` food-score ranges (min inclusive, max exclusive, either end optional; score = nutrition + 2 x nutrition x saturation modifier; harmful food is skipped; a range match is worth its score over the row's item; an id or tag wins over a range). `base_price` is the emeralds one unit is worth before trading moves it; blank (or not above 0) derives it from `productions.csv` ([[Economy/Economy Overview|Economy]]). Later columns may be left off. The `money` row is the mod's currency: its `mc_item_id` (default `minecraft:emerald`) is what fares, courier rewards and trades pay in and what every price label names, so a modpack swaps currency by editing that one line. Town treasuries stay in the `money` ledger either way.
- **`productions.csv`** — `prod_id,display_name,base_cycle_time_minutes,inputs,conditions,outputs,group,max_batches`. `max_batches` (blank = 1) is how many batches a cycle may run; above 1 the town's labour allocator chooses ([[Economy/Labour|Labour]]). `inputs` and `outputs` are `resource:amount` (inputs are consumed). `group` (optional) names the recipe's group for `input:#group` and `output:#group` effects; the bundled groups are upkeep, growth, tourism, labour, farming, woodcutting, mining, cooking, crafting and civic. `conditions` are `target>value` (also `<`, `>=`, `<=`, `=`), `surplus:<resource>` or `reserve:<resource>>Nh` (more than N in-game hours of stock at the town's use, [[Economy/Reserves|Reserves]]). Alternatives joined by `|` (`surplus:food|reserve:food>24h`) pass when any of them does; the `;`-separated conditions must all pass. A value is a number, `N%` (of the cap), `min` (the buy target), `excess` (the sell target), `pop_cap` or `N%pop_cap`.
- **`needs.csv`** — `need_id,display_name,min_pop,cycle_minutes,tiers,unmet`: what villagers use up, each tier `resource:amount=happiness`, best first; `unmet` is `starve` or blank. See [[Economy/Needs|Needs]].
- **`upgrades.csv` effects** — `stat:<name>:<number>` adds to a town stat, `unlock:<recipe>` turns a recipe on, `grant:<node>` raises another node by one level, `speed:<recipe>:<number>` adds recipe speed (which also unlocks it; a warning is raised if no prerequisite has the matching `unlock:`), `input:<recipe|#group|*>:<resource|*>:<factor>` and `output:...` multiply what recipes use or make (compounding per level). Percent values are rejected. `prereq_nodes` may include `biome:<biome id or #tag>` ([[Economy/Biomes and Kits|Biomes and Kits]]).
- **`upgrades.csv` repeat** — Empty means one-shot. Otherwise `max=<count|infinite>`, with optional `cost=` and `benefit=` multipliers, for example `max=5;cost=1.2`.
- **`biomes.csv`** — `biome_ids,display_name,effects`: what the land does to towns in those biomes (`input:`, `output:`, `stat:`, `speed:`; no `unlock:` or `grant:`). `biome_ids` takes biome ids, `#biome_tags` or `*`; every matching row applies. A line starting with a `#namespace:path` tag is data; other lines starting with `#` are comments. See [[Economy/Biomes and Kits|Biomes and Kits]].
- **`kits.csv`** — `kit_id,kit_name,description,biome_ids,weight,starting_nodes,starting_values`: the starting kits (the bundled forest kits use `#minecraft:is_forest` and `#minecraft:is_taiga`). A kit with weight 0 is never chosen.
- **`tourist_trades.csv`** — `list,deal_id,cost_item,cost_count,result_item,result_count,min_level`. `list` is `type:<tourist type id>` or `look:<look id>`; the bundled file's header comments name every id. A look with rows replaces its type's deals. `min_level` is the rank 1 to 5; counts run from 1 to the item's stack size. The Travel Ticket is added first and is not listed, so a list holds at most 30 rows. See [[Tourists/Tourists Overview]].
- **Bad cells** — A bad token in `inputs`, `conditions`, `outputs`, `repeat`, `required_items` or `effects` skips that whole row, so nothing runs with a condition or cost silently missing.

## Reload and validate
- **File watching** — `businesscraft.toml` and all seven CSV files are watched together. A burst of writes, to one file or several, reloads everything once after 250 ms of quiet. Deleting a CSV writes the bundled default again and loads it. A reload runs on the server thread while a world is loaded.
- **What a reload changes** — Settings and CSV data are replaced, and every loaded town's upgrade modifiers (caps, speeds, unlocks, border bonus) are recalculated from its node levels. Node levels, stock and flat bonuses stay, including a biome kit's starting values, which apply only when a town is founded. A node removed from `upgrades.csv` stops applying until its row returns. A border grown by editing `upgrades.csv` is not checked against neighbouring towns (the same as after a restart).
- **`/bc validate`** — Prints the validation report of the config in force: a summary, then errors and warnings. It changes nothing.
- **`/bc reload`** — Reloads now, says how many towns were recalculated and prints the new report. An unreadable `businesscraft.toml` is reported as an error and the previous settings stay, while the CSV files are still read.
- **Access** — Both commands need `network.adminPermissionLevel` (default 2). A player sees at most 15 issues; the server console and log show all.
- **Scope** — A reload affects the server's files. Datapack content (tourist looks, tags) is reloaded by vanilla `/reload`.

## How it connects
Settings are read from the domain holders by the systems they tune — tourist lifespans and rank distance thresholds (`tourists.levelDistances`), learned-route and ride-on behaviour (`tourists.auto*`), the destination town's arrival bonus (`tourists.arrivalReward`: `treasury`, `happiness` or `none`, default `treasury`; `tourists.arrivalRewardSize`: 0 to 100, default 10, see [[Economy/Economy Overview]]), town naming, starting radius and placement spacing (`general.defaultBorderRadius`), payment rates, market price movement, milestone rewards, contract timings and bidding limits (`[contracts]`), platform limits (`platforms.maxSearchRadius`, `platforms.maxPerTown`, `platforms.minSeparation`), vehicle toggles (`[vehicles]`), production thresholds, pace dials (`production.speedMultiplier`, `research.speedMultiplier`), food upkeep and starvation (`production.minPopForUpkeep`, `production.starvationPopulationLoss`), research speed floor (`research.minSpeedModifier`), payment board size and expiry (`[payment]`), notification range and boundary messages (`[player]`), outline duration and render distance (`[visualization]`), Jade tooltips (`[jade]`), interaction reach and admin permission level (`[network]`), the production event log (`[debug]`) and the display timezone. Changes apply immediately after a reload. For copy-pasteable CSV/TOML modpack examples, see [[Guides/Configuring the Economy|Configuring the Economy]].

## Removed keys
These were internal tuning or unused and are no longer read; a line left in an existing file is ignored.

| Removed key | Fixed value |
|---|---|
| `economy.currencyItem` | The `money` row of `items.csv` |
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
| `economy.estimatedPricePerEffort` | removed; unpriced resources use half an emerald per recipe minute |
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
