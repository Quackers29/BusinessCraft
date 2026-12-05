# Economy & Production Overhaul Plan

> Grounded in a live 300-production-hour headless simulation (`./gradlew :common:productionSim`) of `main` (`3682f7e`) across all 9 bundled biome kits.

## 1. Empirical Diagnosis of the Current Default Economy

Running the 300-hour `productionSim` on `main` exposes five structural failure modes:

| Symptom (300h `productionSim` on `main`) | Measured Value | Root Cause |
|---|---|---|
| **Sawmill deadlock** | **0** `planks` produced across all 9 towns | `cap_upgrade` inflates `storage_cap_all` to `31,766`, raising `sawmill`'s `wood > 20%` gate to `6,353`. Meanwhile Research AI spends **99% of wood**, so wood never exceeds ~994. |
| **Population freeze** | 7/9 towns frozen at `80` pop (2/9 at `160`) for **194–252h** | `farming_advanced` costs `planks:40`; with 0 planks ever made, no town ever upgrades farming past its starting kit. |
| **Wasted research** | **82–87%** of purchases wasted (`pop_cap_upgrade`: 171/171 wasted; `border_expansion`: 28/45; `tourism_basic`: 6/6) | In `TownResearchAI`, patience decays `threshold` to `0.0` after 1 day, so towns buy `score = 0` or `score = 0.18` upgrades rather than saving. `basic_settlement` also duplicates `unlock:tourism`. |
| **Clone-town convergence & dead trade** | Only **1 resource (`food`)** traded; **1,324 / 1,388 auctions expired** (4.6% fill rate); `iron`/`coal`/`planks`/`wood` prices flat | Every town can unlock every primary recipe with zero regional specialization, so no town structurally needs another town's exports. `iron` and `coal` have zero recipes. |
| **Runaway money & unused labor** | All 9 towns pegged at `31,766` money cap for **50–63%** of run; WU pegged at `1121 / 1122` | `taxes` prints `1*pop` money with almost no ongoing money sinks; only `farming` (1 WU) consumes work units. |

---

## 2. Design Goals

1. **No deadlocks, minimal waste:** Research AI saves for high-value unlocks and never burns resources on zero-utility upgrades.
2. **True comparative advantage:** Where a town is founded (biome + kit) permanently shapes what it excels at extracting and what it must import — creating sustained, multi-resource inter-town trade.
3. **Clear 3-tier industrial progression:** Towns visibly evolve from **Hamlet** (survival & extraction) → **Market Town** (refining & regional trade) → **Industrial / Civic City** (finished goods, high happiness, tourism hub).
4. **Tight player synergy:** Every bottleneck (scarce iron/coal, regional price spreads on the Market Graph, high-value courier freight, hospitality-boosted tourism) creates rewarding gameplay for the player.
5. **Measured by `productionSim`:** Every phase is verified against quantitative health targets over a 300-hour headless run.

---

## 3. Architecture & Changes by Phase

### Phase 1 — Fix Core Feedback Loops (Engine & AI Guardrails)

Before expanding configs, fix the four mechanics that undermine *any* economy tree:

1. **Research AI utility floor & waste prevention (`TownResearchAI`, `ResearchPipeline`, `ResearchContext`)**
   - Introduce a minimum actionable score floor (`MIN_ACTIONABLE_SCORE = 5.0` or `10.0`): patience decays toward `MIN_ACTIONABLE_SCORE`, **never to `0`**. Towns stay idle and accumulate stock instead of burning wood on `score = 0` (`border_expansion` when uncrowded) or `score = 0.18` (`pop_cap_upgrade` at 80/1900).
   - Skip `unlock:<recipe>` points when the town **already has that recipe unlocked** (stops redundant `tourism_basic` purchases).
   - Ignore blocked border growth (`canExpandBorder == false`) when scoring `border_expansion`.
   - Exclude currency (`money`) from `StorageCapRule`'s `storage_cap_all` fullness check — overflowing tax coffers should trigger a **Treasury** upgrade (`storage_cap_money`) or money sinks, not balloon the food/wood warehouse cap.
2. **Recipe-input demand in the Contract & Want systems (`TownContractComponent`, `TownResearchAI`)**
   - Currently `town.getWantedResources()` only reflects the next unaffordable *upgrade*.
   - Extend wanted resources to also include **`shortInputs()` of unlocked recipes** (inputs that are currently stalling an active industry). That way, a town with a `sawmill` or `foundry` actively bids on `wood`, `coal`, or `iron` auctions to keep production running.
3. **Decouple warehouse caps from percentage recipe gates**
   - Replace `wood > 20%` on `sawmill` with an absolute safety reserve (e.g. `wood > 80`) or a dedicated `storage_cap_money` vs. `storage_cap_all` split so growing storage never stalls existing factories.
   - Support per-resource cap upgrades (`stat:storage_cap_food`, `stat:storage_cap_money`, etc. — `TownUpgradeComponent` and `StorageCapRule` already understand `storage_cap_<id>`!).
4. **Tiered Happiness Basket (`TownProductionComponent.updateHappiness`)**
   - Currently `basic_settlement` grants flat `stat:happiness:50` and food adds up to `50`, so any town at 60% food immediately locks at 100% happiness.
   - Remove the free `+50` flat happiness from `basic_settlement` and compute base happiness from a **multi-tier basket**:
     - **Food security (0–45):** Stock vs. `minStockPercent` (starving drops toward 0).
     - **Shelter & Fuel (0–20):** Sustained by town upkeep consumption of `planks` and `coal` (or stock above reserve).
     - **Prosperity & Amenities (0–25):** Sustained by finished/consumer goods (`tools`, `feast`/`fine_food`, `books`) and civic upgrades (`market_hall`, `tavern`, `library`).
     - **Crowding & Visitor Cheer (±10):** Penalty when `pop > 85% pop_cap`; bonus from arriving tourists.
   - Result: `population_growth` (`happiness > 60`) requires basic shelter/fuel, and late-game growth / boom (`happiness > 80`) requires trade or Tier 3 goods.

---

### Phase 2 — Biome Specialization & Comparative Advantage

Use the existing `prereq_nodes` mechanism in `upgrades.csv` + `starting_nodes` in `biomes.csv` (plus an optional `grant_only` / non-researchable trait marker in `upgrades.csv`) so towns retain lasting regional identities:

| Biome / Kit | Regional Trait(s) Granted | Natural Exports | Structural Imports |
|---|---|---|---|
| **Plains — Farming Village** | `trait_fertile` | `food`, `wool` | `wood`, `planks`, `coal`, `iron`, `tools` |
| **Forest / Taiga — Lumber Camp** | `trait_timber` | `wood`, `planks`, `paper` | `food`, `iron`, `stone`, `tools` |
| **Mountains / Hills — Mining Outpost** | `trait_mining` | `coal`, `iron`, `stone`, `bricks` | `food`, `planks` (mine timbering!) |
| **Desert — Oasis Hub** | `trait_commerce` | `money` (high trade/tourism), `glass` (optional) | `food`, `planks`, `bricks`, `fine_food`, `tools` |
| **River / Plains — Market Hamlet** | `trait_craft` | `tools`, `books`, `fine_food` (secondary processing) | Raw `food`, `wood`, `iron`, `coal`, `wool` |

- Every town can still do **minimal survival subsistence** (basic farming at low speed, or trading for food) so an isolated single town never soft-locks, **but** specialized extraction upgrades (`deep_iron_mine`, `commercial_farms`, `industrial_forestry`) require the matching regional trait.
- Result: towns no longer converge into identical clones — Plains, Forest, Mountain, and Oasis towns form a permanent inter-dependent trade network.

---

### Phase 3 — 3-Tier Resource & Recipe Graph (~11–12 Items)

Compact enough to stay readable in the Market Graph and Trade UI, deep enough for genuine supply chains and labor/money balance:

#### Proposed `items.csv` (11 items)
| `item_id` | Display Name | MC Item / Tag | Base Price | Tier / Role |
|---|---|---|---|---|
| `money` | Emeralds | `minecraft:emerald` | `1.0` | Currency |
| `food` | Food | `minecraft:bread` | `0.2` | T1 — Survival staple (Plains export) |
| `wood` | Wood | `minecraft:oak_log` (`#minecraft:logs`) | `0.25` | T1 — Raw timber (Forest export) |
| `stone` | Stone | `minecraft:cobblestone` (`#minecraft:stone_crafting_materials`) | `0.2` | T1 — Quarry rock (Mountain export) |
| `coal` | Coal | `minecraft:coal` (`#minecraft:coals`) | `0.8` | T1 — Fuel & heating (Mountain / Charcoal) |
| `iron` | Iron Ingot | `minecraft:iron_ingot` | `2.0` | T1/2 — Industrial metal (Mountain export) |
| `wool` | Wool | `minecraft:white_wool` (`#minecraft:wool`) | `0.5` | T1 — Fiber (Plains pasture) |
| `planks` | Planks | `minecraft:oak_planks` (`#minecraft:planks`) | `0.6` | T2 — Construction timber (`wood + wu`) |
| `bricks` | Bricks | `minecraft:stone_bricks` | `1.0` | T2 — Masonry (`stone + coal + wu`) |
| `paper` | Paper | `minecraft:paper` | `0.7` | T2 — Civic/research stock (`wood + wu`) |
| `tools` | Tools | `minecraft:iron_pickaxe` | `6.0` | T3 — Industrial multiplier (`iron + planks + coal + wu + money`) |
| `feast` | Fine Food | `minecraft:pumpkin_pie` | `1.5` | T3 — Prosperity & hospitality (`food + coal + wu`) |

#### Key Production Chains (`productions.csv`)
- **Labor & Maintenance (preventing infinite WU / money):**
  - `work_unit_production`: `wu:0.35*pop` (every 2m) — labor scales strictly with population.
  - `taxes`: `money:0.5*pop` (every 20m) — modest baseline tax, NOT enough to cap money alone.
  - `population_maintenance`: consumes `food:1*pop` every 20m.
  - `town_heating` (unlocked at pop > 15 or via housing): consumes `coal:0.15*pop` every 20m (contributes to Shelter/Warmth happiness).
  - `civic_upkeep` (unlocked with Tier 2/3 buildings): consumes `money` + `paper`/`planks` to keep large towns spending money.
- **Tier 1 Extraction (meaningful WU costs + specialization):**
  - `farming`: `wu:2 → food:8` (fast in Plains via `trait_fertile` upgrades)
  - `pasture`: `wu:2;food:2 → wool:6` (Plains)
  - `woodcutting`: `wu:2 → wood:8` (fast in Forest)
  - `quarrying`: `wu:3 → stone:10` (Mountain/Hills)
  - `coal_mining`: `wu:3;planks:1 → coal:6` (Mountain — creates timber demand!)
  - `iron_mining`: `wu:4;planks:2;coal:2 → iron:4` (Mountain — consumes planks + coal!)
  - `charcoal_kiln`: `wu:2;wood:8 → coal:3` (Forest fallback so coal isn't dead without mountains, at lower efficiency)
- **Tier 2 Refining (absolute safety reserve conditions, not `%` of cap):**
  - `sawmill`: `wu:4;wood:8;money:1` (cond: `wood>60`) → `planks:10`
  - `masonry`: `wu:4;stone:8;coal:2;money:1` (cond: `stone>60`) → `bricks:6`
  - `paper_mill`: `wu:3;wood:4;money:1` (cond: `wood>60`) → `paper:6`
- **Tier 3 Finished Goods (consume T2 + WU + money, feed high-tier upgrades & happiness):**
  - `toolsmith`: `wu:6;iron:2;planks:2;coal:2;money:3` → `tools:2`
  - `bakery_feast`: `wu:4;food:10;coal:1;money:1` (cond: `food>200`) → `feast:4`
- **Civic & Growth Recipes:**
  - `population_growth`: `happiness>60;surplus:food;pop<pop_cap` → `pop:0.03` (faster boom recipe when `happiness>80` and `feast>20`)
  - `border_expansion_production`: `pop>80%pop_cap;crowding>1` → `border:1` (now actually reachable because `pop_cap` stays realistic!)

#### Upgrade Tree Rebalance (`upgrades.csv`)
- Remove `unlock:tourism` duplication between `basic_settlement` and `tourism_basic` (make `tourism_basic` grant `stat:tourist_cap:5` + `speed:tourism:0.5` instead).
- Require **Tier 2 & Tier 3 goods** for mid/late upgrades so every refined item has a structural sink:
  - `farming_advanced`: costs `planks:40;tools:4`
  - `granary_upgrade` (`storage_cap_food`): costs `planks:80`
  - `warehouse_upgrade` (`storage_cap_all:2500`, max 4): costs `planks:100;bricks:60`
  - `treasury_upgrade` (`storage_cap_money:5000`, max 5): costs `bricks:40;iron:20`
  - `pop_cap_upgrade` (`stat:pop_cap:50`, max 10): costs `planks:120;bricks:80`
  - `market_hall`: costs `planks:100;bricks:80;money:250` → boosts `taxes` + `happiness`
  - `library` / `research_advanced`: costs `paper:80;planks:60;money:200` → boosts `research` speed
  - `inn_hospitality`: costs `feast:40;planks:80;wool:40` → boosts `tourist_cap` + `happiness`

---

### Phase 4 — Tourism ↔ Economy & Player Market Integration

- **Tourism spending:** When a player delivers tourists to a town (or when `tourism` ticks), high-notoriety towns consume a small amount of `feast` (if available) for bonus fare / visitor cheer, giving towns a continuous consumer sink for Tier 3 goods.
- **Dynamic Market & Price Discovery:** With 5+ specialized exports across biomes, `TownMarket` prices diverge naturally (e.g. `iron` cheap in Mountain towns, expensive in Plains/Forest towns; `food` cheap in Plains, expensive in Mountain/Desert towns), turning the **Market Graph** ("Other Towns" view) into an actionable trading dashboard for players.
- **Contract Lot Sizing & Expiration Hygiene:** Reduce spam of unbought auctions by scaling relist cooldown when an auction expires with zero bids, and allow towns with `shortInputs()` to bid aggressively (`wantedBidMultiplier`) on stalled-recipe inputs.

---

## 4. Target Quantitative Health Gates (`productionSim` 300h)

Add these soft/hard benchmark checks to `ProductionReport` as each phase lands:

| Metric | Current (`main`) | Target |
|---|---|---|
| Wasted research share | 82–87% | **< 15%** |
| Distinct resources traded on contracts | 1 (`food` only) | **≥ 5** (`food`, `wood`/`planks`, `coal`, `iron`, `stone`/`bricks`, `tools`) |
| Auction fill rate (`won / listed`) | 4.6% (64 / 1,388) | **> 35%** |
| Tier 2 & Tier 3 production cycles | 0 (`sawmill = 0`) | **> 0 across all T2/T3 recipes** |
| Money time-at-cap | 50–63% | **< 20%** |
| Work-unit utilization | ~1% (pegged at cap) | **Meaningful WU draw across mid/late towns** |
| Town specialization divergence | All 9 identical upgrades | **Distinct upgrade/export profiles per biome kit** |

---

## 5. Suggested PR Breakdown

1. **PR A — Research AI & Cap Sanity (Phase 1a):** Minimum score floor in `TownResearchAI`, skip redundant unlocks/blocked borders in `ResearchPipeline`, exclude `money` from `storage_cap_all` fullness trigger, add `shortInputs()` to wanted resources for contract bidding.
2. **PR B — Multi-Tier Happiness & Upkeep (Phase 1b):** Replace food-only happiness + free `+50` flat modifier with tiered survival/shelter/prosperity happiness basket and balanced tax/upkeep sinks.
3. **PR C — Biome Traits & 3-Tier Configs (Phases 2 & 3):** Add `grant_only` / biome trait support, update bundled `items.csv`, `productions.csv`, `upgrades.csv`, `biomes.csv`, and update `ShowcaseProductionLayout` to include Mountain/Forest/Plains/Desert/Craft kits.
4. **PR D — Contract Cooldowns, Tourism Synergy & `ProductionReport` Health Gates (Phase 4):** Add auction relist backoff, hospitality sinks, and quantitative economy health assertions in `ProductionSimulationTest`.
