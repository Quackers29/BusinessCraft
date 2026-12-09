# BusinessCraft

A living town, tourism, and transport-economy mod for **Minecraft 1.20.1** on **Forge** and **Fabric**.

BusinessCraft gives your transport networks—minecarts, boats, and Create trains—a real economic reason to exist. You found towns, build stations and platforms between them, and carry passengers and cargo across real world distances. Destination towns pay distance-based emerald fares and milestone bonuses, while towns autonomously produce goods, research upgrades, auction surplus stock, and shift a shared global market. You are the transport operator and courier, not a town micromanager.

![Town Centre, Platform Interfaces along a rail line, and waiting tourists](docs/images/town-and-platform.png)

> **Status: pre-beta (`0.9.0-alpha32` — heading into `0.9.0-beta`).** Saves, config, and CSV formats may change between pre-release builds. See `mod_version` in [`gradle.properties`](gradle.properties).

---

## Screenshots

| Town Centre — Overview | Platform Interface |
|---|---|
| ![Town Overview screen showing waiting tourists, recent arrivals, and notoriety](docs/images/town-overview.png) | ![Platform Interface screen showing path, search radius, spread, and AUTO destination mode](docs/images/platform-interface.png) |
| **Tourist Profile & Trades** | **Autonomous Production & Research** |
| ![Tourist trade screen showing rank, distance travelled, Travel Ticket, and biome deals](docs/images/tourist-screen.png) | ![Production tab showing live recipes and detailed rate tooltip](docs/images/town-production.png) |
| **Town Trade Desk** | **Town Graphs** |
| ![Town Trade Desk showing sell and buy panels, town vs global prices, and daily budget](docs/images/trade-desk.png) | ![Market Graph plotting global price index against town mid-price with hover tooltip](docs/images/market-graph.png) |

---

## Overview & Key Features

### Towns & Platforms
- **Town Centres:** Place a Town Centre block to found a town with its own biome starting kit, population, happiness, stock, storage caps, notoriety rank (*Wayside* to *Landmark*), Payment Board, Visit History, Town Map, and Leaderboard.
- **Platform Interfaces (up to 10 per town):** Place platforms inside a town's boundary, mark a track path with **Set Path**, tune search radius and lateral spread, and choose a destination mode:
  - **Any:** open ticket to any other town (tourists may ride on past intermediate stops).
  - **Auto:** learns reachable destinations automatically from paid arrivals, with trip-aware decay.
  - **Specific:** send tourists only to towns you toggle on.
- **Loaded platforms drive tourists:** Spawning, boarding, and arrivals run from loaded Platform Interface chunks even when the Town Centre chunk is unloaded.

### Tourists & Transport
- **Tourists do not walk:** They spawn along enabled platform paths and wait for a stopped **minecart**, **vanilla boat/raft**, or **Create contraption seat** (optional integration).
- **32 layered looks & personal identities:** Every tourist gets a personal name, outfit, distance rank (*Wanderer* through *Renowned*), and custom trade list loaded from `tourist_trades.csv` (plus a built-in **Travel Ticket**).
- **Conductor's Clipboard:** Hold the clipboard to see nearby tourists' `Origin → Destination` routes at a glance.
- **Distance-based payouts & milestones:** Fares scale with actual path distance travelled (trips averaging under 100 blocks pay nothing), post to the destination town's **Payment Board** (hopper/pipe compatible), trigger long-distance milestone rewards, and grant the destination town a small arrival bonus.

### Autonomous Production & Research
- **Self-running towns** (enabled by default, slow background pace): Towns farm, cut wood, mill planks, collect taxes, manage work units, grow population (including on bought food), and expand their borders automatically.
- **Smart Research AI:** Towns pick upgrades that lift actual binding limits (`pop_cap`, storage caps, work units, borders, production speed) rather than wasting stock on upgrades they don't need.
- **No deadlocks:** Isolated towns can always progress steadily on their own—inter-town trade is a bonus, not a hard requirement.

### Contracts, Couriers & Global Market
- **Inter-town sell contracts** (enabled by default): Towns auction surplus stock to each other on a shared **Contract Board** (Auction, Active, History). Players can accept courier jobs to physically haul enchanted cargo packages for the emerald courier fee, or let fallback "snail mail" deliver over a slower timer.
- **Dynamic Global Market & Town Graphs:** Completed auctions, unbid listings, and player trades move a shared global price index. The graph screen (**Market** in the Trade window) plots each town's stats (treasury, population, tourists, happiness and more), stock and prices over real minutes to months, and compares towns.
- **Manual Player Trading** (enabled by default): Buy from a town's stock or sell listed market items (and tag/saturation equivalents like modded logs, planks, and foods) at live local prices with a per-player daily emerald budget per town. Can be toggled off in config.

---

## Requirements

| Requirement | Version |
|---|---|
| Minecraft | **1.20.1** |
| Forge | **47.1.0+** |
| Fabric | **Fabric Loader 0.15.6+** + **Fabric API** |
| Java | **17** |
| Optional integrations | **Jade** (block & tourist tooltips), **Create** (free seats on stopped contraptions & trains) |

Install the jar for your loader in `mods/` on both the server and every client.

---

## Quick Start

> **Remember: tourists do not walk.** They wait on platforms until a minecart, boat, or Create seat carries them.

1. Craft a **Town Centre** (8 obsidian around 1 diamond) and place it to found your first town.
2. Craft a **Platform Interface** (rails in the corners, iron ingots on the edges, redstone in the middle) and place it inside the town boundary.
3. Open the Platform Interface, click **Set Path**, and click two blocks to mark where tourists wait along the track.
4. Found a second town some distance away (trips averaging under 100 blocks pay nothing) and add a platform there too.
5. Stop an empty minecart (or boat / Create train) within the platform's search radius. Once a tourist boards, carry them to the second town's platform and pause for a few seconds so they alight.
6. At the destination **Town Centre**, open **Resources → Payment** and claim your emerald payout (or pull it out with hoppers/pipes).

### Player Guides
- [Founding a Town](vault/Guides/Founding%20a%20Town.md)
- [Platform Interfaces](vault/Guides/Platform%20Interfaces.md)
- [AUTO Routes](vault/Guides/AUTO%20Routes.md)
- [Payment Board Payouts](vault/Guides/Payment%20Board%20Payouts.md)

---

## Configuration (Server Owners & Modpacks)

Everything is designed to be tuned without recompiling—**both `businesscraft.toml` and all CSV files hot-reload automatically while the game is running**, and `/bc validate` checks every file for errors.

| What | Where |
|---|---|
| Main settings | `config/businesscraft.toml` |
| Items, recipes, upgrades, biome kits, tourist deals | `config/businesscraft/*.csv` (`items.csv`, `productions.csv`, `upgrades.csv`, `biomes.csv`, `tourist_trades.csv`) |
| Town pace dials | `production.speedMultiplier`, `research.speedMultiplier` |
| Subsystem toggles | `production.enabled`, `research.enabled`, `contracts.enabled`, `trading.enabled`, `tourists.enabled` |
| Fare rate & curve | `economy.metersPerEmerald` (default 100 blocks/emerald), `economy.minPayoutDistance`, `economy.payoutCurveExponent` |
| Custom currency | Edit the `money` row in `config/businesscraft/items.csv` (default `minecraft:emerald`)—fares, courier fees, and trades all follow it |
| Admin commands (perm level 2) | `/bc validate`, `/bc reload`, `/bc debug dump`, `/bc cleartowns` |

> **Upgrading between pre-release / beta builds:** There is no automatic config or world migration yet. Back up your world before updating. Existing CSV files in `config/businesscraft/` are never overwritten—delete `items.csv`, `productions.csv`, `upgrades.csv`, `biomes.csv`, or `tourist_trades.csv` to regenerate the latest defaults.

---

## Building From Source

Requires **Java 17**. All core gameplay lives in `common/`, with thin loader adapters in `forge/` and `fabric/`.

```bash
./gradlew :common:test                 # unit tests & short production-sim regression gate
./gradlew :common:productionSim        # 300-production-hour headless economy simulation + report
./gradlew :forge:build :fabric:build   # release jars in forge/build/libs and fabric/build/libs
./gradlew runClient                    # Forge dev client
```

### Documentation & Tooling

| Document | Contents |
|---|---|
| [vault/Home.md](vault/Home.md) | Knowledge vault covering every system, plus player guides |
| [vault/Mod Overview.md](vault/Mod%20Overview.md) | Executive summary and core gameplay loop |
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | Code layout and architecture |
| [docs/VERIFIED_MASTER_PLAN.md](docs/VERIFIED_MASTER_PLAN.md) | Verified roadmap |
| [docs/UI_STYLE.md](docs/UI_STYLE.md) | UI theme tokens and screen pattern |
| [tools/SHOWCASE-TESTBED.md](tools/SHOWCASE-TESTBED.md) | Automated in-game showcase scenes, screenshots & headless production sim |
| [tools/MULTIPLAYER-SMOKE.md](tools/MULTIPLAYER-SMOKE.md) | Two-client dedicated server smoke test |
| [CHANGELOG.md](CHANGELOG.md) | Release and alpha changelog |

---

## Feedback & License

Report bugs or suggestions on [GitHub Issues](https://github.com/Quackers29/BusinessCraft/issues) with your loader, mod version, `latest.log`, and reproduction steps.

Licensed under the [MIT License](LICENSE).
