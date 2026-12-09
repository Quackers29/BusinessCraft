# BusinessCraft Knowledge Vault

High-level documentation of BusinessCraft's systems, design decisions, and future ideas. Implementation details live in the code and unit tests.

## Start here
- **[[Mod Overview]]** — executive summary and core gameplay loop.

## Player guides
Starter wiki pages for players:
- [[Guides/Founding a Town|Founding a Town]]
- [[Guides/Platform Interfaces|Platform Interfaces]]
- [[Guides/AUTO Routes|AUTO Routes]]
- [[Guides/Payment Board Payouts|Payment Board Payouts]]
- [[Guides/Configuring the Economy|Configuring the Economy]] — server & modpack economy guide (diagrams, worked examples, CSV/TOML snippets)

## Areas
- **[[Economy/Economy Overview|Economy]]** — tourist payments, milestones, global market, resources (graphs: [[Economy/Town Graphs|Town Graphs]]; reserves: [[Economy/Reserves|Reserves]]; biomes: [[Economy/Biomes and Kits|Biomes and Kits]]; labour: [[Economy/Labour|Labour]]; prices: [[Economy/Make or Buy|Make or Buy]]; needs: [[Economy/Needs|Needs]]; goods: [[Economy/Supply Chain|Supply Chain]])
- **[[Trade/Trade Overview|Trade]]** — sell contracts, bidding, courier/snail-mail delivery, global market
- **[[Town/Town Overview|Town]]** — town lifecycle, population, resources, boundaries, platforms, payment board, visit history (decisions: [[Town/Decisions/Town Centre and Platform Decisions]])
- **[[Tourists/Tourists Overview|Tourists]]** — spawning, allocation, capacity, ride mechanics, expiry (ideas: [[Tourists/Future Tourism Ideas]])
- **[[Production/Production Overview|Production]]** — production recipes, upgrades, research
- **[[Config/Config Overview|Config]]** — settings file, CSV data files, feature toggles
- **[[Core/Core Overview|Core]]** — cross-cutting utilities (time formatting, networking, server state)
