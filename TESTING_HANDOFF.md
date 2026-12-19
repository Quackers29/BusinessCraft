# BusinessCraft testing handoff

**Latest completed — passenger journey integrity & bounce isolation on `feat/journey-integrity` (from `codex/economy-lab` at `7c8fc537`).** All three checker false passes are closed, v2 leg telemetry (`depart`, `cart_arrive`, real `dismount`, `distance_breakdown`) is live, and the `hold` vs `remove-empty` paired matrix passed on both loaders. Next follow-on: match scheduled service between `SimTransit` and live carts, then expand to `26c-islands`, `26c-bypass`, and `120-columns`.

Keep this handoff under about 50 lines. Replace superseded measurements and retain up to three open findings. Older history lives in Git at `31bc067f`, `8048df5a`, and `7c8fc537`.

## Latest evidence (clean rev `9718611a`)

| Check | Result |
| --- | --- |
| `python3 -m unittest discover -s tools -p 'test_rail_calibration.py'` | 14/14 passed (wired into `./bc-test verify`). Covers all 3 closed false passes, v2 multi-boarding, legacy v1 readability, and strict comparison eligibility. |
| `BounceDistanceConsequenceTest` + `RailCalibrationRegressionTest` | 6/6 passed. Proves `+8m` bounce crosses `minPayoutDistance` (`95m→103m`: `0→1em`, `0→0.1` treasury) and step (`195m→203m`: `1→2em`, `0.1→0.2`), caps at `2× straightLine`, and inflates cumulative distance at `120-chain` defaults. |
| 6 fault proofs on real v2 Forge JSONL | All caught: `dup-fare`, `drop-fare`, `bad-vid`, `bad-board-link` → FAIL (1); `no-board`, `no-dismount` → INCONCLUSIVE (3). |
| `paired-bounce 120-chain` (8 immutable runs, `dirty=false`) | Both `paired-hold-120-chain-20261219102744.json` and `paired-remove-empty-120-chain-20261219102744.json` returned `correctness=PASS`, `comparison_eligible=True`, `paid=23`, `fare=23`, `treasury=2.3` on every run (Forge & Fabric, r1 & r2). |
| `bash tools/showcase-play.sh verify-network {forge,fabric} 120-chain` | Forge PASS (`11/11` visits, `1` delivery, `12` research_started); Fabric PASS (`11/11` visits, `12` deliveries, `12` research_started). |

- Earlier `v2` headless `control` passed (`paid=284`, `fare=284`, `treasury=28.4`). Runs live in immutable directories under `common/build/rail-calibration/runs/` with `metadata.json` (`full_revision`, `dirty`, `target_link`, `inbound_cart`, `depart_delay_ticks`, `demand_mode`).
- `./bc-test verify --offline` passed at `9718611a`: **2,044 JVM tests**, 0 failures, 5 skipped (48.3s), plus `test_economy*.py` and all 14 `test_rail_calibration.py` checks. Fare policy, production defaults, and balance baselines are unchanged.

## Open findings & recommendation

1. **Bounce root cause (disproved showcase-hold-only hypothesis).** Across all 8 runs, `Starterton` (no inbound line) had **0 re-boards**, while intermediate stations had **18–19 re-boards** in *both* `hold` (`[19, 18, 19, 19]`) **and** `remove-empty` (`[19, 19, 18, 18]`), gaining up to **`14.044` blocks**. Cause: on the same tick an incoming rider is accepted/removed, `PlatformTouristService` snaps a waiting tourist onto that empty arriving cart before `remove-empty` runs; once occupied it sits until `ARRIVAL_TICKS=160` and ejects. `TouristEntity.tick()` (`POSITION_UPDATE_TICKS=40`) counts both the **mount snap** (`+2.8–12.0` `riding_blocks`) and the **eject snap** (`+1.041` `on_foot_blocks` on every bounced rider, vs `0.0–0.875` single-board). **No emerald overpayment on `120-chain`** (all fares stayed 1 em), but cumulative town distance & tourist XP inflate, and threshold-adjacent trips overpay. *Recommendation:* ignore mount/eject snaps (or require sustained riding distance) in `TouristEntity` and/or prevent waiting tourists from boarding un-departing/arriving carts sharing a platform.
2. **Unmatched service & speed.** Live carts still run ~26–26.5s (`board`→`accept`, ~4.49 b/s) vs `SimTransit`'s 20.0s (6.0 b/s), and live dispatches on spawn at `TIME_SCALE=20` rather than a 120s simulated headway. Align service schedules and time bases before tuning economy settings.
3. **Not yet covered.** Ordinary non-scripted minecart bounce in-game, real process crash during the unpaid-batch window, concurrent player claims, and public Payment Board buffer pickup remain open (`tasks/toImprove.md`).
