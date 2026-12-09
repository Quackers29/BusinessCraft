---
tags:
  - guide
  - economy
  - config
  - modpack
---
# Configuring the Economy

**TL;DR**: A practical guide for server owners and modpack authors covering how BusinessCraft's labour, biomes, needs, reserves, and make-or-buy trade fit together — with flow diagrams, worked numerical examples, and copy-pasteable CSV/TOML snippets.

See also: [[Economy/Economy Overview|Economy Overview]], [[Production/Production Overview|Production Overview]], [[Trade/Trade Overview|Trade Overview]], [[Config/Config Overview|Config Overview]].

---

## 1. How the Economy Fits Together

### Three-tier supply chain & land strengths

Every town can research and run every recipe, but `biomes.csv` changes labour (`wu`) costs by land (`0.4x` cheaper on a biome's strength, `2x–3x` dearer on its weaknesses). Because idle labour is valued against the town's best recipe, towns naturally concentrate on what their land does best and trade for the rest.

```mermaid
flowchart LR
  subgraph Raw["Tier 1 — Raw Goods"]
    food["Raw Food (Plains x0.4)"]
    wood["Wood (Forest x0.4)"]
    stone["Stone (Mountains x0.4)"]
    coal["Coal (Mountains x0.4 / Kiln)"]
    iron["Iron Ingot (Mountains x0.4)"]
  end
  subgraph Refined["Tier 2 — Refined Goods"]
    rations["Rations (Bakery)"]
    planks["Planks (Sawmill · Dry x0.4)"]
    bricks["Bricks (Brickworks · Dry x0.4)"]
    paper["Paper (Paper Mill · Dry x0.4)"]
  end
  subgraph Finished["Tier 3 — Finished Goods"]
    meals["Meals (Kitchen)"]
    tools["Tools (Toolsmith · Dry x0.4)"]
  end

  food --> rations
  food --> meals
  coal --> meals
  wood --> planks
  wood --> paper
  wood -- "charcoal kiln" --> coal
  planks --> coal
  planks --> iron
  coal --> iron
  stone --> bricks
  coal --> bricks
  iron --> tools
  planks --> tools
  coal --> tools
```

### Villager need substitution ladders (`needs.csv`)

Every 20 minutes (scaled by `production.speedMultiplier`), each active need (`pop > min_pop`) pays the **best** tier the town holds enough of. Happiness comes from each need's highest stocked tier (scaled by `stock / buy target`, capped at `1`), added to Basic Settlement's `55` minus `3` while taxes run.

```mermaid
flowchart TD
  subgraph Ladders["Bundled Need Ladders (best tier first)"]
    D1["Diet: Meals (+28)"] --> D2["Rations (+18)"] --> D3["Raw Food (+10)"] --> D4["Unmet: -40 & starve"]
    H1["Heating (pop >= 10): Coal (+7)"] --> H2["Wood (+3)"] --> H3["Unmet: -12"]
    U1["Housing (pop >= 15): Bricks (+7)"] --> U2["Planks (+4)"] --> U3["Unmet: -12"]
    C1["Civic (pop >= 25): Tools (+6)"] --> C2["Paper (+3)"] --> C3["Unmet: -8"]
  end
```

### Per-step multi-batch labour allocation & shadow-wage loop

Every production step (20 ticks), non-batchable recipes (`work_unit_production`, `taxes`, `population_growth`, `needs`) run first, and then batchable recipes (`max_batches > 1`) compete for work units:

```mermaid
flowchart TD
  S["Production step (every 20 ticks)"] --> NB["Run non-batchable recipes & needs"]
  NB --> E{"Makes an upkeep input under 12 h reserve?"}
  E -- yes --> EF["Upkeep emergency: run first using any WU"]
  E -- no --> ST{"All outputs > sell target and not on auction?"}
  ST -- yes --> STP["Stocked: 0 labour (keeps progress)"]
  ST -- no --> MB{"Batch cost > 1.1x local value & market has supply?"}
  MB -- yes --> BUY["Buying: 0 labour, bid at auction instead"]
  MB -- no --> RK["Rank by (output value - input value) / WU"]
  RK --> RUN["Run up to max_batches (extra batches keep 25% WU reserve)"]
  EF --> SW["Update shadow wage (10% smoothing)"]
  RUN --> SW
  SW --> IDLE{"WU sitting at cap?"}
  IDLE -- yes --> TI["Target = 0.5 x best unlocked recipe value/WU (floor 0.1)"]
  IDLE -- no --> TM["Target = marginal (last funded) recipe value/WU"]
  TI --> NB
  TM --> NB
```

### Make-or-buy trade cycle

```mermaid
flowchart LR
  S["Seller: stock > sell target & net rate >= 0"] --> ASK["Ask = market x excess factor - 10% per unsold; floor = own cost x (1 - pressure), min 0.05"]
  ASK --> AUC["Timed Sell Contract Auction"]
  AUC --> WIN{"Any bid >= ask?"}
  WIN -- no --> RET["Return goods, nudge global price down; after 3 unsold: relist pause (20m x 1,2,4,8,16)"]
  WIN -- yes --> DEL["Courier job or snail-mail fallback; seller paid, Global Market learns sale price"]
  B["Buyer: stock < sell target"] --> BID{"Short/wanted OR ask < own cost?"}
  BID -- yes --> LIM["Bid ceiling = own cost lifted towards market budget by urgency"]
  LIM --> AUC
```

---

## 2. Worked Numerical Examples

### Example A: Mountains vs. Plains — shadow wage & reservation prices

Suppose the Global Market stands at `food = 0.25 em` and `coal = 0.50 em`, and both towns are at `1.0x` local price (`stock` inside their reserve window).

- **Plains town** (`farming` WU `x0.4`, `coal_mining` WU `x3.0`):
  - **Farming** (`1 WU -> 8 food`): `0.4 WU` makes `8 x 0.25 = 2.00 em` -> **`5.0 em / WU`**.
  - Even if labour sits idle at cap, `idleWageShare = 0.5` puts its shadow wage target around `0.5 x 5.0 = 2.5 em / WU`.
  - **Own cost of `food`:** `(0.4 WU x 2.5) / 8 = 0.125 em/unit` (half the `0.25` market price -> profitable to export!).
  - **Own cost of `coal`** (`2 WU x 3.0 = 6 WU` + `1 plank` at `0.50 em` -> `4 coal`): `(6 x 2.5 + 0.50) / 4 = 3.88 em/unit` — almost **8x** the `0.50` market price! Plains marks `coal_mining` as **Buying** and bids on Mountain coal auctions.

- **Mountains town** (`mining` WU `x0.4`, `farming` WU `x3.0`):
  - **Coal Mining** (`2 WU x 0.4 = 0.8 WU` + `1 plank` at `0.50 em` -> `4 coal = 2.00 em`): `(2.00 - 0.50) / 0.8 = 1.875 em / WU`.
  - Suppose its shadow wage settles around `0.95 em / WU`.
  - **Own cost of `coal`:** `(0.8 x 0.95 + 0.50) / 4 = 0.315 em/unit` (well below `0.50` -> exports `coal`!).
  - **Own cost of `food`** (`1 WU x 3.0 = 3.0 WU` -> `8 food`): `(3.0 x 0.95) / 8 = 0.356 em/unit` (> `1.1 x 0.25 = 0.275` -> marks `farming` as **Buying** and imports Plains food!).

Result: Plains exports food and imports coal/iron/stone; Mountains exports coal/iron/stone and imports food — with **no hard-coded trade routes**.

### Example B: Reserve-hours targets, floor clamping & local prices

Consider a town with `storage_cap = 2,000` (`90%` clamp = `1,800`), `reserveBuyHours = 48`, `reserveSellHours = 120`, `reserveFloorLow = 100`, `reserveFloorHigh = 300`:

1. **Used resource (`food` at pop 20):**
   - `diet` uses `20 food` per 20-minute day = `20 / 24 = 0.833 food / in-game hour`.
   - `buy target = 0.833 x 48 = 40`, `sell target = 0.833 x 120 = 100`.
   - Local price factor (`TownMarket`):
     - `stock = 0` -> `1.50x` global price (encourages buying and local farming)
     - `stock = 40..100` -> `1.00x` global price
     - `stock = 2,000` (cap) -> `0.50x` global price (encourages selling)
2. **High-use resource (`food` at pop 500, cap 6,000):**
   - `use = 500 / 24 = 20.83 / hr` -> raw sell target `20.83 x 120 = 2,500` (under `90%` clamp `5,400`, so `buy = 1,000`, `sell = 2,500`).
   - If the cap were only `2,000` (`90%` = `1,800`), `sell target` clamps to `1,800` so the town can always reach its sell threshold before hitting the storage wall.
3. **Unused resource (e.g., `stone` before unlocking `brickworks`):**
   - `use = 0` -> falls back to `buy target = 100`, `sell target = 300`.

### Example C: Happiness math — starter hamlet vs. 25-pop vs. late-game town

Base settlement grants `55` happiness; active taxes subtract `3`; growth requires `happiness > 60` (`pop:0.0004*happiness` per minute).

| Town stage | Active needs & stocked tiers | Math | Happiness | Growth / min |
|---|---|---|---:|---:|
| **Starter hamlet (pop 5)** | `diet`: `food` at buy target (`+10`) | `55 + 10 - 3` | **62** | `+0.0248` |
| **Hamlet at 50% food target** | `diet`: `-40 + (10 - (-40)) x 0.5 = -15` | `55 - 15 - 3` | **37** | `0` (stalled) |
| **Mid town (pop 25, base tiers)** | `rations (+18)`, `wood (+3)`, `planks (+4)`, `paper (+3)` | `55 + 18 + 3 + 4 + 3 - 3` | **80** | `+0.0320` |
| **Late town (pop 25+, top tiers)** | `meals (+28)`, `coal (+7)`, `bricks (+7)`, `tools (+6)` | `55 + 28 + 7 + 7 + 6 - 3` | **100** | `+0.0400` |
| **Late town out of fuel** | Same, except `heating` unmet (`-12` instead of `+7`) | `100 - 19` | **81** | `+0.0324` |

---

## 3. Copy-Pasteable Modpack & Server Examples

Edit files under `config/businesscraft/`, then run **`/bc validate`** and **`/bc reload`** in-game — no server restart required.

### `items.csv` — custom resource with tags, weighted items, and `@food:` score ranges

```csv
item_id,display_name,mc_item_id,equivalents,base_price
# Match any modded or vanilla food with hunger + saturation score between 8 and 15:
rations,Rations,minecraft:bread,@food:8..15,0.35
# Match cooked/rich foods scoring 15+ plus explicit overrides (explicit items beat ranges):
meals,Meals,minecraft:cooked_beef,@food:15..;minecraft:pumpkin_pie,1.2
# Weighted items (decimal or a/b fraction) and item tags:
copper,Copper Ingot,minecraft:copper_ingot,minecraft:copper_block=9;minecraft:raw_copper=0.5;#forge:ingots/copper,1.5
```

### `productions.csv` — new batchable recipe in a `#group`

```csv
prod_id,display_name,base_cycle_time_minutes,inputs,conditions,outputs,group,max_batches
copper_smelting,Copper Smelting,8,wu:3;coal:1,,copper:6,mining,30
wire_mill,Copper Wire Mill,10,wu:4;copper:4;money:1,reserve:copper>24h,tools:1,crafting,40
```

### `biomes.csv` — biome multipliers with `#group` and `*` wildcards

```csv
biome_ids,display_name,effects
#minecraft:is_badlands,Badlands Copper Belt,input:#mining:wu:0.4;output:copper_smelting:copper:1.5;input:#farming:wu:3
#minecraft:is_snowy,Frozen North,input:heating:*:1.5;input:#woodcutting:wu:0.6;input:#farming:wu:2.5
```

### `kits.csv` — biome-specific starting kit

```csv
kit_id,kit_name,description,biome_ids,weight,starting_nodes,starting_values
copper_camp,Copper Prospectors,Starts with a quarry and copper stock,#minecraft:is_badlands,60,basic_settlement;quarrying_basic,pop:6;food:400;copper:80;money:750
```

### `needs.csv` — adding a custom villager need ladder

```csv
need_id,display_name,min_pop,cycle_minutes,tiers,unmet,unmet_happiness
diet,Food,,20,meals:1*pop=28;rations:1*pop=18;food:1*pop=10,starve,-40
heating,Heating,10,20,coal:0.2*pop=7;wood:0.5*pop=3,,-12
housing,Housing Upkeep,15,20,bricks:0.15*pop=7;planks:0.25*pop=4,,-12
civic,Civic Upkeep,25,20,tools:0.05*pop=6;paper:0.1*pop=3,,-8
```

### `upgrades.csv` — biome-gated upgrade with compounding `input:`/`output:` factors

```csv
node_id,category,display_name,repeat,prereq_nodes,benefit_description,research_minutes,required_items,effects
deep_copper_shaft,mining,Deep Copper Shaft,max=3;cost=1.5,coal_mining_basic;biome:#minecraft:is_badlands,Cuts mining labour 15% and yields 20% more copper,90,planks:120;copper:80;money:250,input:#mining:wu:0.85;output:copper_smelting:copper:1.2
```

### `businesscraft.toml` — common economy pace & trade dials

```toml
[production]
speedMultiplier = 1.0          # Raise (e.g. 2.0-5.0) for faster progression on short servers
labourAllocation = true        # false = legacy 1-batch file-order mode
labourReservePercent = 25      # WU cap kept unspent for upkeep, taxes and research

[research]
speedMultiplier = 1.0          # Scales research times independently of production

[economy]
reserveBuyHours = 48.0         # Bid below this many in-game hours of stock
reserveSellHours = 120.0       # List surplus above this many hours of stock
buyWhenCheaper = true          # Towns import goods cheaper than making them locally
makeOrBuyMargin = 1.1          # Margin before switching a recipe from Make to Buying
idleWageShare = 0.5            # Value of idle labour as a share of the town's best recipe

[contracts]
minSellPrice = 0.05            # Floor for low-base-price goods such as stone
relistMaxFailures = 3          # Unsold auctions in a row before pausing listings
relistPauseMinutes = 20        # Base pause; doubles (1x->2x->4x->8x->16x) until a sale
```

### Validating your changes

After editing any CSV or TOML file:
1. Run `/bc reload` to hot-reload the registries and config.
2. Run `/bc validate` to check for broken ids, unstackable items, invalid `@food:` ranges, kits that cannot clear the `happiness > 60` starter growth bar, or unreachable upgrades.
3. Open **Trade → Market** in any Town Centre to watch live **Stats**, **Stock**, and **Prices** over real time ([[Economy/Town Graphs|Town Graphs]]).
