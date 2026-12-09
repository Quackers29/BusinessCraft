---
tags:
  - economy
  - production
---
# Supply Chain

**TL;DR**: The bundled economy has eleven goods in three tiers plus emeralds. Every good has a maker, a steady use (a need or a recipe) and a biome where it is cheaper to make. Every town can research every recipe; land only changes the labour each costs ([[Economy/Biomes and Kits|Biomes and Kits]]), so towns specialise and trade ([[Economy/Make or Buy|Make or Buy]]).

```mermaid
flowchart LR
  subgraph Raw
    food[Raw Food]
    wood[Wood]
    stone[Stone]
    coal[Coal]
    iron[Iron]
  end
  subgraph Refined
    rations[Rations]
    planks[Planks]
    bricks[Bricks]
    paper[Paper]
  end
  subgraph Finished
    meals[Meals]
    tools[Tools]
  end
  food --> rations
  food --> meals
  coal --> meals
  wood --> planks
  wood --> paper
  wood -- kiln --> coal
  planks --> coal
  planks --> iron
  coal --> iron
  stone --> bricks
  coal --> bricks
  iron --> tools
  planks --> tools
  coal --> tools
```

## Goods
| Good | Item (placeholder) | Made by | Used by |
|---|---|---|---|
| Raw Food | apple | Farming | diet (last tier), Bakery, Kitchen |
| Wood | oak log | Woodcutting | heating (fallback), Sawmill, Paper Mill, Charcoal Kiln, research |
| Stone | cobblestone | Quarrying | Brickworks, research |
| Coal | coal | Coal Mining, Charcoal Kiln | heating, Kitchen, Brickworks, Iron Mining, Toolsmith |
| Iron Ingot | iron ingot | Iron Mining | Toolsmith, research |
| Rations | bread | Bakery | diet |
| Planks | oak planks | Sawmill | housing (fallback), mines, Toolsmith, research |
| Bricks | bricks | Brickworks | housing, Kitchen, Toolsmith and storage, pop cap research |
| Paper | paper | Paper Mill | civic (fallback), Library |
| Meals | cooked beef | Kitchen | diet (best tier) |
| Tools | grindstone | Toolsmith | civic, Better Tools (every recipe needs 10% less labour) |

At a trade desk or input slot, vanilla and modded foods match tiers by hunger + saturation score via `@food:<min>..<max>` in `items.csv` (raw food 2–8 plus wheat, rations 8–15, meals 15+ plus pumpkin pie; harmful food is refused; explicit item ids/tags win over ranges). Custom stackable items to replace the placeholders are planned (M7.18). `/bc validate` warns when an `items.csv` item does not stack.

## Research
Recipes are unlocked by research in `upgrades.csv`; mid and late upgrades cost refined goods and emeralds (for example Pop Cap Upgrade: planks, bricks, emeralds; Kitchen: bricks, planks, emeralds). A town that cannot make a cost buys it ([[Economy/Make or Buy|Make or Buy]]).

## Related
[[Economy/Needs|Needs]], [[Economy/Labour|Labour]], [[Economy/Biomes and Kits|Biomes and Kits]], [[Production/Production Overview|Production]]
