---
tags:
  - overview
  - config
---
# Config Overview

**TL;DR**: All mod behavior is tuned from one settings file (`businesscraft.toml`) that is created automatically on first run, reloads live while the game is running, and feeds every major system — economy rates, town rules, tourist limits, contract timings, and feature toggles.

## Systems in this area
- **Configuration Loading** — Every option in `businesscraft.toml` has a built-in default so a missing or broken file never crashes the game. List-style settings (milestone rewards, town names) fall back safely when malformed, and edits to the file reload live without a restart: a burst of writes reloads once, after `general.configReloadDebounceMillis` of quiet. Whole numbers are accepted wherever a decimal is expected; `economy.metersPerEmerald` and `production.dailyTickInterval` must be positive or their defaults are used. A reload publishes new read-only copies of the CSV data and milestone rewards instead of editing the ones in use. The file watcher stops when a dedicated server or the game client shuts down.
- **Town Centre recipe** — `general.craftableTownInterface = false` removes the Town Centre crafting recipe (a datapack condition on both loaders, applied at the next `/reload` or restart) and makes placed Town Centres nearly indestructible in survival.
- **CSV Config Files & Data Parsing** — Four editable game-data files (`items.csv`, `productions.csv`, `upgrades.csv`, `biomes.csv`) are installed from the mod jar on first run and validated on load. Parsing is forgiving: malformed entries are skipped with a warning rather than breaking the whole file.
- **Subsystem Toggles** — Turning off trading, contracts, research, or production in settings gates those systems on the server: player trade/contract actions are refused, towns stop building research shopping lists, and new towns skip production stock and advanced research unlocks — while still keeping the basic settlement unlock so tourism works.

## How it connects
Settings are read directly by the systems they tune — tourist lifespans and rank distance thresholds (`tourists.levelDistances`), town naming, starting radius and placement spacing (`general.defaultBorderRadius`), arrival dwell (`tourists.arrivalDwellTicks`, `tourists.arrivalStillThreshold`), payment rates, milestone rewards, contract timings and paging (`contracts.pageSize`, `contracts.historyLimit`, `contracts.maxStoredHistory`, `contracts.visibleBids`), vehicle position memory (`vehicles.positionRetentionSeconds`, `vehicles.maxTrackedVehicles`), platform limits (`platforms.maxSearchRadius`, `platforms.radiusStep`, `platforms.radiusStepFast`), the Platform Interface screen refresh interval (`platforms.screenRefreshTicks`), the F4 debug overlay request interval and scroll step (`debug.overlayRefreshTicks`, `debug.overlayScrollStep`), optional Jade tooltips (`[jade]`), network interaction reach, admin permission level, string/paging/storage/bid limits and the input-slot sync interval (`[network]`, `slotSyncIntervalTicks`), the want recalculation interval (`research.wantsIntervalTicks`), the pending learned-route cap (`tourists.autoMaxPendingRouteEvents`), production thresholds, and the display timezone. Changes apply immediately after a reload.
