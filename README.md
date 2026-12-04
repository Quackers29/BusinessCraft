# BusinessCraft

A town and tourism transport mod for Minecraft **1.20.1**, on **Forge** and **Fabric**.

You found towns, build the transport between them, and carry their tourists. The destination town pays by the distance each tourist actually travelled. Towns produce, research and trade among themselves; you are the transport operator, not the mayor.

**Status: heading into the 0.9 beta.** Saves, config and data files may break between beta versions. The exact version of a build is `mod_version` in [`gradle.properties`](gradle.properties).

## Requirements

| | |
|---|---|
| Minecraft | 1.20.1 only |
| Forge | 47.1.0 or newer |
| Fabric | Fabric Loader 0.15.6 or newer, plus Fabric API |
| Java | 17 |
| Optional | Jade (tooltips), Create (tourists use free seats on stopped contraptions; not yet verified in a live game) |

Install the jar for your loader in `mods/` on the server and on every client.

## Quick start

> **Tourists do not walk.** They stand where they spawn until a minecart, boat or Create seat carries them.

1. Craft a **Town Centre** (8 obsidian around 1 diamond) and place it. This founds a town.
2. Craft **Platform Interface** blocks (rails in the corners, iron ingots on the edges, redstone in the middle) and place one inside the town boundary.
3. On the Platform Interface, press **Set Path** and click two blocks to mark the track.
4. Found a second town some distance away and give it a platform too. Trips averaging under 100 blocks pay nothing.
5. Stop an empty minecart within the platform's search radius. Once a tourist boards, take them to a platform in the other town and stay still there for a few seconds. A tourist without a fixed destination may choose to ride on; drive off and come back.
6. At the destination Town Centre, open **Resources → Payment** and claim the reward.

Player guides:

- [Founding a Town](vault/Guides/Founding%20a%20Town.md)
- [Platform Interfaces](vault/Guides/Platform%20Interfaces.md)
- [AUTO Routes](vault/Guides/AUTO%20Routes.md)
- [Payment Board Payouts](vault/Guides/Payment%20Board%20Payouts.md)

## What is in the game

- **Towns** with population, stock, storage caps, a payment board, visit history and a ranking.
- **Tourists** with 32 looks, personal names and distance ranks. The **Conductor's Clipboard** shows where nearby tourists are from and going.
- **Platforms**, up to 10 per town, each with its own path and destination mode (Any, Auto or Specific).
- **Production and research** (on by default): towns farm, cut wood, tax, grow and pick their own upgrades.
- **Contracts** (on by default): towns auction surplus to each other. Players can take courier jobs.
- **Manual trading** (on by default): sell market items to a town and buy from its stock. Prices follow the global market and what the town needs, and each player has a daily emerald budget per town. If turned off in config, the Trade button is greyed out with the tooltip "Trading is disabled in config".

The default pace is **very slow** and assumes towns are mostly left alone: a town develops over many in-game days. Most towns start unconnected, and no town needs a trading partner to progress.

## Server owners

| What | Where |
|---|---|
| Settings | `config/businesscraft.toml` |
| Items, recipes, upgrades, biome kits, tourist deals | `config/businesscraft/*.csv` |
| Faster or slower towns | `production.speedMultiplier`, `research.speedMultiplier` |
| Subsystem switches | `production.enabled`, `research.enabled`, `contracts.enabled`, `trading.enabled` |
| Fares | `economy.metersPerEmerald` (default 100 blocks per emerald per tourist) |
| Currency | The `money` row of `config/businesscraft/items.csv` (default `minecraft:emerald`); fares, courier rewards and trades all use it |
| Commands (permission level 2) | `/bc validate`, `/bc reload`, `/bc debug dump`, `/bc cleartowns` |

Config and CSV files reload while the game runs. `/bc cleartowns` removes town data; use it with care.

### Upgrading between beta versions

There is no migration. Back up your world before updating. Existing files are never overwritten, so after an update you may need to delete these from `config/businesscraft/` in the game or server folder to get the new defaults:

- `productions.csv`
- `upgrades.csv`
- `items.csv`

Existing values in `businesscraft.toml` are also kept. A save from an older version may not load correctly; start a new world if in doubt.

## Feedback

Report bugs and suggestions on [GitHub Issues](https://github.com/Quackers29/BusinessCraft/issues). Include the loader, mod version, `latest.log` and the steps to reproduce.

## Building from source

Needs Java 17.

```bash
./gradlew :common:test                 # unit tests
./gradlew :forge:build :fabric:build   # jars in forge/build/libs and fabric/build/libs
./gradlew runClient                    # Forge dev client
```

The code is shared in `common/`, with thin loader modules in `forge/` and `fabric/`.

| Document | Contents |
|---|---|
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | Code layout and design |
| [docs/VERIFIED_MASTER_PLAN.md](docs/VERIFIED_MASTER_PLAN.md) | Roadmap |
| [docs/UI_STYLE.md](docs/UI_STYLE.md) | UI tokens and screen pattern |
| [vault/Home.md](vault/Home.md) | How each system behaves, plus player guides |
| [tools/SHOWCASE-TESTBED.md](tools/SHOWCASE-TESTBED.md) | Automated in-game scenarios and screenshots (`bash tools/ci.sh`) |
| [tools/MULTIPLAYER-SMOKE.md](tools/MULTIPLAYER-SMOKE.md) | Two-client dedicated server smoke test |
| [CHANGELOG.md](CHANGELOG.md) | Changes |

## License

[MIT](LICENSE)
