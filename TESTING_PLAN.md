# BusinessCraft testing, simulation and automated balancing plan

The goal is to find defects during implementation, replay them cheaply and measure how a change affects different towns and players. Routine runs should need no AI, paid API or human watching a world. Use the [handoff](TESTING_HANDOFF.md) for the latest evidence. Check the checkout, source and actual results before relying on it.

## Priorities

- **Now, before beta.** Protect settlement and persistence across retries, restarts, unloads and competing players. [Verify safe boarding and compare real trip times](#next-major-assignment-for-another-ai) before using live results for tuning. Other useful work includes competing production recipes, research selection, claims, reconnects and crash recovery.
- **Next, before a major rewrite or the [planned 1.21.1 port](docs/MULTIVERSION_REFACTOR_PLAN.md).** Capture portable 1.20.1 Forge and Fabric cases for founding, production, upgrades, fares, contracts, platform removal, two clients and restart. Give outcomes stable names and units. Separate intended rules from incidental behaviour and keep loader setup outside the assertions.
- **Later, as mechanics settle.** Expand generated networks, compatibility checks, player strategies, disruptions, recovery and automated balance profiles. Change the order or add new workstreams as discoveries warrant.

### What strong evidence looks like

For each risk, identify an operation, an independent rule, a witness that the situation actually happened and a deliberate defect that the rule detects. Report the smallest failing example with its command. Keep a passing control alongside each disruption. A clean run on a different build, an unmet precondition or a test that never exercised the rule cannot certify it.

| Engineering precedent | Practice to adopt here | Evidence of progress |
| --- | --- | --- |
| [FoundationDB simulation, section 4](https://www.foundationdb.org/files/fdb-paper.pdf) | Control time, scheduling and failure inputs while running the real systems. | A saved sequence reproduces a failure after the generator changes. |
| [Hypothesis state machines](https://hypothesis.readthedocs.io/en/latest/stateful.html) and [Antithesis assertions](https://antithesis.com/docs/product/writing_tests/assertions/) | Compare to an independent model after each step. Separately require observed transitions. | Each adapter reports its own actions, checks and missing witnesses. |
| [SQLite testing](https://www.sqlite.org/testing.html) | Inject failures at the boundary, restore normal operation and check integrity. Include combinations of faults. | Report which exact invariant detected each defect and which survived. |
| [NIST combinatorial testing](https://csrc.nist.gov/projects/automated-combinatorial-testing-for-software) | Cover interactions among a bounded set of controls. Track excluded combinations explicitly. | Measure feasible pairs exercised, with higher strength for specific risks. |
| [NIST interaction effects](https://www.itl.nist.gov/div898/handbook/pri/section5/pri594.htm) | Compare a pair of responses under two different conditions. Repeat in reverse order. | Report changed sensitivity separately from a uniform shift. Require a domain rule before certifying correctness. |
| [CockroachDB metamorphic testing](https://www.cockroachlabs.com/blog/metamorphic-testing-the-database/) | Transform a case in a way that should preserve a declared outcome, such as splitting a delivery. | Compare ledgers and report the first divergence. Preserve legitimate timing and rounding differences. |
| [LLVM corpus management](https://llvm.org/docs/LibFuzzer.html#corpus) and [AFL++ scheduling](https://aflplus.plus/docs/power_schedules/) | Keep small inputs that add new behaviour. Revisit rare transitions with targeted exploration. | Report new transitions per unit of work and keep concrete replays. |

### Start a session

1. Read the [current handoff](TESTING_HANDOFF.md). Choose the smallest experiment that answers an open question and establish its baseline using the [command table](#current-entry-points).
2. Demonstrate the gap, implement the check, prove it detects the intended failure and rerun the relevant wider checks. Save a small replayable regression.
3. Replace superseded evidence in the handoff. Aim for **under 50 lines** covering current focus, latest baseline and up to three open findings. Put durable lessons in this plan or regression tests. Leave historical runs in Git and bulky traces under build output.

## Next major assignment for another AI

### Verify safe boarding and compare real trip times

**Starting point.** The [handoff](TESTING_HANDOFF.md) records the three inbound cart policies and scheduled `120-chain` comparison. The showcase protected cart eliminated re-boarding by discarding a scripted terminating cart. The reader now measures rates over the same economy window and compares offered slots per route. Equal paid counts still leave travel times, passenger demand and progression to verify. Use the [rail commands](tools/economy-lab.md#rail-calibration).

1. **Reproduce the lifecycle outside the showcase.** Build a small A → B → C fixture with a waiting local rider at B. Trace arrival, exit and the next boarding by cart ID and tick through [PlatformTouristService](common/src/main/java/com/quackers29/businesscraft/town/data/PlatformTouristService.java) and [TouristVehicleManager](common/src/main/java/com/quackers29/businesscraft/service/TouristVehicleManager.java). Exercise a plain minecart, a genuine returning cart, a delayed departure and an unaffected route. Missing exposure is inconclusive.
2. **Keep the gameplay change separate.** If ordinary play reproduces the defect, prevent unintended seat reuse while retaining legitimate boarding and transfers. Never discard player carts. Check that the arriving passenger settles once, the waiting rider eventually departs and carts and cargo survive. Preserve the unprotected fixture to prove detection.
3. **Measure movement at transitions.** Separate waiting, mount, moving ride and ejection using positions at each transition. Compare raw distance, capped credit, displayed XP, rank, fare and treasury bonus against [the numerical controls](common/src/test/java/com/quackers29/businesscraft/town/data/BounceDistanceConsequenceTest.java). The 40-tick movement samples cannot isolate each cause.
4. **Calibrate journey duration.** The [clock report](tools/economy-lab.md#rail-calibration) separates final boarding wait, travel, dwell and time on earlier legs in ticks and economy seconds. Virtual timestamps also report how long a due trip waited for the next simulation step. Compare the physical events with those explicitly recorded budgets. Add demand formation and waiting before the first boarding. Compare the same demand and departure slots, then introduce a disconnect and restore service. Keep time to settle outside the service window. Use the separate counts of late and unfinished trips. Preserve travel and balance defaults until independent holdouts justify changing them.

**Acceptance.** Keep cheap trace regressions for missing and contradictory events. Demonstrate exposure and prevention on both loaders with two independent repeats, an unaffected route and a working return trip. Compare `120-chain` with `26c-islands`, `26c-bypass` and `120-columns`, reserving one topology for validation. Check the per-origin versus per-link service budget before interpreting changes. Return a compact per-route discrepancy, replay command and remaining uncertainties. Run common verification and both original network checks after implementation.

## Execution tiers

### Current entry points

Use Bash or WSL from the root with Java 17 and Python 3 for 1.20.1. Run one verification job at a time. Common results share files and concurrent builds in different worktrees can damage the shared Loom cache. Add `--offline` to the common runner when dependencies are cached. See [bc-test](bc-test), the [verification runner](tools/verify-economy.py) and [replay guide](tools/contract-testing.md).

**Before running the release chain**, use a disposable checkout or protect any saves in `forge/run/world` and `fabric/run/world`. The [boot smoke](tools/server-boot-smoke.sh) deletes those development worlds and rewrites server settings.

| Tier | Purpose | Command |
| --- | --- | --- |
| Edit | Select changed tests plus all walks, widening on unknown files. Aim for 10–20 seconds warm | `./bc-test fast` or `python3 tools/verify-economy.py --changed` |
| Edit | Quick economy suite | `python3 tools/verify-economy.py --quick` |
| Edit | Focus on one affected class | `python3 tools/verify-economy.py --tests '*ProductionSimulationTest'` |
| Edit | Generate and shrink one or all stateful scenarios | `./bc-test stateful --scenario all` |
| On demand | [Compare fresh and guided walks and save a replayable set of witnesses](tools/contract-testing.md#explore-and-retain-witnesses) | `./bc-test explore` |
| Edit | Focus on one seed | `./bc-test stateful --seed 29 --steps 5000` |
| Edit | Replay a trace using its scenario | `./bc-test replay path/to/reduced.json` |
| Merge | Common tests, all registered walks, Python checks and content evidence. Excludes provisional balance policy and tuning. Aim for under three minutes | `./bc-test verify` |
| Merge | Inspect evidence by feature and loader without running tests | `python3 tools/evidence_report.py` |
| Release | Local chain including [full CI](tools/ci.sh), builds, baseline, contract restart and physical networks | `./bc-test release` |
| Release | Isolate the contract restart included in the chain | `./bc-test world both` |
| Release | Isolate the 300-hour production baseline included in the chain | `./gradlew :common:productionSim` |
| Release | Separate destination unload check | `bash tools/verify-chunk-unload.sh both` |
| Release | [Production and research across two restarts](tools/contract-testing.md#production-and-research-on-a-dedicated-server) | `bash tools/verify-progression-restart.sh both --offline` |
| Release | Separate tourism restart check | `bash tools/verify-tourism-restart.sh both` |
| Edit | Read the last successful setting snapshot without starting Gradle | `./bc-test explain [section.key]` |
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
| On demand | Compare all three inbound cart policies | `bash tools/verify-rail-calibration.sh protect-pair 120-chain --offline` |
| On demand | Compare scheduled slots and economy-hour rates across engines | `bash tools/verify-rail-calibration.sh scheduled-compare control 120-chain --offline` |
| On demand | Original four-town physical tour | `bash tools/showcase-play.sh verify-rail forge` |
| On demand | Alternative twelve-town physical network | `bash tools/showcase-play.sh verify-network fabric 26c-islands` |

The showcase commands require the showcase template and support either loader. Use one loader for iteration. See the [lab guide](tools/economy-lab.md) for experiment inputs and reports.

### Release and port exit criteria

The [manual GitHub workflow](.github/workflows/build.yml) covers part of the local matrix. Use this proposed checklist for a candidate. The port row applies when shipping 1.21.1.

> - [ ] Record the clean candidate revision, loaders, inputs and run paths. Any missing, stale, skipped or inconclusive **required** check leaves the decision open.
> - [ ] For `0.9.0-beta`, pass `./bc-test release` on 1.20.1, including both loader builds, boot, screenshots, two-client smoke, contract restart and `120-chain`.
> - [ ] Confirm the 300-hour comparison ran against the committed baseline with no out-of-tolerance metrics. Recheck precision changes here even after short runs pass. A one-step rounding change can alter later population events.
> - [ ] Run the separate chunk-unload, progression-restart and tourism-restart commands above. Require a pass on Forge and Fabric for each.
> - [ ] Record the [human playtest](#human-playtest) on each supported loader and check advertised integrations, including Create and rendering where applicable. Resolve release-blocking findings.
> - [ ] For 1.21.1, build and rerun equivalent checks on NeoForge and Fabric with Java 21. Compare the portable cases against 1.20.1. Resolve or explicitly approve each behavioural difference.

Read `common/build/verification/result.json` first. Open the named failure evidence or `gradle.log` only as needed. Deep experiments write `common/build/economy-lab/verification/`. Start with `summary.txt`, then use `ranking.csv`, `impact.csv` and `trials.csv` for specific questions. A failed simulation can leave `replay.txt` with a focused full-evidence command. Save a distinct `-Dlab.name` for experiments worth retaining. Generated files may disappear on clean builds. See the [evidence guide](tools/contract-testing.md#see-what-the-evidence-covers) for run identity, Git state and the limits of each result.

## Reusable testing boundary

- Keep generation, deterministic replay, failure reduction, comparison, coverage and reporting independent of Minecraft wherever practical. Each feature supplies actions, how to run them, prerequisites, observations and independent rules. Record unsupported actions explicitly. Prove each new abstraction on real gameplay before generalising.
- Start with small seeded walks. Pair experiments with a fresh control at the same action budget. Count replay costs and discoveries exclusive to either arm. Keep long sequences for history-dependent failures. Mix valid operations with refusals, reordered operations, duplicates, expiry, partial delivery and codec reload. After every step reconcile stocks, escrow, in-transit amounts, fees and rewards. Record legitimate sources and sinks. Shrink a repeatable failure while preserving its identity. Save the exact action trace so generator changes cannot invalidate a reproduction. Pin the smallest useful examples as permanent tests.
- Keep correctness verdicts independent from balance recommendations. Report failed assertions, incomplete, skipped, unavailable and unrun checks separately. A rejected tuning candidate can accompany a passing verification run. Never auto-apply a suggestion or refresh baselines on failure.
- Generate a feature coverage table by evidence type, including unit, boundary, stateful, reload, live, multiplayer and compatibility. Discover IDs and settings automatically, flag missing coverage and require explicit intent for new rules. Include source revision, inputs, loader and run identity before combining evidence. A single successful occurrence does not establish correctness.
- Keep a pass to a few lines. Report the first broken rule, expected and observed values, seed, tick, actor and one replay command on failure. Store detail under build output. Retire costly harnesses when simpler checks demonstrate equivalent protection.
- Isolate registries, clocks, files, ports and game processes. Compare compact and full evidence, check accelerated time against normal speed and prove repeatability before parallelising. Investigate flaky results with the original failure intact.

### Prove each gate can fail

Pair a passing control with one deliberate defect in a disposable copy or synthetic trace. Require the intended assertion to fail and the restored control to pass. A build failure, timeout or missed precondition proves nothing. Record the rule ID, smallest failing input and replay. Classify surviving faults and keep meaningful regressions.

| Area | Fault to exercise | Required observation |
| --- | --- | --- |
| Research cost | Split or reorder a whole-unit price and test just below, at and above the total | The AI, upgrade screen and actual purchase agree. Repeated thresholds are requirements. Repeated charges compete for the same stock. Check each fractional line after rounding. |
| Research reload | Forget a paid project during a save | Fail at the read even if no further tick runs. Recheck costs, unlocked levels, storage gains and requirements across ordinary saves. |
| Production reload | Drop fractions or partial progress from the town save | A whole-cycle ledger distinguishes the two losses on the reload itself. |
| Stateful settlement | Pay a courier twice on retry | The per-contract ledger catches the second reward on that action. |
| Cold restart | Lose held escrow when reloading a partial delivery | The first resumed balance differs before any new delivery. |
| Two clients | Give both couriers the same job | The server trace exposes two assignments for one job despite what clients display. |
| Chunk unload | Drop waiting cargo on centre reload | A confirmed unload diverges from its loaded control. A chunk that stayed loaded is inconclusive. |
| Rail chronology | Duplicate a departure, reverse timestamps or drop a clock | Contradictory journeys fail. Missing clocks leave timing unproven. Same-tick dismount after acceptance is valid. |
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
| Stateful verification | [StatefulWalk](common/src/test/java/com/quackers29/businesscraft/testutil/StatefulWalk.java) drives [one auction](common/src/test/java/com/quackers29/businesscraft/contract/ContractWalk.java), [overlapping lots](common/src/test/java/com/quackers29/businesscraft/contract/SharedInventoryWalk.java), [tourism payments](common/src/test/java/com/quackers29/businesscraft/town/data/TourismWalk.java), [interrupted production](common/src/test/java/com/quackers29/businesscraft/town/components/ProductionWalk.java) and [research with repeat upgrades](common/src/test/java/com/quackers29/businesscraft/town/components/ResearchWalk.java). All run under `verify`. See [scenario-specific replay](tools/contract-testing.md). |
| Live interruptions | The [contract restart](tools/verify-contract-restart.sh), [destination unload](tools/verify-chunk-unload.sh), [tourism restart](tools/verify-tourism-restart.sh) and [production with research](tools/verify-progression-restart.sh) use disposable servers. The [two-client smoke](tools/multiplayer-smoke.sh) exercises competing couriers. |
| Settings and bundled content | [GeneratedConfigTest](common/src/test/java/com/quackers29/businesscraft/config/GeneratedConfigTest.java) discovers saved keys and probes invalid values. [ConfigMatrix](common/src/test/java/com/quackers29/businesscraft/testutil/ConfigMatrix.java) discovers alternate values, checks every pair of selected inputs and reduces failing patches. [BundledBalanceTest](common/src/test/java/com/quackers29/businesscraft/config/BundledBalanceTest.java) generates cases from recipes, needs and upgrades. |
| Headless gameplay | [Simulation package](common/src/test/java/com/quackers29/businesscraft/debug/production) contains `ProductionSimulation`, `SimReload`, `SimTransit`, `SimPlayers` and `ProductionSimSuite`. It exercises real town systems with controlled time, seeded scenarios, codec reloads, scheduled passengers and a basic scripted trader profile. |
| Tuning | In the same package, `LabSettings` discovers eligible numeric controls, `EconomyLab` evaluates candidates against matched defaults, and `LabImpact` compares individual metrics. Search supports individual probes and explicit grids. |
| Evidence | [Production reporting](common/src/showcase/java/com/quackers29/businesscraft/debug/production) includes `ProductionEventLog`, `ProductionReport` and `ReportInsights`. Compact runs process events in memory. Full runs retain detailed evidence. |
| Rail calibration | [RailCalibrationLab](common/src/test/java/com/quackers29/businesscraft/debug/production/RailCalibrationLab.java) and [RailCalibrationScenario](common/src/showcase/java/com/quackers29/businesscraft/client/showcase/RailCalibrationScenario.java) emit versioned journey events for single-link, control and disconnect/restore cases. The [reader](tools/rail_calibration.py) checks boarding, dismount, route and settlement evidence. Service intervals, clocks and boarding differ across sources. |
| Physical worlds | [ProductionRailPlan](common/src/showcase/java/com/quackers29/businesscraft/client/showcase/ProductionRailPlan.java) shares geometry and routes between the lab and [showcase server](common/src/showcase/java/com/quackers29/businesscraft/client/showcase/ShowcasePlayServer.java). [Launcher](tools/showcase-play.sh) manages setup, observation and shutdown. |
| Other integration surfaces | Inspect the existing [showcase runner](tools/showcase-run.sh), [multiplayer smoke tests](tools/multiplayer-smoke.sh) and [Gradle tasks](common/build.gradle) before building another harness. |

**Know the boundaries.** Eight network behaviours are available headlessly. Chain, islands, bypass and columns also have physical rail layouts. Headless passengers follow schedules. Freight follows contract delivery rules independently of passenger rail. A codec reload retains the simulation's trip schedule in memory. A physical network run also checks tourist lifetime at construction, a completed ride per link, freight delivery and research completion. The separate contract restart test covers clean shutdown and resumption during a partial delivery. The tourism restart covers unpaid arrivals at shutdown. The progression restart checks paid research and fractional mill stock against an uninterrupted town. In-flight passenger persistence, abrupt crashes, sustained traffic, learned routing and player-operated freight still need their own evidence.

## Adaptive coverage and conditional scenarios

The economy and production data are prototypes. Keep checks for parsing, costs, conservation, progression and saves independent of provisional storage and pacing choices. A generated test can discover a key and observe an effect. An independent rule establishes whether that effect is correct.

- Discover keys from the config writer and registries. Track eligibility, attempted values, reloads and observed effects separately. Include filtered or unsupported cases with reasons. Check `coverage.csv` and `scenarios.csv` under `common/build/verification/config/` for deep runs and `prototype/` for probes.
- Separate interaction checks at the [loader boundary](tools/economy-lab.md#during-development) from gameplay. The verifier independently counts exercised input pairs, including malformed values. Report any key without a discovered alternative or a focused scenario. For expensive game checks, restrict interactions to reachable conditions and show which transitions occurred. Save the triggering settings with any failure.
- Run `./bc-test explain` after diagnosis or common verification. Prioritise settings with a reproducible effect and no focused rule. [InteractionProbe](common/src/test/java/com/quackers29/businesscraft/testutil/InteractionProbe.java) varies one other admissible key under an existing pair. Each pair is repeated in reverse order. Record fixed setup keys and invalid trials. A context where nothing changed may need a different fixture.
- Turn discoveries into independent checks. Use `Scenario.varyCondition` when the original fixture can hold its first input fixed and swap one context value. Derive the new expected response from the rule. Prove it catches an isolated fault, then repeat the sweep to find newly exposed interactions. When no more effects are flagged, prioritise keys without a scenario and look for missing triggers.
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
