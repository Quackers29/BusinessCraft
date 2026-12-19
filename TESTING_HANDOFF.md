# BusinessCraft testing handoff

**Next assignment — [calibrate simulated tourism against real rail journeys](TESTING_PLAN.md#next-major-assignment-for-another-ai).** Start from the same `120-chain` layout on both loaders and in the lab. Trace one route to settlement, then remove and restore a connection. The plan has the milestones, working boundaries and acceptance checks. See the [lab guide](tools/economy-lab.md) and [walk and live checks](tools/contract-testing.md).

## Latest evidence

Keep this file under about 50 lines. Replace superseded runs, retain up to three open findings and move lasting lessons into the plan or regressions. Older measurements and the full A–F account are in Git at `31bc067f`.

A–F merged into `codex/economy-lab` at `23210740`. The common verifier began recording checkout provenance at `f82cdbe2`. No balance baselines changed during integration.

### Rechecked on the integrated branch at `f82cdbe2`

| Command | Observed outcome |
| --- | --- |
| `./bc-test verify --offline` | 2,037 JVM tests total, 0 failures, 4 skipped in 44.1 seconds. All 48 Python checks passed. Each of the three walks recorded 720 actions. |
| `bash tools/verify-tourism-restart.sh both --offline` | Forge `forge-kxDilHvX` and Fabric `fabric-LUa3i6EZ` passed both worlds, three boots each. Logs under `common/build/verification/tourism-restarts/`. |
| `python3 tools/evidence_report.py` | Contracts and tourism passed unit, stateful and codec reload. Production passed unit and codec reload. Tourism passed server restart. The other cells here were stale, unknown or missing. |

The common run ID was `49e4ee32a56749a0a45a894f3f58e7b1`. Start with `common/build/verification/evidence.json` and `result.json`. The report is local to one checkout. Earlier live checks below remain separate. The matrix has no chunk-unload column, and its contract stateful cell tracks the original walk. Check `shared-inventory/<run ID>/summary.json` separately. A single passing cell says which evidence was obtained, without asserting complete feature coverage.

**Earlier live checks.** The contributor's clean checkout at `bde0d3d8` passed contract restart, two-client smoke and tourism restart on both loaders. Chunk logs `forge-X9rG2kTH` and `fabric-TR97v126` each recorded three passing cases. Only tourism restart was rerun during integration. Refresh the others with `./bc-test world both --offline`, `bash tools/multiplayer-smoke.sh both` and `bash tools/verify-chunk-unload.sh both --offline`. Run sequentially.

**Latest recorded 300-hour baseline.** At `3d148f38`, `bash ./gradlew --offline :common:productionSim` passed with a halfway reload. Of 406 metrics, 379 were unchanged and 27 within tolerance. Repeat on the candidate revision, particularly after changes to precision, timing, transit or production. See the [release checklist](TESTING_PLAN.md#release-and-port-exit-criteria).

## Open findings

1. **Trip evidence.** The shutdown fixture places two visitors at the destination with 400 blocks each. Both restart worlds retained one 8-emerald fare and +2 treasury through the final audit. The contributor reported catching `no-flush` and `no-hook` on both loaders. Physical riding, autonomous demand and in-flight persistence need separate cases.
2. **Crash window.** The walk models loss of an accepted, unpaid batch on abrupt reload. A controlled stop pays it. A real process crash during that window and concurrent player claims remain untested.
3. **Courier access.** Competing clients resolve one job, but the Payment Board buffer is public by design. Nearby players can take the cargo. Keep the known gap visible in the smoke and see [the improvement list](tasks/toImprove.md).
