---
tags:
  - overview
  - core
---
# Core Overview

**TL;DR**: Small set of cross-cutting pure utilities (time formatting, `Result` / `BCError` types) used by economy, trade, town, and UI layers to keep string output and error handling consistent without duplicating logic.

## Utilities in this area
- **Time Display Formatting** — Single source of truth for turning epoch millis into duration strings ("2d 5h", "Expired"), "X ago" labels, and zoned date/time displays shown in contract lists, payment history rows, and detail views, with a configurable display timezone (default UTC).
- **Result Type** — A uniform carrier that lets any operation return either a value or a typed failure without throwing exceptions or returning null. Used for configuration problems, placement validation, and internal checks.
- **Error Types** — Categorized failure reasons (validation, town rules, UI, network, data saves, config, unexpected) producing a stable code plus readable message as the error payload for `Result`.

## How it connects
Contract viewmodels and payment board entries format timestamps using server-captured "now" values so countdowns and history labels stay consistent. `ConfigLoader` wires `displayTimezone` into `BCTimeUtils` on load and hot-reload. These utilities are pure Java and unit-tested without Minecraft bootstrap.
