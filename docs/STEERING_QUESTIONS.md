# BusinessCraft Steering Questions

This document collects the genuine open design, balance, architecture, server-policy, and roadmap questions found during a full read-only review of BusinessCraft (`0.9.0-alpha26`, commit `0fb89ce7`), its verified and unverified master plans, `V1_PR_PLAN.md`, `vault/`, `tasks/`, `tools/`, and the full `common/`/`forge/`/`fabric/` codebase. Items already settled in `docs/VERIFIED_MASTER_PLAN.md`, PR #76 (typed CSV format + `tourist_trades.csv`), and stacked PRs #70–#80 are not re-asked here. `PR-NN` numbers (PR-10 and up) are the queued PR numbers from `V1_PR_PLAN.md`, not GitHub PR numbers. Also settled earlier and left out: Nether and End towns are not planned, so towns are overworld-only for now (verified plan, 2 Dec). Code references name the file and leave out line numbers, because they move.

**How to answer:** Reply with the question ID and an option letter, or answer in your own words — for example: `G1: B`, `E1: A + let players spend emeralds on extra platforms`, `T1: A (keep top 200 travellers per town)`.

---

## Blocking Summary

Questions that directly block an upcoming PR or design-doc PR (after stacked PRs #70–#80):

| Question ID | Priority | Blocks | Short Topic |
|---|---|---|---|
| **K1** | High | PR-13 (`MA.6` config split) | Prune internal technical keys from `businesscraft.toml` to match P15? |
| **K2** | High | PR-15 (`M2.1`), PR-18 (`M2.7`) | Support Minecraft item/biome tags (`#...`) in `items.csv` & `biomes.csv`? |
| **K4** | Medium | PR-16 (`M2.3`, `M2.4`) | Atomic rollback & in-flight research handling on live CSV `/bc reload` |
| **E4** | High | PR-17 (`M2.9`), PR-18 (`M2.7`, `M2.8`) | Starvation floor & recovery once `farming_basic` costs Work Units |
| **G3** | High | PR-18 (`M2.7`), PR-22 (`M2.19`), PR-35 (`M3.10`) | How tourism connects to town treasury, happiness, and population |
| **E1** | High | PR-18 (`M2.7`), PR-25 (`MA.15`), PR-35 (`M3.10`) | Player emerald sinks before v2.0 |
| **G1** | High | PR-18 (`M2.7`), PR-35 (`M3.10`), `M4`, `M7` | Primary target audience (solo, small SMP, big public server, modpack) |
| **G2** | High | PR-18 (`M2.7`), PR-34–35 (`M3.1`–`M3.3`) | Minute-to-minute player loop once routes are automated |
| **E5** | Medium | PR-10 (`MA.7`), PR-22 (`M2.19`) | Enforce `economy.currencyItem` everywhere or commit to Emeralds only |
| **K3** | Medium | PR-13 (`MA.6`), PR-20 (`MA.13`) | Server-to-client sync for shared config limits (`maxTownNameLength`, etc.) |
| **E3** | High | PR-21 (`M2.16`) | How modular `TownResearchAI` priority rules should be authored |
| **E2** | High | PR-22 (`M2.19`) | Autonomous contract price seeding, poor-town bidding, and free snail mail |
| **U2** | Medium | PR-24 (`MA.15` part 1) | Single target UI pattern & making fixed-size boards responsive |
| **U1** | High | PR-25 (`MA.15` part 2) | Pre-beta trading screen scope (sell-only vs buy+sell) & disabled-button UX |
| **X1** | High | Stage 1 (PR-10–PR-27, `0.9.0-beta`) | Hold `0.9.0-beta` for all remaining pre-beta refactors or ship leaner? |
| **D1** | High | PR-27 (`M1.9`, `M1.11`) | What `0.9.0-beta` promises on save/config compatibility |
| **D2** | Medium | PR-27 (`M1.11`) | MIT licence confirmation, Modrinth/CurseForge upload flow, icon |
| **D3** | Medium | PR-27 (`M1.10`) | Keep `vault/` as dev docs or turn `vault/` into the player wiki? |
| **S1** | High | PR-27 (`M1.11`), PR-41 (`M4.9`) | Public SMP anti-griefing & edit rules before v2.0 town ownership |
| **S2** | High | PR-27 (`M1.11`), PR-34 (`M3.1`) | Passive tourist fares being first-come-first-served (`"ALL"`) in MP |
| **P1** | High | `M1.8`, PR-11 (`MA.17`) | Target server scale & lowering default `platforms.maxSearchRadius` (100) |
| **P2** | Medium | PR-11 (`MA.17`), `M4` | Should unloaded / undiscovered worldgen towns tick production forever? |
| **X2** | High | PR-28–PR-32 (`M6`) | Confirm unverified `M6` plan items (trimmed for `MA.5`/`MA.6` overlap) |
| **V1** | High | PR-30 (`M6.4`), `M5.11`, `M7` | How long to maintain `1.20.1` once `1.21.1` NeoForge/Fabric ships |
| **V2** | Medium | PR-30 (`M6.4`, `M6.5`) | Confirm dropping Quilt (`D2`) and skipping Forge `1.21.1` |
| **V3** | Medium | PR-32 (`M6.8`) | Run showcase & multiplayer-smoke on `1.21.1`, or unit + boot smoke only? |
| **C1** | High | PR-34 (`M3.1`), PR-35 (`M3.10`), PR-38 (`M3.8`) | Tourist Transport Contract auction direction (bid down vs up) & payout source |
| **C2** | High | PR-35 (`M3.3`), PR-38 (`M3.8`) | Recurring contracts vs re-bidding, and penalties for failed/abandoned jobs |
| **R1** | Medium | PR-36 (`M3.4`) | Walk-on/walk-off boarding mechanics when a train departs or floor is raised |
| **E6** | Medium | PR-37 (`M3.6`, `M3.7`), PR-43 (`M5.5`) | Unified Prestige tier names, gameplay perks vs cosmetic, one-time milestones |
| **C3** | High | PR-38 (`M3.8` design doc) | Player leaderboard attribution: contracts only or passive tourists too? |
| **C4** | Medium | PR-38 (`M3.8` design doc), PR-37 (`M3.9`) | Lifetime stats schema, reliability funnel, and leaderboard UI layout |
| **G4** | Medium | PR-40–PR-41 (`M4.3`–`M4.9`) | Worldgen platform starting state and the survival fallback |
| **S3** | Medium | PR-40–PR-41 (`M4`), PR-44 (`M5.12`) | Should map & leaderboard hide undiscovered worldgen towns? |
| **S4** | Medium | PR-40 (`M4`), PR-27 (`M1.11`) | Optional town count cap (and an overworld-only placement check)? |
| **T1** | High | PR-42 (`M5.3` design doc) | Repeat visitors: persistent traveller roster vs physical return trips |
| **T2** | High | PR-42 (`M5.3` design doc) | What repeat-visitor XP/history changes in gameplay & tourist trades |
| **T3** | Medium | PR-42 (`M5.3` design doc) | Roster size cap and pruning policy for persistent tourist personas |
| **U4** | Medium | PR-43 (`M5.6`), PR-27 (`M1.9`) | Re-enable compiled-out F4 debug overlay or drop it from player docs? |
| **U3** | Medium | PR-44 (`M5.12`) | How players toggle & view live tourist flow and contract route lines |
| **R2** | Medium | PR #79 follow-up, `M1.6`, `M7.17` | Stop tourists boarding decorative Create windmills/elevators with seats |
| **R3** | Medium | PR #79 follow-up, `M7.16` | Vanilla boat boarding: 1 seat (leave room for driver) or 2 seats? |

---

## 1. Game Design and Vision (G)

### G1 — Who is the primary audience we balance defaults for?
**Priority:** High  
**Blocks:** PR-18 (`M2.7` economy retune), PR-35 (`M3.10` contract balance), `M4` (worldgen), `M7` (v2.0)  
**Why it matters:** Solo survival, a 5-player friend server, a 50-player public SMP, and a Create-focused modpack want very different default paces, town spacings, anti-griefing rules, and emerald payouts. Without one primary target, defaults end up feeling too slow for solo play and too exploitable for public servers.  
**Current state in the code/plan:** `docs/VERIFIED_MASTER_PLAN.md` (`P4`, `P23`) targets "survival and multiplayer servers" broadly, while `businesscraft.toml` defaults to `defaultBorderRadius = 10` (20-block minimum town spacing), `metersPerEmerald = 100`, and zero ownership/anti-grief controls.  
**Options:**
- **A — Small-to-medium survival SMP + Create modpacks (2–20 players, cooperative/friendly competition):** Defaults tuned for multi-day play with Create trains; moderate pace; light anti-griefing; modpack-friendly configs.
- **B — Solo survival first, SMP second:** Faster progression and generous single-player payouts; server admins tune down for multiplayer.
- **C — Large public SMP servers (20–100+ players):** Slower economy, strict anti-griefing/ownership protections, hard scaling caps, and exploration-gated maps by default.
- **D — Ship one balanced default (Option A) plus 2–3 documented preset examples in the wiki** (Solo, Public SMP, Hardcore).

**Recommendation:** **D (anchored on A).** Create-flavoured survival and small-to-medium friend servers are the clearest fit for a living transport economy, and preset examples keep solo and big-server owners covered without bloating code.

---

### G2 — What should the player actually be doing minute-to-minute once lines are running?
**Priority:** High  
**Blocks:** PR-18 (`M2.7`), PR-34–PR-35 (`M3.1`–`M3.3`), PR-26 (`M5.10`)  
**Why it matters:** Right now, once a player connects two towns with an automated train or minecart loop, passive tourists ride automatically and towns run production, research, and sell contracts automatically — leaving the player with little to do except claim emeralds from a Payment Board or manually deliver occasional courier packages. Answering this shapes how rewarding courier work, tourist contracts, and route tuning need to be.  
**Current state in the code/plan:** `P6` and `P7` make towns autonomous and players transport operators/couriers; `TownContractComponent` runs town auctions with automatic snail-mail fallback (`ContractBoard.java`), so players aren't even required to run goods.  
**Options:**
- **A — Network engineer + dispatcher (mostly automated):** Minute-to-minute play is expanding track/vehicle networks, discovering new towns (`M4`), tweaking platforms/AUTO routes, and setting up recurring Tourist Transport Contracts (`M3.3`) so automated services run cleanly.
- **B — Hands-on courier + route builder (hybrid):** Building automated passenger lines *plus* actively running time-sensitive goods courier jobs and one-off high-pay Tourist Transport Contracts between towns.
- **C — Active economic partner:** Players regularly feed bottleneck resources into towns (via Town Centre input slots / future Platform cargo `M7.13`) to speed up town upgrades and unlock bigger passenger demand.

**Recommendation:** **A leaning into B.** Keeping the core loop about building and tuning automated transport networks (not tedious manual chores), while making courier jobs and Tourist Transport Contracts genuinely rewarding hands-on opportunities when players want active work.

---

### G3 — Should tourism and town production/treasury actually feed into each other?
**Priority:** High  
**Blocks:** PR-18 (`M2.7`), PR-22 (`M2.19`), PR-35 (`M3.10`)  
**Why it matters:** Right now BusinessCraft has two almost completely disconnected economies: arriving tourists drop emeralds onto the player's Payment Board (`VisitorProcessingHelper.java`), while towns mint their own internal emeralds from thin air via the `taxes` recipe (`productions.csv`), and arriving tourists do **not** grow town population or boost town happiness at all. When `M5.10` turns production, research, and contracts on at beta, players will expect busy tourist towns to grow faster and become richer trading hubs.  
**Current state in the code/plan:** `Town.addVisitor()` (`Town.java`) only increments a visitor counter; `TownProductionComponent.updateHappiness()` only looks at food stock; tourist fares go 100% to `TownPaymentBoard` (`VisitorProcessingHelper.java`) and 0% to `Town` resource stock.  
**Options:**
- **A — Keep them cleanly linked (light touch for beta):** Arriving tourists still pay 100% fare to the player's Payment Board, *plus* give the destination town a small treasury tax/cut (or happiness bonus) so well-connected towns visibly outgrow isolated ones.
- **B — Keep them separate until v2.0:** Tourism drives player emeralds, notoriety/prestige (`M3.6`), and tourist contracts; production/research/contracts run purely on internal food/wood/WU/taxes until `M7.6` (town specialization).
- **C — Full coupling right now:** Replace or reduce free `taxes` income so towns depend on tourist arrivals (or a configurable split of fares) to afford contracts and upgrades.

**Recommendation:** **A.** Giving well-served towns a modest happiness boost and/or bonus treasury income from arrivals makes the player's transport network visibly supercharge the towns they connect, without breaking isolated towns before routes reach them.

---

### G4 — Worldgen towns: initial platform state and survival fallback when crafting is off (`M4`)
**Priority:** Medium  
**Blocks:** PR-40–PR-41 (`M4.3`–`M4.9`)  
**Why it matters:** Once `M4.9` flips `general.craftableTownInterface = false`, players discover towns in villages instead of crafting them — and `TownInterfaceBlock.getDestroyProgress()` also makes placed Town Centres indestructible in survival. Two practical questions affect survival play immediately: do worldgen platforms spawn ready to emit tourists, and can players ever found a town where villages don't generate (superflat, skyblock, ocean)? Worldgen towns are overworld-only, as settled earlier.  
**Current state in the code/plan:** `M4.3` places a town-square structure with a Town Centre and Platform Interface(s); `M4.9` flips `craftableTownInterface = false`; `tasks/v1_worldgen.md` leaves the initial platform configuration unspecified.  
**Options:**
- **A — Ready-to-go towns, pure discovery:** Worldgen spawns towns with 1 pre-wired `AUTO` platform enabled (so building a track straight into a village works immediately); players wanting custom towns flip `craftableTownInterface = true` in config.
- **B — Unconfigured platforms:** Worldgen places the Platform Interface block disabled with no path, so the player visits the town, sets the path where they build their station, and enables it.
- **C — Ready-to-go towns + rare survival way to get a Town Centre:** Same as A, plus a very expensive non-crafting route (e.g. dungeon/village loot or high-tier wandering/tourist trade) for players who want to found a new town in an empty region.

**Recommendation:** **A.** It feels good on first discovery ("I ran a Create train into this village and tourists boarded!"), and the player can still reset or move the platform path if they build their own station.

---

### G5 — How far should future "Mayor / Player-Owned Town" and "Full Player-Only Control" go? (`M7.8`, `M7.15`)
**Priority:** Low  
**Blocks:** `M7.8`, `M7.15` (nothing before v1.0)  
**Why it matters:** You kept the door open for buying towns (`P7`, `M7.8`), full player-only control (`M7.15`), and possibly revisiting player-chosen research (`D1`) or job assignment (`D9`). Knowing your rough appetite here helps avoid painting `Town` and `TownResearchAI` into a corner during `M2.16` and `MA.15`.  
**Current state in the code/plan:** `VERIFIED_MASTER_PLAN.md` (`P7`, `P13`) makes players couriers by default with later town ownership; `UNVERIFIED_MASTER_PLAN.md` `D1` and `D9` are marked "Revisit; not ruled out".  
**Options:**
- **A — Strategic owner (transport/trade tycoon):** Buying a town lets you choose its research priorities, toggle/set contracts and manual trade prices, lock platform edits to your company, and claim its treasury — still no villager micro-management or building construction.
- **B — Full city-builder mode (optional):** Also add player-chosen tech tree (`D1`) and villager job assignment (`D9`) when you own a town or enable full player-only control.
- **C — Decide only after v1.0 feedback:** Keep `TownResearchAI` and permissions cleanly hookable (so picking a research node or locking platforms is easy later), and defer the city-builder question until v2.0 design.

**Recommendation:** **A (with C's clean hooks now).** Staying a transport/economic tycoon even as a town owner keeps BusinessCraft distinct from MineColonies while giving players meaningful control once they buy a town.

---

## 2. Economy and Balance (E)

### E1 — What should players be able to spend emeralds on before v2.0?
**Priority:** High  
**Blocks:** PR-18 (`M2.7`), PR-25 (`MA.15`), PR-35 (`M3.10`)  
**Why it matters:** Tourists and couriers pay players steady streams of emeralds, yet BusinessCraft currently has almost zero player emerald sinks: manual trading is off by default (`M5.10`) and is sell-only anyway, and out of all 618 lines of `TouristTradeCatalog.java`, exactly one deal (`night_name` in the `night_luxury` list) spends an emerald. Without a sink, emeralds pile up in chests with nothing mod-specific to buy.  
**Current state in the code/plan:** `VisitorProcessingHelper.java` mints emeralds on arrival; `ContractBoard.java` pays courier fees in emeralds; `TradeResourcePacket` only buys items *from* players for emeralds; platform upgrades (`M7.7`) and buying towns (`M7.8`) aren't until v2.0.  
**Options:**
- **A — Emeralds are mostly vanilla / modpack currency until v2.0:** Fine for 0.9/v1.0 — players spend emeralds on vanilla villagers, other mods, or hoard them for leaderboards; mod sinks arrive in v2.0 (`M7.7`/`M7.8`).
- **B — Add light mod sinks in v1.0:** Spend emeralds on Tourist Transport Contract bid bonds/fees (`M3.1`), optional tourist souvenir/rare trades in `tourist_trades.csv`, and/or paying a town to unlock extra platform slots (`M7.7` pulled forward).
- **C — Enable player buying of town surplus (`MA.15`):** Let players spend emeralds to buy bulk wood/food/planks/iron from rich towns (even if selling junk to towns stays off or capped).

**Recommendation:** **B** (especially richer emerald-spending deals in the new `tourist_trades.csv` before beta, plus contract bid stakes in v1.0). That gives emeralds immediate in-mod utility with minimal extra code.

---

### E2 — Autonomous contract pricing, emerald-poor towns, and free snail mail (`M2.19`)
**Priority:** High  
**Blocks:** PR-22 (`M2.19`)  
**Why it matters:** Today `GlobalMarket.getPrice()` (`GlobalMarket.java`) defaults every unseen resource to `1.0` emerald (ignoring `ProductionRegistry.getEstimatedValue()`, which nothing calls, and the optional `base_price` column that `ResourceRegistry` can read but the bundled `items.csv` does not have). A 200-unit food surplus lists for ~200 emeralds, towns with low emeralds can't bid, auctions repeatedly expire unbid (dropping price only 5% each time), and when an auction *does* close, fallback **snail mail gives the courier fee back to the buyer** (`ContractBoard.java`), so slow snail mail costs the buyer less than a player courier.  
**Current state in the code/plan:** `M2.19` asks for a full pricing/bidding overhaul in `TownContractComponent` so sell contracts don't stall unbid when buyers lack emeralds.  
**Options:**
- **A — Seed base prices from `items.csv` (or recipe effort), dynamic affordability bidding, and snail mail burns the courier fee:** Fill in the optional `base_price` column in `items.csv` (falling back to recipe effort), let towns scale bid quantity/price to their actual budget, and make snail mail *keep/consume* the courier fee (or charge a surcharge) so towns still pay for delivery while player couriers earn the fee.
- **B — Same pricing/affordability overhaul, but allow partial-lot buying:** Buyers can bid on or claim a fraction of a large surplus lot they can afford instead of all-or-nothing.
- **C — Same as A, plus allow barter / town credit when emerald-poor:** Towns with low emeralds can still clear essential food/wood shortages on credit repaid from future taxes/sales.

**Recommendation:** **A** (with modest starter lot sizes so fresh towns don't list 500-emerald lots). Seeding `GlobalMarket` from `items.csv` `base_price` + recipe effort, scaling seller lot size/reserve to realistic town budgets, and having snail mail burn (not refund) the courier fee fixes the root causes cleanly without complex debt tracking.

---

### E3 — How should the modular `TownResearchAI` priority system be configured? (`M2.16`)
**Priority:** High  
**Blocks:** PR-21 (`M2.16`)  
**Why it matters:** You amended `M2.16` from a hardcoded "food and storage before borders" rule into a general, modular research priority system. Before PR-21 builds it, we need to know who should be able to add or reorder priority rules: only Java code, or pack makers via CSV?  
**Current state in the code/plan:** `TownResearchAI.java` (403 LOC) computes ad-hoc scores for caps, recipes, research speed, and borders; `upgrades.csv` has a `category` column (`housing`, `farming`, `woodcutting`, `general`) that is currently unused by AI scoring.  
**Options:**
- **A — Modular Java rule pipeline + simple `upgrades.csv` priority/tier weight:** Keep composable rule classes in `town/ai/` (e.g. SurvivalNeedRule, StorageCapRule, UnlockChainRule, BorderCrowdingRule) *and* let `upgrades.csv` carry an optional priority/weight column so pack makers can nudge ordering without code.
- **B — Pure Java composable rules (not in CSV):** Clean pluggable rule list in code (easy to extend for v2.0 town specialization `M7.6` and mayor control), keeping `upgrades.csv` simpler.
- **C — Full data-driven AI rules in a new CSV/TOML file:** Pack makers define condition → priority-boost rules in config.

**Recommendation:** **A.** Composable rule objects in Java give clean architecture for `M7.6` specialization, while an optional `ai_priority` weight/tag in `upgrades.csv` aligns with `P8` without inventing a mini-scripting language.

---

### E4 — Starvation floor and recovery once `farming_basic` costs Work Units (`M2.8`, `M2.9`)
**Priority:** High  
**Blocks:** PR-17 (`M2.9`), PR-18 (`M2.7`, `M2.8`)  
**Why it matters:** Under `M2.8`, `farming_basic` will require work units (`wu`) instead of producing food for free, and `work_unit_production` outputs `1*pop`. Right now `TownProductionComponent.java` lets a starving town lose population all the way down to **0** — which stops `wu` production, which stops `farming`, permanently killing the town with no way to recover autonomously!  
**Current state in the code/plan:** `TownProductionComponent.java` decrements `population` by 1 (down to 0) and wipes remaining food when `population_maintenance` fails; `M2.9` exposes the starvation penalty in `businesscraft.toml`.  
**Options:**
- **A — Population floor of 1 (or configurable `minPopulation = 1`) + happiness penalty:** Starving towns shrink and suffer a configurable happiness hit (halting growth), but never drop below 1 citizen so they can always slowly recover if food/WU stabilizes.
- **B — Population floor equal to `minPopForTourists` (default 5) unless a server lowers it:** A town never loses its ability to spawn tourists due to starvation; starvation only stalls growth and drops happiness.
- **C — Allow pop to hit 0 (ghost town) with slow automatic recovery or player rescue:** If a town hits 0, it becomes a dormant ghost town until a player drops food into its Town Centre or a tourist arrives.

**Recommendation:** **A (floor of 1, configurable in TOML, plus a starvation happiness penalty).** It keeps starvation meaningful (a starving town drops below `minPopForTourists = 5`, halting tourists until it recovers!) while preventing unrecoverable pop-0 deadlocks under `M2.8`.

---

### E5 — Should `economy.currencyItem` work everywhere, or should BusinessCraft stay Emerald-only?
**Priority:** Medium  
**Blocks:** PR-10 (`MA.7`), PR-22 (`M2.19`)  
**Why it matters:** `businesscraft.toml` exposes `economy.currencyItem = "minecraft:emerald"`, which modpack authors love for replacing emeralds with Create/Numismatics coins. However, most of the mod ignores it and hardcodes `Items.EMERALD` (`VisitorProcessingHelper`, `ContractBoard`, `TownContractComponent`, `TownEconomyComponent`, `TownResources`, `LeaderboardDataRequestPacket`, `PaymentBoardScreen`, `TouristTradeCatalog`) — which violates `P10` (honest config/UI).  
**Current state in the code/plan:** Only `TradeResourcePacket` and `TradingViewModelBuilder` read `ConfigLoader.currencyItem`; `items.csv` separately maps `money -> minecraft:emerald`.  
**Options:**
- **A — Unify currency everywhere via `items.csv` `money` (and remove duplicate `economy.currencyItem`):** Whatever MC item `items.csv` maps to `money` becomes the currency for tourist fares, Payment Board, contracts, leaderboards, and trading. (Modpacks just edit one line in `items.csv`!)
- **B — Keep `economy.currencyItem` in TOML and wire every subsystem to it** (and warn if it disagrees with `items.csv` `money`).
- **C — Remove `economy.currencyItem` and stay hardcoded to Emeralds:** Simplifies code and docs; pack makers cannot swap currency.

**Recommendation:** **A** (or **B**). Having **one** single source of truth — `items.csv`'s `money` entry (or `economy.currencyItem` automatically driving `money`) — makes modpack coin swaps actually work across the whole mod and eliminates the silent mismatch.

---

### E6 — Unified Prestige ladder: tier names, perks vs cosmetics, and one-time milestones (`M3.6`, `M3.7`, `M5.5`)
**Priority:** Medium  
**Blocks:** PR-37 (`M3.6`, `M3.7`), PR-43 (`M5.5`)  
**Why it matters:** `M3.6` merges `economy.notorietyDistances` (`Wayside`, `Halt`, `Station`, `Destination`, `Landmark`) with the v1.0 dual-metric prestige ladder topped by `City`. Before coding PR-37 and PR-43, we need to know the exact tier feel and whether reaching tiers/milestones unlocks gameplay rewards or is pure prestige. Also, today `DistanceMilestoneHelper` awards distance milestones on *every* qualifying arrival batch (repeatable), whereas `M5.5` adds first-delivery and volume milestones.  
**Current state in the code/plan:** `JourneyProgress.java` hardcodes 5 names (`Wayside`..`Landmark`) with distance-only thresholds `[2000, 10000, 40000, 120000]`; `Town` has no persisted `claimedMilestones` set; `DistanceMilestoneHelper` is stateless/repeatable.  
**Options:**
- **A — 6 tiers (`Wayside → Halt → Station → Destination → Landmark → City`), pure prestige in v1.0, one-time `M5.5` milestones:** Keep the existing 5 names and crown them with `City` (all names + dual `count`/`distance` thresholds configurable in TOML). Pure prestige + announcements + leaderboard badge in v1.0 (gameplay perks like platform caps come in v2.0 `M7.7`). Distance milestones stay per-trip repeatable; `M5.5` first-delivery and volume milestones are **one-time per town** (or per route pair for first-link).
- **B — Replace with settlement tiers (`Hamlet → Village → Town → Borough → Metropolis → City`) + light perks in v1.0:** Each tier also grants a small bonus (e.g. +1 `tourist_cap` or small border bonus).
- **C — Same as A, but `M3.6` only counts paid arrivals (`>= minPayoutDistance`)** so short adjacent-town shuttles cannot cheese "First to City".

**Recommendation:** **A combined with C.** Keeping the evocative railway-flavoured names (`Wayside → Halt → Station → Destination → Landmark → City`), requiring both paid tourist count and paid distance (excluding `< minPayoutDistance` cheese), and making `M5.5` first-delivery/volume milestones one-time per town is clean and exploit-proof.

---

## 3. Tourists and Repeat Visitors, M5.3 (T)

### T1 — How should repeat visitors physically work? (`M5.3` design)
**Priority:** High  
**Blocks:** PR-42 (`M5.3` design doc)  
**Why it matters:** Today `VisitorProcessingHelper.java` deletes every `TouristEntity` the instant it arrives. Turning repeat visitors into a major feature with persistent visit history and XP requires choosing the core lifecycle model before writing `docs/REPEAT_VISITORS_DESIGN.md`.  
**Current state in the code/plan:** `Town.visitors` (`Town.java`) maps `originTownId -> count` (not individual tourists); `TouristEntity` personal name, look, rank, and trade history vanish on arrival.  
**Options:**
- **A — Persistent Traveller Roster (re-spawning named personas):** When a tourist spawns, there is a configurable chance to pull an existing named traveller from a world/town `TouristRegistry` (`SavedData`) instead of inventing a brand-new person. On arrival they despawn as today, but their persistent profile saves their trip, updates their XP/history, and lets them reappear on future trips (even from the town they just visited, simulating a return trip!).
- **B — Physical multi-leg / return-trip entities:** Arriving tourists do *not* despawn; they linger at the destination town for a dwell/visit period, then queue on an outbound platform to ride back home or to a third town.
- **C — Hybrid (Roster + optional visual linger):** Use Option A's `TouristRegistry` as the authoritative history/XP system (immune to chunk-unload/death loss), and let arriving tourists briefly celebrate/walk off (`M3.4`) before returning to the roster.

**Recommendation:** **C (Option A's persistent roster + M3.4 walk-off).** Physical entities waiting around forever cause entity lag, chunk-unload leaks, and platform clogs; a persistent `TouristRegistry` gives players genuine recurring characters ("Hey, Eleanor Hart is riding my express line again — 14 trips, 22 km!") cleanly and scales safely to v3.0 cross-server migration (`M8.4`).

---

### T2 — What should repeat-visitor XP and visit history actually do? (`M5.3` design)
**Priority:** High  
**Blocks:** PR-42 (`M5.3` design doc)  
**Why it matters:** Tourists already have a single-trip distance rank (`Wanderer → Renowned` in `JourneyProgress`, driven by `tourists.levelDistances`) that unlocks higher-tier deals in `TouristTradeCatalog` (`tourist_trades.csv`). We need to decide how lifetime repeat-visitor XP interacts with that rank without creating infinite trade-farming exploits.  
**Current state in the code/plan:** `TouristEntity.updateLevelFromDistance()` computes rank purely from current-trip `totalDistanceTraveled`; `TouristOfferStore` saves 1-use offers on the entity.  
**Options:**
- **A — Lifetime XP replaces single-trip rank + modest loyalty fare bonus:** A returning tourist's rank (`Wanderer → Renowned`) comes from their **cumulative lifetime XP** (distance + trips completed). High-rank repeat visitors pay a small configurable loyalty bonus (e.g. +10–25% fare) and unlock better `tourist_trades.csv` tiers, with each deal allowed once per trip (or per cooldown).
- **B — Separate "Loyalty / XP" stat alongside single-trip rank:** Single-trip distance still determines that journey's rank; lifetime XP is a separate stat shown on `TouristScreen` / Jade (trips taken, towns visited, favourite town) that boosts fares and feeds future VIP status (`M7.2`).
- **C — Lifetime XP drives rank and Town Overview stats only (no fare bonus yet):** Keep emerald payout math strictly distance-based (`P12`) so economy balance stays predictable, while lifetime XP unlocks rarer tourist trades, visible history on `TouristScreen`, and Town Overview repeat-visitor stats.

**Recommendation:** **A (or C if you want strict distance-only fares).** Using cumulative lifetime XP to advance a traveller's rank (`Wanderer → Renowned`) across multiple trips makes `Veteran` (3 km) and `Renowned` (6 km) actually reachable on normal-sized survival networks instead of only on 6,000-block single tracks, while showing their visit log on `TouristScreen`!

---

### T3 — How should the repeat-visitor roster be capped so world saves don't bloat? (`M5.3` design)
**Priority:** Medium  
**Blocks:** PR-42 (`M5.3` design doc)  
**Why it matters:** A long-running server can easily process 10,000+ tourist arrivals. Saving full visit logs for every single generated tourist forever would bloat `SavedData` NBT and slow world saves.  
**Current state in the code/plan:** No traveller registry exists yet; `Town.visitHistory` is capped at `general.maxVisitHistory = 50`.  
**Options:**
- **A — Capped world roster (e.g. 200–500 named personas, configurable), keeping highest-XP/recent travellers:** Once full, low-XP / long-inactive travellers are pruned, and each traveller keeps a compact summary (total trips, total distance, XP, last N visited town IDs + per-town visit count).
- **B — Fixed citizen pool per town (e.g. proportional to town population):** Each town has a small set of named residents who travel out and return home; no unbounded growth.
- **C — Same as A, plus a dedicated "VIP / Notable" tier that never gets pruned** once a traveller crosses an XP threshold.

**Recommendation:** **C (compact world roster capped around 250–500, with top-XP travellers protected from pruning).** It caps save size strictly to a few kilobytes while ensuring famous long-lived travellers stick around on long-term servers.

---

### T4 — Tourist death penalties and per-tourist vs batch-averaged milestones
**Priority:** Low  
**Blocks:** nothing yet (clean follow-up / `M3.10`)  
**Why it matters:** Two subtle bugs sit in the current tourist code: (1) if a tourist dies on a dangerous track (`TouristEntity.die`), AUTO route learning is **not** penalised (unlike expiry), so the platform keeps sending tourists into lava/mobs; and (2) `VisitBuffer` averages travel distance across a 1-second arrival batch, so one 200 m tourist arriving beside a 5,000 m tourist drops the batch average to 2,600 m and strips the 5 km milestone from the long-distance tourist!  
**Current state in the code/plan:** `TouristEntity.die()` decrements `touristCount` and notifies the origin town, without calling `TouristDestinationLearning.report(..., EXPIRY, ...)` or distinguishing player kills; `VisitorProcessingHelper.java` passes `averageDistance` to `DistanceMilestoneHelper.checkMilestones()`.  
**Options:**
- **A — Fix both:** Penalise AUTO learned routes when a concrete-destination tourist dies, and evaluate distance milestones per arriving tourist (still bundled into one Payment Board entry per batch).
- **B — Fix both + add a small penalty/warning if a player kills a tourist** (e.g. chat notice naming the player, future reputation hook for `M7.1`).
- **C — Leave as-is for now** and revisit during `M3.10` balance pass.

**Recommendation:** **A** (or **B** if you want anti-grief visibility in MP). Both fixes are tiny and prevent confusing player bug reports.

---

## 4. Player Contract Tracking, M3.8 (C)

### C1 — Tourist Transport Contracts: auction direction, payout source, and stacking with passive fares (`M3.1`, `M3.10`)
**Priority:** High  
**Blocks:** PR-34 (`M3.1`), PR-35 (`M3.10`), PR-38 (`M3.8` design doc)  
**Why it matters:** You amended `M3.1` so **players bid on Tourist Transport Contracts** (unlike item auctions where towns bid). Before PR-34 builds `TouristTransportContract`, three core mechanics must be nailed down: what direction players bid, where the reward emeralds come from, and whether contracted tourists *also* pay normal passive distance fares on arrival.  
**Current state in the code/plan:** `ContractBoard` only supports `SellContract` (town-to-town ascending bids in emeralds); `BidContractPacket` rejects player bids today (`ContractBoard.java`).  
**Options:**
- **A — Reverse auction (lowest wage requested wins), paid from town treasury (or minted), replaces passive fare:** A town posts "Transport 10 tourists to Oakvale — max budget 120 emeralds." Players bid *down* (e.g. 95 emeralds); lowest bidder wins, picks their departure platform (`M3.2`), and receives the contract payout on completion instead of double-dipping passive fares.
- **B — Forward auction (highest bid wins the contract licence), player earns boosted fares on arrival:** Players bid emeralds up-front to win exclusive rights to a lucrative batch of tourists (acts as an emerald sink!), then earn higher-than-passive fares when they deliver them.
- **C — Reverse auction (like A), with a small player security deposit refunded on delivery:** Prevents players from grief-bidding 1 emerald to lock out rivals and never delivering.

**Recommendation:** **C.** A reverse auction fits real-world transport tenders ("who will run this route for the best rate?"), replacing passive fares avoids double-payment math traps, and a small refundable deposit prevents bid-griefing in multiplayer.

---

### C2 — How recurring Tourist Transport Contracts interact with competitive bidding and failures (`M3.3`, `M3.8`)
**Priority:** High  
**Blocks:** PR-35 (`M3.3`), PR-38 (`M3.8` design doc)  
**Why it matters:** `M3.1` uses player bidding, while `M3.3` lets the player configure a recurring repeat cadence to run regular passenger services. We need to decide how a contract repeats after the first delivery, and what happens when a player misses a deadline or cancels.  
**Current state in the code/plan:** `M3.3` says *"Support recurring Tourist Transport Contracts where the player configures repeat cadence to run regular passenger services"*; no renewal or failure rules are defined yet.  
**Options:**
- **A — Winner keeps the recurring route until they cancel or fail a delivery:** Once won, the contract automatically spawns the next batch on the player's chosen cadence (within min/max config bounds) at the agreed price; failing a cycle cancels the recurrence (forfeiting deposit / logging a failure in `M3.8`) and puts it back on the board.
- **B — Fixed term (e.g. N cycles), then re-auctions:** Winner runs the recurring service for a set term (e.g. 5 or 10 cycles), then the town re-opens bidding so other players on a server can compete.
- **C — Recurring is a standing service offer (no re-bid), capped by a per-player active contract limit:** Players can only hold up to `N` active recurring contracts at once (later scaled by Reputation / Companies in `M7.1`/`M7.5`).

**Recommendation:** **A combined with C's active-contract cap** (e.g. default 3–5 active recurring contracts per player in config). That delivers the "transport company running scheduled lines" fantasy (`P21`) while preventing one player on an SMP from monopolising every town forever.

---

### C3 — What should `M3.8` player leaderboards attribute to a player? (`M3.8` design)
**Priority:** High  
**Blocks:** PR-38 (`M3.8` design doc)  
**Why it matters:** For accepted item courier jobs and Tourist Transport Contracts, the server knows the exact player UUID. For **passive** tourists riding a shared automated train, the server has **no** concept of who built the track or owns the train (`VisitorProcessingHelper` posts rewards with `eligibility = "ALL"`). Deciding what counts prevents awkward attribution hacks.  
**Current state in the code/plan:** `M3.8` covers *"the contract lifecycle (bids, acceptance, pickup, transport, hand-in and payout), plus per-town counts, distance and revenue, shown on the leaderboard screens."* `RewardEntry` only locks `COURIER_PICKUP`/`COURIER_DELIVERY` to a player UUID.  
**Options:**
- **A — Contracted work only (Tourist Transport Contracts + Goods Courier jobs):** Clean, 100% accurate, zero guesswork on shared multiplayer tracks. (Company/train ownership in v2.0 `M7.5` can add attributed passive routes later.)
- **B — Contracted work + passive fares claimed by that player:** Also counts emeralds a player claims from Payment Boards (risk: a friend or thief clicking Claim gets credit for someone else's train!).
- **C — Contracted work + platform-placer attribution for passive tourists:** Record who placed each Platform Interface and credit passive arrivals from that platform to them (still ambiguous when two players build opposite ends of a line).

**Recommendation:** **A.** Keep `M3.8` strictly tied to contracts (plus goods couriers), and for goods couriers credit the player who accepted the contract (requiring the same player — or allowing any helper while crediting the contract holder — on hand-in).

---

### C4 — Depth of contract lifecycle tracking and where player leaderboards live (`M3.8`, `M3.9`)
**Priority:** Medium  
**Blocks:** PR-38 (`M3.8` design doc), PR-37 (`M3.9`)  
**Why it matters:** `ContractBoard` prunes delivered contracts past `contracts.maxStoredHistory` (default 500), so lifetime player stats must live in their own persistent `SavedData`. Designing the right schema now avoids throwing it away when v2.0 Reputation (`M7.1`) arrives, and determines how players view their progress.  
**Current state in the code/plan:** `TownLeaderboardScreen` only shows towns (7 sort modes); `TownDetailScreen` shows single-town stats; `M3.9` adds a player milestone for cumulative contracted tourist deliveries.  
**Options:**
- **A — Full contract-lifecycle ledger + Players tab on `TownLeaderboardScreen` + Top Contributors in `TownDetailScreen`:** Track per-player global and per-town stats (`bidsPlaced`, `contractsWon`, `pickedUp`, `completed`, `failedOrExpired`, `touristsDelivered`, `cargoDelivered`, `totalDistance`, `totalRevenue`, `lastKnownName`), feeding both leaderboards and future `M7.1` reputation. Deliver `M3.9` milestone rewards to the player's next/nearest Payment Board entry (locked to their UUID).
- **B — Keep `M3.8` compact (completions, distance, revenue only):** Simpler UI and save file; add failure/reliability metrics later in `M7.1`.
- **C — Same as A, plus a personal "My Contracts & Stats" view reachable from the Contract Board** so players can track active pickups, deadlines, and progress toward `M3.9` milestones at a glance.

**Recommendation:** **C (which builds on A).** A "My Contracts" filter/panel right on the Contract Board solves the practical "what am I supposed to be hauling right now?" problem, while recording the full lifecycle funnel sets `M7.1` reputation up for free.

---

## 5. Transport and Create Integration (R)

### R1 — How should the ~1s tourist walk-on and walk-off animations behave? (`M3.4`)
**Priority:** Medium  
**Blocks:** PR-36 (`M3.4`)  
**Why it matters:** Today tourists have `MOVEMENT_SPEED = 0.000001` (`TouristEntity.java`), teleport instantly into a stopped seat, and vanish directly out of their seat on arrival. A real walk-on/walk-off has two classic Minecraft pitfalls: Create train floors are often 1–2 blocks above platform height behind narrow doors (breaking vanilla pathfinding), and a train/cart can depart during the 1-second walk.  
**Current state in the code/plan:** `M3.4` specifies a configurable walk-on duration (~1 second default) and matching walk-off animation while keeping tourists unable to walk between towns (`P14`).  
**Options:**
- **A — Short scripted glide/walk toward seat (with seat reservation), hard-clamped to platform radius:** Tourist reserves the seat, plays walking leg animation moving smoothly toward the seat for `boardingWalkSeconds` (default 1.0s), then mounts (cancels cleanly if the vehicle leaves); on arrival, dismounts to safe ground beside the platform, pays out immediately (so chunk unload or damage can't steal the fare), walks ~1s toward the platform line, then despawns.
- **B — Real Minecraft ground pathfinding during the 1s window:** Tourist temporarily gets normal walk speed and uses vanilla pathfinding, then snaps into the seat at the end of the timer if close enough. (More natural around walls, but gets stuck on slabs/doors/raised Create carriages.)
- **C — Hybrid (vanilla walk on flat ground, scripted step-up/glide onto the seat for the final hop):** Looks natural on open platforms and still boards elevated Create carriages reliably.

**Recommendation:** **A (or C).** Option A is rock-solid across Create carriages, boats, and minecarts with zero stuck-behind-door bugs, and paying out at the moment of dismount ensures walk-off animations can never cause lost fares.

---

### R2 — Preventing tourists from boarding decorative Create contraptions (`MA.18`, `M7.17`)
**Priority:** Medium  
**Blocks:** PR #79 follow-up, `M1.6`, `M7.17`  
**Why it matters:** `MA.18` widens Create boarding beyond `create:carriage_contraption` so Create-built boats, planes, and air balloons can work via seats (`M7.17`). However, Create also uses seated contraptions for mechanical bearing windmills, elevators, carousels, and decorative moving builds — if one sits inside a platform's search box, tourists will happily board it and get stuck spinning forever!  
**Current state in the code/plan:** `CreateTrainAdapter.java` currently checks only `create:carriage_contraption` (and `TouristEntity.java` + `TouristVehicleSounds.java` still hardcode `create.content.trains`).  
**Options:**
- **A — Allow all Create seated contraptions inside the platform box (simple):** Players control what tourists board by keeping the platform's search radius tight around the station track/dock.
- **B — Allow `carriage_contraption` by default + config list of extra allowed contraption entity IDs:** Safe out of the box, and once `M7.17` tests Create boats/planes/balloons (or addon contraption IDs) we add those IDs to the default allowlist.
- **C — Allow seated contraptions that are actually translating/moving on a route (not rotating in place), plus an opt-out/allowlist config:** Prevents windmill boarding automatically while keeping Create boats/airships working seamlessly.

**Recommendation:** **B** (moving to **C** if `M7.17` in-game testing shows Create addon boats/airships share a generic contraption ID with windmills). Remember also to migrate `TouristEntity.startRiding` and `TouristVehicleSounds` onto the same `VehicleBoardingRegistry` predicate!

---

### R3 — Vanilla boat boarding rules (`MA.18`, `M7.16`)
**Priority:** Medium  
**Blocks:** PR #79 follow-up, `M7.16`  
**Why it matters:** Vanilla boats hold 2 passengers and gently bob on water (which can exceed `minecartStopThreshold = 0.001`). If two tourists jump into a player's boat at a dock, the player can't even sit in the boat to row them! Conversely, on an automated ice-boat or water-stream conveyor, filling both seats doubles capacity.  
**Current state in the code/plan:** PR #79 (`MA.18`) introduces a vanilla `Boat` boarding adapter; `businesscraft.toml` has no boat toggle or seat-reserve setting.  
**Options:**
- **A — Fill 1 seat by default (leaving 1 seat free for a player driver), with a config toggle to fill both seats:** Friendly for survival players rowing tourists by river/ocean, while automated ice-highway builders can enable 2-seat boarding.
- **B — Fill both seats (consistent with automated routes `P1`):** Matches minecarts and Create trains; players use chest-free boats on water streams or lead/push them.
- **C — Fill 1 seat if no player is riding, and never fill the driver seat (seat 0); if a player is already sitting in seat 0, fill seat 1:** Best of both worlds for player-driven boats, though automated empty boats carry 1 tourist unless toggled.

**Recommendation:** **C (with a config option for automated 2-tourist boats).** Never stealing the driver seat from a player who just docked their boat avoids immediate frustration, and boats should use a slightly looser stop threshold than minecarts so water bobbing doesn't block boarding.

---

### R4 — Future transport scope: VIP seats (`M7.2`), Create route checks (`M7.3`), and first non-Create vehicle mod (`Q13`)
**Priority:** Low  
**Blocks:** `M7.2`, `M7.3`, `M7.16` (post-v1.0)  
**Why it matters:** You noted in `Q13` that which non-Create vehicle mod to support first is undecided, and `M7.2`/`M7.3` mention VIP seats and Create train-name/route validation. Getting an early steer avoids designing `VehicleBoardingAdapter` too narrowly.  
**Current state in the code/plan:** `MA.18` builds `VehicleBoardingAdapter` for Minecart, Boat, and Create seats; `D8` drops Create Aeronautics (unreleased).  
**Options:**
- **A — Keep Create as the primary mod integration; make VIP seats a BusinessCraft seat block (or coloured Create seat config); decide non-Create mods by beta community votes.**
- **B — Prioritise Immersive Aircraft (planes/airships) or Small Ships (boats) right after Create** as the first non-Create `VehicleBoardingAdapter` target.
- **C — Expose a tiny public `VehicleBoardingAdapter` Java API** so third-party compat addons (or future BusinessCraft modules) can register any modded vehicle cleanly.

**Recommendation:** **A + C.** Exposing a clean `VehicleBoardingAdapter` registration hook costs almost nothing and lets community feedback after `0.9.0-beta` pick which non-Create vehicle mod (Immersive Aircraft, Small Ships, Valkyrien Skies, Little Logistics) is actually most requested.

---

## 6. UI and UX (U)

### U1 — Pre-beta trading screen overhaul scope (`MA.15`) while `trading.enabled = false` (`M5.10`)
**Priority:** High  
**Blocks:** PR-25 (`MA.15` part 2)  
**Why it matters:** You amended `MA.15` to spend 2–4 days overhauling `BCModalInventoryScreen` *before* `0.9.0-beta`, while keeping `trading.enabled = false` at beta (`M5.10`) and planning a manual trading overhaul in v2.0 (`M7.8`). Right now manual trading is **sell-only** (no buy mode) and `TradeResourcePacket.java` has severe exploits when enabled (accepts unregistered junk like dirt/cobblestone at `1.0` emerald each, ignores `ResourceType.getUnitValue()` so iron nuggets pay 9× ingot price, and ignores town storage caps!).  
**Current state in the code/plan:** `BCModalInventoryScreen.java` (768 LOC) uses hardcoded non-`UiTheme` colours, reads local `ResourceRegistry`, and only supports a 2-slot sell-to-town flow.  
**Options:**
- **A — Polish sell-to-town UI onto `UiTheme` + fix `TradeResourcePacket` exploits now (keep buy-from-town for v2.0 `M7.8`):** Clean, honest, exploit-free trading screen for any server owner who flips `trading.enabled = true`, without duplicating v2.0's full two-way trading work.
- **B — Make `MA.15` a full two-way buy + sell trading screen now (still off by default via `trading.enabled = false`):** Lets server owners who turn trading on buy town surplus as well as sell to towns.
- **C — While `trading.enabled = false`, hide the Trade button on the Resources tab** (or show it clearly greyed out with tooltip `"Trading is disabled in config"` per `P10`).

**Recommendation:** **A + clearly disabled Trade button with tooltip (not hidden, or hidden by config).** Fixing the dirt/nugget/cap bugs in `TradeResourcePacket` (paired with `MA.7`) and bringing the screen cleanly onto `UiTheme` + server `TradingViewModel` gives immediate value without ballooning pre-beta scope into `M7.8`.

---

### U2 — Single target UI pattern and responsive sizing for fixed screens (`MA.15`)
**Priority:** Medium  
**Blocks:** PR-24 (`MA.15` part 1)  
**Why it matters:** The UI codebase currently splits across three patterns: `BCComponent` + 14 managers (`TownInterfaceScreen`), `UIGridBuilder` (boards/leaderboards), and lightweight immediate-mode `GuiGraphics` + layout records (`TouristScreen`, `PlatformInterfaceScreen`). Also, `PaymentBoardScreen` (fixed `340×316`) and `ContractBoardScreen` (fixed `340×240`) clip off the bottom of smaller Minecraft windows (`854×480` at GUI scale 2).  
**Current state in the code/plan:** `MA.15` collapses the 14 `TownInterfaceScreen` micro-managers and freezes/retires `BCComponent` and redundant `ui/grid` duplication onto one standard screen pattern.  
**Options:**
- **A — Standardise on `TouristScreen`/`PlatformInterfaceScreen`'s lightweight immediate-mode layout pattern + make `PaymentBoardScreen` & `ContractBoardScreen` responsive:** Cleanest code, smallest `1.21.1` port surface (`M6.6`), and fits every GUI scale.
- **B — Standardise on immediate-mode for `TownInterfaceScreen` & trading (`MA.15`), but leave `PaymentBoardScreen` / `ContractBoardScreen` layout sizing until post-beta:** Faster pre-beta, keeps small-window clipping on Payment Board for now.
- **C — Standardise on a trimmed `UIGridBuilder` + shared panel helper across all screens.**

**Recommendation:** **A** (at minimum fixing `PaymentBoardScreen`'s `316px` height overflow alongside `MA.15`). `TouristScreen` and `PlatformInterfaceScreen` are already the cleanest, best-behaved screens in the repo and port to `1.21.1` trivially.

---

### U3 — How players toggle and view live tourist flow lines and contract route lines (`M5.12`)
**Priority:** Medium  
**Blocks:** PR-44 (`M5.12`)  
**Why it matters:** You moved live flow/contract lines into v1.0 (`Q9`), and `tasks/ROADMAP_v1.md` notes they still need design thought. Always-on 3D lines clutter survival builds, while hidden hotkeys go undiscovered.  
**Current state in the code/plan:** `WorldVisualizationRenderer` draws timed 3D outlines (600 ticks, max 50 active); `ConductorClipboardItem` currently adds a yellow route line to nearby tourist name tags; `TownMapModal` is being split in PR #78 (`MA.14`).  
**Options:**
- **A — Both `TownMapModal` overlay (2D network lines between towns) AND optional 3D world lines toggled via the Conductor's Clipboard (e.g. right-click / sneak-right-click):** Keeps the world clean until you pull out your clipboard, and gives an instant network-wide overview on the Town Map!
- **B — `TownMapModal` 2D route/flow lines only:** Zero world clutter, works cleanly even when distant towns are far beyond render distance.
- **C — 3D world lines only, toggled from a button in the Town Centre / Platform Interface UI (like existing boundary/platform outlines).**

**Recommendation:** **A.** Showing learned routes and active contracts on `TownMapModal` (where you can see the whole network at once) plus Conductor's Clipboard-toggled 3D lines around your local station gives the best usability without visual spam.

---

### U4 — F4 town debug overlay: re-enable behind admin permission or drop from player docs? (`M5.6`)
**Priority:** Medium  
**Blocks:** PR-43 (`M5.6`), PR-27 (`M1.9`)  
**Why it matters:** `README.md`, `docs/ARCHITECTURE.md`, `businesscraft.toml`, and `M5.6` all treat the F4 town debug overlay as a live admin feature (and `RequestTownDataPacket` enforces `network.adminPermissionLevel`). Yet `DebugConfig.DEBUG_OVERLAY = false` (`DebugConfig.java`) prevents `CommonClientSetup.java` from ever registering the key handler or overlay, so pressing F4 currently does nothing in game!  
**Current state in the code/plan:** `TownDebugOverlay` + `TownDebugKeyHandler` use raw `GLFW_KEY_F4` (no Minecraft `KeyMapping`) and are compiled/gated off by `DebugConfig.DEBUG_OVERLAY = false`; `BusinessCraftForge.java` also logs a stale `"Press F3+K"` message.  
**Options:**
- **A — Enable the overlay at runtime, register a proper Minecraft `KeyMapping` (default F4 or unbound), and gate server data by `network.adminPermissionLevel`:** Matches `M5.6` and `businesscraft.toml`, lets server admins inspect live towns cleanly, and shows a clear "Admin permission required" line for non-ops.
- **B — Keep it dev-only (`DebugConfig.DEBUG_OVERLAY = false`), remove its TOML keys and player-doc mentions, and put version info only in `/bc version` (`M5.6`).**

**Recommendation:** **A** (with a real `KeyMapping` so it doesn't collide with other mods' F4 keybinds!). Admins debugging autonomous towns on dedicated servers will really appreciate it.

---

### U5 — When Platform Interfaces gain cargo I/O in v2.0 (`P13`, `M7.13`), what happens to the Town Centre's slots?
**Priority:** Low  
**Blocks:** `M7.13` (post-v1.0)  
**Why it matters:** `P13` establishes that platforms handle tourists now and will handle resource input/output from transport later. Right now, hoppers feed the Town Centre's input slot and pull from its 18-slot Payment Board buffer (`TownInterfaceEntity`). Knowing the end-state keeps `MA.4` and `MA.15` aligned.  
**Current state in the code/plan:** `TownInterfaceEntity` exposes slot 0 (resource/contract input) and 18 buffer slots (withdrawal-only via bottom hopper); `PlatformInterfaceEntity` has no inventory.  
**Options:**
- **A — Platform Interfaces gain cargo I/O for automated transport (trains/carts/hoppers), while Town Centre keeps its manual slot and Payment Board buffer as a town-centre fallback.**
- **B — Move ALL automated hopper I/O (both cargo and payouts) onto Platform Interfaces in v2.0, making the Town Centre purely an info/management hub.**

**Recommendation:** **A.** Keeping the Town Centre's manual input/Payment Board working means small early-game setups stay simple, while Platform Interfaces become the dedicated freight-loading docks for large automated lines.

---

## 7. Config and Modding, CSV-First, Pack Makers (K)

### K1 — Prune Phase 5 internal technical keys from `businesscraft.toml` to match P15?
**Priority:** High  
**Blocks:** PR-13 (`MA.6` config split)  
**Why it matters:** Before `P15` was amended, Phase 5 externalised ~50 low-level internals into `businesscraft.toml`, ballooning it to **144 keys** — including `arrivalStillThreshold`, `positionUpdateTicks`, `stationaryThreshold`, `speedThreshold`, `speedReactionCooldownTicks`, `spawnAttempts`, `visitBufferTimeoutMillis`, `trackingIntervalTicks`, `minMoveDistance`, `boundarySyncIntervalMillis`, `configReloadDebounceMillis`, `maxStorageSlotIndex`, `maxPacketStringLength`, `slotSyncIntervalTicks`, plus 6 dead/unused keys (`estimatedPricePerEffort`, `maxInitialResourceAmount`, `maxInitialResourceTypes`, `maxPlatformNameLength`, `trading.restockRate`, `trading.defaultMaxStock`). PR-13 is about to split `ConfigLoader` by domain — the ideal moment to decide.  
**Current state in the code/plan:** `VERIFIED_MASTER_PLAN.md` (`P15`) says *"Limits that players or server owners would realistically want to change (caps, fares, intervals, costs) live in config. Internal technical values may stay hardcoded so the config does not get bloated."*  
**Options:**
- **A — Prune internal technical constants + dead keys back into Java constants during PR-13 (~60–75 clean server-owner keys left):** Makes `businesscraft.toml` readable and faithful to `P15` before `0.9.0-beta` locks in user configs.
- **B — Delete only the 6 genuinely dead/unused keys; keep all other existing keys** and only apply `P15` to future features.
- **C — Keep a concise main `businesscraft.toml` (~60 keys) and move expert/AUTO/packet tuning to a separate optional `businesscraft-advanced.toml`.**

**Recommendation:** **A.** You're still pre-beta with no config-compat lock-in yet — pruning ~60–70 internal tick/threshold/packet constants now will make `businesscraft.toml` dramatically friendlier for server owners and modpack authors forever.

---

### K2 — Support Minecraft item tags and biome tags (`#...`) in `items.csv` and `biomes.csv`?
**Priority:** High  
**Blocks:** PR-15 (`M2.1`), PR-18 (`M2.7`)  
**Why it matters:** Modpack authors almost always run modded biomes (Terralith, Biomes O' Plenty) and modded items (Create copper/zinc, Farmer's Delight foods, modded logs/planks). Today `biomes.csv` only matches exact biome IDs (so every modded biome falls back to the 2 `*` global kits — and setting weight 0 crashes `BiomeRegistry.get()`!), while `ResourceType.expand()` (`ResourceType.java`) hardcodes English substring matching for only `food`, `wood`, `iron`, `coal` — **not even `planks`**, although `items.csv` has a `planks` row!  
**Current state in the code/plan:** `ResourceType.java` already has an unused `TagKey` import; `items.csv` has 6 rows (`wood`, `iron`, `coal`, `food`, `money`, `planks`) with no tag column; `biomes.csv` has exact IDs or `*`.  
**Options:**
- **A — Add tag support (`#namespace:tag`) to `items.csv` (optional equivalents column) and `biomes.csv` (`biome_ids` column) during PR-15/PR-18:** Lets bundled defaults use `#minecraft:logs`, `#minecraft:planks`, `#minecraft:is_forest`, `#minecraft:is_mountain`, automatically supporting modded trees and Terralith/BOP biomes out of the box!
- **B — Add `#tag` support to `biomes.csv` now (high payoff for worldgen/modded worlds), defer `items.csv` tags until post-beta.**
- **C — Keep exact IDs for beta (just fix `planks` expansion and `totalWeight <= 0` crash) and add tag support in v1.0.**

**Recommendation:** **A.** Adding `#tag` parsing to `items.csv` and `biomes.csv` is small, clean, fixes the missing `planks` expansion and modded-biome blind spot in one stroke, and makes the mod pack-ready from day one of beta.

---

### K3 — Server-to-client config sync for shared client limits
**Priority:** Medium  
**Blocks:** PR-13 (`MA.6`), PR-20 (`MA.13`)  
**Why it matters:** Currently clients read their own local `businesscraft.toml` and CSVs. `MA.13` fixes notoriety tiers and resource icons by moving them into server ViewModels, **but** other client values still read local config — notably `SetTownNamePacket.java` decodes using the local config's `maxTownNameLength` through `ServerPacketGuards` (so a client and server with different values can mis-read the packet), plus `platformRadiusStep`, `contractPageSize`, and subsystem enabled flags.  
**Current state in the code/plan:** No server-to-client config sync packet exists; `ConfigLoader` loads purely from the local `config/businesscraft.toml`.  
**Options:**
- **A — Add one small `ServerConfigSyncPacket` sent on player login (and on `/bc reload`):** Syncs only the ~10 client-relevant server settings (`maxTownNameLength`, `maxPlatformSearchRadius`, `radiusStep`, `contractsPageSize`, subsystem enabled flags) into a client session override, cleared on disconnect.
- **B — Avoid a sync packet; carry every needed limit in each screen's opening/ViewModel packet** and use a fixed generous wire cap on packet decoders (enforcing the configurable limit in the server handler).

**Recommendation:** **B for wire decoders + A for UI limits (or pure B).** At minimum, packet decoders should never use a configurable limit that can disagree between client and server — validate `maxTownNameLength` in the server handler, and either sync the handful of UI limits on join (`A`) or carry them in screen open packets (`B`). `A` is ~50 lines and guarantees zero client/server drift on `/bc reload`.

---

### K4 — Live CSV hot-reload behaviour when active recipes or upgrades are edited/removed (`M2.3`, `M2.4`)
**Priority:** Medium  
**Blocks:** PR-16 (`M2.3`, `M2.4`)  
**Why it matters:** When a server owner edits `productions.csv`, `upgrades.csv`, `items.csv`, `biomes.csv`, or the new `tourist_trades.csv` and runs `/bc reload` (or triggers the file watcher), we need clear, safe rules so a typo never wipes town progress or crashes ticking towns.  
**Current state in the code/plan:** `ConfigurationService` only watches `businesscraft.toml`; `M2.3`/`M2.4` add `/bc validate`, `/bc reload`, CSV watching, and recalculating loaded towns' `activeModifiers`.  
**Options:**
- **A — Strict atomic reload (recommended):** Parse + validate the full CSV set into a staged snapshot; if there are **fatal errors**, keep the previous live snapshot and print errors to admin/log; if valid (warnings allowed), swap snapshots, recalculate all loaded towns' `activeModifiers`, and cleanly cancel any in-flight research whose `node_id` was deleted (keeping saved levels of untouched nodes).
- **B — Forgiving partial reload:** Skip bad rows with warnings and apply the rest immediately (matches current startup parsing).
- **C — Manual `/bc reload` only for CSVs (disable background file-watcher on CSVs):** Prevents half-saved Excel/editor writes from triggering mid-edit reloads; keep file-watch only on `businesscraft.toml` (or drop file-watch altogether in favour of `/bc reload`).

**Recommendation:** **A** (with debounce on the watcher so editor saves don't fire twice). Also worth confirming: do you still want automatic background file-watching on all 5 CSVs (`M2.4`), or is `/bc reload` preferred on dedicated servers?

---

## 8. Multiplayer and Servers (S)

### S1 — Anti-griefing and edit permissions on public SMP servers before v2.0
**Priority:** High  
**Blocks:** PR-27 (`M1.11` beta release), PR-41 (`M4.9`), `M5.11` (`v1.0.0`)  
**Why it matters:** Because towns have no owner until v2.0 (`M7.8`), today on a multiplayer server **any player** within 8 blocks can rename any town, disable or smash any Platform Interface (permanently wiping its AUTO learned routes), or mine any craftable Town Centre with a diamond pickaxe (permanently deleting the town, its upgrades, and its Payment Board buffer!). Even with `craftableTownInterface = false` in `M4.9`, Platform Interfaces stay breakable and editable by anyone.  
**Current state in the code/plan:** `vault/Core/Core Overview.md` explicitly relies on reach + loaded-chunk checks only; `TownInterfaceBlock` is only indestructible when `craftableTownInterface = false`; `PlatformInterfaceBlock` is always breakable and editable.  
**Options:**
- **A — Keep towns open by default (cooperative SMP), rely on external land-claim mods (FTB Chunks / GriefPrevention / WorldGuard) for public servers:** Zero extra permission complexity before v2.0; document clearly in README/wiki.
- **B — Add lightweight server-config guards for beta/v1.0:** Keep open by default, plus optional TOML toggles such as `protectTownCentres` (independent of `craftableTownInterface`), `adminOnlyTownRename`, and `adminOnlyPlatformEdit` (or basic "placer can edit/break" protection on Platform Interfaces).
- **C — Pull basic town/platform claim-protection forward into v1.0** (even without full Mayor/Takeover mechanics).

**Recommendation:** **B.** Decoupling `protectTownCentres` from `craftableTownInterface` (so survival servers can allow crafting towns *without* letting creepers/TNT/griefers wipe a City!) and adding an optional `adminOnlyTownRename` toggle takes very little code and saves public SMP admins huge headaches before v2.0.

---

### S2 — Passive tourist fare claiming on multiplayer servers (`eligibility = "ALL"`)
**Priority:** High  
**Blocks:** PR-27 (`M1.11`), PR-34 (`M3.1`)  
**Why it matters:** Right now every passive tourist fare and milestone lands on the destination Town Centre's Payment Board with `eligibility = "ALL"` — meaning any passer-by (or anyone who places a hopper underneath the Town Centre) can take all the emeralds from another player's railway! In `v1.0`, contracted tourist payouts (`M3.1`) will be locked to the winning player's UUID, leaving passive fares as the open communal pool.  
**Current state in the code/plan:** `VisitorProcessingHelper.java` posts `TOURIST_ARRIVAL` rewards with `"ALL"`; `BufferStoragePacket.java` lets any player within 8 blocks withdraw from the 18-slot buffer (even without `PaymentBoardMenu` open); `TownInterfaceEntity.java` allows `DOWN` hopper extraction by anyone.  
**Options:**
- **A — Intentional communal pool for passive fares; personal lock is for contracts (`M3.1`):** Passive tourism builds shared town wealth/communal rewards (great for co-op SMP and hopper automation); players who want guaranteed personal payouts run Tourist Transport Contracts (`M3.1`) and courier jobs.
- **B — Add a server config option to route passive fares straight into the town treasury (or split e.g. 50/50):** Prevents stealable emerald piles on competitive public servers while funding town upgrades/contracts.
- **C — Close the `BufferStoragePacket` bug** (require open `PaymentBoardMenu` and reject `isAddOperation = true` on server) regardless of A or B.

**Recommendation:** **A + C** (and consider **B**'s configurable split if you choose **G3: A**). Clearly documenting "passive fares are communal; contract payouts are locked to you" sets honest expectations for multiplayer servers.

---

### S3 — Should the Town Map and Leaderboard reveal undiscovered worldgen towns? (`M4`)
**Priority:** Medium  
**Blocks:** PR-40–PR-41 (`M4`), PR-44 (`M5.12`)  
**Why it matters:** Today `RequestTownMapDataPacket` and `LeaderboardDataRequestPacket` send exact `(x, y, z)` coordinates, names, and stats of **every** town in the dimension to any player who opens the map or leaderboard. Once `M4` worldgen spawns towns inside villages across the world, showing every generated town immediately gives away village locations — though hiding them makes planning long-distance rail networks harder.  
**Current state in the code/plan:** `RequestTownMapDataPacket.java` and `LeaderboardDataRequestPacket.java` dump every town in the dimension with no discovery filter.  
**Options:**
- **A — Show all generated towns (current behaviour):** Remember Minecraft only generates chunks when a player explores near them anyway, so only explored-chunk towns exist in `TownSavedData`! Easy network planning.
- **B — Server-wide discovery (town appears once any player enters its boundary or opens its Town Centre):** Prevents a town generated at the edge of render distance from appearing until someone actually visits it.
- **C — Per-player discovery (with config toggle for server-wide):** Each player only sees towns they have personally visited (or connected to).

**Recommendation:** **B (with a config option for A).** Because Minecraft generates chunks several chunks beyond where players walk, marking a worldgen town "discovered" when any player actually steps into it (or opens it) keeps exploration exciting while letting friends collaborate on one shared server map.

---

### S4 — Optional cap on how many towns a server can have
**Priority:** Medium  
**Blocks:** PR-40 (`M4`), PR-27 (`M1.11`)  
**Why it matters:** With `craftableTownInterface = true` in beta, there is no limit on how many towns players can place, so a griefer can spam throwaway towns every 20 blocks to block a neighbour's border growth. (Nether and End towns are not planned, `MA.11`, so the dimension question is settled; the code currently has no placement dimension check, so one could still be added cheaply.)  
**Current state in the code/plan:** `TownManager.registerTown()` enforces spacing only, with no count cap; `TownInterfaceBlock` has no dimension check.  
**Options:**
- **A — Optional `maxTownsPerWorld` config (`0` = unlimited), plus an overworld-only placement check with a clear message:** Matches `MA.11` and gives SMP admins a safety brake.
- **B — Only add the `maxTownsPerWorld` cap; leave dimensions alone.**
- **C — Leave unrestricted until someone reports an issue.**

**Recommendation:** **A.** Both are tiny, and together they remove a class of bug reports and a griefing route.

---

## 9. Performance (P)

### P1 — Target server scale and lowering default `platforms.maxSearchRadius`
**Priority:** High  
**Blocks:** `M1.8` (MP scale profiling), PR-11 (`MA.17`)  
**Why it matters:** `ROADMAP_v0.9.md` leaves performance thresholds "TBD in playtesting". Right now `platforms.maxSearchRadius` defaults to **100 blocks** (so one platform scans a **200×200-block AABB** across ~169 chunks every 20 ticks for villagers, all entities for Create, and minecarts — times up to 10 platforms per town!), and `tourists.maxTouristsPerTown` defaults to **1000**. On a real SMP server, one player cranking search radius to 100 on 10 platforms creates a massive lag trap.  
**Current state in the code/plan:** `TouristVehicleManager.java` runs 3 entity AABB scans per enabled platform every 20 ticks; `VisitorProcessingHelper.java` scans every 40 ticks; `M1.8` profiles 5+ towns and 50+ active tourists.  
**Options:**
- **A — Target 20–50 active towns & 100+ active tourists within ~2 mspt; lower default `platforms.maxSearchRadius` to 24 or 32 blocks (admins can still raise it) and `maxTouristsPerTown` to ~100–200:** Prevents accidental lag traps while keeping huge stations possible.
- **B — Keep `maxSearchRadius = 100` for giant Create mega-stations, and throttle/optimize large-radius scans instead.**
- **C — Target small SMP scale (5–15 towns, 50 tourists) for `0.9.0-beta`, and tighten scaling caps only if `M1.8` profiling shows real lag.**

**Recommendation:** **A.** A 24–32 block search radius around a platform path (which can already be any length inside the town!) covers a 50–65 block wide mega-station comfortably without inviting accidental 169-chunk entity scans, and `maxTouristsPerTown = 100` is a much saner safety cap than 1000.

---

### P2 — Should unloaded or undiscovered worldgen towns keep ticking production and contracts?
**Priority:** Medium  
**Blocks:** PR-11 (`MA.17`), `M4` (worldgen)  
**Why it matters:** Currently `TownManager.tick()` ticks **every** town in `TownSavedData` regardless of chunk load. That feels great with 5–20 player-built towns, but once `M4` worldgen populates every explored village, an SMP server exploring 10,000 blocks could easily generate 100–300 towns — all ticking production, running `TownResearchAI`, and flooding the `ContractBoard` with auctions for villages nobody ever connected!  
**Current state in the code/plan:** `TownManager.java` ticks all towns unconditionally; `MA.17` moves production/research to a coarse 20-tick cadence and indexes in-transit counts.  
**Options:**
- **A — Worldgen towns stay dormant until "activated" (first player opens the Town Centre, builds/enables a platform, or a tourist arrives); once active, tick even when unloaded:** Keeps the world alive for connected towns while 200 untouched villages cost zero TPS and zero Contract Board noise!
- **B — Tick all towns always (rely on `MA.17` coarse cadence + optional max-towns or board cap):** Simple, and untouched villages naturally develop into distinct economies before you ever arrive.
- **C — Tick towns only while their chunk is loaded (or recently loaded), with catch-up math on load.**

**Recommendation:** **A.** Dormant-until-activated worldgen towns completely solve both `M4` server scaling *and* Contract Board spam from random unexplored villages, while keeping every town players actually care about running smoothly even when unloaded.

---

### P3 — Fold the Jade chunk force-load and town-break entity scan fixes into `MA.1`/`MA.2`?
**Priority:** Low  
**Blocks:** PR #75/#77 follow-up (`MA.1`/`MA.2`)  
**Why it matters:** Our code audit found two sneaky server-performance bugs not explicitly listed in `MA`: (1) looking at a Platform Interface with Jade (`PlatformInterfaceJadeProvider.java`) calls `serverLevel.getBlockEntity(pie.getTownCentre())` without `isLoaded` (force-loading the chunk!) and mutates `learnedRoutes` decay state on a read-only tooltip check; and (2) breaking a Town Centre calls `PlatformTouristCleanup.dismissLoaded()` once **per platform** (up to 10 full-dimension `level.getAllEntities()` scans back-to-back).  
**Current state in the code/plan:** `PlatformInterfaceJadeProvider` reads `TownInterfaceEntity`; `TownInterfaceEntity.releasePlatformsForRemovedTown()` loops `dismissLoaded` per platform.  
**Options:**
- **A — Fix both as part of `MA.1`/`MA.2` cleanup** (Jade reads `Town` directly without mutating decay; `PlatformTouristCleanup` dismisses a `Set<UUID>` of platform IDs in one pass).
- **B — Track as a separate small bugfix PR before `M1.8` profiling.**

**Recommendation:** **A.** Both are small, clean fixes that directly reinforce `MA.1`'s no-force-load guarantee.

---

## 10. Porting and Versions, 1.21.1 and Loaders (V)

### V1 — What happens to `1.20.1` after `1.21.1` ships (`M6` → `v1.0` → `v2.0`)?
**Priority:** High  
**Blocks:** PR-30 (`M6.4`), `M5.11`, `M7`  
**Why it matters:** `Q1` puts the `1.21.1` NeoForge/Fabric port right after `0.9.0-beta`, and `M5.11` ships `v1.0.0` on all 4 targets (`1.20.1` Forge/Fabric + `1.21.1` NeoForge/Fabric). Maintaining 4 targets through `v2.0` doubles testing/playtest effort — yet `1.20.1` still has a huge Create modpack audience!  
**Current state in the code/plan:** `docs/MULTIVERSION_REFACTOR_PLAN.md` uses Stonecutter to share ~90–95% of `:common` and 100% of `:core` across `1.20.1` and `1.21.1`; no sunset policy for `1.20.1` is written.  
**Options:**
- **A — Carry all 4 targets (`1.20.1` + `1.21.1`) through `v1.0.0`, then freeze `1.20.1` on bugfixes only and develop `v2.0` on `1.21.1+`:** Captures the `1.20.1` Create crowd with a complete `v1.0.0`, then cuts maintenance burden for `v2.0`.
- **B — Carry all 4 targets into `v2.0` as long as Stonecutter keeps shared code painless:** Maximize audience reach; only drop `1.20.1` when MC API divergence hurts too much or `1.20.1` downloads fade.
- **C — Ship `0.9.0-beta` on `1.20.1`, port to `1.21.1`, and make `v1.0.0` `1.21.1`-only** (revising `M5.11` to avoid maintaining `1.20.1` through `M3`–`M5`).

**Recommendation:** **A** (or **B** if Stonecutter proves genuinely low-friction during `M3`–`M5`). Shipping `v1.0.0` on `1.20.1` is huge because Create `1.20.1` is still one of the most played modpack versions, and re-evaluating before `v2.0` using real Modrinth/CurseForge download splits is smart.

---

### V2 — Formally confirm dropping Quilt (`D2`) and skipping Forge `1.21.1`
**Priority:** Medium  
**Blocks:** PR-30 (`M6.4`, `M6.5`)  
**Why it matters:** `M6` and `D2` in `UNVERIFIED_MASTER_PLAN.md` are still unverified, while `tasks/ROADMAP_v1.md` still lists **Quilt** as a `v1.0` requirement. Confirming the exact 4-target matrix prevents wasted setup during `M6`.  
**Current state in the code/plan:** `docs/MULTIVERSION_REFACTOR_PLAN.md` specifies `1.20.1` Forge + Fabric and `1.21.1` NeoForge + Fabric (zero Quilt, zero Forge `1.21.1`); `D2` proposes dropping Quilt.  
**Options:**
- **A — Confirmed: strictly 4 targets (`1.20.1` Forge/Fabric + `1.21.1` NeoForge/Fabric); drop Quilt (`D2`) and skip Forge `1.21.1`.**
- **B — Also support Forge `1.21.1`** (adds a 5th target with declining community adoption).
- **C — Keep Quilt in plan.**

**Recommendation:** **A.** NeoForge replaced Forge for `1.21.1+` across the Create/modding ecosystem, and Fabric covers the non-NeoForge side without Quilt's maintenance overhead.

---

### V3 — How much of the automated showcase & MP-smoke harness should run on `1.21.1`? (`M6.8`)
**Priority:** Medium  
**Blocks:** PR-32 (`M6.8`)  
**Why it matters:** `tools/mp-smoke-run.gradle` currently reflects into private ForgeGradle and Loom internals, which will likely break on NeoGradle and newer Loom in `1.21.1`. Maintaining full headless visual showcase + 2-client MP smoke across all 4 targets is non-trivial work.  
**Current state in the code/plan:** `M6.8` updates `mp-smoke-run.gradle` and expands manual `.github/workflows/build.yml` to build and test all 4 JARs.  
**Options:**
- **A — Full `:core:test` + versioned unit tests + server-boot smoke on all 4 targets; keep visual showcase & 2-client MP smoke on `1.20.1` Forge/Fabric + `1.21.1` NeoForge/Fabric only when feasible (or `1.21.1` NeoForge + `1.20.1` Forge/Fabric).**
- **B — Full showcase + 2-client MP smoke parity on all 4 targets:** Highest automated confidence, highest tooling cost during `M6`.
- **C — Unit tests + server-boot smoke on all 4 targets; run visual showcase on one primary target (`1.21.1` NeoForge or `1.20.1` Forge) and do manual human checks (`M6.9`, `M5.11`) on the rest.**

**Recommendation:** **A (leaning C initially in `M6`, adding `1.21.1` showcase if NeoGradle makes it clean).** Unit tests + `:core:test` + server-boot smoke on all 4 targets catch 95% of regressions at a fraction of the Gradle-hack maintenance cost.

---

### V4 — `:common` Gradle toolchain and Create `1.21.1` compatibility (`M6.1`, `M6.7`)
**Priority:** Low  
**Blocks:** PR-28 (`M6.1`), PR-32 (`M6.7`)  
**Why it matters:** `docs/MULTIVERSION_REFACTOR_PLAN.md` leaves `common/build.gradle`'s replacement for ForgeGradle undecided, and on `1.21.1` Create's NeoForge release is far ahead of Create Fabric.  
**Current state in the code/plan:** `common/build.gradle` still uses ForgeGradle `[6.0,6.2)`; `CreateTrainAdapter` uses reflection with zero compile-time Create dependency.  
**Options:**
- **A — Let the `M6` implementer pick the cleanest Stonecutter-native `common` plugin (Architectury Loom or ModDevGradle/VanillaGradle); for `M6.7`, verify Create on `1.21.1` NeoForge and keep `1.21.1` Fabric reflection-ready/standalone until Create Fabric `1.21.1` is stable.**
- **B — Require Architectury Loom across all targets** (standard multi-loader convention).
- **C — Hold `1.21.1` beta (`M6.9`) until Create Fabric `1.21.1` is also live and tested.**

**Recommendation:** **A.** Because Create is an optional runtime reflection adapter (`P18`), shipping `1.21.1` Fabric standalone while Create Fabric catches up avoids stalling the whole release on an external mod.

---

## 11. Release, Distribution and Community (D)

### D1 — What `0.9.0-beta` promises to players on save & config compatibility
**Priority:** High  
**Blocks:** PR-27 (`M1.9`, `M1.11`)  
**Why it matters:** Public beta players on Modrinth/CurseForge will put `0.9.0-beta` into real survival worlds and servers. Right now `mods.toml` and `fabric.mod.json` warn *"worlds and config may not carry forward to v1.0"*, `TownSavedData` has a `dataVersion` field, and `M1.9` requires a clear beta save-compatibility caveat. You need a crisp, honest policy before publishing.  
**Current state in the code/plan:** Pre-alpha rule forbids migration shims today; `P17` was dropped so save guarantees can start later; `D11` (no pre-alpha migration shims) is still unverified.  
**Options:**
- **A — Clear beta caveat: no save/config backwards-compatibility guarantee until `v1.0.0`:** Keeps `M3`–`M6` fast and clean (zero migration shims during beta); players are warned clearly on Modrinth, CurseForge, and README. Save guarantees begin at `v1.0.0`.
- **B — Best-effort save compatibility from `0.9.0-beta` onward (`dataVersion`):** Avoid breaking beta worlds between `0.9.0-beta` and `v1.0.0` (adds migration code and testing overhead during `M3`–`M5`).
- **C — No save guarantee during `0.9.0-beta`, but keep `businesscraft.toml` / CSV schemas stable after `0.9.0-beta`:** World saves may reset for `v1.0.0`, while server configs/CSVs stay stable once typed CSVs land.

**Recommendation:** **A (aiming for C on CSV schemas).** `M3` (new contract polymorphism, unified prestige, player tracking), `M4` (worldgen), and `M5.3` (repeat visitors) will change save data substantially — promising save stability only starting at `v1.0.0` is honest and keeps development fast.

---

### D2 — Licence confirmation, Modrinth/CurseForge publishing flow, and mod icon
**Priority:** Medium  
**Blocks:** PR-27 (`M1.11`)  
**Why it matters:** `LICENSE` is MIT (bundled in both JARs), `M1.11` publishes to both Modrinth and CurseForge, `mods.toml` has an overly broad `[1.20.1,1.21)` MC version range, and `assets/businesscraft/icon.png` is still noted as a placeholder (`tasks/ROADMAP_v0.9.md`).  
**Current state in the code/plan:** `.github/workflows/build.yml` runs tests/builds only (manual `workflow_dispatch`, `Q11`), with no artifact upload or release publisher.  
**Options:**
- **A — Stay MIT, upload manually to Modrinth & CurseForge (and GitHub Releases), keep placeholder icon for beta and upgrade icon before `v1.0.0`:** Minimal release friction.
- **B — Stay MIT, add a manual-trigger GitHub Actions job that attaches the built JARs to a GitHub Release (or publishes to Modrinth/CurseForge via tokens), and commission/make a polished logo for `0.9.0-beta`.**
- **C — Switch licence before first public beta** (e.g. LGPL-3.0 or ARR — note MIT is much more modpack-friendly).

**Recommendation:** **A for beta (with a polished icon before `v1.0.0`, and definitely fix `mods.toml`'s `[1.20.1,1.21)` to `[1.20.1,1.20.2)` so Forge 1.20.4 users don't crash!).** Manual upload for a single beta is fast; adding GitHub Release artifact upload becomes worthwhile once you have 4 JARs in `M6.9`.

---

### D3 — Should `vault/` stay an internal dev vault or become the player-facing wiki? (`M1.10`)
**Priority:** Medium  
**Blocks:** PR-27 (`M1.10`)  
**Why it matters:** `M1.10` says *"Publish starter player wiki pages from `vault/` covering town founding, Platform Interfaces, AUTO routes, and Payment Board payouts"*, yet `vault/` currently contains 11 terse system-architecture notes (15–67 lines each, mentioning packet tables, `Result`/`BCError`, and NBT) rather than player guides with crafting recipes and step-by-step walkthroughs.  
**Current state in the code/plan:** `vault/` is linked as Gareth's personal Obsidian design vault (`docs/ARCHITECTURE.md`); `M1.10` and `ROADMAP_v1.md` expect player wiki pages from it.  
**Options:**
- **A — Keep `vault/` as your internal dev/architecture vault, and write dedicated player-facing guides under `docs/wiki/` (mirrored to GitHub Wiki / Modrinth):** Clean separation — players never wade through packet security tables, and devs keep accurate system specs.
- **B — Add a `vault/Player Guide/` subfolder for player-facing wiki pages** (so everything still lives inside your Obsidian vault, and only `Player Guide/` gets published to GitHub Wiki).
- **C — Rewrite `vault/` itself into a player wiki** and keep dev notes in `docs/`.

**Recommendation:** **B (or A).** A `vault/Wiki/` (or `docs/wiki/`) folder keeps player walkthroughs crisp, screenshot-friendly, and separate from internal engineering notes while still readable in Obsidian.

---

### D4 — Community channels, feedback loop, and community translations (`M1.11`, `M5.1`)
**Priority:** Low  
**Blocks:** PR-27 (`M1.9`, `M1.11`), PR-45 (`M5.1`)  
**Why it matters:** `M1.9` writes fresh README and Modrinth/CurseForge store pages, so we need to know which community links to include (GitHub Issues only, or also GitHub Discussions / Discord) and whether you want to invite community translations after `M5.1`.  
**Current state in the code/plan:** `M1.11` specifies GitHub Issues feedback links; `en_us.json` currently has 42 keys (`M5.1` migrates all remaining UI strings).  
**Options:**
- **A — GitHub Issues + GitHub Discussions for beta (no Discord yet); welcome community translation PRs once `M5.1` lands:** Low moderation burden for a solo owner while still giving players a place to share screenshots, railway layouts, and pack configs.
- **B — Launch a Discord server alongside `0.9.0-beta` + GitHub Issues for bugs:** Stronger community engagement for SMP server owners and Create builders, higher time commitment.
- **C — GitHub Issues only for beta; revisit Discord and translations at `v1.0.0`.**

**Recommendation:** **A** (or **C** if you want zero extra community overhead during beta). GitHub Discussions costs zero setup time and keeps feedback searchable alongside issues.

---

## 12. Scope and Priorities (X)

### X1 — Pre-beta scope check: ship all remaining `MA` + `M2` PRs before `0.9.0-beta`, or trim?
**Priority:** High  
**Blocks:** Stage 1 (PR-10 through PR-27, `0.9.0-beta`)  
**Why it matters:** Even after stacked PRs #70–#80 land, **~17 substantial PRs** remain before `0.9.0-beta` — including full domain decoupling (`MA.6`, 5–8 days), typed CSV + `tourist_trades.csv`, economy retune + ViewModels, modular `TownResearchAI` (`M2.16`), contract pricing overhaul (`M2.19`), and the full UI framework collapse + trading-screen overhaul (`MA.15`, 5–8 days). That is a lot of architecture work sitting in front of your very first public release!  
**Current state in the code/plan:** `docs/VERIFIED_MASTER_PLAN.md` currently holds `0.9.0-beta` until all of `M2`, `MA.1`–`MA.11`, and `MA.13`–`MA.20` are complete (pre-beta `MA` alone is estimated at 25–40.5 dev-days, though PRs #70–#80 already knocked out a good chunk of it).  
**Options:**
- **A — Stay the course (as verified):** Finish all remaining `M2` + `MA.6` + `MA.15` PRs before `0.9.0-beta` so the codebase is spotless ahead of `M6` (`1.21.1` port) and the first beta feels rock-solid.
- **B — Ship `0.9.0-beta` once `M2` + gameplay/perf `MA` (`MA.7`/`MA.8`/`MA.10`/`MA.11`/`MA.13`/`MA.17` + `tourist_trades.csv`) are done, and move pure internal refactors (`MA.6` domain decoupling, `MA.15` UI collapse/trading overhaul) right after beta as prep for `M6`:** Gets real player feedback weeks sooner while still shipping the full working beta economy (`Q5`)!
- **C — Keep `MA.6` pre-beta, but defer `MA.15`'s trading-screen overhaul until `v2.0` (`M7.8`)** since trading is off by default anyway (`M5.10`).

**Recommendation:** **A** if you're happy with the current agent-driven PR pace (stacked PRs #70–#80 moved fast!), or **B** if you're eager to get `0.9.0-beta` into real players' hands sooner. Worth making a conscious call right now!

---

### X2 — Verify `M6` (`:core` extraction & `1.21.1`/NeoForge port) items and overlap with `MA.5`/`MA.6`
**Priority:** High  
**Blocks:** PR-28 through PR-32 (`M6`)  
**Why it matters:** `M6.1`–`M6.9` in `docs/UNVERIFIED_MASTER_PLAN.md` have not been formally verified yet. Because you kept `MA.5` (`ResourceLocation`/NBT shims) and `MA.6` (`ResourceId`, `BlockCoord`, domain decoupling, `ConfigLoader` split) before `0.9.0-beta`, `M6.2`/`M6.3`/`M6.6` now shrink mostly to the physical Gradle `:core` move, Stonecutter setup, NeoForge shim, and `1.21.1` packet/component/datagen shims.  
**Current state in the code/plan:** `UNVERIFIED_MASTER_PLAN.md` lists `M6.1`–`M6.9` (still marked unverified, with `M6.9` flagged `[meaning changed — re-check]`).  
**Options:**
- **A — Verify `M6.1`–`M6.9` as written (trimmed for the `MA.5`/`MA.6` overlap), running right after `0.9.0-beta` (`Q1`).**
- **B — Same as A, except skip publishing a separate `1.21.1` `0.9.0-beta` (`M6.9`) and go straight into `M3`–`M5` toward `v1.0.0` on all 4 targets:** Saves a full human playtest + publishing cycle between beta and v1.0.
- **C — Defer `M6` until after `M3`–`M5`** (only if you want to reconsider `Q1`).

**Recommendation:** **A** (or **B** if you want to cut one release-QA cycle — though publishing `0.9.0-beta` on `1.21.1` NeoForge early will bring in a lot of modern-version Create/NeoForge testers!).

---

### X3 — Focus and split `v2.0` (`M7`, currently 17 unverified items)
**Priority:** Medium  
**Blocks:** `M7` planning (nothing before v1.0)  
**Why it matters:** `M7` in `UNVERIFIED_MASTER_PLAN.md` currently bundles 17 major features — Reputation (`M7.1`), VIP contracts (`M7.2`), Create route validation (`M7.3`), smart contract generation (`M7.4`), Player Companies (`M7.5`), Town Specialization (`M7.6`), upgradeable platform caps (`M7.7`), Manual trading + 0–100% Town Takeover/Mayor (`M7.8`), Elevation/Speed bonuses (`M7.9`–`M7.10`), Advancements (`M7.11`), GameTest (`M7.12`), Platform Resource I/O (`M7.13`), In-game manual (`M7.14`), Full player-only control (`M7.15`), and Boats/Planes/Air Balloons (`M7.16`–`M7.17`). Shipping all 17 in one release would take ages; picking the core pillar lets v2.0 stay cohesive.  
**Current state in the code/plan:** `UNVERIFIED_MASTER_PLAN.md` (`M7.1`–`M7.17`, all unverified).  
**Options:**
- **A — Split into `v2.0` (Transport Tycoon: Reputation, VIP contracts, Create route filtering, Player Companies, Platform cargo I/O `M7.13`, In-game manual `M7.14`) and `v2.1` (Town Mastery: Town Specialization, Manual Trading + Mayor Takeover `M7.8`, Full player-only control `M7.15`, Platform cap upgrades, Elevation/Speed bonuses, Advancements).**
- **B — Split into `v2.0` (Town Economy & Ownership: Specialization, Manual Trading + Mayor Takeover, Platform cargo I/O, Full player-only control) and `v2.1` (Companies, Reputation, VIPs, Smart Contracts).**
- **C — Keep all 17 in `M7` as an unranked candidate pool and pick the real `v2.0` scope only after `v1.0.0` community feedback.**

**Recommendation:** **A** (while staying open to **C** after `v1.0.0` feedback). `A` builds directly on `v1.0`'s Tourist Transport Contracts + Player Tracking + Create integration, and delivers Platform cargo I/O (`M7.13`) and the in-game manual (`M7.14`) early.

---

### X4 — Should `v3.0` Multi-Server Federation (`M8`) stay in the master plan?
**Priority:** Low  
**Blocks:** `M8` planning (nothing before v1.0)  
**Why it matters:** `M8` (cross-server Velocity/BungeeCord Teleport Station, global marketplace, cross-server tourist migration, global leaderboards) is a huge separate distributed-systems project with thorny anti-duplication and trust challenges. Keeping it in the master plan either acts as a motivating north star (making sure `M5.3` repeat visitors and `M3.8` player tracking use portable IDs!) or adds speculative weight to the roadmap.  
**Current state in the code/plan:** `UNVERIFIED_MASTER_PLAN.md` (`M8.1`–`M8.5`, unverified); `tasks/ROADMAP_v3.md` already notes *"whether this release happens at all is subject to major revision"* and mentions "workers" which don't exist in code.  
**Options:**
- **A — Keep `M8` in the master plan as a verified long-term north star (MVP only: `M8.1`–`M8.5`, keeping `D10` Phantom Train dropped, removing the "workers" mention).**
- **B — Move `M8` out of the master plan into a separate `docs/IDEAS_BACKLOG.md` ("Vision / Parking Lot")** so the master plan stays focused on actionable `0.9 → v1.0 → v2.0` releases.
- **C — Drop `M8` completely** and focus exclusively on single-server / SMP excellence.

**Recommendation:** **B** (or **A** if it genuinely excites you!). Moving `M8` to a Vision/Parking Lot doc keeps the master plan crisp without losing the idea — and `T1`'s persistent `TouristRegistry` + `C4`'s UUID-based player stats naturally stay federation-compatible either way.

---

### X5 — Confirm remaining unverified Dropped items (`D1`–`D13`) and in-game manual format (`M7.14`)
**Priority:** Low  
**Blocks:** `M7.14` (nothing before v1.0)  
**Why it matters:** `D1`–`D13` in `docs/UNVERIFIED_MASTER_PLAN.md` still await your yes/no sign-off (e.g. `D3` keep CSVs instead of JSON datapacks, `D5` no in-game config editor, `D8` no Create Aeronautics until it ships, `D10` no Phantom Train portal). And since you un-dropped the in-game manual (`M7.14`), knowing what form you picture helps keep docs/wiki aligned with it.  
**Current state in the code/plan:** `UNVERIFIED_MASTER_PLAN.md` (`D1`–`D15`, only `D14`/`D15` formally verified); `tools/SHOWCASE-TESTBED.md` already puts a vanilla written guide book into a showcase chest.  
**Options:**
- **A — Confirm all of `D1`–`D13` as written; for `M7.14`, build a lightweight native in-game Help/Manual screen (or vanilla written book) with zero external mod dependencies.**
- **B — Confirm `D1`–`D13`; for `M7.14`, support optional Patchouli / GuideME book integration** (nice UI, requires players to install another mod).
- **C — Confirm `D1`–`D13` EXCEPT pull one or more back into scope** (name which D-IDs).

**Recommendation:** **A.** A clean built-in Guide Screen (accessible via a `?` button on the Town Centre / Platform Interface, or a craftable/starter Guide Book item) works on all 4 loader targets (`1.20.1` + `1.21.1`) with zero extra dependencies (`P18`).

---

## Suggested Order to Go Through Them

Answer these top **15 questions** first — they unblock the immediate pre-beta PR queue, the beta release gate, the `1.21.1` port, and both v1.0 design docs:

1. **X1** — Pre-beta scope check (keep all remaining `MA` + `M2` PRs before `0.9.0-beta`, or ship leaner?)
2. **G1** — Primary target audience (small SMP/Create vs solo vs large public server)
3. **K1** — Prune ~60–70 Phase 5 internal technical keys from `businesscraft.toml` before PR-13 (`MA.6`)?
4. **K2** — Add `#tag` support to `items.csv` and `biomes.csv` in PR-15/PR-18?
5. **E4** — Starvation population floor & recovery under `M2.8` (WU-cost `farming_basic`)
6. **G3** — How tourism connects to town treasury, happiness, and population
7. **E3** — How modular `TownResearchAI` priority rules should be defined (`M2.16`, PR-21)
8. **E2** — Autonomous contract pricing, poor-town bidding, and snail-mail fee (`M2.19`, PR-22)
9. **U1** — Pre-beta trading screen scope (`MA.15`, PR-25) while `trading.enabled = false`
10. **S1** — Public SMP anti-griefing & town/platform edit protection before v2.0
11. **D1** — What `0.9.0-beta` promises on save/config compatibility (PR-27)
12. **P1** — Target server scale & lowering default `platforms.maxSearchRadius` (100 → 24–32)
13. **V1** — Fate of `1.20.1` after `1.21.1` ships (and **X2**/**V2** quick sign-off on `M6`)
14. **C1** + **C3** — Tourist Transport Contract auction direction, payouts, and `M3.8` player attribution
15. **T1** + **T2** — Repeat visitors (`M5.3`): persistent traveller roster vs return trips, and what XP does

---

## Plan and Docs Issues Spotted

Found while reviewing `0.9.0-alpha26` (`0fb89ce7`). These come from the review pass. Re-checked by hand against the code afterwards: the stale `0.9.0-beta` CHANGELOG section, `DEBUG_OVERLAY = false`, `GlobalMarket` defaulting to 1.0, `ResourceType.expand()` not handling `planks`, and the hardcoded emerald currency. Confirm the others before anyone edits the docs:

| File | What is wrong | What the code actually says |
|---|---|---|
| `docs/VERIFIED_MASTER_PLAN.md` (`M5.4`) & `V1_PR_PLAN.md` | Lists arrival particles and sound cues on tourist payout as unbuilt (`V1_PR_PLAN.md` claims `VisitorProcessingHelper` emits none). | `VisitorProcessingHelper.java` already calls `TouristEffects.playArrival()` (`entity/TouristEffects.java`), which spawns `HAPPY_VILLAGER`, `END_ROD`, `TOTEM_OF_UNDYING`, and `SMOKE` particles + `EXPERIENCE_ORB_PICKUP`, `PLAYER_LEVELUP`, and `VILLAGER_NO` sounds. Only **contract delivery** particles/sounds in `ContractBoard` are still missing. |
| `docs/VERIFIED_MASTER_PLAN.md` (`M5.9`) & `docs/UNVERIFIED_MASTER_PLAN.md` (`M5.9`) | Lists the distant-client reach-rejection multiplayer smoke stage as unbuilt v1.0 work. | Already implemented for platform packets in `tools/multiplayer-smoke.sh` and `MultiplayerSmokeClient.java` (`BC_Beta` walks 120 blocks away, sends 2 platform packets, asserts `BC_REACH_REJECT`). Only adding a town mutation packet check (e.g. `SetTownNamePacket`) remains. |
| `docs/VERIFIED_MASTER_PLAN.md` (`MA.5`, `MA.6`, `MA.19`) | Quotes 42 `new ResourceLocation` (18 files) and 36 `ItemStack` NBT calls (19 files) in `common`; 143 `static volatile` fields in `ConfigLoader`; calls `Result`/`BCError` and `Town` `@Deprecated` methods unused/removable. | Actual counts in `common/src/main/java`: **21** `new ResourceLocation` (13 files, +1 `tryParse`), **9** `ItemStack` NBT tag calls (4 files, +3 `ItemStack.of`), **142** `public static volatile` config fields (+1 private `reloadExecutor`). `Result`/`BCError` have active callers in `ConfigurationService`, `TownBoundaryService`, `TownManager`, `BaseModalManager`, and `Town`'s 5 `@Deprecated` tourist methods are actively called across 5 classes (must be inlined, not deleted). |
| `docs/VERIFIED_MASTER_PLAN.md` (`M5.1`) | Cites ~142 `Component.literal` occurrences (exact match), implying that covers UI localization. | `common/src/main/java` also has **128 `drawString(...)` + 6 `drawCenteredString(...)`** calls in `ui/` and `UIGridBuilder` passing raw English `String`s directly without `Component.literal`. |
| `docs/ARCHITECTURE.md` | Claims *"population growth from visits/tourism"*, settings/path live on Platform Interface block entity, `0.9` ships tourism-only, cites dropped `P5` (10–15 min), claims F4 overlay works, and claims it is the only living doc in `docs/`. | `Town.addVisitor()` (`Town.java`) only increments visitor counts and `TownService.checkPopulationGrowth()` (`TownService.java`) is an empty stub (population only grows via `productions.csv` when `production.enabled = true`). `PlatformInterfaceEntity.java` only holds link IDs/pos/active; platform data lives on `TownInterfaceEntity.platformManager` (moving to `Town` in PR #75). `DebugConfig.DEBUG_OVERLAY = false` compiles F4 out. `Q5`/`M5.10` enable production/research/contracts at beta. |
| `vault/Production/Production Overview.md` | Claims *"Baseline emerald prices come from effort and are overridden by live Global Market trading activity."* | `ProductionRegistry.getEstimatedValue()` (`ProductionRegistry.java`) has **zero callers**; `GlobalMarket.getPrice()` (`GlobalMarket.java`) defaults unseen resources to flat `1.0f`. |
| `vault/Economy/Economy Overview.md` | Claims `items.csv` automatically expands related variants (planks, nuggets, blocks, foods) with relative values for storage and pricing. | `ResourceType.expand()` (`ResourceType.java`) does **not** expand `planks` at all, and `ResourceType.getUnitValue()` is never called in production (`TownInterfaceEntity.java` and `TradeResourcePacket.java` store/price raw items 1:1 — paying full ingot price per iron nugget and accepting unregistered junk like dirt for `1.0` emerald each!). |
| `vault/Config/Config Overview.md` | Claims edits reload live and apply immediately across TOML + CSVs, and lists all TOML keys as active. | `ConfigLoader.registerWithHotReload()` only watches `businesscraft.toml`, not the 4 CSVs, and never recalculates loaded towns' `activeModifiers`. `economy.currencyItem` is ignored in 6 of 8 subsystems (hardcoded `Items.EMERALD`). Six TOML keys (`estimatedPricePerEffort`, `maxInitialResourceAmount`, `maxInitialResourceTypes`, `maxPlatformNameLength`, `trading.restockRate`, `trading.defaultMaxStock`) are dead/ineffective, plus `overviewRefreshTicks` (`M1.1`). |
| `vault/Tourists/Tourists Overview.md` & `docs/JADE_INTEGRATION.md` | Claims AUTO learning never loads a chunk and riding extends tourist lifespan. | `PlatformInterfaceJadeProvider.java` calls `serverLevel.getBlockEntity(pie.getTownCentre())` without `isLoaded` (force-loading the chunk on look!) and mutates `learnedRoutes` decay state. `TouristEntity.startRiding()` (`863-874`) only resets `expiryTicks` back to initial duration **once** (`hasReceivedRideExtension`), and hardcodes `create.content.trains` (also in `TouristVehicleSounds.java`). |
| `vault/Town/Town Overview.md` | Calls border a *"protected radius"*, says manual trade proceeds land on the Payment Board, and says the claim buffer *"never accepts insertion"*. | Border has no block protection. `TradeResourcePacket.java` puts trade proceeds in `TradeMenu` output slot + player inventory, not Payment Board. `BufferStoragePacket.java` still handles `isAddOperation = true` on the server (and doesn't check for an open `PaymentBoardMenu`). |
| `CHANGELOG.md` & `tasks/ROADMAP_v0.9.md` | Contains a dated `## [0.9.0-beta] — 2026-07-16` ("First public beta") section and checks off `0.9.0-beta` version. | `gradle.properties:7` is `0.9.0-alpha26` and `0.9.0-beta` has not shipped (`Q5`, `M1.11`). |
| `README.md` | Says "27+ Configurable Parameters", omits Any/Auto/Specific destination modes, documents `TownService`, claims F4 works, and says production/research/contracts ship locked off. | `businesscraft.toml` has **144** keys; `defaultDestinationMode = "auto"` is live; `DebugConfig.DEBUG_OVERLAY = false` compiles F4 out (and `BusinessCraftForge.java` still logs `"Press F3+K"`). |
| `tasks/ROADMAP_v0.9.md`, `ROADMAP_v1.md`, `ROADMAP_v2.md`, `ROADMAP_v3.md`, `todo.md`, `test_doc_loop.md`, `vault/Town/Decisions/...` | Multiple stale/contradictory statements vs `VERIFIED_MASTER_PLAN.md` and code: tourism-only 0.9, Quilt in v1.0, `M3.5` active, towns picking departure platforms, no in-game manual, int→long save migration (`ROADMAP_v2.md`), nonexistent "workers" (`ROADMAP_v3.md`), and nonexistent `vault/_meta/` paths (`test_doc_loop.md`). | Superseded by `docs/VERIFIED_MASTER_PLAN.md`; `vault/_meta/` does not exist; no worker entities exist in code. |
| `docs/V1_FOLLOWUP_PLAN.md` | Claims Quilt support is tracked in `docs/MULTIVERSION_REFACTOR_PLAN.md`. | `docs/MULTIVERSION_REFACTOR_PLAN.md` never mentions Quilt. |
| `tools/bc-dump-viewer/town-data-snapshot-dump.md` | Claims sell-contract `bidder` is a player UUID and lists removed `PathStart`/`PathEnd` town fields. | `SellContract` bidders are **town UUIDs** (`ContractBoard.java`); `PathStart`/`PathEnd` were removed in Phase 5 (`Town.java`). |
| `docs/UI_STYLE.md` | Forbids `drawCenteredString` shadows and green/red action button fills. | `TownMapModal.java`, `TownLeaderboardScreen.java`, `GridPainter.java`, `InventoryRenderer.java` still call `drawCenteredString`; `BCPopupScreen.java` uses `ON_BG`/`OFF_BG` for OK/Cancel buttons. |
| `forge/src/main/resources/META-INF/mods.toml` | Declares `loaderVersion="[4,)"` and Minecraft `[@mcVersion@,1.21)`. | Asymmetric with `fabric.mod.json` (exact `1.20.1`) — allows loading on `1.20.2–1.20.6` where MC APIs break. |
| Code-level doc/micro-bugs worth noting | `TouristType.java` javadoc says "display-only, no gameplay effect"; `PlatformInterfaceMenu.java` javadoc says screen only edits path; `TouristEntity.java` registers `RandomStrollGoal` despite `0.000001` speed; `TouristSpawningHelper.java` constructs `TouristEntity` before `setPos()`, writing fallback `pos_0_0_0`; `TownInterfaceEntity.java` blocks existing waiting tourists from boarding if spawning is toggled off; `Town.java` writes `"touristCount"` to NBT twice; `BiomeRegistry.java` crashes if all kit weights are `0`. | Verified directly in those files/lines; worth folding into upcoming PRs or a quick hygiene pass. |
