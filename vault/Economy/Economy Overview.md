---
tags:
  - overview
  - economy
---
# Economy Overview

**TL;DR**: Towns earn emeralds from arriving tourists (distance-based fares + milestone bonuses), delivered to a claimable Payment Board; a global market and currency config round out the economy.

## Systems in this area
- **Distance Payment Calculation** — Each batch of arriving tourists pays the destination town emeralds based on how far they actually traveled along their route (real path distance, not straight-line). A batch whose average distance is below `economy.minPayoutDistance` pays nothing; any batch that qualifies pays at least 1 emerald.
- **Distance Milestone Resolution** — Long journeys earn bonus items on top of the fare: the longest configured milestone distance the trip beats decides the reward (defaults: an apple at 1000 m and bread at 5000 m, scaled per tourist), delivered to the payment board.
- **Global Market Price Calculation** — One shared market tracks a going price for every resource: each completed trade nudges the price toward what was actually paid, auctions with no bids push the price down slightly, prices never fall to zero, and state survives server restarts.
- **Resource Type Expansion and Lookup** — `items.csv` maps game items to resource categories (wood, iron, food, etc.). The optional `equivalents` column adds item ids and `#namespace:path` item tags worth one unit each; the bundled file lists `#minecraft:logs` for wood and `#minecraft:planks` for planks, so modded logs and planks count too. Food is still matched by saturation, and iron and coal by item name.

- **Town Stock** — A town keeps stock, auction escrow and wants by resource id (`items.csv` `item_id`), not by item, so every equivalent shares one balance: spruce logs and oak logs are both `wood`. Items are converted only where they physically enter or leave: the Town Centre input slot and manual sales credit each item's unit value (an iron block is 9 iron, a nugget a ninth, foods by saturation), carrying fractions until they make a whole unit; goods handed out are the resource's own item (`mc_item_id`), worth one unit. An item no resource covers is kept under its registry name.
- **Storage Caps** — `storage_cap_all` plus `storage_cap_<resourceId>` upgrades set a resource's cap. A town never produces or bids at auction for more than fits, counting held, escrowed and incoming stock. Player deposits and sales, paid-for deliveries and refunds are always kept, even over the cap.

- **Town Stock** — A town keeps stock, auction escrow and wants by resource id (`items.csv` `item_id`), not by item, so every equivalent shares one balance: spruce logs and oak logs are both `wood`. Items are converted only where they physically enter or leave: the Town Centre input slot and manual sales credit each item's unit value (an iron block is 9 iron, a nugget a ninth, foods by saturation), carrying fractions until they make a whole unit; goods handed out are the resource's own item (`mc_item_id`), worth one unit. An item no resource covers is kept under its registry name.
- **Storage Caps** — `storage_cap_all` plus `storage_cap_<resourceId>` upgrades set a resource's cap. A town never produces or bids at auction for more than fits, counting held, escrowed and incoming stock. Player deposits and sales, paid-for deliveries and refunds are always kept, even over the cap.

- **Town Stock** — A town keeps stock, auction escrow and wants by resource id (`items.csv` `item_id`), not by item, so every equivalent shares one balance: spruce logs and oak logs are both `wood`. Items are converted only where they physically enter or leave: the Town Centre input slot and manual sales credit each item's unit value (an iron block is 9 iron, a nugget a ninth, foods by saturation), carrying fractions until they make a whole unit; goods handed out are the resource's own item (`mc_item_id`), worth one unit. An item no resource covers is kept under its registry name.
- **Storage Caps** — `storage_cap_all` plus `storage_cap_<resourceId>` upgrades set a resource's cap. A town never produces or bids at auction for more than fits, counting held, escrowed and incoming stock. Player deposits and sales, paid-for deliveries and refunds are always kept, even over the cap.

- **Town Stock** — A town keeps stock, auction escrow and wants by resource id (`items.csv` `item_id`), not by item, so every equivalent shares one balance: spruce logs and oak logs are both `wood`. Items are converted only where they physically enter or leave: the Town Centre input slot and manual sales credit each item's unit value (an iron block is 9 iron, a nugget a ninth, foods by saturation), carrying fractions until they make a whole unit; goods handed out are the resource's own item (`mc_item_id`), worth one unit. An item no resource covers is kept under its registry name.
- **Storage Caps** — `storage_cap_all` plus `storage_cap_<resourceId>` upgrades set a resource's cap. A town never produces or bids at auction for more than fits, counting held, escrowed and incoming stock. Player deposits and sales, paid-for deliveries and refunds are always kept, even over the cap.

## How it connects
Tourist arrivals are batched per origin town over a short ~1-second visit buffer, then a single bundled reward (fare emeralds + any milestone items) is posted to the destination town's Payment Board ([[Town/Town Overview|Town]]) for players to claim. Payment rates and milestone thresholds are configured in [[Config/Config Overview|Config]] (`businesscraft.toml`).
