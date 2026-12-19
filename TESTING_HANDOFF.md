# BusinessCraft testing handoff

**Next assignment — [separate station movement from paid travel, then match the service](TESTING_PLAN.md#next-major-assignment-for-another-ai).** Start with the same-tick seat reuse below. See [rail commands](tools/economy-lab.md#rail-calibration) and the [walk and restart guide](tools/contract-testing.md).

Keep this under about 50 lines. Replace older runs, retain up to three open findings and put permanent lessons into tests. Previous evidence is recorded at `7c8fc537` and `b6e838a6`.

## Journey integrity on `codex/economy-lab`

Integrated `feat/journey-integrity` through `9718611a`. The reader checks route, vehicle and final exit, including acceptance followed by exit in the same tick. Version 2 records departure, cart arrival, actual dismount and sampled movement. Attempts have unique directories and metadata. Gameplay fare and distance rules are unchanged.

### Latest verification

- `./bc-test verify --offline` at clean `b6e838a6` recorded 2,044 JVM tests total, 0 failures, 5 skipped in 38.1 seconds, plus 48 economy and 14 rail Python tests. Run ID `4cd85b4c4aa646e7ad568a34b3181099`. This isolated rerun supersedes overlapping Gradle jobs.
- Re-reading the six saved fault traces gave the expected four failures (duplicate or lost fare, wrong vehicle or boarding link) and two inconclusive results (missing boarding or dismount).
- At `9718611a`, the original `verify-network 120-chain` passed on Forge (`common/build/rail-check.c6YgaCJe/`) and Fabric (`common/build/rail-check.1OtBtfNi/`). Each had 11 arrivals, 11 fares and a completed research project. Forge delivered one contract and Fabric delivered 12.
- An earlier v2 headless control paid 284 fares and +28.4 treasury using a different service interval. Its throughput cannot be compared directly to the live runs. Earlier milestones include the clean tourism restart at `f82cdbe2` and the 300-hour baseline at `3d148f38`. Rerun the [release checks](TESTING_PLAN.md#release-and-port-exit-criteria) on the candidate revision.

### Paired 120-chain experiment

`CAL_TICKS=1800 CAL_MIN_TRIPS=1 bash tools/verify-rail-calibration.sh paired-bounce 120-chain --offline` produced eight clean runs. Both four-run comparisons passed. Under `common/build/rail-calibration/`, see `paired-hold-120-chain-20261219102744.json`, `paired-remove-empty-120-chain-20261219102744.json` and the corresponding `runs/*bounce-r*/calibration.jsonl`.

| Inbound cart | Forge repeats | Fabric repeats | Accepted riders who reused an arriving seat | Total fares |
| --- | --- | --- | --- | --- |
| Hold | 9, 9 | 9, 8 | 35 of 92 | 92 emeralds |
| Remove when empty | 8, 8 | 9, 9 | 34 of 92 | 92 emeralds |

Each run at `9718611a` paid 23 riders and credited +2.3 treasury. Count each accepted rider once. Join its earlier boarding to the same vehicle's previous passenger exit on the same tick, without departure for the new rider. All 69 multi-boarded arrivals met that definition. Raw and component distances agreed within 0.002 blocks. The re-boarded group recorded 1.041–1.715 blocks on foot. Live demand was uncontrolled.

## Open findings

1. **The control still permits reuse.** In Forge hold r1, vehicle 67 arrived from Goldport. A waiting Gateway rider boarded it at tick 661, exited at 773 with 8.005 blocks recorded, then boarded vehicle 164 at 1181 with 9.046. Check arrival processing before boarding in `PlatformTouristService.tickTown`. A later emptiness check can miss the vacancy. Test a protected cart and an ordinary return service outside the showcase.
2. **Payment impact depends on the boundary.** All 184 observed fares were one emerald each. The numerical fixture shows that adding eight blocks to 95 or 195 can change the fare, while 106 → 114 pays the same. Displacement is sampled every 40 ticks. Vehicle state at sample time cannot prove which movement caused each block or whether real players can exploit it. Check for a change in journey level separately.
3. **Reader gaps reproduced in memory on the Forge v2 smoke.** Removing all departures or cart arrivals, or adding 100 to each accepted rider's riding subtotal, still passed. A unique-ID repeat with changed inbound policy, changed departure delay, missing revision or unknown cleanliness still qualified for strict comparison. Make these cheap regressions before running another large matrix.

Keep the unpaid-batch crash window, concurrent claims and public Payment Board pickup on the reliability backlog. See [the improvement list](tasks/toImprove.md).
