# BusinessCraft testing handoff

**Next assignment — [calibrate simulated tourism against real rail journeys](TESTING_PLAN.md#next-major-assignment-for-another-ai).** Start from the same `120-chain` layout on both loaders and in the lab. Trace one route to settlement, then remove and restore a connection. The plan has the milestones, working boundaries and acceptance checks. See the [lab guide](tools/economy-lab.md) and [walk and live checks](tools/contract-testing.md).

## Current work

All six assignments landed on `codex/economy-lab` in merge `23210740` from `claude/testing-quest-f` at `bde0d3d8`. The original briefs are in Git history at `142cfed4`. Commit `f82cdbe2` adds provenance to the common runner. No balance baselines were changed during integration.

### Rechecked on the integrated branch at `f82cdbe2`

| Command | Observed outcome |
| --- | --- |
| `./bc-test verify --offline` | 2,037 JVM tests total, 0 failures, 4 skipped in 44.1 seconds. All 48 Python checks passed. Each of the three walks recorded 720 actions. |
| `bash tools/verify-tourism-restart.sh both --offline` | Forge `forge-kxDilHvX` and Fabric `fabric-LUa3i6EZ` passed both worlds, three boots each. Logs under `common/build/verification/tourism-restarts/`. |
| `python3 tools/evidence_report.py` | Contracts and tourism passed unit, stateful and codec reload. Production passed unit and codec reload. Tourism passed server restart. The other cells here were stale, unknown or missing. |

The common run ID was `49e4ee32a56749a0a45a894f3f58e7b1`. Start with `common/build/verification/evidence.json` and `result.json`. The report is local to one checkout. Earlier live checks below remain separate. The matrix has no chunk-unload column, and its contract stateful cell tracks the original walk. Check `shared-inventory/<run ID>/summary.json` separately. A single passing cell says which evidence was obtained, without asserting complete feature coverage.

### What A–F established

| Work | Evidence and boundaries |
| --- | --- |
| A · `2c542762` | Two clients race for a courier job. Both loaders passed four rounds. The Payment Board buffer remains public by design, so a nearby player can take cargo. The smoke reports this gap. |
| B · `cd1bf9ab` | Up to four lots share one buyer. The example reconciles incoming iron through 32 → 25 → 25 → 13 → 0, per-lot fees and rewards, reversed settlement and reload. The injected whole-index wipe reduced to `list:1:5 sell:1 list:2:28 sell:2 assign:2`. Version 1 contract traces retain their meaning. |
| C · `24d7d6d1` | A separate tourism ledger exercises dwell, batch payments, bonuses, claims and reloads. A rounding fix restores 31 emeralds for a batch of 3 visitors travelling 3,100 blocks in total under the tested settings. |
| D · `1c19ba3b` | Each loader logged three passing destination unload cases. The reloaded centre retained waiting cargo and linked to the original town. A missed unload is inconclusive. Autonomous town decisions and a player carrying cargo remain outside the fixture. |
| E · `9fffa25d` | The feature matrix separates verdicts from balance advice. Common runs now also record the starting revision and check for a clean tree at both ends. Results with missing provenance cannot earn a pass. |
| F · `bde0d3d8` | With 2 visitors and 800 blocks pending at normal stop, the resumed town and final audit matched the paid control. One 8-emerald fare, +2 treasury, stable IDs within each world and no duplicate during either 13-second watch. The contributor also reported detecting both disabled flush and missing loader hook on both loaders. |

**Live evidence from the contributor's checkout.** At `bde0d3d8` in `/home/az/project/bc-claude-quests`, the report confirmed both loaders passed contract restart, multiplayer and tourism restart. The chunk logs also recorded `CHUNK_PASS` for `forge-X9rG2kTH` and `fabric-TR97v126`. Of these live checks only tourism restart was rerun during integration. Use `./bc-test world both --offline`, `bash tools/verify-chunk-unload.sh both --offline` and the [multiplayer smoke](tools/multiplayer-smoke.sh) to refresh the others. Run Gradle jobs sequentially across worktrees that share Loom caches. Concurrent fault builds previously damaged that cache.

**What F leaves open.** The test places tourists at the destination platform with 400 blocks of travel each. Acceptance and payment run through the mod. The test disables production, contracts, trading and research. It provides no evidence about riding, in-flight persistence, abrupt crashes, multiplayer claims or autonomous demand. The headless walk documents loss of a still-unpaid batch on a simulated crash. Keep the controlled stop check as an independent regression when adding real rides.

## Earlier contract evidence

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
