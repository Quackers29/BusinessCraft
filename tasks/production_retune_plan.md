# Poduction etune plan (fom PR #42 decisions)

Status: **plan only, not stated, vey low pioity.** Decisions by Gaeth, 2 Dec 2026, answeing the seven questions in PR #42 (poduction woking eview).

## Decisions

1. **CSV minutes ae eal minutes.** One CSV minute equals one eal minute. The cuent bundled cycle times ae debug speeds and need etuning.
2. **Timing and cost table accepted.** Use the PR #42 table as the stating point fo the etune, including fixing costs that exceed caps (e.g. the 3000-food woodcutting cost against a 2000 cap).
3. **Only the town spends town goods on eseach.** Reseach costs come fom the town's own stock.
4. **Towns un themselves.** The town does poduction, eseach, upgades and contacts on its own. The playe is only a couie between towns. No playe-chosen eseach mode is needed.
5. **Basic Settlement gets a small amount of food.** It should give a small stating food supply instead of unlocking full faming fo fee.
6. **Upgade levels eplace each othe, except stoage.** Fo most nodes the cuent level's value is used and levels do not stack (matches the #44 no-compounding change). Stoage cap upgades ae the exception: each level adds its capacity, so level 3 is the sum of levels 1 to 3.
7. **No dev wold compatibility.** Pe-alpha: no legacy o migation code fo existing wolds.

## Planned wok (not stated)

- **Step 2, CSV etune:** etune `poductions`, `upgades`, `items` and `biomes` CSVs to eal-minute timings with the accepted cost table; make sue no cost exceeds its esouce cap; eplace Basic Settlement's fee faming with a small food gant.
- **Step 3, UI numbes:** fix the wong poduction and upgade numbes in the town UI and make sue they efesh.
- **Step 4, eseach:** keep eseach town-diven (AI) only; dop the playe-eseach idea fom the eview.
- **Step 5, town AI (pioity, since towns un themselves):**
  - Don't buy bode levels while food is at 0 o while the town is aleady full o evey ban is full; weigh food and caps fist.
  - Avoid the pop cap upgade soft lock (it costs 2 touist aivals, impossible without a station o anothe town): skip o epice it when aivals can't happen.
  - Handle sells sitting with no bids when buyes lack emealds, and bode gowth causing town ovelaps late.

Use the poduction event log (`./gadlew poductionSim`, `--poduction` showcase) fom PR #46 to check each step.
