# Contract verification

Run from the repository root in Bash or WSL. The JVM suite uses Java 17. Add `--offline` for cached Gradle dependencies. A second common runner in this checkout exits 3 with `BUSY` before touching the current result. Direct Gradle and live tools do not take this lock. Run those sequentially.

```bash
./bc-test fast
./bc-test verify
./bc-test stateful
./bc-test stateful --scenario all --seed 29 --steps 500
./bc-test stateful --scenario tourism
./bc-test replay common/build/refund.json
./bc-test stateful --seed 29 --steps 5000
./bc-test stateful --steps 10000
./bc-test world both
```

`fast` runs the change selector with all stateful campaigns. `verify` runs the common suite, excluding tests tagged `balance-policy`, plus Python checks and the content report under `common/build/verification/verify/`. It skips parameter search. Use `./bc-test lab` for the full common suite and exploratory tuning. A rejected tuning candidate is a valid outcome.

## Read the smallest evidence first

Read `common/build/verification/result.json` for the current common run. The `walks` entries point to `common/build/verification/<scenario>/<runId>/summary.json`. The runner requires every selected campaign to account for its actions. Every verdict has a fresh ID. The evidence reader checks the common XML fingerprint and tracks both auction and shared inventory under contracts. Transition counts group actions by state before, action and state after. The same state can include a rejected action or an accepted action that left the phase unchanged. The generated action count excludes the separately pinned examples and reducer tests.

Use `./bc-test stateful` for the original contract campaign. `--scenario` accepts `contracts`, `shared-inventory`, `tourism`, `production`, `research` or `all`. `./bc-test replay FILE` looks up the adapter from the trace's `scenario`. The default campaign runs four seeds, 180 steps each. Choose a single signed 64-bit seed or a budget of 1–10,000 steps per seed. If a check fails, retain both `original.json` and `reduced.json` before cleaning the build. Copy the printed replay command or use `./bc-test replay path/to/reduced.json`. For a nonrepeatable failure the runner preserves the entire failing prefix. Reduction has a fixed budget of 96 candidate runs. It keeps the last action and failure rule, with no guarantee of a globally shortest example.

For example, save the following as `common/build/refund.json` and run `./bc-test replay common/build/refund.json`.

```json
{"version":1,"scenario":"contracts","actions":["list:13","b:32","a:39","withdrawA","reload","expire"]}
```

The action vocabulary is local to this adapter. The generator uses distinct positive bid prices for the two towns to keep tie policy separate.

| Action | Meaning |
| --- | --- |
| `list:N` | Move N iron into seller escrow and open an auction. Use 1–1,000 in a fixture with enough stock. |
| `a:N`, `b:N` | Offer an integer total. The suite also attempts invalid, insolvent and stale bids. |
| `withdrawA`, `withdrawB` | Apply town removal cleanup to an open auction. The fixture retains the town object for accounting. |
| `cancel`, `clear` | Cancel an open auction, or clear and reconcile the board including sold cargo. |
| `expire`, `tick` | Expire the current lot then tick the board, or tick without advancing the fixed clock. |
| `assign`, `drop:N` | Script the post-acceptance courier state, then call the real delivery path. Exercise partial, excess, late and duplicate requests. |
| `reload` | Rebuild towns and the board from their NBT using the real codecs and reconstruct the in-transit index. |

The oracle follows one live lot at a time and two buyers at fixed distances. After each action it checks town cash, held funds, settled proceeds, cargo, in-transit units and courier rewards. It treats postage as an explicit sink. It checks the balance of each town as well as the global totals. Inapplicable setup steps may be skipped when shrinking. Invalid drops and bids go through the public board operations.

## Explore and retain witnesses

`./bc-test explore --offline` exercises every adapter. Add `--scenario production --seed 782 --steps 5000` to focus. The action budget applies **to each arm**, per seed. The ordinary long walks and pinned examples remain the merge checks.

- Both arms start each episode with a fresh fixture and the same random seed, using up to 36 actions. The control generates from scratch. The other arm may spend up to a third of that budget replaying a short path to a rarely observed transition from its own previous episodes. It generates the rest from that state.
- `fresh` and `guided` count distinct transitions. `union` counts both arms together, once per distinct transition. Check `controlOnly`, `guidedOnly` and `prefixActions` in the summary. Each adapter defines its own state categories. These figures measure reach, with no inference about rule completeness or bug counts.
- Keep a shortest observed prefix per transition. Greedily select cases covering new transitions per action, then drop redundant cases. Replay each from scratch and compare the entire sequence of transitions. This extra check is reported as `replayActions`, separately from search. There is no guarantee of a globally smallest set.
- Look up a transition in `common/build/verification/<scenario>/<runId>/corpus/index.json`. Run `./bc-test replay path/to/case-1.json --offline`. Promote an important discovery into a pinned regression before cleaning the build. The exploration starts fresh each time to keep comparisons reproducible.

## Several lots for one buyer

`SharedInventoryWalk` sells up to four lots at a time to the same buyer, so their cargo, fees and rewards share one stock, one escrow and one payment board. Each lot keeps its own ledger. Odd lots come from a seller 100 blocks away and even lots from one 250 blocks away, so a fee or reward booked on the wrong contract changes the sums. `./bc-test verify` always runs it. Evidence goes to `common/build/verification/shared-inventory/<run ID>/`.

| Action | Meaning |
| --- | --- |
| `list:L:N` | Put N iron up for auction as lot L. The number fixes the lot's contract ID, price, seller and courier, so shortening a trace leaves the other lots as they were. |
| `sell:L`, `cancel:L` | The buyer wins the auction, or it is cancelled before a sale. |
| `assign:L` | Script the post-acceptance courier state, as in the contract walk. |
| `drop:L:N` | The lot's courier delivers N. Late, excess and repeated deliveries are included. |
| `expire:L` | Close an auction without bids, hand an overdue delivery to the mail, or let the mail arrive. |
| `tick`, `reload`, `clear` | Tick the board, rebuild towns and board from their NBT, or clear and reconcile the board. |

This is the original example, in which incoming iron goes 32, 25, 25, 13, 0. Save it as `common/build/two-lots.json` and replay it. `./bc-test replay common/build/two-lots.json` selects the shared inventory adapter.

```json
{"version":1,"scenario":"shared-inventory","actions":["list:1:20","list:2:12","sell:1","sell:2","assign:1","drop:1:7","reload","assign:2","drop:2:12","expire:1","expire:1","drop:1:13"]}
```

```bash
./gradlew :common:test -PcontractWalk --tests '*SharedInventoryWalkTest.campaign' -Dwalk.replay="$PWD/common/build/two-lots.json"
```

## What a cold restart proves

`./bc-test world forge` or `./bc-test world fabric` uses the local accepted `<loader>/run/eula.txt`, the showcase template, the existing command dumper and three sequential dedicated JVMs. Each loader gets a new loopback-only world under `common/build/verification/restarts/`. The script prints its directory. Inspect the relevant phase log on failure.

1. **Seed** creates two town centres, closes an auction, assigns a courier and delivers 7 of 20 iron. The process shuts down normally.
2. **Resume** recovers the same contract and both town-centre links from disk. It checks stock, escrow and transit, delivers the remaining 13 and rejects a duplicate.
3. **Audit** reloads the completed sale. A late delivery must still fail, escrow and transit must be empty, and the payment board must contain a single correctly attributed reward.

The only cross-process test file apart from the game save is the contract ID. The setup mode pauses ordinary town decisions. The check covers clean shutdown and persistence. It does not claim crash recovery, player inventory transfer, competing claims or arbitrary mods.

## What a chunk unload proves

```bash
bash tools/verify-chunk-unload.sh both --offline     # or forge, fabric
bash tools/verify-chunk-unload.sh forge --hold       # must end as inconclusive
```

A dedicated server without players sells six lots of 20 iron to six towns 2,000 blocks away. The first 7 of each are delivered through the Town Centre's input slot. Then three of the towns lose their chunk while three controls at the same distance keep theirs. The rest arrives while the destination is unloaded, in three ways:

| Case | How the remaining 13 arrive |
| --- | --- |
| `BOARD` | The contract board is told directly. No player can do this. It separates the books from the block. |
| `MAIL` | The courier runs out of time and the mail delivers. |
| `SLOT` | They already lie in the input slot. They must wait there, survive the unload and be delivered after the chunk returns. |

The chunks then load again. Each Town Centre must be a new block entity linked to the same town. Stock, cash, escrow, transit and rewards must match the expected books, for the unloaded towns and the controls alike, and a late delivery must fail.

An unload counts only when Minecraft removed the old block entity and the chunk stayed away until the sale was finished. If that never happens the run is `INCONCLUSIVE` with exit code 3, not a pass. `--hold` keeps the chunks loaded on purpose to show this. Each run keeps its log, world and Git revision under `common/build/verification/chunk-unload/`.

The check does not cover a server killed while a chunk is saving, a player carrying the cargo, or towns making their own decisions, which are paused.

## Tourist payments

`TourismWalk` applies the same framework to tourists from two origins arriving at one town. It drives the real visit buffer, dwell timer, payment board, arrival bonus and town save code. `./bc-test verify` always runs it (as does `fast`), and its evidence goes to `common/build/verification/tourism/<run ID>/` with the same run ID as the contract walk. To run or replay it alone:

```bash
./gradlew :common:test -PcontractWalk --tests '*TourismWalkTest'
./gradlew :common:test -PcontractWalk --tests '*TourismWalkTest.campaign' -Dwalk.replay="$PWD/trace.json"
```

A trace uses `"scenario":"tourism"`. Its vocabulary is:

| Action | Meaning |
| --- | --- |
| `near:N`, `far:N` | One tourist arrives after travelling N blocks, from a town 400 or 1,500 blocks away. Paid distance stops at twice the straight line. |
| `poll`, `wait` | Let 0.4 s or 1 s pass, then let the town look at the batch. A batch is paid after a second without arrivals. |
| `flush` | Pay whatever is waiting now. Repeating it must pay nothing. |
| `stop` | A normal server stop: pay what is waiting, save, load. |
| `crash` | Load the town without paying what was waiting. |
| `bonus:MODE` | Set `tourists.arrivalReward` to `treasury`, `happiness` or `none`. |
| `claim` | A player claims every open fare. A second claim of each must fail. |

Fares (payment board) and the bonus (treasury) are separate ledgers, both worked out in whole blocks and emeralds from the action history.

**What is saved:** open and claimed fares, the treasury with its part emeralds, and arrival totals. **What is not:** tourists who have arrived but whose batch is not yet paid. They live only in memory, so a crash in that window loses their fare. The walk records this as current behaviour. It does not show that a live server crash is safe. Its `stop` calls the payment itself, so the loader's shutdown hook has its own check below.

## What a tourism restart proves

```bash
bash tools/verify-tourism-restart.sh both --offline                    # or forge, fabric
bash tools/verify-tourism-restart.sh both --offline --fault no-flush   # must report CAUGHT
bash tools/verify-tourism-restart.sh both --offline --fault no-hook    # must report CAUGHT
```

Two tourists who travelled 400 blocks arrive together. Each loader gets two new worlds, and each world is booted three times:

| Boot | Control | Shutdown case |
| --- | --- | --- |
| Seed | The batch is paid normally, then the server stops. | The server stops in the tick that accepted both tourists, before anything is paid. |
| Resume, audit | Look at the saved town, watch it for 13 seconds, stop. | The same. |

From the second boot on, both worlds must hold two paid visitors, one open fare of 8 emeralds and 2 extra emeralds in the treasury, under the same town and reward ID, at load, after the watch and at the next shutdown.

**Where the fixture enters.** Two real tourist entities are placed standing at the destination's platform, with their origin and travelled distance filled in. The mod's own platform service does the rest: dwell time, acceptance, batching, payment. The server is stopped with the `stop` command. Nothing in the fixture pays, flushes or writes a file.

**When it counts.** Both loaders call the dev telemetry hook first when stopping, so the log holds the state just before the mod pays. The shutdown case needs two visitors and 800 credited blocks waiting there, no payment, a running platform and no tick since the stop was requested. If a timer or an unload paid first, the run is `INCONCLUSIVE` with exit code 3. The servers only log what they hold. `tools/tourism_restart_evidence.py` has the expected money and compares the boots.

`--fault` breaks a throwaway copy of the code and runs the same check there. `no-flush` empties the mod's stop handler, `no-hook` removes the loader's call to it. The fares are then lost, so the shutdown case must fail while the control passes. Fault runs wait for each other, because two new checkouts building at once can damage Fabric Loom's shared cache. If Loom then reports `Failed to provide intermediate mappings`, one build without `--offline` repairs it.

Logs and provenance are under `common/build/verification/tourism-restarts/<loader>-<id>/<case>/`. Fault runs are in `fault-*` folders next to them, which the evidence report ignores. The check does not cover a crash, a player claiming the fare, a real journey by cart, or towns making their own decisions: production, contracts, trading and research are off.

## Production across interruptions

Run `./bc-test stateful --scenario production --offline`. The [mill](../common/src/test/java/com/quackers29/businesscraft/town/components/ProductionWalk.java) pays half a wood and produces one and a half planks every three seconds. The independent ledger uses whole cycle counts and external transfers. Each action checks stock, both fractional balances, capacity and progress. Missing wood resets partial work. Blocked storage preserves it. Reloads use the full town codec at whole-second boundaries. The fixture excludes labour allocation, contracts in transit and the balance of bundled recipes.

```json
{"version":1,"scenario":"production","actions":["supply","step","fill","step","reload","drain","step","step","reload","withdraw"]}
```

Two tests remove carry or progress from a saved tag before reading it. Both must fail on that reload with different rules. The evidence report lists walk reloads separately from saved content transactions.

## Research and upgrades

Run `./bc-test stateful --scenario research --offline`. The [academy](../common/src/test/java/com/quackers29/businesscraft/town/components/ResearchWalk.java) requires materials and a minimum population to open a school. Storage has three levels, each with higher costs and a longer duration. Every step checks the project, population, both stocks, unlocked levels, cumulative capacity and remaining work. Refusals, a changing population, maximum levels and full town reloads are part of the sequence. Removing the active project from the saved data must fail on reload.

Choices are scripted at idle boundaries. The real upgrade component charges costs, tracks progress and applies effects. This does not measure AI preferences, how player input is handled or whether a server persists the town.

## Production and research on a dedicated server

Run `bash tools/verify-progression-restart.sh both --offline`. Each loader creates a disposable loopback-only world with two real Town Centres. The runner appends its deterministic kit, workshop and store to copies of the bundled CSVs. It uses local EULA acceptance and the same world template as the contract restart.

| Boot | Control | Interrupted |
| --- | --- | --- |
| Seed | Spend 3 of 10 wood, tick for six seconds and gain five storage slots | Make the same purchase and tick for four seconds. Keep half a wood and half a plank in progress, one second of mill work and four of research |
| Resume | Read unchanged balances | Check the saved state before the first work tick. Finish the last two seconds |
| Audit | Both towns have 6 wood, 3 planks, capacity 25 and exactly one completed project | Both original town IDs and Centre links must survive |

The smoke server freezes ordinary town scheduling. [The fixture](../common/src/showcase/java/com/quackers29/businesscraft/client/showcase/ProgressionRestartScenario.java) schedules one real `Town.tick()` per participating town per world tick. It leaves world saving and loading to Minecraft. It scripts the initial purchase and disables contracts, trade, labour allocation and tourism. This covers orderly stops at whole seconds, without a crash, a client or autonomous planning.

[The independent judge](progression_restart_evidence.py) rereads all three logs in `common/build/verification/progression-restarts/<loader>-<id>/`. Exit 0 means pass, 1 failure and 3 incomplete evidence. Both feature cells share this integration result because production and the project spend the same wood. Evidence needs three distinct boots on each loader and matching clean provenance. Recheck a run without launching a server with `python3 tools/progression_restart_evidence.py PATH_TO_RUN`.

## See what the evidence covers

```bash
python3 tools/evidence_report.py              # compact text, and common/build/verification/evidence.json
python3 tools/evidence_report.py --json
python3 tools/test_economy_evidence.py        # checks the reader on synthetic files, no Gradle or Minecraft
```

The reader runs no tests. It shows contracts, tourism, production and research against unit, stateful, codec reload, server restart and multiplayer evidence, with the run, revision, loader and path behind each cell. Only `pass` is green, and it needs evidence that recorded a clean Git revision whose code matches the checkout. Anything else is `unknown`, `stale`, `missing` or `fail`. A balance suggestion is printed on its own line and never changes a cell. The exit code is 1 when a cell is `fail`.

The common runner records the starting Git revision in `result.json` and, for deep runs, `deep.json`. A completed run records `modified: false` only when Git reports the same clean checkout at the start and end, including untracked files. Rerun `./bc-test verify --offline` on a clean checkout to replace older results without provenance. Multiplayer and restart checks keep separate evidence. The tourism restart cell is judged again from the logs of the newest pair of worlds and needs all six boots on each loader.

## Extend the framework

Implement [StatefulWalk.Machine](../common/src/test/java/com/quackers29/businesscraft/testutil/StatefulWalk.java) in a test fixture. Use [WalkCampaign](../common/src/test/java/com/quackers29/businesscraft/testutil/WalkCampaign.java) and emit one `before.operation.after` to its consumer for every action, including rejected actions. Give each attempt fresh state, a controlled clock and a deterministic action vocabulary. Put randomness only in `choose`. Keep expected values independent of the system under test. Call `StatefulWalk.expect` with a stable rule ID. Preserve previous trace semantics or bump the trace version. Show a real failure or inject one, then replay a passing control. Register the scenario and test class in [WALKS](verification_runs.py). `fast`, `verify`, `--scenario all` and replay use this catalogue.
