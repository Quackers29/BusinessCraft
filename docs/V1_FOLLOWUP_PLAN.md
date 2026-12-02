# BusinessCraft — v1.0 Follow-Up Plan

> **Baseline:** `main` at `7fa67afc` (`0.9.0-alpha11`, post-v1.0 Stabilisation Phases 1–4, PRs #49–#54).

---

## 1. Current Baseline

### Post-PR #54 Codebase Metrics
| Module / Slice | Files | Lines | Notes |
|---|---:|---:|---|
| `common/src/main/java` | 347 | 62,907 | Production common logic (showcase isolated in PR #49) |
| `common/src/showcase/java` | 39 | 6,872 | Dev-only showcase/smoke sourceSet (excluded from release JARs) |
| `common/src/test/java` | 118 | 22,465 | **1,253 JUnit tests passing** (114 suites, 0 failed/skipped; verified via `./gradlew :common:test --no-daemon`) |
| `forge/src/main/java` | 23 | 1,765 | Forge 1.20.1 loader shim (`0` test files) |
| `fabric/src/main/java` | 28 | 2,114 | Fabric 1.20.1 loader shim (`0` test files) |
| Network packets (`CommonPackets.ALL`) | 56 | — | 31 C2S + 25 S2C (+2 abstract bases + `BCPacket` = 59 `*Packet.java`; 7 with no production sender, 1 legacy duplicate) |
| Config keys (`businesscraft.toml`) | 85 | — | 84 leaf keys + `[[milestones.rewards]]` (4 unused in production) |
| `vault/` | 11 | — | High-level overviews, decisions, and ideas |

### Scope Rules
- **Pre-alpha discipline:** No legacy/compat/migration code; no hardcoded gameplay/network/UI limits (all caps, intervals, and thresholds belong in config).
- **UI & Tourist rules:** UI toggles use light green = On (`UiTheme.ON_BG`), light red = Off (`UiTheme.OFF_BG`); tourists have no umbrella, parts stay inside body regions, and handheld items sit in the fist.
- **Cross-referenced (not duplicated):** PR #47 already plans the CSV real-minute retune (step 2), town UI production/upgrade numbers and refresh (step 3), town-only research (step 4), and town AI food/border/pop-cap/unbid-sell tuning (step 5).

---

## 2. Follow-Up Roadmap (7 Scoped PRs on MC 1.20.1)

Ordered by priority: **P0** (data loss, duplication, crashes, security) → **P1** (loader parity, persistence, desync, performance) → **P2** (config externalization, dead/legacy cleanup, UI/UX polish, tests/tools/docs).

---

### Phase 1 — Data Loss, Duplication & Crash Blockers — P0
**Branch:** `fix/v1-followup-data-and-crashes`

**Problem:**
- **Payment buffer hopper dup/wipe & NBT strip:** `BufferStoragePacket.java:148-176` mutates `town.addToCommunalStorage(...)` without calling `townInterfaceEntity.onTownBufferChanged()`. Because `TownBufferManager.java:128-156` skips syncing when `!isBufferMostlyEmpty()` (`totalItems >= 3`), the next hopper tick runs `syncBufferToTownData()` (`TownBufferManager.java:231-260`) and overwrites `TownPaymentBoard` with the stale handler—duplicating withdrawn items or wiping deposited items. Separately, `SlotBasedStorage.java:196-226` (`removeItem`) strips NBT/tags via `new ItemStack(item, toRemove)` and matches contract/enchanted stacks indiscriminately, and `ForgeItemHandlerHelper.java:229,279` strips all NBT in `SlotBasedItemStackHandler`.
- **Contract free-cargo dup & escrow lock:** `ContractBoard.java:36-37` resolves towns only via `TownManager.get(overworld)`. When `sellerTown == null` and `winnerTown != null` at auction close (`ContractBoard.java:346-389`), `releaseEscrow()` refunds 100% of the winner's emeralds (`380-384`), yet leaves `winningTownId` set so snail mail still calls `processContractDelivery()` (`525-547`) and grants the cargo for free. When `winnerTown == null`, the seller's escrowed goods are never returned (`367-385`); on no-bid expiry with `sellerTown == null` (`407-425`) or any `removeContract()` call (`85-95`), seller cargo escrow is leaked. Breaking a Town Centre (`TownInterfaceBlock.java:178-189`) neither drops slot 0 contents nor cancels active contracts on `ContractBoard`.
- **Forge client crashes on non-cancelable events:** `ForgeTouristSoundEvents.java:35` calls `event.setCanceled(true)` on `PlaySoundEvent` (not `@Cancelable` in Forge 47.1.0), throwing `UnsupportedOperationException` whenever a tourist vehicle sound is suppressed. `ForgeEventCallbackHandler.java:132` likewise calls `event.setCanceled(true)` on non-cancelable `InputEvent.Key`.
- **`TownInterfaceMenu.broadcastChanges()` NPE & 20 pkt/s spam:** `needsImmediateSync` starts `true` (`TownInterfaceMenu.java:42`) and is never cleared (`200-249`), sending `TownOverviewSyncPacket` every tick; line `207` calls `town.getHappiness()` without a `town != null` check, crashing the server tick if a town is removed while open.
- **Tourist trade reset, buffered arrival loss & reward eviction:** `TouristEntity.java:126,671-807` overrides `getOffers()` with `customOffers` but never serializes it in NBT, resetting 1-use trades on every chunk reload. `VisitBuffer.java:20,58-79` holds paid arrivals in memory after `VisitorProcessingHelper.java:217-280` has already discarded the tourist; `TownInterfaceEntity.setRemoved()` never flushes it, losing fares/milestones on unload/shutdown. `TownPaymentBoard.java:48-59` evicts oldest rewards at cap without prioritizing `CLAIMED`/`EXPIRED` entries, silently deleting unclaimed emeralds or courier cargo.
- **Defensive crash / CME hazards:** `TownInterfaceEntity.java:613,748` dereferences `level` without null guards; `PlatformTouristCleanup.java:48-61` calls `tourist.discard()` while iterating `level.getAllEntities()`; `TownUpgradeComponent.java:323-349` recurses in `raiseLevel()` with no cycle guard (`StackOverflowError` on cyclic `upgrades.csv`); `ContractDetailScreen.java:223,350` lacks empty-string/split-length checks; `BCPopupScreen.java:255` uncaught `NumberFormatException` on int overflow.

**Fix:**
- [x] Sync `TownBufferManager.onTownBufferChanged()` on every buffer mutation (`BufferStoragePacket`), preserve full `ItemStack` copies/tags in `SlotBasedStorage.removeItem` and `ForgeItemHandlerHelper.SlotBasedItemStackHandler`, and align `BufferStoragePacket` to operate on buffer storage directly.
- [x] Resolve towns across all server levels (or scope contracts explicitly to overworld towns), cancel/abort auction settlement cleanly when `sellerTown == null` or `winnerTown == null`, refund seller cargo escrow in `ContractBoard.removeContract()`, and drop slot 0 + cancel town contracts in `TownInterfaceBlock.onRemove()`.
- [x] Replace `event.setCanceled(true)` with `event.setSound(null)` in `ForgeTouristSoundEvents.java:35` and remove invalid `event.setCanceled(true)` on `InputEvent.Key` in `ForgeEventCallbackHandler.java:132`.
- [x] Clear `needsImmediateSync = false` and guard `town == null` in `TownInterfaceMenu.broadcastChanges()`.
- [x] Persist `customOffers` (or trade use counts) in `TouristEntity` NBT; flush `VisitBuffer` in `TownInterfaceEntity.setRemoved()` and server stopping; evict `CLAIMED`/`EXPIRED` entries before `UNCLAIMED` in `TownPaymentBoard.addReward()`.
- [x] Add null-`level` guards in `TownInterfaceEntity`, snapshot-before-discard in `PlatformTouristCleanup`, visited-set cycle guard in `TownUpgradeComponent.raiseLevel()`, and safe string/number parsing in `ContractDetailScreen` and `BCPopupScreen`.

**Acceptance criteria:**
- [x] Regression JUnit tests cover buffer hopper sync, NBT preservation, contract missing-seller/buyer/cancel escrow, `TouristEntity` offer persistence, `VisitBuffer` flush, `TownPaymentBoard` eviction order, and `TownUpgradeComponent` cycle safety.
- [x] Forge sound suppression runs without `UnsupportedOperationException`; `:common:test`, `:forge:build`, `:fabric:build` green.

**Implementation notes:**
- Buffer: `CommunalStoragePacket` mutates the same buffer and had the same missing sync, so it is fixed too. The "only sync when nearly empty" rule in `TownBufferManager` is gone. Removal by item type takes only plain stacks; `BufferStoragePacket` removal takes the exact stack from the addressed slot. The server branch of `PaymentBoardMenu.processBufferStorageRemove` is only reached from the client screen and was left alone.
- Contracts: when a Town Centre is broken, a sale that town has already been paid for is still delivered to the buyer; cancelling it would take goods the buyer paid for.
- Tourist offers: vanilla already wrote an `Offers` tag through `getOffers()`, but it was read into a field the override ignores, so the claimed reset was real. They are now saved and read under `TouristOffers`.
- Town overview: sent once on opening, then once a second, so research progress on an open screen keeps updating.
- Test coverage limits: the Forge event fixes have no JUnit test (the Forge module has no test source set) and were checked by compile and inspection, not in a live client. The Forge storage wrapper, `TownInterfaceBlock.onRemove`, the `TownInterfaceEntity` null guards and flush hooks, and the `TouristEntity` save/load calls need a live world; the tests cover the common classes they delegate to.

---

### Phase 2 — Security, Menu Validation & Config Hardening — P0
**Branch:** `fix/v1-followup-security-and-config`

**Problem:**
- **Active trade exploit & item voiding (when `trading.enabled = true`):** `TradeResourcePacket.java:137-233` credits `town.addResource(...)`, drains town currency (`185-224`), and skews `GlobalMarket` prices using client-supplied `itemToTrade` with zero server-side inventory consumption or `player.containerMenu` check, and narrows `(int) paymentAmt` (`190`) unsafely. `TradeMenu.java:53-79,125-153` never overrides `removed(Player)` (voiding items left in input/output slots), extracts `SLOT_INPUT` client-side only, and `ClientPacketHandler.java:103-115` inserts payment emeralds client-side only (ghost items). *(Fixes security/duplication on the retained trade flow; UI/feature overhaul stays post-v1.)*
- **Unvalidated menu `stillValid` & click bypasses:** `PaymentBoardMenu.java:119-121` (bound to live `TownInterfaceEntity.getBufferHandler()` slots `0–17`), `TradeMenu.java:83-85`, and `ContractBoardMenu.java:65-67` return `true` unconditionally—allowing remote item extraction from anywhere. `TownInterfaceMenu.java:191-193` hardcodes `< 64` without dimension/chunk/block checks; `PlatformInterfaceMenu.java:35-41` calls `level.getBlockEntity(pos)` before checking reach/chunk/dimension (force-loading unloaded chunks); `TouristMenu.java:41,79-127` uses `64.0 * 64.0` (64 blocks, ignoring `maxInteractionReach`), omits dimension checks, and skips `stillValid`/`isAlive` in `clickMenuButton`. `PaymentBoardScreen.java:770-778` allows `THROW`/`SWAP` clicks on withdrawal-only buffer slots without server sync.
- **Cross-dimension / force-load & packet amplification gaps:** `PlatformPathHandler.java:48-54` + `PlatformPathSessions.java:14-24` omit dimension tracking and `level.hasChunkAt()`, allowing chunk force-loading in any dimension. `BidContractPacket.java:47-96` has no board-open/reach check and `ContractBoard.handleCourierAcceptance` (`ContractBoard.java:283-289`) omits a dimension check. `RequestContractListPacket.java:85-88` (`showAll=true`) sets `effectivePageSize = board.getContracts().size()`, bypassing `maxContractPageSize`. Opening a Contract Board sends full unpaginated `ContractSyncPacket` twice (`ContractBoardMenu.java:35-38`, `OpenContractBoardPacket.java:75-78`).
- **Command permission & safety gaps:** `ClearTownsCommand.java:14`, `ClearContractsCommand.java:19`, `DumpTownDataCommand.java:42`, and `ProductionDebugCommand.java:23` hardcode `hasPermission(2)` instead of `ConfigLoader.adminPermissionLevel`. `ClearContractsCommand.java:25-40` mutates private `ContractBoard.INSTANCES` via reflection without loading the overworld board, refunding escrow, or syncing clients; `ClearTownsCommand.java:19` only clears the sender's dimension.
- **Config crash, div-by-zero exploit & hot-reload races:** `ConfigLoader.java:253,260,296,298,307-310` reads double keys with `config.getOrElse` instead of `readDouble()`, so integer TOML values (e.g. `touristExpiryMinutes = 60`) throw `ClassCastException` and abort `loadConfig()` before `loadRegistries()` (`362`). `economy.metersPerEmerald` (`294`) and `production.dailyTickInterval` (`319`) lack `> 0` validation (`metersPerEmerald = 0` yields `Integer.MAX_VALUE` emeralds in `TouristPaymentCalculator.java:41`). `ResourceRegistry.java:18`, `ProductionRegistry.java:22-24`, `UpgradeRegistry.java:18`, `BiomeRegistry.java:18-20`, and `ConfigLoader.milestoneRewards` (`81`) are unsynchronised `HashMap`s cleared in-place during hot-reload while client/server threads read them, and `ConfigLoader` fields are non-`volatile`. `ConfigurationService.java:228-243` updates `lastModified` inside the 250ms delayed task (breaking debounce) and `shutdown()` (`258-285`) is never called. Both loaders invoke `ConfigLoader.loadConfig()` twice on startup (`BusinessCraftForge.java:131`, `BusinessCraftFabric.java:76` vs `ConfigLoader.java:196-201`). `general.craftableTownInterface = false` does not disable `data/businesscraft/recipes/town_interface.json:1-17`.

**Fix:**
- [x] Make `TradeResourcePacket` server-authoritative (consume real items from `TradeMenu`/`PlayerItemExchange`, grant real emeralds server-side, validate menu/count/bounds) and return remaining items in `TradeMenu.removed()`.
- [x] Enforce `ServerPacketGuards.withinReach`, `player.level() == level`, `level.hasChunkAt(pos)`, and block/entity liveness across all menus (`PaymentBoardMenu`, `TownInterfaceMenu`, `PlatformInterfaceMenu`, `TouristMenu`, `ContractBoardMenu`, `TradeMenu`); reject non-withdrawal clicks (`SWAP`/`THROW`) on `PaymentBoardMenu`/`PaymentBoardScreen` buffer slots.
- [x] Store `ResourceKey<Level>` in `PlatformPathSessions` and guard `hasChunkAt` in `PlatformPathHandler`; enforce dimension check in `ContractBoard.handleCourierAcceptance` and clamp `RequestContractListPacket` `showAll` by `maxContractPageSize`; stop double-sending `ContractSyncPacket` on open.
- [x] Route all 4 commands through `ServerPacketGuards.adminPermissionLevel()`, replace `ClearContractsCommand` reflection with a proper `ContractBoard.clearAll(ServerLevel)` that refunds escrow and syncs viewers.
- [x] Switch all double config reads in `ConfigLoader` to `readDouble()`, clamp `metersPerEmerald` and `dailyTickInterval` to `>= 1`, make `ConfigLoader` fields `volatile` and swap immutable map snapshots in all registries/`milestoneRewards`, fix `ConfigurationService` debounce and call `shutdown()` on server/client stop, eliminate duplicate startup `loadConfig()`, and gate or clarify `craftableTownInterface` vs `town_interface.json`.

**Acceptance criteria:**
- [x] Unit tests verify `TradeResourcePacket` consumes real inventory items, all menu `stillValid` reject out-of-reach/cross-dimension/unloaded targets, `ConfigLoader` accepts integer TOML values for double keys and rejects `metersPerEmerald <= 0`, and hot-reload publishes immutable registry snapshots.

**Implementation notes:** `TradeMenu` only ever existed on the client, so the server now opens it (`OpenTradeMenuPacket`) and slot sync carries the payment; `PaymentResultPacket` was removed. `metersPerEmerald` and `dailyTickInterval` values below 1 fall back to the defaults rather than being raised to 1, because a divisor of 1 would still pay one emerald per block. `BidContractPacket` also requires an open contract board in reach.

---

### Phase 3 — Forge/Fabric Parity, Persistence & Lifecycle Leaks — P1
**Branch:** `fix/v1-followup-loader-parity-and-persistence`

**Problem:**
- **Broken freshly placed `TownInterfaceBlock` capabilities on Forge:** `TownInterfaceBlock.java:110-112` constructs `new TownInterfaceEntity(pos, state)` directly instead of delegating to `BlockEntityType.create(pos, state)`. Newly placed Town Centres on Forge never instantiate `ForgeTownInterfaceEntity` until chunk reload, and `TownInterfaceEntity.java:412,431,448,552` checks `bufferHandler instanceof Container` (always false for Forge's `ItemStackHandler`), breaking both capabilities and hopper extraction until reload.
- **Fabric event & lifecycle parity gaps:** `FabricClientEventHooks.java:68-77` registers `UseBlockCallback` to send `OpenTownInterfacePacket` on right-clicking `TownInterfaceBlock` without `world.isClientSide()`, sneak, or path-mode checks—duplicating `TownInterfaceBlock.use()` and firing on the integrated server thread. `FabricClientEventHooks.java:59-66` never fires `levelUnloadCallbacks` on client dimension changes (Forge fires `LevelEvent.Unload` at `ForgeEventCallbackHandler.java:101-116`). Conversely, Forge lacks `PlayerRespawnEvent` (`FabricEventCallbackHandler.java:92-96`), and right-click hand filtering differs (`ForgeEventCallbackHandler.java:84-99` vs `FabricEventCallbackHandler.java:114-128`).
- **Loader helper & networking parity gaps:** `FabricItemHandlerHelper.java:101-106` returns an unrestricted `SimpleContainer` for buffer handlers (Forge blocks insertion at `ForgeItemHandlerHelper.java:93-127`), `deserializeNBT` (`135-148`) does not clear prior slots, and `extractItem` (`151-171`) lacks `amount <= 0` guard. `ForgeModMessages.java:71-73` calls `level.getChunkAt(pos)` (force-loading unloaded chunks); `FabricModMessages.java:9,77-83,92,98-104,177` double-enqueues work and imports client-only `ClientPlayNetworking` in a common/server-loaded class. `FabricClientSetup.java:42-44` bypasses `CommonClientSetup.registerLayerDefinitions`, and `ForgeNetworkHelper.java:27-35` ignores `OpeningDataWriter` on the 3-arg `openScreen`.
- **Persistence & domain logic gaps:** `TouristDestinationLearning.java:29-31,63-145` mutates learned routes without `townInterface.setChanged()`. Missed `markDirty()`/`setChanged()` calls exist in `Town.java:163-169,900-931` (`setHappiness`, `adjustHappiness`, `setName`, `setPopulation`, `setTouristSpawningEnabled`, `addVisitor`), `ContractBoard.java:322-332` (`sellerTown.markDirty()`), `TownInterfaceEntity.java:444-483,549-557` (slot 0 `WorldlyContainer`), `TownTradingComponent.java:42-52,118-136`, and `TownUpgradeComponent.java:58-63`. `TownInterfaceEntity.java:495-500,1022-1051` accepts and destroys arbitrary non-resource/enchanted items in slot 0. `TownProductionComponent.java:232,379,392` truncates fractional amounts via `(long)`, and `TownTradingComponent.java:54-137` does not handle `"wu"` for upgrade costs (`TownUpgradeComponent.java:151,205,219`). `TouristEntity.java:767-769,805-806` omits `DATA_DISTANCE_TRAVELED` on load. `ContractSavedData.java:59-66` can clobber `GlobalMarket` with legacy `marketPrices`.
- **Cross-world / dimension static leaks:** `BusinessCraftForge.java:163-179` and `BusinessCraftFabric.java:148-157` never clear `PlatformPathSessions`, `PlayerBoundaryTracker`, `TouristAllocationTracker` (`19`), or `GlobalMarket` (`13,22-28`, retains `MarketSavedData` callback); `TouristVehicleManager.java:33,122,152` never prunes `lastVehiclePositions`; `TownManager.java:34` and `ContractBoard.java:19` never evict unloaded dynamic dimensions.

**Fix:**
- [x] Delegate `TownInterfaceBlock.newBlockEntity` to `PlatformAccess.getBlockEntities().getTownInterfaceEntityType().create(pos, state)` and bridge `TownInterfaceEntity` `WorldlyContainer` buffer access through `ItemHandlerHelper` on both loaders.
- [x] Remove the duplicate `UseBlockCallback` from `FabricClientEventHooks.java:68-77`; add client dimension-change reset on Fabric, `PlayerRespawnEvent` on Forge, and unify right-click hand filtering.
- [x] Align `FabricItemHandlerHelper` insertion restriction / `deserializeNBT` / `extractItem`, remove `getChunkAt` from `ForgeModMessages.sendToAllTrackingChunk`, isolate client networking registration in `FabricModMessages` without double-enqueue, and align `FabricClientSetup` and `ForgeNetworkHelper`.
- [x] Add missing `setChanged()`/`markDirty()` calls across `TouristDestinationLearning`, `Town`, `ContractBoard`, `TownInterfaceEntity`, `TownTradingComponent`, and `TownUpgradeComponent`; restrict slot 0 to valid plain resources or contract cargo; handle `"wu"` in `TownTradingComponent` and fractional accumulation/rounding in `TownProductionComponent`; sync `DATA_DISTANCE_TRAVELED` on `TouristEntity` load; remove `ContractSavedData` legacy `marketPrices` overwrite.
- [x] Register a unified server-stop / dimension-unload reset clearing `PlatformPathSessions`, `PlayerBoundaryTracker`, `TouristAllocationTracker`, `GlobalMarket`, `TownManager`/`ContractBoard` unloaded levels, and bounded pruning in `TouristVehicleManager.lastVehiclePositions`.

**Acceptance criteria:**
- [x] Newly placed Town Centre supports hopper/pipe extraction immediately on both Forge and Fabric without chunk reload.
- [x] Fabric right-click opens Town Centre once; dimension travel clears client render state on both loaders; learned routes and town mutations survive restart.

**Implementation notes:**
- Acceptance criteria are covered in code and unit tests; hopper extraction on a freshly placed block, single right-click open, dimension travel and save/reload are confirmed in game by the server smoke run, not by unit tests.
- Fabric API has no client level change event, so dimension changes are reported by a `Minecraft#setLevel` mixin.
- `ContractSavedData`'s `marketPrices` field was never saved, so the field and its loader were removed outright; `GlobalMarket` persists through `MarketSavedData` only.
- The unused Forge `TOURIST_VEHICLE_MANAGER` static was removed. Each Town Centre's own vehicle manager is bounded by `vehicles.positionRetentionSeconds` and `vehicles.maxTrackedVehicles`.
- The static reset runs on server *stopped*, after the save: clearing `GlobalMarket` on *stopping* would write empty prices.

---

### Phase 4 — Unloaded-Chunk Force-Loading, Client Desync & Performance — P1
**Branch:** `fix/v1-followup-perf-and-desync`

**Problem:**
- **Server-side unloaded-chunk force-loading:** `PlatformInterfaceEntity.java:116,174,215-223` calls `level.getBlockEntity(townCentre)` every 40 ticks with no `level.isLoaded(townCentre)` guard, force-loading the Town Centre chunk every 2 seconds whenever a platform chunk is loaded alone. `TouristDestinationLearning.java:151-161,185-191` calls `level.getBlockEntity(pos)` without `isLoaded`, force-loading origin chunks on every arrival/pass/expiry and force-loading *every town in the dimension* on town removal (`purgeTownFromAllPlatforms`). `TownInterfaceEntity.java:1200-1210` (`releasePlatformsForRemovedTown`) explicitly calls `serverLevel.getChunkAt(interfacePos)`, contradicting its own javadoc.
- **Client/server state desyncs:** `TownPlatformDataResponsePacket.PlatformInfo` (`146-168`) and `ClientPacketHandler.platformTag()` (`194-214`) omit `destinationMode`, reverting ANY/SPECIFIC platforms to `"Auto"` on sync. `SetPlatformDestinationPacket.java:112-165` manually builds `RefreshDestinationsPacket` without `destinationMode` or `learnedRoutes`. `ClientSyncHelper.java:516-558` broadcasts `BufferSlotStorageResponsePacket` (which has no `townId`) to *all* players in the level (even when `bufferChanged == false` at `TownBufferManager.java:258-260`), corrupting Payment Board displays across towns. `SetTownNamePacket.java:99-114` clears client caches directly from the server thread. `PaymentBoardMenu.java:211-290` leaves `slot.index == 0` on reconnected buffer slots and calls `PlatformAccess.getClient()` on the server. `TownInterfaceMenu.java:60,87,331-361` initializes `SimpleContainerData(0)`, so client `getMaxTourists()` always returns hardcoded `5`.
- **Hot-path performance & packet spam:**
  - `TownProductionComponent.java:62,113-135,173-345,727-821` runs regex `expr.split("\\*")` and streams `ContractBoard.getContracts()` inside `outputBlockReason()` and nested `surplus` checks every tick (`O(towns * recipes^2 * contracts)`).
  - `Town.java:216-219` + `TownResearchAI.java:25-65,191-343` re-scores all upgrades (`O(upgrades^2 * recipes)`) every 20 ticks per town *(coordinate with PR #47 step 5)*.
  - `TownInterfaceEntity.java:260-283,672-681,879-900,1043-1050` rebuilds all 4 ViewModels (including `TouristUiSummaries` AABB scans) before checking whether any player is within `SYNC_RADIUS_SQR`, and during slot-0 drain sends 40 `sendBlockUpdated` + 20 `TradingViewModelSyncPacket` per second (`updateClientResourcesFromTown` called twice at `886-887`). `TownInterfaceEntity.java:380-382` leaks an unused Netty `Unpooled.buffer()` per menu open.
  - `MarketViewModelBuilder.java:52-119` scans the entire Minecraft item registry with linear `ResourceRegistry.getAllFor(item)` and transmits every unpriced default item on every login and Town UI open.
  - `ContractBoard.java:164-186,335-336` allocates list copies every server tick even when idle. Shared static `DecimalFormat` instances (`TradingViewModelBuilder.java:22-23`, `ContractSummaryViewModelBuilder.java:17`, `ContractDetailViewModelBuilder.java:13`) are not thread-safe.

**Fix:**
- [x] Guard `level.isLoaded(...)` in `PlatformInterfaceEntity.refreshLink()`/`syncLamp()`, `TouristDestinationLearning.townInterfaceAt()`, and `TownInterfaceEntity.releasePlatformsForRemovedTown()` (remove `getChunkAt`; lazily prune removed town IDs when platforms load).
- [x] Add `destinationMode` to `TownPlatformDataResponsePacket` and `ClientPacketHandler.platformTag()`; make `SetPlatformDestinationPacket` use `RefreshDestinationsPacket.sendForPlatform(...)`; include `townId` (or filter recipients to viewers of that town) in `BufferSlotStorageResponsePacket` and drop no-op broadcasts; remove server-thread client cache calls in `SetTownNamePacket`; fix `PaymentBoardMenu` slot indices and server-side reward access; populate `TownInterfaceMenu` `ContainerData` cleanly.
- [x] Pre-parse recipe expressions at load time and cache per-tick in-transit counts in `TownProductionComponent`; gate ViewModel builds behind player-in-radius check and coalesce slot-0 updates in `TownInterfaceEntity` (and drop the unused `Unpooled.buffer()`); build `MarketViewModel` only from `ResourceRegistry`-mapped items; short-circuit idle `ContractBoard.tick()`; replace static `DecimalFormat` with `ThreadLocal` or local instances.

**Acceptance criteria:**
- [x] Unit tests cover `TownPlatformDataResponsePacket` `destinationMode` round-trip, scoped buffer broadcasts, and `isLoaded`-guarded platform/learning lookups.
- [x] No unloaded-chunk force-loading occurs on platform ticks, tourist arrivals/expiries, or town removal; slot-0 drain no longer double-sends block updates.

**Notes (as implemented):**
- Guarding the lookups alone would have lost AUTO learning whenever the origin town was unloaded, so those results are queued on the town (`PendingRouteEvents`) and applied when it ticks.
- `PlatformInterfaceEntity.onBroken` and `PlatformInterfaceBlock` placement still load the Town Centre chunk on purpose: both are one-off player actions, and skipping the break would orphan the platform in the town.
- `BufferSlotStorageResponsePacket` keeps its shape; recipients are filtered to viewers of that town's Payment Board instead of adding `townId`. The unused legacy `notifyBufferStorageChange` was removed.
- `TownResearchAI` is unchanged. The want calculation that calls it is throttled (`research.wantsIntervalTicks`). PR #47 is a plan document only, so there is no code conflict.

---

### Phase 5 — Externalize Hardcoded Limits & Remove Dead/Legacy Code — P2
**Branch:** `fix/v1-followup-config-and-dead-code`

**Problem:**
- **Hardcoded limits violating project config rule:**
  - Town & platforms: `PlatformManager.java:24` (`MAX_PLATFORMS = 10`), `PlatformPlacement.java:15` (`MIN_SEPARATION = 5`, also baked into `en_us.json:9-10`), `Town.java:99,217` (`MAX_HISTORY_SIZE = 50`, `wantCalculationCooldown = 20`), `TownValidationService.java:22,188,196` (`MAX_TOWN_NAME_LENGTH = 50` contradicting `ConfigLoader.maxTownNameLength = 30`, resource caps), `BCPopupScreen.java:178` (`setMaxLength(100)` ignoring `maxTownNameLength`), `RefreshDestinationsPacket.java:138,153,162` & `SetPlatformDestinationPacket.java:136,151` (`Math.min(5, ConfigLoader.touristAutoMaxLearnedTowns)` silently caps the config!).
  - Payment board & contracts: `TownPaymentBoard.java:26-27,252` (`MAX_REWARDS = 100`, 7d expiry, 30d purge), `TownContractComponent.java:22-23,82,152,162,176,337,424-425,465,473` (`CHECK_INTERVAL = 100`, `MAX_ACTIVE_CONTRACTS = 3`, bid multipliers `3.0f`/`5.0f`, max sell `10000`, price clamps), `ContractBoard.java:284,654` (`boundaryRadius + 10`, `distance / 10.0`), `SellContract.java:45-46,239-241` (`10_000_000L`, `1_000_000f`), `GlobalMarket.java:17,20,69` (`MIN_PRICE`, `FAILED_AUCTION_DROP_RATE`, EMA `0.9f/0.1f`), `ProductionRegistry.java:149` (`20.0f * effort`), `TownUpgradeComponent.java:68-69,80` (`0.1f`, `aiCheckCooldown = 200`), `TownProductionComponent.java:670-674` (`50.0f`).
  - Tourism, tracking & rendering: `VisitorProcessingHelper.java:49` (`MAX_TRAVELED_DISTANCE_MULTIPLIER = 2.0`), `VisitBuffer.java:20` (`1000ms`), `TouristSpawningHelper.java:87` (`3` attempts), `TouristEntity.java:103,110-111,118-119`, `TownInterfaceEntity.java:142` (`64`), `TownNotificationUtils.java:27` (`64`), `PlatformInterfaceEntity.java:148,219` (`32`, `40` ticks), `PlayerBoundaryTracker.java:22-23,65` (`2000ms`, `10` ticks, `distSqr < 16`), `ClientPacketHandler.java:226` (`128`), `VisualizationManager.java:82-83,130-156`, `PlatformVisualizationRenderer.java:46,141,164`, `TownBoundaryVisualizationRenderer.java:28,132`, `TownDataCacheManager.java:280,397,436` (stale `50f` border / `24000` fallbacks).
- **Unused config keys (4):** `vehicles.vehicleSearchRadius` (`ConfigLoader.java:29,252,484`), `tourists.populationPerTourist` (`45,258,494`), `tourists.maxPopBasedTourists` (`46,259,496`), and `trading.tickInterval` (`89,328,634`) are loaded, saved, and shipped in `businesscraft.toml` but never read.
- **Dead packets & test-only prod class:** 7 concrete packets in `CommonPackets.ALL` are never constructed outside their own decode/tests, so have no production sender (`SetPlatformPathPacket`, `CommunalStoragePacket`, `CommunalStorageResponsePacket`, `PersonalStoragePacket`, `PersonalStorageRequestPacket`, `PersonalStorageResponsePacket`, `ToggleTouristSpawningPacket`; note `CommunalStorageResponsePacket` and `PersonalStorageResponsePacket` also lack branches in `ClientPacketHandler.java:49-69`). Separately `BufferStorageResponsePacket` is still sent by `ClientSyncHelper.java:520-525` (commented "legacy") alongside `BufferSlotStorageResponsePacket`, which supersedes it: a duplicate sync to retire, not dead. `town/data/TouristRouteDiscoverySimulator.java` is referenced only by `TouristRouteDiscoverySimulatorTest`.
- **Pre-alpha legacy/migration & dead code:** `Town.java:41-42,145,175-192,563-577,717-735,757-761,783-802,863-864,963-977` (`legacyVisitHistoryMigrated`, `importLegacyVisit`, `communalStorage` migration, `escrow` fallback, legacy town `pathStart`/`pathEnd`), `NBTDataHelper.java:39-52` (unreachable migration branch), `ConfigValidator.java:51,68-106` (legacy biome column-order check leaking dev CLI text `"showcase-play --production"`), `ClientGlobalMarket.java:17,40-51` (`@Deprecated` unused map), `ContractBoardScreen.java:126-135` (`@Deprecated updateContracts`), `TownDataCacheManager.java:242-276,283-330,370-423,459-472,518-525,588-606` (dead/no-op getters & deprecated wrappers), `ButtonActionCoordinator.java:148-171,312-344` (`TODO` save/reset stubs), `StandardTabContent.java:42,150-152,309-356` (`CUSTOM_LIST` from removed `PopulationTab`), `ProductionTab.java:9,92,276-286` (`UpgradeDisplayEntry`), `BCModalGridFactory.java:139-238,265-270`, `VisualizationManager.java:121-124,134-152`, `TownManager.java:320-355` (`saveAllTowns`, `loadAllTowns`, `clearGhostTowns`), `BusinessCraftForge.java:94,175,216-221` (unused static `TOURIST_VEHICLE_MANAGER`), `FabricModBlockEntities.java:65` (unreachable `Thread.sleep(1000)`).

**Fix:**
- [x] Move the gameplay, economy, platform, payment-board, contract, tourist, and visualization limits above into `businesscraft.toml` / `ConfigLoader` (with positive/range validation), unify `MAX_TOWN_NAME_LENGTH` and `BCPopupScreen` max length with `ConfigLoader.maxTownNameLength`, format `en_us.json:9-10` dynamically with config values, and remove the `Math.min(5, ...)` cap in `RefreshDestinationsPacket`/`SetPlatformDestinationPacket`.
- [x] Delete the 4 unused config keys from `ConfigLoader.java` and `businesscraft.toml`.
- [x] Remove the 7 unsent packets from `CommonPackets.ALL` and source, and retire the legacy `BufferStorageResponsePacket` send in `ClientSyncHelper` in favour of `BufferSlotStorageResponsePacket` (keeping only packets actively used or required by retained post-v1 `TradeMenu`), and move `TouristRouteDiscoverySimulator.java` to `common/src/test`.
- [x] Remove all pre-alpha legacy/migration paths and confirmed dead methods/fields listed above.

**Acceptance criteria:**
- [x] Every key in `businesscraft.toml` has at least one production reader; `PacketCodecRoundTripTest` passes against the pruned `CommonPackets.ALL`; zero legacy migration branches remain in `Town`, `NBTDataHelper`, or `ConfigValidator`.

**Notes (as implemented):**
- `Town`'s `wantCalculationCooldown` was already replaced by `research.wantsIntervalTicks` (Phase 4), and the courier pickup margin was already `contracts.courierPickupMargin` (Phase 2), so neither got a new key.
- The `SetPlatformDestinationPacket` learned-town cap went away with Phase 4's shared `sendForPlatform`; the remaining cap in `RefreshDestinationsPacket` is removed.
- `TouristRouteDiscoverySimulator` was deleted with its test instead of moved: nothing else used it.
- `BusinessCraftForge`'s static `TOURIST_VEHICLE_MANAGER` no longer existed.
- `getCachedResearchSpeed` and `getResearchSpeedTooltip` are used by the Overview tab, so they stay (no longer marked deprecated). Display placeholders shown before a view-model arrives (happiness 50%, population cap 10) are not limits and stay.
- Follow-up, not done here: `TownDataCacheManager.updateOverviewData` is empty, which makes the client side of `TownOverviewSyncPacket` a no-op. Retiring that packet, `ClientHelper.updateTownOverviewData` and `OverviewSyncSchedule` (`general.overviewRefreshTicks`) is a separate change.
- Not in the list but removed as dead: unused tab helpers in `ButtonActionCoordinator`, the market price map in `ContractSyncPacket`/`ContractListSyncPacket`, and the market price send on opening a Town Centre.

---

### Phase 6 — UI/UX Polish, Toggle Colours & Client Lifecycle — P2
**Branch:** `fix/v1-followup-ui-ux-polish`

**Problem:**
- **Broken refreshes & screen lifecycle:** `OverviewTab.java:101-108` (`update()`) is commented out, so town renames and cache invalidation never refresh Overview *(distinct from PR #47 step 3 production/upgrade numbers)*. `BaseTownScreen.java:460-471` cleans up and sends `PlayerExitUIPacket` in `onClose()` instead of `removed()`, skipping both when switching screens via `setScreen()`. `PlatformInterfaceScreen.java:167-174,654-670` falsely shows `"This platform is inactive"` when the Town Centre chunk is beyond client render distance, and `toggleDestination()` (`580-593`) flips stale client BE state instead of `destination.enabled`. `PaymentBoardScreen.java:346,363,806-812` fails to enable/disable scrolling dynamically when rewards cross 3 rows and refreshes UI before `menu.updateCachedRewards()` (`ClientPacketHandler.java:151-152`). `PlatformManagementScreenV2.java:137` omits `+ 1` for the header row (clipping the last platform). `TownMapModal.java:169` wipes pre-loaded `allTowns` in `init()`.
- **Broken controls, layout & formatting:** `BCPopupScreen.java:350` vs `474` has a 4px vertical hitbox mismatch (`padding = 16` in render vs `20` in `mouseClicked`); `TownNamePopupManager.java:59-65,101-103,125-130` accepts whitespace-only names, leaves `BaseTownScreen.activePopup` stale on close, and returns `"Unknown Town"` instead of `menu.getTownName()`. `ContractBoardScreen.java:55-57,220-226` has no next/previous page buttons (contracts past page 1 in Auction/Active are unreachable). `ContractDetailScreen.java:290,342,361,369-374` ignores `maxChars` in `truncate()` (overflowing bid rows) and renders a duplicate `"Status:"` label. `StandardTabContent.java:219-222,282-296` scrambles `ResourcesTab` order (`Collectors.toMap` -> `HashMap`) and triggers tooltips for scrolled-off rows. `TownLeaderboardScreen.java:365-376` + `GridInput.java:164-192` opens `TownDetailScreen` when clicking the scrollbar. `BCModalGridFactory.java:250-253` uses `SimpleDateFormat` in OS timezone instead of `BCTimeUtils`.
- **Toggle colours & contrast:** `GridElement.java:26-27` / `GridPainter.java:350-389` default grid toggles to blue/gray instead of light green/light red (`UiTheme.ON_BG`/`OFF_BG`). `GridPainter.java:228` draws white text on the gold `Contracts` button (`BottomButtonManager.java:211`). `BCModalInventoryScreen.java:292-298` draws dark `ON_FG` text on dark `BUTTON_HOVER` background when hovering the active Trade button. `PlatformInterfaceScreen.java:290` pairs green (`ON_BG`) with `"Disable platform"` (state colour vs inverted action verb).
- **World visualization, debug overlay & `ClientStateReset` gaps:** `TownBoundaryVisualizationRenderer.java:43,88-98` sends `BoundarySyncRequestPacket` before `ClientTownIndicatorCache.track(pos)`, dropping fast first-frame replies. `VisualizationManager.java:196-207,242` iterates synchronized lists without locking. `TownDebugOverlay.java:15-26,158-183` is missing from `ClientStateReset` (leaking state across worlds), spams `RequestTownDataPacket` 20/sec for non-ops, and hijacks all mouse scroll without an upper clamp; `TownDebugKeyHandler.java:17` fires `F4` even while typing in chat/screens. `PlatformPathKeyHandler.java:18-20,66` and `BaseTownScreen.lastActiveTab` (`49`) are not registered with `ClientStateReset`. `TouristOutfitLayer.java:25` lacks outfit index bounds validation (minor: `basket`/`tote` handles at `TouristModel.java:317-319,365-367` sit at upper fist edge `y = 7.0–8.0`).

**Fix:**
- [x] Restore `OverviewTab.update()`, move `BaseTownScreen` exit cleanup to `removed()`, sync platform snapshot to `PlatformInterfaceScreen` instead of relying on client-loaded Town Centre BE, fix `PaymentBoardScreen` scroll/update order, `PlatformManagementScreenV2` `+ 1` row count, and `TownMapModal.init()` cache preservation.
- [x] Align `BCPopupScreen` render/click padding, trim & wire `TownNamePopupManager`, add pagination controls to `ContractBoardScreen`, fix `ContractDetailScreen` truncation & duplicate status, preserve `LinkedHashMap` + clip tooltips in `StandardTabContent`, exclude scrollbar hits in `TownLeaderboardScreen`/`GridInput`, and switch `BCModalGridFactory.formatTime()` to `BCTimeUtils`.
- [x] Update `GridElement`/`GridPainter` default toggle colours to `UiTheme.ON_BG`/`OFF_BG`, fix `Contracts` and hovered Trade button text contrast, clarify `PlatformInterfaceScreen` toggle label (`Enabled`/`Disabled`), and add bounds guard in `TouristOutfitLayer`.
- [x] Track before requesting in `TownBoundaryVisualizationRenderer`, lock `VisualizationManager` iterations, register `TownDebugOverlay`/`PlatformPathKeyHandler`/`BaseTownScreen.lastActiveTab` with `ClientStateReset`, rate-limit & clamp `TownDebugOverlay`, and ignore `F4` when a screen/chat is open.

**Notes (implementation):**
- Overview already read its values each frame; the missing piece was that nothing dropped cached values on a rename. The town screen now watches the name and invalidates, and `OverviewTab.update()` is restored.
- `removed()` also runs when a child screen opens, and several return to the same instance, so `init()` rebuilds the released managers.
- The outfit guard checks that `outfit_N.png` exists instead of a fixed maximum, because outfits can be added by texture alone (`docs/TOURIST_MODELS.md`).
- The minor `basket`/`tote` handle remark was not changed: it is not part of the Fix list and the handles are inside the fist region.
- `BCPopupScreen.setMaxLength(100)` and the other limits and dead code listed under Phase 5 were left to Phase 5.

**Acceptance criteria:**
- [x] All toggles render light green = On, light red = Off with legible contrast; Overview refreshes on rename; Contract Board pages beyond 20 items; popup buttons align with visuals; `ClientStateResetTest` covers debug overlay and path key handler.

---

### Phase 7 — Test Coverage, `tools/` Harness, Gradle & Docs Sync — P2
**Branch:** `chore/v1-followup-tests-tools-docs`

**Problem:**
- **Test gaps & flaky/slow tests:**
  - Zero unit tests exist in `forge/` (23 files) or `fabric/` (28 files)—neither `forge/build.gradle` nor `fabric/build.gradle` configures JUnit 5—leaving `Forge/FabricModMessages`, `Forge/FabricItemHandlerHelper`, `Forge/FabricRegistryHelper`, `Forge/FabricEventCallbackHandler`, and the 3 Fabric mixins untested in CI.
  - High-value untested common classes: all 6 ViewModel builders (`town/viewmodel/*Builder.java`, ~1,626 LOC), C2S packet `handle()` methods and `ClientPacketHandler.java`, `TouristDestinationLearning.java`, all 9 `menu/` classes, all 4 `command/` classes, `TownBufferManager`/`NBTDataHelper`/`ContractSavedData`/`MarketSavedData`, and `ui/grid/` (`GridState`, `GridInput`, `GridPopulation`).
  - Flaky/slow tests: `VisitBufferTest.java:146,155,253-264` sleeps 3.8s of wall-clock time; `ConfigurationServiceTest.java:29-35` sleeps 1.5s + relies on OS `WatchService`; `ShowcaseProductionLayoutTest.java:119-133` shells out to `bash` and leaks `Files.createTempDirectory("bc-prod-config")`; `ProductionSimulationTest.java:25-36` runs 1,000 ticks twice and writes to `common/build/production-sim` instead of `@TempDir`.
- **Broken `tools/` scripts & Gradle issues:**
  - `tools/ci.sh:22-35` and `tools/showcase-run.sh:27-66` parse and `shift` all CLI args *before* calling `bc_ensure_display ... "$@"`, silently dropping `--full`, `--only`, `--loader`, `--routes`, etc. on `xvfb-run` re-exec (and breaking `--files`).
  - `tools/showcase-generate-index.sh:23,40-44` checks `screenshots/<shot>` on disk but writes `<img src="{shot}">` without `screenshots/`, breaking all thumbnails in `<run>/index.html`.
  - `tools/multiplayer-smoke.sh:25,251-259` calls `bc_ensure_display` before `--self-test` and skips `showcase_write_result` on early Gradle failure. `tools/showcase-targets.json:6,11-19` & `tools/showcase-select.py:124,127` reference deleted/nonexistent paths (`/ui/state/`, `/scoreboard/`, `/trade/`, `TownVisit`, `vault/UI/Screen Style.md`) and omit `tools/bump-alpha.sh` from `ignore`. `tools/showcase-output-lib.sh:75,89-90` has dead `if False` code and unescaped HTML.
  - `build.gradle:65-75` delegates root `runClient`/`runServer` to nonexistent `:common:runClient`/`:common:runServer`. `fabric/build.gradle:97-101` looks for missing `fabric/LICENSE` (and `forge/build.gradle` omits `LICENSE`), `fabric/build.gradle:12-13,51-53,72,76` both depends on `:common` and re-compiles `:common` sources directly, and all 3 build files use deprecated `archivesBaseName` plus hardcoded versions instead of `gradle.properties` (`12-28`). `mods.toml:13` and `fabric.mod.json:6` still say `"Public beta (0.9.x)"`.
- **Documentation drift:**
  - `README.md`: documents removed classes (`ui/components/display/`, `ui/components/input/`, `ui/state/`, `PopulationTab`, `StorageMenu`, `VisitorModalManager`, `UnifiedModalManager`, `SearchRadiusManager`, `BCScreenBuilder`, `BCFlexLayout`, `BCGridLayout`, `StateBindingManager`), contradicts itself on town spacing (`389` says 100 blocks / radius 50 vs `32` radius 10 / 20 blocks), claims `PaymentBoardScreen` has an auto-claim toggle (`185`), "~57-Packet System" (`267`), "14 helper classes" (`35,293`, actual 20), "50+ configurable milestone rewards" (`298`, default 2), and omits `/bc debug` commands (`371`).
  - `CHANGELOG.md`: duplicate `### Changed`/`### Added`/`### Fixed` headings under `[Unreleased]` (`7-78`) and stray trailing `]` at line `106`.
  - `docs/ARCHITECTURE.md`: wrong debug keybind `F3+K` (`60`; actual `F4`), stale `BCScreenBuilder`/state binding (`53`), `0.9 beta` heading (`25`).
  - `vault/`: `Economy Overview.md:11-12` wrongly states minimum payout is always 1 emerald (0 below `minPayoutDistance`) and default milestones are bread + XP bottles (actual: apple + bread); `Trade Overview.md:18` wrongly claims players create sell contracts; `Town Overview.md:12` calls Town Centre platform list a "platform tab"; `Core Overview.md:26` omits `maxPlatformNameLength = 32` (update packet count after Phase 5).
  - `tools/SHOWCASE-TESTBED.md:138,166` (stale `defaultBorderRadius` 50, broken `./gradlew runClient`, undocumented `showcase-all-modes-smoke.sh`/`server-boot-smoke.sh`/`bump-alpha.sh`/`showcase-map-sweep.sh`) and `tools/bc-dump-viewer/town-data-snapshot-dump.md:9,133,140,176-194,279-280` (removed `ErrorReporter`/`CourierContract`, already-fixed `happiness`/`escrow` notes).
  - `tasks/`: `ROADMAP_v0.9.md:22,25,68-71` (`defaultBorderRadius=50`, `16 looks`, unchecked completed items), `ROADMAP_v1.md:48` (contradicts `Town Centre and Platform Decisions.md:22` on v1 subsystem defaults), `todo.md:26,31-32,46,54,64,68` (stale radius 50, `16 looks`, wrong dump-doc path, old Create sniff note), `toImprove.md:16,35,75,89,106-107,184` (stale `metersPerEmerald=1000`, `PopulationTab`, `CourierContract`, completed checkboxes).

**Fix:**
- [x] Add unit tests for the 6 ViewModel builders, C2S packet handlers + `ClientPacketHandler`, `TouristDestinationLearning`, menus, commands, and configure JUnit 5 in `:forge` and `:fabric` to test loader helpers and message adapters.
- [x] Inject a clock into `VisitBufferTest` and `ContractTest`, migrate `ShowcaseProductionLayoutTest` and `ProductionSimulationTest` to `@TempDir` (no `bash` dependency, single sim pass).
- [x] Save original `"$@"` before option parsing in `tools/ci.sh` and `tools/showcase-run.sh`, fix `screenshots/` `<img>` paths in `tools/showcase-generate-index.sh`, fix `multiplayer-smoke.sh`, `showcase-targets.json`, `showcase-select.py`, and `showcase-output-lib.sh`.
- [x] Fix root `runClient`/`runServer` in `build.gradle`, bundle root `LICENSE` in Forge and Fabric JARs, remove duplicate `:common` compilation in `fabric/build.gradle`, replace deprecated `archivesBaseName`, wire `gradle.properties` versions consistently, and update `mods.toml`/`fabric.mod.json` descriptions.
- [x] Reconcile `README.md`, `CHANGELOG.md`, `docs/ARCHITECTURE.md`, `vault/`, `tools/*.md`, and `tasks/*.md` against actual code and decisions.

**Notes (implementation, branch `fix/v1-followup-tests-tools-docs`):**
- Packet handlers run against a player in a world with nothing loaded (`testutil/BareWorld`); success paths that need a live Town Centre block entity stay NEEDS-MC. The Forge `SimpleChannel` registration needs the mod loader, so `:forge:test` covers only the guard in front of it. There are four Fabric mixins, not three.
- `TownBufferManager` already has a test and `ContractSavedData` too. `NBTDataHelper`, `MarketSavedData` and `ui/grid` (named under Problem, not under Fix) got no new tests here.
- `ProductionSimulationTest` runs the full length once; repeatability is checked with two 100-tick runs. The bash-based config check moved to `tools/showcase-play-config-selftest.sh`, run by `tools/ci.sh`.
- `vault/Core/Core Overview.md`: `maxPlatformNameLength` added; packet count corrected to 48 (27 C2S + 21 S2C) after Phase 5 merged.
- Production fix found by the new tests: the upgrade list showed the `tourism` requirement as a cost.

**Acceptance criteria:**
- [x] `:common:test`, `:forge:test`, `:fabric:test`, `:forge:build`, `:fabric:build` all pass; `tools/ci.sh --only test` preserves flags under headless `xvfb-run`; generated showcase `index.html` renders all thumbnails; Forge and Fabric release JARs contain `LICENSE`.

---

## 3. Unverified / Needs Investigation

- **Create Fabric runtime compatibility:** `CreateTrainAdapter.java` uses reflection against Create's carriage seating APIs; verify against Create Fabric 1.20.1 in a live run (or document Forge-only).
- **Fabric `RenderHelper` stage ordering with shader mods:** `FabricRenderHelper.java:58-67,104-124` reflects on nonexistent `WorldRenderContext.stage()` and registers all callbacks on `AFTER_TRANSLUCENT`, while `ForgeRenderHelper.java:121-130` keys callbacks by unnormalized stage strings—verify whether world boundary/platform lines render cleanly under Sodium/Iris on Fabric and Forge.
- **Unused Fabric access widener:** `fabric/src/main/resources/businesscraft.accesswidener` exists on disk while `fabric.mod.json` omits `"accessWidener"` and `fabric/build.gradle:20` comments out `accessWidenerPath`; verify whether any entry is still needed or delete the file.
- **Multiplayer tourist entity sync & scale profiling:** Live multiplayer behavior of tourists riding minecarts/Create trains across chunk boundaries and server tick time with 5+ towns / 50+ active tourists cannot be verified statically and need a dedicated playtest/profile pass.
- **Trade catalog externalization:** `TouristTradeCatalog.java:69-115,485-577` hardcodes all tourist trades in Java (explicitly noted as "still records in code, not a config file" in `CHANGELOG.md:74`); confirm whether Gareth wants this moved to a CSV/datapack in Phase 5 or deferred post-v1.

---

## 4. Out of Scope

- **MC `1.21.1` & multi-version refactor:** `:core` extraction, Stonecutter, NeoForge, and Quilt support — tracked separately in [MULTIVERSION_REFACTOR_PLAN.md](MULTIVERSION_REFACTOR_PLAN.md).
- **PR #47 production retune:** Bundled CSV real-minute timings/costs, town UI production/upgrade numbers & refresh, town-only research, and town AI food/border/pop-cap/unbid-sell tuning — already planned in PR #47.
- **Post-v1.0 gameplay features:** Player trading overhaul & Town Influence / Company Takeover (`0% → 100%`), VIP / Tourist Transport Contracts, and `vault/Tourists/Future Tourism Ideas.md` (Create Aeronautics, elevation-aware payouts, speed bonuses, achievements).
