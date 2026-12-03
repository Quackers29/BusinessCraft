---
tags:
  - overview
  - town
---
# Town Overview

**TL;DR**: A town is registered when a player places one **Town Centre** block — it has a name, centre position, population, resources, payment board, up to ten **Platform Interface**–linked platforms, visit history, and a border radius (config base plus upgrade bonus, not population). There is no town owner.

## Systems in this area
- **Boundaries & Placement** — Each town has a protected radius: `general.defaultBorderRadius` (default 10) plus any `border` bonus from upgrades and recipes. Growth that would reach into a neighbouring town is refused. A new Town Centre must be at least `newRadius + existingRadius` away from any other town, and names are validated on creation/rename.
- **Platforms & Reach Checks** — Players add platforms by placing **Platform Interface** blocks inside the town boundary (cap `platforms.maxPerTown`, default 10; separation `platforms.minSeparation`, default 5 blocks). Path endpoints, search radius, spread, destinations, and enable/disable are edited on the platform block; the Town Centre only lists platforms (read-only, from the Platforms button on its Settings tab). Mutating town/platform actions require the player to stand within 8 blocks.
- **Platform Storage** — The town is the single source of truth for its platforms (interface position, path, enabled flag, destinations, learned routes), saved with the town. Platform Interface placement, breaking, relinking and the town map work whether or not the Town Centre chunk is loaded; a loaded Town Centre sends clients a fresh copy after any change. Editing a platform from its screen still needs the Town Centre chunk loaded.
- **Founding & Linking** — One idempotent, position-keyed hook founds towns and links platforms. Player placement calls it at once (and refunds a refused block); a Town Centre or Platform Interface that arrived any other way (commands, structures) calls it on its first server tick, under the same distance, boundary, cap and separation rules. A refused Town Centre tries again when its chunk reloads; an interface with no town also tries again when a town is founded. Linked interfaces re-check their link only when the town, its platforms or the cap changes.
- **Resources, Stock & Work Units** — Towns maintain an overflow/negative-safe ledger for items and virtual quantities (work units, population, happiness, active tourists), with storage caps scaled by upgrades.
- **Payment Board & Claim Buffer** — Tourist fares, milestone bonuses, trade proceeds, and courier payouts land on the Payment Board as claimable entries (global or player-specific, 7-day expiry, capped at 100; claimed and expired entries make room before any unclaimed one) backed by an 18-slot claim buffer. The town's stored buffer is the only copy: the hopper handler is a live view of it, and removal by item type never touches tagged (contract, enchanted, named) or damaged stacks.
- **Input Slot & Automation** — The Town Centre input slot takes only plain town resources (`items.csv` entries and their equivalents) and contract cargo; anything carrying extra item data is refused. Hoppers and pipes feed it from the top or sides (they cannot pull items back out of it) and empty the claim buffer from below, which never accepts insertion. Both loaders follow the same per-face container rules.
- **Visits & Leaderboard** — Tourist arrivals from the same origin within ~1 second are batched into one payment and notification, recorded in rolling visit history, and aggregated into town leaderboard rankings.
- **Production & Biome Kits** — Production recipes (population growth, work units, farming, tourist generation) run on a progress clock; biome kits grant founding bonuses filtered by feature toggles in [[Config/Config Overview|Config]].
- **Autonomous Trading** — Towns list surplus resources on the contract board and bid on goods they need, in proportion to what they can afford ([[Trade/Trade Overview|Trade]]) (including courier cost budgets, at most `contracts.maxActivePerTown` active contracts per town, default 3, and no simultaneous buy/sell of the same resource).
- **Client Sync** — Container data and server snapshots keep Town Centre screens (resources, platforms, visit history) in sync with server state.

## How it connects
A town is founded by placing a **Town Centre** block. Platform Interface blocks define where [[Tourists/Tourists Overview|Tourists]] spawn and travel. Arrivals pay emeralds through the [[Economy/Economy Overview|Economy]] pipeline into the Payment Board; [[Production/Production Overview|Production]] and [[Trade/Trade Overview|Trade]] consume and exchange town resources to fund growth and upgrades.

## Decisions
- [[Town/Decisions/Town Centre and Platform Decisions]]
