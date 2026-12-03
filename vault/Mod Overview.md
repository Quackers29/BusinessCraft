---
tags:
  - overview
---
# BusinessCraft — Mod Overview

**TL;DR**: Town management + tourism economy mod (Forge & Fabric) — players place a Town Centre block to found a town, add up to ten Platform Interface blocks inside the boundary, and earn emeralds when tourists ride real distances between towns.

## The core loop
1. **Found a town** by placing a **Town Centre** block (`town_interface`; no town owner). A town starts with radius `general.defaultBorderRadius` (default 10) and must be at least `newRadius + existingRadius` away from other towns (20 blocks for two fresh towns).
2. **Build platforms** by placing **Platform Interface** blocks inside the boundary (up to 10 per town) — each block is one platform with path, destinations, search radius, and spread edited on the block screen.
3. **Tourists spawn** at enabled platforms (population-driven) and **wait for minecarts, boats or Create seats** — they do not walk.
4. **Arrivals pay**: the destination town earns emeralds based on the distance each tourist actually traveled. Long journeys also trigger milestone rewards.
5. **Towns grow** on their own: production, research and upgrades (on by default, slow paced) raise population and caps, including how many tourists a town can have out. Arrivals add a small bonus to the destination town.

Player-facing walkthroughs are in the guides, starting with [[Guides/Founding a Town|Founding a Town]].

## System areas
- [[Economy/Economy Overview|Economy]] — tourist payments, milestones, global market, currency
- [[Trade/Trade Overview|Trade]] — sell contracts (towns auction surplus with courier or snail-mail delivery), town-to-town trading
- [[Town/Town Overview|Town]] — lifecycle, population, resources, boundaries, platforms, visit history, payment board
- [[Tourists/Tourists Overview|Tourists]] — spawning, allocation, capacity, AI behaviors, expiry, ride mechanics
- [[Production/Production Overview|Production]] — production recipes (farming, population, crafting) and upgrade nodes that scale town stats by level
- [[Config/Config Overview|Config]] — settings file, hot reload, CSV data files, feature toggles
- [[Core/Core Overview|Core]] — cross-cutting utilities (time formatting for all UIs, success/failure handling)

## Decisions & ideas
- [[Town/Decisions/Town Centre and Platform Decisions]]
- [[Tourists/Future Tourism Ideas]]
