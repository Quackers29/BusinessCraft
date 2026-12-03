---
tags:
  - guide
  - town
  - tourists
---
# Platform Interfaces

**TL;DR**: Each Platform Interface block is one platform. Give it a path, and tourists appear along it and wait for a ride. **Tourists do not walk.**

## Craft and place
| | | |
|---|---|---|
| Rail | Iron ingot | Rail |
| Iron ingot | Redstone dust | Iron ingot |
| Rail | Iron ingot | Rail |

- Place it inside a town boundary.
- A town can have 10 platforms, with interfaces at least 5 blocks apart (server settings `platforms.maxPerTown` and `platforms.minSeparation`).
- Breaking the block removes the platform.

## Set it up
Right-click the Platform Interface.

1. **Set Path**, then right-click the start block and the end block of your track. Esc cancels. **Reset** clears the path.
2. **Enabled / Disabled**: new platforms are enabled. A platform works only while enabled and with a path set. The sign lamp is lit when the platform is linked and enabled.
3. **Search radius** (default 10): how far from the path the platform looks for vehicles and arriving tourists.
4. **Spread** (default 0): how far to the side of the path tourists may appear. It cannot exceed the search radius.
5. **Destinations**: **Any**, **Auto** or **Specific**, explained in [[AUTO Routes]]. New platforms use Auto unless the server changes it. With **Specific** and no town switched on, no tourists appear.

## When tourists appear
- The town has population 5 or more and is below its tourist cap (5 for a new town, raised by upgrades).
- The town's tourist timer produces visitors, one every 3 minutes by default.
- The Platform Interface is in a loaded, ticking chunk. The Town Centre chunk does not need to be loaded.

## Carrying them
A tourist stays where they appeared until a vehicle takes them. The vehicle must be standing still and within the search radius.

| Vehicle | Notes |
|---|---|
| Minecart | the plain, empty one; one tourist |
| Boat or raft | one tourist, leaving a seat for you; not chest boats |
| Create contraption | free seats on any stopped contraption, trains included. Not yet verified in a live game |

At the other end, stop inside the search radius of an enabled platform and wait a few seconds. The tourist leaves, and the town is paid ([[Payment Board Payouts]]).

A tourist waiting too long gives up. The lifetime is 120 minutes by default and counts down only while they are standing still.

## Knowing who is who
Craft a **Conductor's Clipboard**. While you hold it, tourist name tags show `Origin -> Destination`.

| | | |
|---|---|---|
| Paper | Paper | |
| Iron ingot | Stick | |
| | Stick | |
