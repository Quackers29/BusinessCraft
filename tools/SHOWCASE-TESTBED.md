# Showcase testbed

The testbed reuses the **two-town** showcase layout (town A on the pad, town B at minimum legal distance) and runs **pluggable checks** you can extend while developing features.

## Choosing what to run

| You want | Command |
|---|---|
| Screenshots for what you changed (the default) | `bash tools/showcase-run.sh` |
| See the plan without running it | `bash tools/showcase-run.sh --dry-run` |
| Specific routes or groups | `bash tools/showcase-run.sh --routes town/map,platform` |
| Everything, before a release or after a shared UI/harness change | `bash tools/showcase-run.sh --regression` (or `bash tools/ci.sh --full`) |
| One scene by hand | `bash tools/showcase.sh <mode> <forge\|fabric> [args]` |

**Targeted mode.** `tools/showcase-select.py` lists the files that differ from `origin/main` (committed, uncommitted and untracked) and looks each one up in `tools/showcase-targets.json`. A rule adds routes (`route:town/payment`) and scenes (`mode:tourists`). Route tokens are an exact route name or a group: `platform` means every `platform/...` route. The routes run in one client session through `showcase.sh routes <loader> <list>`, which sets `-PshowcaseRoutes` and checks only those routes in the manifest (every selected route must be ok and have its PNG; an unknown route name fails the run).

- A change to shared UI building blocks (theme, components, modals, grid, layout) selects the whole `all-views` walk.
- A change to the harness itself (`common/src/showcase/`, `DevShowcaseHooks`, the `tools/showcase*`/`mp-smoke`/`ci.sh` scripts, the `build.gradle` run config) selects the regression set.
- A code change that no rule covers runs the `town` scene as a sanity check, and the unmapped paths are printed (`# unmapped: ...`). Add a rule for them.
- Docs, vault notes, tests, tasks and data files select nothing.

`ShowcaseRouteSelectionTest` fails when `showcase-targets.json` names a route that does not exist, so the map cannot drift when routes are renamed.

**Regression set** (`--regression`, one loader per run, `--loader both` for two): `all`, `town`, `block`, `all-views`, `two-towns`, `testbed`. `tourists`, `tourist-screen`, `jade` and `map-sweep` are not in it; targeted mode picks them when their files change, or run them by hand.

## Setup on a new machine

- **Template world.** Every run copies a flat world. `showcase.sh` and `multiplayer-smoke.sh` look for it in this order: `SHOWCASE_TEMPLATE` (environment), `showcaseTemplate=` in `gradle.properties`, `/opt/businesscraft/superflat-template` (the cloud image), then `~/.cache/businesscraft/superflat-template`. When the chosen path has no `level.dat` it is built by booting the Forge dev server once (`bash tools/showcase-template.sh [dir]`, about 20 s after Gradle is warm). Set `SHOWCASE_TEMPLATE` to put it somewhere else.
- **Display.** `DISPLAY` is used as is. On WSL2, WSLg sets `DISPLAY=:0` and real frames render with no extra setup. With no display, the scripts re-run themselves under `xvfb-run -a` when it is installed (`sudo apt install xvfb`).
- **Gradle daemon.** Local runs reuse the daemon. `CI=true` or `BC_NO_DAEMON=1` adds `--no-daemon`.
- **Sound and narrator noise.** `ALSOFT_DRIVERS=null` is exported so a machine without audio logs no OpenAL error. The narrator (flite) error cannot be switched off; `tools/known-noise.txt` lists the expected `ERROR` lines the scripts hide from their summary. The raw logs keep everything.
- **Fixed lighting.** Every showcase and smoke scene sets the time to noon with the daylight and weather cycles off (`ShowcaseWorldBuild.pinDaytime`). Only the platform lamp shots change the time on purpose.

## Run

```bash
bash tools/showcase.sh testbed forge
bash tools/showcase.sh testbed fabric
bash tools/showcase.sh testbed forge trade-contract
bash tools/showcase.sh testbed fabric trade-contract,example-dev-item
```

Omit check names to run the default set (`tourism-oasis`, `trade-contract`). `example-dev-item` is a template and is not in that set; pass its name to run it.

Showcase runs pin town names: the first Town Centre placed in the run is Brookside and the second is Hillcrest. Gameplay outside the harness still picks a name at random.

`all-views` writes a `ui` object on each manifest route (screen simple name, active tab, button ids, scaled width and height) and fails that route when the open screen is not the route's last `wait-for-screen`. Planned-shot modes (`all`, `town`, `block`, `platform`, `kiosk`, `lamp`) write `showcase-shots.json` from each grab. The shell requires every non-warmup shot from `ShowcaseSelection` to be present and saved. A grab callback that is not a successful screenshot fails the run. The two-client smoke (`tools/multiplayer-smoke.sh`) uses the same town-name list, the same `ui` snapshot, and the same shot manifest for `mp_nametags`, `mp_track`, and `mp_platform`.

## Output layout

Every `tools/showcase.sh` run writes a timestamped folder and ends with one line to grep:

```text
RESULT <mode> <loader> PASS|FAIL <seconds>s shots=<n> [failures=<n>] dir=<run dir>
```

```text
showcase-output/<YYYY-MM-DD_HHMMSS>_<mode>_<loader>/
  result.json              # {status, mode, loader, seconds, shots, failures[], dir}
  screenshots/
  logs/client.log          # Minecraft latest.log (full client session)
  logs/server.log          # Dedicated server log when present; else integrated note
  logs/gradle-console.log  # Gradle + JVM console (the script never prints from it)
  run-meta.json
  … mode-specific JSON / steps.log / checks.log / index.html …
```

Symlinks: `showcase-output/latest`, `showcase-output/latest_<mode>_<loader>`, and `showcase-output/index.html`.

Set `SHOWCASE_ARTIFACT_DIR=/opt/cursor/artifacts/...` to mirror a copy elsewhere. The `showcase-output/` tree is gitignored.

Dedicated-server agreement between two clients (Forge, then Fabric) is `bash tools/multiplayer-smoke.sh`. See [MULTIPLAYER-SMOKE.md](MULTIPLAYER-SMOKE.md).

## Registered checks

| Name | Purpose |
|------|---------|
| `tourism-oasis` | Oasis Settlement founded with production off: population 5, tourism recipe fast-forwarded, platform spawns the tourist. Restores the production setting |
| `trade-contract` | Sell auction from town A, bid from town B, contract board + detail UI, time-skipped delivery |
| `example-dev-item` | Starter template (opens trade from town B). Opt-in; not part of the default set |

## Add a new check

Showcase harness code lives in the dev-only `showcase` sourceSet (`common/src/showcase/java/.../client/showcase/`), wired into Forge/Fabric `runClient`/`runServer` and `:common:test` via the `DevShowcaseHooks` `ServiceLoader` SPI (`common/src/showcase/resources/META-INF/services/com.quackers29.businesscraft.api.DevShowcaseHooks`) and excluded from release JARs.

1. Implement `ShowcaseTestbedCheck` in `common/src/showcase/java/.../client/showcase/testbed/`.
2. Register it in `ShowcaseTestbedCheckRegistry` static block.
3. Run: `bash tools/showcase.sh testbed forge your-check-name`

### Example skeleton

```java
public final class MyFeatureCheck implements ShowcaseTestbedCheck {
    @Override
    public String name() {
        return "my-feature";
    }

    @Override
    public void begin(Minecraft minecraft, ShowcaseTestbedContext context) {
        Showcase.setActiveTownBlockPos(context.townBPos());
    }

    @Override
    public boolean tick(Minecraft minecraft, ShowcaseTestbedContext context) {
        // Drive UI via ShowcaseNavigator, or schedule server work on
        // minecraft.getSingleplayerServer().execute(...)
        return false; // return true when finished
    }

    @Override
    public boolean passed() {
        return true;
    }

    @Override
    public Map<String, Object> details() {
        return Map.of();
    }
}
```

Register:

```java
register("my-feature", MyFeatureCheck::new);
```

Use `context.townAPos()`, `context.townBPos()`, `context.townAId()`, and `context.put(...)` to share data between ticks.

## Other scripts

| Script | What it does |
|---|---|
| `bash tools/server-boot-smoke.sh` | Boots the Forge and Fabric dedicated dev servers and fails unless each reaches `Done (` |
| `bash tools/showcase-all-modes-smoke.sh [forge\|fabric]` | The regression set for one loader (same as `showcase-run.sh --regression --loader ...`) |
| `bash tools/showcase-map-sweep.sh [forge\|fabric]` | Town map screenshots across resolutions and GUI scales |
| `bash tools/showcase-play-config-selftest.sh` | Checks the server config `showcase-play.sh start --production` writes (no game; part of `ci.sh` tests) |
| `bash tools/bump-alpha.sh` | Adds one to the `0.9.0-alphaN` in `gradle.properties`; run on a PR branch right before it merges to main |

## Play session: look around by hand

`tools/showcase-play.sh` is the human entry point. The smoke screenshots and exits; this stays up until you stop it.

```bash
bash tools/showcase-play.sh start            # server only, Forge (default); `start fabric` for Fabric
bash tools/showcase-play.sh start --client   # also open one dev client (or run `client` later)
bash tools/showcase-play.sh start --production   # production world (twelve towns over four lands, every biome kit, left alone) and the event log
bash tools/showcase-play.sh client           # open a dev client on the running server (or `./gradlew runClient`, then join the printed address)
bash tools/showcase-play.sh status           # running? loader, port, join addresses, logs
bash tools/showcase-play.sh stop             # save the world, stop the server and any dev client it opened
```

`start` resolves the dev server and client commands with Gradle (daemon reused locally), copies the superflat template to `<loader>/run-play-server/world`, boots a dedicated dev server (`online-mode=false`, view distance 10), waits for `Done (` and the world-build marker (`showcase-play-ready.json`), then prints the join address and leaves the server running. With `--client` (or the `client` subcommand) it also opens one visible client (`<loader>/run-play-client`, render distance 12, 144 FPS, `pauseOnLostFocus:false`, `skipMultiplayerWarning:true`, 1280x720) connected with `--quickPlayMultiplayer`. Warm Gradle: about 30 s. A client needs a display (never xvfb: it would die with the script). `BC_PLAY_NAME` sets the dev client's player name, `BC_PLAY_PORT` the first port to try (default 25565 Forge / 25566 Fabric; the next free port is used if busy).

Join from elsewhere: `localhost:<port>` (WSL2 forwards it to Windows), or the LAN address `status` prints. Port 25565 (Forge) or 25566 (Fabric), the next free one when busy. Minecraft 1.20.1, offline mode, any username, BusinessCraft for that loader installed.

The pid/start-time record lives in `showcase-output/play-session.env`. `stop` signals only those pids (start time must match, so a reused pid is never touched), is safe to repeat, and leaves a client you started yourself alone. Logs: `showcase-output/<timestamp>_play_<loader>/logs`. On `stop`, `server.log` is the whole run (any logs the server rolled over at midnight are joined in front of `latest.log`; `server-console.log` has the console capture too), and `client.log` is copied only when this session opened a client.

`--production` builds the production world described below and turns the event log on for that process only. It sets `-Dbusinesscraft.debug.productionEventLog` and writes the CSV into `showcase-output/<run>/production/`. Start and stop print that path. The dedicated server log line is `Production event log: <path>`. The same nine towns without a server are `./gradlew productionSim` (see [Production test](#production-test-towns-left-alone)).

### What the world holds

Four towns from `ShowcasePlayLayout`: Oakvale (0,0), Hillcrest (0,-120), Rivertown (0,-240), Pinewood (150,-120), at least 100 apart. You spawn south of Oakvale facing the Town Centre.

- Town Centres: stocked resources, visit history, payment-board rewards, tourist capacity, open auctions (Pinewood diamonds, Hillcrest coal, Oakvale bread) and one completed trade.
- Oakvale ticket machines: SPECIFIC (on the rail line), AUTO (learned routes 5:3, radius 5, spread 4), ANY, and one switched off (dark lamp). Hillcrest, Rivertown and Pinewood each have a line platform.
- Rail line: carts wait at each departure stop, tourists board, a scripted dispatcher drives them 113 blocks north to the next town, then resets. Carts are driven by `ShowcasePlayServer.dispatch`, not redstone.
- Five named tourists by the spawn, a chest with the Conductor's Clipboard and a guide book, 13 signs. Noon, no daylight or weather cycle.

Code: `ShowcasePlayServer` (build and dispatcher), `ShowcasePlayLayout` (plan, unit tested). It is selected with `-PmpSmoke=play` and hooked from `MultiplayerSmokeServer`. It is not part of targeted showcase selection (`showcase-targets.json` ignores it).

### Production test: towns left alone

The production test answers one question: what does the default economy do when towns are just placed and left alone? No players, no tourists carried, no trading by hand, nothing seeded. It runs in two ways that share the layout, the time scale and the report.

**Layout** (`ShowcaseProductionLayout`, tested in `ShowcaseProductionLayoutTest`): twelve towns on a 4x3 grid 26 blocks apart, at the bundled `defaultBorderRadius` of 10. Placement needs 20 between centres, so each town can grow its border by about 6 before the neighbour check stops it (`border_blocked`). Each town gets a biome and a bundled kit for that biome, chosen instead of rolled, so every kit and every land of `biomes.csv` (plains, forest, mountains, dry lands) appears and a run repeats exactly. The live world is superflat, so each town is given its planned biome after placement. Nothing else is set.

| Row | Towns (kit) |
|---|---|
| South (z 0), plains | Starterton (Standard Settlement), Granary (Farming Village), Fieldhaven (Farming Village), Highmark (Balanced Hamlet) |
| Middle (z -26), forest and plains | Timbermill (Lumber Camp, forest), Sawford (Lumber Camp, taiga), Glade (Mystic Glade, flower forest), Gateway (Tourist Gateway, plains) |
| North (z -52), mountains and desert | Highpeak (Mining Outpost, stony peaks), Stonecrag (Mining Outpost, jagged peaks), Oasis (Oasis Settlement, desert), Goldport (Rare Exotic Haven, desert) |

**Time scale** (`ProductionTimeScale`): runs the economy `T` times faster without changing how its parts relate. Production and research pace are multiplied by `T`; the contract timers (`auctionDurationMinutes`, `courierAcceptanceMinutes`, `courierDeliveryMinutesPerMeter`, `snailMailDeliveryMinutesPerMeter`) and the research AI's daily window (`production.dailyTickInterval`) are divided by `T`. Raising only the pace dials would leave auctions on real minutes, so towns would finish `T` times more production cycles per auction than in a normal world. Two timers are fixed in code and not scaled: the contract check every 500 ticks and market decay every 100 ticks. A `T = 1` run is the reference; at 20 production-hours `T = 1` and `T = 20` give the same populations and research counts and about 20% more auctions at `T = 1`.

**Headless run** (main test):

```bash
./gradlew productionSim                                    # 300 production-hours at T = 20, seed 29 (about a minute)
./gradlew productionSim -Dbusinesscraft.productionSim.hours=20 -Dbusinesscraft.productionSim.timeScale=1
```

Properties: `.hours` (production-hours: real hours of play at default settings), `.timeScale`, `.seed`, `.spacing` (blocks between towns; 300 or more gives towns room to grow), `.dir` (output, default `common/build/production-sim/`), `.profile`, `.reloadAt` (production-hour, or `half`, the `productionSim` default), `.seeds`, `.sweep`, `.updateBaseline`. `ProductionSimulation` ticks the real town, research, contract and market code with no world.

**Profiles** (`.profile`): every profile uses the bundled CSVs and defaults.

| Profile | Towns |
|---|---|
| `natural` (default) | The twelve towns, left alone |
| `wide` | The same, 300 blocks apart: borders and delivery distances matter |
| `isolated` | Starterton alone, with nobody to trade with |
| `starving` | The twelve with no food and 40 people each: checks recovery |
| `players` | The twelve, visited every 2 production-hours by a simulated player who sells 64 wood, 16 iron and 16 coal and buys 32 of the town's fullest stock through the trade desk's quote, spread and pricing (`SimPlayers`). A sale never takes a town over its storage cap (held, escrowed and in transit counted). Couriers and tourist fares need a world and are not simulated |
| `all` | Each of the above in `profile-<name>/`, with `production-profiles.md` side by side |

**Save and reload**: at `.reloadAt` every town is written with `TownCodec`, read back into a new town and put in its place, like a server restart; the contract board goes through `ContractSavedData` into a fresh board (open auctions, bids, escrow and in-transit goods), and the global market and price history through `MarketCodec`. The `save_reload_roundtrip` check fails when anything read back differs from what was saved.

**Biome tags**: a headless run has no datapacks, so `SimBiomeTags` gives `BiomeRegistry` a fixed table of the vanilla tags the bundled files use (`#minecraft:is_forest`, `#minecraft:is_mountain`, `#minecraft:is_hill`), cleared when the run ends.

**Many runs**:

```bash
./gradlew productionSim -Dbusinesscraft.productionSim.seeds=29..33        # production-seeds.md: median, min, max, spread
./gradlew productionSim -Dbusinesscraft.productionSim.profile=all         # production-profiles.md
./gradlew productionSim "-Dbusinesscraft.productionSim.sweep=csv:productions.csv:taxes:outputs=money:0.5*pop~money:1*pop"
./gradlew productionSim "-Dbusinesscraft.productionSim.sweep=config:economy.reserveBuyHours=24~72"
./gradlew productionSimCompare -Dbusinesscraft.productionSim.before=<dir or metrics csv> -Dbusinesscraft.productionSim.after=<dir or metrics csv>
```

A sweep key is `csv:<file>:<row id>:<column>` (one cell of a bundled CSV; the row id may hold colons, such as `minecraft:plains` or `#minecraft:is_forest`) or `config:<section>.<field>` (`production`, `research`, `contracts`, `economy`, `general`, `tourists`); values are separated by `~`. Each value runs in `sweep-<n>/` and `production-sweep.md` lists the metrics that differ. `productionSimCompare` writes `production-compare.md` next to the after run, with the metrics that moved beyond tolerance first.

**Baselines** (`common/src/test/resources/production-baselines/<profile>-<hours>h-t<T>-s<seed>.csv`): the metrics of a run with a tolerance per metric (default 5% or 1, whichever is larger; edit a row to change it, and rewrites keep it). `./gradlew test` runs 2 production-hours of `natural`, saved and reloaded at hour 1, and fails when a metric drifts from `natural-2h-t20-s29.csv`. `productionSim` checks a single run against its baseline when one exists (the default run against `natural-300h-t20-s29.csv`) and writes `production-baseline-compare.md`. After an intended change, rerun with `-Dbusinesscraft.productionSim.updateBaseline=true` (for the short one: `./gradlew :common:test --tests "*theShortRunMatchesItsBaseline" -Dbusinesscraft.productionSim.updateBaseline=true`) and commit the baseline with the change, so the PR diff shows what moved. Metrics under `perf.` (wall time, ticks per second, log size) depend on the machine, and the diagnostic counts `warnings.count`, `run.events_rows` and `run.rows.*` follow the report's own wording and logging; both are shown in reports and comparisons but never baselined.

**Live world**: `bash tools/showcase-play.sh start --production [forge|fabric]` writes the bundled `businesscraft.toml` into `<loader>/run-play-server/config/` only (your normal config is not touched) with `[production]`, `[research]` and `[contracts]` enabled and `general.defaultBorderRadius` pinned to 10, copies the bundled `items.csv`, `productions.csv`, `upgrades.csv`, `biomes.csv`, `kits.csv` and `tourist_trades.csv` over that server's `config/businesscraft/` (the game never replaces an existing CSV, so an older run dir would keep stale files), and boots with `-PmpSmoke=play-production`. `ShowcaseProductionWorld` applies `T = 20` in memory, runs the graph clock at the same 20× (`HistoryTime.setClockScale`: the Town Centre graphs sample every 3 real seconds, and `1h` on the graph screen is one production hour, 3 real minutes), places each town through `TownManager.registerTown` with its kit, and puts a sign 3 east and 6 south of each Town Centre (name and kit). `/bc reload` would put the toml timings back. You spawn south of the middle column. A plain `start` removes the production toml again.

Every in-game hour the server writes a `state_snapshot` row per town and a `market_snapshot` row into the event log and logs one `PRODUCTION_STATUS` line. The build fails (`PLAY_FAILED`) if the config flags are off or a kit name is not in `biomes.csv`.

**Output** (headless `common/build/production-sim/`, live `showcase-output/<run>/production/`):

| File | Contents |
|---|---|
| `production-events-*.csv` | Every completed change. `work_units_changed` is folded to one row per town per in-game hour, and an `output_full` stall that clears within one cycle is dropped with its resume, so those rows can sit slightly after later rows |
| `production-summary-*.csv` / `.md` | Per-town totals |
| `production-report-*.md` | The report below |
| `production-timeseries-*.csv` | Per-town state at each snapshot (every in-game hour at `T = 20`, about 17 production-minutes; headless runs at other scales keep that production spacing): population and cap, food ceiling, happiness, work units, border, research, every resource with cap and escrow (the event log's snapshots also carry each town's own price, `prices`) |
| `production-viewer-*.html` | Interactive charts of the whole run (see **Viewer** below); one offline page |
| `production-contracts-*.csv` | One row per auction: resource, quantity, seller, asking price, bids, winner, winning bid, carrier, outcome |
| `production-metrics-*.csv` | `metric,value` for baselines, comparisons and tables: per-town end state, research bought and wasted, produced, consumed and completions per recipe, stall shares per recipe and reason (`blocked.<recipe>.<reason>`), upgrade levels, contracts, market health and prices, events per type, open contracts on the board, and `perf.*` |

**Report** (`ProductionReport`): hard checks that `ProductionSimulationTest` fails on (no negative stock; nothing over its cap unless a contract brought it in or returned it; population, work units and happiness within bounds; no non-finite numbers; dispatch and delivery rows carry the winning bid; each town's money changes by exactly its taxes, recipe inputs, research, sales, purchases, courier fees and player trades; every resource's held and escrowed stock changes by exactly what recipes, research, contracts and player trades moved (`stock_reconciles`); and, headless only, every escrowed unit belongs to an open auction and towns read back from a save unchanged). Then **warnings**, which never fail a run: over 15% wasted research, money at its cap over 20% of the run, population flat or growth held back over half the run, a town ending at 5 people or fewer, a resource with over 90% of its auctions unsold or one seller relisting it 20 times in a row unsold, a recipe that never completed, a headless run under 5,000 ticks a second, and the targets of economy plan #127: fewer than 5 goods sold at auction, 35% or less of auctions sold, work units at their cap over half the run on average, a town ending below its starting population, and a town that makes no more of its land's cheapest recipe than the other towns making it. Then behaviour sections: end state, population against food ceiling and cap, **what held each town back** (share of the run each recipe spent stalled, by reason; a stalled recipe names the condition that failed, such as `condition:happiness>60`), research marked useful or wasted (each `research_started` row records the AI score, the next two alternatives and whether a limit it raises was binding, judged before the cost is paid; see `ResearchReason`), recipe cycles and stall shares, stock-share gates such as the sawmill's `wood>20%`, money flows, contracts, **market health** (per resource: listed, sold, unsold share, longest unsold run by one seller in listing order, listings per hour, share of town snapshots over the excess line against under the minimum, and price start, end and range), **land and trade** (each town's cheapest recipe by labour against the mean town and whether it makes more of it than they do; sales between lands by seller and buyer biome; goods made, bought and sold by town; price spread of each good between sales), **needs by tier** (share of each need's cycles paid with each tier), upgrade levels, towns at their population floor, market prices, and what a world with no players never does (fares, player couriers). Metrics for the baselines include `land.specialised_share` (share of towns that make more of their cheapest recipe than the mean), `trade.cross_land_share`, `trade.bought_share_mean`, `market.<good>.price_spread` and `needs.<need>.<resource>_share`.

**Viewer** (`production-viewer-*.html`, written beside every report and linked from it): open it in any browser; it needs no network and no install. The X axis is production hours (the report's clock: hours of play at default settings), labelled in minutes and hours on short spans and days and hours on long ones; presets `1h` `6h` `1d` `3d` `7d` `All`, drag to zoom, wheel to zoom, shift-drag to pan, double-click to reset. Each panel picks a category and a metric: **Town stats** (population with its cap and food ceiling, happiness, work units with their cap, shadow wage, border, tourists), **Stock** (with cap, buy and sell targets and escrow when 4 towns or fewer are shown), **Use per hour**, **Prices** (each town's own price and the global price), **Auctions** (listed, won and unsold per snapshot interval) and **Auction price** (mean winning bid). `+ Panel` stacks up to 4 charts on one time axis with a shared crosshair. Towns are listed by biome or kit (click a group to show only it, alt-click a town to show only it). Markers: the save-and-reload point, failed hard checks at the ticks they name, and optionally each town's research purchases. The header shows checks and warnings; open it for the run settings and every metric. **Compare run…** (or drop a file on the page) loads another viewer, draws its towns dashed (matched by name) and lists the metrics that changed most. The view is kept in the address (`#panels=stock:food,price:food&towns=Granary,Oasis&view=0-48`), so it can be bookmarked. Everything is read from the run's own data, so any profile, config, town set or item set works. For an older event log: `./gradlew productionViewer -Dbusinesscraft.productionSim.events=<production-events-*.csv>` writes the page beside it (the two headless-only checks and the `perf.*` numbers are not in a log, so that page lacks them). Sources: `common/src/showcase/resources/production-viewer/` (CSS and JS modules, inlined by `ProductionHtmlViewer`; data from `ProductionViewerData`); the JS has node tests in `common/src/test/js/`, run by `ProductionViewerJsTest` when node is installed.

Workflow: run, read the report and its warnings, fix one finding in its own PR, update the baselines and post `production-baseline-compare.md` (or a `productionSimCompare` table) on the PR; a behaviour item becomes a hard check once its expected answer is agreed.

Code: `ShowcaseProductionLayout`, `ShowcaseProductionWorld` (driven from `ShowcasePlayServer`), `ProductionTimeScale`, `ProductionReport`, `ProductionViewerData`, `ProductionHtmlViewer`, `ReportInsights`, `ProductionMetrics`, `ResearchReason`, `ProductionEventLog` (showcase sourceSet) and `ProductionSimulation`, `ProductionSimSuite`, `ProductionSimTasks`, `SimPlayers`, `SimReload`, `SimOverrides` (test sourceSet).
