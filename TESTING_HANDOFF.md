# BusinessCraft testing handoff

**Next assignment — [verify safe boarding and compare real trip times](TESTING_PLAN.md#next-major-assignment-for-another-ai).** See [rail commands](tools/economy-lab.md#rail-calibration).

## Common verification on `codex/economy-lab`

- Run `./bc-test verify --offline` and read `common/build/verification/result.json` for the current run. Each of the five walks should report its own actions. Use `python3 tools/evidence_report.py` before relying on earlier live results.
- [Config interactions](tools/economy-lab.md#during-development) found alternatives for 99/99 keys. Diagnosis exercised 786 isolated probes and 68,853 input pairs in 60 rows. Removing a row failed the independent recount.
- `./bc-test explain` surfaced five missing rules, then a wage floor dependency. Seven added checks include both wage bounds. Diagnosis now has 41 scenarios on 39 keys and 2,729 repeated context pairs. All 13 isolated mutations were caught. The other 60 keys still lack focused scenarios. Look for triggers in `coverage.withoutScenario` and use `./bc-test explain section.key` before writing another fixture.
- [Production](tools/contract-testing.md#production-across-interruptions) adds a mill with an independent integer ledger. The default 720 actions and 10,000 at seed 91001 passed. Removing carry or progress from the saved tag triggered distinct failures. The carry witness shrank to `supply step step step reload`.
- [Replay any registered scenario](tools/contract-testing.md#read-the-smallest-evidence-first) with `./bc-test replay FILE --offline`. Inspect `common/build/verification/result.json` before opening logs. The [research walk](tools/contract-testing.md#research-and-upgrades) then added school prerequisites, scaled costs, capacity and a missing-project fault. A paired 10,000 actions per arm at seed 401 covered 50 transitions.
- With the four original adapters, `./bc-test explore --offline` found 153 transitions in fresh walks, 154 guided and 157 combined. All 157 replayed in 42 cases totalling 524 actions. At `--seed 782 --steps 5000` the union was 163 in 459 replay actions. The fresh arm alone found all 163 on that seed. Keep both strategies and measure their cost.
- [Split-price regressions](common/src/test/java/com/quackers29/businesscraft/town/components/TownUpgradeModifiersTest.java) reproduced underpayment on three custom CSV prices. A five-wood purchase started with just three units. Exact stock counts and combined spend checks now protect AI choices, UI and purchases. Bundled prices are unchanged.

- The [three-boot check](tools/contract-testing.md#production-and-research-on-a-dedicated-server) passed on both loaders at `d3bc89e8`. Both half-unit balances and four seconds of paid research survived. Both towns finished with six wood, three planks and one upgrade. Normal stops only.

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

### Matched scheduled service (`headwayTicks=600`, `windowTicks=2400`, `protect-inbound`)

Run `bash tools/verify-rail-calibration.sh scheduled-compare control PLAN --offline`. Both comparisons passed on headless, Forge and Fabric. Times are economy seconds per completed journey, excluding the live drain.

| Plan | Slots / completed / unfinished per engine | Live wait after board / movement / dwell | Virtual movement / dwell / step delay |
| --- | --- | --- | --- |
| `120-chain` | 44 / 33 / 11 | 146.061 / 472 / 68 | 17.667 / 2 / 0.333 on fresh headless control |
| `120-columns` at `06cd9c35` | 32 / 24 / 8 | 144.167 / 472 / 68 | 17.667 / 2 / 0.333 |


## Open findings

1. **Gameplay fix belongs in a separate PR.** `PlatformTouristService.tickTown` calls `processVisitors` (line 97) then `mountTouristsToVehicles` (line 102) on the same tick; `protect-inbound` proves preventing reuse before line 102 stops every bounce and raises throughput. Still untested outside the scripted showcase (ordinary minecart / short A→B→C return service).
2. **Matching counts conceal different timings.** On `120-chain` each engine delivers 49.5 passengers per economy hour after excluding the live drain. Both layouts show virtual journeys much shorter than physical minecart journeys. Add demand and recovery checks before changing schedules or balance.
3. **Distance attribution remains open.** Protected trips recorded 107.004–119.048 blocks versus 106 headlessly. A zero on-foot subtotal alone cannot attribute that difference to mounting. Sample positions across the transition before changing distance policy.

Keep this handoff under about 50 lines with at most three open findings. Keep the unpaid-batch crash window, concurrent claims and public Payment Board pickup on the reliability backlog. See [the improvement list](tasks/toImprove.md).
