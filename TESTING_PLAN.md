# BusinessCraft testing, simulation and automated balancing plan

**Start here when continuing the testing work.** Build towards a mod that can test itself as it grows, find bugs during implementation, reproduce them cheaply, and show what a balance change does to different towns and players. Routine verification should run locally without an AI, paid API or human watching a world. Spend developer and AI attention on decisions, new rules and unusual failures.

This is a living engineering direction. The examples below are a starting point. Add new goals, replace weak approaches, combine workstreams or pursue a more valuable discovery first. The testing architecture can be rebuilt for efficiency. Preserve the behaviours it protects and demonstrate equivalent or better evidence when replacing it. An item being absent from this file says nothing about whether it is worth doing.

## Start the next session

1. Check the branch, working tree, current source and actual test results. This plan records a point in time. If it disagrees with the implementation, investigate and correct it. Keep unrelated work intact.
2. Read the [verification runner](tools/verify-economy.py) and the relevant code below. Use the [economy lab guide](tools/economy-lab.md) for command examples. Check the current Gradle tasks before assuming a command still works.
3. Establish a baseline for the area being changed. Pick the most consequential uncovered behaviour or reproducible failure. Read [the current handoff](TESTING_HANDOFF.md) and pick the smallest experiment that would answer the open question.
4. Close one useful loop at a time. Demonstrate the gap, implement the test or simulation, prove it detects a relevant failure, run the appropriate wider checks, and keep a small replayable regression. Continue into the next useful improvement when authorised.
5. Update [the handoff](TESTING_HANDOFF.md) with evidence, remaining uncertainty and the best next experiment. Keep this file concise enough to hand to another AI. Store bulky output under the build directory.

## Next major assignment for another AI

### Calibrate simulated tourism against real rail journeys

**Question to answer.** When a new rail connection changes the lab's predicted visitors and income, which parts can we reproduce in Minecraft? This connects the journey, controlled-world and automated balancing workstreams below. The current network smoke observes real rides. The restart fixture isolates payment after scripted arrival. Neither compares the same service across the simulator and both loaders.

**First deliverable.** Produce one command that compares a matched `120-chain` case headlessly and on Forge and Fabric 1.20.1. Return a short per-route discrepancy report, a machine-readable result and one replay command. Start with one link in the existing twelve-town layout. Check one known passenger all the way to settlement before extending to every link. Keep this opt-in so regular verification stays cheap.

Run these starting controls sequentially. Compare their actual inputs before interpreting differences in the reports. The lab and the live smoke currently schedule different services.

```bash
./gradlew :common:economyLab -Dlab.name=rail-control -Dlab.worlds=120-chain -Dlab.hours=1 -Dlab.seeds=29
bash tools/showcase-play.sh verify-network forge 120-chain
bash tools/showcase-play.sh verify-network fabric 120-chain
```

1. **Share the inputs.** Use [ProductionRailPlan](common/src/showcase/java/com/quackers29/businesscraft/client/showcase/ProductionRailPlan.java), [SimTransit](common/src/test/java/com/quackers29/businesscraft/debug/production/SimTransit.java) and the [live launcher](tools/showcase-play.sh). Record a versioned case with seed, town keys, starting kits, geometry, service capacity and schedule, demand, clocks, observation window and relevant settings. Record revision, loader, run ID and actual inputs alongside results. Explicitly identify any unmatched inputs or scripted steps.
2. **Follow the money from a real ride.** Observe origin, boarding, travel, dismount, destination acceptance, credited distance, batch, board fare and treasury bonus. Keep stable logical IDs across the comparison and local entity IDs for debugging. Match batches to their members so two visitors paid together count once. Use the independent rules in [TourismWalk](common/src/test/java/com/quackers29/businesscraft/town/data/TourismWalk.java) as a starting point. Measure deltas attributable to these visits. Preserve unrelated background transactions separately. A live success needs observed travel from the origin.
3. **Separate correctness from calibration.** Reconcile riders and money within each run, including waits, expiry and unresolved trips. Fail on a duplicate, impossible route, lost accepted fare or incorrect amount under that run's rules. Report missing telemetry or an unexercised control as inconclusive. Compare arrivals, route distance, journey time, throughput and income per town on common time units. Report model drift separately. First repeat identical controls to measure variability. Avoid fixed timing gates or automatic config edits.
4. **Test one causal change.** Remove one connection, prove the affected trip cannot cross it, observe an unaffected route still operating, then restore service and observe recovery. Hold other inputs fixed. Record any change to total service capacity. Extend to clustered versus sparse towns, alternative routes and autonomous demand as the comparison becomes reliable. Freight has separate delivery rules.

**Acceptance and handoff.** Run the matched control twice and the disruption on both loaders and headlessly. Show a passing control, an intentionally duplicated or dropped fare caught by the checker, and a missing boarding observation that cannot pass. Save a minimal regression and a small reusable case for future ports. Include exact commands, evidence paths, mismatches and limits in [the handoff](TESTING_HANDOFF.md). Keep detailed events under build output. The normal summary should identify the first divergent leg, expected and observed values and how to replay it. A useful outcome can be a measured disagreement with the simulator.

**Working boundary.** Own the scenario, thin simulation and showcase adapters, comparison and replay tests. Reuse [production reporting](common/src/showcase/java/com/quackers29/businesscraft/debug/production) and the [physical world builder](common/src/showcase/java/com/quackers29/businesscraft/client/showcase/ShowcaseProductionWorld.java). Keep Minecraft classes out of the comparison. Preserve existing smoke checks, trace formats and balance baselines. Coordinate shared runner changes with the integrator. Run Gradle jobs sequentially when sharing Loom caches.

## Priorities and architecture

**Now, before beta.** The first six testing assignments are integrated. Use the [next major assignment](#next-major-assignment-for-another-ai) to measure whether the lab predicts real passenger journeys and payments. Parallel opportunities include stateful production and research checks, player claims, reconnects and crash recovery. Keep provisional economy tuning separate from correctness.

**Next, before major rewrites or a 1.21.1 port.** Establish portable reference scenarios on 1.20.1 Forge and Fabric first. Include founding, production, upgrade completion, a fare, a contract, removing a platform, two clients and a save restart. Replay the same behavioural expectations on future NeoForge and Fabric targets as they become available. Compare events and outcomes with stable names and units. Separate deliberate rules from observed behaviour. Document intended differences instead of freezing old bugs. Use these checks during any core extraction.

**Later, as mechanics settle.** Expand world generation and mod compatibility, calibrate travel and supply, then tackle large generated networks, player strategies, shocks, recovery and automated balance profiles. Keep the order flexible when a defect or design decision exposes a higher priority.

### Reusable testing boundary

- Keep generation, deterministic replay, failure reduction, comparison, coverage and reporting independent of Minecraft wherever practical. Each feature supplies actions, how to run them, prerequisites, observations and independent rules. Record unsupported actions explicitly. Prove each new abstraction on real gameplay before generalising.
- Start with small seeded walks. Mix valid operations with refusals, reordered operations, duplicates, expiry, partial delivery and codec reload. After every step reconcile stocks, escrow, in-transit amounts, fees and rewards. Record legitimate sources and sinks. Shrink a repeatable failure while preserving its identity. Save the exact action trace so generator changes cannot invalidate a reproduction. Pin the smallest useful examples as permanent tests.
- Keep correctness verdicts independent from balance recommendations. Report failed assertions, incomplete, skipped, unavailable and unrun checks separately. A rejected tuning candidate can accompany a passing verification run. Never auto-apply a suggestion or refresh baselines on failure.
- Generate a feature coverage table by evidence type, including unit, boundary, stateful, reload, live, multiplayer and compatibility. Discover IDs and settings automatically, flag missing coverage and require explicit intent for new rules. Include source revision, inputs, loader and run identity before combining evidence. A single successful occurrence does not establish correctness.
- Keep the normal report short enough for a developer or AI to act on immediately. Store detailed traces in build output. Retire expensive selectors, fault injections and harnesses if simpler tests demonstrate equivalent protection. Revisit the cost when replacing a feature.

### Execution tiers

| When | [Entry point](bc-test) and purpose |
| --- | --- |
| During edits | `./bc-test fast` selects changed tests plus contract walks. Aim for 10–20 seconds on warm builds. Unmapped changes widen to the common suite. |
| Before merging | `./bc-test verify` runs common checks, stateful examples, Python checks and content evidence. It excludes provisional balance policy and skips tuning. Aim for under three minutes. |
| World | `./bc-test world both` runs a dedicated-server contract restart on Forge and Fabric. Select one loader for iteration. |
| Targeted live checks | Run `bash tools/verify-chunk-unload.sh both` and `bash tools/verify-tourism-restart.sh both` separately. Neither is part of `world` or `release`. |
| Release candidate | `./bc-test release` chains verification, [local CI](tools/ci.sh) including the two-client and screenshot suites, loader builds, the long baseline, cold restarts and live networks. It stops on failure. Keep Create, rendering compatibility and human playtesting separate until verified. |
| On demand | `./bc-test lab` runs the deep suite including provisional policy, alternative settings, holdout and guardrails. Use `./bc-test lab --probe KEY` for one setting. A long trajectory comparison is also useful when changing numerical behaviour. |

Use `./bc-test help` for the short list and the [contract guide](tools/contract-testing.md) for seeded generation and replay. Reuse existing runners. A release needs explicit results for each required environment. The manual GitHub workflow covers only part of this matrix.

### Real-world reliability

1. Save an interrupted delivery in a disposable world, stop the process, boot the same world without reseeding, resolve it and reconcile all balances. Test changed or removed data rows and older save versions. A codec round trip is cheaper and has a different scope.
2. Keep force-loaded control worlds. Build on the destination unload and simultaneous courier checks with vehicle loss, broken centres or platforms and reconnects. Verify server state and both client views. Exercise Create boarding and dismount with supported loader combinations, and relevant rendering or overlay integrations separately.
3. Calibrate one shared layout using matched input states and time units. Compare actual trip duration, arrivals, fare credit and deliveries. Characterise variability before setting tolerances. Keep freight rules separate from passenger rail. Distinguish scheduled travel from physical riding.
4. Import sanitised `/bc debug dump` snapshots into temporary fixtures. Include missing config, clocks, state and action history explicitly. Minimise the reproduction and retain a regression. Treat missing context as unknown.
5. Measure tick latency, per-town and per-tourist work, packet counts, memory and save growth at controlled populations. Establish repeatable baselines before imposing budgets. Check idle traffic separately. Each milestone also needs a short human playtest of comprehension, honest UI, pacing, visuals and boarding. Turn surprises into fixtures where possible.
6. Evaluate economic exploits with a quantitative ledger spanning trade, recipes, tourist deals, courier payments, taxes, stock, time, capacity and prices. Validate candidate cycles by executing them repeatedly under finite stock. Reachability alone cannot prove profit.

### Current entry points

Run from the repository root in Bash or WSL with Java 17 and Python 3. Add `--offline` to the Python runner when Gradle dependencies are cached.

| Purpose | Command |
| --- | --- |
| Generate single-lot contract walks, check after each action and shrink failures | `python3 tools/verify-economy.py --stateful` |
| Focus on a particular sequence | `python3 tools/verify-economy.py --stateful --seed 29 --steps 5000` |
| Replay a single-lot contract sequence | `python3 tools/verify-economy.py --stateful --replay path/to/reduced.json` |
| Common verification without tuning and provisional balance-policy cases | `python3 tools/verify-economy.py --verify` |
| Inspect the local evidence by feature, check and loader | `python3 tools/evidence_report.py` |
| Fast feedback on economy-related work | `python3 tools/verify-economy.py --quick` |
| Inspect settings, bundled data and conditional behaviours | `python3 tools/verify-economy.py --diagnose` |
| Export content, analyse dependencies and check single transactions | `python3 tools/verify-economy.py --catalog` |
| Explain a dependency using the latest prototype snapshot | `python3 tools/economy_graph.py --start 'standard@*' --why resource:tools` |
| Choose common tests from edited and new files | `python3 tools/verify-economy.py --changed` |
| Measure one setting during a redesign | `python3 tools/verify-economy.py --probe contracts.maxSellQuantity` |
| Verify fault detection using disposable builds | `python3 tools/verify-economy.py --mutations` |
| Focus on one affected class | `python3 tools/verify-economy.py --tests '*ProductionSimulationTest'` |
| All common tests | `python3 tools/verify-economy.py` |
| Common tests plus automated search and validation | `python3 tools/verify-economy.py --deep` |
| Compare network scenarios | `./gradlew :common:economyLab` |
| Check the 300-hour production baseline | `./gradlew :common:productionSim` |
| Original four-town physical tour | `bash tools/showcase-play.sh verify-rail forge` |
| Twelve-town physical network | `bash tools/showcase-play.sh verify-network fabric 26c-islands` |

The two showcase commands start isolated Minecraft servers and need the showcase template. Both support Forge and Fabric. Run them separately from the common suite. A green `--deep` run does not certify a live server, client, multiplayer session or 300-hour baseline.

Read `common/build/verification/result.json` first. Open the named failure evidence or `gradle.log` only as needed. Deep experiments write `common/build/economy-lab/verification/`. Start with `summary.txt`, then use `ranking.csv`, `impact.csv` and `trials.csv` for specific questions. A failed simulation can leave `replay.txt` with a focused full-evidence command. Save a distinct `-Dlab.name` for experiments worth retaining. Generated files may disappear on clean builds. The [evidence guide](tools/contract-testing.md#see-what-the-evidence-covers) explains how run identity and Git state affect the report. The matrix currently tracks the original contract walk and tourism walk. Check multi-lot and chunk-unload results separately.

## What exists today

Initial reference branch `codex/economy-lab`, commits `73133793` and `605747d9`, Minecraft 1.20.1. Paths below point at the implementation. Treat the current checkout as authoritative.

| Area | What to inspect |
| --- | --- |
| Stateful verification | [StatefulWalk](common/src/test/java/com/quackers29/businesscraft/testutil/StatefulWalk.java) drives [one auction](common/src/test/java/com/quackers29/businesscraft/contract/ContractWalk.java), [overlapping lots](common/src/test/java/com/quackers29/businesscraft/contract/SharedInventoryWalk.java) and [tourism payments](common/src/test/java/com/quackers29/businesscraft/town/data/TourismWalk.java). All run under `verify`. See [scenario-specific replay](tools/contract-testing.md) for the latter two. |
| Live interruptions | The [contract restart](tools/verify-contract-restart.sh), [destination unload](tools/verify-chunk-unload.sh) and [tourism restart](tools/verify-tourism-restart.sh) use disposable servers. The [two-client smoke](tools/multiplayer-smoke.sh) exercises competing couriers. |
| Settings and bundled content | [GeneratedConfigTest](common/src/test/java/com/quackers29/businesscraft/config/GeneratedConfigTest.java) discovers saved keys and probes invalid values. [BundledBalanceTest](common/src/test/java/com/quackers29/businesscraft/config/BundledBalanceTest.java) generates cases from recipes, needs and upgrades. |
| Headless gameplay | [Simulation package](common/src/test/java/com/quackers29/businesscraft/debug/production) contains `ProductionSimulation`, `SimReload`, `SimTransit`, `SimPlayers` and `ProductionSimSuite`. It exercises real town systems with controlled time, seeded scenarios, codec reloads, scheduled passengers and a basic scripted trader profile. |
| Tuning | In the same package, `LabSettings` discovers eligible numeric controls, `EconomyLab` evaluates candidates against matched defaults, and `LabImpact` compares individual metrics. Search supports individual probes and explicit grids. |
| Evidence | [Production reporting](common/src/showcase/java/com/quackers29/businesscraft/debug/production) includes `ProductionEventLog`, `ProductionReport` and `ReportInsights`. Compact runs process events in memory. Full runs retain detailed evidence. |
| Physical worlds | [ProductionRailPlan](common/src/showcase/java/com/quackers29/businesscraft/client/showcase/ProductionRailPlan.java) shares geometry and routes between the lab and [showcase server](common/src/showcase/java/com/quackers29/businesscraft/client/showcase/ShowcasePlayServer.java). [Launcher](tools/showcase-play.sh) manages setup, observation and shutdown. |
| Other integration surfaces | Inspect the existing [showcase runner](tools/showcase-run.sh), [multiplayer smoke tests](tools/multiplayer-smoke.sh) and [Gradle tasks](common/build.gradle) before building another harness. |

**Know the boundaries.** Eight network behaviours are available headlessly. Chain, islands, bypass and columns also have physical rail layouts. Headless passengers follow schedules. Freight follows contract delivery rules independently of passenger rail. A codec reload retains the simulation's trip schedule in memory. A physical network run also checks tourist lifetime at construction, a completed ride per link, freight delivery and research completion. The separate contract restart test covers clean shutdown and resumption during a partial delivery. The tourism restart covers unpaid arrivals at shutdown. In-flight passenger persistence, abrupt crashes, sustained traffic, learned routing and player-operated freight still need their own evidence.

## Adaptive coverage and conditional scenarios

**Development context.** The economy and production data are early prototypes. Prioritise checks that survive changing defaults, new resources and different designs. Treat balance comparisons as experimental observations. Keep rule fixtures explicit, separate from the current pack's values, and report untested behaviour without calling it broken.

**Implemented first pass.** Run `python3 tools/verify-economy.py --diagnose` for the config inventory and targeted tests. `--probe` adds two short worlds for a single eligible key. `--deep` joins the full sweep. See [the scenario providers](common/src/test/java/com/quackers29/businesscraft/debug/production/SettingScenarios.java) and [market fixtures](common/src/test/java/com/quackers29/businesscraft/debug/production/MarketScenarios.java). [Fault injection](tools/economy-mutations.gradle) checks the intended assertions against separately compiled faults.

Read `common/build/verification/config/coverage.csv` after `--deep` for one row per saved key. Prototype runs use `common/build/verification/prototype/coverage.csv`. Use `scenarios.csv` for the exact conditions, measurements and connection to gameplay. A component input supplied by a test still needs proof that its caller passes it correctly. Missing effects remain open questions. The scenarios are currently registered in code and inexpensive enough to run together. Generating new preconditions automatically, selecting higher-cost escalations and extending failure reduction to generated worlds remain open projects.

The prototype commands `--diagnose` and `--probe` intentionally leave out provisional starter storage and pacing tests. These stay in the full suite. Keep cost, conservation, progression, parser and save invariants active as balance changes. Use `--changed [REV]` for feedback on an edit. [Selection](tools/economy_selection.py) follows type references through test helpers and falls back to the common suite for unmapped changes. It cannot certify indirect dependencies or loader integration.

**How to extend the investigation.** A setting with no observed effect could reflect missing preconditions, rounding, an insensitive metric, insufficient time, a path the simulator bypasses or a defect. Count alternatives separately from unique keys.

1. Keep deriving a coverage inventory from the real config writer and registries. Join it to probe eligibility, attempted values, reload results and measured effects. Include keys filtered out before a trial, with the reason. Keep separate evidence for parsing, exercising a code path and observing a gameplay change.
2. Add small reusable scenario providers that declare the conditions they create, the behaviour they exercise, relevant metrics and a cost estimate. Discover applicable cases from actual data. Allow explicit rules when meaning cannot be inferred from a type or name.
3. Follow the fare curve example. At exponent 1 the linear formula ignores the reference distance. Hold the exponent at 2 and vary only the reference distance. Keep seeds, routes, passenger opportunities and time equal. Check the payout formula at the reference point and the resulting treasury flow. Distinguish rounding, free short trips and capped credits.
4. Compare learned destinations under controlled conditions. Scheduled transit bypasses destination choice. Exercise `PlatformLearnedRoutes` with equal learned scores, controlled randomness and unequal distances. Check how a bias change alters the distribution across matched decisions. Validate the actual boarding path separately.
5. Run cheap targeted checks first. Escalate unresolved cases to longer horizons, interacting settings or a live world when that can answer the question. Keep an explicit compute budget and a list of unresolved cases. Preserve failures as small deterministic fixtures.
6. Emit a short verdict and a machine-readable inventory. A useful first milestone is a new numeric key appearing automatically, a conditionally active key showing a reproducible effect, and an unexercised key remaining visibly unresolved. Add a regression proving that removing the expected effect is detected.

To reproduce the initial fare experiment, run the following from the root.

```bash
./gradlew :common:economyLab -Dlab.name=fares -Dlab.worlds=300-direct \
  -Dlab.grid=economy.payoutCurveExponent=2/economy.payoutReferenceBlocks=750,1000,1250 \
  -Dlab.weights=transit.treasury=1
```

Compare the three exponent-2 rows with **each other** in `common/build/economy-lab/fares/ranking.csv` to isolate the reference distance. The automatically added control uses the default linear curve. For an independent check, start with [TouristPaymentCalculator](common/src/main/java/com/quackers29/businesscraft/economy/TouristPaymentCalculator.java) and [its tests](common/src/test/java/com/quackers29/businesscraft/economy/TouristPaymentCalculatorTest.java). Use [PlatformLearnedRoutesTest](common/src/test/java/com/quackers29/businesscraft/platform/PlatformLearnedRoutesTest.java) for the destination example.

Avoid assigning intent to a new variable automatically. A generated test can discover that a setting loads, survives a round trip and affects an outcome. A gameplay rule or independent reference calculation establishes whether that outcome is correct.

## Designing for an economy rewrite

**First working boundary.** The [test adapter](common/src/test/java/com/quackers29/businesscraft/debug/production/BusinessCraftCatalog.java) translates loaded content and sampled town starts into a [versioned snapshot](tools/testlab/README.md). The Python core under `tools/testlab/` knows only facts, rules, starts and observations. It explains dependencies, finds cycles, compares snapshots, scores single-rule removals and shortlists cases without running Minecraft. The existing JVM simulations, [transaction checks](common/src/test/java/com/quackers29/businesscraft/town/components/RecipeTransactions.java) and [metrics reader](tools/economy_graph.py) still depend on BusinessCraft. No new production hooks are needed.

Before replacing a system, save a snapshot and a small set of observed outcomes. Implement the new adapter alongside the old one when practical. Reuse identifiers only where the meaning survives. Compare structural changes with `--against`, compare actual outcomes on matched scenarios and explain intentional differences. Keep unfinished balance choices advisory. Pin independent rules such as paying once, receiving the declared output and retaining it across a reload. An adapter fixture adds a recipe to a temporary pack, discovers a new route, spends the research cost and executes the recipe across saves.

Use `--probe` or `--deep` to join three distinct signals in `observed.csv` for each recipe or need. The graph finds possible paths, the control simulations record actual completions and the isolated fixtures check single transactions. Inspect `observations.neither` in the verdict to choose a gap. Absence there says nothing about other suites or the quality of an entire feature. A greedy sample can reproduce the observed ID set. Keep other worlds for timing, distribution, performance and rare failures.

Treat each simulation engine as one way to produce evidence. A future player-driven economy, production chain or different research system should be able to supply a new adapter. Keep shared concepts only when they still mean the same thing. Record new mechanics and unknowns explicitly, evolve the format when needed, and compare the outcomes of alternative implementations before choosing one. Structural reachability alone cannot establish sustainable production, exact prices or playability.

## Long-range programme

The following workstreams can evolve together. Prioritise the risk and learning value of each experiment. Scale the ambition as the mod gains new systems.

### 1. Make verification part of implementing every feature

- Generate cases from config schemas, CSV rows, tags, registries, recipes, research nodes, contract types, upgrades and other discoverable content. Exercise boundaries, invalid combinations, missing dependencies, cycles, migrations and reloads. Detect silent skips and unsupported types.
- Build reusable assertions for resource conservation, legal state transitions, caps, ownership, timing and exactly-once effects. Combine small examples, generated action sequences and independent reference models. Check the rules after each meaningful step so the first bad transition is visible.
- Extend change-based selection to account for indirect dependencies and new data formats. Show newly exposed behaviour with no checks. Run wider suites periodically to catch missed dependencies. Make adding a feature and its verification a single development task.
- Measure whether tests can find real faults. Run mutation tests in disposable copies, for example duplicating a reward, dropping escrow on reload, reversing a threshold or completing research twice. Track surviving mutations, classify equivalent changes and turn meaningful survivors into regressions.

### 2. Exercise complete gameplay journeys

| System | Examples of journeys and questions to verify |
| --- | --- |
| Tourism | Spawn, choose a destination, board, transfer where supported, arrive, pay, learn and expire. What happens when a station disappears, chunks unload or a rider disconnects? |
| Production and needs | Follow inputs through labour, storage, consumption and waste. Can shortages resolve? Can a full stockpile create a deadlock? Can a town recover after losing its supplier? |
| Research and upgrades | Check prerequisite graphs, payment, cancellation where supported, completion, repeat limits and modifier recalculation. Does a save, reload or removed data row duplicate an effect? |
| Contracts and trade | Follow listing, auction, escrow, pickup, partial delivery, expiry, cancellation and settlement. Race two couriers, retry a request and restart during delivery. Account for every item and payment. |
| Interactions | Trace a new railway through tourism revenue, demand, production, trade and research. Identify which towns benefit and which are stranded. Verify intended consequences and look for unintended feedback loops. |
| Client and multiplayer | Compare server state with screens, graphs, messages and tooltips. Test reconnects, permission changes, simultaneous actions, stale views and differing client settings. Use structured state checks alongside targeted screenshot comparisons. |

Extend the table as mechanics emerge. Some journeys depend on future features. Record whether each is implemented, simulated, observed in game or still speculative.

### 3. Generate worlds and run controlled experiments

- Generalise the twelve-town fixture into a seeded generator for arbitrary town counts, coordinates, terrain, biome kits, starting wealth, resources and infrastructure. Retain small hand-built worlds that isolate one rule.
- Generate dense clusters, sparse settlements, hubs, loops, bottlenecks, disconnected islands, competing routes, uneven services and deliberate failures. Vary passenger capacity, frequency, costs, distance and reliability independently. Add, remove and reconnect links during a run.
- Compare identical towns with and without a connection. Hold unrelated factors fixed, rotate privileged locations and measure per-town outcomes as well as totals. Separate the effect of distance from the effect of access. Compare equal service budgets before interpreting connectivity as a cause.
- Carry the same scenario description into headless, dedicated server and multiplayer runs where practical. Place infrastructure automatically, validate the generated layout, observe actual entities and inventories, save, stop, restart and reconcile. Record which parts were scripted and which were observed.
- Grow towards hundreds of towns, many seeds and long civilisations as profiling permits. Inject supply shocks, lost hubs, population changes, price spikes and prolonged isolation. Measure recovery time, collapse, inequality, monopolies, stagnation, runaway growth and late-game performance.

### 4. Simulate players and compare with real play

Expand the basic trader into reproducible strategies for new players, builders, transport operators, couriers, specialists, opportunists and inactive players. Give them time, travel, capital, inventory and information limits. Include mistakes, abandonment, cooperation, competition and attempts to profit from loopholes.

Measure time to first useful action, first profit, meaningful choices, progression milestones, viable strategies, waiting time and reasons to keep playing. Compare scripted agents with observed sessions when suitable data is available. Flag design questions that need human playtesting. A simulation cannot establish whether the game is enjoyable.

### 5. Build a trustworthy economy design tool

- Support multiple design goals and named balance profiles. Explore prosperity, survival, trade, tourist access, progression speed, player earnings, scarcity and regional diversity. Report trade-offs and several viable candidates when goals conflict.
- Start with sensitivity and interaction tests, then use budgeted search, pruning and more advanced optimisation when evidence justifies it. Reuse exact results only when code, content, settings, scenario, seeds, clock and metric definitions match.
- Compare each candidate against matched controls. Reserve unseen seeds and layouts, validate over longer horizons at normal speed and cross-check important results in a live world. Keep fresh validation cases as past holdouts become familiar. Record variation and worst cases so averages cannot conceal harm to one region.
- Separate correctness failures, balance guard violations and design preferences. The initial lab rejects a drop exceeding 5% in total or minimum population or 10% in deliveries in any matched case. Revisit these thresholds explicitly as design goals evolve.
- Produce reviewable TOML or data patches with the baseline, changed keys, objective, risks, confidence, failed cases, replay command and rollback information. Keep experimental settings isolated. Adopting a recommendation is a separate deliberate change to gameplay.

### 6. Keep execution cheap, reproducible and useful to the next AI

- Aim for fast local checks during editing, a broader pre-merge suite, scheduled deep experiments and occasional large campaigns. Track wall time, memory, disk, simulation throughput, tick latency, route counts and save growth. Treat compute as a real cost even when AI usage is zero.
- Keep passing output to a few lines. On failure give the first broken rule, expected and observed values, seed, tick, town or actor, relevant changes and one replay command. Retain detailed traces on demand. Automatically shrink failing worlds, action sequences and time windows where possible.
- Make automation distinguish passed, failed, skipped, incomplete, timed out and unsupported cases. Prevent stale reports from being mistaken for fresh results. Investigate flakiness and preserve the original failure. Never refresh a baseline simply to make a regression disappear.
- Isolate mutable registries, clocks, files, ports and game processes. Prove repeatability before parallelising. Compare compact and full evidence and check accelerated time against normal speed. Keep disposable runs away from player saves and live server settings.
- Use the same behavioural scenarios across loaders and future Minecraft versions, including a possible 1.21.1 migration. Capture reference behaviour before porting. Keep version-specific setup and rendering adapters separate from shared gameplay expectations. Explain intentional differences.
