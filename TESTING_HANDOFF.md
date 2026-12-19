# BusinessCraft testing handoff

**Next assignment — [separate station movement from paid travel, then match the service](TESTING_PLAN.md#next-major-assignment-for-another-ai).** Start with the same-tick seat reuse below. See [rail commands](tools/economy-lab.md#rail-calibration) and the [walk and restart guide](tools/contract-testing.md).

Keep this under about 50 lines. Replace older runs, retain up to three open findings and put permanent lessons into tests. Previous evidence is recorded at `7c8fc537` and `b6e838a6`.

## Journey integrity on `codex/economy-lab`

Integrated `feat/journey-integrity` through `9718611a`. The reader checks route, vehicle and final exit, including acceptance followed by exit in the same tick. Version 2 records departure, cart arrival, actual dismount and sampled movement. Attempts have unique directories and metadata. Gameplay fare and distance rules are unchanged.

### Latest verification

- `./bc-test verify --offline` at clean `5b280edb` recorded 2,045 JVM tests total, 0 failures, 5 skipped in 38.9 seconds, plus 48 economy and 14 rail Python tests. Run ID `4911d763aaf143d39537659eab5388cc`. Includes the new XP boundary regression.
- Re-reading the six saved fault traces gave the expected four failures (duplicate or lost fare, wrong vehicle or boarding link) and two inconclusive results (missing boarding or dismount).
- At `9718611a`, the original `verify-network 120-chain` passed on Forge (`common/build/rail-check.c6YgaCJe/`) and Fabric (`common/build/rail-check.1OtBtfNi/`). Each had 11 arrivals, 11 fares and a completed research project. Forge delivered one contract and Fabric delivered 12.
- An earlier v2 headless control paid 284 fares and +28.4 treasury using a different service interval. Its throughput cannot be compared directly to the live runs. Earlier milestones include the clean tourism restart at `f82cdbe2` and the 300-hour baseline at `3d148f38`. Rerun the [release checks](TESTING_PLAN.md#release-and-port-exit-criteria) on the candidate revision.

### Paired 120-chain experiment

`CAL_TICKS=1800 CAL_MIN_TRIPS=1 bash tools/verify-rail-calibration.sh paired-bounce 120-chain --offline` produced eight clean runs. Both four-run comparisons passed. Under `common/build/rail-calibration/`, see `paired-hold-120-chain-20261219102744.json`, `paired-remove-empty-120-chain-20261219102744.json` and the corresponding `runs/*bounce-r*/calibration.jsonl`.

| Inbound cart | Forge repeats | Fabric repeats | Accepted riders who reused an arriving seat | Total fares |
| --- | --- | --- | --- | --- |
| Hold | 9, 9 | 9, 8 | 35 of 92 | 92 emeralds |
| Remove when empty | 8, 8 | 9, 9 | 34 of 92 | 92 emeralds |

Each run at `9718611a` paid 23 riders and credited +2.3 treasury. There were 149 re-board events across all journeys (18–19 per run, none at Starterton). Of the 184 accepted riders, 69 boarded more than once. All 69 reused an inbound seat on the previous passenger's exit tick without departing on that cart. Live demand was uncontrolled.

The largest distance increase between boardings was 14.044 blocks on an unfinished trip. Among accepted riders the maximum was 13.044. Of the 69 re-boarded arrivals, 68 recorded 1.041 blocks on foot and one recorded 1.715. Raw and component totals agreed within 0.002 blocks.

## Open findings

1. **The control still permits reuse.** In Forge hold r1, vehicle 67 arrived from Goldport. A waiting Gateway rider boarded it at tick 661, exited at 773 with 8.005 blocks recorded, then boarded vehicle 164 at 1181 with 9.046. Check arrival processing before boarding in `PlatformTouristService.tickTown`. A later emptiness check can miss the vacancy. Test a protected cart and an ordinary return service outside the showcase.
2. **Progression and fares.** All 184 accepted distances (107.004–133.068 blocks) paid one emerald and map to 2 displayed XP at rank 1 under the saved 500-block first threshold. This is a [formula calculation](common/src/main/java/com/quackers29/businesscraft/economy/JourneyProgress.java), without direct XP telemetry. The [numerical fixtures](common/src/test/java/com/quackers29/businesscraft/town/data/BounceDistanceConsequenceTest.java) show that adding eight blocks to 95 or 195 can increase payment. At 145 → 153 the displayed XP rises from 2 to 3 while rank, payment and bonus stay fixed. The 40-tick samples alone cannot isolate mounting or ejection from other movement.
3. **Reader gaps reproduced in memory on the Forge v2 smoke.** Removing all departures or cart arrivals, or adding 100 to each accepted rider's riding subtotal, still passed. A unique-ID repeat with changed inbound policy, changed departure delay, missing revision or unknown cleanliness still qualified for strict comparison. Make these cheap regressions before running another large matrix.

Keep the unpaid-batch crash window, concurrent claims and public Payment Board pickup on the reliability backlog. See [the improvement list](tasks/toImprove.md).
