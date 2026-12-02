# BusinessCraft — Core Extraction & Multi-Version (`1.20.1` + `1.21.1`) Refactor Plan

> **Prerequisite:** The V1 stabilisation plan (Phases 1–4: showcase isolation, v1.0 bugfixes, Forge/Fabric parity, and packet codec unification; PRs #49–#54, 0.9.0-alpha6 to alpha11) is complete and was retired from `docs/`. Complete the P0/P1 phases of [V1_FOLLOWUP_PLAN.md](V1_FOLLOWUP_PLAN.md) first so we extract clean, bug-free code and only port one unified packet layer.

---

## 1. Target Platform Matrix & Module Architecture

### Supported Targets
| Minecraft | Loaders | Java Toolchain |
|---|---|---|
| `1.20.1` | Forge + Fabric | Java 17 |
| `1.21.1` | NeoForge + Fabric | Java 21 |

### Where `common` Code Moves (Post-PR #48 Baseline: 68,899 LOC)
| Destination | Share of `common` | Purpose |
|---|---:|---|
| `:dev-harness` (isolated in Stabilisation Phase 1) | ~10% (~6.8k LOC) | `client/showcase` screenshot/smoke harnesses — excluded from release JARs |
| `:core` (pure `java-library`) | ~21% (~14–15k LOC) | 100% MC-version & loader-independent domain math, parsers, config, contracts, market, viewmodels, time/result utils (77 files / 6,922 LOC are already import-clean; ~7–8k more unlock once `Item`/`BlockPos`/`CompoundTag` wrappers are decoupled) |
| `:common` (Stonecutter multi-version) | ~69% (~47k LOC) | MC-coupled blocks, entities, menus, screens, packets, renderers (~90–95% shared identically between `1.20.1` and `1.21.1`) |
| Loader shims (`forge`, `neoforge`, `fabric`) | ~2–3% each (~1.8–2.3k LOC) | Entry points, registries, network transport, Transfer/ItemHandler, platform helpers |

```mermaid
flowchart TD
    Core["core (Pure Java 17/21, zero MC imports)"]
    Common["common (Stonecutter: 1.20.1 & 1.21.1)"]
    Harness["dev-harness (showcase & smoke runners, dev-only)"]

    Forge20["forge-1.20.1"]
    Fabric20["fabric-1.20.1"]
    Neo21["neoforge-1.21.1"]
    Fabric21["fabric-1.21.1"]

    Core --> Common
    Common --> Forge20
    Common --> Fabric20
    Common --> Neo21
    Common --> Fabric21
    Common -.-> Harness
```

---

## 2. Phase A — Extract Pure-Java `:core` Module & Fix `common` Gradle Build
**Branch:** `refactor/extract-core-module`

### Why
Currently `common/build.gradle` uses **ForgeGradle** (with dynamic `[6.0,6.2)` / `1.+` dependency ranges that cause flaky Maven Central checks and leak Forge assumptions into `common`) and mixes pure domain logic with Minecraft classes.

### Step-by-Step Plan
1. **Create Gradle subproject `:core`:**
   - `plugins { id 'java-library' }` compiled with Java 17 bytecode (consumable by both Java 17 `1.20.1` and Java 21 `1.21.1`).
   - Zero Minecraft, Mojang, Forge, NeoForge, or Fabric dependencies on the compile classpath (enforced by Gradle).
2. **Move already-pure packages first (77 files, ~6,922 LOC):**
   - `util/` (`BCTimeUtils`, `Result`, `BCError`)
   - `data/parsers/` (CSV/effect/condition parsers)
   - Pure pricing, distance, scaling, and effort calculation helpers
   - Pure ViewModel DTOs
   - `TouristAllocationTracker`, `PlatformLearnedRoutes`
   - Config schema/data models
3. **Decouple thin value wrappers to unlock the remaining ~7–8k LOC for `:core`:**
   - Introduce small pure-Java value types (`ResourceId`, `BlockCoord`, `DataMap` / serialization adapter) so high-value domain classes (`GlobalMarket`, `Contract` / `SellContract`, `TownResources`, `ProductionRegistry`, `UpgradeRegistry`, `UpgradeNode`, `TownTradingComponent` math) no longer import `net.minecraft.resources.ResourceLocation`, `BlockPos`, `Item`, or `CompoundTag` directly.
   - Keep MC adapters (`McNbtCodec`, `McResourceAdapter`) thin in `:common`.
4. **Fix `common` & loader Gradle builds:**
   - Pin all Gradle plugin and library versions (eliminate `[6.0,6.2)` and `1.+` ranges).
   - Replace ForgeGradle in `common/build.gradle` with a loader-neutral setup (VanillaGradle / Architectury Loom / Stonecutter-ready `common`) so `common` compiles strictly against vanilla Minecraft.

### Acceptance Criteria
- `:core` compiles with zero `net.minecraft.*` or `com.mojang.*` imports.
- `:core:test` runs with zero Minecraft bootstrap in <2 seconds.
- Full test suite (`:core:test` + `:common:test`) 100% green; Forge and Fabric `1.20.1` release JARs build and run identically.

---

## 3. Phase B — Adopt Stonecutter & Add MC `1.21.1` (NeoForge + Fabric)
**Branch:** `feat/mc-1.21.1-stonecutter`

### Why Stonecutter
Most of `:common` (~90–95%) is identical between `1.20.1` and `1.21.1`. Rather than maintaining divergent git branches or duplicating 47k lines of `common` code, **Stonecutter** keeps one canonical source tree with small inline version directives (`//? if >=1.21 { ... //? }`) only at the MC API boundaries.

### Step-by-Step Plan
1. **Configure Stonecutter multi-version build:**
   - `versions/1.20.1-forge` (Java 17)
   - `versions/1.20.1-fabric` (Java 17)
   - `versions/1.21.1-neoforge` (Java 21)
   - `versions/1.21.1-fabric` (Java 21)
   - All four depend on the single unversioned `:core` JAR.
2. **Add `neoforge/` loader shim (~1.8k LOC):**
   - Port cleanly from `forge/` (after Stabilisation Phase 3 parity fixes):
     - `net.minecraftforge.*` → `net.neoforged.neoforge.*` / `net.neoforged.bus.*`
     - `META-INF/mods.toml` → `META-INF/neoforge.mods.toml`
     - NeoForge `DeferredRegister.Blocks` / `Items`, `RegisterMenuScreensEvent`, `RegisterPayloadHandlersEvent`, `Capabilities.ItemHandler.BLOCK`.
3. **Apply `1.20.1 -> 1.21.1` API shims in `:common`:**
   - **`ResourceLocation`:** Route through a `BCIds.of(namespace, path)` / `BCIds.parse(str)` helper (`new ResourceLocation(...)` on 1.20.1 → `ResourceLocation.fromNamespaceAndPath(...)` / `ResourceLocation.parse(...)` on 1.21.1) so preprocessor blocks stay centralized in one file.
   - **Networking:** Bridge the unified `CommonPackets.ALL` / `PacketDescriptor<T>` table (from Stabilisation Phase 4) directly to `CustomPacketPayload` + `StreamCodec` on 1.21.1 (`PayloadRegistrar` on NeoForge, `PayloadTypeRegistry` on Fabric).
   - **`ItemStack` NBT → `DataComponents`:** Migrate tagged stacks (especially `ContractItemHelper` contract packages and any custom item metadata) to `DataComponents.CUSTOM_DATA` or typed `DataComponentType<T>`.
   - **`BlockEntity` & `SavedData`:** Add `HolderLookup.Provider` parameter on `saveAdditional`, `loadAdditional`, `save`, and `load` via a tiny base helper / Stonecutter directive.
   - **GUI / Rendering / Menu minor changes:** Update `GuiGraphics` / `Screen` / `AbstractContainerScreen` / `ItemStack` API deltas where changed in 1.21.1.
   - **Resources & Data Packs:** Handle `1.21.1` plural-to-singular data folder renames (`recipes/` → `recipe/`, `loot_tables/` → `loot_table/`, `tags/blocks/` → `tags/block/`, etc.) via versioned resource packs / Gradle resource mapping.
   - **Optional Integrations:** Update Jade (`1.21.1` API) and Create (`1.21.1` optional compat adapter) so the mod still runs cleanly with or without either mod installed.
4. **Unified build & verification matrix:**
   - Add a root Gradle task (`buildAll`) that runs `:core:test`, versioned `:common:test`, and builds all four release JARs (`1.20.1-forge`, `1.20.1-fabric`, `1.21.1-neoforge`, `1.21.1-fabric`).
   - Update `.github/workflows/build.yml` (`workflow_dispatch`) to build and upload all 4 JARs in one run.

### Acceptance Criteria
- All 4 release JARs build cleanly from one checkout (`1.20.1` Forge & Fabric, `1.21.1` NeoForge & Fabric).
- `:core:test` and versioned tests pass across both Minecraft versions.
- Core gameplay loop (place Town Centre, place Platform Interface, spawn & transport tourists, earn Payment Board fares, run production/upgrades/contracts) verified in-game on all 4 loader/version targets.
