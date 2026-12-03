---
tags:
  - guide
  - economy
---
# Payment Board Payouts

**TL;DR**: Delivering tourists puts emeralds on the **destination** town's Payment Board. Claim them there.

## Fares
- Default: 1 emerald per 100 blocks, per tourist. About 10 emeralds per tourist for a 1000 block trip.
- The distance is the path the tourist actually travelled, capped at twice the straight line between the two towns, so looping track does not pay.
- Tourists from the same town arriving together are paid as one batch. If their average trip is under 100 blocks the batch pays nothing; otherwise it pays at least 1 emerald. Fractions are dropped.

## Milestone rewards
The longest milestone a trip reaches adds items, one set per tourist. Defaults: an apple at 1000 blocks, bread at 5000 blocks.

## Claiming
1. Open the destination Town Centre, then **Resources → Payment**.
2. Press **Claim** on a reward. It moves into the 18-slot **Payment Buffer**.
3. Take the items from the buffer into your inventory. Hoppers under the Town Centre can drain it too.

If the buffer is full, the claim is refused until you make room. Rewards have no owner here: any player who can open the town can claim tourist fares.

## Limits
- An unclaimed reward expires after 7 real days.
- A board keeps 100 entries; claimed and expired ones are dropped first.

## Other things on the board
If you take a courier job for a contract, the cargo appears on the selling town's board and your fee on the buying town's board. Only you can claim those two.

## The town's own share
By default the destination town also receives a small bonus of 10% of the fare into its own stock. It does not reduce your fare. This helps connected towns develop a little faster.

## Server settings
`economy.metersPerEmerald`, `economy.minPayoutDistance`, `milestones.*`, `payment.maxRewards`, `payment.rewardExpiryDays`, `tourists.arrivalReward`, `tourists.arrivalRewardSize`.

## Related
[[Platform Interfaces]] · [[AUTO Routes]]
