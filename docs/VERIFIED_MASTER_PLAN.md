# Verified Master Plan

Confirmed items move here (keeping their exact IDs and text) once Gareth verifies them one by one from [`docs/UNVERIFIED_MASTER_PLAN.md`](UNVERIFIED_MASTER_PLAN.md).

## Purpose & aims

_Verified by Gareth on 2 Dec 2026. In this plan, "transport" means any vehicle on a set route: rail, Create trains, boats, planes and air balloons on automated routes._

### Purpose

- **P1** BusinessCraft exists to give player-built transport networks (any vehicle on a set route: rail, Create trains, boats, planes, air balloons on automated routes) a living economic reason to exist.
- **P2** Moving passengers and goods across real world distance is the core value-creating act of the mod.
- **P3** Towns act as living economic nodes that attract tourists, produce goods, and trade so player-built infrastructure feels purposeful.
- **P4** The mod targets survival and multiplayer servers where building transport routes, stations, and logistics is the main player fantasy.

### Aims

- **P6** Let towns run their own production, research, upgrades, and sell contracts autonomously without requiring player micromanagement.
- **P7** By default the player is a transport operator and courier connecting towns, not a town mayor or manager. Later, a player can buy a town outright (with reputation or money) and become its mayor with control, and a config option can allow full player-only control.
- **P8** Make the full economy configurable by server owners and modpack authors via TOML settings and editable CSV data files.
- **P9** Maintain feature and behaviour parity across supported mod loaders from one shared common codebase.
- **P10** Keep every UI, tooltip, and status screen honest: no fake success states, hidden calculations, or misleading controls.

### Design pillars

- **P11** Server-authoritative architecture: the server owns all simulation, validation, and view-model formatting; the client renders views.
- **P12** Real-world geometry matters: fares, milestones, courier fees, and placement spacing derive from actual world distance and boundaries.
- **P13** A Town Centre block defines a town and placed Platform Interface blocks define its platforms. Towns are unowned by default, but config or later progression can allow player-owned towns. Platforms handle tourists now, and in future also handle resource input and output from transport, rather than everything going through the Town Centre.
- **P14** Tourists depend on player-provided transport (any vehicle on a set route) rather than walking between towns on foot.
- **P15** Limits that players or server owners would realistically want to change (caps, fares, intervals, costs) live in config. Internal technical values may stay hardcoded so the config does not get bloated.
- **P18** Optional mod integrations (Create, Jade) enhance play when present while the mod stays fully playable standalone.
- **P19** Consistent visual rules: `UiTheme` tokens, light green On / light red Off toggles, and clean tourist anatomy (no umbrella, parts in body regions, items in fist).

### Target player experience

- **P20** First session: place a Town Centre and Platform Interface, set up a transport route (a rail or Create line, boat, plane, air balloon, or any other vehicle on a set route), carry tourists, and claim emerald fares.
- **P21** Mid-game: expand a multi-town transport network of automated routes with AUTO route learning, recurring tourist contracts, and courier deliveries between autonomous towns.
- **P22** Late-game: chase town tiers and "First to City" prestige, climb player contribution leaderboards, and build transport companies.
- **P23** Server play: compete or cooperate on shared routes and world-discovered towns with predictable rules and low server overhead.

### What it is NOT

- **P26** Not a teleportation or magic fast-travel economy that bypasses physical vehicle travel in single-server play.

_IDs not shown were dropped during verification and are not part of the verified plan: P5, P16, P17, P24, P25, P27. The strikethrough history is in the unverified plan._

## Verified decisions

_Answered by Gareth on 2 Dec 2026._

- **Q1** The `:core` extraction and 1.21.1/NeoForge port (`M6`) comes right after the 0.9.0-beta, not after v1.0.
- **Q2** Do not choose a CSV format yet. Add a plan item (`M2.20`) to assess the typed format (conditions column and effect verbs) against the current cell syntax before the M2 retune.
- **Q3** Merge the existing notoriety ladder (`economy.notorietyDistances`, Wayside to Landmark) and the v1.0 prestige tiers into one unified dual-metric ladder topped by City (`M3.6`).
- **Q4** Decide where tourist trade deals live (Java versus a CSV or datapack) as part of the Q2 / `M2.20` CSV format assessment.
- **Q5** Do not ship a tourism-only beta. Hold the first public release (0.9.0-beta) until production, research and contracts are ready, which folds the M2 economy work into the beta.
- **Q6** If Create on Fabric does not match `CreateTrainAdapter`, add a Fabric adapter; do not document Create as Forge-only (`M1.6`).
- **Q7** Drop the `tourism:2` requirement from `pop_cap_upgrade` entirely (`M2.17`).
- **Q8** Once M4 worldgen ships, flip `general.craftableTownInterface` to false so discovery replaces crafting a Town Centre (`M4.9`).
- **Q9** Put live tourist flow lines and contract route lines in the world in v1.0 (`M5.12`).
- **Q10** Player town ownership and takeover is a wanted future direction, not a conflict with being a courier by default (`M7.8`, `M7.15`).
- **Q11** Keep GitHub Actions (`build.yml`) manual-only; do not run tests automatically on pull requests (`M6.8`).
- **Q12** The M5.1 translation sweep also covers server-built view-model tooltips.
- **Q13** Create-built boats, planes and air balloons are expected to work via Create seats if Create trains work; that needs in-game verification (`M7.16`, `M7.17`). Which non-Create vehicle mod to support first is to be decided later.
- **MA pre-beta scope (2 Dec 2026):** Nether and End towns are not planned; ignore the courier dimension issue for now. `MA.11` keeps only bid-pricing dedupe and the explicit courier-accept packet. Full contract polymorphism (`MA.12`) moves to the start of `M3`, before `M3.1`. Domain decoupling (`MA.5`, `MA.6`) and the UI framework collapse (`MA.15`) stay in full before 0.9 beta; the "too much" fallbacks are rejected.

## Milestone order

_From Q5, Q1, and the 2 Dec 2026 MA scope decisions. IDs are not renumbered._

1. M1 leftover fixes, M2 economy work (including the CSV assessment), and pre-beta architecture items `MA.1`–`MA.11` and `MA.13`–`MA.20` (`MA.5`, `MA.6` and `MA.15` in full).
2. Publish 0.9.0-beta (M1.11) only after M2 and those pre-beta MA items are done.
3. M6 `:core` extraction and the 1.21.1/NeoForge port.
4. M3 starting with `MA.12`, then M4 and M5: v1.0 gameplay, worldgen, polish, and the v1.0.0 release on all four targets.
5. M7 v2.0 single-server economy depth.
6. M8 v3.0 federation MVP.

## Verified items

_None yet. Milestone items are still being checked one by one._
