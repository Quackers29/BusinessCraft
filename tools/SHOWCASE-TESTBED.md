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
bash tools/showcase-play.sh start --production   # production world (Starterton, Farmstead, Highmark, Hungerford) and the event log
bash tools/showcase-play.sh client           # open a dev client on the running server (or `./gradlew runClient`, then join the printed address)
bash tools/showcase-play.sh status           # running? loader, port, join addresses, logs
bash tools/showcase-play.sh stop             # save the world, stop the server and any dev client it opened
```

`start` resolves the dev server and client commands with Gradle (daemon reused locally), copies the superflat template to `<loader>/run-play-server/world`, boots a dedicated dev server (`online-mode=false`, view distance 10), waits for `Done (` and the world-build marker (`showcase-play-ready.json`), then prints the join address and leaves the server running. With `--client` (or the `client` subcommand) it also opens one visible client (`<loader>/run-play-client`, render distance 12, 144 FPS, `pauseOnLostFocus:false`, `skipMultiplayerWarning:true`, 1280x720) connected with `--quickPlayMultiplayer`. Warm Gradle: about 30 s. A client needs a display (never xvfb: it would die with the script). `BC_PLAY_NAME` sets the dev client's player name, `BC_PLAY_PORT` the first port to try (default 25565 Forge / 25566 Fabric; the next free port is used if busy).

Join from elsewhere: `localhost:<port>` (WSL2 forwards it to Windows), or the LAN address `status` prints. Port 25565 (Forge) or 25566 (Fabric), the next free one when busy. Minecraft 1.20.1, offline mode, any username, BusinessCraft for that loader installed.

The pid/start-time record lives in `showcase-output/play-session.env`. `stop` signals only those pids (start time must match, so a reused pid is never touched), is safe to repeat, and leaves a client you started yourself alone. Logs: `showcase-output/<timestamp>_play_<loader>/logs`.

`--production` builds the production world described below and turns the event log on for that process only. It sets `-Dbusinesscraft.debug.productionEventLog` and writes the CSV into `showcase-output/<run>/production/`. Start and stop print that path. The dedicated server log line is `Production event log: <path>`. A headless run of the same four towns and the same seed, without a server, is `./gradlew productionSim` (output `common/build/production-sim/`) or the shorter case inside `./gradlew test`. The live world still rolls a biome kit at the platform; the headless run fixes Farming Village and then applies `ShowcaseProductionSeed`.

### What the world holds

Four towns from `ShowcasePlayLayout`: Oakvale (0,0), Hillcrest (0,-120), Rivertown (0,-240), Pinewood (150,-120), at least 100 apart. You spawn south of Oakvale facing the Town Centre.

- Town Centres: stocked resources, visit history, payment-board rewards, tourist capacity, open auctions (Pinewood diamonds, Hillcrest coal, Oakvale bread) and one completed trade.
- Oakvale ticket machines: SPECIFIC (on the rail line), AUTO (learned routes 5:3, radius 5, spread 4), ANY, and one switched off (dark lamp). Hillcrest, Rivertown and Pinewood each have a line platform.
- Rail line: carts wait at each departure stop, tourists board, a scripted dispatcher drives them 113 blocks north to the next town, then resets. Carts are driven by `ShowcasePlayServer.dispatch`, not redstone.
- Five named tourists by the spawn, a chest with the Conductor's Clipboard and a guide book, 13 signs. Noon, no daylight or weather cycle.

Code: `ShowcasePlayServer` (build and dispatcher), `ShowcasePlayLayout` (plan, unit tested). It is selected with `-PmpSmoke=play` and hooked from `MultiplayerSmokeServer`. It is not part of targeted showcase selection (`showcase-targets.json` ignores it).

### Production world: `start --production`

`bash tools/showcase-play.sh start --production [forge|fabric]` builds a different world for trying the production and research systems. It writes the bundled `businesscraft.toml` into `<loader>/run-play-server/config/` only (your normal config is not touched) with `[production]`, `[research]` and `[contracts]` enabled, `general.defaultBorderRadius` set to 10, and both `speedMultiplier` pace dials at 20 (the bundled timings take many in-game days), then boots with `-PmpSmoke=play-production`. Contracts only auto-list and auto-bid while `contracts.enabled` is on; the bundled file leaves it off, which is why a production world used to sit with an empty contract board even when a town was over 80% stock. The same start also copies the bundled `items.csv`, `productions.csv`, `upgrades.csv`, `biomes.csv` and `tourist_trades.csv` over whatever is already in that server's `config/businesscraft/` folder. The game itself never replaces an existing CSV, and a folder created by an older build still has the generated defaults: biomes columns in a different order (so `food:140` is read as an upgrade node) and an upgrades file with no `farming_advanced`. A plain `start` removes the production toml again, so the default tour world is unchanged. The copied CSVs stay. A run directory whose CSVs have an older header loads nothing from them; delete those files to get the current defaults. Everything else (server only by default, `--client`, ports, `status`, `stop`) works as above.

Four towns on a 20-block square, each with a sign 3 east and 6 south of its Town Centre (inside the 10-block border). Placement requires `defaultBorderRadius` plus the existing town's border bonus. The bundled `defaultBorderRadius` is 10 and this run sets 10 too, so the required gap is 20 and the circles meet without overlapping. Stock is set as a percentage of each town's storage cap and upgrades are unlocked through the normal APIs, so the numbers follow `upgrades.csv` and `[production]` `minStockPercent` / `excessStockPercent`. A town over the excess level lists a sell contract on its own; a town under the minimum bids if it has the emeralds. Open the Resources tab to see stock, rates and happiness, and the contract board for the auctions. The server logs `PRODUCTION_STATUS contracts=<n>` once a minute.

| Town | Position | State | What it shows |
|---|---|---|---|
| Starterton | (0, 0) | Biome starting kit only | The kit's upgrades and stock for the biome (random variant), nothing seeded. Food and money tick with the starting recipes; research AI picks cheap upgrades |
| Farmstead | (20, 0) | Farming plus wood | Food, wood and money stocked at or above the min stock level, work units banked. Farming, woodcutting, sawmill and taxes all run; planks and food climb. Food and wood are over the excess level, so this town lists sell contracts |
| Highmark | (0, -20) | Mid-game | Many upgrades (higher farming and cap levels, research, tourism, work units), larger storage, high stock. The research AI keeps starting new upgrades (see the research bar) |
| Hungerford | (20, -20) | Starving | Food about 6% of cap, farming and woodcutting stopped, wood below the min level. Happiness drops to the 50 base, the sawmill (`wood:>min`) never runs, population growth stays blocked. Food is under the minimum, so this town bids when it can pay |

The server logs one `PRODUCTION_TOWN` line per town after the build and a `PRODUCTION_STATUS` line each minute (population, happiness, work units, upgrades, stock/cap per resource, current research). Starterton's biome is random, so its kit changes between runs. The build fails (`PLAY_FAILED`) if the config flags are off or a town spec names an unknown node, recipe or resource.

Code: `ShowcaseProductionLayout` (plan, unit tested in `ShowcaseProductionLayoutTest`) and `ShowcaseProductionWorld` (seeding), driven from `ShowcasePlayServer`.
