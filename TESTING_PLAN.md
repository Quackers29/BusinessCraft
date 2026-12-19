# BusinessCraft testing, simulation and automated balancing plan

The goal is to find defects during implementation, replay them cheaply and measure how a change affects different towns and players. Routine runs should need no AI, paid API or human watching a world. Use the [handoff](TESTING_HANDOFF.md) for the latest evidence. Check the checkout, source and actual results before relying on it.

## Priorities

- **Now, before beta.** Protect settlement and persistence across retries, restarts, unloads and competing players. [Isolate same-tick cart reuse and match passenger service](#next-major-assignment-for-another-ai) before using live results for tuning. Other useful work includes stateful production and research checks, claims, reconnects and crash recovery.
- **Next, before a major rewrite or the [planned 1.21.1 port](docs/MULTIVERSION_REFACTOR_PLAN.md).** Capture portable 1.20.1 Forge and Fabric cases for founding, production, upgrades, fares, contracts, platform removal, two clients and restart. Give outcomes stable names and units. Separate intended rules from incidental behaviour and keep loader setup outside the assertions.
- **Later, as mechanics settle.** Expand generated networks, compatibility checks, player strategies, disruptions, recovery and automated balance profiles. Change the order or add new workstreams as discoveries warrant.

### Start a session

1. Read the [current handoff](TESTING_HANDOFF.md). Choose the smallest experiment that answers an open question and establish its baseline using the [command table](#current-entry-points).
2. Demonstrate the gap, implement the check, prove it detects the intended failure and rerun the relevant wider checks. Save a small replayable regression.
3. Replace superseded evidence in the handoff. Aim for **under 50 lines** covering current focus, latest baseline and up to three open findings. Put durable lessons in this plan or regression tests. Leave historical runs in Git and bulky traces under build output.

## Next major assignment for another AI

### Separate station movement from paid travel, then match the service

**Question.** When an incoming passenger leaves, can the next passenger earn distance without the cart making another journey? Reproduce that sequence in a small world, measure the effect on actual payment and establish a reliable passenger service for comparing the simulator with Minecraft. Keep the experiment independent of the current economy design.

**Start with the [handoff](TESTING_HANDOFF.md) and [rail commands](tools/economy-lab.md#rail-calibration).** Work from the integrated testing branch in a separate worktree. Keep the existing `hold` and `remove-empty` cases as regressions. The latter can see an occupied seat again before it checks for emptiness.

1. **Make the evidence trustworthy offline.** In [the reader](tools/rail_calibration.py) and [its tests](tools/test_rail_calibration.py), join each physical cart by vehicle ID to the arriving rider, exit, new rider, departure and destination. Report all re-board events and the subset of accepted riders affected. Include the largest distance change in each group and keep unfinished riders out of payment conclusions. For a completed v2 physical ride require departure, cart arrival, exit, acceptance and batch reconciliation. Preserve the valid exit after acceptance on the same tick. Keep v1 and virtual journeys readable with their own capabilities.
2. **Prove that a control actually stops reuse.** [PlatformTouristService](common/src/main/java/com/quackers29/businesscraft/town/data/PlatformTouristService.java) processes arrivals before boarding. Trace that order through [TouristVehicleManager](common/src/main/java/com/quackers29/businesscraft/service/TouristVehicleManager.java) and [MinecartAdapter](common/src/main/java/com/quackers29/businesscraft/compat/vehicle/MinecartAdapter.java). In a disposable fixture make a terminating cart unavailable to new local riders **before** its seat is offered. Verify the original visitor still settles, the waiting rider boards a genuine outbound cart and an unaffected route stays open. Include a legitimate returning cart that takes another rider. Avoid blanket bans on re-boarding.
3. **Distinguish the harness from gameplay.** Run a short A → B → C trip with a waiting B → C rider. Compare held, removed-when-empty and protected inbound carts. Repeat on a plain minecart outside the scripted arrival hold, with normal and delayed departures. Fix demand, positions, cart availability and service times. If a case never puts a waiting rider beside the incoming cart, report it as inconclusive. Track any scripted placement explicitly.
4. **Measure what changes.** [TouristEntity](common/src/main/java/com/quackers29/businesscraft/entity/TouristEntity.java) samples displacement at intervals. The vehicle at the end of a sample cannot identify all movement inside it. Record transition positions and ticks independently for the diagnostic case. Reconcile total distance, capped credit, fare, treasury bonus and progression. Include a stationary mount and ejection, ordinary moving ride, capped ride and a real trip near a payout threshold. Use [the consequence tests](common/src/test/java/com/quackers29/businesscraft/town/data/BounceDistanceConsequenceTest.java) as numerical controls. Test a fare boundary and an XP boundary separately. Capture raw distance, displayed XP and rank before acceptance alongside the town's capped credit. Compare with the protected case before attributing either gain to boarding.
5. **Match service before comparing rates.** Give [SimTransit](common/src/test/java/com/quackers29/businesscraft/debug/production/SimTransit.java) and [the live adapter](common/src/showcase/java/com/quackers29/businesscraft/client/showcase/RailCalibrationScenario.java) the same versioned departure slots, demand, seats, stop policy and measurement window. Keep ticks, economy time, real time and drain time separate. Count offered, empty, blocked, occupied, completed, unpaid and unfinished trips per link. Start with one route, then `120-chain` and disconnect/restore. Hold back a different topology for validation. Report model drift separately from correctness.

**Acceptance and faults**

- Add cheap saved-trace regressions first. Missing required observations return 3. Contradictions return 1. Drop a departure or cart arrival, corrupt a distance subtotal, and prove a valid transfer and same-tick exit still pass. An interrupted stationary boarding has no completed ride to reconcile.
- Require positive identity and compatible inputs for matched repeats. Reject unknown cleanliness or revision, a mislabeled loader, mismatched policy, delay or window, and duplicate run IDs. Compare different policies only as declared experimental arms. Keep the verdict for each individual run.
- Provide one command for two repeats per condition on both loaders at one clean revision. Show observed exposure, verified prevention and retained normal service. Print a compact per-route result and first divergent rider with a replay command. Keep raw traces in build output.
- Run `./bc-test verify --offline` and both original `verify-network` checks after shared changes. Return commands, evidence paths, unresolved cases and a recommendation in the handoff. Keep any proposed gameplay fix separate from the experiment. Preserve default fares, travel rates and balance baselines.

**Next expansion.** Once the same service can be measured reliably, vary connectivity, spacing and demand independently across `26c-islands`, `26c-bypass` and `120-columns`. Reuse the service description for headless sweeps and select only surprising cases for expensive live confirmation.

## Execution tiers

### Current entry points

Use Bash or WSL from the root with Java 17 and Python 3 for 1.20.1. Run one verification job at a time. Common results share files and concurrent builds in different worktrees can damage the shared Loom cache. Add `--offline` to the common runner when dependencies are cached. See [bc-test](bc-test), the [verification runner](tools/verify-economy.py) and [replay guide](tools/contract-testing.md).

**Before running the release chain**, use a disposable checkout or protect any saves in `forge/run/world` and `fabric/run/world`. The [boot smoke](tools/server-boot-smoke.sh) deletes those development worlds and rewrites server settings.

| Tier | Purpose | Command |
| --- | --- | --- |
| Edit | Select changed tests plus contract walks, widening on unknown files. Aim for 10–20 seconds warm | `./bc-test fast` or `python3 tools/verify-economy.py --changed` |
| Edit | Quick economy suite | `python3 tools/verify-economy.py --quick` |
| Edit | Focus on one affected class | `python3 tools/verify-economy.py --tests '*ProductionSimulationTest'` |
| Edit | Generate and shrink single-lot contract walks | `./bc-test stateful` |
| Edit | Focus on one seed | `./bc-test stateful --seed 29 --steps 5000` |
| Edit | Replay single-lot actions | `./bc-test replay path/to/reduced.json` |
| Merge | Common tests, all three walks, Python checks and content evidence. Excludes provisional balance policy and tuning. Aim for under three minutes | `./bc-test verify` |
| Merge | Inspect evidence by feature and loader without running tests | `python3 tools/evidence_report.py` |
| Release | Local chain including [full CI](tools/ci.sh), builds, baseline, contract restart and physical networks | `./bc-test release` |
| Release | Isolate the contract restart included in the chain | `./bc-test world both` |
| Release | Isolate the 300-hour production baseline included in the chain | `./gradlew :common:productionSim` |
| Release | Separate destination unload check | `bash tools/verify-chunk-unload.sh both` |
| Release | Separate tourism restart check | `bash tools/verify-tourism-restart.sh both` |
| On demand | Inspect settings, bundled data and conditional behaviours | `python3 tools/verify-economy.py --diagnose` |
| On demand | Export content, analyse dependencies and check transactions | `python3 tools/verify-economy.py --catalog` |
| On demand | Explain a dependency in the latest prototype snapshot | `python3 tools/economy_graph.py --start 'standard@*' --why resource:tools` |
| On demand | Measure one setting | `./bc-test lab --probe contracts.maxSellQuantity` |
| On demand | Verify fault detection in disposable builds | `python3 tools/verify-economy.py --mutations` |
| On demand | All common tests including provisional policy | `python3 tools/verify-economy.py` |
| On demand | Full common suite plus tuning, holdout and guardrails | `./bc-test lab` or `python3 tools/verify-economy.py --deep` |
| On demand | Compare network scenarios | `./gradlew :common:economyLab` |
| Edit | Run only the rail reader tests included in common verification | `python3 -m unittest discover -s tools -p 'test_rail_calibration.py'` |
| On demand | Compare the simulator and both loaders using [independent run directories](tools/economy-lab.md#rail-calibration) | `CAL_RUN_LABEL=trial01 bash tools/verify-rail-calibration.sh compare control 120-chain --offline` |
| On demand | Compare held and removed inbound carts twice on both loaders | `CAL_TICKS=1800 CAL_MIN_TRIPS=1 bash tools/verify-rail-calibration.sh paired-bounce 120-chain --offline` |
| On demand | Original four-town physical tour | `bash tools/showcase-play.sh verify-rail forge` |
| On demand | Alternative twelve-town physical network | `bash tools/showcase-play.sh verify-network fabric 26c-islands` |

The showcase commands require the showcase template and support either loader. Use one loader for iteration. See the [lab guide](tools/economy-lab.md) for experiment inputs and reports.

### Release and port exit criteria

The [manual GitHub workflow](.github/workflows/build.yml) covers part of the local matrix. Use this proposed checklist for a candidate. The port row applies when shipping 1.21.1.

> - [ ] Record the clean candidate revision, loaders, inputs and run paths. Any missing, stale, skipped or inconclusive **required** check leaves the decision open.
> - [ ] For `0.9.0-beta`, pass `./bc-test release` on 1.20.1, including both loader builds, boot, screenshots, two-client smoke, contract restart and `120-chain`.
> - [ ] Confirm the 300-hour comparison ran against the committed baseline with no out-of-tolerance metrics. Recheck precision changes here even after short runs pass. A one-step rounding change can alter later population events.
> - [ ] Run the separate chunk-unload and tourism-restart commands above. Require a pass on Forge and Fabric for each.
> - [ ] Record the [human playtest](#human-playtest) on each supported loader and check advertised integrations, including Create and rendering where applicable. Resolve release-blocking findings.
> - [ ] For 1.21.1, build and rerun equivalent checks on NeoForge and Fabric with Java 21. Compare the portable cases against 1.20.1. Resolve or explicitly approve each behavioural difference.

Read `common/build/verification/result.json` first. Open the named failure evidence or `gradle.log` only as needed. Deep experiments write `common/build/economy-lab/verification/`. Start with `summary.txt`, then use `ranking.csv`, `impact.csv` and `trials.csv` for specific questions. A failed simulation can leave `replay.txt` with a focused full-evidence command. Save a distinct `-Dlab.name` for experiments worth retaining. Generated files may disappear on clean builds. See the [evidence guide](tools/contract-testing.md#see-what-the-evidence-covers) for run identity, Git state and the limits of each result.

## Reusable testing boundary

- Keep generation, deterministic replay, failure reduction, comparison, coverage and reporting independent of Minecraft wherever practical. Each feature supplies actions, how to run them, prerequisites, observations and independent rules. Record unsupported actions explicitly. Prove each new abstraction on real gameplay before generalising.
- Start with small seeded walks. Mix valid operations with refusals, reordered operations, duplicates, expiry, partial delivery and codec reload. After every step reconcile stocks, escrow, in-transit amounts, fees and rewards. Record legitimate sources and sinks. Shrink a repeatable failure while preserving its identity. Save the exact action trace so generator changes cannot invalidate a reproduction. Pin the smallest useful examples as permanent tests.
- Keep correctness verdicts independent from balance recommendations. Report failed assertions, incomplete, skipped, unavailable and unrun checks separately. A rejected tuning candidate can accompany a passing verification run. Never auto-apply a suggestion or refresh baselines on failure.
- Generate a feature coverage table by evidence type, including unit, boundary, stateful, reload, live, multiplayer and compatibility. Discover IDs and settings automatically, flag missing coverage and require explicit intent for new rules. Include source revision, inputs, loader and run identity before combining evidence. A single successful occurrence does not establish correctness.
- Keep a pass to a few lines. Report the first broken rule, expected and observed values, seed, tick, actor and one replay command on failure. Store detail under build output. Retire costly harnesses when simpler checks demonstrate equivalent protection.
- Isolate registries, clocks, files, ports and game processes. Compare compact and full evidence, check accelerated time against normal speed and prove repeatability before parallelising. Investigate flaky results with the original failure intact.

### Prove each gate can fail

Pair a passing control with one deliberate defect in a disposable copy or synthetic trace. Require the intended assertion to fail and the restored control to pass. A build failure, timeout or missed precondition proves nothing. Record the rule ID, smallest failing input and replay. Classify surviving faults and keep meaningful regressions.

| Area | Fault to exercise | Required observation |
| --- | --- | --- |
| Stateful settlement | Pay a courier twice on retry | The per-contract ledger catches the second reward on that action. |
| Cold restart | Lose held escrow when reloading a partial delivery | The first resumed balance differs before any new delivery. |
| Two clients | Give both couriers the same job | The server trace exposes two assignments for one job despite what clients display. |
| Chunk unload | Drop waiting cargo on centre reload | A confirmed unload diverges from its loaded control. A chunk that stayed loaded is inconclusive. |
| Tourism shutdown | Use the existing [`--fault no-hook` or `no-flush`](tools/contract-testing.md#what-a-tourism-restart-proves) | The shutdown case loses the fare while the already-paid control passes. |
| Finite-stock arbitrage | Omit one stock debit in a closed buy/sell cycle | The ledger catches the first unaccounted gain. A legitimate limited trade exhausts its inputs. |

These are test designs. Only claim detection with recorded evidence. Apply the same pattern to new gates as they land.

### Human playtest

Use the same short trip each milestone. Record revision, loader, integrations, town, route, expected result and what happened. Keep one screenshot or replay for each issue.

- **Comprehension.** Can a new player find the destination and start a trip without coaching?
- **UI accuracy.** Do displayed costs, stock, ownership and rewards match the server before and after settlement?
- **Pacing.** Time the first useful action, wait and payout. Note where progress feels stalled.
- **Visuals.** Check signs, overlays, clipping and legibility at two GUI scales.
- **Boarding.** Board, ride, dismount and retry. Check for stranded passengers, confusing feedback or duplicate credit.

## Real-world reliability

- Extend cold restarts to interrupted saves, changed data rows and older save versions. Reopen the original world without reseeding and reconcile every balance. Keep crash evidence separate from orderly stops and codec reloads.
- Compare naturally unloaded destinations with force-loaded controls. Exercise vehicle loss, broken centres and platforms, reconnects and simultaneous claims. Verify the server and both client views.
- Import sanitised `/bc debug dump` snapshots as fixtures. Identify missing settings, clocks, state and action history. Minimise reproducible cases.
- Profile tick latency, per-town and per-tourist work, packets, idle traffic, memory and save growth at controlled populations. Track simulation throughput and compute cost. Establish repeatable measurements before setting budgets.
- Evaluate suspected exploits with a ledger covering recipes, deals, courier rewards, tax, stock, prices, capacity and time. Repeat cycles with finite inputs and separate intended income from unexplained gains.

## What exists today

Use these 1.20.1 entry points when extending the suite.

| Area | What to inspect |
| --- | --- |
| Stateful verification | [StatefulWalk](common/src/test/java/com/quackers29/businesscraft/testutil/StatefulWalk.java) drives [one auction](common/src/test/java/com/quackers29/businesscraft/contract/ContractWalk.java), [overlapping lots](common/src/test/java/com/quackers29/businesscraft/contract/SharedInventoryWalk.java) and [tourism payments](common/src/test/java/com/quackers29/businesscraft/town/data/TourismWalk.java). All run under `verify`. See [scenario-specific replay](tools/contract-testing.md) for the latter two. |
| Live interruptions | The [contract restart](tools/verify-contract-restart.sh), [destination unload](tools/verify-chunk-unload.sh) and [tourism restart](tools/verify-tourism-restart.sh) use disposable servers. The [two-client smoke](tools/multiplayer-smoke.sh) exercises competing couriers. |
| Settings and bundled content | [GeneratedConfigTest](common/src/test/java/com/quackers29/businesscraft/config/GeneratedConfigTest.java) discovers saved keys and probes invalid values. [BundledBalanceTest](common/src/test/java/com/quackers29/businesscraft/config/BundledBalanceTest.java) generates cases from recipes, needs and upgrades. |
| Headless gameplay | [Simulation package](common/src/test/java/com/quackers29/businesscraft/debug/production) contains `ProductionSimulation`, `SimReload`, `SimTransit`, `SimPlayers` and `ProductionSimSuite`. It exercises real town systems with controlled time, seeded scenarios, codec reloads, scheduled passengers and a basic scripted trader profile. |
| Tuning | In the same package, `LabSettings` discovers eligible numeric controls, `EconomyLab` evaluates candidates against matched defaults, and `LabImpact` compares individual metrics. Search supports individual probes and explicit grids. |
| Evidence | [Production reporting](common/src/showcase/java/com/quackers29/businesscraft/debug/production) includes `ProductionEventLog`, `ProductionReport` and `ReportInsights`. Compact runs process events in memory. Full runs retain detailed evidence. |
| Rail calibration | [RailCalibrationLab](common/src/test/java/com/quackers29/businesscraft/debug/production/RailCalibrationLab.java) and [RailCalibrationScenario](common/src/showcase/java/com/quackers29/businesscraft/client/showcase/RailCalibrationScenario.java) emit versioned journey events for single-link, control and disconnect/restore cases. The [reader](tools/rail_calibration.py) checks boarding, dismount, route and settlement evidence. Service intervals, clocks and boarding differ across sources. |
| Physical worlds | [ProductionRailPlan](common/src/showcase/java/com/quackers29/businesscraft/client/showcase/ProductionRailPlan.java) shares geometry and routes between the lab and [showcase server](common/src/showcase/java/com/quackers29/businesscraft/client/showcase/ShowcasePlayServer.java). [Launcher](tools/showcase-play.sh) manages setup, observation and shutdown. |
| Other integration surfaces | Inspect the existing [showcase runner](tools/showcase-run.sh), [multiplayer smoke tests](tools/multiplayer-smoke.sh) and [Gradle tasks](common/build.gradle) before building another harness. |

**Know the boundaries.** Eight network behaviours are available headlessly. Chain, islands, bypass and columns also have physical rail layouts. Headless passengers follow schedules. Freight follows contract delivery rules independently of passenger rail. A codec reload retains the simulation's trip schedule in memory. A physical network run also checks tourist lifetime at construction, a completed ride per link, freight delivery and research completion. The separate contract restart test covers clean shutdown and resumption during a partial delivery. The tourism restart covers unpaid arrivals at shutdown. In-flight passenger persistence, abrupt crashes, sustained traffic, learned routing and player-operated freight still need their own evidence.

## Adaptive coverage and conditional scenarios

The economy and production data are prototypes. Keep checks for parsing, costs, conservation, progression and saves independent of provisional storage and pacing choices. A generated test can discover a key and observe an effect. An independent rule establishes whether that effect is correct.

- Discover keys from the config writer and registries. Track eligibility, attempted values, reloads and observed effects separately. Include filtered or unsupported cases with reasons. Check `coverage.csv` and `scenarios.csv` under `common/build/verification/config/` for deep runs and `prototype/` for probes.
- Extend [setting scenarios](common/src/test/java/com/quackers29/businesscraft/debug/production/SettingScenarios.java) and [market fixtures](common/src/test/java/com/quackers29/businesscraft/debug/production/MarketScenarios.java) with preconditions, observations and a cost estimate. Escalate unresolved cases from targeted tests to longer, interacting or live experiments within a compute budget. Investigate rounding, insensitive metrics and bypassed paths.
- Use the [fare experiment](tools/economy-lab.md#explore-and-tune) to isolate reference distance. Hold the exponent at 2 and compare the three reference-distance rows against each other. The linear default ignores this setting. Verify [fare calculations](common/src/test/java/com/quackers29/businesscraft/economy/TouristPaymentCalculatorTest.java) and actual treasury flow separately.
- Scheduled transit bypasses destination choice. Exercise [learned routes](common/src/test/java/com/quackers29/businesscraft/platform/PlatformLearnedRoutesTest.java) with equal scores, controlled randomness and unequal distances. Compare decisions and check the boarding path independently.
- Keep a compact verdict and machine-readable inventory. A new key should appear automatically. A conditional effect should have a reproducible case, and an unexercised key should remain visibly unresolved. Use [fault injection](tools/economy-mutations.gradle) to show when a removed effect escapes the checks.

## Designing for an economy rewrite

**First working boundary.** The [test adapter](common/src/test/java/com/quackers29/businesscraft/debug/production/BusinessCraftCatalog.java) translates loaded content and sampled town starts into a [versioned snapshot](tools/testlab/README.md). The Python core under `tools/testlab/` knows only facts, rules, starts and observations. It explains dependencies, finds cycles, compares snapshots, scores single-rule removals and shortlists cases without running Minecraft. The existing JVM simulations, [transaction checks](common/src/test/java/com/quackers29/businesscraft/town/components/RecipeTransactions.java) and [metrics reader](tools/economy_graph.py) still depend on BusinessCraft. No new production hooks are needed.

Before replacing a system, save a snapshot and a small set of observed outcomes. Implement the new adapter alongside the old one when practical. Reuse identifiers only where the meaning survives. Compare structural changes with `--against`, compare actual outcomes on matched scenarios and explain intentional differences. Keep unfinished balance choices advisory. Pin independent rules such as paying once, receiving the declared output and retaining it across a reload. An adapter fixture adds a recipe to a temporary pack, discovers a new route, spends the research cost and executes the recipe across saves.

Use `--probe` or `--deep` to join three distinct signals in `observed.csv` for each recipe or need. The graph finds possible paths, the control simulations record actual completions and the isolated fixtures check single transactions. Inspect `observations.neither` in the verdict to choose a gap. Absence there says nothing about other suites or the quality of an entire feature. A greedy sample can reproduce the observed ID set. Keep other worlds for timing, distribution, performance and rare failures.

Treat each simulation engine as one way to produce evidence. A future player-driven economy, production chain or different research system should be able to supply a new adapter. Keep shared concepts only when they still mean the same thing. Record new mechanics and unknowns explicitly, evolve the format when needed, and compare the outcomes of alternative implementations before choosing one. Structural reachability alone cannot establish sustainable production, exact prices or playability.

## Long-range programme

### Broaden automatic coverage

- Generate cases from config schemas, CSV rows, tags, registries, recipes, research nodes, contract types, upgrades and other discoverable content. Exercise boundaries, invalid combinations, missing dependencies, cycles, migrations and reloads. Detect silent skips and unsupported types.
- Extend change-based selection to account for indirect dependencies and new data formats. Show newly exposed behaviour with no checks. Run wider suites periodically to catch missed dependencies. Make adding a feature and its verification a single development task.
- Reduce generated failures across world size, time windows and action sequences. Preserve the first broken rule and verify the reduced replay on a fresh fixture.

### Exercise complete gameplay journeys

| System | Examples of journeys and questions to verify |
| --- | --- |
| Tourism | Spawn, choose a destination, board, transfer where supported, arrive, pay, learn and expire. What happens when a station disappears, chunks unload or a rider disconnects? |
| Production and needs | Follow inputs through labour, storage, consumption and waste. Can shortages resolve? Can a full stockpile create a deadlock? Can a town recover after losing its supplier? |
| Research and upgrades | Check prerequisite graphs, payment, cancellation where supported, completion, repeat limits and modifier recalculation. Does a save, reload or removed data row duplicate an effect? |
| Contracts and trade | Follow listing, auction, escrow, pickup, partial delivery, expiry, cancellation and settlement. Race two couriers, retry a request and restart during delivery. Account for every item and payment. |
| Interactions | Trace a new railway through tourism revenue, demand, production, trade and research. Identify which towns benefit and which are stranded. Verify intended consequences and look for unintended feedback loops. |
| Client and multiplayer | Compare server state with screens, graphs, messages and tooltips. Test reconnects, permission changes, simultaneous actions, stale views and differing client settings. Use structured state checks alongside targeted screenshot comparisons. |

Extend the table as mechanics emerge. Some journeys depend on future features. Record whether each is implemented, simulated, observed in game or still speculative.

### Generate worlds and run controlled experiments

- Generalise the twelve-town fixture into a seeded generator for arbitrary town counts, coordinates, terrain, biome kits, starting wealth, resources and infrastructure. Retain small hand-built worlds that isolate one rule.
- Generate dense clusters, sparse settlements, hubs, loops, bottlenecks, disconnected islands, competing routes, uneven services and deliberate failures. Vary passenger capacity, frequency, costs, distance and reliability independently. Add, remove and reconnect links during a run.
- Compare identical towns with and without a connection. Hold unrelated factors fixed, rotate privileged locations and measure per-town outcomes as well as totals. Separate the effect of distance from the effect of access. Compare equal service budgets before interpreting connectivity as a cause.
- Carry the same scenario description into headless, dedicated server and multiplayer runs where practical. Place infrastructure automatically, validate the generated layout, observe actual entities and inventories, save, stop, restart and reconcile. Record which parts were scripted and which were observed.
- Grow towards hundreds of towns, many seeds and long civilisations as profiling permits. Inject supply shocks, lost hubs, population changes, price spikes and prolonged isolation. Measure recovery time, collapse, inequality, monopolies, stagnation, runaway growth and late-game performance.

### Simulate players and compare with real play

Expand the basic trader into reproducible strategies for new players, builders, transport operators, couriers, specialists, opportunists and inactive players. Give them time, travel, capital, inventory and information limits. Include mistakes, abandonment, cooperation, competition and attempts to profit from loopholes.

Measure time to first useful action, first profit, meaningful choices, progression milestones, viable strategies, waiting time and reasons to keep playing. Compare scripted agents with observed sessions when suitable data is available. Flag design questions that need human playtesting. A simulation cannot establish whether the game is enjoyable.

### Build a trustworthy economy design tool

- Support multiple design goals and named balance profiles. Explore prosperity, survival, trade, tourist access, progression speed, player earnings, scarcity and regional diversity. Report trade-offs and several viable candidates when goals conflict.
- Start with sensitivity and interaction tests, then use budgeted search, pruning and more advanced optimisation when evidence justifies it. Reuse exact results only when code, content, settings, scenario, seeds, clock and metric definitions match.
- Compare each candidate against matched controls. Reserve unseen seeds and layouts, validate over longer horizons at normal speed and cross-check important results in a live world. Keep fresh validation cases as past holdouts become familiar. Record variation and worst cases so averages cannot conceal harm to one region.
- Produce reviewable TOML or data patches with the baseline, changed keys, objective, risks, confidence, failed cases, replay command and rollback information. Keep experimental settings isolated.
