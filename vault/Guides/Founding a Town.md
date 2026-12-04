---
tags:
  - guide
  - town
---
# Founding a Town

**TL;DR**: Craft a Town Centre, place it away from other towns, and a town exists. Nobody owns it, and it runs itself.

## Craft the Town Centre
Eight obsidian around one diamond:

| | | |
|---|---|---|
| Obsidian | Obsidian | Obsidian |
| Obsidian | Diamond | Obsidian |
| Obsidian | Obsidian | Obsidian |

A server can switch this recipe off (`general.craftableTownInterface`). Town Centres already in the world are then nearly indestructible in survival.

## Place it
- Placing the block founds the town.
- Each town has a round boundary, 10 blocks in radius at the start. A new Town Centre must be at least both radii away from any other town: 20 blocks between two new towns. A refused block is refunded with a message.
- Fares depend on distance, so put towns much further apart than the minimum. Trips averaging under 100 blocks pay nothing.
- The boundary grows only through upgrades, never into a neighbour.

## What you start with
The biome picks a random starting kit: population 5 to 8, some food, wood and emeralds, and sometimes a head start such as woodcutting or tourism. A desert can give an Oasis Settlement; forests lean towards wood.

## The Town Centre screen
Right-click the block.

| Tab | Shows | Buttons below |
|---|---|---|
| Overview | population, tourists, summary | Ranking, Map View |
| Resources | town stock | Trade, Payment, Contracts |
| Production | recipes and research | Upgrades and production lists |
| Settings | the Platforms list (read only) | Visitor History, Edit Name |

The Trade button is greyed out if the server turns trading off in config.

## How a town grows
- With production on (the default), the town farms, makes work units, collects taxes and gains population while it is happy, fed and below its population cap. It chooses its own research. You do not manage it.
- The default pace is very slow: a new villager takes about two in-game days, and development takes many days. An in-game day is 20 minutes.
- You can help by feeding items into the Town Centre input slot, by hand or with hoppers from the top or sides. Only items the town counts as resources are accepted.
- A town needs population 5 to send tourists.

## Breaking a Town Centre
In survival it drops only when mined with a diamond-tier pickaxe or better. Breaking it removes the town: its platforms go inactive, their tourists are dismissed and its open contracts are cancelled. Items in its input slot and Payment Board buffer drop on the ground; unclaimed Payment Board rewards are lost, so claim them first.

## Next
[[Platform Interfaces]]
