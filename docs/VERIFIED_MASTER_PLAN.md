# Verified Master Plan

Confirmed items move here (keeping their exact IDs and text) once Gareth verifies them one by one from [`docs/UNVERIFIED_MASTER_PLAN.md`](UNVERIFIED_MASTER_PLAN.md).

## Purpose & aims

_Verified by Gareth on 2 Dec 2026. In this plan, "transport" means any vehicle on a set route: rail, Create trains, boats, planes and air balloons on automated routes._

### Purpose

- **P1** BusinessCraft exists to give player-built transport networks (any vehicle on a set route: rail, Create trains, boats, planes, air balloons on automated routes) a living economic reason to exist.
- **P2** Moving passengers and goods across real world distance is the core value-creating act of the mod.
- **P3** Towns act as living economic nodes that attract tourists, produce goods, and trade so player-built infrastructure feels purposeful.
- **P4** The mod targets survival and multiplayer servers where building transport routes, stations, and logistics is the main player fantasy.

### Aims

- **P6** Let towns run their own production, research, upgrades, and sell contracts autonomously without requiring player micromanagement.
- **P7** By default the player is a transport operator and courier connecting towns, not a town mayor or manager. Later, a player can buy a town outright (with reputation or money) and become its mayor with control, and a config option can allow full player-only control.
- **P8** Make the full economy configurable by server owners and modpack authors via TOML settings and editable CSV data files.
- **P9** Maintain feature and behaviour parity across supported mod loaders from one shared common codebase.
- **P10** Keep every UI, tooltip, and status screen honest: no fake success states, hidden calculations, or misleading controls.

### Design pillars

- **P11** Server-authoritative architecture: the server owns all simulation, validation, and view-model formatting; the client renders views.
- **P12** Real-world geometry matters: fares, milestones, courier fees, and placement spacing derive from actual world distance and boundaries.
- **P13** A Town Centre block defines a town and placed Platform Interface blocks define its platforms. Towns are unowned by default, but config or later progression can allow player-owned towns. Platforms handle tourists now, and in future also handle resource input and output from transport, rather than everything going through the Town Centre.
- **P14** Tourists depend on player-provided transport (any vehicle on a set route) rather than walking between towns on foot.
- **P15** Limits that players or server owners would realistically want to change (caps, fares, intervals, costs) live in config. Internal technical values may stay hardcoded so the config does not get bloated.
- **P18** Optional mod integrations (Create, Jade) enhance play when present while the mod stays fully playable standalone.
- **P19** Consistent visual rules: `UiTheme` tokens, light green On / light red Off toggles, and clean tourist anatomy (no umbrella, parts in body regions, items in fist).

### Target player experience

- **P20** First session: place a Town Centre and Platform Interface, set up a transport route (a rail or Create line, boat, plane, air balloon, or any other vehicle on a set route), carry tourists, and claim emerald fares.
- **P21** Mid-game: expand a multi-town transport network of automated routes with AUTO route learning, recurring tourist contracts, and courier deliveries between autonomous towns.
- **P22** Late-game: chase town tiers and "First to City" prestige, climb player contribution leaderboards, and build transport companies.
- **P23** Server play: compete or cooperate on shared routes and world-discovered towns with predictable rules and low server overhead.

### What it is NOT

- **P26** Not a teleportation or magic fast-travel economy that bypasses physical vehicle travel in single-server play.

_IDs not shown were dropped during verification and are not part of the verified plan: P5, P16, P17, P24, P25, P27. The strikethrough history is in the unverified plan._

## Verified decisions

_Answered by Gareth on 2 Dec 2026._

- **Q1** The `:core` extraction and 1.21.1/NeoForge port (`M6`) comes right after the 0.9.0-beta, not after v1.0.
- **Q2** Do not choose a CSV format yet. Add a plan item (`M2.20`) to assess the typed format (conditions column and effect verbs) against the current cell syntax before the M2 retune.
- **Q3** Merge the existing notoriety ladder (`economy.notorietyDistances`, Wayside to Landmark) and the v1.0 prestige tiers into one unified dual-metric ladder topped by City (`M3.6`).
- **Q4** Decide where tourist trade deals live (Java versus a CSV or datapack) as part of the Q2 / `M2.20` CSV format assessment.
- **Q5** Do not ship a tourism-only beta. Hold the first public release (0.9.0-beta) until production, research and contracts are ready, which folds the M2 economy work into the beta.
- **Q6** If Create on Fabric does not match `CreateTrainAdapter`, add a Fabric adapter; do not document Create as Forge-only (`M1.6`).
- **Q7** Drop the `tourism:2` requirement from `pop_cap_upgrade` entirely (`M2.17`).
- **Q8** Once M4 worldgen ships, flip `general.craftableTownInterface` to false so discovery replaces crafting a Town Centre (`M4.9`).
- **Q9** Put live tourist flow lines and contract route lines in the world in v1.0 (`M5.12`).
- **Q10** Player town ownership and takeover is a wanted future direction, not a conflict with being a courier by default (`M7.8`, `M7.15`).
- **Q11** Keep GitHub Actions (`build.yml`) manual-only; do not run tests automatically on pull requests (`M6.8`).
- **Q12** The M5.1 translation sweep also covers server-built view-model tooltips.
- **Q13** Create-built boats, planes and air balloons are expected to work via Create seats if Create trains work; that needs in-game verification (`M7.16`, `M7.17`). Which non-Create vehicle mod to support first is to be decided later.
- **MA pre-beta scope (2 Dec 2026):** Nether and End towns are not planned; ignore the courier dimension issue for now. `MA.11` keeps only bid-pricing dedupe and the explicit courier-accept packet. Full contract polymorphism (`MA.12`) moves to the start of `M3`, before `M3.1`. Domain decoupling (`MA.5`, `MA.6`) and the UI framework collapse stay in full before 0.9 beta; the "too much" fallbacks are rejected.
- **M1, M2 and MA verification (3 Dec 2026):** Every `M1`, `M2` and `MA` item is verified, with amendments to `M1.4` (showcase check), `M1.9` (full README and store descriptions), `M2.8` (`farming_basic` costs WU, no food grant), `M2.16` (modular research priorities), `M2.19` (contract pricing and bidding overhaul) and `MA.15` (trading-screen overhaul). `M2.18` is dropped. `M2.1` and `M2.2` stay contingent on `M2.20` choosing the typed format. The verified wording is under **Verified items**.
- **M3, M4 and M5 verification (3 Dec 2026):** Every `M3`, `M4` and `M5` item is verified. Amendments: `M3.1` (towns bid on item auctions; players bid on tourist transport contracts), `M3.2` (the winning player picks the departure platform on acceptance), `M3.4` (configurable walk-on duration and a matching walk-off animation), `M3.8` (full player contract-lifecycle tracking; needs a design pass) and `M5.3` (repeat visitors with persistent history and XP; needs a design pass). `M3.5` is dropped. `M5.10` stays as written: production, research and contracts on at beta, trading off. The verified wording is under **Verified items**.

## Milestone order

_From Q5, Q1, and the 2 Dec 2026 MA scope decisions. IDs are not renumbered._

1. M1 leftover fixes, M2 economy work (including the CSV assessment), and pre-beta architecture items `MA.1`–`MA.11` and `MA.13`–`MA.20` (`MA.5`, `MA.6` and `MA.15` in full).
2. Publish 0.9.0-beta (M1.11) only after M2 and those pre-beta MA items are done.
3. M6 `:core` extraction and the 1.21.1/NeoForge port.
4. M3 starting with `MA.12`, then M4 and M5: v1.0 gameplay, worldgen, polish, and the v1.0.0 release on all four targets.
5. M7 v2.0 single-server economy depth.
6. M8 v3.0 federation MVP.

## Verified items

_Verified by Gareth on 3 Dec 2026. Where he changed an item, the amended wording is what is verified. `M3.8` and `M5.3` also need a design pass before they are built. `M6`–`M8` are still being checked._

### M1 - 0.9.0 leftover fixes and beta release

- **M1.1** Retire the no-op `TownOverviewSyncPacket`, `ClientHelper.updateTownOverviewData`, `OverviewSyncSchedule`, and `general.overviewRefreshTicks`. _(source: docs/V1_FOLLOWUP_PLAN.md Phase 5 note, serves P10)_
- **M1.2** Verify `fabric/src/main/resources/businesscraft.accesswidener` is unused and delete it if no Fabric class needs it. _(source: docs/V1_FOLLOWUP_PLAN.md Section 3, serves P9)_
- **M1.3** Fix `FabricRenderHelper` stage lookup and verify boundary/platform outlines render cleanly under Sodium/Iris on Fabric and Forge. _(source: docs/V1_FOLLOWUP_PLAN.md Section 3, serves P9)_
- **M1.4** Run the tourism-with-production-disabled check (including Oasis starting population 5) internally via the showcase functions, rather than as a manual in-game trace. _(source: tasks/todo.md Step 4, Gareth t229u)_ _Gareth 3 Dec: G1: the Oasis tourism-only check must pass on the slow defaults; it is the `tourism-oasis` testbed check._
- **M1.5** Complete a full survival singleplayer playtest on both Forge and Fabric `1.20.1` covering Town Centre, platforms, minecarts, and Payment Board. _(source: tasks/ROADMAP_v0.9.md, serves P9)_
- **M1.6** Run a live Create train boarding pass on Forge `1.20.1`, verify Create Fabric `1.20.1`, and add a Fabric-specific adapter if `CreateTrainAdapter`'s reflection signatures do not match. _(source: docs/V1_FOLLOWUP_PLAN.md Section 3, tasks/todo.md, Q6, serves P1, P18; see MA.18)_
- **M1.7** Get owner in-game visual sign-off on all 32 layered tourist looks, names, ranks, and Conductor's Clipboard overlay. _(source: tasks/todo.md, docs/TOURIST_MODELS.md, serves P19)_
- **M1.8** Profile live multiplayer tourist entity sync across chunk boundaries and server tick cost with 5+ towns and 50+ active tourists. _(source: docs/V1_FOLLOWUP_PLAN.md Section 3, tasks/toImprove.md, serves P23)_
- **M1.9** Rewrite `README.md` from scratch for GitHub, and write fresh Modrinth and CurseForge mod descriptions (including the beta save-compatibility caveat and the "tourists do not walk" quickstart note). _(source: tasks/ROADMAP_v0.9.md, Gareth t232u, serves P14)_
- **M1.10** Publish starter player wiki pages from `vault/` covering town founding, Platform Interfaces, AUTO routes, and Payment Board payouts. _(source: tasks/ROADMAP_v0.9.md)_
- **M1.11** After `M2` and pre-beta `MA` items (`MA.1`–`MA.11` and `MA.13`–`MA.20`) are complete, tag and publish `0.9.0-beta` Forge and Fabric JARs (tourism plus production, research and contracts) to Modrinth and CurseForge with GitHub Issues feedback links. _(source: tasks/ROADMAP_v0.9.md, Q5, serves P4)_

### M2 - Autonomous Economy Retune, Production UI & Town AI

- **M2.20** Before the CSV retune, assess the format options (typed format with a `conditions` column and explicit effect verbs versus the current cell syntax) and, as part of that assessment, decide whether `TouristTradeCatalog` deals stay in Java or move to a CSV or datapack. _(source: Q2, Q4)_ _Gareth 3 Dec: option B, but as CSV, not JSON: typed format (`M2.1`, `M2.2`), and tourist trade deals move to a flat `tourist_trades.csv` in a new pre-beta M2 item and PR after it (`M2.21`)._
- **M2.1** Add a separate `conditions` column to `productions.csv` and explicit effect verbs (`stat:`, `unlock:`, `speed:`, `grant:`) to `upgrades.csv` behind one typed loader. _(source: PR #40 Option D, serves P8)_ Contingent on the `M2.20` assessment choosing the typed format. _Gareth 3 Dec: confirmed (typed CSV, header check with a delete-to-regenerate error, no migration). Also `#tag` support (K2=A): an `equivalents` column in `items.csv` and `#biome_tag` entries in `biomes.csv`, fixing the planks grouping gap and the weight-0 biome crash._
- **M2.2** Replace positional `repeat` syntax in `upgrades.csv` with named parts (`max=`, `cost=`, `benefit=`) and expose one `ValidationReport`. _(source: PR #40 Option D, serves P8)_ Contingent on the `M2.20` assessment choosing the typed format. _Gareth 3 Dec: confirmed._
- **M2.21** Move the tourist trade deals out of Java into a flat config file `tourist_trades.csv` (`list,deal_id,cost_item,cost_count,result_item,result_count,min_level`; `list` is `type:<tourist type id>` or `look:<look id>`, and a look's rows replace its type's deals). The Travel Ticket stays in Java as the first row of every list. The server resolves the list and sends the rows in the trade menu open data. Reject unknown items, bad counts, unknown list ids and resolved lists over 31 rows, keep the profit-loop test on the bundled file, and bundle a default listing every deal and naming every tourist type and look id. Tourist looks stay datapack JSON. Pre-beta, after `M2.2`. _(source: M2.20 outcome, Gareth 3 Dec: new verified pre-beta item)_
- **M2.3** Add `/bc validate` and `/bc reload` admin commands gated by `network.adminPermissionLevel` to inspect warnings and reload configs live. _(source: PR #40 Option D, serves P8)_
- **M2.4** Watch the four CSV config files alongside `businesscraft.toml` and recalculate loaded towns' `activeModifiers` on hot-reload. _(source: PR #41 A6 remaining, serves P8)_ _Gareth 3 Dec: `tourist_trades.csv` (#76) hot-reloads too, so all five CSV files are watched._
- **M2.5** Preserve CSV row order across `ProductionRegistry`, `UpgradeRegistry`, and both view-models by switching `HashMap` to `LinkedHashMap`. _(source: PR #41 B5, serves P10)_
- **M2.6** Make `storage_cap_*` repeatable upgrades sum each level's capacity while all other repeatable upgrades keep current-level replace semantics. _(source: PR #47 decision 6, serves P8)_
- **M2.7** Retune `productions.csv`, `upgrades.csv`, `items.csv`, and `biomes.csv` to real-minute timings and PR #42 costs with zero cap-exceeding costs. _(source: PR #47 steps 1–2, serves P6, P8)_ _Gareth 3 Dec: G1 (own): assume very little player interaction; bundled timings are slow (an unattended town progresses over many in-game days), players and owners speed towns up, and an isolated town with no trade progresses steadily without deadlocking. E4: kit populations (5 to 8) sit just at or above `production.minPopForUpkeep` 5. PR-18 retunes `productions.csv` and `upgrades.csv`; `biomes.csv` starting values already fit the 2000 cap and `items.csv` is unchanged, with `base_price` values (E2) left to the contract pricing work (`M2.19`)._ _Gareth 3 Dec: G3=A (configurable): a destination town gets a small reward when tourists arrive, either a treasury cut scaled from the batch fare or a small happiness boost (`tourists.arrivalReward`, `tourists.arrivalRewardSize`). It stays small and is a bonus for connected towns only._
- **M2.8** Keep `basic_settlement`'s `farming_basic` chain, but require work units (WU) as an input instead of producing food for free. Do not add a one-off starting food grant. _(source: PR #47 decision 5, Gareth t237u, serves P6)_ _Gareth 3 Dec: `farming` takes a `wu` input and `farming_basic` costs `wu` (still granted by `basic_settlement`). So that no town can deadlock, `basic_settlement` also unlocks `work_unit_production` with a base `wu_cap`; `work_units` becomes a speed and cap upgrade, and work units fill up to the cap instead of stalling when one cycle would overshoot it (PR-18)._
- **M2.9** Add `production.speedMultiplier` and `research.speedMultiplier` global pace dials and expose starvation penalty in `businesscraft.toml`. _(source: PR #41 A5, PR #40 Option B rules, serves P8, P15)_ _Gareth 3 Dec: E4 (own): food upkeep applies only above a configurable minimum population (`production.minPopForUpkeep`, default 5); 0 population stays allowed (a minimum of 0 lets a town starve empty). G1: the dials are owner-facing and default to 1.0; bundled CSV numbers are retuned in PR-18._
- **M2.10** Subtract cycle time on recipe completion instead of zeroing progress overshoot, and fix stale "days" comments and bare recipe-ID literals. _(source: PR #41 B4 & F1 remaining, serves P11)_ _Gareth 3 Dec: with the 20-tick step (`MA.17`), overshoot carries into the next cycle; cycles shorter than a step complete several times per step, and blocked cycles are not banked._
- **M2.11** Fix `ProductionStatusViewModelBuilder` to display real per-recipe status, effective minutes/seconds, resolved expression amounts, and true rates per minute. _(source: PR #47 step 3, PR #41 C1, serves P10)_
- **M2.12** Fix `UpgradeStatusViewModelBuilder` to show per-level gains, human-readable unlock/speed text, and share `isRequirement()` with `TownUpgradeComponent.startResearch()`. _(source: PR #47 step 3, PR #41 C2, serves P10)_
- **M2.13** Pass `productionEnabled` and `researchEnabled` in view-models so disabled subsystems show one clear message instead of frozen 0% lists. _(source: PR #41 C3, serves P10)_
- **M2.14** Replace `"Idle - Select Research"` with `"Idle - waiting for resources"` and drop unused summary fields from `ProductionStatusViewModel`. _(source: PR #47 step 4, PR #41 C4, serves P7, P10)_
- **M2.15** Send Production and Upgrade view-models only to active town viewers, refreshing progress on a timer and keeping `aiScores` fresh during active research. _(source: PR #41 D1 & D2, serves P10, P11)_
- **M2.16** Replace the hardcoded food-and-storage-before-borders rule with a general, modular research priority system for `TownResearchAI` (which can express the food and storage caps before border expansion case). _(source: PR #47 step 5, Gareth t239u, serves P6)_ _Gareth 3 Dec: E3=A, but only simple code: rules such as "storage full" that cannot know what "food" is under custom config, very modular; no priority column; only a slight priority weight for the most used resource in the config files, not overdone._
- **M2.17** Drop the `tourism:2` requirement from `pop_cap_upgrade` entirely (do not keep it and skip it in the research AI). _(source: PR #47 step 5, Q7, serves P6)_ _Gareth 3 Dec: confirmed; the cost is wood only (PR-18)._
- **M2.19** Overhaul autonomous contract pricing and bidding in `TownContractComponent` (not a small fix), so sell contracts do not stall unbid when buyers lack emeralds and towns can price and bid reliably. _(source: PR #47 step 5, Gareth t239u, serves P6)_ _Gareth 3 Dec: E2=A: contract pricing uses the `base_price` column of `items.csv`, falling back to a recipe-effort price when blank; bids scale with what a town can afford; autonomous sell contracts start with small lots; snail mail consumes the courier fee; G1: most towns are unconnected, so contracts are a bonus and never required for progress._

_IDs not shown were dropped during verification and are not part of the verified plan: M2.18 (the research AI should not know about neighbouring town boundaries). The strikethrough history is in the unverified plan._

### MA - Pre-0.9-beta architecture

- **MA.1** Move `PlatformManager` (platform records, interface positions, paths, destination modes, and learned routes) from `TownInterfaceEntity` into `Town`/`TownSavedData` as the single source of truth, delete `PendingRouteEvents`, `catchUpRouteLearning`, and `level.getChunkAt()` force-loads, and serve unloaded towns in `RequestTownPlatformDataPacket`. _(source: ARCH_REVIEW.md issue 1, serves P11, P13; effort: 1.5–2 days; deps: none; enables MA.2, MA.3, M3.1–M3.3, M5.12, M6.3)_
- **MA.2** Drive tourist spawning, boarding, and arrival checks from loaded platform chunks (via `PlatformInterfaceEntity` or a level-scoped platform service reading `Town`) instead of the Town Centre chunk, and retire `PlatformInterfaceEntity`'s 40-tick `refreshLink()` polling. _(source: ARCH_REVIEW.md issue 1, serves P13, P23; effort: 1–2 days; deps: MA.1; relates to M1.8)_
- **MA.3** Add an idempotent deferred town-founding and platform-linking hook independent of block `setPlacedBy()` so towns and platforms can register cleanly outside player placement. _(source: ARCH_REVIEW.md issue 1, serves P11, P13; effort: 0.5–1 day; deps: MA.1; enables M4.3–M4.6)_
- **MA.4** Remove Forge `1.20.1` `LazyOptional`/`Capability` methods from `api/ItemHandlerHelper`, expose vanilla `WorldlyContainer`/`Container` from `TownInterfaceEntity` with loader-only capability/storage registration (deleting `ForgeTownInterfaceEntity` and no-op `FabricTownInterfaceEntity`), and replace `RenderHelper`'s per-frame reflection with a typed render-context record. _(source: ARCH_REVIEW.md issue 2 & bloat list, serves P9, P11; effort: 1–2 days; deps: none; pairs with M1.3, unblocks M6.5)_
- **MA.5** Isolate the 42 `new ResourceLocation(...)` calls (18 files) and 36 `1.20.1` `ItemStack` NBT calls (19 files) in `common` behind two thin version-shim utilities ahead of `1.21.1`. _(source: ARCH_REVIEW.md issue 2, serves P9; effort: 1–1.5 days; deps: none; prepares M6.6)_
- **MA.6** Introduce pure-Java `ResourceId` and `BlockCoord` value types, decouple the 26 domain files importing `Item`/`Items`, extract NBT codecs (`TownCodec`, `ContractCodec`, etc.) out of domain classes, and split `ConfigLoader`'s 143 `static volatile` fields from NightConfig by domain so domain logic extracts cleanly to `:core`. _(source: ARCH_REVIEW.md issue 2 & bloat list, serves P9, P11; effort: 5–8 days; deps: MA.1, MA.7; overlaps M6.2, M6.3)_ Gareth 3 Dec: K1=A. While splitting `ConfigLoader`, internal technical tuning keys and dead keys leave `businesscraft.toml` and become Java constants, keeping about 60–75 owner-facing keys (economy pace keys stay); no migration.
- **MA.7** Key town economy stock, escrow, and wants by logical resource ID instead of raw `Item`, converting physical `ItemStack`s via `ResourceType.getUnitValue(item)` at I/O boundaries (Town Centre slot, `TradeMenu`, courier cargo) to fix `spruce_log`-escrowed / `oak_log`-refunded corruption. _(source: ARCH_REVIEW.md issue 3, serves P6, P11; effort: 1.5–2 days; deps: none; land before/with M2.7–M2.19 and M5.10; enables MA.6, M6.3, M7.13)_
- **MA.8** Extract a dedicated `TownStockService` out of `TownTradingComponent` with uniform storage-cap enforcement across production, research, contracts, and town AI, removing the unused virtual `stocks` cap split and `float`-to-`int` truncation. _(source: ARCH_REVIEW.md issue 3, serves P6, P11; effort: 0.5–1 day; deps: MA.7; aligns with M2.6)_
- **MA.9** Delete dead `ContractSyncPacket` and unread `ContractBoardMenu.contracts`, remove the redundant `setChanged()` call defeating `SyncCoalescer` in `TownInterfaceEntity.processResourcesInSlot()` and duplicate `sendBlockUpdated()` calls in `BufferStoragePacket`/`TradeResourcePacket`, and trim `TownInterfaceEntity.getUpdateTag()`, dead `ClientSyncHelper`/`TownDataCache` fields (`visitHistory`, `communalStorage`, `personalStorage`), and the unused `ContainerDataHelper` menu-sync path (plus `M1.1`). _(source: ARCH_REVIEW.md issue 4 & bloat list, serves P10, P11, P23; effort: 1–1.5 days; deps: M1.1; supports M1.8, trims M6.6)_
- **MA.10** Scope remaining ViewModel broadcasts (`Resource`, `TownInterface`, `Trading`) to active town viewers (alongside `M2.15` for Production/Upgrade) and carry explicit numeric fields in ViewModels so `TownDataCacheManager` and `TownInterfaceMenu` stop parsing formatted display strings. _(source: ARCH_REVIEW.md issue 4, serves P10, P11, P23; effort: 1–1.5 days; deps: M2.15; unblocks M5.1/Q12, supports M1.8)_
- **MA.11** Deduplicate bid-pricing math between `scanForBids()` and `processPendingBids()` in `TownContractComponent`, and replace `BidContractPacket`'s `amount == 0f` courier-accept overload with an explicit courier-accept packet. The Overworld-anchor courier dimension check is deferred: Nether and End towns are not planned, so it is not needed while towns are overworld-only. _(source: ARCH_REVIEW.md issue 5, Gareth t231u, serves P6, P11; effort: 0.5–1 day; deps: MA.7; needed before M5.10/0.9.0-beta; aligns with M2.19)_
- **MA.12** Extract a polymorphic `Contract` / `ContractHandler<T>` lifecycle (settlement, expiry, cancellation/refund, delivery progress, ViewModel projection) out of `ContractBoard`'s 9 `instanceof SellContract` branches. _(source: ARCH_REVIEW.md issue 5, Gareth t231u, serves P11; effort: 1.5–2 days; deps: MA.11, MA.7; do at the start of M3, before M3.1; enables M3.1–M3.3, M7.2, M7.4)_
- **MA.13** Move notoriety/prestige tier computation (out of `OverviewTab`/`TownDetailScreen` reading local `ConfigLoader.notorietyDistances`) and resource-icon resolution (out of `ContractBoardScreen`/`BCModalInventoryScreen` reading local `ResourceRegistry`) into server-built ViewModels. _(source: ARCH_REVIEW.md issue 6, serves P8, P10, P11; effort: 0.5–1 day; deps: MA.10; needed before 0.9.0-beta and M3.6)_
- **MA.14** Retire redundant `BCTheme` and `TownInterfaceTheme` wrappers onto `UiTheme` and split the 1,627-LOC `TownMapModal` into projection/state, renderer, and input handler. _(source: ARCH_REVIEW.md issue 6 & bloat list, serves P19; effort: 1.5–2 days; deps: MA.1; prepares M5.12 and M6.6)_
- **MA.15** Collapse the 14 `TownInterfaceScreen` micro-managers, freeze and begin retiring the `BCComponent` retained-mode widget tree (`ui/components/`) and redundant `ui/grid/` duplication onto one standard screen pattern, and overhaul the trading screen (`BCModalInventoryScreen` / the trading UI) (do not prune or retire it). _(source: ARCH_REVIEW.md issue 6 & bloat list, Gareth t242u, serves P19; effort: 5–8 days, of which about 2–4 days is the trading overhaul; deps: MA.14; reduces M6.6 port surface)_ _Gareth 3 Dec: U1=B, the trading screen is a buy/sell screen on the global price index with per-player daily limits. Implemented in PR-25: sell the input stack or buy from town stock at the `GlobalMarket` price (sales round down, purchases up); `trading.dailyLimitPerPlayer` (default 20, 0 = no limit) counts each sale or purchase per player per in-game day (server game time / 24000, so sleeping and `/time` do not reset it); `trading.enabled` stays `false` by default._
- **MA.16** Stop `TownUpgradeComponent.tick()` from calling `town.markSaveNeeded()` every tick (including while idle), dirtying only on state transitions or a coarse active-research interval, and give `Town` a direct dirty callback to `TownSavedData` instead of scanning `TownManager.getAllInstances()`. _(source: ARCH_REVIEW.md issue 7, serves P23; effort: 0.5 day; deps: none; must precede M5.10/0.9.0-beta and M1.8)_
- **MA.17** Step `TownProductionComponent` and `TownUpgradeComponent` on a coarse cadence (for example every 20 ticks), cache `surplus:` rates once per production step, and maintain an indexed in-transit resource map on `ContractBoard` instead of scanning all contracts every tick. _(source: ARCH_REVIEW.md issue 7, serves P6, P23; effort: 1–1.5 days; deps: MA.7, MA.16; must precede M5.10/0.9.0-beta, M1.8, and M4; aligns with M2.10)_
- **MA.18** Introduce a `VehicleBoardingAdapter` registry (Minecart, vanilla Boat, and Create seated contraptions widened beyond `create:carriage_contraption` so Create-built boats, planes, and air balloons can work via seats, pending `M7.17` in-game verification), caching `MethodHandle`s, isolating Forge/Fabric Create signature differences (`M1.6`), and retiring `ITouristHelper`'s redundant scoreboard string-tag mirror and empty loader stubs. _(source: ARCH_REVIEW.md issue 8 & bloat list, serves P1, P9, P14, P18; effort: 1–2 days; deps: none; coordinates with MA.2; supports M1.6, M3.4, M7.2, M7.3, M7.16, M7.17)_
- **MA.19** Delete the unused `TownService`, `TownValidationService`, `Result`, and `BCError` wrappers (~1,121 LOC) with `Town`'s `@Deprecated` forwarding methods, dead-for-gameplay `Town` fields/NBT (`personalStorage`, `biomeNamespace`, `happinessModifier`, `addToCommunalStorage`), and unused `TownInterfaceEntity` remnants (`visitingPopulation`, `lastPositions`, `searchBounds`, `getBreadCount`, `getContainer`, `formatVec3`). _(source: ARCH_REVIEW.md bloat list, serves P11; effort: 0.5–1 day; deps: MA.1, MA.9; cleans domain classes ahead of M6.2–M6.3)_
- **MA.20** Exclude `common/.../debug/production/` telemetry (8 files, 914 LOC) from release JARs (like `common/src/showcase/`) and replace `TownBufferManager`'s 10-tick polling shadow copy with direct `SlotBasedStorage` wrapping (removing the unused `SlotBasedStorage#createItemHandler` / `createStorageWrapper` dead code). _(source: ARCH_REVIEW.md issue 7 & bloat list, serves P23; effort: 0.5–1 day; deps: MA.4; supports M1.8)_

_Pre-beta `MA` effort is now about 25–40.5 days (`MA.1`–`MA.11` and `MA.13`–`MA.20`). That is 2–4 days more than the previous 23–36.5 day estimate, because `MA.15` includes a trading-screen overhaul. `MA.12` (1.5–2 days) stays at the start of `M3`._

### M3 - v1.0 Gameplay: Tourist Transport Contracts & Prestige

- **MA.12** Already verified: extract a polymorphic `Contract` / `ContractHandler<T>` lifecycle at the start of `M3`, before `M3.1`. The full item is listed under MA.
- **M3.1** Add a Tourist Transport Contract type to `ContractBoard`. Towns bid on item auctions; players bid on tourist transport contracts (the player then makes the delivery). _(source: tasks/ROADMAP_v1.md Pillar 1, Gareth t247u, serves P2, P7; do after MA.12)_
- **M3.2** When a player accepts a Tourist Transport Contract they have won, they pick the departure Platform Interface block (the issuing town does not name it). _(source: tasks/ROADMAP_v1.md Pillar 1, Gareth t247u, serves P13)_
- **M3.3** Support recurring Tourist Transport Contracts where the player configures repeat cadence to run regular passenger services. _(source: tasks/ROADMAP_v1.md Pillar 1, serves P21)_
- **M3.4** Add a tourist walk-toward-seat animation before boarding any supported vehicle (minecart, Create seat, boat, and so on), with a configurable duration (about 1 second by default), and a matching walk-off animation when unboarding, while keeping tourists unable to walk between towns. _(source: tasks/ROADMAP_v1.md Pillar 1, Gareth t247u, serves P14)_
- **M3.6** Merge the existing `economy.notorietyDistances` ladder (`Wayside`..`Landmark`) and the v1.0 prestige tiers into one unified dual-metric ladder (tourist count and cumulative distance) topped by City. _(source: tasks/ROADMAP_v1.md Pillar 2, Q3, serves P15, P22)_
- **M3.7** Track and announce the server-wide "First to City" milestone when a town first reaches the maximum configured tier. _(source: tasks/ROADMAP_v1.md Pillar 2, serves P22, P23)_
- **M3.8** Design and implement a full player tracking system covering the contract lifecycle (bids, acceptance, pickup, transport, hand-in and payout), plus per-town counts, distance and revenue, shown on the leaderboard screens. This needs a dedicated design and plan pass before it is built. _(source: tasks/ROADMAP_v1.md Pillar 2, Gareth t248u, serves P22)_ **[NEEDS DESIGN]**
- **M3.9** Add a configurable secondary player milestone for cumulative contracted tourist deliveries completed across all towns. _(source: tasks/ROADMAP_v1.md Pillar 2, serves P22)_
- **M3.10** Rebalance Tourist Transport Contract payouts against passive tourist fares using headless simulations and playtesting. _(source: tasks/ROADMAP_v1.md Supporting work, serves P2)_
- **M3.11** Add unit tests and updated `vault/` notes for every new contract and prestige rule via the Test + Docs Loop. _(source: tasks/ROADMAP_v1.md, tasks/test_doc_loop.md, serves P11)_

_IDs not shown were dropped during verification and are not part of the verified plan: M3.5 (client-side tourist name-tag colouring by destination town). The strikethrough history is in the unverified plan._

### M4 - v1.0 World Discovery: Town Interface World Generation

- **M4.1** Add `enableTownInterfaceWorldgen` (default `true`), `townInterfaceWorldgenVillages` (default `true`), `townInterfaceWorldgenRandom` (default `false`), and random rarity settings to `businesscraft.toml`. _(source: tasks/v1_worldgen.md, serves P8, P15)_
- **M4.2** Add a platform-agnostic structure registration abstraction in `api/` with Forge and Fabric implementations keeping `common` loader-free. _(source: tasks/v1_worldgen.md, serves P9)_
- **M4.3** Author town-square structure templates containing a centred Town Centre and placed Platform Interface block(s) under `data/businesscraft/worldgen/`. _(source: tasks/v1_worldgen.md, serves P13)_
- **M4.4** Implement Villages mode by injecting the town-square jigsaw piece into vanilla village template pools on newly generated chunks only. _(source: tasks/v1_worldgen.md, serves P23)_
- **M4.5** Implement optional Random mode via `random_spread` plus a lightweight custom `StructurePlacement` enforcing live `TownBoundaryService` spacing. _(source: tasks/v1_worldgen.md, serves P12)_
- **M4.6** Route worldgen town founding through the standard registration, biome-kit, and naming pipeline, merging `townNames` entries (`a-b`, `a-b-c`) when the pool exhausts. _(source: tasks/v1_worldgen.md, serves P11, P13)_
- **M4.7** Add a `DebugConfig` flag and logging for worldgen town placement attempts, rejections, and chunk-generation timing. _(source: tasks/v1_worldgen.md, serves P23)_
- **M4.8** Verify all four mode combinations (off, villages, random, both) across default/superflat/modded-worldgen worlds on Forge and Fabric. _(source: tasks/v1_worldgen.md, serves P9)_
- **M4.9** When worldgen ships, flip `general.craftableTownInterface` to `false` by default so discovery replaces crafting a Town Centre. _(source: tasks/v1_worldgen.md, Q8, serves P13)_

### M5 - v1.0 Polish, Localization, Testing & Release

- **M5.1** Migrate hardcoded `Component.literal` UI, notification, contract-lore, chat strings (~142 occurrences), and server-built view-model tooltips (key-based payloads) to `Component.translatable` keys in `en_us.json`. _(source: tasks/ROADMAP_v1.md Localization, Q12, serves P10)_
- **M5.2** Resolve actual courier player usernames from UUIDs in `ContractDetailViewModelBuilder` instead of showing truncated UUIDs. _(source: tasks/ROADMAP_v1.md Supporting work, serves P10)_
- **M5.3** Treat repeat visitors as a major feature: returning tourists keep a persistent visit history and XP, and that feeds Town Overview stats (average tourist distance, total tourism revenue, and repeat-visitor counts). This needs a dedicated design and plan pass before it is built. _(source: tasks/ROADMAP_v1.md Supporting work, Gareth t250u, serves P10)_ **[NEEDS DESIGN]**
- **M5.4** Add subtle vanilla arrival particles and sound cues on tourist payout and contract delivery without adding extra chat spam. _(source: tasks/ROADMAP_v1.md Supporting work, serves P20)_
- **M5.5** Add optional configurable first-delivery and tourist-volume milestone types alongside existing distance milestones. _(source: tasks/ROADMAP_v1.md Supporting work, serves P8, P20)_
- **M5.6** Add a `/bc help` / version command and display the mod version in the F4 town debug overlay. _(source: tasks/toImprove.md item 8, serves P10)_
- **M5.7** Add an automated save/reload smoke check verifying `DestinationMode`, `learnedRoutes`, contracts, and prestige survive a server restart. _(source: test_review.md improvement 5, serves P11)_
- **M5.8** Add a survival-mode loop check to the showcase testbed (craft/place Town Centre, minecart boarding, payment arrival). _(source: test_review.md improvement 6)_
- **M5.9** Add a multiplayer smoke stage where a distant client sends town/platform packets beyond reach and asserts server rejection. _(source: test_review.md improvement 4, serves P11)_
- **M5.10** Flip `production.enabled`, `research.enabled`, and `contracts.enabled` defaults to `true` for the `0.9.0-beta` (with `M2`), while keeping `trading.enabled = false`. _(source: tasks/ROADMAP_v1.md, vault/Town/Decisions/Town Centre and Platform Decisions.md, Q5, serves P6)_ This default flip now belongs with the beta, not the later `v1.0` release; the ID stays in `M5`. _Gareth 3 Dec: `production.enabled = true`, `research.enabled = true`, `contracts.enabled = true`, `trading.enabled = false`. U1=B (this part only): with trading disabled the Trade button is greyed out, not hidden, with the tooltip "Trading is disabled in config"; the full buy/sell screen is separate (PR-25). Toggles stay light green On / light red Off._
- **M5.11** Complete multiplayer playtests on all four targets, update `README.md`, `CHANGELOG.md`, and `vault/` wiki, and publish `v1.0.0` for `1.20.1` Forge/Fabric and `1.21.1` NeoForge/Fabric. _(source: tasks/ROADMAP_v1.md, Q1, serves P4, P9)_
- **M5.12** Add live visual tourist flow lines and contract route lines in the world for `v1.0`. _(source: tasks/ROADMAP_v1.md Supporting work, Q9, serves P10, P21)_
