---
tags:
  - overview
  - tourists
---
# Tourists Overview

**TL;DR**: Tourists are AI villagers that spawn along enabled platforms once population is high enough, **stand on the platform until** they board a minecart, boat or Create seat (they do not walk), and pay the destination town emeralds from distance traveled, plus optional milestone bonuses.

## Systems in this area
- **Capacity & Allocation** — A town starts sending tourists once it meets the minimum population threshold (default 5), capped by an upgradeable outbound limit and a global server safety limit. Destinations are chosen from the platform's allow-list, AUTO learned routes, or "any town".
- **Spawning & AUTO Destination Learning** — Tourists spawn along an enabled platform path (`PlatformSpawn` with search radius and lateral spread). In **Auto** mode, platforms learn reachable towns from paid arrivals (including multi-stop "ride-on" trips) with trip-aware score decay. Learned routes live on the origin town, so results apply at once, loaded or not, and removing a town drops it from every town's platforms.
- **Loaded Platforms Drive Tourists** — Spawning, boarding and arrivals run for the platforms whose Platform Interface block is ticking; the Town Centre chunk can be unloaded. A town spawns at most one tourist per second across its loaded platforms, and never into an unloaded chunk.
- **Looks, Names, Ranks & Conductor's Clipboard** — Tourists pick from 32 `tourist_looks` appearances, receive personal names, rank up by travel distance (Wanderer to Renowned), and never walk. Holding a crafted **Conductor's Clipboard** displays each nearby tourist's `Origin -> Destination` route line.
- **Distance Tracking, Ride Extension & Expiry** — Tourists measure actual traveled distance for fares. Lifespan only counts down while stationary and extends when they board a minecart, boat or Create contraption; `touristExpiryMinutes` of 0 or less means no limit.
- **Boarding & Arrival** — Tourists board vehicles that have stood still since the last check: the empty plain minecart, the vanilla boat or raft (one tourist, leaving a seat to row from; chest variants excluded) and free seats on Create contraptions, trains included. Each kind is an adapter in `VehicleBoardingRegistry`, switchable under `[vehicles]`. Create is optional and recognised by its contraption seat methods, with no commands. Tourist identity and journey are stored on the tourist entity. A tourist is paid once, after standing still on a destination platform for the configured dwell time. Arrivals still waiting in the short batching window are paid out when the town's last loaded Platform Interface unloads or the server stops. A tourist's deals and their use counts are saved with it.
- **Trade Deals** — Deals come from `config/businesscraft/tourist_trades.csv`. Tourist type ids are `sightseer`, `shopper`, `scholar`, `pilgrim` and `adventurer`; look ids are the `tourist_looks` JSON names (datapack looks included). A tourist uses the `look:<id>` rows if there are any, otherwise the `type:<id>` rows of its look. The Travel Ticket is built in and always first. By default `desert_guide`, `safari_sightseer`, `coast_visitor`, `festival_guest`, `night_luxury`, `bazaar_merchant`, `harbour_skipper`, `canyon_scout`, `alpine_walker` and `station_conductor` have their own lists. The server sends the screen its rows when it opens; an open screen keeps them through a config reload, and a deal that no longer exists cannot be bought. A rejected list over 31 rows (ticket included) falls back to the type's deals, or to the ticket alone for a type list. Row titles are built from the item ids. Looks themselves stay datapack JSON.
- **Tourism Recipe Ownership** — Tourist generation uses the tourism recipe in `productions.csv`, ticked by the tourist system so enabling production never double-grants tourists. New towns always retain the basic settlement unlock so tourism works even when research is disabled.

## How it connects
Allocation and capacity sit between [[Town/Town Overview|Town]] population/platforms and the [[Economy/Economy Overview|Economy]] payment pipeline. Spawning increments the origin town's active tourist count; arriving decrements it, pays the destination town, and records the visit in town history.

## Ideas
- [[Tourists/Future Tourism Ideas]]
