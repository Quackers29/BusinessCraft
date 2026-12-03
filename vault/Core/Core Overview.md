---
tags:
  - overview
  - core
---
# Core Overview

**TL;DR**: Small set of cross-cutting pure utilities (time formatting, `Result` / `BCError` types) used by economy, trade, town, and UI layers to keep string output and error handling consistent without duplicating logic.

## Utilities in this area
- **Time Display Formatting** — Single source of truth for turning epoch millis into duration strings ("2d 5h", "Expired"), "X ago" labels, and zoned date/time displays shown in contract lists, payment history rows, and detail views, with a configurable display timezone (default UTC).
- **Result Type** — A uniform carrier that lets any operation return either a value or a typed failure without throwing exceptions or returning null. Used for configuration problems, placement validation, and internal checks.
- **Error Types** — Categorized failure reasons (validation, town rules, UI, network, data saves, config, unexpected) producing a stable code plus readable message as the error payload for `Result`.
- **Version Shims** — `BCIds` (resource ids) and `ItemStackTags` (item stack NBT: reads, writes, lore, comparison, save/load) are the only places common code makes these Minecraft-version-sensitive calls, ahead of the 1.21.1 port. Reads return copies; changes go through `ItemStackTags.updateData`.

## How it connects
Contract viewmodels and payment board entries format timestamps using server-captured "now" values so countdowns and history labels stay consistent. `ConfigLoader` wires `displayTimezone` into `BCTimeUtils` on load and hot-reload. These utilities are pure Java and unit-tested without Minecraft bootstrap.

## Client state
- Session caches (market, town map, contracts, pending visit history) register with `ClientStateReset` and are cleared only on disconnect. Per-world render state registers with `ClientStateReset.registerLevel` and is cleared on world unload and on disconnect.
- World visualizations cost nothing while idle and draw only from positions the server sent; they never scan loaded chunks.
- Blocks are singletons and hold no per-world or per-player state.

## Server state
- `WorldStateReset` releases server-side statics for both loaders: a dimension unload drops that level's town manager, contract board and path sessions; after the server has stopped (and saved) path sessions, boundary tracking, tourist allocations and the global market are cleared too.
- Each stored town flags its own level's town save through a callback wired by `TownSavedData`. Idle towns do not flag it every tick; creeping research and recipe progress flag it every 100 ticks, and transitions (start, completion, any town change) flag it at once.

## Networking & Packet Security
All **46 concrete network packets** (27 C2S + 19 S2C, plus 2 abstract base classes `BaseBlockEntityPacket` and `BaseViewModelSyncPacket`) implement `BCPacket` and are declared once in `CommonPackets.ALL` as `PacketDescriptor<T>` records (`ResourceLocation id`, `Direction` `C2S`/`S2C`, `Class<T> type`, `encoder`, `decoder`, `handler`). Handlers receive a typed `PacketContext` (`sender()`, `direction()`, `enqueueWork(Runnable)`) supplied by the loader adapters (`ForgeModMessages` on Forge, `FabricModMessages` on Fabric), with no duplicated registration lists or reflection.

Server-side validation is centralized in `ServerPacketGuards` and `LoadedTownAccess`, backed by `[network]` settings in `businesscraft.toml` (defaults: `maxInteractionReach = 8.0`, `adminPermissionLevel = 2`, `maxTownNameLength = 30`, `maxPlatformNameLength = 32`, `maxPacketStringLength = 128`, `maxContractPageSize = 100`, `maxContractPageIndex = 10000`, `maxStorageSlotIndex = 64`, `maxItemTransferCount = 64`, `maxBidAmount = 1000000.0`). Decoded collection sizes have no fixed cap: `ServerPacketGuards.readBoundedSize` rejects negative sizes and sizes larger than the packet's remaining readable bytes. Towns have no owner in BusinessCraft, so reach + loaded-chunk checks govern town/platform mutations.

### Menu validation
Every menu's `stillValid` goes through `MenuGuards`: same dimension, within `network.maxInteractionReach`, chunk loaded (checked before the target is looked up, so nothing is force-loaded), and the block entity or tourist still alive. Payment Board buffer slots are withdrawal-only and refuse number-key swaps and drop-key throws on both sides.

### Server sync and chunk loading
Platforms and learned routes live on the `Town` (single source of truth), so tourist learning, town removal and Platform Interface placement or breaking need no Town Centre chunk; there is no pending route queue and nothing force-loads. Tourist ticks come from loaded Platform Interface blocks through the level's `PlatformTouristService`, and `TownLifecycleHooks` founds towns and links platforms however the block arrived. Code that runs on its own looks block entities up through `LoadedBlockEntities`, which never loads a chunk. Town view-models are built only when a nearby or viewing player can receive them (`ViewModelPushGate`), items draining through the input slot mark the save at once but sync to clients at most every `network.slotSyncIntervalTicks` (`SyncCoalescer`; `processResourcesInSlot` must not call `setChanged()`), and buffer slot updates go only to players with that town's Payment Board open. The market view-model lists only resource-mapped items.

`TownInterfaceEntity.setChanged()` sends the block update, so packet handlers call `syncTownData()` (or `setChanged()`) once and never add their own `sendBlockUpdated`. The Town Interface update tag carries only town ID, name, resources, wanted, escrow and platforms; visit history and view data travel in their own packets. The contract board has no server push: the screen polls with `RequestContractListPacket`.

### C2S Security Audit Table (27 packets)

| Packet | Wire ID (`businesscraft:*`) | Reach / Loaded Check | Input Validation / Auth Guards |
|---|---|---|---|
| `SetTownNamePacket` | `set_town_name` | `LoadedTownAccess.getIfLoadedInReach` (`maxInteractionReach`) | Bounded `readUtf(maxTownNameLength)`; `sanitizeName` (non-empty, length, no ISO control chars) |
| `SetPlatformAreaPacket` | `set_platform_area` | `LoadedTownAccess.getForPlatform` (Town Centre or platform kiosk) | `PlatformSpawn.clampRadius` (`1..maxPlatformSearchRadius`) & `clampSpread` (`0..radius`) |
| `SetPlatformEnabledPacket` | `set_platform_enabled` | `LoadedTownAccess.getForPlatform` | `hasChunkAt(interfacePos)` before lamp sync (no force chunk load) |
| `ResetPlatformPathPacket` | `reset_platform_path` | `LoadedTownAccess.getForPlatform` | Platform existence check |
| `SetPlatformPathCreationModePacket` | `set_platform_path_creation_mode` | `mode=true`: `LoadedTownAccess.getForPlatform`; `mode=false`: clears own session only | Verifies `platform != null` before starting session; the session records the dimension, and clicks elsewhere or with the town chunk unloaded are ignored |
| `SetPlatformDestinationPacket` | `set_platform_destination` | `LoadedTownAccess.getForPlatform` | When enabling, verifies target town exists and is not origin town |
| `SetPlatformDestinationModePacket` | `set_platform_destination_mode` | `LoadedTownAccess.getForPlatform` | Bounded `readUtf(maxPacketStringLength)`; strict `DestinationMode` lookup (drops unknown) |
| `ClearPlatformLearnedRoutesPacket` | `clear_platform_learned_routes` | `LoadedTownAccess.getForPlatform` | Platform existence check |
| `OpenDestinationsUIPacket` | `open_destinations_ui` | `LoadedTownAccess.getForPlatform` | Platform existence check |
| `PlayerExitUIPacket` | `player_exit_ui` | `hasChunkAt(pos)` + `ServerPacketGuards.withinReach` | Also checks `hasChunkAt(townPos)` when exiting from a Platform Interface |
| `BoundarySyncRequestPacket` | `boundary_sync_request` | `hasChunkAt(pos)` (read-only visualization while walking around town) | Never force-loads unloaded chunks |
| `RequestTownPlatformDataPacket` | `request_town_platform_data` | None (read-only map click, served from the town) | Town existence check; works for unloaded towns without loading chunks |
| `RequestTownMapDataPacket` | `request_town_map_data` | None (read-only dimension town list) | Sender non-null |
| `OpenTradeMenuPacket` | `open_trade_menu` | `LoadedTownAccess.getIfLoadedInReach` | Server opens the `TradeMenu` |
| `TradeResourcePacket` | `trade_resource` | `LoadedTownAccess.getIfLoadedInReach` + open `TradeMenu` for that position passing `stillValid` | `ConfigLoader.tradingEnabled` gate; input slot index; `isValidItemCount`; sells only plain items actually in the server input slot; payment capped by town currency and `trading.maxPaymentPerTrade` |
| `PaymentBoardRequestPacket` | `payment_board_request` | `LoadedTownAccess.getIfLoadedInReach` | Sender non-null; chunk loaded |
| `PaymentBoardClaimPacket` | `payment_board_claim` | `LoadedTownAccess.getIfLoadedInReach` | Server-authoritative reward lookup & claim state |
| `BufferStoragePacket` | `buffer_storage` | `LoadedTownAccess.getIfLoadedInReach` | `isValidStorageSlot(slotId, true)`; `isValidItemCount`; server-side `PlayerItemExchange` |
| `RequestTownDataPacket` | `request_town_data` | None (admin/debug overlay across dimensions) | `ServerPacketGuards.hasAdminPermission(player)` (`network.adminPermissionLevel`, default 2) |
| `OpenPaymentBoardPacket` | `open_payment_board` | `LoadedTownAccess.getIfLoadedInReach` | Sender non-null |
| `OpenContractBoardPacket` | `open_contract_board` | `LoadedTownAccess.getIfLoadedInReach` | Sender non-null |
| `OpenTownInterfacePacket` | `open_town_interface` | `LoadedTownAccess.getIfLoadedInReach` | Sender non-null |
| `BidContractPacket` | `bid_contract` | Open `ContractBoardMenu` passing `stillValid`; courier acceptance also needs the board dimension and seller town boundary + `contracts.courierPickupMargin` | `ConfigLoader.contractsEnabled` gate; `isValidBidAmount` (finite, `0..maxBidAmount`); contract active/state/solvency checks |
| `RequestContractListPacket` | `request_contract_list` | None (read-only paginated `ContractBoard`) | Bounded `readUtf(maxPacketStringLength)`; tab allowlist; `clampPageIndex` & `clampContractPageSize` (history, including "show all", never exceeds `maxContractPageSize`) |
| `RequestContractDetailPacket` | `request_contract_detail` | None (read-only `ContractBoard`) | Sender non-null; contract existence check |
| `LeaderboardDataRequestPacket` | `leaderboard_data_request` | None (read-only dimension leaderboard) | Bounded `readUtf(maxTownNameLength)`; `sanitizeBoundedText` |
| `VisitHistoryRequestPacket` | `visit_history_request` | `LoadedTownAccess.getIfLoadedInReach` | Sender non-null; chunk loaded |
