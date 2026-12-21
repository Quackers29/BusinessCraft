# BusinessCraft testing handoff

**Next assignment — [verify safe boarding and compare real trip times](TESTING_PLAN.md#next-major-assignment-for-another-ai).** See [rail commands](tools/economy-lab.md#rail-calibration).

Keep this under about 50 lines. Replace older runs, retain up to three open findings and put permanent lessons into tests. Previous evidence is recorded at `7c8fc537`, `b6e838a6` and `9718611a`.

## Common verification on `codex/economy-lab`

- `d3bc89e8` passed `./bc-test verify --offline` with 2,060 JVM tests, five skipped and zero failures. All five walks accounted for 720 actions apiece. All four domains have unit, stateful and codec evidence.
- [Production](tools/contract-testing.md#production-across-interruptions) adds a mill with an independent integer ledger. The default 720 actions and 10,000 at seed 91001 passed. Removing carry or progress from the saved tag triggered distinct failures. The carry witness shrank to `supply step step step reload`.
- [Replay any registered scenario](tools/contract-testing.md#read-the-smallest-evidence-first) with `./bc-test replay FILE --offline`. Inspect `common/build/verification/result.json` before opening logs. The [research walk](tools/contract-testing.md#research-and-upgrades) then added school prerequisites, scaled costs, capacity and a missing-project fault. A paired 10,000 actions per arm at seed 401 covered 50 transitions.
- With the four original adapters, `./bc-test explore --offline` found 153 transitions in fresh walks, 154 guided and 157 combined. All 157 replayed in 42 cases totalling 524 actions. At `--seed 782 --steps 5000` the union was 163 in 459 replay actions. The fresh arm alone found all 163 on that seed. Keep both strategies and measure their cost.
- [Split-price regressions](common/src/test/java/com/quackers29/businesscraft/town/components/TownUpgradeModifiersTest.java) reproduced underpayment on three custom CSV prices. A five-wood purchase started with just three units. Exact stock counts and combined spend checks now protect AI choices, UI and purchases. Bundled prices are unchanged.

## Live progression

The [three-boot check](tools/contract-testing.md#production-and-research-on-a-dedicated-server) passed on both loaders at `d3bc89e8`. Both half-unit balances and four seconds of paid research survived. Both towns finished with six wood, three planks and one upgrade. Normal stops only.

## Rail calibration

The original network checks passed on Forge and Fabric at `6ecd31bb`. Nine faulty saved traces were rejected. The following are historical controls. No gameplay or balance changes.

### Paired 12-run `protect-inbound` matrix (`120-chain`, `6ecd31bb`, `dirty: false`)

`bash tools/verify-rail-calibration.sh protect-pair 120-chain --offline` — **12/12 PASS**, all 3 arm comparisons **ELIGIBLE** under `--strict`. Reports under `common/build/rail-calibration/arm-*-120-chain-20261219134337.json`.

| Arm | Runs (F/Fa) | Paid | Re-boards | Multi-board acc. | Same-tick reuses | Max bounce (all / acc.) | `on_foot_blocks > 0` | Treasury | `raw_distance` |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | --- |
| `hold` | 4 (2/2) | 23 | 19 | 9 | 20 | 13.044–14.044 / 13.044–14.044 | 9 | 2.3 | 107.004–134.073 |
| `remove-empty` | 4 (2/2) | 23 | 19 | 9 | 20 | 13.044–14.044 / 11.045–14.044 | 9 | 2.3 | 107.004–134.067 |
| `protect-inbound` | 4 (2/2) | **33** | **0** | **0** | **0** | **0.000 / 0.000** | **0** | **3.3** | **107.004–119.048** |

Discarding a terminating cart *inside `onTouristDismounted`* (before `PlatformTouristService.tickTown` calls `mountTouristsToVehicles` on the same tick) eliminated 100% of re-boards, same-tick seat reuses and eject-snap `on_foot_blocks`, kept all 11 routes open, and raised throughput 23 → 33 paid riders (+43.5%) in the same 1800-tick window. Post-tick `remove-empty` behaved identically to `hold`.

### Matched scheduled service (`120-chain`, `headwayTicks=600`, `windowTicks=2400`, `protect-inbound`)

`bash tools/verify-rail-calibration.sh scheduled-compare control 120-chain --offline` — **3/3 PASS**, **ELIGIBLE**. The table preserves the original raw clocks. Re-reading the saved events with the corrected reader produced `common/build/rail-calibration/scheduled-compare-control-120-chain-20261219140811-normalized.json`. No new server or test suite was run for this correction.

| Engine | `ticks` | `drain_ticks` | `real_wall_ms` | `economy_sim_ms` | `sim_ms` | Slots (`off/emp/blk/occ/done/unfin`) | Paid | Treasury |
| --- | ---: | ---: | ---: | ---: | ---: | --- | ---: | ---: |
| `headless` | 2400 | 0 | 2,088 | 2,400,120 | 2,400,120 | `44/0/0/44/33/11` | 33 | 3.3 |
| `forge` | 2520 | 120 | 125,532 | 2,520,000 | 126,000 | `44/0/0/44/33/11` | 33 | 3.3 |
| `fabric` | 2520 | 120 | 125,439 | 2,520,000 | 126,000 | `44/0/0/44/33/11` | 33 | 3.3 |

## Open findings

1. **Gameplay fix belongs in a separate PR.** `PlatformTouristService.tickTown` calls `processVisitors` (line 97) then `mountTouristsToVehicles` (line 102) on the same tick; `protect-inbound` proves preventing reuse before line 102 stops every bounce and raises throughput. Still untested outside the scripted showcase (ordinary minecart / short A→B→C return service).
2. **Throughput now agrees.** All three used 2,400 service ticks, 44 offered slots, 33 paid arrivals and 11 unfinished journeys. Excluding the live 120-tick drain yields 49.5 paid passengers, 49.5 emeralds and 4.95 treasury per economy hour for each. The earlier +1,804.8% discrepancy came from incompatible denominators. The timing checker re-read 33 complete rides per engine. Both loaders averaged 146.061 / 472 / 68 economy seconds for wait after boarding / movement / dwell. The earlier virtual trace combined travel and dwell. A fresh headless control split its 20 seconds into 17.667 scheduled movement, 2 dwell and 0.333 until the next step. Keep settings unchanged pending other topologies.
3. **Distance attribution remains open.** Protected trips recorded 107.004–119.048 blocks versus 106 headlessly. A zero on-foot subtotal alone cannot attribute that difference to mounting. Sample positions across the transition before changing distance policy.

Keep the unpaid-batch crash window, concurrent claims and public Payment Board pickup on the reliability backlog. See [the improvement list](tasks/toImprove.md).
