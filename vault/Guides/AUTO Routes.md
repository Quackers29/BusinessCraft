---
tags:
  - guide
  - tourists
---
# AUTO Routes

**TL;DR**: On Auto, a platform starts by handing out open tickets. As you deliver tourists, it learns which towns you reach and sends more tourists there.

## The three destination modes
| Mode | Tickets |
|---|---|
| **Any** | every tourist has an open ticket and may leave at any other town |
| **Auto** | open tickets at first, then a growing share for towns learned from your deliveries |
| **Specific** | only towns you switch on in the list |

## How Auto learns
1. A tourist from this platform is delivered and the trip is long enough to pay (100 blocks by default). The platform scores that town; longer trips score more.
2. After one such delivery the platform can ticket new tourists straight to that town. By default up to 70% of spawns use learned towns; the rest stay open, so new routes can still be found.
3. Better-scored and farther towns are picked more often, with some randomness. A platform remembers up to 12 towns.

The Platform Interface screen lists the learned routes and their relative strength. **Forget learned routes** clears them.

## How routes fade
- Scores decay over world time. By default they halve in 10080 in-game minutes (about a week of the world running), or more slowly for very long trips.
- A tourist ticketed to a learned town who gives up before arriving lowers that town's score.
- A town that is removed disappears from every platform's routes.

## Open tickets and riding on
A tourist with an open ticket does not have to leave at the first town. Stopped at a platform, they may stay aboard, more often the farther they have already travelled. Drive on, or leave and come back, and they decide again. After 4 skipped stops they leave at the next one. Passing through a town this way also counts a little towards learning it.

A tourist with a named destination leaves only there.

## Server settings
`tourists.defaultDestinationMode`, `tourists.autoMaxLearnedShare`, `tourists.autoScoreHalfLifeMinutes`, `tourists.autoRideOnBaseChance`, `tourists.autoRideOnMaxSkips`, `tourists.autoDistanceBias`, `tourists.autoRandomness`.

## Related
[[Platform Interfaces]] · [[Payment Board Payouts]]
