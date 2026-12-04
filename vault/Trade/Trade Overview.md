---
tags:
  - overview
  - trade
---
# Trade Overview

**TL;DR**: Towns auction surplus production via timed sell contracts; other towns bid emeralds plus a courier fee, and the winning bidder receives the cargo via player courier or fallback "snail mail" delivery.

## Systems in this area
- **Sell Contract Lifecycle & Auction Resolution** — A sell contract moves through listed, bid on, won, in delivery, and completed stages. A town only bids when the whole lot fits its storage cap alongside held, escrowed and incoming stock. Towns can only raise their own bid; when the auction timer expires, the highest bidder wins, the seller receives the emeralds, the courier fee scales with distance between the two towns, and the Global Market records the sale price. Unbid auctions return goods to the seller and nudge the market price down.
- **Starter lots** — A town offers its stock above the excess threshold, but its first lot of a resource is at most 64 units; the limit doubles with every lot of that resource it has sold (up to `contracts.maxSellQuantity`). Sales are counted from the contract board's stored history. The asking price runs from 5% above market with little excess to 40% below it with full storage, never under `contracts.minSellPrice`.
- **Autonomous bidding** — A town bids on a resource it is short of (below the minimum stock threshold) or wants, if the lot fits and it is not selling the same resource. It notices an auction, waits a second, then bids from fresh figures. An opening bid is 80% to 120% of the lot's market value by need (±5%), scaled down when the town holds less than four times the lot's value plus courier fee, so poor towns bid low instead of leaving lots unbid. A town ties up at most half its emeralds in a lot (bid plus fee), except that a 1 emerald bid plus the fee is allowed whenever it can pay it. Raises beat the leader by 1 emerald or 10%, within `contracts.maxBidMultiplier` (`wantedBidMultiplier` for wanted goods) times the value. The seller's asking price is not a minimum bid.
- **Courier & Snail-Mail Delivery** — After an auction closes, a player can accept the courier job to deliver the enchanted contract package item between the seller and buyer towns for the courier emerald reward. Taking the job is its own request (`AcceptCourierContractPacket`), separate from bidding. If no courier takes the job in time, or a courier accepts and never delivers before the job expires, fallback "snail mail" delivers the goods automatically over a slower timer, and the courier fee is spent as postage. Cargo above one stack is split into several stacks, and the item only counts when dropped into its destination town's input slot (anywhere else it is left untouched).
- **Bid escrow** — A bid locks the bid plus the courier fee in the bidder's escrow and the contract remembers both amounts per bidder. A town must hold the full amount to bid (raising a bid only costs the difference). Outbid and losing bidders get exactly their escrow back, the winner's bid goes to the seller, and the courier fee is paid to the courier on delivery, spent when snail mail delivers, and returned to the winner only when the contract is cancelled.
- **Contract Board UI** — The server builds paged, pre-formatted summary and detail view models (auction, active, and history tabs) so the client screen is a thin display. Updates are sent only to players with the board open, delivered contracts beyond the newest 500 are pruned oldest first, and the page maths cannot overflow however large a page or page size is requested.
- **Global Market** — Tracks going prices per resource from completed sales, unbid auctions and player trades, with an hourly seven-day history (`GlobalMarket.getHistory`), persisting across server restarts. Town prices are read through `TownMarket`. A resource nobody has traded starts at its reference price ([[Economy/Economy Overview|Economy]]).
- **A bonus, not a requirement** — Most towns are not connected to a trading partner; no progression depends on contracts.

- **Cancellation** — Cancelling a contract returns every bid escrow and, while the auction is still open, the seller's escrowed goods. An auction whose seller or winner no longer exists is cancelled. Breaking a Town Centre cancels the town's open auctions and undelivered purchases and withdraws its bids; sales it already got paid for are still delivered. The board is anchored to the overworld and finds towns in any dimension.

## How it connects
A won lot counts against the buyer's storage room as in transit until delivered, less courier hand-ins; the contract board keeps these totals up to date as contracts change.

Sell contracts are created only by towns, autonomously, from surplus stock ([[Town/Town Overview|Town]]). Players take part as couriers. Completed sales update [[Economy/Economy Overview|Economy]] global market prices, and contract items and payouts land on each town's Payment Board. Contract timings and feature toggles live in [[Config/Config Overview|Config]] (`businesscraft.toml`).

## Manual player trading (`trading.enabled`, on by default)
If a server turns trading off, the Trade button on the Resources tab is greyed out with the tooltip "Trading is disabled in config", and the server refuses to open the trade screen or to trade. The toggle reaches the client through the town menu's synced container data.

The trade screen shows the town's name, what is left of the player's budget with that town, a **Sell to town** side (input slot, Sell button, payment slot) and a **Buy from town** side (the town's stock, a quantity of 1, 16 or 64, and Buy). Both sides show the global price and the town's price. The server builds the view-model for each viewer and checks and prices every trade again.

**Market items only.** Only resources listed in `items.csv` (with their equivalents) that have a price can be traded. Anything else is refused with nothing taken; the sell side says "Not traded on the market". There is no fallback or crafting-recipe price for other items.

**Prices.** The global price is the [[Economy/Economy Overview|Global Market]] price. The town price multiplies it by where the town's stock (including escrow) sits in its target range, `production.minStockPercent` to `production.excessStockPercent` of its storage cap: 1.0 inside, rising linearly to 1.5 at empty and falling linearly to 0.5 at full. A town with no storage cap for an item uses the global price. The **spread** (`TradeSpread.forPlayer`) then has players pay 125% when buying and receive 75% when selling. A lot is priced half-way through its own effect on price and stock (`MarketQuote`), so buying and selling back at one town always loses.

**Player influence.** Each unit sold lowers the global price and each unit bought raises it (`MarketImpact`: 0.001 on the log price per unit, limited to half or double). The effect halves every in-game day.

**Daily budget** (`TradeBudget`): `64 x town emeralds / emerald storage cap`, rounded down, 0 to 64, recalculated from the town's current emeralds. It limits the total emerald value one player trades with one town per in-game day (24000 ticks of server game time, so sleeping and `/time` do not reset it). Emeralds paid out for sales and taken for purchases both count, so neither direction is free and round trips use it up twice. A trade worth more than what is left is refused whole. Usage is saved with the world.

**Buying** takes plain currency items from the player's inventory (rounded up, at least 1), moves the goods out of town stock and the currency into it, and hands over the items (overflow drops at the player's feet). A town sells each stocked resource as its main item, never its currency; escrowed goods are not for sale.

**Selling** is refused, with nothing taken, when it would pay nothing (town has no currency, or the stack is worth less than one) and for the currency itself. The server owns the trade screen's slots. A sale sells what is really in the input slot (plain items only: tagged or damaged stacks are refused), priced and stocked at the item's resource unit value, takes the payment from the town's currency stock, caps it at `trading.maxPaymentPerTrade`, and puts it in the output slot with any overflow going to the player's inventory. Closing the screen returns anything left in either slot.
