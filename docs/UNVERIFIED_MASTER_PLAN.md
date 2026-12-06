# Unverified Master Plan

> **UNVERIFIED DOCUMENT — AI REVIEW DRAFT**
> Written by an AI review (Gemini Neon high) from `origin/main` at `0.9.0-alpha19`. Every item in this document—including the entire **Purpose & aims** section—is **unverified**. Gareth reviews and confirms items one by one; confirmed items move (keeping their IDs and text) to [`docs/VERIFIED_MASTER_PLAN.md`](VERIFIED_MASTER_PLAN.md).
>
> **Verification progress:** the **Purpose & aims** section (P items) has been reviewed by Gareth and is now in [`docs/VERIFIED_MASTER_PLAN.md`](VERIFIED_MASTER_PLAN.md). Each P item below is marked **VERIFIED**, **AMENDED** or **DROPPED**. All **Open questions** (Q1–Q13) have been answered (2 Dec 2026); answers are in [`docs/VERIFIED_MASTER_PLAN.md`](VERIFIED_MASTER_PLAN.md) under **Verified decisions**, and each Q item below is marked **ANSWERED**. Milestone items whose meaning changed are flagged **[meaning changed — re-check]**. On 3 Dec 2026 Gareth verified every `M1`, `M2`, `MA`, `M3`, `M4` and `M5` item (with amendments on `M1.4`, `M1.9`, `M2.8`, `M2.16`, `M2.19`, `MA.15`, `M3.1`, `M3.2`, `M3.4`, `M3.8` and `M5.3`, and `M2.18` and `M3.5` dropped; `M3.8` and `M5.3` need a design pass). Those items, and the earlier Purpose, Q and MA-scope decisions, are in [`docs/VERIFIED_MASTER_PLAN.md`](VERIFIED_MASTER_PLAN.md). The remaining `M6`–`M8` and D items are still unverified.

**Baseline:** `main` commit `3d876222`, version `0.9.0-alpha19` (Minecraft `1.20.1`, Forge + Fabric).

---

## Purpose & aims

> _Reviewed by Gareth on 2 Dec 2026. **VERIFIED** = confirmed as written; **AMENDED** = confirmed in the amended wording shown; **DROPPED** = removed (strikethrough text kept for the ID history). Transport means any vehicle on a set route (rail, Create trains, boats, planes, air balloons on automated routes), not only rail._

### Purpose

- **P1** BusinessCraft exists to give player-built transport networks (any vehicle on a set route: rail, Create trains, boats, planes, air balloons on automated routes) a living economic reason to exist. **[VERIFIED, transport wording generalised]**
- **P2** Moving passengers and goods across real world distance is the core value-creating act of the mod. **[VERIFIED]**
- **P3** Towns act as living economic nodes that attract tourists, produce goods, and trade so player-built infrastructure feels purposeful. **[VERIFIED]**
- **P4** The mod targets survival and multiplayer servers where building transport routes, stations, and logistics is the main player fantasy. **[VERIFIED]**

### Aims

- **P5** ~~Deliver an immediately understandable tourism transport loop within a player's first 10 to 15 minutes.~~ **[DROPPED]** No time-frame requirement. Getting tourism sorted first is planning order only, not a stated aim. The first public beta now also includes the `M2` economy (Q5).
- **P6** Let towns run their own production, research, upgrades, and sell contracts autonomously without requiring player micromanagement. **[VERIFIED]**
- **P7** By default the player is a transport operator and courier connecting towns, not a town mayor or manager. Later, a player can buy a town outright (with reputation or money) and become its mayor with control, and a config option can allow full player-only control. **[AMENDED]**
- **P8** Make the full economy configurable by server owners and modpack authors via TOML settings and editable CSV data files. **[VERIFIED]**
- **P9** Maintain feature and behaviour parity across supported mod loaders from one shared common codebase. **[VERIFIED]**
- **P10** Keep every UI, tooltip, and status screen honest: no fake success states, hidden calculations, or misleading controls. **[VERIFIED]**

### Design pillars

- **P11** Server-authoritative architecture: the server owns all simulation, validation, and view-model formatting; the client renders views. **[VERIFIED]**
- **P12** Real-world geometry matters: fares, milestones, courier fees, and placement spacing derive from actual world distance and boundaries. **[VERIFIED]**
- **P13** A Town Centre block defines a town and placed Platform Interface blocks define its platforms. Towns are unowned by default, but config or later progression can allow player-owned towns. Platforms handle tourists now, and in future also handle resource input and output from transport, rather than everything going through the Town Centre. **[AMENDED]**
- **P14** Tourists depend on player-provided transport (any vehicle on a set route) rather than walking between towns on foot. **[VERIFIED, transport wording generalised]**
- **P15** Limits that players or server owners would realistically want to change (caps, fares, intervals, costs) live in config. Internal technical values may stay hardcoded so the config does not get bloated. **[AMENDED]**
- **P16** ~~Research costs are paid exclusively from a town's own stored stock, never from player inventories.~~ **[DROPPED]** Limits future development.
- **P17** ~~Pre-alpha discipline: ship clean designs without legacy compatibility shims or old-world migration code until save guarantees are declared.~~ **[DROPPED]** Limits future development. (The pre-alpha no-legacy rule still applies as a working rule in the project instructions; it is just not a product purpose.)
- **P18** Optional mod integrations (Create, Jade) enhance play when present while the mod stays fully playable standalone. **[VERIFIED]**
- **P19** Consistent visual rules: `UiTheme` tokens, light green On / light red Off toggles, and clean tourist anatomy (no umbrella, parts in body regions, items in fist). **[VERIFIED]**

### Target player experience

- **P20** First session: place a Town Centre and Platform Interface, set up a transport route (a rail or Create line, boat, plane, air balloon, or any other vehicle on a set route), carry tourists, and claim emerald fares. **[VERIFIED, any-vehicle wording]**
- **P21** Mid-game: expand a multi-town transport network of automated routes with AUTO route learning, recurring tourist contracts, and courier deliveries between autonomous towns. **[VERIFIED, transport wording generalised]**
- **P22** Late-game: chase town tiers and "First to City" prestige, climb player contribution leaderboards, and build transport companies. **[VERIFIED]**
- **P23** Server play: compete or cooperate on shared routes and world-discovered towns with predictable rules and low server overhead. **[VERIFIED]**

### What it is NOT

> _Gareth: no "what it is NOT" limits, so later development stays open. Only P26 stays._

- **P24** ~~Not a city-builder or colonist micro-management mod like MineColonies where players assign jobs or construct town buildings.~~ **[DROPPED]** No limits for later development (see D9: revisit, not ruled out).
- **P25** ~~Not a player-driven tech tree where players click to choose or manually fund town research.~~ **[DROPPED]** No limits for later development (see D1: revisit, not ruled out).
- **P26** Not a teleportation or magic fast-travel economy that bypasses physical vehicle travel in single-server play. **[VERIFIED]**
- **P27** ~~Not a mod requiring an in-game manual or custom in-game config editor UI.~~ **[DROPPED]** Gareth wants an in-game manual later (M7.14, was D7); a config editor is "maybe later, unlikely" (D5).

---

## Vision

BusinessCraft turns player-built transport routes (rail and Create trains today; boats, planes and air balloons on automated routes too) into a living transport economy. Hold the first public `0.9.0-beta` until tourism plus production, research, contracts, town AI, and pre-beta architectural fixes are genuinely ready at real-minute speeds (`M1` leftovers, `M2`, and `MA`). Right after that beta, extract `:core`, adopt Stonecutter, and port to `1.21.1` NeoForge/Fabric (`M6`). Then complete `v1.0` with Tourist Transport Contracts, a single prestige ladder topped by City, worldgen, polish and release (`M3`–`M5`), followed by `v2.0` single-server depth (reputation, VIPs, companies, player town ownership) and an achievable `v3.0` federation MVP.

---

## Current state

`0.9.0-alpha19` (`3d876222`) has completed both the v1.0 Stabilisation Plan (PRs #49–#54) and all 7 phases of `docs/V1_FOLLOWUP_PLAN.md` (PRs #56–#62). The `1.20.1` Forge and Fabric builds share one unified 48-packet network table (`CommonPackets.ALL`), server-authoritative view-models, centralized `ServerPacketGuards`/`MenuGuards`, `UiTheme` toggle colors, 32 layered tourist looks, AUTO multi-stop destination learning, optional Jade and Create adapters, and an isolated dev showcase/multiplayer-smoke harness.

### Codebase metrics (verified at `3d876222`)

| Module / Slice | Files | Lines | Tests / Count |
|---|---:|---:|---|
| `common/src/main/java` | 367 | 62,554 | Core game logic (Forge + Fabric shared) |
| `common/src/showcase/java` | 39 | 6,872 | Dev-only harness (excluded from release JARs) |
| `common/src/test/java` | 185 | 26,598 | 1,365 `@Test` / `@ParameterizedTest` methods |
| `forge/src/main/java` | 24 | 1,820 | Forge `1.20.1` loader shim |
| `forge/src/test/java` | 5 | 208 | 10 unit test methods |
| `fabric/src/main/java` | 30 | 2,033 | Fabric `1.20.1` loader shim |
| `fabric/src/test/java` | 6 | 311 | 12 unit test methods |
| Network packets (`CommonPackets.ALL`) | — | — | 48 concrete packets (27 C2S, 21 S2C) |
| Config (`businesscraft.toml` + CSVs) | 5 | — | 140 TOML keys; 6 items, 9 recipes, 12 upgrades, 9 biome kits |
| Tourist looks & vault docs | 32 + 11 | — | 32 JSON looks (index 5 retired); 11 vault notes |

### Just finished (already merged — not repeated below)

- Data loss, hopper buffer dup, contract escrow, tourist trade NBT, and Forge crash fixes (Phase 1, PR #56).
- Server-authoritative `TradeMenu`, menu `stillValid` guards, command permissions, config validation, and atomic registry snapshots (Phase 2, PR #57).
- Forge/Fabric parity, persistence `markDirty`/`setChanged`, fractional recipe remainders, `wu` upgrade costs, and server-stop static resets (Phase 3, PR #58).
- Unloaded-chunk `isLoaded` guards, `PendingRouteEvents`, platform mode sync, viewer-scoped buffer broadcasts, and hot-path caching (Phase 4, PR #59).
- Externalized ~50 hardcoded limits to TOML, removed 4 unused keys, pruned 7 unsent packets, and deleted pre-alpha migration shims (Phase 5, PR #61).
- Light green/red toggle palette, Overview rename refresh, `PlatformInterfaceScreen` server snapshot, Contract Board pagination, and client state resets (Phase 6, PR #60).
- `:forge:test` + `:fabric:test`, deterministic clocks, `tools/` script fixes, JAR `LICENSE`, and documentation sync (Phase 7, PR #62).

### Known leftovers and active gaps

- **Phase 5 follow-up:** `TownOverviewSyncPacket` is still sent by `TownInterfaceMenu` while `TownDataCacheManager.updateOverviewData` is an empty no-op.
- **`V1_FOLLOWUP_PLAN.md` Section 3 (Unverified):** Create Fabric 1.20.1 runtime compatibility, `FabricRenderHelper` stage handling under shaders, unused `businesscraft.accesswidener`, live MP chunk-crossing/scale profile, and `TouristTradeCatalog` externalization.
- **PR #47 + PR #41 production leftovers:** Bundled CSVs still use debug speeds (0.01–0.6 min) and cap-exceeding costs; `ProductionStatusViewModelBuilder` still divides minutes by 1440 and ignores conditions/expressions; `UpgradeStatusViewModelBuilder` still prints `"Idle - Select Research"` and cumulative totals; storage cap upgrades do not stack; town AI lacks food/cap/pop-cap-softlock/unbid-sell guards.
- **Alpha22 architecture review (new, unverified):** A Gemini Neon high architecture review of `0.9.0-alpha22` (`ca790cf1`) identified 8 structural issues (Platform/Town split-brain, `1.20.1`/Forge domain coupling, split economy keys and escrow corruption, five overlapping client-sync pipelines, `SellContract`-only `ContractBoard`, UI size and client-authority leaks, per-tick save thrash and production hot paths, hardcoded vehicle boarding) plus bloat cleanup, now listed as `MA.1`–`MA.20`. On 3 Dec 2026 Gareth verified the `M1`, `M2` and `MA` items (see [`docs/VERIFIED_MASTER_PLAN.md`](VERIFIED_MASTER_PLAN.md)).
- **0.9 release gate:** The first public `0.9.0-beta` waits until production, research and contracts (`M2`) and pre-beta architecture fixes (`MA`) are ready, plus manual SP/Create/MP playtests, owner sign-off on the 32 tourist looks, and Modrinth/CurseForge listings. The `:core` / `1.21.1` port (`M6`) follows immediately after the beta.

---

## Milestones

> **Sequencing rationale (updated 2 Dec 2026, Q5, Q1, alpha22 architecture review, and Gareth t231u):** Do not ship a tourism-only beta. Finish leftover `M1` fixes, the `M2` economy work, and the pre-beta `MA` architecture fixes (`MA.1`–`MA.11` and `MA.13`–`MA.20`, including `MA.5`, `MA.6` and `MA.15` in full), landing `MA.7`–`MA.8` logical economy keys before or alongside `M2`, and `MA.16`–`MA.17` save-thrash/hot-path fixes before flipping production/research/contracts on in `M5.10`. Then publish `0.9.0-beta` (`M1.11`). Immediately after that beta, do the `:core` extraction and `1.21.1`/NeoForge port (`M6`). Then start `M3` with `MA.12` (contract polymorphism) before `M3.1`, and build the rest of `v1.0` (`M3`–`M5`), then `v2.0` (`M7`) and `v3.0` (`M8`). Milestone headings keep `MA` next to `M1`/`M2` and `M1`–`M8` in ID order so IDs are easy to find; `MA.12` is listed under `M3`. Follow the execution order list, not the heading order.
>
> **Milestone order (execution):**
> 1. `M1` leftover fixes (except publishing), `M2` economy retune, UI and town AI (including the CSV-format assessment `M2.20`), and pre-0.9-beta architecture fixes (`MA.1`–`MA.11` and `MA.13`–`MA.20`).
> 2. Publish `0.9.0-beta` (`M1.11`) only after `M2` and those pre-beta `MA` items are done.
> 3. `M6` `:core` extraction, Stonecutter, and the `1.21.1` NeoForge/Fabric port.
> 4. `M3` starting with `MA.12` (contract polymorphism), then Tourist Transport Contracts and the unified prestige ladder, `M4` worldgen, `M5` polish and `v1.0.0` release (on all four loader targets).
> 5. `M7` `v2.0` single-server economy depth.
> 6. `M8` `v3.0` federation MVP.

### M1 - 0.9.0 leftover fixes and beta release  **[VERIFIED]**

**Goal:** Clear the tiny post-Phase-7 code leftovers and complete manual verification on `1.20.1` Forge and Fabric. Publishing `0.9.0-beta` (`M1.11`) waits until `M2` has made production, research and contracts ready (Q5) and pre-beta `MA` architecture fixes (`MA.1`–`MA.11` and `MA.13`–`MA.20`) are complete: this is not a tourism-only beta. `MA.12` is done at the start of `M3`.
**Source:** `tasks/ROADMAP_v0.9.md`, `tasks/todo.md`, `docs/V1_FOLLOWUP_PLAN.md` (Phase 5 note & Section 3).

- **M1.1** Retire the no-op `TownOverviewSyncPacket`, `ClientHelper.updateTownOverviewData`, `OverviewSyncSchedule`, and `general.overviewRefreshTicks`. _(source: docs/V1_FOLLOWUP_PLAN.md Phase 5 note, serves P10)_ **[VERIFIED]**
- **M1.2** Verify `fabric/src/main/resources/businesscraft.accesswidener` is unused and delete it if no Fabric class needs it. _(source: docs/V1_FOLLOWUP_PLAN.md Section 3, serves P9)_ **[VERIFIED]**
- **M1.3** Fix `FabricRenderHelper` stage lookup and verify boundary/platform outlines render cleanly under Sodium/Iris on Fabric and Forge. _(source: docs/V1_FOLLOWUP_PLAN.md Section 3, serves P9)_ **[VERIFIED]**
- **M1.4** Run the tourism-with-production-disabled check (including Oasis starting population 5) internally via the showcase functions, rather than as a manual in-game trace. _(source: tasks/todo.md Step 4, Gareth t229u)_ **[AMENDED — VERIFIED]**
- **M1.5** Complete a full survival singleplayer playtest on both Forge and Fabric `1.20.1` covering Town Centre, platforms, minecarts, and Payment Board. _(source: tasks/ROADMAP_v0.9.md, serves P9)_ **[VERIFIED]**
- **M1.6** Run a live Create train boarding pass on Forge `1.20.1`, verify Create Fabric `1.20.1`, and add a Fabric-specific adapter if `CreateTrainAdapter`'s reflection signatures do not match. _(source: docs/V1_FOLLOWUP_PLAN.md Section 3, tasks/todo.md, Q6, serves P1, P18; see MA.18)_ **[VERIFIED]**
- **M1.7** Get owner in-game visual sign-off on all 32 layered tourist looks, names, ranks, and Conductor's Clipboard overlay. _(source: tasks/todo.md, docs/TOURIST_MODELS.md, serves P19)_ **[VERIFIED]**
- **M1.8** Profile live multiplayer tourist entity sync across chunk boundaries and server tick cost with 5+ towns and 50+ active tourists. _(source: docs/V1_FOLLOWUP_PLAN.md Section 3, tasks/toImprove.md, serves P23)_ **[VERIFIED]**
- **M1.9** Rewrite `README.md` from scratch for GitHub, and write fresh Modrinth and CurseForge mod descriptions (including the beta save-compatibility caveat and the "tourists do not walk" quickstart note). _(source: tasks/ROADMAP_v0.9.md, Gareth t232u, serves P14)_ **[AMENDED — VERIFIED]**
- **M1.10** Publish starter player wiki pages from `vault/` covering town founding, Platform Interfaces, AUTO routes, and Payment Board payouts. _(source: tasks/ROADMAP_v0.9.md)_ **[VERIFIED]**
- **M1.11** After `M2` and pre-beta `MA` items (`MA.1`–`MA.11` and `MA.13`–`MA.20`) are complete, tag and publish `0.9.0-beta` Forge and Fabric JARs (tourism plus production, research and contracts) to Modrinth and CurseForge with GitHub Issues feedback links. _(source: tasks/ROADMAP_v0.9.md, Q5, serves P4)_ **[VERIFIED]**

### M2 - Autonomous Economy Retune, Production UI & Town AI  **[VERIFIED]**

**Goal:** Make production, upgrades, research, and autonomous town contracts balanced at real-minute speeds, honest in the UI, and free of AI soft locks, and finish this work (alongside `MA` architecture fixes, especially `MA.7`–`MA.8` economy keys and `MA.16`–`MA.17` tick performance) before publishing `0.9.0-beta` (Q5). **[VERIFIED]** `M2.16` is a modular research priority system, `M2.19` is a contract pricing and bidding overhaul, and `M2.18` is dropped — these are larger or different in scope than first written.
**Source:** `PR47_production_retune_plan.md`, `PR41_production_upgrades_review_A1-A4.md` (open items), `PR40_production_overhaul_review.md` (Option D + rules).

- **M2.20** Before the CSV retune, assess the format options (typed format with a `conditions` column and explicit effect verbs versus the current cell syntax) and, as part of that assessment, decide whether `TouristTradeCatalog` deals stay in Java or move to a CSV or datapack. _(source: Q2, Q4)_ **[VERIFIED]**
- **M2.1** Add a separate `conditions` column to `productions.csv` and explicit effect verbs (`stat:`, `unlock:`, `speed:`, `grant:`) to `upgrades.csv` behind one typed loader. _(source: PR #40 Option D, serves P8)_ **[VERIFIED]** Contingent on the `M2.20` assessment choosing the typed format.
- **M2.2** Replace positional `repeat` syntax in `upgrades.csv` with named parts (`max=`, `cost=`, `benefit=`) and expose one `ValidationReport`. _(source: PR #40 Option D, serves P8)_ **[VERIFIED]** Contingent on the `M2.20` assessment choosing the typed format.
- **M2.3** Add `/bc validate` and `/bc reload` admin commands gated by `network.adminPermissionLevel` to inspect warnings and reload configs live. _(source: PR #40 Option D, serves P8)_ **[VERIFIED]**
- **M2.4** Watch the four CSV config files alongside `businesscraft.toml` and recalculate loaded towns' `activeModifiers` on hot-reload. _(source: PR #41 A6 remaining, serves P8)_ **[VERIFIED]**
- **M2.5** Preserve CSV row order across `ProductionRegistry`, `UpgradeRegistry`, and both view-models by switching `HashMap` to `LinkedHashMap`. _(source: PR #41 B5, serves P10)_ **[VERIFIED]**
- **M2.6** Make `storage_cap_*` repeatable upgrades sum each level's capacity while all other repeatable upgrades keep current-level replace semantics. _(source: PR #47 decision 6, serves P8)_ **[VERIFIED]**
- **M2.7** Retune `productions.csv`, `upgrades.csv`, `items.csv`, and `biomes.csv` to real-minute timings and PR #42 costs with zero cap-exceeding costs. _(source: PR #47 steps 1–2, serves P6, P8)_ **[VERIFIED]**
- **M2.8** Keep `basic_settlement`'s `farming_basic` chain, but require work units (WU) as an input instead of producing food for free. Do not add a one-off starting food grant. _(source: PR #47 decision 5, Gareth t237u, serves P6)_ **[AMENDED — VERIFIED]**
- **M2.9** Add `production.speedMultiplier` and `research.speedMultiplier` global pace dials and expose starvation penalty in `businesscraft.toml`. _(source: PR #41 A5, PR #40 Option B rules, serves P8, P15)_ **[VERIFIED]**
- **M2.10** Subtract cycle time on recipe completion instead of zeroing progress overshoot, and fix stale "days" comments and bare recipe-ID literals. _(source: PR #41 B4 & F1 remaining, serves P11)_ **[VERIFIED]**
- **M2.11** Fix `ProductionStatusViewModelBuilder` to display real per-recipe status, effective minutes/seconds, resolved expression amounts, and true rates per minute. _(source: PR #47 step 3, PR #41 C1, serves P10)_ **[VERIFIED]**
- **M2.12** Fix `UpgradeStatusViewModelBuilder` to show per-level gains, human-readable unlock/speed text, and share `isRequirement()` with `TownUpgradeComponent.startResearch()`. _(source: PR #47 step 3, PR #41 C2, serves P10)_ **[VERIFIED]**
- **M2.13** Pass `productionEnabled` and `researchEnabled` in view-models so disabled subsystems show one clear message instead of frozen 0% lists. _(source: PR #41 C3, serves P10)_ **[VERIFIED]**
- **M2.14** Replace `"Idle - Select Research"` with `"Idle - waiting for resources"` and drop unused summary fields from `ProductionStatusViewModel`. _(source: PR #47 step 4, PR #41 C4, serves P7, P10)_ **[VERIFIED]**
- **M2.15** Send Production and Upgrade view-models only to active town viewers, refreshing progress on a timer and keeping `aiScores` fresh during active research. _(source: PR #41 D1 & D2, serves P10, P11)_ **[VERIFIED]**
- **M2.16** Replace the hardcoded food-and-storage-before-borders rule with a general, modular research priority system for `TownResearchAI` (which can express the food and storage caps before border expansion case). _(source: PR #47 step 5, Gareth t239u, serves P6)_ **[AMENDED — VERIFIED]**
- **M2.17** Drop the `tourism:2` requirement from `pop_cap_upgrade` entirely (do not keep it and skip it in the research AI). _(source: PR #47 step 5, Q7, serves P6)_ **[VERIFIED]**
- **M2.18** ~~Stop `TownResearchAI` from selecting border upgrades when neighbouring town boundaries already block further border growth.~~ **[DROPPED]** The research AI should not know about neighbouring town boundaries. _(source: PR #47 step 5, Gareth t239u)_
- **M2.19** Overhaul autonomous contract pricing and bidding in `TownContractComponent` (not a small fix), so sell contracts do not stall unbid when buyers lack emeralds and towns can price and bid reliably. _(source: PR #47 step 5, Gareth t239u, serves P6)_ **[AMENDED — VERIFIED]**

### MA - Pre-0.9-beta architecture  **[VERIFIED]**

**Goal:** Resolve the structural defects, correctness bugs, performance hot paths, and dead-code bloat identified in the `0.9.0-alpha22` architecture review before publishing `0.9.0-beta` (`M1.11`). Gareth confirmed `MA.5`, `MA.6` and `MA.15` stay in full before the beta; `MA.12` is done at the start of `M3`.
**Source:** `ARCH_REVIEW.md` (Gemini Neon high review of `0.9.0-alpha22` / `ca790cf1`), corrected by `ARCH_REVIEW_CORRECTIONS.md`.

- **MA.1** Move `PlatformManager` (platform records, interface positions, paths, destination modes, and learned routes) from `TownInterfaceEntity` into `Town`/`TownSavedData` as the single source of truth, delete `PendingRouteEvents`, `catchUpRouteLearning`, and `level.getChunkAt()` force-loads, and serve unloaded towns in `RequestTownPlatformDataPacket`. _(source: ARCH_REVIEW.md issue 1, serves P11, P13; effort: 1.5–2 days; deps: none; enables MA.2, MA.3, M3.1–M3.3, M5.12, M6.3)_ **[VERIFIED]**
- **MA.2** Drive tourist spawning, boarding, and arrival checks from loaded platform chunks (via `PlatformInterfaceEntity` or a level-scoped platform service reading `Town`) instead of the Town Centre chunk, and retire `PlatformInterfaceEntity`'s 40-tick `refreshLink()` polling. _(source: ARCH_REVIEW.md issue 1, serves P13, P23; effort: 1–2 days; deps: MA.1; relates to M1.8)_ **[VERIFIED]**
- **MA.3** Add an idempotent deferred town-founding and platform-linking hook independent of block `setPlacedBy()` so towns and platforms can register cleanly outside player placement. _(source: ARCH_REVIEW.md issue 1, serves P11, P13; effort: 0.5–1 day; deps: MA.1; enables M4.3–M4.6)_ **[VERIFIED]**
- **MA.4** Remove Forge `1.20.1` `LazyOptional`/`Capability` methods from `api/ItemHandlerHelper`, expose vanilla `WorldlyContainer`/`Container` from `TownInterfaceEntity` with loader-only capability/storage registration (deleting `ForgeTownInterfaceEntity` and no-op `FabricTownInterfaceEntity`), and replace `RenderHelper`'s per-frame reflection with a typed render-context record. _(source: ARCH_REVIEW.md issue 2 & bloat list, serves P9, P11; effort: 1–2 days; deps: none; pairs with M1.3, unblocks M6.5)_ **[VERIFIED]**
- **MA.5** Isolate the 42 `new ResourceLocation(...)` calls (18 files) and 36 `1.20.1` `ItemStack` NBT calls (19 files) in `common` behind two thin version-shim utilities ahead of `1.21.1`. _(source: ARCH_REVIEW.md issue 2, serves P9; effort: 1–1.5 days; deps: none; prepares M6.6)_ **[VERIFIED]**
- **MA.6** Introduce pure-Java `ResourceId` and `BlockCoord` value types, decouple the 26 domain files importing `Item`/`Items`, extract NBT codecs (`TownCodec`, `ContractCodec`, etc.) out of domain classes, and split `ConfigLoader`'s 143 `static volatile` fields from NightConfig by domain so domain logic extracts cleanly to `:core`. _(source: ARCH_REVIEW.md issue 2 & bloat list, serves P9, P11; effort: 5–8 days; deps: MA.1, MA.7; overlaps M6.2, M6.3)_ **[VERIFIED]**
- **MA.7** Key town economy stock, escrow, and wants by logical resource ID instead of raw `Item`, converting physical `ItemStack`s via `ResourceType.getUnitValue(item)` at I/O boundaries (Town Centre slot, `TradeMenu`, courier cargo) to fix `spruce_log`-escrowed / `oak_log`-refunded corruption. _(source: ARCH_REVIEW.md issue 3, serves P6, P11; effort: 1.5–2 days; deps: none; land before/with M2.7–M2.19 and M5.10; enables MA.6, M6.3, M7.13)_ **[VERIFIED]**
- **MA.8** Extract a dedicated `TownStockService` out of `TownTradingComponent` with uniform storage-cap enforcement across production, research, contracts, and town AI, removing the unused virtual `stocks` cap split and `float`-to-`int` truncation. _(source: ARCH_REVIEW.md issue 3, serves P6, P11; effort: 0.5–1 day; deps: MA.7; aligns with M2.6)_ **[VERIFIED]**
- **MA.9** Delete dead `ContractSyncPacket` and unread `ContractBoardMenu.contracts`, remove the redundant `setChanged()` call defeating `SyncCoalescer` in `TownInterfaceEntity.processResourcesInSlot()` and duplicate `sendBlockUpdated()` calls in `BufferStoragePacket`/`TradeResourcePacket`, and trim `TownInterfaceEntity.getUpdateTag()`, dead `ClientSyncHelper`/`TownDataCache` fields (`visitHistory`, `communalStorage`, `personalStorage`), and the unused `ContainerDataHelper` menu-sync path (plus `M1.1`). _(source: ARCH_REVIEW.md issue 4 & bloat list, serves P10, P11, P23; effort: 1–1.5 days; deps: M1.1; supports M1.8, trims M6.6)_ **[VERIFIED]**
- **MA.10** Scope remaining ViewModel broadcasts (`Resource`, `TownInterface`, `Trading`) to active town viewers (alongside `M2.15` for Production/Upgrade) and carry explicit numeric fields in ViewModels so `TownDataCacheManager` and `TownInterfaceMenu` stop parsing formatted display strings. _(source: ARCH_REVIEW.md issue 4, serves P10, P11, P23; effort: 1–1.5 days; deps: M2.15; unblocks M5.1/Q12, supports M1.8)_ **[VERIFIED]**
- **MA.11** Deduplicate bid-pricing math between `scanForBids()` and `processPendingBids()` in `TownContractComponent`, and replace `BidContractPacket`'s `amount == 0f` courier-accept overload with an explicit courier-accept packet. The Overworld-anchor courier dimension check is deferred: Nether and End towns are not planned, so it is not needed while towns are overworld-only. _(source: ARCH_REVIEW.md issue 5, Gareth t231u, serves P6, P11; effort: 0.5–1 day; deps: MA.7; needed before M5.10/0.9.0-beta; aligns with M2.19)_ **[AMENDED — VERIFIED]**
- **MA.12** Moved to the start of `M3` (before `M3.1`); see the full item under `M3`. **[VERIFIED — moved to start of M3]**
- **MA.13** Move notoriety/prestige tier computation (out of `OverviewTab`/`TownDetailScreen` reading local `ConfigLoader.notorietyDistances`) and resource-icon resolution (out of `ContractBoardScreen`/`BCModalInventoryScreen` reading local `ResourceRegistry`) into server-built ViewModels. _(source: ARCH_REVIEW.md issue 6, serves P8, P10, P11; effort: 0.5–1 day; deps: MA.10; needed before 0.9.0-beta and M3.6)_ **[VERIFIED]**
- **MA.14** Retire redundant `BCTheme` and `TownInterfaceTheme` wrappers onto `UiTheme` and split the 1,627-LOC `TownMapModal` into projection/state, renderer, and input handler. _(source: ARCH_REVIEW.md issue 6 & bloat list, serves P19; effort: 1.5–2 days; deps: MA.1; prepares M5.12 and M6.6)_ **[VERIFIED]**
- **MA.15** Collapse the 14 `TownInterfaceScreen` micro-managers, freeze and begin retiring the `BCComponent` retained-mode widget tree (`ui/components/`) and redundant `ui/grid/` duplication onto one standard screen pattern, and overhaul the trading screen (`BCModalInventoryScreen` / the trading UI) (do not prune or retire it). _(source: ARCH_REVIEW.md issue 6 & bloat list, Gareth t242u, serves P19; effort: 5–8 days, of which about 2–4 days is the trading overhaul; deps: MA.14; reduces M6.6 port surface)_ **[AMENDED — VERIFIED]**
- **MA.16** Stop `TownUpgradeComponent.tick()` from calling `town.markSaveNeeded()` every tick (including while idle), dirtying only on state transitions or a coarse active-research interval, and give `Town` a direct dirty callback to `TownSavedData` instead of scanning `TownManager.getAllInstances()`. _(source: ARCH_REVIEW.md issue 7, serves P23; effort: 0.5 day; deps: none; must precede M5.10/0.9.0-beta and M1.8)_ **[VERIFIED]**
- **MA.17** Step `TownProductionComponent` and `TownUpgradeComponent` on a coarse cadence (for example every 20 ticks), cache `surplus:` rates once per production step, and maintain an indexed in-transit resource map on `ContractBoard` instead of scanning all contracts every tick. _(source: ARCH_REVIEW.md issue 7, serves P6, P23; effort: 1–1.5 days; deps: MA.7, MA.16; must precede M5.10/0.9.0-beta, M1.8, and M4; aligns with M2.10)_ **[VERIFIED]**
- **MA.18** Introduce a `VehicleBoardingAdapter` registry (Minecart, vanilla Boat, and Create seated contraptions widened beyond `create:carriage_contraption` so Create-built boats, planes, and air balloons can work via seats, pending `M7.17` in-game verification), caching `MethodHandle`s, isolating Forge/Fabric Create signature differences (`M1.6`), and retiring `ITouristHelper`'s redundant scoreboard string-tag mirror and empty loader stubs. _(source: ARCH_REVIEW.md issue 8 & bloat list, serves P1, P9, P14, P18; effort: 1–2 days; deps: none; coordinates with MA.2; supports M1.6, M3.4, M7.2, M7.3, M7.16, M7.17)_ **[VERIFIED]**
- **MA.19** Delete the unused `TownService`, `TownValidationService`, `Result`, and `BCError` wrappers (~1,121 LOC) with `Town`'s `@Deprecated` forwarding methods, dead-for-gameplay `Town` fields/NBT (`personalStorage`, `biomeNamespace`, `happinessModifier`, `addToCommunalStorage`), and unused `TownInterfaceEntity` remnants (`visitingPopulation`, `lastPositions`, `searchBounds`, `getBreadCount`, `getContainer`, `formatVec3`). _(source: ARCH_REVIEW.md bloat list, serves P11; effort: 0.5–1 day; deps: MA.1, MA.9; cleans domain classes ahead of M6.2–M6.3)_ **[VERIFIED]**
- **MA.20** Exclude `common/.../debug/production/` telemetry (8 files, 914 LOC) from release JARs (like `common/src/showcase/`) and replace `TownBufferManager`'s 10-tick polling shadow copy with direct `SlotBasedStorage` wrapping (removing the unused `SlotBasedStorage#createItemHandler` / `createStorageWrapper` dead code). _(source: ARCH_REVIEW.md issue 7 & bloat list, serves P23; effort: 0.5–1 day; deps: MA.4; supports M1.8)_ **[VERIFIED]**

#### Pre-beta feasibility  **[updated 3 Dec 2026 — M1, M2 and MA verified]**

Pre-beta `MA` work (`MA.1`–`MA.11` and `MA.13`–`MA.20`) is about `~25–40.5` dev-days. That is `~2–4` days more than the previous `~23–36.5` estimate, because `MA.15` now includes a trading-screen overhaul (effort raised from 3–4 days to 5–8 days). This is a material increase and is flagged here. `MA.12` (1.5–2 days) remains at the start of `M3` and is not in that total. `displayTimezone` is actively used via `BCTimeUtils` and is intentionally excluded from bloat cleanup.

The `M2` milestone has no published day-count, but two verified amendments also grow pre-beta economy work: `M2.16` is now a general, modular research priority system rather than a hardcoded food-first rule, and `M2.19` is a full autonomous contract pricing and bidding overhaul rather than a small fix.

Gareth's earlier scope decisions (2 Dec 2026, t231u) still stand: Nether and End towns are not planned, so the courier dimension issue is ignored for now; `MA.5`/`MA.6` stay in full before the beta; `MA.12` starts `M3`.

| Issue / Group | Items | Effort | Fits before `0.9.0-beta`? | Notes |
|---|---|---:|---|---|
| 1. Platform / Town split-brain | `MA.1`–`MA.3` | 3–5d | Yes (watch `MA.2` risk) | `MA.1` removes chunk force-loads and fixes unloaded-town map lookups; `MA.2` fixes outer-chunk platform stalls. If time is tight, land `MA.1` pre-beta and defer `MA.2`–`MA.3` to before `M3`/`M4` (`MA.1` still lands before `M6`). |
| 2. `1.20.1`/Forge domain coupling | `MA.4`–`MA.6` | 7–11.5d | **Yes (VERIFIED in full)** | Gareth confirmed `MA.5` and `MA.6` stay pre-beta in full; the fallback (only `MA.4` before beta, rest deferred to `M6`) is rejected. |
| 3. Split economy keys / escrow | `MA.7`–`MA.8` | 2–3d | Yes (must be pre-beta) | Fixes real `spruce_log`/`oak_log` escrow corruption and uniform cap enforcement before `M2` retunes the economy and `M5.10` enables production/research/contracts. |
| 4. Overlapping sync pipelines | `MA.9`–`MA.10` (+ `M1.1`) | 2–3d | Yes (must be pre-beta) | Stops 20×/sec hopper NBT storms, deletes dead 500-contract broadcasts, viewer-scopes ViewModels (`M2.15`), and removes string-to-number parsing ahead of `M1.8` and `M5.1`. |
| 5. `SellContract`-only `ContractBoard` | `MA.11` pre-beta; `MA.12` at start of `M3` | 0.5–1d pre-beta (+ 1.5–2d in `M3`) | `MA.11` yes; `MA.12` after beta | Nether and End towns are not planned, so the courier dimension fix is deferred and is not needed while towns are overworld-only (**VERIFIED**). Bid-math dedupe and the explicit courier packet stay in `MA.11` before the beta. `MA.12` moves to the start of `M3` (Neon's fallback, **VERIFIED**). |
| 6. UI size & client authority | `MA.13`–`MA.15` | 7–11d | **Yes (VERIFIED; MA.15 amended)** | `MA.15` now includes a trading-screen overhaul (do not prune or retire it), raising that item from 3–4 days to 5–8 days and this group from 5–7 days to 7–11 days. The earlier "too much" fallback remains rejected. |
| 7. Per-tick save thrash & hot paths | `MA.16`–`MA.17` | 1.5–2d | Yes (must be pre-beta) | Stops idle 20×/sec `markSaveNeeded()` thrash and O(N·R²) production/in-transit scans before `M5.10` flips production/research/contracts on for beta and before `M1.8`. |
| 8. Hardcoded vehicle boarding | `MA.18` | 1–2d | Yes | Small, bounded refactor that unblocks `M1.6` (Create Fabric) and widens Create boarding beyond `create:carriage_contraption` so `M7.17` can verify Create boats/planes/air balloons in-game. |
| Bloat cleanup | `MA.19`–`MA.20` (+ `MA.4`/`MA.9`/`MA.14`/`MA.18`) | 1–2d | Yes | Low-risk dead-code removal (`TownService`/`Result`/`BCError`, dead-for-gameplay `Town` fields, `TownInterfaceEntity` remnants), excluding `debug/production` telemetry from release JARs, and replacing `TownBufferManager`'s polling copy. |

### M3 - v1.0 Gameplay: Tourist Transport Contracts & Prestige  **[VERIFIED]**

**Goal:** Deliver `v1.0` Pillars 1 and 2: start with `MA.12` (polymorphic contract lifecycle), then town-initiated recurring Tourist Transport Contracts and configurable dual-metric Prestige ("First to City") with player contribution leaderboards. **[VERIFIED]** `M3.1`, `M3.2`, `M3.4` and `M3.8` are amended, `M3.5` is dropped, and `M3.8` needs a design pass before it is built.
**Source:** `tasks/ROADMAP_v1.md` (Pillars 1 & 2, Supporting work), `tasks/toImprove.md`, `ARCH_REVIEW.md` issue 5, Gareth t231u.

- **MA.12** Extract a polymorphic `Contract` / `ContractHandler<T>` lifecycle (settlement, expiry, cancellation/refund, delivery progress, ViewModel projection) out of `ContractBoard`'s 9 `instanceof SellContract` branches. _(source: ARCH_REVIEW.md issue 5, Gareth t231u, serves P11; effort: 1.5–2 days; deps: MA.11, MA.7; do at the start of M3, before M3.1; enables M3.1–M3.3, M7.2, M7.4)_ **[VERIFIED — moved to start of M3]**
- **M3.1** Add a Tourist Transport Contract type to `ContractBoard`. Towns bid on item auctions; players bid on tourist transport contracts (the player then makes the delivery). _(source: tasks/ROADMAP_v1.md Pillar 1, Gareth t247u, serves P2, P7; do after MA.12)_ **[AMENDED — VERIFIED]**
- **M3.2** When a player accepts a Tourist Transport Contract they have won, they pick the departure Platform Interface block (the issuing town does not name it). _(source: tasks/ROADMAP_v1.md Pillar 1, Gareth t247u, serves P13)_ **[AMENDED — VERIFIED]**
- **M3.3** Support recurring Tourist Transport Contracts where the player configures repeat cadence to run regular passenger services. _(source: tasks/ROADMAP_v1.md Pillar 1, serves P21)_ **[VERIFIED]**
- **M3.4** Add a tourist walk-toward-seat animation before boarding any supported vehicle (minecart, Create seat, boat, and so on), with a configurable duration (about 1 second by default), and a matching walk-off animation when unboarding, while keeping tourists unable to walk between towns. _(source: tasks/ROADMAP_v1.md Pillar 1, Gareth t247u, serves P14)_ **[AMENDED — VERIFIED]**
- **M3.5** ~~Add optional client-side tourist name-tag coloring by destination town with a config toggle and keybind to disable it.~~ **[DROPPED]** _(source: tasks/ROADMAP_v1.md Pillar 1, Gareth t247u)_
- **M3.6** Merge the existing `economy.notorietyDistances` ladder (`Wayside`..`Landmark`) and the v1.0 prestige tiers into one unified dual-metric ladder (tourist count and cumulative distance) topped by City. _(source: tasks/ROADMAP_v1.md Pillar 2, Q3, serves P15, P22)_ **[VERIFIED]**
- **M3.7** Track and announce the server-wide "First to City" milestone when a town first reaches the maximum configured tier. _(source: tasks/ROADMAP_v1.md Pillar 2, serves P22, P23)_ **[VERIFIED]**
- **M3.8** Design and implement a full player tracking system covering the contract lifecycle (bids, acceptance, pickup, transport, hand-in and payout), plus per-town counts, distance and revenue, shown on the leaderboard screens. This needs a dedicated design and plan pass before it is built. _(source: tasks/ROADMAP_v1.md Pillar 2, Gareth t248u, serves P22)_ **[AMENDED — VERIFIED]** **[NEEDS DESIGN]**
- **M3.9** Add a configurable secondary player milestone for cumulative contracted tourist deliveries completed across all towns. _(source: tasks/ROADMAP_v1.md Pillar 2, serves P22)_ **[VERIFIED]**
- **M3.10** Rebalance Tourist Transport Contract payouts against passive tourist fares using headless simulations and playtesting. _(source: tasks/ROADMAP_v1.md Supporting work, serves P2)_ **[VERIFIED]**
- **M3.11** Add unit tests and updated `vault/` notes for every new contract and prestige rule via the Test + Docs Loop. _(source: tasks/ROADMAP_v1.md, tasks/test_doc_loop.md, serves P11)_ **[VERIFIED]**

### M4 - v1.0 World Discovery: Town Interface World Generation  **[VERIFIED]**

**Goal:** Let players naturally discover pre-founded towns in vanilla villages (default) and optional rare standalone worldgen without ever violating town boundary rules. **[VERIFIED]**
**Source:** `tasks/v1_worldgen.md`, `tasks/ROADMAP_v1.md` (Pillar 3).

- **M4.1** Add `enableTownInterfaceWorldgen` (default `true`), `townInterfaceWorldgenVillages` (default `true`), `townInterfaceWorldgenRandom` (default `false`), and random rarity settings to `businesscraft.toml`. _(source: tasks/v1_worldgen.md, serves P8, P15)_ **[VERIFIED]**
- **M4.2** Add a platform-agnostic structure registration abstraction in `api/` with Forge and Fabric implementations keeping `common` loader-free. _(source: tasks/v1_worldgen.md, serves P9)_ **[VERIFIED]**
- **M4.3** Author town-square structure templates containing a centred Town Centre and placed Platform Interface block(s) under `data/businesscraft/worldgen/`. _(source: tasks/v1_worldgen.md, serves P13)_ **[VERIFIED]**
- **M4.4** Implement Villages mode by injecting the town-square jigsaw piece into vanilla village template pools on newly generated chunks only. _(source: tasks/v1_worldgen.md, serves P23)_ **[VERIFIED]**
- **M4.5** Implement optional Random mode via `random_spread` plus a lightweight custom `StructurePlacement` enforcing live `TownBoundaryService` spacing. _(source: tasks/v1_worldgen.md, serves P12)_ **[VERIFIED]**
- **M4.6** Route worldgen town founding through the standard registration, biome-kit, and naming pipeline, merging `townNames` entries (`a-b`, `a-b-c`) when the pool exhausts. _(source: tasks/v1_worldgen.md, serves P11, P13)_ **[VERIFIED]**
- **M4.7** Add a `DebugConfig` flag and logging for worldgen town placement attempts, rejections, and chunk-generation timing. _(source: tasks/v1_worldgen.md, serves P23)_ **[VERIFIED]**
- **M4.8** Verify all four mode combinations (off, villages, random, both) across default/superflat/modded-worldgen worlds on Forge and Fabric. _(source: tasks/v1_worldgen.md, serves P9)_ **[VERIFIED]**
- **M4.9** When worldgen ships, flip `general.craftableTownInterface` to `false` by default so discovery replaces crafting a Town Centre. _(source: tasks/v1_worldgen.md, Q8, serves P13)_ **[VERIFIED]**

### M5 - v1.0 Polish, Localization, Testing & Release  **[VERIFIED]**

**Goal:** Finish `v1.0` UX polish, full translation keys (including server-built tooltips), live route lines, missing automated smoke coverage, and release `v1.0.0` on all four loader targets (the `1.21.1` port already shipped in `M6`). **[VERIFIED]** `M5.3` is amended into a major repeat-visitor feature and needs a design pass before it is built.
**Source:** `tasks/ROADMAP_v1.md`, `tasks/toImprove.md`, `test_review.md`, `vault/Town/Decisions/Town Centre and Platform Decisions.md`.

- **M5.1** Migrate hardcoded `Component.literal` UI, notification, contract-lore, chat strings (~142 occurrences), and server-built view-model tooltips (key-based payloads) to `Component.translatable` keys in `en_us.json`. _(source: tasks/ROADMAP_v1.md Localization, Q12, serves P10)_ **[VERIFIED]**
- **M5.2** Resolve actual courier player usernames from UUIDs in `ContractDetailViewModelBuilder` instead of showing truncated UUIDs. _(source: tasks/ROADMAP_v1.md Supporting work, serves P10)_ **[VERIFIED]**
- **M5.3** Treat repeat visitors as a major feature: returning tourists keep a persistent visit history and XP, and that feeds Town Overview stats (average tourist distance, total tourism revenue, and repeat-visitor counts). This needs a dedicated design and plan pass before it is built. _(source: tasks/ROADMAP_v1.md Supporting work, Gareth t250u, serves P10)_ **[AMENDED — VERIFIED]** **[NEEDS DESIGN]**
- **M5.4** Add subtle vanilla arrival particles and sound cues on tourist payout and contract delivery without adding extra chat spam. _(source: tasks/ROADMAP_v1.md Supporting work, serves P20)_ **[VERIFIED]**
- **M5.5** Add optional configurable first-delivery and tourist-volume milestone types alongside existing distance milestones. _(source: tasks/ROADMAP_v1.md Supporting work, serves P8, P20)_ **[VERIFIED]**
- **M5.6** Add a `/bc help` / version command. _(source: tasks/toImprove.md item 8, serves P10)_ **[VERIFIED]**
- **M5.7** Add an automated save/reload smoke check verifying `DestinationMode`, `learnedRoutes`, contracts, and prestige survive a server restart. _(source: test_review.md improvement 5, serves P11)_ **[VERIFIED]**
- **M5.8** Add a survival-mode loop check to the showcase testbed (craft/place Town Centre, minecart boarding, payment arrival). _(source: test_review.md improvement 6)_ **[VERIFIED]**
- **M5.9** Add a multiplayer smoke stage where a distant client sends town/platform packets beyond reach and asserts server rejection. _(source: test_review.md improvement 4, serves P11)_ **[VERIFIED]**
- **M5.10** Flip `production.enabled`, `research.enabled`, and `contracts.enabled` defaults to `true` for the `0.9.0-beta` (with `M2`), while keeping `trading.enabled = false`. _(source: tasks/ROADMAP_v1.md, vault/Town/Decisions/Town Centre and Platform Decisions.md, Q5, serves P6)_ **[VERIFIED]** This default flip now belongs with the beta, not the later `v1.0` release; the ID stays in `M5`.
- **M5.11** Complete multiplayer playtests on all four targets, update `README.md`, `CHANGELOG.md`, and `vault/` wiki, and publish `v1.0.0` for `1.20.1` Forge/Fabric and `1.21.1` NeoForge/Fabric. _(source: tasks/ROADMAP_v1.md, Q1, serves P4, P9)_ **[VERIFIED]**
- **M5.12** Add live visual tourist flow lines and contract route lines in the world for `v1.0`. _(source: tasks/ROADMAP_v1.md Supporting work, Q9, serves P10, P21)_ **[VERIFIED]**

### M6 - Core Extraction & Multi-Version (`1.21.1`, Stonecutter, NeoForge)

**Goal:** Right after `0.9.0-beta` (and before `v1.0` gameplay in `M3`–`M5`), extract a pure-Java `:core` library, adopt Stonecutter, and ship `1.20.1` (Forge + Fabric) and `1.21.1` (NeoForge + Fabric) from one tree. **[meaning changed — re-check]**
**Source:** `docs/MULTIVERSION_REFACTOR_PLAN.md`, `tasks/ROADMAP_v1.md` (Platform expansion), `test_review.md` (improvement 13).

- **M6.1** Pin all dynamic Gradle plugin versions (`forge_gradle_version`, `librarian_version`) and replace ForgeGradle in `common/build.gradle` with a loader-neutral vanilla setup. _(source: docs/MULTIVERSION_REFACTOR_PLAN.md Phase A, serves P9)_
- **M6.2** Create a pure-Java-17 `:core` Gradle subproject with zero Minecraft or loader dependencies and move the ~77 already-pure classes into it. _(source: docs/MULTIVERSION_REFACTOR_PLAN.md Phase A, serves P9, P11)_
- **M6.3** Introduce thin pure-Java value wrappers (`ResourceId`, `BlockCoord`, `DataMap`) to move market, contract, production, and upgrade domain logic into `:core`. _(source: docs/MULTIVERSION_REFACTOR_PLAN.md Phase A, serves P11)_
- **M6.4** Configure Stonecutter for four targets (`1.20.1-forge`, `1.20.1-fabric`, `1.21.1-neoforge`, `1.21.1-fabric`) all consuming unversioned `:core`. _(source: docs/MULTIVERSION_REFACTOR_PLAN.md Phase B, serves P9)_
- **M6.5** Implement the `neoforge/` loader shim (`neoforge.mods.toml`, `DeferredRegister`, `RegisterPayloadHandlersEvent`, `Capabilities.ItemHandler.BLOCK`). _(source: docs/MULTIVERSION_REFACTOR_PLAN.md Phase B, serves P9)_
- **M6.6** Add centralized `1.21.1` `:common` shims for `ResourceLocation`, `CustomPacketPayload`/`StreamCodec`, `DataComponents`, `HolderLookup.Provider`, and singular data-pack paths. _(source: docs/MULTIVERSION_REFACTOR_PLAN.md Phase B, serves P9)_
- **M6.7** Update optional Jade and Create adapters for `1.21.1` while preserving standalone operation without either mod installed. _(source: docs/MULTIVERSION_REFACTOR_PLAN.md Phase B, serves P18)_
- **M6.8** Replace reflective `tools/mp-smoke-run.gradle` hooks if plugin upgrades break them and update `.github/workflows/build.yml` to build and test all 4 JARs, keeping the workflow manual `workflow_dispatch`-only (Q11). _(source: docs/MULTIVERSION_REFACTOR_PLAN.md Phase B, test_review.md improvement 13, Q11, serves P9)_
- **M6.9** Verify the `0.9.0-beta` gameplay loop (tourism plus production, research and contracts) in-game on all four targets (`1.20.1` Forge/Fabric and `1.21.1` NeoForge/Fabric) and publish `1.21.1` builds of the beta. _(source: docs/MULTIVERSION_REFACTOR_PLAN.md Phase B, Q1, Q5, serves P4, P9)_ **[meaning changed — re-check]** The full `v1.0` loop is verified later, in `M5.11`.

### M7 - v2.0 Single-Server Economy Depth

**Goal:** Deepen long-term single-server progression with reputation, VIP contracts, player companies, town specialization, manual trading takeover, and optional advanced tourism rewards.
**Source:** `tasks/ROADMAP_v2.md`, `tasks/toImprove.md`, `vault/Town/Decisions/Town Centre and Platform Decisions.md`, `vault/Tourists/Future Tourism Ideas.md`.

- **M7.1** Implement a persistent Reputation system for players and towns driven by reliable contract completion and delivery timeliness. _(source: tasks/ROADMAP_v2.md, serves P22)_
- **M7.2** Add VIP Tourist Contracts requiring dedicated premium/VIP vehicle seats and paying higher reputation and emerald rewards. _(source: tasks/ROADMAP_v2.md, tasks/toImprove.md, serves P1, P22)_
- **M7.3** Add Create train-name fuzzy filtering and route-validation hooks for Tourist and VIP contracts. _(source: tasks/ROADMAP_v2.md, tasks/toImprove.md, serves P1, P18)_
- **M7.4** Add smart contract generation and route-network discovery that proposes contracts from existing platforms and learned routes. _(source: tasks/ROADMAP_v2.md, serves P21)_
- **M7.5** Implement Player Companies supporting multiple players, shared reputation, registered company trains, capacity scaling, and company-restricted contracts. _(source: tasks/ROADMAP_v2.md, serves P22, P23)_
- **M7.6** Add town specialization path-dependency incentives so towns diverge along biome/upgrade tracks instead of converging on one meta tree. _(source: tasks/ROADMAP_v2.md, serves P3)_
- **M7.7** Allow towns to unlock higher per-town platform caps via upgrades funded by tourism progress and emeralds. _(source: tasks/ROADMAP_v2.md, tasks/toImprove.md, serves P15, P21)_
- **M7.8** Overhaul manual player trading and let a player buy a town outright (with reputation or money) to become its mayor with control, via Town Influence (`0%` to `100%` takeover) and player-owned competing production sites. _(source: tasks/ROADMAP_v2.md, vault/Town/Decisions/Town Centre and Platform Decisions.md, Gareth t226u, serves P7, P13, P22)_ **[amended after P7/P13 verification]**
- **M7.9** Add optional configurable elevation-aware tourist payout or milestone bonuses for mountain and vertical routes. _(source: vault/Tourists/Future Tourism Ideas.md, serves P2, P8)_
- **M7.10** Add optional extreme-speed tourist delivery bonuses with anti-cheat bounds for legs faster than Create train speeds. _(source: vault/Tourists/Future Tourism Ideas.md, serves P2, P8)_
- **M7.11** Add journey and altitude advancements (such as "Flying High" for high-altitude tourist deliveries). _(source: vault/Tourists/Future Tourism Ideas.md, serves P20)_
- **M7.12** Add a Minecraft GameTest harness for the remaining `NEEDS-MC` live-world orchestration paths (`TownContractComponent`, `TouristSpawningHelper`, `TouristEntity`). _(source: tasks/toImprove.md Testing Infrastructure, serves P11)_
- **M7.13** Let Platform Interface blocks handle resource input and output from transport (loading and unloading goods at the platform), instead of all goods going through the Town Centre. _(source: Gareth t226u, P13)_
- **M7.14** Add an in-game manual (guide book or help screen) explaining towns, platforms, routes, contracts and payouts. _(source: tasks/toImprove.md item 1, Gareth t226u; un-dropped D7)_
- **M7.15** Add a config option that allows full player-only control of towns, instead of autonomous towns by default. _(source: Gareth t226u, P7, P13)_
- **M7.16** Support boats, planes and air balloons on automated routes as tourist and cargo transport, alongside rail and Create trains. Create-built boats, planes and air balloons are expected to work if Create trains work, because the tourist sits on a Create seat; this needs in-game verification. Which non-Create vehicle mod to support first stays undecided (Q13). _(source: Gareth t226u, t227u, P1, P14, P20; see MA.18)_ **[meaning changed — re-check]**
- **M7.17** In-game, verify that tourists can board and ride Create-built boats, planes and air balloons on automated routes via Create seats, once Create train boarding works. _(source: Gareth t227u, M7.16, P18; see MA.18)_
- **M7.18** Add BusinessCraft's own stackable economy items (tools, rations, meals) to replace the vanilla placeholders in the bundled `items.csv` (for example `minecraft:grindstone` for tools). _(source: economy plan #127 step 5b)_

### M8 - v3.0 Multi-Server Federation (MVP)

**Goal:** Connect mature `v2.0` servers into a proxy-compatible cross-server economy starting with a minimal, reliable Teleport Station MVP.
**Source:** `tasks/ROADMAP_v3.md`.

- **M8.1** Design and specify a secure, proxy-aware (Velocity/BungeeCord) federation protocol for cross-server identity, anti-duplication, and market sync. _(source: tasks/ROADMAP_v3.md, serves P11, P23)_
- **M8.2** Implement a named "Teleport Station" block that detects seated tourists and players on a stopped vehicle (for example a Create train) and transfers them to a linked server. _(source: tasks/ROADMAP_v3.md Method 1, serves P1, P23)_
- **M8.3** Publish cross-server marketplace listings and enable inter-server resource trade between participating BusinessCraft servers. _(source: tasks/ROADMAP_v3.md, serves P3, P23)_
- **M8.4** Persist cross-server tourist history, preferences, and company/player reputation across linked servers. _(source: tasks/ROADMAP_v3.md, serves P22, P23)_
- **M8.5** Expose shared global scoreboards and leaderboards across federated servers for top towns, networks, and transport operators. _(source: tasks/ROADMAP_v3.md, serves P22, P23)_

---

## Open questions

> _All Q items were answered by Gareth on 2 Dec 2026. The answers are also listed in [`docs/VERIFIED_MASTER_PLAN.md`](VERIFIED_MASTER_PLAN.md)._

- **Q1** ~~Should `:core` extraction and `1.21.1`/NeoForge (`M6`) wait until after `v1.0` gameplay ships on `1.20.1`, or happen right after `0.9.0-beta`?~~ **[ANSWERED]** It happens right after `0.9.0-beta`, before `v1.0` gameplay (`M3`–`M5`).
- **Q2** ~~Should `M2` adopt the typed CSV format alongside the PR #47 retune, or keep current cell syntax?~~ **[ANSWERED]** Do not decide yet. Assess the options first (`M2.20`) before the `M2` retune.
- **Q3** ~~Should `v1.0` Prestige tiers (`M3.6`) merge with the existing `economy.notorietyDistances` ladder, or stay a separate system?~~ **[ANSWERED]** Merge them into one unified dual-metric ladder topped by City.
- **Q4** ~~Should `TouristTradeCatalog` deals move to a CSV or datapack for `v1.0`, or stay in Java?~~ **[ANSWERED]** Decide this as part of the `M2.20` CSV format assessment.
- **Q5** ~~Ship a tourism-only `0.9.0-beta` first (`M1`), or hold until `M2` makes production, research and contracts ready?~~ **[ANSWERED]** Hold the first public release until production, research and contracts are ready. Fold `M2` into the beta. Do not ship a tourism-only beta.
- **Q6** ~~If Create Fabric `1.20.1` does not match `CreateTrainAdapter`, document Create as Forge-only or add a Fabric adapter?~~ **[ANSWERED]** Add a Fabric adapter (`M1.6`).
- **Q7** ~~Drop the `tourism:2` requirement from `pop_cap_upgrade`, or only skip it in the research AI?~~ **[ANSWERED]** Drop the `tourism:2` requirement entirely (`M2.17`).
- **Q8** ~~When `M4` worldgen ships, keep `craftableTownInterface` true, or flip it to false?~~ **[ANSWERED]** Flip `general.craftableTownInterface` to `false` (`M4.9`).
- **Q9** ~~Live tourist flow and contract route lines in `v1.0`, or defer to `v2.0`?~~ **[ANSWERED]** Include them in `v1.0` (`M5.12`).
- **Q10** ~~Should `M7.8` remain on the `v2.0` roadmap, or does it conflict with players as couriers (`P7`)?~~ **[ANSWERED]** Player town ownership and takeover is a wanted future direction, not a conflict (couriers by default, buy a town later, config for full player-only control). See `M7.8` and `M7.15`.
- **Q11** ~~Keep GitHub Actions manual `workflow_dispatch`-only, or run unit tests automatically on pull requests?~~ **[ANSWERED]** Keep GitHub Actions manual-only (`M6.8`).
- **Q12** ~~Should the `M5.1` translatable sweep also cover server-built view-model tooltips?~~ **[ANSWERED]** Yes, include server-built view-model tooltips (`M5.1`).
- **Q13** ~~Which non-rail vehicle should be supported first for automated routes (`M7.16`): boats, planes, or air balloons?~~ **[ANSWERED]** Create-built boats, planes and air balloons are expected to work via Create seats if Create trains work; that needs in-game verification (`M7.16`, `M7.17`). Which non-Create vehicle mod to support first is to be decided later.

---

## Dropped

- **D1** Player-chosen research mode (`PR #40 Option F` / `docs/archive/plans/manual_production_and_upgrades.md`) — Originally dropped because towns run themselves and players are couriers (PR #47). **Revisit; not ruled out:** Gareth dropped P25 (no 'not a tech tree' limit), so it stays dropped for now but may return.
- **D2** Quilt loader module (`tasks/ROADMAP_v1.md`) — Minimal `1.20.1`/`1.21.1` adoption and Fabric already covers that ecosystem; not worth maintaining a fourth loader shim.
- **D3** Moving the 4 CSV configs to JSON/datapacks (`PR #40 Option C`) — Heavy multi-loader refactor for ~21 rows that replaces per-server hot-reload with per-world datapacks.
- **D4** Hardcoding production recipes and upgrades in Java (`PR #40 Option B` data) — Removes pack-maker tunability for negligible simplification once CSV loading is typed and validated.
- **D5** In-game config editor UI (`PR #40 Option E`) — High UI/permission/sync cost for admin work better served by `/bc validate` and `/bc reload`. **Maybe later, unlikely** (Gareth, t226u).
- **D6** Replacing the recipe expression evaluator with a general parser library (`PR #40 Option G`) — Multiplication-only expressions plus load-time token validation already cover all recipes.
- **D7** ~~In-game handbook and "tutorial mode" (`tasks/toImprove.md` item 1)~~ **[UN-DROPPED by Gareth, t226u]** He wants an in-game manual later. Moved to **M7.14**. (Previously cut in `ROADMAP_v0.9.md` and `ROADMAP_v1.md` in favour of wiki docs, README, and tooltips.)
- **D8** Create Aeronautics transport integration (`vault/Tourists/Future Tourism Ideas.md`, `tasks/todo.md`) — Dependent mod is unreleased with no stable `1.20.1`/`1.21.1` API; revisit only if it ships.
- **D9** Job assignment / `PopulationTab` villager management (`tasks/toImprove.md`, `tasks/todo.md`) — Dead remnant that conflicts with autonomous towns. **Revisit; not ruled out:** Gareth dropped P24 (no 'not a city-builder' limit), so it stays dropped for now but may return alongside player-owned towns.
- **D10** "Phantom Train" live-moving inter-server portal (`tasks/ROADMAP_v3.md` Method 2) — Extreme timing/seating complexity before even a basic `v3.0` Teleport Station MVP exists.
- **D11** Pre-alpha save migration shims (`tasks/ROADMAP_v2.md`) — Violates pre-alpha no-migration rule; `long` storage is shipped and legacy loaders were deleted in Phase 5.
- **D12** Centralized `ViewModelSyncManager` rewrite (`tasks/ROADMAP_v2.md` Technical foundations) — Explicitly marked YAGNI; existing `ViewModelCache` + `ViewModelPushGate` already solves idle rebuild overhead.
- **D13** Re-adding a tourist umbrella accessory (`docs/TOURIST_MODELS.md` index 5) — Permanently retired by tourist design rules; index 5 stays empty.
- **D14** Neighbouring-boundary awareness in `TownResearchAI` (`M2.18`) — Dropped by Gareth (t239u): the research AI should not know about neighbouring town boundaries. The strikethrough history stays on `M2.18`.
- **D15** Client-side tourist name-tag colouring by destination town (`M3.5`) — Dropped by Gareth (t247u). The strikethrough history stays on `M3.5`.
