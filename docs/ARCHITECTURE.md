# BusinessCraft - Living Document

**Last Updated**: October 26, 2026  
**Project Status**: 0.9.0 alpha (`0.9.0-alphaN`, see `gradle.properties`) — tourism transport core  
**Core Vision**: Create a compelling **transport economy** in Minecraft. Towns attract tourists; **moving them real distance** (minecarts, Create trains) generates revenue and growth. Production, trading, and contracts exist in code but ship **locked off** in 0.9.

## The Big Idea (Why This Mod Exists)

Most transport in Minecraft feels pointless — Create trains run empty around servers with no passengers or purpose.

**BusinessCraft's long-term fantasy**: Towns produce goods, negotiate contracts, and attract living tourists. Transport networks matter because tourists (and eventually goods) need to move. **What ships in 0.9** is tourism plus the town economy: found a town with a **Town Centre**, place **Platform Interface** blocks, route tourists, earn fares and milestones, while towns produce, research and post contracts on slow default timings. Deeper supply/demand is roadmap work (`tasks/ROADMAP_v2.md`, `tasks/ROADMAP_v3.md`).

**First release priority**: **Entity (tourist) transport** — seeing tourists ride your trains instead of empty loops is the main “aha” moment. Tourists **do not walk** in 0.9; they wait until carried.

## Core Player Loop (0.9)

1. **Found a town** — Place a **Town Centre** block (boundary + name). No owner.
2. **Place platforms** — Craft **Platform Interface** blocks inside the boundary; set path, radius, spread, enable, destinations on each.
3. **Move tourists** — Spawn when enabled + path complete and population ≥ `minPopForTourists` (default 5). Carry them with minecarts or Create; fare scales with distance (`metersPerEmerald=100` default).
4. **Collect payoff** — Payment Board milestones, population growth from visits, visit history.
5. **Expand** — More interfaces (up to 10), better routes, optional unlocked subsystems if a server enables them.

**Success metric for v1.0**: Player understands they are building a living transport economy within the first 10-15 minutes. (0.9 focuses on getting tourism transport understandable and honest.)

## Current Focus Areas (0.9 alpha)

- **Tourism transport loop**: Town Centre + Platform Interface setup, honest UI, distance payouts
- **Tourist presentation**: 32 layered looks, names, ranks — see **`docs/TOURIST_MODELS.md`** (not a `config/skins` folder workflow)
- **Verification**: Automated tests + showcase harness; owner playtest and listings still open (`tasks/todo.md`)
- **Beta defaults**: `production.enabled`, `research.enabled`, `contracts.enabled` and `trading.enabled` are `true` (when `trading.enabled` is set `false`, the Trade button is greyed out)

**Documentation**: README + roadmaps updated for 0.9; wiki/vault for deeper design notes.

## Key Systems (Verified from Codebase)

### Town System (`com.quackers29.businesscraft.town`)
- `Town.java` (major class with component architecture)
- Components: Economy, Production, Trading, Contracts, Upgrades (several gated off in default config)
- Settings come from per-domain holders in `config` (`TouristConfig`, `EconomyConfig`, ...); `ConfigLoader` only adapts `businesscraft.toml` to them
- Multi-tier storage, population growth from tourism, milestone tracking
- Boundary = `defaultBorderRadius` + upgrade `border` bonus (not population growth)

### Tourist System (`com.quackers29.businesscraft.entity`)
- `TouristEntity` — ride extension, expiry, origin/destination tracking
- **Looks**: datapack `tourist_looks` + layered textures (`docs/TOURIST_MODELS.md`)
- **Trades**: `config/businesscraft/tourist_trades.csv`, loaded by `TouristTradeCatalog`; the server sends the resolved rows in the tourist menu open data (`TouristScreenData`)
- **Movement**: effectively stationary on foot in 0.9 (player transport required)

### Platform & Transport
- `Platform.java` data is owned by `Town` (`PlatformManager`) and saved in `TownSavedData`; the **Platform Interface** block entity only remembers which town and platform it edits
- Town Centre block entity keeps a client copy for the read-only platform list in UI
- Loaded Platform Interface blocks drive tourists: each reports its platform from its tick and the level's `PlatformTouristService` (owned by `TownManager`) runs spawning, boarding and arrivals once per town
- `TownLifecycleHooks` founds towns and links platforms (player placement, or first server tick for blocks that arrived otherwise)
- Vehicles are adapters in `compat/vehicle/VehicleBoardingRegistry` (minecart, boat, Create seated contraptions; Create is reflective and optional). A loader can register its own adapter or Create method signature

### UI & Supporting Systems
- UI framework (tabbed town screen, grid lists, modals) rendering server-built view models; colours come from `UiTheme`
- Screen pattern (`docs/UI_STYLE.md`): screens delegate to focused controllers beside them, and `UIGridBuilder` is the grid. The town screen is `BaseTownScreen` + `TownInterfaceScreen` with `TownTabController` (`TownTabStrip`, tabs in `ui/tabs/` implementing `TownTab`, `LabelValueList` for Overview), `TownBottomBar`, `TownScreenActions`, `TownNamePopup` and `VisitHistoryOpener`; synced view-models are held by `data/cache/TownDataCacheManager`
- Still to retire (master plan MA.15): `BCPopupScreen` (the rename popup) and `BCModalGridScreen`, with the retained widgets they use (`BCPanel`, `BCLayout`, `BCLabel`, `BCButton`); unreachable branches inside them (`BCPanel` scrolling and clipping, `BCButton` icons) and the unused `ITEM_WITH_QUANTITY` grid cell type
- Trade screen: `BCModalInventoryScreen` with `TradeSellPanel`, `TradeBuyPanel` and `TradeOffers` (previews; unit tested), drawn from the per-player `TradingViewModel`, plus a header **Market** button opening `MarketGraphScreen` (backed by pure `MarketGraphMath`). `TradeResourcePacket` (sell) and `BuyResourcePacket` share the server checks in `TradeDesk`; prices come from `GlobalMarket` (global index with player offsets and hourly history, advanced from the overworld tick) and `TownMarket`/`MarketQuote` (town price; shared with the client preview), with `TradeSpread` and `TradePricing`; per-town hourly mid-price history lives in `MarketPriceHistory` (`PriceHistoryBuffer`, `MarketHistorySampler`, `MarketHistoryService`, persisted via `MarketCodec` `"townHistory"`) and streams on demand to active viewers via `MarketGraphRequestPacket`/`MarketGraphCatalogPacket`/`MarketGraphSeriesPacket` (`MarketGraphSessionManager`, `ClientMarketGraphCache`); daily emerald budgets are `TradeBudget` and `TradeBudgetLedger` in `TradeBudgetSavedData` (overworld)
- Town map: `TownMapModal` wires `TownMapState` (layout, camera, selection, projection, hit tests; unit tested), `TownMapRenderer` and `TownMapInputHandler`
- Network layer (platform/town/storage/UI packets), debug system (`DebugConfig`), data helpers. Client and server must run the same mod version (`NetworkVersion`): Forge uses it as the channel protocol version; Fabric checks it in a login handshake (`FabricVersionHandshake`, `FabricClientVersionHandshake`)

### Domain model and Minecraft boundary
- `core/ResourceId` and `core/BlockCoord` are plain Java. `town`, `economy`, `contract` and `production` name items by `ResourceId`; ledger ids (items.csv `item_id`) stay strings
- `mc/McIds` and `mc/McCoords` are where ids and coordinates become `Item`, `ItemStack` and `BlockPos`
- Persistence lives in `data/codec` (`TownCodec`, `ContractCodec`, `MarketCodec`, `PlatformCodec`); those domain classes expose state and `restore` methods. The payment board (`TownPaymentBoard`, `RewardEntry`, `SlotBasedStorage`) holds real `ItemStack`s and keeps its own NBT
- `DomainImportCleanlinessTest` fails if Minecraft imports return to the decoupled code

## Loader boundaries
- **Automation**: `TownInterfaceEntity` is a vanilla `WorldlyContainer`; its face rules are the only definition of what goes in and out. Loaders only register access to it (Forge: `TownInterfaceItemCapability` via `AttachCapabilitiesEvent`; Fabric: `ItemStorage.SIDED`). No loader subclasses the block entity, and common APIs expose no capability types.
- **Claim buffer**: the loader handler from `ItemHandlerHelper#createBufferHandler` holds no stacks; it reads and writes the town's `SlotBasedStorage` through `TownBufferManager`.
- **Dev-only code**: release JARs are built from the `main` sourceSets. The showcase harness and the production telemetry (`debug/production`) live in `common/src/showcase` and plug in through `ServiceLoader` hooks (`DevShowcaseHooks`, `ProductionTelemetry`) that do nothing when no implementation is present.
- **World rendering**: each loader builds a `RenderHelper.WorldRenderContextRecord` after translucent blocks and passes it to the common renderers. No reflection or stage strings.
## Architecture Principles
- Common-first (all logic in `common/`)
- Component and Provider patterns for clean separation
- Living documentation (this file is the single source of truth for architecture intent)
- Observability-first (`DebugConfig` flags, `/bc debug dump`)

## Roadmap pointers
- **0.9**: `tasks/ROADMAP_v0.9.md`, checklist `tasks/todo.md`
- **v1**: contracts, prestige, worldgen — `tasks/ROADMAP_v1.md`, `tasks/v1_worldgen.md` (includes future tourist walk-to-seat polish)
- **v2 / v3**: trading depth, federation — `tasks/ROADMAP_v2.md`, `tasks/ROADMAP_v3.md`

---

**Archive**: Old documents moved to `docs/archive/`

**Obsidian**: Personal design vault lives in **`vault/`** (link from repo root in your Obsidian vault setup).

*This is the single living document. It will be updated as systems ship. No other living docs will be maintained in this folder.*
