# BusinessCraft testing handoff

**Next assignment — [prove which passenger journeys earn distance and fares](TESTING_PLAN.md#next-major-assignment-for-another-ai).** Start with three false passes in the checker. Then isolate re-boarding before drawing conclusions about the economy. See the [rail commands](tools/economy-lab.md#rail-calibration) and [walk and restart guide](tools/contract-testing.md).

Keep this handoff under about 50 lines. Replace superseded measurements and retain up to three open findings. Git holds the A–F history at `31bc067f` and the original rail report at `8048df5a`.

## Integrated rail calibration

Fast-forwarded `codex/economy-lab` from `8e38fa6b` through `8048df5a`. The four commits add the reader, telemetry, headless and live scenarios, showcase track clearance, regressions and handoff. The showcase moves obstructions away from the scripted rail. It leaves gameplay boarding and distance policy unchanged.

### Rechecked at `8048df5a`

| Check | Observation |
| --- | --- |
| `python3 -m unittest discover -s tools -p 'test_rail_calibration.py'` | 9 passed. Saved duplicate and dropped fare traces failed as expected. Missing boarding was inconclusive. |
| `bash tools/showcase-play.sh verify-network forge 120-chain` | PASS, 11/11 visits including Oasis → Goldport, 11 fares, 2 deliveries, 1 research completion. See `common/build/rail-check.apSD9SDR/`. |
| `bash tools/showcase-play.sh verify-network fabric 120-chain` | PASS, 11/11 visits, 11 fares, 4 deliveries, 1 research completion. See `common/build/rail-check.bzkFdCge/`. |
| `CAL_RUN_LABEL=handoff8048 bash tools/verify-rail-calibration.sh forge single-link 120-chain --offline` | Starterton → Timbermill passed. Three boarded, two paid, two emeralds and +0.2 treasury, one still in flight. Use the labelled run. The earlier unlabelled Forge trace was replaced by an inconclusive Oasis → Goldport diagnostic. |

### Earlier evidence checked during integration

- Common verification at `c2df1c9c` recorded 2,040 JVM tests total, 0 failures, 5 skipped in 38.5 seconds. Rail Python checks currently run separately.
- Under `common/build/rail-calibration/`, the six `control` traces and three `disconnect-restore` traces passed the current reader. Controls paid 284 headless and 23 per live run. After disruption the totals were 284 and 33 respectively. Paid counts repeated exactly within each source. Forge control r1 recorded `57defee2`, r2 recorded `c2df1c9c`. Treat these as exploratory observations across revisions.
- Tourism restart passed on both loaders at `f82cdbe2`. Contract restart, multiplayer and chunk unload passed at `bde0d3d8`. The 300-hour baseline at `3d148f38` had 379 unchanged metrics, 27 within tolerance and none outside. Refresh for a [release candidate](TESTING_PLAN.md#release-and-port-exit-criteria).

## Open findings

1. **False passes.** In memory, independently remove every `dismount`, change its vehicle ID, or replace the first accepted rider's boarding link with another declared link. All three variants still passed on both live `control-120-chain-r2` traces. The current event called `dismount` records cart arrival. The original files are intact.
2. **Re-boarding.** Across the four live controls, 33 of 92 accepted riders boarded multiple times. Their recorded distance grew by 2.484–13.044 blocks between first and last boarding. All 92 fares were one emerald each. These traces cannot isolate walking from mounting or establish overpayment. Preserve genuine transfers and test a threshold crossing.
3. **Unmatched service.** Live last-board-to-accept time was about 26–26.5 seconds versus 20 headlessly. Controls reported 862.5 versus 284 arrivals per simulation hour. The live clock uses server ticks while the economy runs accelerated. Dispatch on spawn, a simulated 120-second interval and different windows prevent a like-for-like throughput claim. Resolve these before tuning.
