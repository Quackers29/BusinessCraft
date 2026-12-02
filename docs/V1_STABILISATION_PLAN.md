# BusinessCraft — v1.0 Stabilisation Plan

> **Baseline:** `main` at `6a95ea9` (post-PR #48 dead-code & vault cleanup).
> **Companion doc:** [MULTIVERSION_REFACTOR_PLAN.md](MULTIVERSION_REFACTOR_PLAN.md) covers extracting the pure-Java `:core` module, replacing ForgeGradle in `common`, and adopting Stonecutter for MC `1.21.1` (NeoForge + Fabric).

---

## 1. Current Baseline & v1.0 Scope

### Post-PR #48 Codebase Metrics
| Module / Slice | Files | Lines | Notes |
|---|---:|---:|---|
| `common/src/main/java` | 370 | 68,899 | Includes 39 showcase files (6,828 LOC) |
| `common/src/test/java` | 94 | 18,959 | **1,082 JUnit tests passing** |
| `forge/src/main/java` | 23 | 1,846 | Forge 1.20.1 loader shim |
| `fabric/src/main/java` | 25 | 2,309 | Fabric 1.20.1 loader shim |
| `vault/` | 11 | — | High-level overviews, decisions, and ideas only |

### Scope Rules
- **Shipping in v1.0:** Tourism, Platform Interfaces, Production, Upgrades/Research, and Autonomous Trading + Contracts (`SellContract` auctions + player courier / snail-mail delivery).
- **Kept, overhauled post-v1.0:** Manual Player Trading (`TradeMenu`, `TradeModalManager`, `TradeResourcePacket`, `PaymentResultPacket`, `BCModalInventoryScreen` in `TRADE` mode) — retained as the foundation for the planned **0% → 100% Town Influence / Company Takeover** mechanic.

### Completed Foundation
- [x] **Dead-code removal & vault trim** (PR #48, `6a95ea9`)
  - Removed 42 dead code/asset files (`error/`, `ui/state/`, `ui/components/display/`, `ui/components/input/`, `StorageMenu`, `Upgrade.java`, `TownScoreboardManager`, `CourierContract`, `AcceptContractPacket`, duplicate `FabricModEvents`, orphan textures) and unwired 27 files (−8,080 net LOC).
  - Trimmed `vault/` from 65 notes to 11 high-level overview/decision/idea notes (−5,410 net LOC).

---

## 2. Stabilisation Roadmap (4 Scoped PRs on MC 1.20.1)

These four PRs harden the mod for v1.0 before extracting `:core` and adding MC `1.21.1` so bugs are fixed once rather than twice.

---

### Phase 1 — Isolate `client/showcase` out of Production JARs — **DONE**
**Branch:** `refactor/isolate-showcase`

**Problem:** `client/showcase` is 39 files (6,828 LOC) currently compiled straight into release JARs, contains **8 `System.exit(...)` calls**, runs unconditional client tick hooks on every player's game, and reaches into **18 production files** (`TownInterfaceBlock`, `TouristEntity`, `BaseTownScreen`, `ContractBoardScreen`, `TownInterfaceScreen`, `TownLeaderboardScreen`, `PlatformManagementScreenV2`, `TouristScreen`, `ProductionTab`, `SettingsTab`, `StandardTabContent`, `UIGridBuilder`, `GridElements`, `GridState`, `BottomButtonManager`, `BusinessCraftForge`, `BusinessCraftFabric`, `ForgeEventCallbackHandler`, `FabricClientEventHooks`).

**Plan:**
- [x] 1. Introduce a minimal `DevShowcaseHooks` (`ServiceLoader`-backed SPI) interface in `common` whose default implementation is a pure no-op (JIT-inlined away in production).
- [x] 2. Replace direct `client.showcase.*` imports across production files with `DevShowcaseHooks` (and `UiButtonIds` for stable button IDs; headless `ProductionSimulation` moved to `common/src/test`).
- [x] 3. Move `common/src/main/java/com/quackers29/businesscraft/client/showcase/**` into a dedicated dev-only sourceSet (`showcase`) wired only into dev run tasks (`runClient`, `runServer`, `tools/showcase.sh`) and `:common:test`, and **excluded** from `jar` / `remapJar`.
- [x] 4. Verify no `System.exit` or `client.showcase` classes exist inside built Forge or Fabric release JARs (`jar tf` + bytecode check).

**Acceptance criteria:**
- [x] Zero `client/showcase` imports in `common/src/main`, `forge/src/main`, `fabric/src/main`.
- [x] `:common:test`, `:forge:build`, `:fabric:build` green; release JARs contain 0 `client/showcase` classes.
- [x] `tools/showcase.sh` still launches and runs cleanly via the dev sourceSet.

---

### Phase 2 — Fix v1.0 Gameplay, Economy & Contract Blockers
**Branch:** `fix/v1-gameplay-and-contracts`

Every item in Groups A & B below causes silent item loss, item/emerald duplication, or server crashes/DoS with production + contracts enabled in v1.0.

#### Group A — Item Loss & Duplication Fixes (DONE)
1. [x] **Overstacked `ItemStack` (>127) signed-byte wrap/wipe:** — **DONE**
   - **Where:** `RewardEntry.java`, `VisitorProcessingHelper.java`, `DistanceMilestoneHelper.java`, `ContractBoard.java`, `ContractItemHelper.java`.
   - **Bug:** Vanilla `ItemStack.save(CompoundTag)` stores `Count` as a signed `byte`. Counts `128–255` serialize negative and vanish on load; `256+` wrap mod 256 (e.g., a 320-food contract wraps to 64).
   - **Fix:** Split large rewards/cargo into valid `<= maxStackSize` stacks at creation time (and/or persist `int` count separately alongside the item template in `RewardEntry`).
2. [x] **`TownInterfaceBlock.setPlacedBy` block duplication:** — **DONE**
   - **Where:** `common/src/main/java/com/quackers29/businesscraft/block/TownInterfaceBlock.java` (`setPlacedBy`, line ~153).
   - **Bug:** Rejected placement calls `player.getInventory().add(stack.copy())`, duplicating `N -> 2N-1` blocks.
   - **Fix:** Mirror `PlatformInterfaceBlock.java` (`stack.grow(1)` in non-creative mode).
3. [x] **`TownPaymentBoard.removeFromBuffer` voids items on failure:** — **DONE**
   - **Where:** `common/src/main/java/com/quackers29/businesscraft/town/data/TownPaymentBoard.java` (`removeFromBuffer`, line ~200).
   - **Bug:** Mutates slots in-place while iterating and returns `false` if remaining count > 0, silently destroying already-removed items.
   - **Fix:** Pre-check total available count before mutating (atomic remove).
4. [x] **`TownBufferManager.syncBufferToTownData` skips `town.markDirty()`:** — **DONE**
   - **Where:** `common/src/main/java/com/quackers29/businesscraft/town/data/TownBufferManager.java` (`syncBufferToTownData`, line ~201).
   - **Bug:** Buffer changes can be lost on restart, duplicating claimed items.
   - **Fix:** Call `town.markDirty()` on every buffer mutation/sync.
5. [x] **NBT/durability stripped on overflow & exchange:** — **DONE**
   - **Where:** `PaymentBoardClaimPacket.java` and `PlayerItemExchange.java`.
   - **Bug:** Buffer overflow reconstructs `new ItemStack(item, count)` (stripping contract/enchant NBT); `PlayerItemExchange` strips NBT and repairs damaged tools.
   - **Fix:** Preserve full `ItemStack` NBT on overflow/return; reject damaged/enchanted items when matching plain resources or preserve tags consistently.

#### Group B — Contract Board v1 Blockers (DONE)
1. [x] **Permanent `courierCost` emerald escrow leak:** — **DONE**
   - **Where:** `common/src/main/java/com/quackers29/businesscraft/contract/ContractBoard.java` (lines ~327 and ~435–470).
   - **Bug:** Bidder escrows `bid + courierCost`, but auction settlement / outbid / snail-mail fallback leaks escrowed `courierCost`.
   - **Fix:** Track exact escrowed `(bid, courierCost)` per bidder on `SellContract`; refund full escrowed total on outbid/cancel, release `courierCost` to courier on delivery or refund/settle deterministically on snail-mail/expiry.
2. [x] **Insolvent bidder emerald minting:** — **DONE**
   - **Where:** `ContractBoard.addBid(...)` (lines ~435–470).
   - **Bug:** Deducts emeralds with a floor at 0 (does not reject insufficient funds), then refunds the full bid amount when outbid — minting infinite emeralds.
   - **Fix:** Validate `availableEmeralds >= deltaRequired` before accepting/raising a bid; abort if insufficient.
3. [x] **Bricked expired player-courier contracts:** — **DONE**
   - **Bug:** If a player accepts a courier job and never delivers before expiry, the contract stays stuck with cargo/escrow unresolved.
   - **Fix:** On courier delivery expiry, fall back to snail mail or cancel/return cargo + escrow cleanly.
4. [x] **Unbounded history & full-board sync broadcasts:** — **DONE**
   - **Bug:** Completed contracts accumulate forever in `ContractSavedData` and `ContractSyncPacket` broadcasts the entire board to all players on every update.
   - **Fix:** Prune/cap historical contracts (configurable retention/max count) and send scoped updates only to players viewing the board (or paged responses).
5. [x] **`RequestContractListPacket` int-overflow DoS:** — **DONE**
   - **Where:** `RequestContractListPacket.java` (lines ~69–76) & `ContractSummaryViewModelBuilder.java` (lines ~49–50).
   - **Bug:** `showAll = true` sets `effectivePageSize = Integer.MAX_VALUE`; with `page >= 1`, `page * pageSize` overflows negative -> `IndexOutOfBoundsException` on the server thread.
   - **Fix:** Clamp `page >= 0`, cap `effectivePageSize` to actual list size (never `Integer.MAX_VALUE`), and guard `startIndex >= totalCount`.
6. [x] **Wrong-town slot 0 cargo consumption:** — **DONE**
   - **Bug:** Dropping a contract item into slot 0 of the wrong town can consume/misroute cargo.
   - **Fix:** Validate destination town UUID before consuming the stack; reject and leave item intact if wrong town.

#### Group C — Tourism, Boundaries & Config Fixes
1. ✅ Done — **Overlapping platforms double-pay tourists & instant-arrive moving trains:**
   - **Where:** `VisitorProcessingHelper.java`.
   - **Fix:** Deduplicate detected tourists per tick (`Set<UUID>`), skip `villager.isRemoved()`, and enforce an already-arrived / dwell check before paying.
2. ✅ Done — **`touristExpiryMinutes = 0` insta-deletes tourists on tick 1:**
   - **Fix:** Treat `<= 0` as "never expire" (or clamp to a safe minimum with clear config semantics).
3. ✅ Done — **`TouristVehicleManager` non-passenger minecarts & brittle Create commands:**
   - **Bug:** Mounts tourists into chest/hopper/TNT `AbstractMinecart` subclasses; drives Create train boarding via Brigadier `/data get entity` + `/create passenger` string commands.
   - **Fix:** Restrict minecart mounting to `Minecart.class` (rideable empty minecart only); isolate Create train integration behind a clean optional-compat adapter (no chat/command execution spam).
4. ✅ Done — **Dead/unwired domain rules:**
   - Wire `TouristAllocationTracker.recordSpawn(...)` on spawn so population-proportional destination balancing actually works.
   - Wire `TownBoundaryService.checkBorderExpansion(...)` when border-expanding upgrades complete so towns cannot expand into neighbors.
   - Fix `ConfigurationService` single-thread hot-reload deadlock.
   - Reconcile `biomes.csv` `border:10` vs `general.defaultBorderRadius`: the config value is the only starting radius, and its bundled default is 10 so new towns stay the size they already had in practice. Placement uses that same radius on both sides.

**Acceptance criteria:**
- Dedicated JUnit regression tests added for every Group A/B/C fix.
- `:common:test` 100% passing; Forge + Fabric compile and smoke-test cleanly.

---

### Phase 3 — Forge/Fabric Parity, Idle Perf & Cache Leaks
**Branch:** `fix/loader-parity-and-perf`

#### Group A — Forge vs Fabric Parity
| Issue | Forge | Fabric | Fix |
|---|---|---|---|
| ✅ **BlockEntity registry IDs** | `businesscraft:town_interface`, `businesscraft:platform_interface` (`ForgeModBlockEntities.java`) | Switched to `businesscraft:town_interface`, `businesscraft:platform_interface` (`FabricModBlockEntities.java`) | **Done:** Switched Fabric directly to `town_interface` and `platform_interface` to match Forge (and future NeoForge). Keeps IDs 1:1 with block IDs, eliminates special-case migration code, ensures world portability across loaders, and aligns with the pre-1.0 no-legacy-save-migration decision in `vault/Town/Decisions/Town Centre and Platform Decisions.md`. |
| ✅ **Mouse scroll & ESC** | Normal vanilla scroll | Client mixins (`MouseHandlerMixin`, `KeyboardHandlerMixin`) dispatch to `FabricClientEventHooks` | **Done:** Replaced GLFW scroll callback overwrite and F4-only polling with client mixins on `MouseHandler#onScroll` and `KeyboardHandler#keyPress`. |
| ✅ **Creative tab event bus** | `BusinessCraftForge.onCreativeModeTabBuildContents` moved to `modEventBus` | Works | **Done:** Moved listener to `modEventBus`. |
| ✅ **ContractBoard tick & storage** | Anchored via `ContractBoardAnchor` + `ContractBoard.tickIfAnchor` | Anchored via `ContractBoardAnchor` + `ContractBoard.tickIfAnchor` | **Done:** Always anchor `ContractBoard` & `ContractSavedData` to `server.overworld()` and tick once per server tick on both loaders. |
| ✅ **Server shutdown save** | Calls `TownManager.onServerStopping()` | Calls `TownManager.get(level).onServerStopping()` in `SERVER_STOPPING` | **Done:** Added `TownManager.get(level).onServerStopping()` loop in `BusinessCraftFabric`. |
| ✅ **Fabric container/item parity** | `IItemHandler` works | `FabricItemHandlerHelper` implements `removeItem`/`removeItemNoUpdate`/`clearContent`; `ItemStorage.SIDED` registered; `RegistryHelper.getItem` returns `null` for unknown IDs | **Done:** Fixed `removeItem`, added `ItemStorage.SIDED` on Fabric, unified `RegistryHelper.getItem` contract. |
| ✅ **Fabric screen registration** | Standard `enqueueWork` | Deterministic `CommonClientSetup.registerScreens()` in `FabricClientSetup.onInitializeClient` | **Done:** Removed raw `Thread` retry loop and registered `MenuScreens` deterministically on client init. |
| ✅ **Tourist vehicle sound suppression** | Implemented on Forge (`ForgeTouristSoundEvents`) | Implemented on Fabric (`SoundEngineMixin`) | **Done:** Mirrored on Fabric via client `SoundEngineMixin`. |

#### Group B — Idle Performance & Memory/Cache Leaks (DONE)
1. [x] **1,378-chunk/frame idle world scan:** — **DONE**
   - **Where:** `TownBoundaryVisualizationRenderer` & `PlatformVisualizationRenderer`.
   - **Fix:** Early-return immediately when no visualization is active; when active, render directly from synced town/platform coordinates instead of scanning loaded chunks every frame.
2. [x] **Singleton `Block` holding per-town/world state:** — **DONE**
   - **Where:** `TownInterfaceBlock` indicator maps.
   - **Fix:** Move per-level/per-pos visualization state into a client-side level/render cache cleared on world unload/disconnect.
3. [x] **Shared static `tickCounter` across all players:** — **DONE**
   - **Where:** `PlayerBoundaryTracker.java` (lines ~25, ~56).
   - **Fix:** Use `player.tickCount % TRACKING_INTERVAL_TICKS == 0` (or per-player tracking) instead of a global static counter.
4. [x] **Client static caches leaking across servers/worlds:** — **DONE**
   - **Where:** `ClientGlobalMarket`, `ClientTownMapCache`, `TownDataCacheManager`, `VisitorHistoryManager.pendingOpen`.
   - **Fix:** Central `ClientStateReset.clearAll()` invoked on client disconnect / world unload on both Forge and Fabric.
5. [x] **Hot-path allocations in `Town.java`:** — **DONE**
   - **Fix:** Cache/inject `TownService` + `TownValidationService` instead of allocating `new TownService(new TownValidationService())` repeatedly.

---

### Phase 4 — Packet Codec Unification & Network Security — **DONE**
**Branch:** `refactor/packet-codec-and-security`

**Why in stabilisation (and directly enabling 1.21.1):** There are **58 `*Packet.java` classes** (56 concrete packets + 2 abstract bases) registered through hand-duplicated boilerplate across `PacketRegistry`, `ForgeNetworkMessages`, and `FabricNetworkMessages`. Unifying them behind one declarative descriptor both fixes security/desync issues for v1.0 and makes the MC `1.21.1` `CustomPacketPayload` + `StreamCodec` migration a single adapter change.

**Plan:**
- [x] 1. Define a unified `BCPacket` / `PacketDescriptor<T>` (`id`, direction `C2S`/`S2C`, `encode(T, FriendlyByteBuf)`, `decode(FriendlyByteBuf)`, `handle(T, PacketContext)`) and typed `PacketContext`. — **DONE**
- [x] 2. Replace duplicated Forge/Fabric packet registration lists with a single `CommonPackets.ALL` table consumed by both loaders; remove `PacketRegistry` and untyped `NetworkHelper` context shims. — **DONE**
- [x] 3. **Security & robustness audit across all C2S packets:** — **DONE**
   - [x] Enforce configurable reach check (`network.maxInteractionReach`, default 8.0) via shared `ServerPacketGuards` / `LoadedTownAccess` on every town/platform/block-entity-mutating C2S packet (and prevent unloaded-chunk force-loading).
   - [x] Clamp/validate all client-supplied ints, page indices, search radii, slot indices, item counts, bid amounts, enum values, and string lengths from `[network]` config values, using bounded `buf.readUtf(maxLen)` on C2S decode. Collection sizes on decode are bounded by remaining readable bytes (`ServerPacketGuards.readBoundedSize`).
   - [x] Enforce configurable permission/OP check (`network.adminPermissionLevel`, default 2) on `RequestTownDataPacket`.
   - [x] Fix ViewModel (`MarketViewModel`, `TownResourceViewModel`) and storage response (`BufferStorageResponsePacket`, `CommunalStorageResponsePacket`, `PersonalStorageResponsePacket`) stream alignment bugs and add parameterized round-trip encode/decode unit tests covering all 56 concrete packets in `CommonPackets.ALL`.

---

## 3. Post-v1.0 Feature Roadmap (Tracked, Out of Scope for v1.0)

- **Player Trading & Town Influence / Company Takeover (0% → 100%):**
  - Overhaul the retained `TradeMenu` / `BCModalInventoryScreen` (`TRADE` mode) UI and server economy flow.
  - Introduce player-town influence progression from 0% (autonomous town) to 100% (full player control / takeover).
- **VIP / Tourist Transport Contracts** (deferred from 0.9/1.0).
- **Future Tourism Ideas** (`vault/Tourists/Future Tourism Ideas.md`): Create Aeronautics vehicles, elevation-aware payouts, speed bonuses, advancements.
