---
tags:
  - decision
  - town
---
# Town Centre and Platform Decisions

**TL;DR**: Record of product/code alignment decisions — one Town Centre block registers the town (no owner), Platform Interface blocks are the only player-facing way to add platforms, no pre-alpha save migration, tourists never walk, CI is manual-only, VIP tourist transport contracts deferred.

## Purpose
Captures intentional design choices so overview docs and future work do not drift back to retired flows (Town Centre "Add Platform" button, population-grown borders, legacy "Main Platform" migration, or on-foot tourism).

## Decisions (2026-10-26)

| Decision | Choice |
|---|---|
| Town identity | Exactly one **Town Centre** block per town (`TownInterfaceBlock`, lang **Town Centre**). Placing it registers the town. There is **no town owner** field. |
| Boundaries | Radius = `general.defaultBorderRadius` (default **10**, the radius new towns already had from `biomes.csv`) + `border` bonus from upgrades/recipes. The config value is the **only** starting radius (`biomes.csv` does not set one). **Not** tied to population. New towns must be ≥ `defaultBorderRadius + existingRadius` apart (20 for two fresh towns); growth may not break that spacing. |
| Platforms | **Platform Interface** blocks inside the boundary; max **10**. Town Centre platform UI is **read-only**. |
| Save compatibility | **No** `createLegacyPlatform` / "Main Platform" one-shot migration. Platforms without `interfacePos` are **dropped on load**. Pre-alpha worlds are not specially back-ported. |
| Tourist movement | **Never walk** — wait for minecarts / boats / Create seats (`TouristEntity` near-zero speed). |
| Subsystems | Originally defaulted off during 0.9 stabilisation; production, upgrades/research, and contracts are targeted to ship enabled for v1.0. |
| Player trading & takeover | Towns trade and upgrade autonomously by default; future player trading and town influence (0% → 100% company takeover) are planned post-v1.0. |
| VIP / transport contracts | Planned milestone; **parked**, not implemented. |
| CI | `.github/workflows/build.yml` is **`workflow_dispatch` only** (manual builds). |
| Fare | `metersPerEmerald` default **100**. |

## Related
- [[Town/Town Overview]]
- [[Mod Overview]]
