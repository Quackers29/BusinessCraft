---
tags:
  - overview
  - core
---
# Core Overview

**TL;DR**: Small set of cross-cutting pure utilities (time formatting) used by economy, trade, town, and UI layers to keep string output consistent without duplicating logic.

## Utilities in this area
- **Time Display Formatting** — Single source of truth for turning epoch millis into duration strings ("2d 5h", "Expired"), "X ago" labels, and zoned date/time displays shown in contract lists, payment history rows, and detail views, with a configurable display timezone (default UTC).
- **Version Shims** — `BCIds` (resource ids) and `ItemStackTags` (item stack NBT: reads, writes, lore, comparison, save/load) are the only places common code makes these Minecraft-version-sensitive calls, ahead of the 1.21.1 port. Reads return copies; changes go through `ItemStackTags.updateData`.

## Domain boundary
- `core/ResourceId` and `core/BlockCoord` are plain Java; `mc/McIds` and `mc/McCoords` convert them to Minecraft types
- NBT for towns, contracts, the market and platforms is in `data/codec`

## How it connects
Contract viewmodels and payment board entries format timestamps using server-captured "now" values so countdowns and history labels stay consistent. `ConfigLoader` wires `GeneralConfig.displayTimezone` into `BCTimeUtils` on load and hot-reload. These utilities are pure Java and unit-tested without Minecraft bootstrap.

## Client state
- Session caches (market, town map, contracts, pending visit history) register with `ClientStateReset` and are cleared only on disconnect. Per-world render state registers with `ClientStateReset.registerLevel` and is cleared on world unload and on disconnect.
- World visualizations cost nothing while idle and draw only from positions the server sent; they never scan loaded chunks.
- Blocks are singletons and hold no per-world or per-player state.

## Server state
- `WorldStateReset` releases server-side statics for both loaders: a dimension unload drops that level's town manager, contract board and path sessions; after the server has stopped (and saved) path sessions, boundary tracking, tourist allocations and the global market are cleared too.
- Each stored town flags its own level's town save through a callback wired by `TownSavedData`. Idle towns do not flag it every tick; creeping research and recipe progress flag it every 100 ticks, and transitions (start, completion, any town change) flag it at once.

## Networking & Packet Security
All **47 concrete network packets** (28 C2S + 19 S2C, plus 2 abstract base classes `BaseBlockEntityPacket` and `BaseViewModelSyncPacket`) implement `BCPacket` and are declared once in `CommonPackets.ALL` as `PacketDescriptor<T>` records (`ResourceLocation id`, `Direction` `C2S`/`S2C`, `Class<T> type`, `encoder`, `decoder`, `handler`). Handlers receive a typed `PacketContext` (`sender()`, `direction()`, `enqueueWork(Runnable)`) supplied by the loader adapters (`ForgeModMessages` on Forge, `FabricModMessages` on Fabric), with no duplicated registration lists or reflection.

Server-side validation is centralized in `ServerPacketGuards` and `LoadedTownAccess`, backed by `network.maxInteractionReach` (default 8.0) and `network.adminPermissionLevel` (default 2) in `businesscraft.toml`. The packet limits are constants on `ServerPacketGuards`: town name 30, string 128, contract page size 100, contract page index 10000, storage slot index 64, items per transfer 64, bid 1000000. Decoded collection sizes have no fixed cap: `ServerPacketGuards.readBoundedSize` rejects negative sizes and sizes larger than the packet's remaining readable bytes. Towns have no owner in BusinessCraft, so reach + loaded-chunk checks govern town/platform mutations.

### Menu validation
Every menu's `stillValid` goes through `MenuGuards`: same dimension, within `network.maxInteractionReach`, chunk loaded (checked before the target is looked up, so nothing is force-loaded), and the block entity or tourist still alive. Payment Board buffer slots are withdrawal-only and refuse number-key swaps and drop-key throws on both sides.

### Server sync and chunk loading
Platforms and learned routes live on the `Town` (single source of truth), so tourist learning, town removal and Platform Interface placement or breaking need no Town Centre chunk; there is no pending route queue and nothing force-loads. Tourist ticks come from loaded Platform Interface blocks through the level's `PlatformTouristService`, and `TownLifecycleHooks` founds towns and links platforms however the block arrived. Code that runs on its own looks block entities up through `LoadedBlockEntities`, which never loads a chunk. Town view-models are viewer-scoped (below), items draining through the input slot mark the save at once but sync to clients at most every 10 ticks (`SyncCoalescer`; `processResourcesInSlot` must not call `setChanged()`), and buffer slot updates go only to players with that town's Payment Board open. The market view-model lists only resource-mapped items.

`TownInterfaceEntity.setChanged()` sends the block update, so packet handlers call `syncTownData()` (or `setChanged()`) once and never add their own `sendBlockUpdated`. The Town Interface update tag carries only town ID, name, resources, wanted, escrow and platforms; visit history and view data travel in their own packets. The contract board has no server push: the screen polls with `RequestContractListPacket`.

### Viewer-scoped view-model sync
Resource, Town Interface, Trading, Production and Upgrade view-models go only to **viewers**: players whose open menu implements `TownViewMenu` (Town Interface, Trade, Payment Board, Contract Board) for that Town Centre. Standing nearby is not enough. `TownViewers` gives each newly opened menu a full set on the next tick, `ViewModelPushGate` rebuilds after a town change only while somebody is viewing, and Production and Upgrade progress is resent every 20 ticks (`TownViewers.PROGRESS_REFRESH_TICKS`) while viewed. Research AI scores are recalculated every 200 ticks both idle and during active research. Block updates (name, stock, platforms) are separate and still reach every tracking client; the market view-model is global. View-models carry numeric fields (`TownInterfaceViewModel.Figures`, resource `amount`, contract `highestBid` and `deliveredAmount`) beside their display strings; the client never parses a display string. Anything derived from server config or CSV data is resolved by the server too: notoriety text (`TownInterfaceViewModel`, leaderboard entries), contract icons (`ContractSummaryViewModel.iconItemId`) and per-item sale quotes (`TradingViewModel.ItemQuote`); screens do not read `ResourceRegistry` or `EconomyConfig`.

### C2S Security Audit Table (29 packets)

| Packet | Wire ID (`businesscraft:*`) | Reach / Loaded Check | Input Validation / Auth Guards |
|---|---|---|---|
| `SetTownNamePacket` | `set_town_name` | `LoadedTownAccess.getIfLoadedInReach` (`maxInteractionReach`) | Bounded `readUtf(MAX_TOWN_NAME_LENGTH)`; `sanitizeName` (non-empty, length, no ISO control chars) |
| `SetPlatformAreaPacket` | `set_platform_area` | `LoadedTownAccess.getForPlatform` (Town Centre or platform kiosk) | `PlatformSpawn.clampRadius` (`1..platforms.maxSearchRadius`) & `clampSpread` (`0..radius`) |
| `SetPlatformEnabledPacket` | `set_platform_enabled` | `LoadedTownAccess.getForPlatform` | `hasChunkAt(interfacePos)` before lamp sync (no force chunk load) |
| `ResetPlatformPathPacket` | `reset_platform_path` | `LoadedTownAccess.getForPlatform` | Platform existence check |
| `SetPlatformPathCreationModePacket` | `set_platform_path_creation_mode` | `mode=true`: `LoadedTownAccess.getForPlatform`; `mode=false`: clears own session only | Verifies `platform != null` before starting session; the session records the dimension, and clicks elsewhere or with the town chunk unloaded are ignored |
| `SetPlatformDestinationPacket` | `set_platform_destination` | `LoadedTownAccess.getForPlatform` | When enabling, verifies target town exists and is not origin town |
| `SetPlatformDestinationModePacket` | `set_platform_destination_mode` | `LoadedTownAccess.getForPlatform` | Bounded `readUtf(MAX_PACKET_STRING_LENGTH)`; strict `DestinationMode` lookup (drops unknown) |
| `ClearPlatformLearnedRoutesPacket` | `clear_platform_learned_routes` | `LoadedTownAccess.getForPlatform` | Platform existence check |
| `OpenDestinationsUIPacket` | `open_destinations_ui` | `LoadedTownAccess.getForPlatform` | Platform existence check |
| `PlayerExitUIPacket` | `player_exit_ui` | `hasChunkAt(pos)` + `ServerPacketGuards.withinReach` | Also checks `hasChunkAt(townPos)` when exiting from a Platform Interface |
| `BoundarySyncRequestPacket` | `boundary_sync_request` | `hasChunkAt(pos)` (read-only visualization while walking around town) | Never force-loads unloaded chunks |
| `RequestTownPlatformDataPacket` | `request_town_platform_data` | None (read-only map click, served from the town) | Town existence check; works for unloaded towns without loading chunks |
| `RequestTownMapDataPacket` | `request_town_map_data` | None (read-only dimension town list) | Sender non-null |
| `OpenTradeMenuPacket` | `open_trade_menu` | `LoadedTownAccess.getIfLoadedInReach` | Server opens the `TradeMenu` |
| `TradeResourcePacket` | `trade_resource` | `LoadedTownAccess.getIfLoadedInReach` + open `TradeMenu` for that position passing `stillValid` | `trading.enabled` gate; input slot index; `isValidItemCount`; sells only plain items actually in the server input slot; payment capped by town currency and `trading.maxPaymentPerTrade` |
| `PaymentBoardRequestPacket` | `payment_board_request` | `LoadedTownAccess.getIfLoadedInReach` | Sender non-null; chunk loaded |
| `PaymentBoardClaimPacket` | `payment_board_claim` | `LoadedTownAccess.getIfLoadedInReach` | Server-authoritative reward lookup & claim state |
| `BufferStoragePacket` | `buffer_storage` | `LoadedTownAccess.getIfLoadedInReach` | `isValidStorageSlot(slotId, true)`; `isValidItemCount`; server-side `PlayerItemExchange` |
| `RequestTownDataPacket` | `request_town_data` | None (admin/debug overlay across dimensions) | `ServerPacketGuards.hasAdminPermission(player)` (`network.adminPermissionLevel`, default 2) |
| `OpenPaymentBoardPacket` | `open_payment_board` | `LoadedTownAccess.getIfLoadedInReach` | Sender non-null |
| `OpenContractBoardPacket` | `open_contract_board` | `LoadedTownAccess.getIfLoadedInReach` | Sender non-null |
| `OpenTownInterfacePacket` | `open_town_interface` | `LoadedTownAccess.getIfLoadedInReach` | Sender non-null |
| `BidContractPacket` | `bid_contract` | Open `ContractBoardMenu` passing `stillValid` | `contracts.enabled` gate; `isValidBidAmount` (finite, above 0, at most `MAX_BID_AMOUNT`); contract active/state/solvency checks |
| `AcceptCourierContractPacket` | `accept_courier_contract` | Open `ContractBoardMenu` passing `stillValid`; player in the board dimension and within seller town boundary + 10 blocks (`ContractBoard.COURIER_PICKUP_MARGIN`) | `contracts.enabled` gate; contract must be won, unexpired and without a courier |
| `RequestContractListPacket` | `request_contract_list` | None (read-only paginated `ContractBoard`) | Bounded `readUtf(MAX_PACKET_STRING_LENGTH)`; tab allowlist; `clampPageIndex` & `clampContractPageSize` (history, including "show all", never exceeds `MAX_CONTRACT_PAGE_SIZE`) |
| `RequestContractDetailPacket` | `request_contract_detail` | None (read-only `ContractBoard`) | Sender non-null; contract existence check |
| `LeaderboardDataRequestPacket` | `leaderboard_data_request` | None (read-only dimension leaderboard) | Bounded `readUtf(MAX_TOWN_NAME_LENGTH)`; `sanitizeBoundedText` |
| `VisitHistoryRequestPacket` | `visit_history_request` | `LoadedTownAccess.getIfLoadedInReach` | Sender non-null; chunk loaded |
| `MarketGraphRequestPacket` | `market_graph_request` | `OPEN`/`SELECT`: `LoadedTownAccess.getIfLoadedInReach`; `CLOSE`: clears own session only | `trading.enabled` gate; per-player sliding rate limit (12 req/s); `SELECT` item id bounded and checked against listed market resources |
