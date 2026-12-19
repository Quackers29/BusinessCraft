# BusinessCraft testing handoff

**Latest completed — rail calibration on `feat/rail-calibration` (from `codex/economy-lab` at `31bc067f`).** Headless, Forge, and Fabric `120-chain` calibration now run via `tools/verify-rail-calibration.sh` and `tools/rail_calibration.py`. See the [living plan](TESTING_PLAN.md), [lab guide](tools/economy-lab.md), and [walk and live checks](tools/contract-testing.md).

## Latest evidence

Keep this file under about 50 lines. Replace superseded runs, retain up to three open findings and move lasting lessons into the plan or regressions. Older measurements and the full A–F account are in Git at `31bc067f`.

### Rail calibration at `c2df1c9c`

| Command | Observed outcome |
| --- | --- |
| `python3 -m unittest discover -s tools -p 'test_rail_calibration.py' -v` | 9/9 passed (0.005s). Covers JSONL/`CAL_EVENT` parsing, batching, fractional bonus, duplicate/dropped/wrong fare, distance cap, missing boarding → inconclusive, disconnect/restore, and re-board vs same-vehicle duplicate. |
| `./bc-test verify --offline` | 2,040 JVM tests passed, 0 failures, 5 skipped (incl. `RailCalibrationLab`) in 38.5s. `RailCalibrationRegressionTest` passed. |
| `bash tools/verify-rail-calibration.sh {forge,fabric} single-link 120-chain --offline` | Both PASS (`boarded=3 accepted=2 paid=2 fare=2 treasury=0.2`, exact `+0.1` fractional bonus isolated despite background money drift). |
| `control` repeats (`r1`, `r2`) × `headless`, `forge`, `fabric` | All 6 PASS with **0.0 spread** per source: headless `paid=284 fare=284 treasury=28.4 arr/h=284.0`; Forge & Fabric both `paid=23 fare=23 treasury=2.3 arr/h=862.5` (11/11 links, 96s). Report: `common/build/rail-calibration/compare-control-120-chain.json`. |
| `disconnect-restore` × `headless`, `forge`, `fabric` | All 3 PASS: headless `paid=284` (`5200t` → `14400t`); Forge `paid=33` (`901t` → `1701t`); Fabric `paid=33` (`781t` → `1581t`). Report: `common/build/rail-calibration/compare-disconnect-restore-120-chain.json`. |
| `bash tools/verify-rail-calibration.sh fault <dup-fare\|drop-fare\|no-board> <jsonl>` | Verified on headless and real Forge `single-link` JSONL: `dup-fare` → FAIL (1), `drop-fare` → FAIL (1), `no-board` → INCONCLUSIVE (3). |

**Prior baseline at `f82cdbe2` / `3d148f38`.** Tourism restart passed on both loaders (`forge-kxDilHvX`, `fabric-LUa3i6EZ`). Contract restart, two-client smoke, and chunk unloads (`forge-X9rG2kTH`, `fabric-TR97v126`) passed at `bde0d3d8`. The 300-hour `productionSim` passed at `3d148f38` (379 unchanged, 27 within tolerance, 0 beyond). Repeat `verify-network` after merging the showcase track fix; earlier `120-chain` baselines failed 10/11 when a template village pig blocked `Oasis>Goldport` (fixed showcase-only in `c2df1c9c`).

## Open findings

1. **Simulated vs live rail drift.** On `120-chain`, live Forge and Fabric carts consistently take **26.0–26.5s** (`board`→`accept`, ~23.6s ride = ~4.49 b/s) vs `SimTransit`'s **20.0s** (`6.0 b/s`, `+30–32.5%`). Live `arr/h` is `+159–321%` higher because carts dispatch on spawn at `TIME_SCALE=20` rather than `SimTransit`'s `120s` simulated headway. Remaining topologies (`26c-islands`, `26c-bypass`, `120-columns`) and matched-headway runs are follow-up work.
2. **Station bounce / re-board distance inflation.** Waiting tourists at intermediate stations board empty *arriving* carts during the 60-tick `ARRIVED` hold, get ejected with `+2.1–6.7` free blocks, and re-board the outgoing cart (`17–24` re-boards per 96–121s run; `sawford>granary` reached `+18.9%` credited distance; one blocked `oasis>goldport` rider bounced 9 times for `24.1` free blocks). Flagged in `totals.reboards`; production behavior left unchanged for owner review.
3. **Crash window & courier access.** Real process crash during the unpaid-batch window, concurrent player claims, and public Payment Board buffer pickup remain open (`tasks/toImprove.md`).
