# BusinessCraft economy lab

Run these commands from the repository root in Bash with Java 17. They use the local game code and JUnit. No model, API key or paid service is involved. Add `--offline` when Gradle dependencies are cached.

## During development

```bash
python3 tools/verify-economy.py --quick
python3 tools/verify-economy.py --diagnose
./bc-test explain
./bc-test explain economy.payoutReferenceBlocks
python3 tools/verify-economy.py --changed
python3 tools/verify-economy.py --changed HEAD~1
python3 tools/verify-economy.py --probe economy.payoutReferenceBlocks
python3 tools/verify-economy.py --mutations
python3 tools/verify-economy.py
python3 tools/verify-economy.py --deep
python3 tools/verify-economy.py --tests '*ProductionSimulationTest'
```

The quick command selects configuration, economy, contract, production, town component and visitor tests, excluding the long isolated-town pace test. With no mode selected the runner runs all common tests. Read `common/build/verification/result.json` for test names, XML paths and the exact Gradle invocation. Full output is in `gradle.log`. The task entry points are skipped in the regular suite.

Use `--changed` for a fast selection based on the working tree compared to HEAD, or pass a commit or branch. This includes staged and untracked files. It follows Java type names through test helpers, adds broader tests for CSV changes and falls back to all common tests for unfamiliar edits. Review `common/build/verification/selection.json` to see why. Selection is a heuristic and can miss indirect behaviour. Changes to loaders need separate verification.

Use `--diagnose` during content development. It discovers saved keys and runs generated config and bundled data checks plus small paired scenarios. The two sides share explicit conditions and vary one setting. The fixtures are examples of behaviour, independent of the balance you want to ship. Use `--probe section.key` to add matched controls and isolated numeric neighbours in the two short training worlds. The probe prints scenario results, skips adoption decisions and stores world evidence under `common/build/economy-lab/probe-key/`. Select an eligible key from the inventory.

Both prototype modes omit three provisional tests for minimum timings and starter storage. They remain in the regular and deep suites. Diagnostic and single-key runs write the following files under `common/build/verification/prototype/`. Deep runs use `common/build/verification/config/` and retain the last deep verdict in `common/build/verification/deep.json`. Run one verifier at a time since Gradle and the runner share output paths.

* `settings.csv` lists the config type, default, reader check, valid independent neighbours and exclusions. Automatic search currently tries positive neighbours. A zero setting can still have a focused test.
* `matrix.json` holds the ordered settings and completed rows. Each position selects the default (`0`), up to two discovered alternatives (`1`, `2`) or a malformed input (`x`). The generator covers every pair of these choices across different keys. Each row checks a clean patch, the mixed patch and a reload of the expected result. The Python verifier independently checks the key inventory, row shapes and every pair. These are input combinations. An ordered bound may adjust the saved result.
* `scenarios.csv` lists the exact inputs and observations. For a new behaviour, register a pair in `SettingScenarios.all()`. Use `ComponentInput` if the fixture supplies a config value to a component itself. The scenario checks both expected results, including pairs that should remain equal.
* `coverage.csv` combines these observations by key. World effects come from the selected key in a probe or every eligible key in a deep run. Candidate numbers link to `ranking.csv` and `impact.csv`. An unresolved key has no observed change in these tests. A key can have both a world and a focused effect. The status reports the strongest evidence and the individual columns retain both.

Read `matrix.noAlternative` and `coverage.withoutScenario` in `common/build/verification/result.json` for gaps. Run `./bc-test lab --diagnose --offline` to regenerate them. A new key of a supported type is picked up by the writer automatically. Add samples for new types and specify intentional interactions in [ConfigInteractionTest](../common/src/test/java/com/quackers29/businesscraft/config/ConfigInteractionTest.java). A failure reports its phase, affected key, reduced input patch and original row codes. The reducer drops inputs only while the same violation persists. The generated pairs cover the loader and save boundary. They do not establish a gameplay effect or exhaust higher-order interactions.

[SettingInteractionTest](../common/src/test/java/com/quackers29/businesscraft/debug/production/SettingInteractionTest.java) takes every focused pair and varies one other setting in a simulated section. It tries known scenario inputs, numeric neighbours, toggles and other typed alternatives until both sides load with exactly that change. Setup values stay fixed unless a measure opts into `VariableConditions`. Each changed pair repeats in reverse order. The original pair runs again at the end. A different response on replay fails verification. A skipped trial carries a reason.

Read `./bc-test explain` for effects with no focused test, then `./bc-test explain section.key` to see examples. These commands use `common/build/verification/settings-index.json`, an atomic snapshot from the last passing verification, diagnosis, probe or deep run. Check the displayed source revision and run. A later failed run leaves the previous snapshot intact. Full measurements live in `interactions.json` for the selected mode. The checker matches controls against `scenarios.csv`, accounts for every candidate and writes changed responses to `effects.csv`. A shift moves both results equally. An interaction changes their difference. Comparisons tolerate absolute differences up to 1e-6 or relative differences up to 1e-9. Treat the observations as suggestions for independent checks. Unchanged results apply only to the chosen inputs and measurements.

To add an independent check from a finding, use `scenario.varyCondition(name, key, new Sample(value, expected))` for a declared variable condition. It keeps the first input and its expectation as the control and reuses the setup and measurement. For example, the four-hour stock target at ten food per real minute must halve from 40 to 20 when the day shortens from 28,800 to 14,400 ticks. The `FixedDay` fault freezes this clock. Keep unrelated fixtures fixed and rerun diagnosis to expose further dependencies.

Use `--mutations` to validate the tests themselves. It runs an unmodified control and recompiles one altered class at a time under `common/build/economy-mutations/`. Each altered class is visible to one test worker. Expected failures appear in the Gradle log. Check the overall exit status and `common/build/verification/mutations.json` for the verdict. A surviving fault, wrong assertion, changed test list or invalid source replacement needs investigation. Add cases in `tools/economy-mutations.gradle`. This measures detection of the selected faults only.

The Python helper tests run with diagnosis, changed-file selection, common verification and deep runs. Run `python3 -m unittest discover -s tools -p 'test_economy*.py'` after editing them.

Use `--deep` to run all common tests plus the automatic numeric probes. Training compares a clustered rail line and a fully connected network over one production hour on seed 29. Any finalist and the defaults then run for four hours at normal speed on seeds 97 and 101 across four layouts, including disconnected and sparse worlds. Results land in `common/build/economy-lab/verification`. These checks take longer. Review suggested changes over longer horizons before adopting them.

A passing test run can still reject a tuning change. The last lines of `--deep` show the finalist, the decision and up to two failed checks. The JSON verdict includes every failed holdout check under `lab.violations`.

JUnit discovers config keys from the real writer and checks malformed values, fallback isolation and boolean changes. Bundled recipes and need tiers get amount and cycle probes at four populations. Each upgrade gets research checks for missing inputs, payment, completion and repeat limits. The tests distinguish consumed items from population, happiness, active tourists, visits and travel distance. They also check that a failed attempt leaves every input untouched. Adding a setting cannot tell the runner what gameplay outcome its author intended. Add an assertion for that rule.

## Inspect content and change dependencies

```bash
python3 tools/verify-economy.py --catalog
python3 tools/economy_graph.py --start 'standard@*' --why resource:tools
python3 tools/economy_graph.py --start 'standard@*' --why resource:tools --disable run:recipe:sawmill --no-imports
python3 tools/economy_graph.py --risks --limit 5
cp common/build/verification/prototype/catalog.json common/build/before.json
# After editing content or replacing the adapter, regenerate the snapshot.
python3 tools/verify-economy.py --catalog
python3 tools/economy_graph.py --against common/build/before.json
```

`--catalog`, `--diagnose` and `--probe` refresh the prototype snapshot. For a deep run pass `--input common/build/verification/config/catalog.json`. Queries use local Python only. Use `--json` for structured output, `--remove FACT` to withdraw a starting fact or `--assume FACT` to supply one. These experiments leave the game and its config untouched. `--risks` counts start and fact pairs affected by single rule removals, including internal unlocks. `--against` reports direct edits and access or chosen-provider changes across shared starts.

The [snapshot contract](testlab/README.md) distinguishes local, conditional, externally supplied and blocked dependencies. `paths.csv` records one row per start and fact, alternative providers, direct guards and cycle membership. Starts use applied kits with production and research enabled, one sample per biome selector. Wildcards use plains and tags use the first matching headless biome in sorted order. Positive recipe modifiers are potential unlocks. A reference price suggests possible supply from outside. The graph cannot guarantee a seller, delivery, guard satisfaction or affordable production. Tourist offers are player-facing metadata.

`transactions.json` records generated checks. Unsupported recipes carry a reason. These cases exercise the transaction independently of the unlock path and timing.

* Unguarded conversions use disjoint stocks with positive integer amounts up to six digits, including labour. Tests grant the recipe, bypass allocation and advance the final step with exact funding and each input one unit short. They check readiness, stock changes and codec reloads.
* Need tests sample a population above the exemption threshold in multiples of 100. Supported tiers use distinct registered items with whole charges at that population. Tests cover exemption at the threshold, exact payment and reload for each tier, fallback with higher tiers one item short, and the shortage status when no tier is affordable. They do not measure long-term starvation or happiness.

`--probe` and `--deep` also write `observed.csv`. Each row lists possible starting states by path type, actual control runs with at least one completion, a sample metrics path relative to the experiment and the isolated transaction count. Need tiers share a completion ID. No control observations are attributed to a particular kit. See `observations` in the verdict for unseen IDs, discrepancies, IDs without either kind of execution evidence and a short list of controls covering the observed IDs. No worlds are removed from the suite. Only use evidence for the mode that wrote the passing verdict.

## Compare networks

```bash
./gradlew :common:economyLab
./gradlew :common:economyLab -Dlab.name=distance -Dlab.hours=4 -Dlab.seeds=29,41 \
  -Dlab.worlds=26-none,26-direct,26c-local,26c-direct,120-none,120-hub,120-direct,300-direct
```

Each case creates twelve kit-only towns, uses the real production, research, contract and market systems and reloads the economy through its save codecs halfway through. Towns stay in the same order with the same identities. Spacing is in blocks. Adding `c` separates the right half of the grid by another ten spacings. Compare networks at the same spacing to isolate passenger access.

| Network | Passenger service |
| --- | --- |
| none | No departures. Freight contracts still run. |
| local | Each half of the map has its own routes. |
| hub | Spokes serve the first town. The hub rotates through spokes. |
| direct | Each origin rotates through every other town. |
| chain | One directed path crosses all twelve towns, reversing direction in alternate columns. |
| islands | Two six-town lines. The crossing between the halves is absent. |
| bypass | One nine-town line. Three towns in the last column have no train service. |
| columns | Four separate three-town lines. |

Each served origin has one seat every two simulated minutes. Travel follows a rectangular grid at six blocks per second plus arrival dwell. The model uses naturally produced tourists, the distance cap, visit buffer, actual arrival rewards and a separate treasury ledger entry. It reconciles departures, in-flight counts, recorded visits, distance and town stock. The service schedule and trips stay in memory during the town reload. Freight uses the game's contract delivery rules independently of passenger lines.

Chain, islands, bypass and columns share their town positions and directed routes with the live rail tests. The headless trip uses the track length between stops seven blocks inside each town. A live tourist also moves while boarding. Allow for differences in measured distance, spawn timing and individual fares. A stop that terminates a line receives passengers but has no departures.

Runs default to two production hours at 20× with seed 29. The headless clock advances all millisecond timers together, including bid scans, delays, auctions and relisting. Tick-based sampling and AI decisions can still differ at accelerated speeds. Repeat important results with `-Dlab.scale=1` and longer horizons. The live production showcase has its own timing path.

## Explore and tune

```bash
./gradlew :common:economyLab -Dlab.name=labour -Dlab.probe=production.labourReservePercent
./gradlew :common:economyLab -Dlab.name=sensitivity '-Dlab.probe=economy.*' \
  -Dlab.worlds=120-direct -Dlab.hours=1
./gradlew :common:economyLab -Dlab.name=reserves -Dlab.seeds=29,41 -Dlab.holdout=97,101 \
  -Dlab.holdoutHours=4 -Dlab.holdoutWorlds=26-none,26c-chain,120-direct,300-direct \
  -Dlab.grid=economy.reserveBuyHours=24,48/economy.reserveSellHours=72,120
```

Use real TOML keys. Choose one of the following modes.

* `lab.probe` tries one number at a time, roughly a quarter either side of its default. It skips invalid neighbours and settings that would silently change another value. Use a key, a section wildcard, or a quoted `*` for all supported sections.
* `lab.grid` tries a cross product of up to 128 combinations. Each axis is a list of values, separated from other axes by a slash. The lab rejects invalid, unknown, duplicate or clamped settings. It always adds the control if absent.

Both modes cover numeric settings under economy, production, contracts, research and tourists. Explicit seeds are comma-separated. Keep holdout seeds separate from training. Budget one simulation for each combination of candidate, world and training seed, plus the control and winning candidate on every holdout case if a candidate qualifies. Unless specified, `lab.holdoutHours` and `lab.holdoutWorlds` inherit the training duration and layouts. Every comparison within a phase uses the same duration and layouts for both sides.

An unchanged result applies only to the scenarios tested. Scheduled trains bypass learned route choice, so check `PlatformLearnedRoutesTest` for distance bias. The linear fare curve ignores the power curve's reference settings. To exercise those settings together, try the following experiment.

```bash
./gradlew :common:economyLab -Dlab.name=fares -Dlab.worlds=300-direct \
  -Dlab.grid=economy.payoutCurveExponent=2/economy.payoutReferenceBlocks=750,1000,1250 \
  -Dlab.weights=transit.treasury=1
```

This example deliberately maximises tourism income to reveal sensitivity. A higher treasury balance alone says little about overall game balance.

The example objective rewards the fraction of listings delivered by the end of the run and subtracts material stalls, wasted research and mean time at the money cap. Higher scores win. Change the objective with signed weights, for example `-Dlab.weights=delivery_share=1,stalls.material_share=-2`. Use stable keys present in every run's metrics CSV. Scores are raw weighted sums. Short experiments penalise deliveries still travelling when the simulation stops.

A candidate must improve the mean score and retain at least 95% of total and minimum town population and 90% of deliveries **in every matched case**. The winner repeats against fresh defaults on holdout seed 97 unless overridden. Both sides of this final comparison always run at **1×**, even after accelerated training. A tie, failed guard or failed holdout keeps the defaults. A broken accounting or reload check fails the task.

## Read the evidence

Look under `common/build/economy-lab/` or its `lab.name` subdirectory. A name reuses that experiment's summary files. Individual event logs can be large.

* `summary.txt` shows the decision and per-world control means. `experiment.txt` records settings.
* `ranking.csv` shows scores, safety, affected cases and the number of changed gameplay metrics. `impact.csv` compares each changed metric to matched controls, including mean and range of paired differences. An absent metric is listed as appearing or disappearing. Unchanged results apply only to these cases. An untested gameplay path or a short time horizon can mask an effect.
* `trials.csv` lists individual guard violations and links each world and seed to its report. Multi-candidate searches default to `-Dlab.evidence=compact`, which computes the same checks and metrics in memory and writes only a small verdict and metrics CSV per case. Repeating a compact run replaces those two files. Change `lab.name` to keep a separate experiment. Use `-Dlab.evidence=full` to retain event logs, time series, contracts, summaries and the HTML viewer. Full evidence is the default for a single control.
* `replay.txt` contains a focused command when a simulation fails. It reruns the case with its controls in a separate experiment called replay.
* `suggested.toml` is created only after a validated improvement. Review the keys before merging. No server config or bundled defaults are changed.

The separate `./gradlew :common:productionSim` command checks the 300-hour production baseline. The regular common suite checks two hours. Share regressions use two percentage points of absolute tolerance. Do not update baselines to clear unexplained drift.

## Verify physical rail travel

```bash
bash tools/showcase-play.sh verify-rail forge
bash tools/showcase-play.sh verify-rail fabric
bash tools/showcase-play.sh verify-network forge 26c-chain
bash tools/showcase-play.sh verify-network fabric 26c-islands
bash tools/showcase-play.sh verify-network forge 120-columns
bash tools/showcase-play.sh verify-network fabric 26c-bypass
```

`verify-rail` starts a loopback-only dedicated server in a fresh directory under `common/build/rail-check.*`, using the showcase template. It places the four-town tour, stations, rails and scripted minecarts. Each segment must carry the same tourist from departure to arrival and record a new visit with positive distance after the passenger disappears. The command times out after 180 seconds of ride observation, stops its server and retains logs and the save. This seeded tour validates actual entity travel. Use the headless cases for balance comparisons.

`verify-network` uses a fresh production world with the twelve starting kits. It accepts the four physical layouts above, spacing 26–300, and a maximum of 600 blocks between connected towns. The default is `120-chain`. Before building the towns it constructs two unspawned tourists to verify disabled and two-minute expiry settings against the loader registries. It restores the original config immediately. It keeps the platform areas and tracks ticking, waits for actual tourist boarding, checks each passenger through arrival, and requires freight delivery and completed research within 240 seconds after setup. The server shuts down and the launcher checks the final accounting report. Each scheduled link must record exactly one passenger, with no visits on disconnected routes. The event log includes origin IDs, batched rider counts, measured distances, fares and actual credits to treasury. Inspect the printed run directory's `production` subdirectory if any check fails.

## Rail calibration

[The runner](verify-rail-calibration.sh) starts dedicated servers and headless simulations. It uses the lab's shared layouts. The physical smoke above separately checks freight and research. Run Gradle jobs sequentially across worktrees that share Loom caches.

```bash
# These reader tests also run under ./bc-test verify.
python3 -m unittest discover -s tools -p 'test_rail_calibration.py'
CAL_RUN_LABEL=trip01 CAL_TARGET_LINK='0>4' bash tools/verify-rail-calibration.sh forge single-link 120-chain --offline
bash tools/verify-rail-calibration.sh compare control 120-chain --offline
bash tools/verify-rail-calibration.sh compare disconnect-restore 120-chain --offline
# Eight live runs, two repeats per loader for each inbound cart policy.
CAL_TICKS=1800 CAL_MIN_TRIPS=1 bash tools/verify-rail-calibration.sh paired-bounce 120-chain --offline
# Three policies, two repeats per loader
CAL_TICKS=1800 CAL_MIN_TRIPS=1 bash tools/verify-rail-calibration.sh protect-pair 120-chain --offline
# One headless run and both live loaders on the same scheduled interval
bash tools/verify-rail-calibration.sh scheduled-compare control 120-chain --offline
```

- `headless`, `forge` and `fabric` each run one source. `both` runs both loaders. `compare` adds headless. Each `compare` invocation runs once per source.
- `paired-bounce` runs `hold` and `remove-empty` separately and writes a strict comparison per policy. To isolate a single live case, set `CAL_INBOUND_CART` and `CAL_DEPART_DELAY_TICKS` (default 20) before a loader command. A delay before departure differs from a scheduled interval between trains.
- Each attempt gets a unique directory in `common/build/rail-calibration/runs/` containing `metadata.json` and, once extracted, `calibration.jsonl`. A label helps find a run. Keep the actual command and environment overrides, including target, window and delays. Retain failed attempts. Timestamped comparison reports live one level above the runs.

To replay without a server, set `FORGE_TRACE` and `FABRIC_TRACE` to the respective JSONL paths. Repeat a source flag for each independent repeat.

```bash
python3 tools/rail_calibration.py check "$FORGE_TRACE"
python3 tools/rail_calibration.py compare --strict --forge "$FORGE_TRACE" --fabric "$FABRIC_TRACE"
bash tools/verify-rail-calibration.sh fault bad-vid "$FORGE_TRACE"
```

The reader returns 0 for pass, 1 for failure and 3 for inconclusive evidence. The fault wrapper expects failure for `dup-fare`, `drop-fare`, `bad-vid`, `bad-board-link` and `bad-riding-subtotal`, and inconclusive for `no-board`, `no-dismount`, `no-depart` and `no-cart-arrive`. It succeeds when the injected fault is caught.

**Interpreting the evidence.** Version 2 separates departure, cart arrival and actual dismount. An exit can follow acceptance within the same tick. Version 1 traces remain readable but lack that distinction. For re-boarding, count accepted riders separately from total re-board events. Join an incoming rider's exit to the next boarding by vehicle and tick. Verify the new rider actually departed on the vehicle before crediting a ride. The distance breakdown groups samples by the vehicle state at sample time.

`protect-inbound` removes the terminating showcase cart during dismount. `scheduled-compare` defaults to that policy with 600 ticks between departures and a 2,400-tick window. It uses strict comparison. A mismatch in cadence, time scale, window duration or offered slots per route makes the scheduled runs ineligible even if individual checks pass.

**Clock convention.** One game tick is 50 ms of game time. Multiply by `timeScale` for economy time. The reader uses live ticks and headless economy timestamps, including for legacy traces. Rates count settled outcomes per economy hour of service. `window_ticks` excludes `drain_ticks`. Elapsed ticks and real wall time are separate. At 20× speed a 2,400-tick window is 2,400 economy seconds, so 33 paid passengers yield 49.5 per economy hour. For completed v2 trips the checker reports `mean_wait_sim_s` (final boarding to departure), `mean_ride_sim_s` (departure to cart arrival) and `mean_dwell_sim_s` (cart arrival to acceptance). Physical trips use these three observed durations. For virtual `timing_kind=scheduled_v1`, the reporter records the planned ride and dwell budgets and separately reports the delay until the next simulation step (`mean_step_delay_sim_s`). The checker independently computes ride duration from track length and speed, checks the dwell budget and rejects arrivals before the due time. Including any step delay, the components sum to the final-leg journey apart from rounding. Earlier headless traces recorded motion and dwell at a single callback, so their totals are readable but their components are unknown. `mean_prior_sim_s` is the time from first boarding to the final boarding. It includes any earlier transfer or bounce. Time spent waiting **before** first boarding is unobserved. The corresponding `_ticks` fields use actual live ticks or headless equivalents at the declared scale. Inspect `timed_riders`, `accepted_after_window` and `unfinished` before comparing means. Older v1 traces leave unavailable components null. An absent clock or vehicle identity on a physical v2 leg cannot certify its duration. Duplicate events and impossible time order fail. See the [next assignment](../TESTING_PLAN.md#next-major-assignment-for-another-ai).
