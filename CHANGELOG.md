# Changelog

All notable changes to BusinessCraft are documented in this file.

Format based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

## [0.9.0-beta] — release notes (not yet tagged)

A summary of the entries under Unreleased, for the release page. Minecraft 1.20.1, Forge and Fabric.

**Beta:** saves, config and data files may break between beta versions, and nothing is migrated. Back up your world, and start a new one if you come from an earlier build. Existing config files are never overwritten: delete `productions.csv`, `upgrades.csv` and `items.csv` from `config/businesscraft/` to get the new defaults. Existing values in `config/businesscraft.toml` are kept. Feedback: [GitHub Issues](https://github.com/Quackers29/BusinessCraft/issues).

**Quick start:** tourists do not walk. Carry them by minecart, boat or Create seat between towns. See the guides in `vault/Guides/`.

### Highlights
- Production, research, contracts and manual trading are on by default. If an owner turns `trading.enabled` off, the Trade button is greyed out.
- Towns run themselves at a slow default pace and pick their own research. `production.speedMultiplier` and `research.speedMultiplier` change the pace.
- Production, Upgrades and Resources screens show real recipe states, times, amounts and per-minute rates.
- Reworked autonomous contract pricing and bidding, with `base_price` in `items.csv` and a separate courier job.
- Rebuilt trade screen: buy and sell market items at town prices, within a daily emerald budget per town.
- Town graphs from the Trade window: stats, stock and prices over real minutes to months, compared across towns.
- Destination towns get a small arrival bonus.
- Tourists also board stopped boats and free seats on stopped Create contraptions (Create not yet verified in game).
- Tourists spawn, board and arrive from loaded Platform Interfaces; the Town Centre chunk need not be loaded.

### Config and data
- `businesscraft.toml` is split into clear domains and cut to the settings an owner would change.
- Typed CSV formats with one validation report, tourist deals in `tourist_trades.csv`, hot reload, `/bc validate` and `/bc reload`.
- Town stock is kept by resource id, so equivalent items (for example every log) share one balance.

### Fixes and performance
- Equivalent items no longer get stranded or swapped in auctions.
- Production cycles keep their written rates; idle towns no longer flag the save every tick; fewer and smaller client syncs.
- Many UI, persistence and loader-parity fixes. Full detail is under Unreleased.

## [Unreleased]

### Tourist fares and courier jobs
- **Exact fares are no longer one emerald short.** Some groups lost an emerald to rounding, for example three tourists who travelled 3,100 blocks in total were paid 30 instead of 31.
- **Accepted courier jobs are logged.** The server log now names the contract and the player who took the job, next to the existing line for a refused request.

### Economy documentation, diagrams & modpack guide (economy step 8)
- **New guide: `vault/Guides/Configuring the Economy.md`.** End-to-end server-owner and modpack-author guide with Mermaid diagrams (three-tier supply chain and biome strengths, villager need ladders, per-step multi-batch labour allocator and shadow-wage loop, make-or-buy trade cycle), worked numerical examples (shadow wages and reservation prices, reserve-hours and local pricing, starter/mid/late happiness math), and copy-pasteable CSV/TOML snippets.
- **Refreshed economy vault pages.** Brought `Economy Overview`, `Biomes and Kits`, `Labour`, `Supply Chain`, `Reserves`, `Make or Buy`, `Needs`, `Production Overview`, `Trade Overview`, `Config Overview`, and `Home` in line with Steps 6b, 7, relist-pause backoff, tiered real-time graph history, and Tier 2/3 batch-capacity tuning.

### Economy balance: Tier 2/3 batch capacities, Dry lands crafting edge & faster ticks
- **Higher Tier 2/3 `max_batches` in `productions.csv`.** Raised batch limits on `toolsmith` (5 → 60), `kitchen` (10 → 60), `bakery` (20 → 40), `iron_mining` (10 → 40), `brickworks` (10 → 30), `coal_mining` (20 → 30), `sawmill` (20 → 30), `paper_mill` (10 → 25), and `charcoal_kiln` (10 → 25) so larger towns can actually convert spare work units into high-tier `meals`, `tools`, `bricks`, `planks`, and `iron` instead of stalling at fixed low-population caps.
- **Dry lands crafting specialty in `biomes.csv`.** Adjusted Dry lands (`minecraft:desert`, `#minecraft:is_badlands`) to `input:#crafting:wu:0.4` (matching the 0.4× edge of Plains, Forest, and Mountains) and `input:#mining:wu:2`, so desert towns clearly specialise in crafting rather than competing with mountains on mining.
- **Faster production/contract/wants rate caching.** Reused per-town consumption/fallback rate caches across non-mutating recipe checks, `TownContractComponent.tick()`, and `Town.calculateWants()`.
- In the 300-hour simulation: work units at cap dropped from 27.3% → **6.7%**, money at cap dropped from 20.4% → **2.6%** (0 economy warnings), **12 of 12 towns** specialise in their land's edge (up from 10 of 12), auctions won rose from 2,186 → **2,831** (10 of 11 goods trading, including `meals`), Tier 3 `diet` (`meals`) rose 31.7% → **86.8%**, Tier 3 `civic` (`tools`) rose 32.5% → **85.4%**, and headless tick speed increased ~27% (1,944 → 2,464 ticks/s).
- Delete the old `productions.csv` and `biomes.csv` to get the new defaults.

### Town Centre tabs
- **Scroll position kept.** The Resources list no longer jumps back to the top after you close Storage or rename the town, and the tabs keep their scroll when the window is resized.
- **Tab click sound.** Clicking a Town Centre tab plays the normal button click.
- **Tooltips stay on screen.** On small windows, Production and Resources tooltips no longer run off the bottom of the screen.

### Town graphs: stats, stock and prices over real time
- **Stats, Stock and Prices tabs on the graph screen.** The Trade window's **Market** button opens it on **Prices**. **Stats** has Town Treasury, Population, Tourists, Total Arrivals, Happiness, Border Radius, Work Units and Research Speed; **Stock** has every resource the town holds.
- **Real-time ranges.** `1h`, `6h`, `1d`, `7d`, `30d` and `All`, with labels in real minutes, hours and days (`-15m`, `-3h`, `-2d`) instead of Minecraft days. Values show their unit (`62%`, `14m`, `40 WU`, emeralds).
- **About 90 days of history** at bounded size: every sample for 3 hours, then hourly points for 7 days, then daily points. Only the selected range is sent to the client.
- **New setting `general.historySampleSeconds`** (default 60, 15–3600): real seconds between samples. Applies on `/bc reload` without clearing history.
- **Graph history restarts after updating:** the save format changed and older history is not read.

### Resource display names & Town Treasury history graph
- **Resource `display_name` everywhere in UI.** `ResourceRegistry` now reads the `display_name` column from `items.csv` and uses it across the Resources tab, Trade Desk, and Market Graph (showing `Raw Food`, `Rations`, `Meals`, `Wood`, `Tools`, etc. instead of raw canonical item names like `Apple`, `Bread`, `Cooked beef`, `Oak log`, or `Grindstone`).
- **Town Treasury history in the Market Graph.** Town money (`money` / configured currency) is now sampled hourly alongside market prices, persisted in world save data, and pinned as **Town Treasury** at the top of the Trade window's Market Graph (`1d`/`3d`/`7d`/`All`), including full comparison across all towns via **Other Towns** and zero-balance support.

### Economy polish: relist backoff, lower min sell price, CSV-driven iron & coal equivalents
- **Lower default `contracts.minSellPrice` (0.1 -> 0.05).** Low-base-price goods like `stone` (`base_price = 0.15`, half-reference floor `0.075`) are no longer pinned above their market floor on auctions.
- **Exponential relist-pause backoff.** Consecutive relist pauses without a sale now double `contracts.relistPauseMinutes` (1x -> 2x -> 4x -> 8x -> 16x), resetting on any sale. Stone unsold listings dropped 66% and overall auction fill rate rose from 48% to 62%.
- **Weighted CSV equivalents (`<id|#tag>=<value>`).** Removed the last hard-coded `iron` and `coal` item-name heuristics from `ResourceType.expand()`; bundled `items.csv` now declares `#minecraft:coals;minecraft:charcoal` and `minecraft:iron_block=9;minecraft:iron_nugget=1/9`.

### Food tiers take any food by its score (economy step 7)
- **`@food:<min>..<max>` in `items.csv`.** A row's `equivalents` can now take every food whose score (hunger plus saturation points: nutrition + 2 x nutrition x saturation modifier) falls in a range, worth its score over the row's item. Food with a harmful effect (rotten flesh, spider eye, raw chicken, pufferfish, poisonous potato) never counts. An item listed by id or tag wins over a range.
- **Bundled tiers:** raw food takes scores 2-8 plus wheat (carrots, berries, raw meat), rations 8-15 (bread, baked potato, cooked chicken, cod and rabbit, stews), meals 15 and up plus pumpkin pie (cooked beef, porkchop, mutton and salmon, golden carrot, rabbit stew).
- Before, every food went to raw food by saturation, including cooked meat and bread variants; the hard-coded rule is gone.
- `/bc validate` reports a range that is not `@food:<min>..<max>` with min below max.
- Delete the old `items.csv` to get the new defaults.

### Towns make what their land is good at and buy the rest (economy step 6b)
- **Idle labour has a value.** A town whose work units sit at their cap values its labour at `economy.idleWageShare` (0.5) of what its best recipe earns per work unit, instead of almost nothing. Goods its land makes badly now cost more than buying them.
- **Buying instead of making.** A recipe whose batch costs more than `economy.makeOrBuyMargin` (1.1) times its goods' local price gets no labour while the town holds its buy target, or while another town has the goods on auction; the town bids for them instead. The production screen shows it as "Buying". Turn off with `economy.buyWhenCheaper = false`.
- **Upkeep first only in an emergency.** A need's input is made ahead of everything else only under `economy.upkeepEmergencyHours` (12) of reserve, not under the whole buy target.
- **Wider land differences:** plains farm at x0.4 (wood x2.5, mining x3), forests cut wood at x0.4 (farming and mining x2.5), mountains mine at x0.4 (farming x3), and dry lands now craft at x0.5 (farming and wood x3).
- **Less labour, gentler taxes:** work units are `wu:0.2*pop` (was 0.4); taxes are `money:0.5*pop` (was 1) and only collected while money is under 75% of its cap.
- A won auction waiting for its courier no longer counts as on sale, for the town that might buy it or for the seller deciding whether to keep producing.
- Faster production steps: a town works out its use of every resource once per step instead of on every price check (the 300-hour test runs about twice as fast).
- In the 300-hour production test: 2,049 auctions won (694 before), 10 of 12 towns make more of their land's cheapest recipe than the others, towns buy 11% of what they use on average (1%), work units sit at their cap 24% of the time (42%) and money 17% (59%).
- Delete the old `productions.csv` and `biomes.csv` to get the new defaults.

### Production test: twelve towns over four lands (economy step 6)
- The headless production test and the live production world now place twelve towns on plains, forest, mountains and desert, using every starting kit, so land labour costs show up in the runs.
- The production report gains **Land and trade** (each town's cheapest recipe against the others and whether it makes more of it, trade between lands, goods made, bought and sold by town, price spread per good) and **Needs by tier**. The economy plan's targets (5 goods sold, over 35% of auctions sold, money at its cap under 20% of the run, wasted research under 15%) are now report warnings.

### A three-tier economy with needs (economy step 5b)
- **Eleven goods** in three tiers: raw food (now `minecraft:apple`), wood, stone, coal, iron; rations (`minecraft:bread`), planks, bricks (`minecraft:bricks`), paper; meals (`minecraft:cooked_beef`) and tools (`minecraft:grindstone`, a placeholder until BusinessCraft has its own item). Selling bread at a trade desk now credits Rations, not Food.
- **New recipes:** quarrying, coal and iron mining, charcoal kiln, bakery, kitchen, paper mill, brickworks, toolsmith, each unlocked by research. Mid and late upgrades cost refined goods and emeralds (Pop Cap Upgrade: planks, bricks, emeralds). New upgrades: Library, Better Tools (every recipe needs 10% less labour).
- **Four villager needs** in `needs.csv`: diet (meals, rations or raw food), heating (coal or wood, from 10 villagers), housing upkeep (bricks or planks, from 15) and civic upkeep (tools or paper, from 25). Each tier gives happiness; a missing need costs happiness (`unmet_happiness`, a new column). A town plans on the best tier it can make or holds, and keeps `economy.needFallbackShare` (0.5) of the next one in reserve.
- **Happiness:** Basic Settlement gives 55; population grows above 60 and faster the happier the town (`pop:0.0004*happiness`). Growth no longer needs a food surplus. Tourism research adds tourist capacity and speed instead of unlocking tourism again.
- **Land:** forests cut wood cheaply, mountains mine cheaply (new Mining Outpost kit), plains farm cheaply; desert villagers eat 1.25x.
- **`/bc validate`** warns when an `items.csv` item does not stack, when a kit's town on its cheapest diet would not be happy enough to grow, and when a biome is on two `biomes.csv` rows (their factors multiply).
- In the 300-hour production test: 533 auctions won (16 before), every good trades, work units sit at their cap 42% of the time (92% before), towns reach about 620 villagers.
- Delete the old `items.csv`, `productions.csv`, `upgrades.csv`, `needs.csv`, `biomes.csv` and `kits.csv` to get the new defaults.

### Villager needs in needs.csv (economy step 5a)
- New config file `needs.csv`: what villagers use up. Each need lists tiers best first (`resource:amount=happiness`); a cycle pays the first tier the town holds enough of, and a `starve` need costs villagers when it goes unpaid. Needs run before every recipe, need no research, and take `input:`/`speed:` effects by their id.
- The bundled `diet` need (1 food per villager every 20 minutes, 50 happiness) replaces the `population_maintenance` recipe and the `production.foodHappiness` setting; food happiness now comes from the need's tier. Basic Settlement no longer unlocks food upkeep. Delete old `productions.csv` and `upgrades.csv` to get the new defaults.
- The production screen lists the need as "Food"; its rate no longer says "when running" before Basic Settlement, since villagers always eat.

### Towns buy what their stalled recipes lack (economy step 4)
- A material a stalled recipe lacks, and that the town cannot make faster than it uses, joins its wanted resources, so it bids for it at once (fully urgent, up to its market budget), even above its buy target. Labour shortages and goods its own production out-makes are left out. `production.wantStalledInputs` (true) switches it off.
- Production test: new metric `stalls.material_share` (time recipes spent short of a material).

### Towns price their own costs: make or buy (economy step 3)
- Each town has a **shadow wage**: what one work unit is worth to it, from the value added per work unit of the last recipe its labour went to (smoothed). Idle labour pulls it to the `economy.wage` floor (0.1); `economy.maxWage` (10) caps it; `economy.wageSmoothing` (0.1) sets how fast it moves. It is saved with the town.
- A town's **own cost** of a good is its labour at the shadow wage plus the money and materials its cheapest recipe uses, with materials it can make priced at its own cost through the recipe chain and the rest at the market. Biome and research factors count.
- While comfortable, towns never list below their own cost and never bid above their own cost of making the lot. A bid is never below the seller's asking total (it used to be possible to win under the asking price).
- **Make or buy:** a town below its sell target bids on a lot that costs less than making it, even when it is not short.
- Each unsold auction of a resource since its last sale lowers the next asking price by `contracts.relistPriceDrop` (10%), down to the seller's cost. A sale resets it.
- **Urgency:** a town short of a good it cannot make fast enough bids above its own cost, up to its market budget. Urgency is the hours its own production needs to refill the shortfall (within the labour it has, minus what it uses) over `economy.refillHours` (6); a good wanted for research is fully urgent. `economy.urgencyBuying` (true) switches it off.
- **Pressure:** a town whose store is past `contracts.distressStoragePercent` (80%) of its cap, or that is short of money, lowers its selling floor below its own cost (down to `contracts.minSellPrice` at a full store or with no money); a town short of money also opens its ask lower. `economy.distressSelling` (true) switches it off.
- Production test: new hard checks `prices_within_limits` and `winning_bids_meet_ask`; new metrics `labour.wage_mean`, `labour.wu_at_cap_share_mean`, `contracts.distress_sales` and `contracts.urgent_bids`.

### Labour on every recipe, batches and a labour allocator (economy step 2b)

#### Changed
- Every producing recipe now costs work units: woodcutting takes 1 per batch, and taxes 0.05 per villager (the collectors). Collecting taxes also costs 3 happiness (`production.taxHappinessPenalty`).
- **Recipes run in batches.** `productions.csv` has an optional eighth column, `max_batches` (blank = 1); bundled farming and woodcutting may run 40 batches a cycle, the sawmill 20. Each step a town gives its work units to these recipes in order of value added per work unit at its own prices, runs as many batches as it can pay for, and leaves `production.labourReservePercent` (25%) of the work unit cap for upkeep, taxes and research. Farming for food upkeep goes first while food is under its buy target.
- A batchable recipe whose goods are all above the town's sell target and not on sale stops ("Stocked" on the production screen) instead of filling storage.
- A recipe short of work units keeps its progress instead of starting its cycle again.
- `biomes.csv` now has its first labour values: farming is cheaper on plains (x0.75) and dearer in forests, deserts, badlands and mountains; woodcutting is cheaper in forests (x0.5). See `vault/Economy/Labour.md`.

#### Added
- `production.labourAllocation` (true; false runs one batch of every recipe in file order, as before) and `production.labourReservePercent`.

### Biome effects, starting kits in their own file, recipe multipliers (economy step 2a)

#### Changed
- **`biomes.csv` now describes what the land does to a town** (`biome_ids,display_name,effects`), and the starting kits moved to a new **`kits.csv`** (`kit_id,kit_name,description,biome_ids,weight,starting_nodes,starting_values`). Delete your old `biomes.csv` so both bundled files are written. The bundled `biomes.csv` has no effects yet, so towns behave as before.
- `productions.csv` has an optional seventh column, `group` (upkeep, growth, tourism, labour, farming, woodcutting, crafting, civic in the bundled file).

#### Added
- New effects `input:<recipe|#group|*>:<resource|*>:<factor>` and `output:...` multiply how much a recipe uses or makes. They work in `biomes.csv` and `upgrades.csv`; on a repeatable upgrade the factor compounds per level. Factors from the biome and research multiply together, and the production screen shows the result.
- Biome rows may also carry `stat:` and `speed:` effects.
- `prereq_nodes` in `upgrades.csv` accepts `biome:<biome id or #tag>`, so a node can be researched only in that biome.
- `/bc validate` checks the new effects (the recipe or group exists and uses that resource) and `biome:` requirements. See `vault/Economy/Biomes and Kits.md`.

### Towns measure stock in hours of use; unsold auctions pause relisting (economy step 1)

#### Changed
- A town now judges a resource by its **reserve**: stock divided by what its recipes use per in-game hour. It bids below a buy target (`economy.reserveBuyHours`, 48 hours), lists above a sell target (`economy.reserveSellHours`, 120 hours) only while the stock is not running down, and prices its goods between the two. A resource it does not use falls back to `economy.reserveFloorLow` and `reserveFloorHigh` units. Before, every resource used 60% and 80% of the storage cap, so a bigger store raised the bar and a town with a full store of something nobody needed kept listing it. See `vault/Economy/Reserves.md`.
- Food happiness is full once food reaches the buy target (`production.foodHappiness`, was `baseHappinessAtMinStock`).
- New recipe condition `reserve:<resource>>Nh`. Population growth uses `surplus:food|reserve:food>24h` (was `food>40%`) and the sawmill `reserve:wood>24h` (was `wood>20%`). `min` and `excess` in a condition now mean the buy and sell targets.
- The research AI no longer counts a full treasury as a reason to buy general storage (`storage_cap_all`); only `storage_cap_money` raises the money cap.

#### Added
- After `contracts.relistMaxFailures` (3) auctions of one resource in a row end with no bid, the seller stops listing it for `contracts.relistPauseMinutes` (20). A sale clears the count; both are saved with the town.

#### Removed
- `production.minStockPercent`, `production.excessStockPercent` and `production.baseHappinessAtMinStock`. Delete `productions.csv` to get the new conditions.

### Research AI buys only upgrades that help (#122)

#### Changed
- Towns no longer research upgrades that raise a limit nothing is pressing against: more population cap while the town is far below it, more storage while nothing is near full, more or faster work units while none are waiting, border growth a neighbour blocks, or a recipe that already runs. Before, a town settled for anything affordable after a day of waiting, and in the production test 82–87% of purchases changed nothing while research spent 99% of the wood towns made.
- A town with nothing worth researching now waits and keeps its stock. Upgrades scoring under 5 points are never started, and random tie-breaking is a ±5% spread instead of up to 2 extra points.
- The production report marks research wasted by the same rules the AI scores on (`LimitCheck`).

### Population grows on bought food (#121)

#### Changed
- A town past what its own farms feed keeps growing while its food stock is above 40% of the storage cap. Before, growth needed the farms alone to out-produce what the town eats, so food bought at auction never let a town grow: every town stopped at 80 villagers (160 or 280 with Farming Advanced) however much food it held. It now eats into its stock, bids for food under 60%, stops growing at 40%, and starves back toward its farm size if food runs out. Farming and Farming Advanced (max 5) are unchanged. Existing worlds keep their old `productions.csv` until it is deleted.

#### Added
- `productions.csv` conditions take alternatives joined by `|`: `surplus:food|food>40%` passes when either does. The Production screen names both ("needs a surplus of Food or Food > 40% of cap").

### Production test: nine towns left alone (#120)

#### Changed
- The `--production` showcase world and `./gradlew productionSim` now place nine towns on a 3x3 grid 26 blocks apart, one per bundled biome kit (Farming Village and Lumber Camp twice), and leave them alone: no seeded stock, population, upgrades or stalled recipes. The four seeded towns and `ShowcaseProductionSeed` are gone.
- Both run at one time scale: production and research pace times 20, and the contract timers and the research AI's daily window divided by 20, so towns finish as many production cycles per auction as in a default world. Before, only the pace dials were raised. `productionSim` takes production-hours (`-Dbusinesscraft.productionSim.hours`, default 300), `.timeScale`, `.seed` and `.spacing`.
- The production event log folds `work_units_changed` to one row per town per in-game hour and drops `output_full` stalls that clear within one cycle, which were about half of a long run's rows. `research_started` rows record the AI score, the next two choices and whether a limit the upgrade raises was holding the town back.
- `tools/showcase-play.sh stop` keeps the whole server log when it rolled over at midnight, and copies `client.log` only when that session started a client.

#### Added
- `production-report-*.md`, written when the event log closes (headless and live): hard checks (stock, caps, happiness, finite numbers, contract prices, money reconciliation, and headless escrow) that fail `ProductionSimulationTest`, then population against food, wasted research, recipe stalls, stock-share gates, money flows, contracts, upgrade levels and market prices. A per-town time series and one row per auction are written beside it.
- `TownManager.registerTown(pos, name, kit)` places a town with a chosen biome kit; `BiomeRegistry.findByName` and `homeBiome`.

#### Fixed
- The contract event log wrote the seller's asking price on `courier_dispatched` and `delivered` rows instead of the winning bid. The money itself always moved at the winning bid.

### 0.9.0-alpha32

#### Fixed
- Forge: a development server (`runServer`, the play showcase) reported BusinessCraft's version as `0.0NONE`, because `mods.toml` read it from the jar manifest. Since the network version check (#112), a client on the real jar was refused with "mismatched mod channel list". The version is now written into `mods.toml` at build time, so dev runs and jars both report `mod_version`.

### Cleanup

#### Removed
- The unused `taxes` placeholder: it was always `false`, sent with every Town Centre sync, and never read. Gone from `TownInterfaceViewModel`, its builder and `TownInterfaceMenu`. The `taxes` production recipe is unaffected.

#### Changed
- Fabric: `fabric.mod.json` depends on Fabric API by its current mod id, `fabric-api`, instead of the legacy alias `fabric`.

### F4 town debug overlay removed

#### Removed
- The F4 town debug overlay, which was compiled out (`DebugConfig.DEBUG_OVERLAY = false`), and everything behind it: `TownDebugOverlay`, `TownDebugKeyHandler`, `TownDebugNetwork`, and the `request_town_data` / `town_data_response` packets. `/bc debug dump` covers the same ground for admins. There are now 48 packets.

### One currency: the `money` row of `items.csv`

#### Changed
- The currency is now the item that the `money` row of `items.csv` maps to (emerald by default), everywhere: tourist fares, courier rewards, trading, the Payment Board, contract and market labels, leaderboards and the Market Graph. A modpack swaps currency by editing that one line. Town treasuries and escrow stay in the `money` ledger, so saves are unaffected.
- The Payment Board screen uses the server's currency (sent with the board), so a client whose own `items.csv` differs still groups and labels fares correctly.
- Contract screens name the currency ("12 Emeralds", "0.5 Emeralds/unit") instead of "emeralds" or the `◎` symbol, which some fonts could not draw.

#### Removed
- `economy.currencyItem`. It only changed trading, so with any other value trades and fares used different items. A line left in an existing `businesscraft.toml` is ignored.

### Item tooltips and `/bc cleartowns`

#### Added
- Hover tooltips saying what each item is for: Town Centre, Platform Interface and Conductor's Clipboard (`tooltip.businesscraft.*` lang keys).

#### Changed
- `/cleartowns` is now `/bc cleartowns`, like the other admin commands. Same permission level and behaviour.

### Town Centre break drops

#### Fixed
- Breaking a Town Centre drops every item in its 18-slot Payment Board buffer, not just the input slot. Claimed fares, overflow rewards and contract cargo in the buffer used to be deleted with the town. Unclaimed Payment Board rewards are still lost.

### Network version check

#### Changed
- Client and server must run the same BusinessCraft version. On Forge the network channel version is now the mod version instead of a fixed `"2"`, so Forge refuses a mismatched client at login. Fabric had no check at all: a new login handshake (`businesscraft:version`) disconnects a client on another version, or without BusinessCraft, with a message naming both versions. Before this, a mismatched client could join and then fail on packet decode errors.

#### Fixed
- The Forge startup log no longer says "Press F3+K in-game to toggle town debug overlay". That overlay is compiled out.

### 0.9.0-alpha31

#### Fixed
- Opening the Trade screen no longer shows the town boundary. `PlayerExitUIPacket` is only sent when the Town Centre itself closes, not when a nested screen such as Trade opens.

#### Added
- The Market Graph can toggle other towns' price series onto the chart, alongside the global index and this town's price.


### Market graph view: global and town price history

#### Added
- **Market graph screen** (`MarketGraphScreen`), opened via a new **Market** button in the trade window header (Back `<` and Esc return to the trade screen). Shows a scrollable list of all listed market items with icons and live global prices alongside a dual-series line chart comparing the **global price index** and the **current town's mid price** over selectable **1d / 3d / 7d / All** windows, with nice-number Y ticks, relative X time labels, percentage change over the selected range, and interactive hover guide + tooltip.
- **Per-town hourly price history** (`PriceHistoryBuffer`, `MarketPriceHistory`, `MarketHistorySampler`, `MarketHistoryService`): bounded primitive ring buffers (168 hourly samples = 7 in-game days) recording each town's mid price (`TownMarket.unitPrice`) for listed market items on the same `GlobalMarket.advanceTo` tick hook so town and global timestamps align. Persisted in `MarketSavedData`/`MarketCodec` (`"townHistory"`), pruned on town deletion, and cleared on server stop.
- **Viewer-scoped graph sync** (`MarketGraphRequestPacket`, `MarketGraphCatalogPacket`, `MarketGraphSeriesPacket`, `MarketGraphSessionManager`, `ClientMarketGraphCache`): sends the item catalog on open and fetches each item's delta-varlong series on demand, pushing incremental hourly points only while the screen is open and the viewer remains in reach with trading enabled.

### Trade economy: market-only trading, town prices and daily budgets

#### Added
- Player sales push an item's global price down and purchases push it up, in proportion to quantity (about 6% for 64 units, at most half or double). The effect halves every in-game day. Contracts keep setting the underlying price.
- Town prices: a town pays up to 1.5x the global price for what it holds below its target range (`production.minStockPercent` to `production.excessStockPercent` of storage), and down to 0.5x for what it holds above it.
- A fixed spread: players buy at 125% of the town price and sell at 75% of it.
- A daily emerald budget per player per town, `64 x town emeralds / emerald storage cap` (rounded down, at most 64). Emeralds paid in sales and purchases both count. The trade screen header shows what is left.
- The trade screen shows the global and town price on both sides.
- The market keeps an hourly price history for the last seven in-game days (no screen for it yet).

#### Changed
- Only resources listed in `items.csv` with a market price can be traded. Anything else is refused with "Not traded on the market" and nothing is taken (previously priced at 1 emerald).

#### Removed
- `trading.dailyLimitPerPlayer` and the daily trade count.

### Fixed
- Courier contracts no longer time out and fall back to snail mail mid-delivery while a hopper is still feeding cargo (which left delivery progress stuck at 63/64 with the final log rejected in the input slot). Short-distance courier jobs also now get a minimum delivery window sized for the lot.

### Changed
- `trading.enabled` now defaults to `true` (was `false`). Setting it to `false` in `businesscraft.toml` still greys out the Trade button with the tooltip "Trading is disabled in config" and blocks trading on the server.

### Beta documentation (master plan M1.9, M1.10, M1.11 preparation)

#### Added
- Starter player guides in `vault/Guides/`: town founding, Platform Interfaces, AUTO routes and Payment Board payouts.
- Modrinth and CurseForge listing drafts in `docs/listings/`, and `0.9.0-beta` release notes above.

#### Changed
- `README.md` rewritten.
- The Forge and Fabric mod descriptions now describe the 1.20.1 beta.

### Trade screen: buy and sell with daily limits (master plan MA.15, part 2; U1=B)

Trading stays off by default (`trading.enabled = false`).

#### Added
- Players can buy from a town's stock at the global market price, paying with emeralds (or `economy.currencyItem`) from their inventory.
- `trading.dailyLimitPerPlayer` (default 20, 0 = no limit): sales plus purchases per player per in-game day, enforced and saved by the server.

#### Changed
- The trade screen is rebuilt with a sell side, a buy list, server-sent prices and the trades left today, using the shared UI colours.
- A sale that would pay nothing is refused instead of taking the items. The currency item itself cannot be sold.

### Town screen code collapsed onto one pattern (master plan MA.15, part 1)

No gameplay or visual changes intended.

#### Changed
- The 14 `ui/managers` classes are replaced by a few town screen controllers (`TownTabController`, `TownBottomBar`, `TownScreenActions`, `TownNamePopup`, `VisitHistoryOpener`), with rendering and input routing in `BaseTownScreen`. The client view-model cache moved to `data/cache`.
- The retained widget tree (`ui/components`) is frozen; `docs/UI_STYLE.md` records the screen pattern.

#### Removed
- Grid horizontal scrolling, which no screen enabled, and unused methods in the grid and widget classes.

### Beta subsystem defaults (master plan M5.10)

Existing worlds keep the values already written in their `businesscraft.toml`.

#### Changed
- `production.enabled`, `research.enabled` and `contracts.enabled` now default to `true`. `trading.enabled` stays `false`.
- While trading is off the Trade button is greyed out with the tooltip "Trading is disabled in config" and the server does not open the trade screen.

### Tourism without production: Oasis showcase check (master plan M1.4)

#### Added
- Testbed check `tourism-oasis` (in the default set): with `production.enabled` off, an Oasis Settlement starts with population 5, produces a tourist on the bundled timings and a platform spawns it. A unit test covers the same on the bundled CSVs.
### Viewer-scoped town screens (master plan M2.15, MA.10, MA.13)

#### Changed
- Town view-models (resources, overview, trading, production, upgrades) are sent only to players with a screen of that town open, not to everyone nearby. Opening another town's trade screen no longer picks up a neighbour's prices.

#### Fixed
- Notoriety ranks and resource icons are worked out by the server, so a client whose config or `items.csv` differs from the server's shows the server's values. The trade screen prices each item by its unit value (a block worth nine units is quoted as nine).
- Production and research progress now moves on open screens (refreshed every second).
- Research priority scores keep updating while a research is running.
- Screens read exact numbers from the server instead of re-parsing display text, so large Work Unit stocks are no longer rounded (`1.2K`) in the Resources list, and contract delivery progress turns green when complete.

### Honest Production, Upgrades and Resources screens (master plan M2.11 to M2.14)

#### Fixed
- The Production list shows what each recipe is really doing: active, locked, not needed (food upkeep in a small town), starving, waiting on a named condition, missing a named input, or blocked (full storage, population or tourist cap, full work units, neighbouring town, spawning off). The list column shows that state instead of a frozen 0%.
- Cycle times are the town's real ones in minutes and seconds, upgrades and `production.speedMultiplier` included (they were shown as hours or days of the unmodified recipe).
- Inputs and outputs such as `1*pop` show the amount for the town's current size, and rates are true units per minute, in the Production and Resources tabs (the Resources tab had treated per-minute rates as per-day and shown them per hour).
- A resource counts as short when its stock would last less than 20 minutes at the current net loss.
- Upgrade tooltips show what each level adds (with the node's total from level 2), not the cumulative value. Unlocks, grants and speed bonuses are written out ("Unlocks Woodcutting", "Basic Wheat Farming speed: +50%"), and research times read in minutes and seconds.
- The upgrade screen and research payment share one list of cost lines that are requirements and never spent (population, happiness, tourists and tourism totals).
- With `production.enabled` or `research.enabled` off, the screen says so in one row instead of listing recipes or upgrades stuck at 0%. Tourist generation, which keeps running without production, and upgrades a town already holds stay listed.
- A town with nothing under research reports "Idle - waiting for resources" (research is picked by the town, not the player).
### Arrival reward for destination towns (G3)

#### Added
- A town gets a small bonus of its own when paying tourists arrive. `tourists.arrivalReward` picks `treasury` (default: emeralds into the town's stock, up to its storage cap), `happiness` (a temporary boost that fades) or `none`; `tourists.arrivalRewardSize` (default 10, 0 = off) is the percent of the fare or the happiness points. The fare on the payment board is unchanged.
### Contract pricing and bidding overhaul (master plan MA.11, M2.19)

Existing worlds keep their own `items.csv` (blank prices are derived from recipes); delete it from `config/businesscraft/` to get the bundled prices. Saved market prices are kept.

#### Added
- `base_price` in `items.csv` sets what a resource is worth before trading moves its market price; when blank it is derived from recipe effort. Bundled: wood 0.25, food 0.2, planks 1, coal 1, iron 2, emeralds 1.
- `accept_courier_contract` packet for taking a courier job.

#### Changed
- Towns bid in proportion to what they can afford, and tie up at most half their emeralds in a lot unless the smallest bid needs more, so auctions no longer go unbid because buyers are short of emeralds.
- Automatic sell contracts start at 64 units and double with each sale of that resource.
- Snail mail spends the courier fee instead of refunding it.
- Unsold auctions alone no longer push a market price below half its reference price.
- `bid_contract` no longer doubles as courier acceptance and rejects an amount of 0.

#### Removed
- The old unused production effort estimate.
### Modular research priorities (master plan M2.16)

#### Added
- Town AI research priorities are built from small generic rules (`town/ai/priority/`) that work from whatever the CSV files define.
- Upgrades that make an input an unlocked recipe is waiting for gain priority.
- Upgrades that only expand the town (bundled: border expansion) count half while a short input or nearly full store could be helped by another upgrade.
- A slight priority weight for the resource used most by `productions.csv` and `upgrades.csv`.

#### Changed
- Every `<stat>_cap` upgrade is prioritised by how full that stat is, so work unit cap upgrades now count a full work unit store.
- Border expansion priority no longer rises with crowding; it applies while the `conditions` of the expansion recipe hold.

### Slow real-minute retune of the bundled CSVs (master plan M2.7, M2.8, M2.17)

Existing worlds keep their own CSV files; delete `productions.csv` and `upgrades.csv` from `config/businesscraft/` to get the new defaults.

#### Added
- Tests that every bundled upgrade cost fits in storage, and that an isolated town on each biome kit keeps progressing over 60 in-game days.

#### Changed
- Bundled production and research timings are much slower, in real minutes, so an unattended town develops over many in-game days (20 minutes each). Food is eaten and taxes paid once a day, a villager arrives about every two days, a visitor attempt is every 3 minutes, and research takes 20 to 80 minutes before level scaling. Use `production.speedMultiplier` and `research.speedMultiplier` to speed it up.
- Upgrade costs are retuned so all of them fit in storage (woodcutting, sawmill, research speed and work units could never be paid before).
- The sawmill runs while wood is above 20% of the cap (was above `minStockPercent`).
- The `--production` showcase world and the headless production simulation run both pace dials at 20.
- Farming uses work units instead of making food for free, and `farming_basic` is priced in work units. Every settlement now makes work units from the start; `work_units` (now "Organised Labour") speeds them up and raises the cap. No starting food is added.
- A work unit recipe fills up to `wu_cap` instead of stalling when one cycle would overshoot it.
- `upgrades.csv` costs may name `wu`.
- `pop_cap_upgrade` costs wood only; the 2 tourist arrivals requirement is gone, so a town nobody visits can raise its population cap.

### Economy mechanics fixes (master plan M2.5, M2.6, M2.9, M2.10)

#### Added
- Pace dials `production.speedMultiplier` and `research.speedMultiplier` (default 1.0). The production dial covers every recipe in `productions.csv`, food use and tourist generation included.
- `production.minPopForUpkeep` (default 5): towns with this population or less use no food and cannot starve. 0 lets starvation empty a town.
- `production.starvationPopulationLoss` (default 1): villagers lost per missed food cycle; 0 turns deaths off.

#### Fixed
- Time past a completed production cycle now carries into the next one, so recipes run at their `productions.csv` rate instead of being rounded up to whole seconds. A cycle shorter than a second completes several times per step (bundled `sawmill` and `farming` now run at their written rates). The production event log writes one row per recipe per step with the summed amounts.
- The research speed shown in the Upgrades tab is the speed research actually runs at (town bonuses, `research.minSpeedModifier` floor and global dial).
- Recipes run, and recipes and upgrades are listed, in the row order of `productions.csv` and `upgrades.csv` instead of a random-looking order.

#### Changed
- Each level of a repeatable `storage_cap_*` upgrade adds its capacity on top of the earlier levels (bundled `cap_upgrade`: 4000, 8800, 14560, ...). Other repeatable effects still replace the previous level's value.

### Config validate, reload and CSV hot-reload (master plan M2.3, M2.4)

#### Added
- `/bc validate` prints the config validation report; `/bc reload` reloads `businesscraft.toml` and the CSV files, then prints it. Both need `network.adminPermissionLevel`.
- Editing, replacing or deleting any of the five CSV files now hot-reloads the config, like `businesscraft.toml`.
- Rejected `businesscraft.toml` values and an unreadable file appear in the validation report.

#### Changed
- A reload recalculates the upgrade modifiers of every loaded town, so `upgrades.csv` edits apply without a restart.

#### Fixed
- An unreadable `businesscraft.toml` no longer stops the CSV files from loading.

### Config split by domain and pruned (master plan MA.6, part 2; K1)

#### Changed
- Internal: settings live in nine plain-Java domain holders (`GeneralConfig`, `PlatformConfig`, `TouristConfig`, `EconomyConfig`, `ContractConfig`, `ProductionConfig`, `ResearchConfig`, `NetworkConfig`, `VisualizationConfig`); `ConfigLoader` is only the TOML adapter.
- `businesscraft.toml` now lists 72 settings a server owner or player would change (was 135). Defaults are unchanged. Nothing is migrated.
- A reload publishes all settings together: a key deleted from the file returns to its default, a wrongly typed value falls back with a warning, and an unreadable file keeps the current settings.

#### Removed
- 63 internal or unused keys, now fixed at their former defaults (full list with values in `vault/Config/Config Overview.md`): `general.configReloadDebounceMillis`, `general.maxVisitHistory`, `platforms.radiusStep`, `platforms.radiusStepFast`, `platforms.inactiveNoticeRadius`, `platforms.screenRefreshTicks`, `vehicles.minecartStopThreshold`, `vehicles.positionRetentionSeconds`, `vehicles.maxTrackedVehicles`, `tourists.arrivalDwellTicks`, `tourists.arrivalStillThreshold`, `tourists.autoPruneFloor`, `tourists.autoMaxLearnedTowns`, `tourists.autoMinScoreForLearning`, `tourists.autoExpiryPenalty`, `tourists.autoFadeTripMultiplier`, `tourists.autoRideOnDistanceBonusScale`, `tourists.autoRideOnDistanceReferenceBlocks`, `tourists.autoRideOnSkipPenalty`, `tourists.autoRideOnMaxStayChance`, `tourists.autoPassReachWeight`, `tourists.visitBufferTimeoutMillis`, `tourists.spawnAttempts`, `tourists.movementThreshold`, `tourists.positionUpdateTicks`, `tourists.stationaryThreshold`, `tourists.speedThreshold`, `tourists.speedReactionCooldownTicks`, `economy.marketMinPrice`, `economy.estimatedPricePerEffort`, `contracts.courierPickupMargin`, `contracts.pageSize`, `contracts.historyLimit`, `contracts.maxStoredHistory`, `contracts.visibleBids`, `contracts.checkIntervalTicks`, `contracts.minBidIncrement`, `contracts.minBidIncrementShare`, `contracts.maxQuantity`, `contracts.minUnitPrice`, `contracts.maxUnitPrice`, `player.playerTracking`, `player.boundaryMessageCooldownMillis`, `player.trackingIntervalTicks`, `player.minMoveDistance`, `visualization.maxActive`, `visualization.boundarySyncIntervalMillis`, `visualization.townSearchRadius`, `research.wantsIntervalTicks`, `research.aiCheckIntervalTicks`, `jade.maxLearnedRoutesInTooltip`, `debug.overlayRefreshTicks`, `debug.overlayScrollStep`, `network.maxTownNameLength`, `network.maxPlatformNameLength`, `network.maxPacketStringLength`, `network.maxContractPageSize`, `network.maxContractPageIndex`, `network.maxStorageSlotIndex`, `network.maxItemTransferCount`, `network.slotSyncIntervalTicks`, `network.maxBidAmount`, `network.townInterfaceSyncRadius`.

### Domain model decoupled from Minecraft (master plan MA.6, part 1)

#### Changed
- Internal: new pure-Java `ResourceId` and `BlockCoord` value types. The `town`, `economy`, `contract` and `production` packages no longer use Minecraft's `Item`/`Items`; platforms store `BlockCoord` positions.
- Internal: town, contract, market and platform NBT code moved into `data/codec` (`TownCodec`, `ContractCodec`, `MarketCodec`, `PlatformCodec`). The saved keys are unchanged.

#### Removed
- Loading of the old `unlockedNodes` upgrade list and of learned routes without a `LastTick`.

### Coarse production and research cadence (master plan MA.17)

#### Changed
- Recipes, tourist generation and research advance once every 20 ticks, crediting the whole second at once. Rates are unchanged; a cycle now finishes on a whole second, so a modified cycle time can run up to a second longer, and no recipe completes more than once a second.
- An idle town picks its next research on the same cadence, so `research.aiCheckIntervalTicks` is effectively rounded up to a multiple of 20.
- A `surplus:` recipe condition is worked out once per resource per step and shared by every recipe in that step.
- Goods a town has won at auction count as in transit until they are delivered, including the moment between a courier window expiring and the snail mail fallback.

#### Internal
- `ContractBoard` keeps running in-transit totals per town and resource instead of scanning every contract on each lookup; `PassMemo` is gone.

### Tourist trades in config (master plan M2.21)

#### Changed
- Tourist trade deals are read from the new `config/businesscraft/tourist_trades.csv`. The bundled file has the same deals and titles as before. A `look:` list replaces its type's deals; the Travel Ticket is always the first row.
- The server sends the tourist screen its trade rows, so clients no longer need matching deals.

#### Added
- Validation for `tourist_trades.csv`: unknown items, bad counts or levels, unknown list names, clashing rows and lists over 31 rows are reported, and the affected tourists fall back to their type's deals or the ticket alone.
### Town stock by resource id (master plan MA.7, MA.8)

#### Changed
- Town stock, auction escrow and wants are kept by `items.csv` resource id instead of by item, so equivalent items share one balance. Existing town saves are not converted (pre-alpha): start a new world.
- Items deposited in the Town Centre slot or sold to a town count at their resource unit value (iron block 9, nugget a ninth, foods by saturation), and manual sales are paid on that value. Fractions are kept until they make a whole unit.
- Towns no longer bid on an auction whose lot would not fit their storage cap with held, escrowed and incoming stock.
- A fractional upgrade cost is rounded up instead of truncated to free.

#### Fixed
- Auctioning spruce logs (or any non-canonical equivalent) no longer strands them in escrow or settles against oak logs, and such stock now counts towards recipes, upgrades and trading.
- Iron nuggets are worth exactly a ninth of an ingot (was 0.11).
- The resource list names storage upgrades that raise one resource's cap.

#### Removed
- The `trading.restockRate` and `trading.defaultMaxStock` settings and the unused virtual trading stock they drove.
- Internal: `TownTradingComponent`, replaced by `TownStockService`.

### Typed CSV config (master plan M2.1, M2.2)

**Delete `config/businesscraft/items.csv`, `productions.csv` and `upgrades.csv` from older installs** (and `biomes.csv` to get the forest tag) so the new defaults are written. There is no migration.

#### Changed
- `productions.csv` has a separate `conditions` column (`happiness>60;surplus:food`). The row-wide `min`, `excess` and `N%` input modifiers are removed; write `wood>min`.
- `upgrades.csv` effects use verbs: `stat:`, `unlock:`, `grant:`, `speed:`. Percent effect values are rejected.
- `upgrades.csv` `repeat` is named: `max=5;cost=1.1;benefit=1.2` or `max=infinite;cost=1.2`.
- `items.csv` has a new `equivalents` column (item ids and `#item_tags`). Wood now comes from `#minecraft:logs` instead of matching item names.
- The bundled forest biome kits use `#minecraft:is_forest`, so they also apply to birch forests, groves and tagged modded forests.
- A bad token skips its row with an error instead of being dropped or guessed. A file with an old header loads nothing and says which file to delete.
- All CSV problems are collected in one validation report with errors and warnings.

#### Added
- `#tag` entries in `biomes.csv` `biome_ids`.

#### Fixed
- Planks other than oak now count as planks.
- Town creation no longer crashes when every applicable biome kit has weight 0.


### Town stock by resource id (master plan MA.7, MA.8)

#### Changed
- Town stock, auction escrow and wants are kept by `items.csv` resource id instead of by item, so equivalent items share one balance. Existing town saves are not converted (pre-alpha): start a new world.
- Items deposited in the Town Centre slot or sold to a town count at their resource unit value (iron block 9, nugget a ninth, foods by saturation), and manual sales are paid on that value. Fractions are kept until they make a whole unit.
- Towns no longer bid on an auction whose lot would not fit their storage cap with held, escrowed and incoming stock.
- A fractional upgrade cost is rounded up instead of truncated to free.

#### Fixed
- Auctioning spruce logs (or any non-canonical equivalent) no longer strands them in escrow or settles against oak logs, and such stock now counts towards recipes, upgrades and trading.
- Iron nuggets are worth exactly a ninth of an ingot (was 0.11).
- The resource list names storage upgrades that raise one resource's cap.

#### Removed
- The `trading.restockRate` and `trading.defaultMaxStock` settings and the unused virtual trading stock they drove.
- Internal: `TownTradingComponent`, replaced by `TownStockService`.

### Dead wrapper cleanup (master plan MA.19)

#### Removed
- The `network.maxInitialResourceAmount` and `network.maxInitialResourceTypes` settings. Only unused town-creation validation read them.
- The unused per-player storage on towns; `personalStorage` is no longer written to the town save.
- Internal: `TownService`, `TownValidationService`, `Result`, `BCError` and unused `Town` / Town Centre block entity members. Tourist eligibility, cap and count rules now live on `Town`, with unchanged behaviour.

#### Changed
- A config file that cannot be registered for hot reload now logs a warning with the reason.

### Vehicle boarding adapters (master plan MA.18, M1.6 preparation)

#### Added
- Tourists board stopped vanilla boats and rafts (not chest variants), one per boat so a player can still row. New `vehicles.enableBoats` setting.

#### Changed
- Tourists board free seats on any stopped Create contraption with seats, not only train carriages. Not yet verified in game with Create on either loader.
- `vehicles.enableCreateTrains` is renamed to `vehicles.enableCreateSeats`.
- Tourist origin, destination and platform are read from the tourist itself; the duplicate scoreboard tags are no longer written. Only BusinessCraft tourists count as tourists.

#### Fixed
- With overlapping platforms, a moving vehicle could be treated as stopped and boarded.
- Tourist-only vehicle sounds are now muted on clients, which never received the old tags.

### One UI theme and a split town map (master plan MA.14)

#### Changed
- Town screens read colours straight from `UiTheme`.
- The town map is now `TownMapModal` (the screen and server messages) with `TownMapState` (layout, camera, selection, projection and hit tests), `TownMapRenderer` and `TownMapInputHandler`.
- Town map labels are hidden by the selection box using its actual bounds.

#### Fixed
- Recenter on the town map also clears the selected platform, so the next click on empty map starts a drag.
- Platform paths and the town boundary no longer risk integer overflow when clipped at very high map zoom.

#### Removed
- The `BCTheme` and `TownInterfaceTheme` wrappers.

### Tourists run from loaded platforms (master plan MA.2, MA.3)

#### Changed
- Tourist spawning, boarding and arrivals now run from loaded Platform Interface blocks. The Town Centre chunk no longer needs to be loaded; only platforms whose interface is ticking take part, and no tourist spawns into an unloaded chunk.
- Arrivals still in the short batching window are paid when a town's last loaded Platform Interface unloads or the server stops (previously when the Town Centre unloaded).
- A Platform Interface re-checks its town link only when the town's platforms, the platform cap or the town itself changes, instead of every 40 ticks.

#### Added
- Town Centres and Platform Interfaces that appear without player placement (commands, structures) now found a town or link a platform on their first server tick, under the same distance, boundary, cap and separation rules. An interface that finds no town tries again when a town is founded or its chunk reloads.

#### Removed
- The `platforms.linkRefreshTicks` setting.

### Platforms live on the town (master plan MA.1)

#### Changed
- Platforms (settings, interface positions, paths, destination modes and learned routes) are now stored on the town in the town save. The Town Centre block entity keeps only the client copy.
- Placing, breaking and relinking a Platform Interface, tourist learning results, town removal and the Jade platform tooltip work directly on the town and no longer load the Town Centre chunk.
- The town map shows platforms for towns whose Town Centre chunk is not loaded.
- `/bc debug dump` lists platforms inside each town entry and no longer loads Town Centre chunks.
- Existing worlds: platforms saved on a Town Centre are not carried over (pre-alpha, no migration). A loaded Platform Interface re-registers its platform with default settings; set its path again.

#### Removed
- The pending learned-route queue (`PendingRouteEvents`) and the `tourists.autoMaxPendingRouteEvents` setting.

### Live claim buffer and dev-only production telemetry (MA.20)

#### Changed
- The claim buffer handler used by hoppers, pipes and the Payment Board is now a live view of the town's stored buffer. The 10-tick polling copy is gone.
- The production event log and `/bc debug production` are development tools and are no longer in release JARs. Game code reports through the no-op `ProductionTelemetry` hook; dev runs, tests, `productionSim` and `tools/showcase-play.sh --production` register the real log from the `showcase` sourceSet.
- The log is switched on with the `-Dbusinesscraft.debug.productionEventLog=true` JVM property (directory: `-Dbusinesscraft.debug.productionEventLogDir`).

#### Fixed
- Forge: shift-clicking only part of a claim buffer stack out of the Payment Board now marks the town for saving, so the taken items cannot reappear after a restart.

#### Removed
- `SlotBasedStorage#createItemHandler` and the unused `createStorageWrapper` loader wrappers.
- Config keys `debug.productionEventLog` and `debug.productionEventLogDir`.

### Dead sync pipelines and duplicate updates (master plan MA.9)

#### Changed
- Items draining through the Town Interface input slot no longer force a full client sync per item; the save is marked at once and the sync follows `network.slotSyncIntervalTicks`.
- Payment buffer and trade actions no longer send extra block updates on top of the town data sync.
- The Town Interface update tag no longer carries visit history or communal storage, which the client never read.

#### Removed
- `ContractSyncPacket` (46 packets remain) and the unread `ContractBoardMenu.contracts`. The contract board screen already polls for its list.
- Unused client caches for visit history, communal storage, personal storage and town names in `ClientSyncHelper` and `TownDataCache`.
- The unused `ContainerDataHelper` menu-sync path.

### Version shims ahead of 1.21.1 (MA.5)

#### Changed
- Common code now builds resource ids through `util/BCIds` and reads, writes, compares, saves and loads `ItemStack` NBT through `util/ItemStackTags`, so the 1.21.1 port changes two classes instead of every call site. No behaviour or save-format change. A unit test fails if a direct call reappears in `common/src/main/java`.

### Loader-neutral container and render APIs (M1.3, MA.4)

#### Changed
- The Town Centre is reached by automation through its vanilla `WorldlyContainer` on both loaders. Forge attaches an item-handler capability over it; Fabric registers item storage for it. `ForgeTownInterfaceEntity` and `FabricTownInterfaceEntity` are gone; both loaders register `TownInterfaceEntity` itself (same block entity id).
- Forge: pipes can no longer pull items back out of the Town Centre input slot from the top or sides, matching vanilla hoppers and Fabric. The claim buffer still empties from below only.
- World outlines receive a typed `RenderHelper.WorldRenderContextRecord` (pose stack, camera, partial tick) from each loader once translucent blocks are drawn.

#### Fixed
- Fabric no longer looks up the render event's pose stack and stage by reflection (`WorldRenderContext` has no stage method).

#### Removed
- Forge `LazyOptional`/`Capability` methods on `ItemHandlerHelper`, and the unused stage-string and world-render-callback methods on `RenderHelper`.

### Dead code removal and save-dirtying fix (master plan M1.1, M1.2, MA.16)

#### Changed
- Idle towns no longer flag the town save every tick. Active research, and advancing production recipes, flag it every 100 ticks, plus on every start and completion. The idle research clock is written with the next real change or at shutdown.
- Towns flag their own saved data through a direct callback wired by `TownSavedData`, instead of searching every `TownManager` on each change.

#### Removed
- The unused `TownOverviewSyncPacket` pipeline (the packet, `OverviewSyncSchedule`, `ClientHelper.updateTownOverviewData`, the empty `TownDataCacheManager.updateOverviewData`) and the `general.overviewRefreshTicks` setting. The Overview tab is fed by `TownInterfaceViewModelSyncPacket`.
- The unused Fabric access widener file `businesscraft.accesswidener`.

### Documentation
- Added `docs/STEERING_QUESTIONS.md`: 52 prioritised questions for Gareth on current (to `0.9.0-beta` and `v1.0`) and future (`v2.0`, `v3.0`) development, grouped by theme, with the ones that block upcoming PRs marked. Nothing here changes game behaviour.
- Added `docs/CSV_FORMAT_ASSESSMENT.md` (`M2.20`): compares a typed CSV format with the current cell syntax and weighs where tourist trade deals should live. It is a decision gate; no code or behaviour changes yet.
- Recorded Gareth's verification of master-plan milestones `M1`, `M2` and `MA` in `docs/VERIFIED_MASTER_PLAN.md` (amendments to `M1.4`, `M1.9`, `M2.8`, `M2.16`, `M2.19` and `MA.15`; `M2.18` dropped). Pre-beta `MA` effort is now about 25–40.5 days.
- Recorded Gareth's verification of master-plan milestones `M3`, `M4` and `M5` in `docs/VERIFIED_MASTER_PLAN.md` (amendments to `M3.1`, `M3.2`, `M3.4`, `M3.8` and `M5.3`; `M3.5` dropped; `M3.8` and `M5.3` need a design pass).

### Configurable limits and dead code removal (V1 follow-up Phase 5)

#### Added
- Limits and tunables that were literals in the code are now settings in `businesscraft.toml`. Defaults equal the old values, except the town name limit, which is now `network.maxTownNameLength` (30) everywhere, including the naming popup.

| Old literal | New key | Default |
|---|---|---|
| `MAX_PLATFORMS = 10` | `platforms.maxPerTown` | 10 |
| `MIN_SEPARATION = 5` | `platforms.minSeparation` | 5 |
| `32.0` inactive notice radius | `platforms.inactiveNoticeRadius` | 32.0 |
| `40` tick link refresh | `platforms.linkRefreshTicks` | 40 |
| `MAX_HISTORY_SIZE = 50` | `general.maxVisitHistory` | 50 |
| `MAX_TOWN_NAME_LENGTH = 50`, popup `setMaxLength(100)` | `network.maxTownNameLength (existing)` | 30 |
| `64 * 9 * 6` initial amount | `network.maxInitialResourceAmount` | 3456 |
| `100` initial item types | `network.maxInitialResourceTypes` | 100 |
| `64` Town Centre sync radius | `network.townInterfaceSyncRadius` | 64.0 |
| `MAX_REWARDS = 100` | `payment.maxRewards` | 100 |
| 7 day reward expiry | `payment.rewardExpiryDays` | 7 |
| 30 day expired purge | `payment.expiredPurgeDays` | 30 |
| `CHECK_INTERVAL = 100` | `contracts.checkIntervalTicks` | 100 |
| `MAX_ACTIVE_CONTRACTS = 3` | `contracts.maxActivePerTown` | 3 |
| `MAX_BID_MULTIPLIER = 3.0f` | `contracts.maxBidMultiplier` | 3.0 |
| wanted multiplier `5.0f` | `contracts.wantedBidMultiplier` | 5.0 |
| bid increment `1.0f` | `contracts.minBidIncrement` | 1.0 |
| bid increment `0.10f` | `contracts.minBidIncrementShare` | 0.1 |
| max sell `10000` | `contracts.maxSellQuantity` | 10000 |
| auto sell price floor `0.1f` | `contracts.minSellPrice` | 0.1 |
| `10_000_000L` | `contracts.maxQuantity` | 10000000 |
| `0.01f` | `contracts.minUnitPrice` | 0.01 |
| `1_000_000f` | `contracts.maxUnitPrice` | 1000000.0 |
| courier `distance / 10.0` | `contracts.courierBlocksPerEmerald` | 10.0 |
| `MIN_PRICE = 0.0001f` | `economy.marketMinPrice` | 0.0001 |
| `FAILED_AUCTION_DROP_RATE = 0.05f` | `economy.marketFailedAuctionDropRate` | 0.05 |
| EMA `0.9f / 0.1f` | `economy.marketPriceLearningRate` | 0.1 |
| `20.0f * effort` | `economy.estimatedPricePerEffort` | 20.0 |
| research speed floor `0.1f` | `research.minSpeedModifier` | 0.1 |
| `aiCheckCooldown = 200` | `research.aiCheckIntervalTicks` | 200 |
| base happiness `50.0f` | `production.baseHappinessAtMinStock` | 50.0 |
| `MAX_TRAVELED_DISTANCE_MULTIPLIER = 2.0` | `tourists.maxTravelDistanceMultiplier` | 2.0 |
| `BUFFER_TIMEOUT_MS = 1000` | `tourists.visitBufferTimeoutMillis` | 1000 |
| `3` spawn attempts | `tourists.spawnAttempts` | 3 |
| `MOVEMENT_THRESHOLD = 2.0` | `tourists.movementThreshold` | 2.0 |
| `POSITION_UPDATE_INTERVAL = 40` | `tourists.positionUpdateTicks` | 40 |
| `STATIONARY_THRESHOLD = 0.5` | `tourists.stationaryThreshold` | 0.5 |
| `SPEED_THRESHOLD = 0.5` | `tourists.speedThreshold` | 0.5 |
| `SPEED_REACTION_COOLDOWN = 100` | `tourists.speedReactionCooldownTicks` | 100 |
| `NOTIFICATION_RANGE = 64` | `player.notificationRange` | 64 |
| `MESSAGE_COOLDOWN_MS = 2000` | `player.boundaryMessageCooldownMillis` | 2000 |
| `TRACKING_INTERVAL_TICKS = 10` | `player.trackingIntervalTicks` | 10 |
| `distSqr < 16` | `player.minMoveDistance` | 4.0 |
| `600` tick outline duration | `visualization.durationTicks` | 600 |
| `maxActive(50)` | `visualization.maxActive` | 50 |
| platform render distance `128` | `visualization.platformRenderDistance` | 128 |
| boundary render distance `256` | `visualization.boundaryRenderDistance` | 256 |
| `GLOBAL_SYNC_INTERVAL_MS = 2000` | `visualization.boundarySyncIntervalMillis` | 2000 |
| client Town Centre search `128` | `visualization.townSearchRadius` | 128 |

#### Fixed
- `tourists.autoMaxLearnedTowns` is no longer capped at 5 on the destinations screen.
- The "platform cap" and "too close" messages show the configured numbers.

#### Removed
- Unused settings `vehicles.vehicleSearchRadius`, `tourists.populationPerTourist`, `tourists.maxPopBasedTourists` and `trading.tickInterval`.
- Seven packets nothing sent (`SetPlatformPathPacket`, `CommunalStoragePacket`, `CommunalStorageResponsePacket`, `PersonalStoragePacket`, `PersonalStorageRequestPacket`, `PersonalStorageResponsePacket`, `ToggleTouristSpawningPacket`), the duplicate `BufferStorageResponsePacket` sync, and the market price map in the two contract sync packets, which the client no longer read.
- Pre-alpha migration paths: block-entity visit history, `communalStorage`, `escrow`, name-only visit records, town `PathStart`/`PathEnd`, and the old `biomes.csv` column-order warning.
- `TouristRouteDiscoverySimulator`, the unused route, debug, territory and quest visualization types, and other dead UI, cache and town manager methods.

### Tests, tools and docs (V1 follow-up Phase 7)
- Fixed: the upgrade list showed a node's `tourism` requirement as a cost.
- `:forge:test` and `:fabric:test` exist, and slow tests use injected clocks instead of sleeping.
- `tools/ci.sh` and `tools/showcase-run.sh` keep their options when they re-run under `xvfb-run`, the showcase views index shows its thumbnails, and `multiplayer-smoke.sh` writes a result when Gradle fails early.
- Both release jars contain `LICENSE`. Root `./gradlew runClient` and `runServer` run Forge. The mod descriptions say alpha.

### UI polish, toggle colours and client lifecycle (V1 follow-up Phase 6)
- Toggles are light green when on and light red when off. Button and toggle labels are dark on light fills (gold Contracts button, hovered Trade button). The Platform Interface toggle reads `Enabled` or `Disabled`.
- The Overview tab updates on a town rename. Leaving a town screen by any route releases it and notifies the server.
- The Platform Interface screen is fed by the server, so it no longer says "This platform is inactive" when the Town Centre is beyond render distance. New `platforms.screenRefreshTicks` (default 40).
- The Contracts Board has previous/next page buttons on the Auction and Active tabs.
- Fixed: popup buttons clickable where drawn; blank town names refused; payment board scrolling past three rewards; last platform clipped in Manage Platforms; town map losing preloaded towns; overlong bidder names and a duplicate "Status:" on contract details; resource list order; tooltips from scrolled-off overview rows; leaderboard scrollbar clicks opening a town; visit times ignoring `display.timezone`.
- The F4 town debug overlay resets on disconnect, asks for data at most once per `debug.overlayRefreshTicks` (default 20), stops scrolling at the end of its list (`debug.overlayScrollStep`, default 15), leaves the mouse wheel to open screens, and ignores F4 while a screen or chat is open.
- Platform path mode and the remembered town tab no longer carry into another world. A town boundary reply that arrives at once is no longer dropped. A tourist with an outfit index that has no texture wears outfit 0.

### Forge/Fabric parity, persistence and cleanup (V1 follow-up Phase 3)
- A freshly placed Town Centre now works with hoppers and pipes at once on both loaders (it previously needed a chunk reload on Forge).
- The Town Centre input slot only takes plain town resources (`items.csv` entries and their equivalents) and contract cargo. Other, enchanted, damaged or renamed items are refused instead of being destroyed.
- The payment buffer refuses insertion on Fabric as it already did on Forge.
- Fabric right-click opens the Town Centre once, and dimension travel clears per-world render state. Forge now runs login setup again on respawn, and both loaders run right-click handling for the server-side main hand only.
- Forge no longer loads a chunk to send a tracking packet, and opening a screen sends the same payload on both loaders.
- Learned routes, town name, population, happiness, visitor counts, the tourist spawning toggle, research progress, trading stock and courier cargo now reliably survive a restart. A reloaded tourist shows its travelled distance.
- Fractional recipe amounts accumulate instead of being truncated to zero, and upgrade costs in `wu` are paid from work units.
- Stale contract data can no longer overwrite global market prices.
- Server-side state is released when a server stops or a dimension unloads, so nothing carries into the next world. New settings `vehicles.positionRetentionSeconds` (default 60) and `vehicles.maxTrackedVehicles` (default 256) bound remembered vehicle positions.

### Security
- Manual trading is server-authoritative. The server opens the trade menu, sells only plain items actually in its input slot, pays real currency into its output slot (overflow to the inventory), and returns leftover slot items when the screen closes. Before, a crafted packet could credit a town with items and drain its currency without giving anything, and real items could be voided. New `trading.maxPaymentPerTrade` (default 2304) caps one trade's payment.
- Every menu now closes when the player changes dimension, moves beyond `network.maxInteractionReach` (tourist screen previously allowed 64 blocks), the chunk unloads, or the block or tourist is gone. Payment Board buffer slots refuse swap and throw clicks.

- Platform path clicks only apply in the dimension where path mode started and never load the town chunk. Contract bids need an open contract board in reach, and courier jobs can only be accepted in the board's dimension within the seller town's boundary plus `contracts.courierPickupMargin` (new, default 10). Contract history "Show All" is limited to `network.maxContractPageSize`. Opening the contract board sends the contract list once.
- `/cleartowns`, `/bc debug clear_contracts`, `/bc debug dump` and `/bc debug production` require `network.adminPermissionLevel` instead of a fixed level 2.
- Config hardening: whole numbers in `businesscraft.toml` no longer abort loading where a decimal is expected; `economy.metersPerEmerald` and `production.dailyTickInterval` of 0 or less fall back to their defaults (a zero fare divisor paid unlimited emeralds); hot reload publishes read-only snapshots of the CSV registries and milestone rewards, waits for writes to finish (`general.configReloadDebounceMillis`, new, default 250), and the watcher is shut down with the dedicated server or client. Each loader now loads the config once at startup.
- `general.craftableTownInterface = false` now disables the Town Centre crafting recipe on Forge and Fabric (after `/reload` or a restart). It previously only changed block hardness and breaking.

### Changed
- `/cleartowns` clears towns in every dimension. `/bc debug clear_contracts` now unwinds each contract (unsold goods back to the seller, bid and courier escrow refunded, paid-for cargo delivered) and refreshes open contract boards.
- Docs: added `docs/V1_FOLLOWUP_PLAN.md`, the post-stabilisation review plan (7 phases), and retired `docs/V1_STABILISATION_PLAN.md` now that all four phases are merged (#49-#54).
- Unified all 56 concrete network packets (plus 2 abstract base classes) behind `BCPacket`, `PacketDescriptor<T>`, typed `PacketContext`, and a single immutable `CommonPackets.ALL` table consumed by both Forge (`ForgeModMessages`) and Fabric (`FabricModMessages`) adapters (Phase 4). Removed `PacketRegistry`, reflection-based Fabric encoding, CamelCase wire-ID guessing, duplicate client registration arrays, and untyped `NetworkHelper` context methods.
- `general.defaultBorderRadius` is the only starting radius of a town. Its bundled default is 10, matching the radius new towns actually got from `biomes.csv` `border:10`. A town's radius is that value plus the `border` bonus from upgrades and recipes, and a new town must be at least that value plus the existing town's radius away (20 blocks for two fresh towns). Placement previously mixed the unused default of 50 with the actual radius of 10, so two fresh towns needed 60 blocks. `biomes.csv` no longer sets a starting border; a leftover `border` starting value is ignored and reported by the config validator. Remove it from an existing `biomes.csv`.
- Tourists ride only the plain minecart, not chest, hopper, TNT, furnace, spawner or command block carts.
- Create train boarding calls the carriage's own seating methods through an optional adapter and no longer runs server commands. Nothing refers to Create classes when it is not installed.
- Isolated the dev-only showcase and smoke harness (`client/showcase`, including all `System.exit` calls) out of production JARs into a dedicated `showcase` Gradle sourceSet (`common/src/showcase/`). Production code (`common`, `forge`, `fabric`) now dispatches through a `ServiceLoader`-backed `DevShowcaseHooks` SPI that defaults to a pure no-op in release JARs, while dev `runClient`/`runServer` tasks and `:common:test` load `ShowcaseDevHooks` at runtime. Stable UI button IDs moved to `UiButtonIds`, and headless `ProductionSimulation` moved to `common/src/test`.
- The production showcase places its four towns 20 blocks apart (Starterton at 0,0, Farmstead at 20,0, Highmark at 0,-20, Hungerford at 20,-20) and sets that run's `defaultBorderRadius` to 10. Signs stand 3 blocks east and 6 south of each centre, inside that border. The bundled default is 10, and no gameplay spacing rule is hardcoded.
- Border Expansion research stops at 5 levels. The limit is the first field of the `repeat` column in `upgrades.csv` (`5:2:2`), which is the max level for every node. `infinite` still means no cap, and Pop Cap Upgrade is still infinite. At level 5 the `border:2` bonus is 32. The AI and `startResearch` both refuse another level. Cost multiplier, benefit multiplier, research time, and the wood cost are unchanged.
- Right-clicking a tourist opens a tourist screen instead of the villager trade window. The title is the tourist's personal name and rank, and the screen shows the origin town, destination, distance, and progress to the next rank.
- The old barrier "info" row is gone. Locked deals say which rank unlocks them. The Travel Ticket tooltip says it is a paper souvenir and what Any Town means.
- Tourist deals are a wider, look-themed set (still records in code, not a config file). The distance fare is unchanged. Nothing a tourist sells is worth more than the goods they ask for.
- A tourist shows their first name above their head, from a few blocks away, including through walls. The full name stays on the tourist screen. The name is chosen when they spawn and kept in the save.
- The eight newer tourist looks use the same face layout as the original eight: the same brow, eye, and mouth placement, and the same blush, stubble, glasses, beard, and moustache masks.
- The tourist screen times the visit in minutes. The trade list scrolls when the window is short.
- Builds are numbered `0.9.0-alphaN`. `tools/bump-alpha.sh` adds one to N on every merge to main.

### Added
- `[network]` section in `businesscraft.toml` for server-side packet guards and limits (`maxInteractionReach` default 8.0, `adminPermissionLevel` default 2, `maxTownNameLength` default 30, `maxPlatformNameLength` default 32, `maxPacketStringLength` default 128, `maxContractPageSize` default 100, `maxContractPageIndex` default 10000, `maxStorageSlotIndex` default 64, `maxItemTransferCount` default 64, `maxBidAmount` default 1000000.0), enforced through `ServerPacketGuards`.
- Parameterized round-trip codec unit tests covering every packet in `CommonPackets.ALL` alongside guard tests for reach, permissions, string bounds, clamping, and collection size bounds.
- `tourists.arrivalDwellTicks` (default 40) and `tourists.arrivalStillThreshold` (default 0.001): how long, and how still, a tourist must stand on a platform before the arrival is paid. Arrivals are checked every 40 ticks, so the dwell rounds up to that.
- Production debug event log. One listener writes a CSV when a recipe completes or changes stall, research starts or finishes, an upgrade level is gained, population, border, or work units change, a contract changes stage, or a town is created. Per-tick progress is not logged. The file is `<run>/businesscraft-debug/production-events-<stamp>.csv` unless `[debug] productionEventLogDir` is set, and a per-town summary is written beside it when the server stops. `[debug] productionEventLog` defaults to false. `/bc debug production [town]` adds one snapshot row while the log is open. `bash tools/showcase-play.sh start --production` starts the production world (Starterton, Farmstead, Highmark, Hungerford) and writes the event CSV into `showcase-output/<run>/production/`. The same log runs headless on that layout: `./gradlew test --tests '*ProductionSimulation*'` (1000 ticks) or `./gradlew productionSim` (6000 ticks) into `common/build/production-sim/`.
- Sixteen more tourist looks. The builtin catalog is the list in `data/businesscraft/tourist_looks` (32 files). Each new look has its own skin and outfit colours. New hat shapes are a visor, bucket hat, turban, cycling helmet, and fedora. New held or worn items are binoculars, a briefcase, a canteen, a newspaper, and a tote. The other new hats and items are recolours of meshes that were already there. Spawn gives every catalog entry an equal chance and syncs the same packed int. The umbrella index stays empty. See `docs/TOURIST_MODELS.md`.
- `bash tools/showcase-play.sh start --production` starts the showcase server with `[production]` and `[research]` on (in that server's own config only) and four labelled towns to try them on: Starterton (biome kit only), Farmstead (full stores, recipes run), Highmark (mid-game, research AI active) and Hungerford (starving: low happiness, min-stock conditions fail). A plain `start` is unchanged.
- A fresh install now gets the shipped `items.csv`, `productions.csv`, `upgrades.csv` and `biomes.csv`. Before, each file was replaced by a smaller built-in version with different ids (`basic_farming`, `basic_taxes`) and no `tourism` recipe. Files that already exist are never overwritten.
- The four CSV files are checked after every load. The log gets one warning per problem with the file and line or entry: unknown resources in inputs, outputs or costs, unknown tokens in amount expressions (such as `1*popp`), effect targets that are not a recipe, upgrade or known stat, unknown prerequisites and biome starting upgrades, short rows, duplicate ids, and a cycle time of 0 or less. Nothing about how production or upgrades run changes.
- Unit tests for production and upgrades: CSV parsing, validation, recipe processing over whole cycles, upgrade modifiers and research, research AI choices, and a test that loads the shipped CSVs and expects no warnings.

### Fixed
- Chunk loading, client desync and performance (v1.0 follow-up Phase 4):
  - Platform ticks, tourist arrivals, passes and expiries, and town removal no longer force-load chunks. AUTO learning results for an unloaded origin town are saved on the town and applied when its Town Centre next ticks (`tourists.autoMaxPendingRouteEvents`, new, default 256). A town removed while others were unloaded is dropped from their platforms when they load. A platform lamp keeps its state while the Town Centre chunk is unloaded.
  - Platform sync keeps the ANY/SPECIFIC destination mode, toggling a destination refreshes the screen with mode and learned routes, buffer storage updates reach only players viewing that town's Payment Board and only when slots change, and renaming a town no longer touches client caches from the server thread. Payment Board buffer slots keep their own slot index, and the Town Interface reads the town's real tourist limit instead of 5.
  - Performance: recipe amounts are parsed once at load, in-transit counts are scanned once per item per production pass, town wants are recalculated every `research.wantsIntervalTicks` (new, default 100) instead of every second, town view-models are only built when a player can receive them, a draining input slot syncs at most every `network.slotSyncIntervalTicks` (new, default 10) with one block update per sync, the market view-model lists only resource-mapped items, and an idle contract board allocates no list copies.
- Data loss, duplication and crash fixes (v1.0 follow-up Phase 1):
  - Payment buffer changes made by the storage packets are mirrored into the hopper handler at once, and the handler now follows any town-side change even when it holds items, so a hopper pull can no longer write stale slots back (duplicating withdrawals or wiping deposits). Removing items by type only takes plain stacks, so contract, enchanted and named stacks are never consumed or returned stripped. The Forge storage wrapper keeps tags on insert and extract.
  - Contracts find towns in every dimension. An auction whose seller or winner no longer exists is cancelled instead of refunding the winner and still delivering the goods. Cancelled and unbid contracts return the seller's escrowed goods. Breaking a Town Centre drops its input slot and cancels the town's open auctions, bids and undelivered purchases; a sale already paid for is still delivered.
  - Forge: suppressing a tourist vehicle sound no longer throws `UnsupportedOperationException`, and the key input handler no longer cancels the non-cancelable `InputEvent.Key`.
  - The Town Interface menu no longer crashes the server tick if the town is removed while the menu is open.
  - Tourist deals and their use counts are saved, so one-use trades no longer reset on chunk reload. Arrivals still in the batching window are paid out when the Town Centre unloads or the server stops. A full payment board drops claimed and expired entries before unclaimed rewards.
  - Crash guards: Town Centre save and name lookups without a level, dismissing tourists while iterating the level's entities, cyclic chained upgrades in `upgrades.csv` (stack overflow), empty or malformed strings on the contract detail screen, and out-of-range numbers in numeric popups (treated as cancelled).
- Network security & codec robustness (Phase 4):
  - Enforced configurable reach and loaded-chunk checks on previously unguarded C2S packets (`TradeResourcePacket`, `PaymentBoardRequestPacket`, `PersonalStorageRequestPacket`, `PlayerExitUIPacket`, `VisitHistoryRequestPacket`) and prevented unloaded-chunk force-loading in `BoundarySyncRequestPacket`, `RequestTownPlatformDataPacket`, and `SetPlatformEnabledPacket`; removed unguarded `BaseBlockEntityPacket.handlePacket`.
  - Required configured OP permission level (`network.adminPermissionLevel`, default 2) on `RequestTownDataPacket`.
  - Validated and clamped client-supplied fields across C2S packets: town boundary checks on `SetPlatformPathPacket`, finite/bounded bids on `BidContractPacket`, destination town existence on `SetPlatformDestinationPacket`, strict mode parsing on `SetPlatformDestinationModePacket`, slot/count bounds on storage and trade packets, paging bounds on `RequestContractListPacket`, bounded `buf.readUtf(maxLen)` on C2S string reads, and collection sizes on packet decode bounded by the packet's remaining readable bytes.
  - Fixed stream-alignment bugs in `MarketViewModel` and `TownResourceViewModel` (unknown registry items previously skipped reading the entry payload and corrupted the rest of the buffer) and in `BufferStorageResponsePacket`, `CommunalStorageResponsePacket`, and `PersonalStorageResponsePacket` (null item keys previously mismatched the written count or omitted the key string).
- Forge/Fabric parity (Phase 3 Group A):
  - Fabric block entity registry IDs now match Forge (`businesscraft:town_interface` and `businesscraft:platform_interface`), enabling world portability across loaders.
  - Fabric mouse scroll and keyboard input now hook into `MouseHandler#onScroll` and `KeyboardHandler#keyPress` via client mixins instead of overwriting GLFW's scroll callback or polling only F4; vanilla scrolling and ESC path-cancellation work on Fabric.
  - Forge `BuildCreativeModeTabContentsEvent` listener moved to `modEventBus` so BusinessCraft blocks and items appear in creative tabs.
  - `ContractBoard` and `ContractSavedData` now anchor to `server.overworld()` via `ContractBoardAnchor` on both Forge and Fabric, preventing per-dimension contract boards and duplicate ticks.
  - Fabric `SERVER_STOPPING` now calls `TownManager.get(level).onServerStopping()` for every level before clearing instances.
  - Fabric `FabricItemHandlerHelper.createStorageWrapper` now implements `removeItem`, `removeItemNoUpdate`, and `clearContent`; `FabricTownInterfaceEntity` registers `ItemStorage.SIDED` via Fabric Transfer API; `RegistryHelper.getItem` now consistently returns `null` (never `Items.AIR`) for unknown or `null` item IDs on both loaders.
  - Fabric `FabricClientSetup` now registers `MenuScreens` deterministically during `onInitializeClient` without spawning a raw retry thread.
  - Fabric client now mirrors Forge's tourist vehicle loop sound suppression via `SoundEngineMixin`.
- Overlapping platforms no longer pay the same tourist more than once, or pay a tourist on a moving train the first time it is seen.
- `tourists.touristExpiryMinutes` of 0 or less means tourists never expire (they were removed on their first tick). The tourist screen shows no time limit.
- Destination allocations are released when a tourist expires, dies or is cleared, not only on arrival, so population-proportional destination choice stays balanced. Any-town arrivals no longer subtract from a town's allocation.
- Border upgrades and the Expand Border recipe cannot grow a town into a neighbour. A blocked upgrade still completes with its other effects but adds no radius; a blocked recipe stalls.
- Editing `businesscraft.toml` while the game runs now reloads it. The file watcher blocked the only thread that could run the reload.
- Idle performance and client cache leaks (v1.0 stabilisation Phase 3, Group B). The platform and town boundary renderers return at once when nothing is being visualized, and otherwise draw from the positions the server sent instead of scanning up to 1,378 loaded chunks every frame. Cached market prices, town map data, contract lists and visit history requests are cleared only on disconnect, so a dimension change does not drop them before the server can resend them. Per-world boundary indicators and active visualizations are cleared on world unload as well as disconnect. Unused never-read indicator maps on the Town Interface entity are removed. Town boundary messages are checked on each player's own tick count, so the check rate no longer depends on how many players are online. Each town reuses one `TownService` instead of allocating one per call. The unused particle ticker and per-player maps on the shared Town Interface block are removed.
- Item loss and duplication (v1.0 stabilisation Phase 2, Group A). Rewards and contract cargo are split into stacks of at most the item's own max stack size, so a 320-food contract no longer comes back as 64 after a save. Rejecting a Town Interface placement returns the block once instead of duplicating it. A failed `removeFromBuffer` no longer destroys the items it had already taken. Hopper changes to the payment buffer mark the town dirty so a restart cannot restore items that were already taken. Buffer overflow on a claim keeps tags and enchantments, and the resource exchange no longer swaps damaged, enchanted or contract items for fresh plain ones.
- Contract board blockers (Phase 2, Group B). Each bid records its exact escrow (bid plus courier fee) on the contract: outbid and losing bidders get exactly that back, the winner's courier fee is paid to the courier on delivery or refunded when snail mail delivers, and cancelling refunds everything. A bid the town cannot afford is rejected instead of minting emeralds when it is later refunded. A player courier who never delivers falls back to snail mail when the job expires, and their late cargo is refused. Delivered contracts beyond the new `contracts.maxStoredHistory` (default 500) are pruned, and board updates go only to players with the board open. "Show All" history no longer overflows the page maths and throws on the server. A contract cargo item dropped into another town's input slot is left in place instead of being consumed.

- `town_created` records the biome at the town block. The row was written before that id was stored, so a live world logged `biome=Unknown`.
- A `biomes.csv` that still uses the old column order (`weight` before `description`) is reported by the config validator and is not read as a second format. The only supported header is `biome_ids,variant_id,variant_name,description,weight,starting_nodes,starting_values`. `bash tools/showcase-play.sh start --production` already replaces that server's CSV with the bundled file.
- The production showcase now turns `contracts.enabled` on in that server's own config. Towns only create and bid on contracts while that flag is on, and the showcase previously left the bundled default (`false`) in place, so nothing was listed even when a town was over the excess stock level. The bundled default stays off. Trading stays off.
- `bash tools/showcase-play.sh start --production` now replaces `items.csv`, `productions.csv`, `upgrades.csv` and `biomes.csv` in that server's own config with the bundled copies. A run directory created before the bundled install kept the old generated files, and those are never overwritten by the game. The old biomes column order turned starting stock into upgrade nodes (`population`, `food`, `wood`, `money`, `happiness`), and the old upgrades file has no `farming_advanced`, so seeding Farmstead failed.
- Population growth stops at the town's `pop_cap`. A step that would pass the cap is cut back to the cap, and a town with no `pop_cap` is left uncapped. A food surplus no longer counts a recipe that is stalled because its output does not fit.
- Expand Border (`border_expansion_production`) still runs only while population is over 80% of `pop_cap`, and it now also stops once the town is no more crowded than the biome kit it started as (`crowding:>1`). The threshold and the starting pop and border come from the CSVs and the config. Cycle time and the +1 border output are unchanged.
- Repeating a research node no longer speeds up the recipe it unlocks. A bare unlock such as `border_expansion_production` stays at 1. A real bonus (`border:2`, `farming*0.5`) still scales with the node's benefit multiplier.
- The Balanced Hamlet biome variant listed a starting upgrade (`border_basic`) that does not exist. It is removed.
- `upgrades.csv` rows with an empty effects column were silently dropped, and a comma inside a quoted description shifted every later column. `upgrades.csv` and `items.csv` now read rows the same way as `productions.csv` and `biomes.csv`: quotes are respected, empty trailing columns are kept, and `#` comment lines are skipped.
- `businesscraft.toml` comments for `[production]` and `[research]` now say what each key does, and the `[research]` comment sits above its key.

### Removed
- `production.tickInterval` is gone from `businesscraft.toml`. Nothing read it. An existing value in a config file is ignored.

## 0.9 baseline — 2026-07-16 (never tagged)

First packaging of the core tourism loop on Forge and Fabric 1.20.1.

**Note:** This is a beta. Saved worlds and config may not carry forward to v1.0. Report issues on [GitHub Issues](https://github.com/Quackers29/BusinessCraft/issues).

### Added
- Dual-loader packaging (Forge + Fabric) with shared common module
- Town founding, platforms, tourist travel, distance-based emerald payments, and milestone rewards
- Payment board claims with transactional buffer placement
- Subsystem feature toggles (`tourists`, `production`, `research`, `trading`, `contracts`) with server-side honesty gates
- Tourism recipe ownership (Option C): tourist generation can run with production disabled
- Distance anti-cheat clamp and configurable minimum payout distance
- Obsidian knowledge vault (`vault/`) documenting game logic

### Changed
- Version renumbered from `1.0.0` to `0.9.0-beta` (1.0 reserved for contracts / prestige / worldgen)
- Forge release jar now includes `assets/`, `data/`, and `pack.mcmeta` (was incorrectly excluded)

### Fixed
- Payment board partial-placement claim bugs (T-012)
- Duplicate `OpenPaymentBoardPacket` registration on Forge

### Removed
- Orphaned Fabric stub packets / placeholder API interfaces
- Unused UI demo screens from main sources
