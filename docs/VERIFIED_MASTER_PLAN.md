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

## Verified items

_None yet._
