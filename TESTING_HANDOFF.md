# BusinessCraft testing handoff

Read [the living plan](TESTING_PLAN.md) for direction and the [lab guide](tools/economy-lab.md) for detailed commands. Verify current source, branch and evidence before relying on older numbers.

## Current work

The [stateful runner](common/src/test/java/com/quackers29/businesscraft/testutil/StatefulWalk.java) now exercises the [contract board](common/src/test/java/com/quackers29/businesscraft/contract/ContractWalk.java) against a separate ledger. Seed 29 found an unpaid sale in ten actions and reduced it to `list:13 b:32 a:39 withdrawA`. The old board promoted the refunded bidder. A direct regression confirmed ten free iron after settlement. Withdrawing or closing now discards refunded leaders and retains eligible lower bids. The original four-action trace passes after the fix.

### Verified on `codex/economy-lab` through `3d148f38`

Commits `d5e21a04` (auction fix), `5d26e34d` (walks and verification), `3d148f38` (restart and launcher). See the [contract guide](tools/contract-testing.md) for the trace format and how to extend the runner. These measurements are local and depend on Gradle caches. Skipped JVM task entry points are excluded from the passed counts.

| Command | Observed outcome |
| --- | --- |
| `./bc-test fast --offline` with documentation changes | 204 JVM tests, 720 generated actions, 6.4 seconds. |
| `./bc-test verify --offline` | 2,019 JVM tests passed, four skipped, 17 Python checks passed, 35.4 seconds. No tuning run. |
| `./bc-test stateful --steps 10000 --offline` | 40,000 actions on seeds 29, 97, 101 and 751. Includes 4,009 town and board codec reloads, 1,666 successful auctions, 625 completed courier deliveries and 316 switches from active courier to mail. |
| `./bc-test replay` with the original reduced trace | Passed after the fix. The equivalent regression is in `ContractWalkTest`. |
| `bash tools/verify-contract-restart.sh both --offline` | Forge and Fabric each passed three boot phases on a private world. First 7 of 20 iron and 12 held currency, then 20 delivered and zero held, then a fresh audit with exactly one attributed reward. |
| `./bc-test lab --offline` | 2,023 JVM tests passed, four skipped, 226 simulations in 133.1 seconds. Holdout rejected the tuning candidate. |
| `bash ./gradlew --offline :common:productionSim` | 300 production hours including the halfway reload. 379 unchanged metrics, 27 within tolerance, zero outside. All 833,504 event rows matched the previous run excluding real timestamps. No reference files changed. |

**Coverage boundaries.** The walks use one active lot, fixed distances, two bidders, scripted integer bids and courier assignment. The live test uses real town centres, the actual board, controlled town ticks and clean shutdown. It scripts courier assignment too. Neither measures a player collecting cargo, racing a second player or redeeming the reward. The full `release` command, multiplayer, Create and other compatibility combinations were not run in this pass.

### Next work

1. Extend the existing two-client smoke with one courier job. Capture a server-side resolution and both client views when both players request it. Check one assignee, one claimable pickup, one delivery reward and correct rejection of retries. Repeat with disconnect and timing skew. Retain the single-player and scripted checks for isolation.
2. Add overlapping lots for the same buyer and cargo. Verify partial deliveries, clear, removal, out-of-order expiry and rebuilding the summed in-transit index. Extend walk observations to payment-board claim status and contract attribution. Preserve version 1 trace semantics.
3. Reuse the runner for a second feature such as tourist journey credits. Keep a small portable 1.20.1 reference set from real scenarios. Add natural chunk unload and interrupted server tests separately. Avoid treating a clean restart as evidence of crash safety.
4. Produce a per-feature evidence matrix with run identity and capability limits before merging results from different tasks. Add a fresh loader check and a replayable defect when extending the matrix. Keep long-range options in the [plan](TESTING_PLAN.md).

## Earlier evidence

**Snapshot work at `b207f659`.** Run `python3 tools/verify-economy.py --offline --catalog` for the fast path. The export found 89 facts and 81 rules across 12 sampled starts. The adapter also ran 54 generated cases on 11 conversions and four needs, including all nine upkeep tiers. These cases run inside JUnit and do not add 54 to the reported test total. The synthetic pack adds a new recipe without changes to the analysis. Removing sawmilling in a query moved standard tools from conditional production to external supply. Removing external sources too exposed the missing plank supply.

**Deep evidence at `57629838`.** `python3 tools/verify-economy.py --offline --deep` passed 17 Python checks, 2,016 JVM tests with four task entry points skipped, and 226 simulations in 135.3 seconds. Ten default controls observed 13 of 21 recipe or need IDs. Holdout seed 101 in `26c-chain` observed all 13 in four simulated hours. Seven more IDs had direct transaction evidence. Only `recipe:border_expansion_production` lacked both kinds of evidence. These counts measure distinct IDs across the two sources. They do not establish complete coverage, a path from every kit, tier usage in the worlds or good balance. See the [query and interpretation guide](tools/economy-lab.md#inspect-content-and-change-dependencies).

**Separate long run at `57629838`.** `bash ./gradlew --offline :common:productionSim` passed in 3m 23s. The 300-hour natural profile with seed 29 and a reload at hour 150 had 379 unchanged metrics, 27 within tolerance and zero beyond it against the committed baseline. All 833,504 CSV rows matched an earlier local run after stripping wall-clock timestamps. A separate check of the metrics file found all 21 completion IDs, including 10 border expansions. The short-run report does not yet ingest this longer evidence. Add support with explicit run identity to avoid accidentally mixing old results. Live loader checks were not repeated for this change.

**Adaptive testing work at `f89e7d2a` and `7768352f`.** Implemented key discovery and per-key evidence, 34 paired cases, generated mixed research cost checks, opt-in mutation checks, prototype probes and Git selection. All six deliberately injected faults were detected by their intended assertions. The example faults cover fare eligibility, duplicate credit, route bias, research speed, starvation and courier duration.

**Configuration evidence.** Of 99 saved settings, 53 had eligible numeric neighbours. Thirty changed tracked world metrics, 22 more showed a change through game code in a targeted fixture and one had component evidence only in JUnit. This measures sensitivity in those contexts. It does not imply complete feature coverage, correct balance or that all settings outside the sweep have gameplay tests.

**Live evidence.** Both `verify-network forge 120-chain` and `verify-network fabric 26c-islands` passed the new expiry checks, with 11 and 10 passenger visits respectively. The lifetime check constructs real entities with expiry disabled and set to two minutes. This covers the constructor's config read. It does not follow a passenger until expiration. The headless report deliberately counts expiry as component-only, since it does not import earlier live results.

**Earlier evidence at `605747d9`.** Two deep runs matched on trial outcomes, rankings, impact and summary. Five physical layouts or spacing combinations and the 300-hour baseline passed then. Repeat the relevant ones when changing time, transport, persistence or production behaviour.

The short search favoured `economy.reserveFloorLow=125`. Four-hour validation rejected it after deliveries fell from 114 to 100 on seed 97 in `26-none`. Defaults were retained. A separate tourism-only experiment produced a suggested configuration. It illustrates why optimising a narrow measure needs broader validation.

**First defect from generated tier checks.** With 100 villagers, 15 bricks and 25 planks, the housing need chose planks. The old calculation returned `15.000001` for `0.15*pop`. Both the parser regression and the generated tier test failed before `8850d249`. The initial fix applied double precision to all products and passed the short worlds. The 300-hour baseline caught 105 metrics outside tolerance. Comparing with a previous matching run showed a small price difference at tick 11,956 and a change in the sequence of population events at tick 288,300 in Highmark.

Applying extra precision to all inputs still moved 88 long-run metrics beyond tolerance, even though the deep suite passed. The final approach preserves the existing rates and accounting. When a required amount is exactly one float step above positive stock and the fractional carry fits, `findMissingInput` rechecks the expression via `AmountExpression.evaluateRequirement`. A real cost of `15.000001` stays blocked at 15. Keep regression coverage for both cases and rerun the long baseline after precision changes. No shipped content, tolerance or balance defaults changed.


The earlier sweep left 48 of 104 alternatives unchanged on the short scenarios. Revisit guard coverage, reserve and crowding thresholds, tier telemetry and finite supply after the contract and lifecycle work.
