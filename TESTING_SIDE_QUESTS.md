# BusinessCraft testing side quests

**Next assignment — [F. Tourist fares across a real server restart](TESTING_SIDE_QUEST_F.md).** A–E below are the original briefs. Their implementations are on `claude/testing-quests-ace` through `1c19ba3b`.

Pick **one** quest per contributor. Start from `codex/economy-lab` at `2471c62a` or later. Use a separate branch and worktree. Run commands from the repository root in Bash or WSL with Java 17 and Python 3. Add `--offline` when dependencies are cached.

**Start with A and B.** They cover the biggest known contract gaps. C and E can run independently. D needs a dedicated server. The [testing plan](TESTING_PLAN.md), [handoff](TESTING_HANDOFF.md) and [contract guide](tools/contract-testing.md) give the wider context. Check current code before assuming behaviour.

## A. Two players claim one courier job

**Start with** `MultiplayerSmokeServer`, `MultiplayerSmokeClient`, `AcceptCourierContractPacket` and [the client comparator](tools/mp-smoke-compare.py).

Put both players in reach of the seller with valid contract board menus open. Have both request the same job. Record the server's processing order, then repeat with the order reversed. Retry the losing request. Have the winner collect and deliver the cargo. Try disconnecting before pickup as a separate case.

**Done when** the server and both clients agree on one assignee, only the winner can collect, and one completed delivery produces exactly one reward. Prove both requests reached the server. Preserve the existing out-of-reach checks. Run `bash tools/multiplayer-smoke.sh both`.

## B. Multiple contracts share the same inventory

**Start with** `ContractWalk`, `ContractBoardInTransitIndexTest` and `InTransitIndex`. Put the first fixture in a new contract test class.

Sell two iron lots of 20 and 12 to the same buyer. Deliver 7 from the first, reload, settle the second, then let the first fall back to mail. Retry the original courier delivery. Add cancellation before sale and reverse the settlement order.

**Done when** incoming iron follows **32 → 25 → 25 → 13 → 0**, the buyer receives exactly 32, and fees and rewards reconcile per contract ID. Generate variations with stable lot labels. Preserve version 1 replay files. Run `./bc-test verify` and include a focused replay.

## C. Stateful tourist payments

**Start with** `StatefulWalk.Machine`, `VisitBufferFlushTest`, `VisitorProcessingHelper` and `ArrivalReward`. Build a new tourism adapter under the test sources.

Generate arrivals from two origins, repeated flushes, a second legitimate trip and reloads before and after payment. Check which pending data is actually persisted. Use small, independently calculated examples. Track the fare and optional destination bonus separately.

**Done when** a repeated flush cannot pay twice, a later valid trip still pays, and a disabled bonus leaves fares intact. Demonstrate detection of a deliberately duplicated credit in a disposable fixture. Return a seed and reduced trace. Run `./bc-test verify`.

## D. Unload a destination during delivery

**Start with** `ContractRestartScenario` and [the restart launcher](tools/verify-contract-restart.sh). Create a separate scenario in a disposable world.

Put the buyer outside spawn and player loading distance. Deliver part of a shipment, observe the destination chunk unload, finish delivery and reload the chunk. Compare against a continuously loaded control. Keep abrupt process termination as a separate follow-up.

**Done when** logs prove the chunk was genuinely unloaded, the town centre reconnects to the same town, and stock, transit and payment reconcile exactly once. An unload that never happened is inconclusive. Provide a one-command replay and rerun `./bc-test world both` as a regression check.

## E. Small, trustworthy coverage report

**Start with** [the verifier](tools/verify-economy.py) and `common/build/verification/`. Build a standalone reader with synthetic test inputs.

Summarise evidence for contracts, tourism and production across unit, stateful, codec reload, server restart and multiplayer checks. Include the run ID, revision, loader and evidence path where available. Treat unavailable provenance as unknown.

**Done when** stale or missing files cannot turn a check green, a scripted courier assignment cannot count as multiplayer, and a rejected tuning candidate can accompany passing correctness checks. Return compact text, JSON and a command that tests the reader without launching Minecraft.

## Return with your branch

Include the commit, exact command, observed result, smallest failing example if applicable and remaining gaps. Keep bulky logs in build output. Coordinate edits to shared runners and production code with the integrator. Leave shared plans and baseline updates to the integrator.
