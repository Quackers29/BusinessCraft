# Production retune plan (from PR #42 decisions)

Status: **plan only, not started, very low priority.** Decisions by Gareth, 2 Dec 2026, answering the seven questions in PR #42 (production working review).

## Decisions

1. **CSV minutes are real minutes.** One CSV minute equals one real minute. The current bundled cycle times are debug speeds and need retuning.
2. **Timing and cost table accepted.** Use the PR #42 table as the starting point for the retune, including fixing costs that exceed caps (e.g. the 3000-food woodcutting cost against a 2000 cap).
3. **Only the town spends town goods on research.** Research costs come from the town's own stock.
4. **Towns run themselves.** The town does production, research, upgrades and contracts on its own. The player is only a courier between towns. No player-chosen research mode is needed.
5. **Basic Settlement gets a small amount of food.** It should give a small starting food supply instead of unlocking full farming for free.
6. **Upgrade levels replace each other, except storage.** For most nodes the current level's value is used and levels do not stack (matches the #44 no-compounding change). Storage cap upgrades are the exception: each level adds its capacity, so level 3 is the sum of levels 1 to 3.
7. **No dev world compatibility.** Pre-alpha: no legacy or migration code for existing worlds.

## Planned work (not started)

- **Step 2, CSV retune:** retune `productions`, `upgrades`, `items` and `biomes` CSVs to real-minute timings with the accepted cost table; make sure no cost exceeds its resource cap; replace Basic Settlement's free farming with a small food grant.
- **Step 3, UI numbers:** fix the wrong production and upgrade numbers in the town UI and make sure they refresh.
- **Step 4, research:** keep research town-driven (AI) only; drop the player-research idea from the review.
- **Step 5, town AI (priority, since towns run themselves):**
  - Don't buy border levels while food is at 0 or while the town is already full or every barn is full; weigh food and caps first.
  - Avoid the pop cap upgrade soft lock (it costs 2 tourist arrivals, impossible without a station or another town): skip or reprice it when arrivals can't happen.
  - Handle sells sitting with no bids when buyers lack emeralds, and border growth causing town overlaps later.

Use the production event log (`./gradlew productionSim`, `--production` showcase) from PR #46 to check each step.
