---
tags:
  - economy
  - production
  - config
---
# Biomes and Kits

**TL;DR**: Two files describe where a town is founded. `biomes.csv` says what the land does to the town for its whole life: how much labour or material its recipes take, what they yield, and any stat it adds. `kits.csv` holds the starting kits a new town rolls from its biome. Every biome can make everything; a biome changes costs, it does not lock recipes.

## Bundled labour by land
1 is normal; below 1 is cheaper, above 1 dearer. Every land is good at something and poor at something.

| Land | Cheaper | Dearer |
|---|---|---|
| Plains | farming x0.4 | woodcutting x2.5, mining x3 |
| Forest (`#minecraft:is_forest`, `#minecraft:is_taiga`) | woodcutting and charcoal kiln x0.4 | farming x2.5, mining x2.5 |
| Mountains (`#minecraft:is_mountain`) | mining x0.4 (quarry, coal, iron) | farming x3 |
| Dry lands (desert, badlands) | crafting x0.4 (sawmill, paper mill, brickworks, toolsmith) | farming x3, woodcutting x3, mining x2, every diet tier x1.25 |

The Mining Outpost kit (mountains) starts with a quarry.

## `biomes.csv`: biome effects
- **Columns** — `biome_ids,display_name,effects`. `biome_ids` is a `;` list of biome ids, `#biome_tags` or `*`. A line starting with a `#namespace:path` tag is data; other lines starting with `#` are comments.
- **Every matching row applies.** A town in `minecraft:jagged_peaks` gets the `#minecraft:is_mountain` row and the `*` row.
- **Effects** — The same format as `upgrades.csv`:
  - `input:<recipe>:<resource>:<factor>` multiplies how much of an input the recipe uses.
  - `output:<recipe>:<resource>:<factor>` multiplies how much of an output it makes.
  - `stat:<name>:<number>` adds to a town stat, `speed:<recipe>:<number>` adds recipe speed.
  - `unlock:` and `grant:` are refused: a biome cannot hand out recipes. Use a starting upgrade in `kits.csv`.
- **Recipe patterns** — `<recipe>` is a recipe id, `#group` (every recipe whose `group` column in `productions.csv` matches) or `*` (every recipe). `<resource>` is a resource id, `wu` for labour, or `*`.

| Example | Meaning |
|---|---|
| `input:#mining:wu:0.5` | Mining takes half the labour |
| `input:farming:wu:2` | Farming takes twice the labour |
| `input:diet:*:1.25` | Villagers eat 1.25x whatever diet tier they are on |
| `output:#mining:*:1.2` | Every mine yields 20% more |

## Research uses the same effects
`input:` and `output:` work in `upgrades.csv` too, so research can make a recipe cheaper (`input:*:wu:0.9`) or richer. On a repeatable upgrade the factor compounds per level: 0.9 at level 1, 0.81 at level 2. The upgrade screen shows them as `x0.9`.

## How factors combine
Every factor covering a recipe and resource multiplies: biome rows, then each researched upgrade. No factor means x1. They are kept apart from `stat:` and `speed:` values, which add.

```mermaid
flowchart LR
  B[biomes.csv rows for the town's biome] --> F[recipe factor]
  U[researched input:/output: effects, factor^level] --> F
  R[productions.csv amount] --> X((x))
  F --> X
  X --> A[amount the town pays or receives]
```

The production screen shows amounts and rates after factors. A factor applies the moment the town's biome or upgrade levels change; a reload recalculates it.

## `biome:` research requirements
`prereq_nodes` in `upgrades.csv` may name `biome:<biome id>` or `biome:#<tag>`. Only towns in that biome can research the node, for example a deep mining tier with `biome:#minecraft:is_mountain`. The upgrade screen lists it as "Biome: Mountain".

## `kits.csv`: starting kits
- **Columns** — `kit_id,kit_name,description,biome_ids,weight,starting_nodes,starting_values`.
- A new town rolls one kit among those listing its biome, by `weight`. A kit with weight 0 is never chosen. `starting_nodes` are upgrades granted at founding; `starting_values` set stock and stats once. The kit applies only when the town is founded.

## Validation
`/bc validate` checks that every `input:`/`output:` effect names a recipe or `#group` that exists, and a resource that is an input (or output) of a recipe it covers; that a biome row names valid biomes; and that `biome:` requirements are a biome id or tag. See [[Config/Config Overview|Config]].
