---
tags:
  - overview
  - trade
---
# Trade Overview

**TL;DR**: Towns auction surplus production via timed sell contracts; other towns bid emeralds plus a courier fee, and the winning bidder receives the cargo via player courier or fallback "snail mail" delivery.

## Systems in this area
- **Sell Contract Lifecycle & Auction Resolution** — A sell contract moves through listed, bid on, won, in delivery, and completed stages. A town only bids when the whole lot fits its storage cap alongside held, escrowed and incoming stock. Towns can only raise their own bid; when the auction timer expires, the highest bidder wins, the seller receives the emeralds, the courier fee scales with distance between the two towns, and the Global Market records the sale price. Unbid auctions return goods to the seller and nudge the market price down.
- **Courier & Snail-Mail Delivery** — After an auction closes, a player can accept the courier job to deliver the enchanted contract package item between the seller and buyer towns for the courier emerald reward. If no courier takes the job in time, or a courier accepts and never delivers before the job expires, fallback "snail mail" delivers the goods automatically over a slower timer. Cargo above one stack is split into several stacks, and the item only counts when dropped into its destination town's input slot (anywhere else it is left untouched).
- **Bid escrow** — A bid locks the bid plus the courier fee in the bidder's escrow and the contract remembers both amounts per bidder. A town must hold the full amount to bid (raising a bid only costs the difference). Outbid and losing bidders get exactly their escrow back, the winner's bid goes to the seller, and the courier fee is paid to the courier on delivery or returned to the winner when snail mail delivers or the contract is cancelled.
- **Contract Board UI** — The server builds paged, pre-formatted summary and detail view models (auction, active, and history tabs) so the client screen is a thin display. Updates are sent only to players with the board open, delivered contracts beyond `contracts.maxStoredHistory` are pruned oldest first, and the page maths cannot overflow however large a page or page size is requested.
- **Global Market** — Tracks going prices per resource from completed sales and unbid auctions, persisting across server restarts.

- **Cancellation** — Cancelling a contract returns every bid escrow and, while the auction is still open, the seller's escrowed goods. An auction whose seller or winner no longer exists is cancelled. Breaking a Town Centre cancels the town's open auctions and undelivered purchases and withdraws its bids; sales it already got paid for are still delivered. The board is anchored to the overworld and finds towns in any dimension.

## How it connects
A won lot counts against the buyer's storage room as in transit until delivered, less courier hand-ins; the contract board keeps these totals up to date as contracts change.

Sell contracts are created only by towns, autonomously, from surplus stock ([[Town/Town Overview|Town]]). Players take part as couriers. Completed sales update [[Economy/Economy Overview|Economy]] global market prices, and contract items and payouts land on each town's Payment Board. Contract timings and feature toggles live in [[Config/Config Overview|Config]] (`businesscraft.toml`).

## Manual player trading (`trading.enabled`, off by default)
The server owns the trade screen's slots. A trade sells what is really in the input slot (plain items only: tagged or damaged stacks are refused), priced and stocked at the item's resource unit value, takes the payment from the town's currency stock, caps it at `trading.maxPaymentPerTrade`, and puts it in the output slot with any overflow going to the player's inventory. Closing the screen returns anything left in either slot.
