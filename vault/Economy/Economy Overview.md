---
tags:
  - overview
  - economy
---
# Economy Overview

**TL;DR**: Towns earn emeralds from arriving tourists (distance-based fares + milestone bonuses), delivered to a claimable Payment Board; a global market rounds out the economy. The currency is the item the `money` row of `items.csv` maps to (emerald by default; see [[Config/Config Overview|Config]]).

## Systems in this area
- **Distance Payment Calculation** — Each batch of arriving tourists pays the destination town emeralds based on how far they actually traveled along their route (real path distance, not straight-line). A batch whose average distance is below `economy.minPayoutDistance` pays nothing; any batch that qualifies pays at least 1 emerald.
- **Arrival Reward** — On top of the board fare, the destination town gets a small bonus for itself, so connected towns develop a little faster than isolated ones. `tourists.arrivalReward = "treasury"` (default) adds `tourists.arrivalRewardSize` percent (default 10) of the batch fare to the town's own `money` stock, carrying fractions between arrivals and never passing the storage cap. `"happiness"` raises the town's visitor cheer to that many points: it does not stack, loses 1 point per 2400 ticks (10 points last one in-game day), is saved with the town, and shows only while happiness is below 100. `"none"` or size 0 turns it off. Arrivals that pay no fare (too short, no distance) and a town's own tourists earn nothing. The bonus is new emeralds; the fare is not reduced.
- **Distance Milestone Resolution** — Long journeys earn bonus items on top of the fare: the longest configured milestone distance the trip beats decides the reward (defaults: an apple at 1000 m and bread at 5000 m, scaled per tourist), delivered to the payment board.
- **Global Market Price Calculation** — One shared market tracks a going price for every resource: each completed trade nudges the price toward what was actually paid, auctions with no bids push the price down slightly (never below half the reference price on their own), prices never fall to zero, and state survives server restarts.
- **Player Influence and Town Prices** — Player trades add a temporary offset to the global price that halves each in-game day; each town then adjusts that price by its stock against its target range ([[Trade/Trade Overview|Trade]]). Only resources in `items.csv` are tradable by players.
- **Market Price History** — Hourly global and per-town mid-price history is kept for 7 in-game days (168 samples), persisted with the world, and plotted on the Market graph screen opened from the trade window ([[Economy/Market Price History|Market Price History]]).
- **Reference Prices** — Until trades move it, a resource's market price is its `base_price` in `items.csv`. When that is blank it is derived from the cheapest recipe making the resource: half an emerald per cycle minute plus the inputs at their own prices, divided by the yield (amounts that scale with population assume 5 villagers). Emeralds are 1, and a resource with neither is 1. Bundled: wood 0.25, food 0.2, planks 1, coal 1, iron 2.
- **Resource Type Expansion and Lookup** — `items.csv` maps game items to resource categories (wood, iron, food, etc.). The optional `equivalents` column adds item ids and `#namespace:path` item tags worth one unit each; the bundled file lists `#minecraft:logs` for wood and `#minecraft:planks` for planks, so modded logs and planks count too. Food is still matched by saturation, and iron and coal by item name.

- **Town Stock** — A town keeps stock, auction escrow and wants by resource id (`items.csv` `item_id`), not by item, so every equivalent shares one balance: spruce logs and oak logs are both `wood`. Items are converted only where they physically enter or leave: the Town Centre input slot and manual sales credit each item's unit value (an iron block is 9 iron, a nugget a ninth, foods by saturation), carrying fractions until they make a whole unit; goods handed out are the resource's own item (`mc_item_id`), worth one unit. An item no resource covers is kept under its registry name.
- **Reserves** — A town measures stock in hours of its own use and buys, sells, prices and feels happy about food by that ([[Economy/Reserves|Reserves]]).
- **Storage Caps** — `storage_cap_all` plus `storage_cap_<resourceId>` upgrades set a resource's cap. A town never produces or bids at auction for more than fits, counting held, escrowed and incoming stock. Player deposits and sales, paid-for deliveries and refunds are always kept, even over the cap.


## How it connects
Tourist arrivals are batched per origin town over a short ~1-second visit buffer, then a single bundled reward (fare emeralds + any milestone items) is posted to the destination town's Payment Board ([[Town/Town Overview|Town]]) for players to claim. Payment rates and milestone thresholds are configured in [[Config/Config Overview|Config]] (`businesscraft.toml`).
