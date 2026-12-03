# BusinessCraft - Town Management Mod

**A Minecraft Forge / Fabric 1.20.1 mod (0.9.0 alpha) featuring town management and a tourism transport economy.**

## 🏙️ Core Systems Overview

### **Town Management System** (`Town.java`)
**✅ Full Town Management Implementation**

- **Multi-Tiered Storage Architecture**:
  - Town Resources: Bread, building materials, and consumables
  - Payment Board System: Structured reward claiming with configurable distance milestones
  
- **Advanced Population Mechanics**:
  - Dynamic population growth from tourist visits
  - Tourist spawning gated by minimum population (`minPopForTourists`, default 5)
  - Up to **10 platforms per town**, each tied to a placed **Platform Interface** block inside the town boundary (not allocated from population)
  
- **Comprehensive Visit Tracking**:
  - Up to 50 visit history records with timestamps
  - Origin town tracking and visitor analytics
  - Persistent data across server restarts with NBT migration support

- **Town Model**:
  - `Town` owns its tourist rules (spawn eligibility, `tourist_cap`, count)

### **Town Centre & Platform Interface blocks**
**✅ Town Centre (`town_interface`, display name Town Centre) + craftable Platform Interface blocks**

- **Town Centre** defines the town, its name (from `general.townNames`), and circular boundary (`general.defaultBorderRadius`, default 10, plus any `border` upgrade bonus). Placement must be at least **sum of both towns’ radii** from another Town Centre (20 blocks for two fresh towns). The boundary does **not** grow with population, and upgrades cannot grow it into a neighbouring town. In survival it **drops only when mined with a diamond-tier pickaxe** (vanilla `needs_diamond_tool` + `mineable/pickaxe` tags). **Platform Interface** blocks use a normal iron-tier pickaxe (any pickaxe).
- **Platform Interface** blocks are crafted and placed **inside** the boundary; each block is one platform. Breaking the block removes that platform. Settings (path, search radius, spread, enable, destinations) live on the Platform Interface screen; the Town Centre only shows a read-only platform list.
- **Town Centre block entity** (`TownInterfaceEntity.java`) — modular server-side town logic:
  - **Specialized helper classes** in `town/data/`, e.g. `ClientSyncHelper`, `PlatformManager`, `VisitorProcessingHelper`, `TouristSpawningHelper`, `NBTDataHelper`, `ContainerDataHelper`, `TownBufferManager`
  - **Real-Time World Integration**: particle visualization, buffer processing, platform-based spawning (up to 10/town), client caching

### **Tourist Entity System** (`TouristEntity.java`)
**✅ Advanced Villager-Based Implementation**

- **Intelligent Lifecycle Management**:
  - Configurable expiry system (prevents infinite accumulation)
  - Movement-based expiry (pauses when moving/riding vehicles)
  - Smart ride extension (resets timer on minecart/boat/Create boarding)

- **Professional Tourist Behavior**:
  - **Tourists do not walk** in 0.9 (movement speed is effectively zero); they wait on the platform until a minecart, boat or Create seat carries them
  - **32 layered looks** (`data/businesscraft/tourist_looks`), personal names (name tag shows first name), distance ranks (Wanderer → Renowned; see `tourists.levelDistances` in config)
  - Origin/destination tracking with UUID persistence
  - **Conductor's Clipboard** (`conductor_clipboard`): craftable item; while held, nearby tourist name tags add a second line `Origin -> Destination` (client-only overlay; synced labels on the entity)
  - Unemployed villager base with layered look rendering
  - Multiple breeding prevention safeguards
  - Death/departure notifications to origin towns

- **Advanced Movement Detection**:
  - Spawn position tracking distinguishes moved vs stationary
  - Integration with Create mod vehicle systems
  - Proper cleanup and accounting on entity removal

### **Platform Transportation System** (`Platform.java` + Platform Interface block)
**✅ Multi-Destination Platform Architecture**

- **Comprehensive Platform Management** (per Platform Interface block):
  - Multi-destination allow-list per platform (empty selection = any town)
  - Complete NBT serialization for persistence (platforms without a saved interface position are dropped on load)
  - Path set on the Platform Interface (two right-clicks); spawn requires **enabled** + complete path
  - Search radius (default 10, cap `platforms.maxSearchRadius` default 100), spread (≤ search radius; 0 = on the path line), enable toggle
  - Sign lamp lit only when linked and enabled; disabling stops spawns

- **Destination System**:
  - UUID-based town identification
  - "Any Town" universal destination support
  - Distance-based tourist allocation
  - Real-time platform visualization with particles

---

## 🎨 UI Framework

Shared client code under `common/.../ui/`:

- `components/basic/` (`BCButton`, `BCLabel`, `BCPanel`, `BCComponent`) and `components/containers/` (`BCTabPanel`, `StandardTabContent`)
- `grid/`: the scrolling grid (`UIGridBuilder`, `GridState`, `GridInput`, `GridPopulation`, `GridPainter`) used by lists and modals
- `layout/` (`BCFlowLayout`, `TownScreenLayout`) and `theme/` (`UiTheme` colour, spacing and size tokens; tooltips)
- `modal/`: popups (`BCPopupScreen`), `BCModalGridScreen`, `BCModalInventoryScreen`, `TownMapModal` (with `TownMapState`, `TownMapRenderer`, `TownMapInputHandler`)
- `managers/`: town screen coordination (`TownScreenDependencies`, `TownTabController`, `BottomButtonManager`, `TownDataCacheManager`, `ModalCoordinator`, `TradeModalManager`, `StorageModalManager`, `VisitorHistoryManager`)

---

## 🏛️ Town Centre UI System

### **Main Town Centre Screen** (`TownInterfaceScreen.java`)
**✅ 4-Tab Management Interface**

**Platform path, radius, spread, enable, and destinations are configured on each Platform Interface block**, not here. The screen renders view models built on the server.

- **Overview** (`OverviewTab.java`): town summary, including population and tourists
- **Resources** (`ResourcesTab.java`): town stock as an item list
- **Production** (`ProductionTab.java`): recipes and upgrade research; both are on by default, and the tab says so when `production` / `research` are turned off
- **Settings** (`SettingsTab.java`): the **Platforms** button, which opens a read-only platform list (`PlatformManagementScreenV2`)

`StandardTabContent` provides the layouts the tabs share (label/value grid, item list, production list, button grid).

### **Other screens**

- **Payment Board** (`PaymentBoardScreen.java`): claimable fare, milestone and courier rewards with the 18-slot claim buffer and player inventory
- **Trade** (`BCModalInventoryScreen` over `TradeMenu`); trading is off by default, so the Trade button is greyed out
- **Contracts** (`ContractBoardScreen`, `ContractDetailScreen`); contracts are on by default
- **Ranking** (`TownLeaderboardScreen`, `TownDetailScreen`), **Platform Interface** (`PlatformInterfaceScreen`) and **Tourist** (`TouristScreen`)

---

## 🌐 Network Communication System

**48 packets** (27 client-to-server, 21 server-to-client), each declared once in `network/CommonPackets.ALL` and registered by both loaders from that table.

| Package | Contents |
|---|---|
| `network/packets/platform/` | path reset/creation mode, destinations and destination mode, area, enable, learned-route clear, refresh |
| `network/packets/storage/` | buffer storage, payment board sync and claims, resource trading |
| `network/packets/town/` | `SetTownNamePacket` |
| `network/packets/ui/` | screen opening, contract board, town map, leaderboard, visit history, boundary and platform visualization |
| `network/packets/` | server-built view-model sync (`BaseViewModelSyncPacket` subclasses) |
| `network/packets/debug/`, `misc/` | town debug data request/response; `BaseBlockEntityPacket` |

Server-side checks (reach, permissions, string and collection bounds) live in `ServerPacketGuards` and `LoadedTownAccess`, configured under `[network]`.

---

## 💾 Data Management & Persistence

### **Data layer** (`town/data/`)

- **`TownPaymentBoard`**: claimable rewards with claim tracking and distance milestones (configurable under `[milestones]`; the default two are an apple at 1000 m and bread at 5000 m)
- **`SlotBasedStorage`**: the 18-slot claim buffer per town
- **Helpers**: `VisitorProcessingHelper`, `PlatformManager`, `ClientSyncHelper`, `ContainerDataHelper`, `TownBufferManager`, `TouristDestinationLearning`
- **Lifecycle**: server-side state is released when a server stops or a dimension unloads

---

## ⚙️ Configuration & Performance

### **Hot-Reload Configuration System**
**✅ Smart Configuration Management**

- **`ConfigurationService`**: File watching with automatic reload
- **27+ Configurable Parameters**:
  - Tourist expiry times and behavior
  - Population growth ratios and limits
  - Distance calculations and spawn rates
  - Vehicle integration settings
  - Performance tuning parameters

### **Performance Optimizations**

#### **Rate Limiting & Caching**
- Particle effect optimization with rate limiting
- Client-side caching significantly reduces server requests
- UI virtualization handles large data sets efficiently
- Smart update batching prevents excessive network traffic

#### **Memory Management**
- Proper resource cleanup on server lifecycle events
- Garbage collection optimization for entity management
- Efficient data structures for high-performance operations

---

## 🐛 Debug & Development System

### **Debug System** (`debug/DebugConfig.java`)
**✅ 25+ Debug Flags for Easy Troubleshooting**

#### **Component-Specific Debug Controls**
- `TOWN_BLOCK_ENTITY`: Block entity operations
- `NETWORK_PACKETS`: Packet transmission logging  
- `UI_MANAGERS`: UI event and state logging
- `VISITOR_PROCESSING`: Tourist processing pipeline
- `STORAGE_OPERATIONS`: Storage system debugging
- `PLATFORM_SYSTEM`: Platform management logging
- `TOURIST_ENTITY`: Entity behavior debugging

#### **Global Debug Features**
- `FORCE_ALL_DEBUG`: Enable comprehensive logging
- Debug overlay: F4 toggles town debug visualization (town data needs `network.adminPermissionLevel`)
- Clean production logs: Debug-controlled logging system
- Performance metrics: Built-in performance monitoring

### **Development Tools**
- **Admin Commands** (need `network.adminPermissionLevel`, default 2): `/cleartowns`, `/bc debug dump` (SNBT snapshot of all town data), `/bc debug clear_contracts`, `/bc debug production [town]` (snapshot row in the production event log), `/bc validate` (print config problems), `/bc reload` (reload `businesscraft.toml` and the CSV files)
- **Hot Configuration**: Changes apply without server restart
- **Comprehensive Logging**: Throughout all systems for debugging
- **Error Reporting**: Structured error handling with context

---

## 🚀 Getting Started

### **Installation Requirements**
- **Minecraft**: 1.20.1
- **Loader**: Forge or Fabric (both fully supported)
- **Mod version**: 0.9.0 alpha; the exact build is `mod_version` in `gradle.properties` (`0.9.0-alphaN`, bumped on every merge to main)
- **Memory**: Recommended 4GB+ for optimal performance
- **Storage**: Persistent data saved with world files (no pre-alpha save back-compat promise)

### **How a town is set up**

1. **Craft and place a Town Centre** — recipe: 8 obsidian around 1 diamond (`OOO` / `O#O` / `OOO`). Place it at least **20 blocks** from another Town Centre if both use the default radius (10; `general.defaultBorderRadius`, and a new town must be at least its radius plus the neighbour's away). The town name is chosen from config; there is no town owner. The Town Centre lists platforms; it does not add or remove them.
2. **Craft Platform Interface blocks** — recipe: rails and iron around redstone (`RIR` / `I#I` / `RIR`). Place them **inside** the town boundary (max 10 per town, at least **5 blocks** from another interface of the same town; both numbers are `platforms.maxPerTown` and `platforms.minSeparation`). Placement outside the boundary fails.
3. **On each Platform Interface** — set the spawn path (two right-clicks), search radius and spread, enable the platform, and pick destination towns (or leave none for “any town”). The sign lamp is on only when the platform is linked and enabled.
4. **Move tourists** — they **do not walk**; use minecarts, boats or Create seats. Fare is linear: default **100 blocks per emerald** (`economy.metersPerEmerald`). Claim distance milestones from the Payment Board.
5. **Breaking blocks** — breaking a Platform Interface removes that platform; breaking the Town Centre deactivates loaded interfaces and dismisses tourists on those platforms.

### **Quick Start Guide**

1. **Establish your first town**
   ```
   → Craft and place a Town Centre (see recipe above)
   → Right-click for overview, resources, and town settings
   ```

2. **Set up transport**
   ```
   → Place Platform Interface blocks inside the boundary
   → On each interface: set path, radius/spread, enable, destinations
   → Build rails or Create routes; tourists need carts/trains
   ```

3. **Grow tourism**
   ```
   → New towns start at population 5, the default minimum for tourists
   → Watch visit history and claim Payment Board milestones
   ```

4. **Server tuning (optional)**
   ```
   → Edit config TOML: tourist expiry, milestones, locked subsystems
   → Production, research, and contracts run by default; manual trading stays off unless enabled
   ```

---

## Showcase testbed (dev harness)

For automated two-town scenarios and feature checks in a throwaway client world, see **[tools/SHOWCASE-TESTBED.md](tools/SHOWCASE-TESTBED.md)**.

Quick start:

```bash
bash tools/ci.sh                          # unit tests, server boot, showcase for what changed, two-client smoke
bash tools/ci.sh --full                   # same, with the full regression showcase on both loaders
bash tools/showcase-run.sh                # screenshots for the screens the git diff touches
bash tools/showcase.sh testbed forge
bash tools/showcase-map-sweep.sh forge   # map modal across resolutions / GUI scales
```

No display needed on WSL2 (WSLg works as is) or on a headless box with `xvfb-run` installed. A missing superflat template world is built on first use.

Outputs land under **`showcase-output/`** (see [tools/SHOWCASE-TESTBED.md](tools/SHOWCASE-TESTBED.md)).

Two dedicated-server clients on the same loader: **[tools/MULTIPLAYER-SMOKE.md](tools/MULTIPLAYER-SMOKE.md)** (`bash tools/multiplayer-smoke.sh`).

Walk the showcase world yourself: `bash tools/showcase-play.sh start` starts a dedicated server only and prints the address to join from your own launcher (add `--client`, or run `client` later, to also open a dev client), then `status` / `stop` (see [tools/SHOWCASE-TESTBED.md](tools/SHOWCASE-TESTBED.md)).

Related: `bash tools/showcase.sh two-towns forge` (boundary tests + all-views on town B).

---

## 🔗 Integration & Compatibility

### **Mod Integration Support**
- **Create Mod**: Full integration with train systems
  - Automatic tourist ride extension on train boarding
  - Smart vehicle detection and timer management
  - Railway-based tourist transportation

- **Economy Mods**: Designed for economy system integration
  - Extensible API through `ITownDataProvider`
  - Clean interfaces for external mod integration
  - Event-driven architecture supports mod interactions

### **API & Extension Points**
- **ITownDataProvider**: Standardized data access interface
- **Component-based UI**: Reusable components for mod extensions
- **Event system**: Clean integration points for external mods
- **Configuration API**: Hot-reload configuration support

---
