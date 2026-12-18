# BusinessCraft economy lab

Run these commands from the repository root in Bash with Java 17. They use the local game code and JUnit. No model, API key or paid service is involved. Add `--offline` when Gradle dependencies are cached.

## During development

```bash
python3 tools/verify-economy.py --quick
python3 tools/verify-economy.py
python3 tools/verify-economy.py --tests '*ProductionSimulationTest'
```

The quick command selects configuration, economy, contract, production, town component and visitor tests, excluding the long isolated-town pace test. The second runs all common tests. Both print one summary and at most five failures. Read `common/build/verification/result.json` for test names, XML paths and the exact Gradle invocation. Full output is in `gradle.log`. The task entry points are skipped in the regular suite.

JUnit discovers config keys from the real writer and checks malformed values, fallback isolation and boolean changes. Bundled recipes and need tiers get amount and cycle probes at four populations. Each upgrade gets research checks for missing inputs, payment, completion and repeat limits. The tests flag new types or costs that need a fixture. Adding a setting cannot tell the runner what gameplay outcome its author intended. Add an assertion for that rule.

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

Each served origin has one seat every two simulated minutes. Travel follows a rectangular grid at six blocks per second plus arrival dwell. The model uses naturally produced tourists, the distance cap, visit buffer, actual arrival rewards and a separate treasury ledger entry. It reconciles departures, in-flight counts, recorded visits, distance and town stock. The service schedule and trips stay in memory during the town reload. Freight uses the game's contract delivery rules independently of passenger lines.

Runs default to two production hours at 20× with seed 29. The headless clock advances all millisecond timers together, including bid scans, delays, auctions and relisting. Tick-based sampling and AI decisions can still differ at accelerated speeds. Repeat important results with `-Dlab.scale=1` and longer horizons. The live production showcase has its own timing path.

## Explore and tune

```bash
./gradlew :common:economyLab -Dlab.name=labour -Dlab.probe=production.labourReservePercent
./gradlew :common:economyLab -Dlab.name=sensitivity '-Dlab.probe=economy.*' \
  -Dlab.worlds=120-direct -Dlab.hours=1
./gradlew :common:economyLab -Dlab.name=reserves -Dlab.seeds=29,41 -Dlab.holdout=97,101 \
  -Dlab.grid=economy.reserveBuyHours=24,48/economy.reserveSellHours=72,120
```

Use real TOML keys. Choose one of the following modes.

* `lab.probe` tries one number at a time, roughly a quarter either side of its default. It skips invalid neighbours and settings that would silently change another value. Use a key, a section wildcard, or a quoted `*` for all supported sections.
* `lab.grid` tries a cross product of up to 128 combinations. Each axis is a list of values, separated from other axes by a slash. The lab rejects invalid, unknown, duplicate or clamped settings. It always adds the control if absent.

Both modes cover numeric settings under economy, production, contracts, research and tourists. Explicit seeds are comma-separated. Keep holdout seeds separate from training. Budget one simulation for each combination of candidate, world and training seed, plus the control and winning candidate on every holdout case if a candidate qualifies.

The example objective rewards the fraction of listings delivered by the end of the run and subtracts material stalls, wasted research and mean time at the money cap. Higher scores win. Change the objective with signed weights, for example `-Dlab.weights=delivery_share=1,stalls.material_share=-2`. Use stable keys present in every run's metrics CSV. Scores are raw weighted sums. Short experiments penalise deliveries still travelling when the simulation stops.

A candidate must improve the mean score and retain at least 95% of total and minimum town population and 90% of deliveries **in every matched case**. The winner repeats against fresh defaults on holdout seed 97 unless overridden. Both sides of this final comparison always run at **1×**, even after accelerated training. A tie, failed guard or failed holdout keeps the defaults. A broken accounting or reload check fails the task.

## Read the evidence

Look under `common/build/economy-lab/` or its `lab.name` subdirectory. A name reuses that experiment's summary files. Individual event logs can be large.

* `summary.txt` shows the decision and per-world control means. `experiment.txt` records settings.
* `ranking.csv` shows scores and safety. `trials.csv` links each world and seed to its report, event log directory, metrics and HTML viewer.
* `replay.txt` contains a focused command when a simulation fails. It reruns the case with its controls in a separate experiment called replay.
* `suggested.toml` is created only after a validated improvement. Review the keys before merging. No server config or bundled defaults are changed.

The separate `./gradlew :common:productionSim` command checks the 300-hour production baseline. The regular common suite checks two hours. Share regressions use two percentage points of absolute tolerance. Do not update baselines to clear unexplained drift.

## Verify physical rail travel

```bash
bash tools/showcase-play.sh verify-rail forge
bash tools/showcase-play.sh verify-rail fabric
```

This starts a loopback-only dedicated server in a fresh directory under `common/build/rail-check.*`, using the showcase template. It places the four-town tour, stations, rails and scripted minecarts. Each segment must carry the same tourist from departure to arrival and record a new visit with positive distance after the passenger disappears. The command times out after 180 seconds of ride observation, stops its server and retains logs and the save. This seeded tour validates actual entity travel. Use the headless cases for balance comparisons.
