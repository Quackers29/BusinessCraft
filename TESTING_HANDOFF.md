# BusinessCraft testing handoff

**Next assignment — fix terminating-cart seat reuse in a separate gameplay PR, unify `sim_ms` time bases, and expand to `26c-islands` / `26c-bypass` / `120-columns`.** See [rail commands](tools/economy-lab.md#rail-calibration) and [walk and restart guide](tools/contract-testing.md).

Keep this under about 50 lines. Replace older runs, retain up to three open findings and put permanent lessons into tests. Previous evidence is recorded at `7c8fc537`, `b6e838a6` and `9718611a`.

## Separate station movement & matched service on `feat/separate-station-movement`

Clean commits `ea9f2a25` and `6ecd31bb` require `depart` and `cart_arrive` on v2 physical rides, validate `distance_breakdown` subtotals against `raw_distance`, tighten strict comparison eligibility, add a showcase-only `protect-inbound` control (discarding terminating carts inside `onTouristDismounted` before `mountTouristsToVehicles` runs), and add matched scheduled departure slots (`headwayTicks` / `headwayMs`) with per-link slot summaries and separate time bases (`ticks`, `window_ticks`, `drain_ticks`, `real_wall_ms`, `economy_sim_ms`). Production gameplay code, fare policy, defaults and balance baselines are unchanged.

### Latest verification (at clean `6ecd31bb`)

- `./bc-test verify --offline`: **PASS** — 2,045 JVM tests, 0 failures, 5 skipped (38.2s), run `7afed0c038b14cf09b3462f2a38e8865`, 720 contract actions passed. Includes `BounceDistanceConsequenceTest` (5/5), `RailCalibrationRegressionTest` (2/2), and `test_rail_calibration.py` (18/18).
- Fault proofs against saved Forge v2 trace (`forge-control-120-chain-hold-bounce-r2-20261219103549-2aea11`): **9/9 caught** — `dup-fare`, `drop-fare`, `bad-vid`, `bad-board-link`, `bad-riding-subtotal` → FAIL (exit 1); `no-board`, `no-dismount`, `no-depart`, `no-cart-arrive` → INCONCLUSIVE (exit 3).
- Original `verify-network 120-chain`: **Forge PASS** (`common/build/rail-check.PkGmvcdz/`, 11 arrivals, 11 fares, 8 deliveries, 1 research); **Fabric PASS** (`common/build/rail-check.YJiNnheB/`, 11 arrivals, 11 fares, 1 delivery, 1 research).

### Paired 12-run `protect-inbound` matrix (`120-chain`, `6ecd31bb`, `dirty: false`)

`bash tools/verify-rail-calibration.sh protect-pair 120-chain --offline` — **12/12 PASS**, all 3 arm comparisons **ELIGIBLE** under `--strict`. Reports under `common/build/rail-calibration/arm-*-120-chain-20261219134337.json`.

| Arm | Runs (F/Fa) | Paid | Re-boards | Multi-board acc. | Same-tick reuses | Max bounce (all / acc.) | `on_foot_blocks > 0` | Treasury | `raw_distance` |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | --- |
| `hold` | 4 (2/2) | 23 | 19 | 9 | 20 | 13.044–14.044 / 13.044–14.044 | 9 | 2.3 | 107.004–134.073 |
| `remove-empty` | 4 (2/2) | 23 | 19 | 9 | 20 | 13.044–14.044 / 11.045–14.044 | 9 | 2.3 | 107.004–134.067 |
| `protect-inbound` | 4 (2/2) | **33** | **0** | **0** | **0** | **0.000 / 0.000** | **0** | **3.3** | **107.004–119.048** |

Discarding a terminating cart *inside `onTouristDismounted`* (before `PlatformTouristService.tickTown` calls `mountTouristsToVehicles` on the same tick) eliminated 100% of re-boards, same-tick seat reuses and eject-snap `on_foot_blocks`, kept all 11 routes open, and raised throughput 23 → 33 paid riders (+43.5%) in the same 1800-tick window. Post-tick `remove-empty` behaved identically to `hold`.

### Matched scheduled service (`120-chain`, `headwayTicks=600`, `windowTicks=2400`, `protect-inbound`)

`bash tools/verify-rail-calibration.sh scheduled-compare control 120-chain --offline` — **3/3 PASS**, **ELIGIBLE**. Report: `common/build/rail-calibration/scheduled-compare-control-120-chain-20261219140811.json`.

| Engine | `ticks` | `drain_ticks` | `real_wall_ms` | `economy_sim_ms` | `sim_ms` | Slots (`off/emp/blk/occ/done/unfin`) | Paid | Treasury |
| --- | ---: | ---: | ---: | ---: | ---: | --- | ---: | ---: |
| `headless` | 2400 | 0 | 2,088 | 2,400,120 | 2,400,120 | `44/0/0/44/33/11` | 33 | 3.3 |
| `forge` | 2520 | 120 | 125,532 | 2,520,000 | 126,000 | `44/0/0/44/33/11` | 33 | 3.3 |
| `fabric` | 2520 | 120 | 125,439 | 2,520,000 | 126,000 | `44/0/0/44/33/11` | 33 | 3.3 |

## Open findings

1. **Gameplay fix belongs in a separate PR.** `PlatformTouristService.tickTown` calls `processVisitors` (line 97) then `mountTouristsToVehicles` (line 102) on the same tick; `protect-inbound` proves preventing reuse before line 102 stops every bounce and raises throughput. Still untested outside the scripted showcase (ordinary minecart / short A→B→C return service).
2. **`sim_ms` mixes two time bases.** Headless writes 20× `economy_sim_ms` (2,400,120) to `sim_ms` while Forge/Fabric write 1× real game time (126,000), inflating raw `arr/h` drift to +1804.8% even though per-link slots and revenue are identical (`44/33/11`, 33 fares, 3.3 treasury). Compare using `economy_sim_ms` / `window_ticks` once standardized in `rail_calibration.py`.
3. **Spawn-to-cart mount snap adds +3.3 to +9.0 blocks on `120-chain`.** Under `protect-inbound` every accepted rider had `on_foot_blocks = 0.0`, yet `raw_distance` was 107.004–119.048 vs 106.0 headless because `TouristEntity.tick()` includes the initial mount snap in the first 40-tick sample. Keep `BounceDistanceConsequenceTest` as the threshold guard until distance accounting separates station snaps from rail travel.

Keep the unpaid-batch crash window, concurrent claims and public Payment Board pickup on the reliability backlog. See [the improvement list](tasks/toImprove.md).
