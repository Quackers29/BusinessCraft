# Side quest F — Do pending tourist fares survive a real server stop?

**Goal** — Prove on Forge and Fabric that a group accepted just before a clean shutdown gets paid exactly once, including the destination bonus. The headless `TourismWalk.stop` calls `flush()` itself. A missing or late loader shutdown hook could pass that test.

**Starting point** — Branch from `claude/testing-quests-ace` at `1c19ba3b` or a later integration commit containing it. Check with `git merge-base --is-ancestor 1c19ba3b HEAD`. Use your own worktree. Leave branch integration and the shared verifier's Git revision fields to the integrator.

## Build one matched pair

Reuse `bc_disposable_server` in `tools/common-lib.sh` and the three-process pattern in `tools/verify-contract-restart.sh`. Add a separate showcase scenario and `tools/verify-tourism-restart.sh`. Give each case a fresh loopback-only world. Reopen that same save for its second and third boots.

Use `TourismWalkTest` as the configuration reference. Set linear fares, 100 blocks per emerald, a 100-block minimum, milestones off and a 25% treasury bonus. Give the destination room for the bonus. Start with two visitors from one origin, each credited with 400 blocks. Check the credited distance after clamping. Measure deltas from starting balances.

| Boot | Control | Shutdown case |
| --- | --- | --- |
| 1 · Seed | Let the batch settle normally, then stop. | Confirm both arrivals are pending with no payment yet. Immediately request a normal stop. |
| 2 · Resume | Inspect the saved town before adding visitors. | Inspect the saved town before adding visitors. |
| 3 · Audit | Recheck after a second clean stop with no new arrivals. | Recheck after a second clean stop with no new arrivals. |

**Both worlds must show the same result on boots 2 and 3** — two paid visitors, one open fare worth **8 emeralds**, and **2 extra treasury emeralds**. Check the same town ID, reward ID and amount across restarts. Wait through another normal processing window to catch delayed duplicates.

## Make the test trustworthy

- Use the destination's real `PlatformTouristService` runtime. Follow `VisitorProcessingHelper`, `TownManager.onServerStopping` and the loader callbacks in `BusinessCraftForge` and `BusinessCraftFabric`. Script arrivals if necessary and state where the fixture enters gameplay.
- Keep the platform ticking until shutdown. Losing the last ticking interface can also flush the batch. Record pending count and payment state at shutdown entry. If the timer or an unload paid first, report **inconclusive**. Never call the flush routine from the scenario or restore money from a side file.
- In a disposable test build, bypass the shutdown flush. The shutdown case must fail while the control passes. Revert the injected fault and retain the reproduction.
- Store phase logs and provenance under `common/build/verification/tourism-restarts/`. Extend `tools/evidence_report.py` and its synthetic tests so only complete, matching runs count for tourism restart. A contract restart, codec reload or missing phase cannot turn this cell green.

## Return to the integrator

Run `bash tools/verify-tourism-restart.sh both --offline`, `python3 tools/test_economy_evidence.py` and `python3 tools/evidence_report.py`. Return the commit, per-loader results, phase log paths and the fault demonstration. Flag any gameplay fix separately. Abrupt crashes, player claims and multiplayer races are separate quests.
