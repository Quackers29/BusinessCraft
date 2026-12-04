# CurseForge listing draft (0.9.0-beta)

Paste each section into the matching CurseForge field.

## Project settings

| Field | Value |
|---|---|
| Name | BusinessCraft |
| File release type | Beta |
| Game version | 1.20.1 only |
| Mod loaders | Forge, Fabric (one file each; tag each file with its loader) |
| Environment | Client and server |
| License | MIT |
| Relations | Fabric API (required dependency, Fabric file); Jade (optional dependency); Create (optional dependency) |
| Source and issues | https://github.com/Quackers29/BusinessCraft and https://github.com/Quackers29/BusinessCraft/issues |

## Summary

Found towns, build the rail and boat links between them, and get paid by distance for carrying their tourists. Minecraft 1.20.1 beta.

## Description

**BusinessCraft gives your transport network a reason to exist.** Towns produce tourists. You carry them. The town they arrive in pays emeralds for the distance they actually travelled.

> **Beta: back up your world.** Saves, config and data files may break between beta versions, with no migration. After updating an older install you may need to delete `productions.csv`, `upgrades.csv` and `items.csv` from `config/businesscraft/` so the new defaults are written. Minecraft **1.20.1** only (Forge and Fabric).

### Quick start

**Tourists do not walk.** They wait where they appear until a minecart, boat or Create seat carries them.

1. Craft and place a **Town Centre** (8 obsidian around 1 diamond).
2. Craft **Platform Interface** blocks (rails in the corners, iron ingots on the edges, redstone in the middle) and place one inside the town.
3. Open it, press **Set Path** and click the two ends of your track.
4. Do the same for a second town, well over 100 blocks away.
5. Stop an empty minecart by a waiting tourist, drive them to the other town and wait on its platform.
6. Claim the fare at that Town Centre under **Resources → Payment**.

### Features

- Towns with their own population, stock, production, research and upgrades
- Distance-based fares, milestone rewards and a claimable Payment Board
- Platforms that learn your routes in Auto mode
- Tourists with 32 looks, names and distance ranks, plus the Conductor's Clipboard
- Contracts: towns auction surplus goods to each other, and you can take courier jobs
- Manual trading in market items at prices set by the global market and each town's needs, with a daily emerald budget per player per town (on by default, toggleable in config)
- Editable config and CSV data files that reload in game

### What to expect

- The default pace is **very slow**. Towns develop over many in-game days. Server owners can speed this up with `production.speedMultiplier` and `research.speedMultiplier`.
- Most towns start unconnected. Contracts are a bonus; no town needs a trading partner to progress.
- Create support uses free seats on stopped contraptions and has not yet been verified in a live game.

### Feedback

Bugs and ideas: [GitHub Issues](https://github.com/Quackers29/BusinessCraft/issues). Please include your loader, mod version, `latest.log` and steps to reproduce.
