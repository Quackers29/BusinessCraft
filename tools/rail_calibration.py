#!/usr/bin/env python3
"""Independent checker and cross-loader comparator for BusinessCraft rail calibration.

Reads either a JSONL event file (`calibration.jsonl`) or a Minecraft server log containing
`CAL_EVENT {...}` lines. Uses standard-library Python only (no Minecraft classes).

Exit codes:
    0  Correctness passed (calibration drift is reported separately and is advisory)
    1  Correctness failed (duplicate/dropped/wrong fare, impossible route, etc.)
    3  Inconclusive (missing telemetry, missing boarding observation, unexercised route)
"""

from __future__ import annotations

import argparse
from dataclasses import dataclass, field
import json
import math
from pathlib import Path
import re
import statistics
import sys
from typing import Any

SCHEMA_VERSION = 2
SUPPORTED_SCHEMA_VERSIONS = (1, 2)
CAL_EVENT_RE = re.compile(r"CAL_EVENT\s+(\{.*\})\s*$")
ROUNDING_SLACK = 1e-9
DIST_EPS = 1e-3
MONEY_EPS = 1e-2


class CheckError(Exception):
    """Correctness failure."""


class InconclusiveError(Exception):
    """Missing or incomplete telemetry."""


def emeralds_per_tourist_unrounded(distance: float, settings: dict[str, Any]) -> float:
    if distance <= 0:
        return 0.0
    exponent = float(settings.get("payoutCurveExponent", 1.0))
    if exponent == 1.0:
        meters = float(settings.get("metersPerEmerald", 100))
        return distance / meters if meters > 0 else 0.0
    ref = float(settings.get("payoutReferenceBlocks", 1000))
    if ref <= 0:
        return 0.0
    at_ref = float(settings.get("payoutEmeraldsPerTouristAtReference", 10))
    return ((distance / ref) ** exponent) * at_ref


def compute_batch_fare(avg_distance: float, riders: int, settings: dict[str, Any]) -> int:
    if riders <= 0:
        return 0
    min_dist = float(settings.get("minPayoutDistance", 0))
    if avg_distance < min_dist or avg_distance <= 0:
        return 0
    raw = emeralds_per_tourist_unrounded(avg_distance, settings) * riders
    return int(max(1.0, raw + ROUNDING_SLACK))


def _event_object(pairs):
    # Ordinary JSON decoding silently keeps the last duplicate and accepts NaN.
    row = {}
    for key, value in pairs:
        if key in row:
            raise ValueError(f"duplicate event field {key}")
        if isinstance(value, float) and not math.isfinite(value):
            raise ValueError(f"non-finite event field {key}")
        row[key] = value
    return row


def load_events(path: Path) -> list[dict[str, Any]]:
    if not path.is_file():
        raise InconclusiveError(f"missing event file: {path}")
    raw_lines = path.read_text(encoding="utf-8", errors="replace").splitlines()
    events: list[dict[str, Any]] = []
    if path.suffix.lower() in (".jsonl", ".ndjson"):
        for idx, line in enumerate(raw_lines, 1):
            stripped = line.strip()
            if not stripped:
                continue
            try:
                obj = json.loads(stripped, object_pairs_hook=_event_object)
            except ValueError as exc:
                raise InconclusiveError(f"{path}:{idx}: malformed JSON ({exc})") from exc
            if not isinstance(obj, dict):
                raise InconclusiveError(f"{path}:{idx}: expected JSON object")
            events.append(obj)
    else:
        for idx, line in enumerate(raw_lines, 1):
            match = CAL_EVENT_RE.search(line)
            if not match:
                continue
            try:
                obj = json.loads(match.group(1), object_pairs_hook=_event_object)
            except ValueError as exc:
                raise InconclusiveError(f"{path}:{idx}: malformed CAL_EVENT JSON ({exc})") from exc
            if not isinstance(obj, dict):
                raise InconclusiveError(f"{path}:{idx}: expected CAL_EVENT object")
            events.append(obj)
    if not events:
        raise InconclusiveError(f"no calibration events found in {path}")
    return events


TIMING_PARTS = ("prior", "wait", "ride", "dwell", "step_delay")


def time_journey(legs, accepted, is_live, ms_per_tick, settings, track_length):
    """Return economy milliseconds. Earlier carts are outside the final cart's service time."""
    def clock(event):
        field = "tick" if is_live else "sim_ms"
        value = event.get(field)
        if type(value) not in (int, float) or not math.isfinite(value) or value < 0:
            raise InconclusiveError(f"missing or invalid {field} on {event['event']}")
        if is_live:
            if type(value) is not int:
                raise InconclusiveError("physical tick must be an integer")
            if event["event"] != "accept" and event.get("vehicle_id") is None:
                raise InconclusiveError(f"missing vehicle_id on {event['event']}")
            return value * ms_per_tick
        return value

    last = legs[-1]
    first_board = clock(legs[0]["board"])
    for earlier, later in zip(legs, legs[1:]):
        if earlier["dismount"] is None:
            raise InconclusiveError("missing dismount before reboarding")
        if not clock(earlier["board"]) <= clock(earlier["dismount"]) <= clock(later["board"]):
            raise CheckError("overlapping or backwards transfer")

    board, depart, arrive, exit_at = (clock(last[name]) for name in ("board", "depart", "cart_arrive", "dismount"))
    end = clock(accepted)
    # In the real event stream a same-tick dismount can be logged just after acceptance.
    if not board <= depart <= arrive <= exit_at <= end:
        raise CheckError(f"backwards journey in economy ms {board}/{depart}/{arrive}/{exit_at}/{end}")
    if is_live:
        return dict(prior=board - first_board, wait=depart - board, ride=arrive - depart,
                    dwell=end - arrive, step_delay=0)

    # SimTransit settles due trips on a simulation step. Its two callbacks coincide even
    # though the trip budget includes both motion and dwell. Old traces only expose the total.
    if "timingModel" not in settings:
        return None
    if settings["timingModel"] != "scheduled_v1":
        raise InconclusiveError("unknown virtual timing model")
    speed = settings.get("cartSpeedBlocksPerSec")
    ticks = settings.get("arrivalDwellTicks")
    if type(speed) not in (int, float) or speed <= 0 or type(ticks) is not int or ticks < 0:
        raise InconclusiveError("invalid virtual timing settings")
    travel = last["depart"].get("scheduled_ride_ms")
    dwell = last["depart"].get("scheduled_dwell_ms")
    if type(travel) is not int or type(dwell) is not int:
        raise InconclusiveError("missing virtual travel or dwell budget")
    if travel != math.ceil(track_length * 1000 / speed) or dwell != 50 * ticks:
        raise CheckError("virtual travel or dwell contradicts settings")
    remainder = end - depart - travel - dwell
    if remainder < 0 or arrive != end:
        raise CheckError("virtual arrival contradicts the scheduled trip")
    return dict(prior=board - first_board, wait=depart - board, ride=travel, dwell=dwell, step_delay=remainder)


def timing_summary(samples, ms_per_tick):
    result = {"timed_riders": len(samples)}
    for name in TIMING_PARTS:
        mean = statistics.fmean(s[name] for s in samples) if samples else None
        result[f"mean_{name}_sim_s"] = round(mean / 1000.0, 3) if samples else None
        result[f"mean_{name}_ticks"] = round(mean / ms_per_tick, 3) if samples else None
    return result


TIMING_METRICS = tuple(f"mean_{part}_sim_s" for part in TIMING_PARTS)


@dataclass
class RouteStats:
    link: str
    from_key: str
    to_key: str
    track_length: float
    straight_line: float
    boarded: int = 0
    reboards: int = 0
    dismounted: int = 0
    accepted: int = 0
    paid_riders: int = 0
    batches: int = 0
    expired: int = 0
    board_fare: int = 0
    treasury_whole: int = 0
    treasury_exact: float = 0.0
    credited_distances: list[float] = field(default_factory=list)
    raw_distances: list[float] = field(default_factory=list)
    journey_sim_ms: list[float] = field(default_factory=list)
    journey_ticks: list[int] = field(default_factory=list)

    timings: list[dict[str, float]] = field(default_factory=list)
    accepted_after_window: int = 0
    unfinished: int = 0

    def summary(self, window_sim_hours: float, ms_per_tick: float) -> dict[str, Any]:
        return {
            **timing_summary(self.timings, ms_per_tick),
            "accepted_after_window": self.accepted_after_window,
            "unfinished": self.unfinished,
            "link": self.link,
            "from": self.from_key,
            "to": self.to_key,
            "track_length": round(self.track_length, 3),
            "straight_line": round(self.straight_line, 3),
            "boarded": self.boarded,
            "reboards": self.reboards,
            "accepted": self.accepted,
            "paid_riders": self.paid_riders,
            "batches": self.batches,
            "expired": self.expired,
            "board_fare": self.board_fare,
            "treasury_whole": self.treasury_whole,
            "treasury_exact": round(self.treasury_exact, 4),
            "mean_credited_distance": round(statistics.fmean(self.credited_distances), 3) if self.credited_distances else None,
            "mean_raw_distance": round(statistics.fmean(self.raw_distances), 3) if self.raw_distances else None,
            "mean_journey_sim_s": round(statistics.fmean(self.journey_sim_ms) / 1000.0, 3) if self.journey_sim_ms else None,
            "mean_journey_ticks": round(statistics.fmean(self.journey_ticks), 2) if self.journey_ticks else None,
            "arrivals_per_sim_hour": round(self.paid_riders / window_sim_hours, 3) if window_sim_hours > 0 else None,
            "fare_per_sim_hour": round(self.board_fare / window_sim_hours, 3) if window_sim_hours > 0 else None,
        }


def analyze_run(path: Path) -> dict[str, Any]:
    """A corrupt input must produce a printable verdict even in a multi-run comparison."""
    try:
        return _analyze_run(path)
    except (OSError, ValueError, TypeError, KeyError, OverflowError, AttributeError) as exc:
        reason = f"unreadable calibration record ({type(exc).__name__}): {exc}"
        return dict(path=str(path), status="inconclusive", failures=[], inconclusives=[reason],
                    first_divergent=dict(kind="inconclusive", message=reason))


def _analyze_run(path: Path) -> dict[str, Any]:
    failures: list[str] = []
    inconclusives: list[str] = []
    notes: list[str] = []
    first_divergent: dict[str, Any] | None = None

    def fail(msg: str, **detail: Any) -> None:
        nonlocal first_divergent
        failures.append(msg)
        if first_divergent is None and detail:
            first_divergent = {"kind": "correctness", "message": msg, **detail}

    def inc(msg: str, **detail: Any) -> None:
        nonlocal first_divergent
        inconclusives.append(msg)
        if first_divergent is None and detail:
            first_divergent = {"kind": "inconclusive", "message": msg, **detail}

    try:
        events = load_events(path)
    except InconclusiveError as exc:
        return {
            "path": str(path),
            "status": "inconclusive",
            "failures": [],
            "inconclusives": [str(exc)],
            "first_divergent": {"kind": "inconclusive", "message": str(exc)},
        }

    run_info_events = [e for e in events if e.get("event") == "run_info"]
    if len(run_info_events) != 1:
        inc(f"expected exactly 1 run_info event, got {len(run_info_events)}")
        return {
            "path": str(path),
            "status": "inconclusive",
            "failures": failures,
            "inconclusives": inconclusives,
            "first_divergent": first_divergent,
        }

    info = run_info_events[0]
    schema_version = info.get("schema_version")
    if schema_version not in SUPPORTED_SCHEMA_VERSIONS:
        inc(f"unsupported schema_version={schema_version!r}, expected one of {SUPPORTED_SCHEMA_VERSIONS}")

    unknown_claims: list[str] = []
    if schema_version == 1:
        unknown_claims.append("v1_trace_lacks_separate_cart_arrive_and_actual_exit")
        unknown_claims.append("v1_trace_lacks_depart_and_distance_source_breakdown")

    for key in ("run_id", "source", "case_id", "plan", "mode", "towns", "links", "settings"):
        if key not in info:
            inc(f"run_info missing required field '{key}'")

    source = str(info.get("source", "unknown"))
    mode = str(info.get("mode", "control"))
    settings = dict(info.get("settings") or {})
    links_by_key: dict[str, dict[str, Any]] = {}
    link_active: dict[str, bool] = {}
    for link in info.get("links") or []:
        lkey = f"{link['from_key']}>{link['to_key']}"
        links_by_key[lkey] = link
        link_active[lkey] = bool(link.get("active_initially", True))

    towns_by_key = {t["key"]: t for t in (info.get("towns") or [])}
    route_stats = {
        lkey: RouteStats(
            link=lkey,
            from_key=l["from_key"],
            to_key=l["to_key"],
            track_length=float(l.get("track_length", 0.0)),
            straight_line=float(l.get("straight_line", 0.0)),
        )
        for lkey, l in links_by_key.items()
    }

    boarded: dict[str, dict[str, Any]] = {}
    boarded_vehicles: dict[str, set[Any]] = {}
    rider_legs: dict[str, list[dict[str, Any]]] = {}
    vehicle_last_exit: dict[Any, dict[str, Any]] = {}
    inbound_seat_reuses: list[dict[str, Any]] = []
    reboards_total = 0
    dismounted: dict[str, dict[str, Any]] = {}
    accepted: dict[str, dict[str, Any]] = {}
    paid_riders: dict[str, str] = {}  # rider_id -> batch_id
    bounce_distance_all: dict[str, float] = {}
    expired: set[str] = set()
    seen_batch_ids: set[str] = set()
    seen_reward_ids: set[str] = set()
    seen_seqs: set[int] = set()
    background_money: dict[str, float] = {}
    town_income_fare: dict[str, int] = {k: 0 for k in towns_by_key}
    town_income_treasury_exact: dict[str, float] = {k: 0.0 for k in towns_by_key}
    town_income_treasury_whole: dict[str, int] = {k: 0 for k in towns_by_key}
    town_arrivals: dict[str, int] = {k: 0 for k in towns_by_key}
    town_bonus_expected_exact: dict[str, float] = {k: 0.0 for k in towns_by_key}
    town_bonus_carry: dict[str, float] = {k: 0.0 for k in towns_by_key}

    # Track causal disconnect/restore phases per link.
    service_transitions: list[dict[str, Any]] = []
    disconnected_links_seen: set[str] = set()
    link_phase: dict[str, str] = {k: "initial" for k in links_by_key}
    phase_boarded: dict[tuple[str, str], int] = {}
    phase_paid: dict[tuple[str, str], int] = {}
    disconnected_at_tick: dict[str, int] = {}

    run_end: dict[str, Any] | None = None
    max_sim_ms = 0.0
    max_tick = 0
    is_live = source in ("forge", "fabric")
    timing_kind = "physical" if is_live else settings.get("timingModel", "combined")
    if schema_version == 1:
        timing_kind = "combined"
    elif not is_live and timing_kind == "combined":
        unknown_claims.append("virtual_arrival_combines_motion_dwell_and_step_delay")
    scale = settings.get("timeScale")
    if type(scale) not in (int, float) or not math.isfinite(scale) or scale <= 0:
        inc("missing or invalid economy timeScale")
        scale = 1.0
    ms_per_tick = 50.0 * scale

    def economy_ms(event):
        # Legacy live sim_ms is game time. Virtual events already use economy time.
        if is_live:
            return float(event.get("tick") or 0) * ms_per_tick
        return float(event.get("sim_ms", (event.get("tick") or 0) * 50.0))

    bonus_mode = str(settings.get("arrivalReward", "TREASURY")).upper()
    bonus_pct = float(settings.get("arrivalRewardSize", 25))
    max_mult = float(settings.get("maxTravelDistanceMultiplier", 2.0))
    treasury_cap = settings.get("treasuryCap")

    for ev in events:
        etype = ev.get("event")
        seq = ev.get("seq")
        if seq is not None:
            if seq in seen_seqs:
                inc(f"duplicate event seq={seq}")
            seen_seqs.add(seq)
        tick = int(ev.get("tick", 0) or 0)
        sim_ms = economy_ms(ev)
        if tick > max_tick:
            max_tick = tick
        if sim_ms > max_sim_ms:
            max_sim_ms = sim_ms

        if etype == "run_info":
            continue

        if etype == "service_change":
            lkey = ev.get("link", "")
            state = ev.get("state", "")
            if lkey not in links_by_key:
                fail(f"service_change references unknown link '{lkey}'", link=lkey, tick=tick)
                continue
            if state == "disconnected":
                link_active[lkey] = False
                link_phase[lkey] = "disconnected"
                disconnected_links_seen.add(lkey)
                disconnected_at_tick[lkey] = tick
            elif state == "restored":
                link_active[lkey] = True
                link_phase[lkey] = "restored"
            else:
                inc(f"unknown service_change state '{state}' on {lkey}")
            service_transitions.append({"link": lkey, "state": state, "tick": tick, "sim_ms": sim_ms})
            continue

        if etype == "board":
            rid = str(ev.get("rider_id", ""))
            lkey = str(ev.get("link", ""))
            origin = str(ev.get("origin_key", ""))
            dest = str(ev.get("dest_key", ""))
            if not rid:
                inc(f"board event missing rider_id at tick {tick}")
                continue
            if origin == dest or origin not in towns_by_key or dest not in towns_by_key:
                fail(f"impossible board route {origin}>{dest} for rider {rid}", link=lkey, rider_id=rid, tick=tick)
                continue
            if lkey not in links_by_key:
                fail(f"board on undeclared link {lkey} for rider {rid}", link=lkey, rider_id=rid, tick=tick)
                continue
            if not link_active.get(lkey, False):
                fail(f"rider {rid} boarded disconnected link {lkey} at tick {tick}",
                     link=lkey, rider_id=rid, tick=tick, expected="blocked", observed="boarded")
                continue
            vid = ev.get("vehicle_id")
            leg = {
                "board": ev,
                "depart": None,
                "cart_arrive": None,
                "dismount": None,
                "vehicle_id": vid,
                "link": lkey,
                "origin_key": origin,
                "dest_key": dest,
                "board_distance": float(ev.get("distance_raw", 0.0) or 0.0),
            }
            if vid is not None and vid in vehicle_last_exit:
                prev_exit = vehicle_last_exit[vid]
                if prev_exit.get("arrived") and prev_exit.get("rider_id") != rid and prev_exit.get("tick") == tick:
                    inbound_seat_reuses.append({
                        "vehicle_id": vid,
                        "prev_rider": prev_exit.get("rider_id"),
                        "prev_link": prev_exit.get("link"),
                        "new_rider": rid,
                        "new_link": lkey,
                        "tick": tick,
                    })
            if rid in boarded:
                seen_vids = boarded_vehicles.setdefault(rid, set())
                if vid is not None and vid in seen_vids:
                    fail(f"duplicate board for rider {rid} on same vehicle {vid} ({lkey})",
                         link=lkey, rider_id=rid, tick=tick)
                    continue
                if vid is None and boarded[rid].get("link") == lkey:
                    fail(f"duplicate board for rider {rid} on {lkey}", link=lkey, rider_id=rid, tick=tick)
                    continue
                # Rider exited an earlier cart and boarded another (e.g., bouncing off an arriving cart or transfer).
                reboards_total += 1
                route_stats[lkey].reboards += 1
                first_dist = rider_legs[rid][0]["board_distance"]
                cur_dist = float(ev.get("distance_raw", 0.0) or 0.0)
                if cur_dist > first_dist:
                    bounce_distance_all[rid] = max(bounce_distance_all.get(rid, 0.0), cur_dist - first_dist)
                rider_legs[rid].append(leg)
                boarded[rid] = ev
                if vid is not None:
                    seen_vids.add(vid)
                continue
            rider_legs[rid] = [leg]
            boarded[rid] = ev
            if vid is not None:
                boarded_vehicles.setdefault(rid, set()).add(vid)
            route_stats[lkey].boarded += 1
            phase_boarded[(lkey, link_phase[lkey])] = phase_boarded.get((lkey, link_phase[lkey]), 0) + 1
            continue

        if etype == "depart":
            rid = str(ev.get("rider_id", ""))
            lkey = str(ev.get("link", ""))
            vid = ev.get("vehicle_id")
            if not rid:
                continue
            if rid not in rider_legs:
                inc(f"depart for rider {rid} on {lkey} without prior board event", link=lkey, rider_id=rid, tick=tick)
                continue
            active_leg = rider_legs[rid][-1]
            if lkey and active_leg["link"] != lkey:
                fail(f"contradictory depart link for rider {rid}: boarded {active_leg['link']}, departed {lkey}",
                     link=lkey, rider_id=rid, tick=tick, expected=active_leg["link"], observed=lkey)
                continue
            if vid is not None and active_leg["vehicle_id"] is not None and vid != active_leg["vehicle_id"]:
                fail(f"contradictory depart vehicle_id for rider {rid}: boarded {active_leg['vehicle_id']}, departed {vid}",
                     link=lkey, rider_id=rid, tick=tick, expected=active_leg["vehicle_id"], observed=vid)
                continue
            if active_leg["depart"] is not None:
                fail(f"duplicate depart for rider {rid} on {lkey}", link=lkey, rider_id=rid, tick=tick)
                continue
            if active_leg["cart_arrive"] is not None:
                fail(f"depart recorded after cart_arrive for rider {rid}", link=lkey, rider_id=rid, tick=tick)
                continue
            active_leg["depart"] = ev
            continue

        if etype == "cart_arrive":
            rid = str(ev.get("rider_id", ""))
            lkey = str(ev.get("link", ""))
            vid = ev.get("vehicle_id")
            if not rid:
                continue
            if rid not in rider_legs:
                inc(f"cart_arrive for rider {rid} on {lkey} without prior board event", link=lkey, rider_id=rid, tick=tick)
                continue
            active_leg = rider_legs[rid][-1]
            if lkey and active_leg["link"] != lkey:
                fail(f"contradictory cart_arrive link for rider {rid}: boarded {active_leg['link']}, arrived {lkey}",
                     link=lkey, rider_id=rid, tick=tick, expected=active_leg["link"], observed=lkey)
                continue
            if vid is not None and active_leg["vehicle_id"] is not None and vid != active_leg["vehicle_id"]:
                fail(f"contradictory cart_arrive vehicle_id for rider {rid}: boarded {active_leg['vehicle_id']}, arrived {vid}",
                     link=lkey, rider_id=rid, tick=tick, expected=active_leg["vehicle_id"], observed=vid)
                continue
            if active_leg["cart_arrive"] is not None:
                fail(f"duplicate cart_arrive for rider {rid} on {lkey}", link=lkey, rider_id=rid, tick=tick)
                continue
            active_leg["cart_arrive"] = ev
            continue

        if etype == "dismount":
            rid = str(ev.get("rider_id", ""))
            lkey = str(ev.get("link", ""))
            vid = ev.get("vehicle_id")
            if not rid:
                inc(f"dismount event missing rider_id at tick {tick}")
                continue
            if rid not in rider_legs:
                inc(f"dismount for rider {rid} on {lkey} without prior board event", link=lkey, rider_id=rid, tick=tick)
                continue
            active_leg = rider_legs[rid][-1]
            if lkey and active_leg["link"] != lkey:
                fail(f"contradictory dismount link for rider {rid}: boarded {active_leg['link']}, dismounted {lkey}",
                     link=lkey, rider_id=rid, tick=tick, expected=active_leg["link"], observed=lkey)
                continue
            if vid is not None and active_leg["vehicle_id"] is not None and vid != active_leg["vehicle_id"]:
                fail(f"contradictory dismount vehicle_id for rider {rid}: boarded {active_leg['vehicle_id']}, dismounted {vid}",
                     link=lkey, rider_id=rid, tick=tick, expected=active_leg["vehicle_id"], observed=vid)
                continue
            if active_leg["dismount"] is not None:
                fail(f"duplicate dismount for rider {rid} on {lkey}", link=lkey, rider_id=rid, tick=tick)
                continue
            active_leg["dismount"] = ev
            dismounted[rid] = ev
            if vid is not None:
                vehicle_last_exit[vid] = {
                    "tick": tick,
                    "rider_id": rid,
                    "link": lkey,
                    "arrived": active_leg.get("cart_arrive") is not None,
                }
            if lkey in route_stats:
                route_stats[lkey].dismounted += 1
            continue

        if etype == "accept":
            rid = str(ev.get("rider_id", ""))
            lkey = str(ev.get("link", ""))
            origin = str(ev.get("origin_key", ""))
            dest = str(ev.get("dest_key", ""))
            raw_dist = float(ev.get("raw_distance", 0.0))
            straight = float(ev.get("straight_line", 0.0))
            credited = float(ev.get("credited_distance", 0.0))
            if not rid:
                inc(f"accept event missing rider_id at tick {tick}")
                continue
            if origin == dest or origin not in towns_by_key or dest not in towns_by_key or lkey not in links_by_key:
                fail(f"impossible accept route {origin}>{dest} ({lkey}) for rider {rid}",
                     link=lkey, rider_id=rid, tick=tick)
                continue
            if rid in accepted:
                fail(f"duplicate accept for rider {rid} on {lkey}", link=lkey, rider_id=rid, tick=tick)
                continue
            if rid not in boarded:
                if ev.get("from_origin_observed") is False or is_live:
                    inc(f"rider {rid} accepted on {lkey} without observed boarding from origin",
                        link=lkey, rider_id=rid, tick=tick, expected="boarded_from_origin", observed="missing_board")
                else:
                    inc(f"rider {rid} accepted on {lkey} without prior board event",
                        link=lkey, rider_id=rid, tick=tick)
            else:
                b_ev = boarded[rid]
                if ev.get("from_origin_observed") is False:
                    inc(f"rider {rid} on {lkey} marked from_origin_observed=false",
                        link=lkey, rider_id=rid, tick=tick)
                b_origin = str(b_ev.get("origin_key", ""))
                b_dest = str(b_ev.get("dest_key", ""))
                b_link = str(b_ev.get("link", ""))
                if b_link != lkey or b_origin != origin or b_dest != dest:
                    fail(f"contradictory boarding route for rider {rid}: boarded {b_link} ({b_origin}>{b_dest}), accepted {lkey} ({origin}>{dest})",
                         link=lkey, rider_id=rid, tick=tick, expected=lkey, observed=b_link)
            if credited < -DIST_EPS:
                fail(f"negative credited distance {credited} for rider {rid} on {lkey}",
                     link=lkey, rider_id=rid, tick=tick)
            if straight > 0 and credited > straight * max_mult + DIST_EPS:
                fail(f"credited distance {credited:.3f} exceeds cap {straight * max_mult:.3f} for rider {rid} on {lkey}",
                     link=lkey, rider_id=rid, tick=tick,
                     expected=f"<={straight * max_mult:.3f}", observed=f"{credited:.3f}")
            bd = ev.get("distance_breakdown")
            if isinstance(bd, dict):
                r_blocks = float(bd.get("riding_blocks", 0.0) or 0.0)
                f_blocks = float(bd.get("on_foot_blocks", 0.0) or 0.0)
                if r_blocks < -DIST_EPS or f_blocks < -DIST_EPS:
                    fail(f"negative distance_breakdown subtotal for rider {rid} on {lkey}: riding={r_blocks}, on_foot={f_blocks}",
                         link=lkey, rider_id=rid, tick=tick)
                elif abs((r_blocks + f_blocks) - raw_dist) > 0.05:
                    fail(f"distance_breakdown subtotal mismatch for rider {rid} on {lkey}: "
                         f"riding({r_blocks:.3f}) + on_foot({f_blocks:.3f}) = {r_blocks + f_blocks:.3f} != raw_distance({raw_dist:.3f})",
                         link=lkey, rider_id=rid, tick=tick,
                         expected=round(raw_dist, 3), observed=round(r_blocks + f_blocks, 3))
            accepted[rid] = ev
            rs = route_stats[lkey]
            rs.accepted += 1
            rs.credited_distances.append(credited)
            rs.raw_distances.append(raw_dist)
            if rid in boarded:
                b_ev = boarded[rid]
                b_sim = economy_ms(b_ev)
                if sim_ms >= b_sim:
                    rs.journey_sim_ms.append(sim_ms - b_sim)
                    rs.journey_ticks.append(round((sim_ms - b_sim) / ms_per_tick))
            continue

        if etype == "batch_paid":
            bid = str(ev.get("batch_id", ""))
            reward_id = ev.get("reward_id")
            lkey = str(ev.get("link", ""))
            origin = str(ev.get("origin_key", ""))
            dest = str(ev.get("dest_key", ""))
            riders = int(ev.get("riders", 0))
            members = [str(m) for m in (ev.get("member_ids") or [])]
            avg_dist = float(ev.get("avg_distance", 0.0))
            actual_fare = int(ev.get("board_fare", 0))
            t_before_w = int(ev.get("treasury_before", 0))
            t_after_w = int(ev.get("treasury_after", 0))
            t_delta_w = int(ev.get("treasury_delta_whole", t_after_w - t_before_w))

            if not bid:
                inc(f"batch_paid missing batch_id on {lkey} at tick {tick}")
            elif bid in seen_batch_ids:
                fail(f"duplicate batch_id '{bid}' on {lkey}", link=lkey, batch_id=bid, tick=tick)
            seen_batch_ids.add(bid)

            if reward_id:
                rid_s = str(reward_id)
                if rid_s in seen_reward_ids:
                    fail(f"duplicate reward_id '{rid_s}' on {lkey}", link=lkey, reward_id=rid_s, tick=tick)
                seen_reward_ids.add(rid_s)

            if origin == dest or origin not in towns_by_key or dest not in towns_by_key or lkey not in links_by_key:
                fail(f"impossible batch_paid route {origin}>{dest} ({lkey})", link=lkey, batch_id=bid, tick=tick)
                continue

            if members and len(members) != riders:
                fail(f"batch {bid} on {lkey}: riders={riders} != len(member_ids)={len(members)}",
                     link=lkey, batch_id=bid, tick=tick, expected=riders, observed=len(members))
            if not members and riders > 0:
                inc(f"batch {bid} on {lkey} missing member_ids for {riders} riders",
                    link=lkey, batch_id=bid, tick=tick)

            for m in members:
                if m in paid_riders:
                    fail(f"duplicate fare payment for rider {m} (batches {paid_riders[m]} and {bid}) on {lkey}",
                         link=lkey, rider_id=m, batch_id=bid, tick=tick,
                         expected="paid_once", observed="paid_twice")
                paid_riders[m] = bid
                if m not in boarded:
                    inc(f"batch {bid} paid rider {m} on {lkey} without observed boarding",
                        link=lkey, rider_id=m, batch_id=bid, tick=tick)
                if m not in accepted:
                    inc(f"batch {bid} paid rider {m} on {lkey} without prior accept event",
                        link=lkey, rider_id=m, batch_id=bid, tick=tick)
                else:
                    a_link = str(accepted[m].get("link", ""))
                    if a_link != lkey:
                        fail(f"batch {bid} on {lkey} includes rider {m} accepted on {a_link}",
                             link=lkey, rider_id=m, batch_id=bid, tick=tick, expected=a_link, observed=lkey)
                if m in boarded and str(boarded[m].get("link", "")) != lkey:
                    fail(f"batch {bid} on {lkey} includes rider {m} boarded on {boarded[m].get('link')}",
                         link=lkey, rider_id=m, batch_id=bid, tick=tick,
                         expected=str(boarded[m].get("link")), observed=lkey)

            # Independent fare rule check
            expected_fare = compute_batch_fare(avg_dist, riders, settings)
            if actual_fare != expected_fare:
                fail(f"batch {bid} on {lkey}: expected board fare {expected_fare} for {riders} riders @ {avg_dist:.3f}m, got {actual_fare}",
                     link=lkey, batch_id=bid, tick=tick, expected=expected_fare, observed=actual_fare)

            # Independent treasury bonus check
            expected_bonus = 0.0
            if bonus_mode == "TREASURY" and bonus_pct > 0 and expected_fare > 0 and origin != dest:
                expected_bonus = expected_fare * (bonus_pct / 100.0)
            t_exact_before = ev.get("treasury_exact_before")
            t_exact_after = ev.get("treasury_exact_after")
            if t_exact_before is not None and t_exact_after is not None:
                eb = float(t_exact_before)
                ea = float(t_exact_after)
                delta_exact = ea - eb
                room = expected_bonus if treasury_cap is None else max(0.0, float(treasury_cap) - eb)
                capped_expected = min(expected_bonus, room)
                if abs(delta_exact - capped_expected) > MONEY_EPS:
                    fail(f"batch {bid} on {lkey}: expected treasury delta {capped_expected:.4f}, got {delta_exact:.4f}",
                         link=lkey, batch_id=bid, tick=tick,
                         expected=round(capped_expected, 4), observed=round(delta_exact, 4))
                town_income_treasury_exact[dest] += delta_exact
            else:
                # Without exact fractional read, accumulate carry-over using whole-emerald deltas.
                town_bonus_carry[dest] += expected_bonus
                expected_whole = int(town_bonus_carry[dest] + ROUNDING_SLACK)
                if t_delta_w > int(expected_bonus + 1.0) or t_delta_w < 0:
                    fail(f"batch {bid} on {lkey}: implausible whole treasury delta {t_delta_w} for expected bonus {expected_bonus:.4f}",
                         link=lkey, batch_id=bid, tick=tick, expected=round(expected_bonus, 4), observed=t_delta_w)
                town_bonus_carry[dest] = max(0.0, town_bonus_carry[dest] - t_delta_w)
                town_income_treasury_exact[dest] += t_delta_w

            town_bonus_expected_exact[dest] += expected_bonus
            town_income_fare[dest] += actual_fare
            town_income_treasury_whole[dest] += t_delta_w
            town_arrivals[dest] += riders

            rs = route_stats[lkey]
            rs.paid_riders += riders
            rs.batches += 1
            rs.board_fare += actual_fare
            rs.treasury_whole += t_delta_w
            rs.treasury_exact += (float(t_exact_after) - float(t_exact_before)) if (
                t_exact_before is not None and t_exact_after is not None) else float(t_delta_w)
            phase_paid[(lkey, link_phase[lkey])] = phase_paid.get((lkey, link_phase[lkey]), 0) + riders
            continue

        if etype == "background_money":
            tkey = str(ev.get("town_key", ""))
            delta = float(ev.get("delta", 0.0))
            background_money[tkey] = background_money.get(tkey, 0.0) + delta
            continue

        if etype == "expire":
            rid = str(ev.get("rider_id", ""))
            lkey = str(ev.get("link", ""))
            if rid:
                expired.add(rid)
            if lkey in route_stats:
                route_stats[lkey].expired += 1
            continue

        if etype == "run_end":
            run_end = ev
            continue

    if run_end is None:
        inc("missing run_end event")

    # Reconcile accepted riders against final leg evidence (depart, cart_arrive, dismount) and payments.
    # Dismount may fire immediately after accept on the same tick inside tourist.remove(DISCARDED).
    for rid, a_ev in accepted.items():
        lkey = str(a_ev.get("link", ""))
        final_leg = rider_legs.get(rid, [{}])[-1] if rid in rider_legs else {}
        if rid in boarded and (rid not in dismounted or final_leg.get("dismount") is None):
            inc(f"rider {rid} accepted on {lkey} without observed dismount on final leg",
                link=lkey, rider_id=rid, expected="dismount_observed", observed="missing_dismount")
        if schema_version == 2 and rid in boarded:
            if final_leg.get("depart") is None:
                inc(f"rider {rid} accepted on {lkey} without observed depart on final leg",
                    link=lkey, rider_id=rid, expected="depart_observed", observed="missing_depart")
            if final_leg.get("cart_arrive") is None:
                inc(f"rider {rid} accepted on {lkey} without observed cart_arrive on final leg",
                    link=lkey, rider_id=rid, expected="cart_arrive_observed", observed="missing_cart_arrive")
            if all(final_leg.get(key) is not None for key in ("depart", "cart_arrive", "dismount")):
                try:
                    timing = time_journey(rider_legs[rid], a_ev, is_live, ms_per_tick, settings,
                                          route_stats[lkey].track_length)
                    if timing is not None:
                        route_stats[lkey].timings.append(timing)
                except InconclusiveError as exc:
                    inc(f"rider {rid} on {lkey}: {exc}", link=lkey, rider_id=rid)
                except CheckError as exc:
                    fail(f"rider {rid} on {lkey}: {exc}", link=lkey, rider_id=rid)
        if rid not in paid_riders:
            credited = float(a_ev.get("credited_distance", 0.0))
            expected_single = compute_batch_fare(credited, 1, settings)
            if expected_single > 0:
                fail(f"lost accepted fare: rider {rid} accepted on {lkey} ({credited:.3f}m, expected ~{expected_single}em) but never paid",
                     link=lkey, rider_id=rid, expected="batch_paid", observed="missing_payment")

    # Reconcile boarded riders (waiting/in-flight/expired are noted, not automatically wrong).
    in_flight = sorted(set(boarded) - set(accepted) - expired)
    if in_flight:
        notes.append(f"{len(in_flight)} rider(s) still in flight/unsettled at run end")
    if reboards_total:
        notes.append(f"{reboards_total} rider re-board(s) across different vehicles (possible bounce distance inflation)")

    # Coverage / exercise checks by mode.
    if mode == "single-link":
        if len(links_by_key) < 1:
            inc("single-link mode has no declared links")
        elif sum(r.paid_riders for r in route_stats.values()) < 1:
            inc("single-link mode completed zero paid trips")
    elif mode == "control":
        unexercised = [k for k, rs in route_stats.items() if rs.paid_riders == 0]
        if unexercised:
            inc(f"unexercised control link(s) with 0 paid trips: {', '.join(unexercised[:6])}")
    elif mode == "disconnect-restore":
        if not disconnected_links_seen:
            inc("disconnect-restore mode never recorded a 'disconnected' service_change")
        for lkey in sorted(disconnected_links_seen):
            states = [t["state"] for t in service_transitions if t["link"] == lkey]
            if "restored" not in states:
                inc(f"disconnect-restore link {lkey} was never restored")
            if phase_boarded.get((lkey, "initial"), 0) < 1:
                inc(f"disconnect-restore link {lkey} had no baseline boarding before disconnect")
            if phase_paid.get((lkey, "restored"), 0) < 1:
                inc(f"disconnect-restore link {lkey} had no recovery payment after restore")
            # At least one other link should have continued operating during disconnect.
            other_boarded = any(
                other != lkey and any(
                    (b.get("tick", 0) >= disconnected_at_tick[lkey]
                     and b.get("tick", 0) < next(
                         (t["tick"] for t in service_transitions if t["link"] == lkey and t["state"] == "restored"),
                         10**12))
                    for b in boarded.values() if b.get("link") == other
                )
                for other in links_by_key
            )
            if not other_boarded:
                inc(f"no unaffected link recorded a boarding while {lkey} was disconnected")
    else:
        inc(f"unknown mode '{mode}'")

    # Attribute settled payments to the service window. The drain offers no extra slots.
    end = run_end or {}
    drain_ticks = int(end.get("drain_ticks", 0))
    total_ticks = int(end.get("ticks", max_tick if is_live else round(max_sim_ms / ms_per_tick)))
    window_ticks = int(end.get("window_ticks", total_ticks - drain_ticks))
    if window_ticks <= 0 or drain_ticks < 0 or window_ticks + drain_ticks != total_ticks:
        inc("invalid service window or settlement drain")
    window_sim_ms = window_ticks * ms_per_tick
    for event in accepted.values():
        if economy_ms(event) > window_sim_ms:
            route_stats[event["link"]].accepted_after_window += 1
    for rider in in_flight:
        route_stats[boarded[rider]["link"]].unfinished += 1
    window_sim_hours = window_sim_ms / 3_600_000.0 if window_sim_ms > 0 else 0.0
    total_board_fare = sum(rs.board_fare for rs in route_stats.values())
    total_treasury_exact = sum(rs.treasury_exact for rs in route_stats.values())
    total_paid = sum(rs.paid_riders for rs in route_stats.values())

    status = "fail" if failures else ("inconclusive" if inconclusives else "pass")
    return {
        "path": str(path),
        "schema_version": schema_version,
        "run_id": info.get("run_id"),
        "source": source,
        "case_id": info.get("case_id"),
        "plan": info.get("plan"),
        "mode": mode,
        "target_link": info.get("target_link"),
        "inbound_cart": info.get("inbound_cart"),
        "depart_delay_ticks": info.get("depart_delay_ticks"),
        "revision": info.get("revision"),
        "full_revision": info.get("full_revision"),
        "dirty": info.get("dirty"),
        "seed": info.get("seed"),
        "status": status,
        "failures": failures,
        "inconclusives": inconclusives,
        "notes": notes,
        "unknown_claims": unknown_claims,
        "timing_kind": timing_kind,
        "first_divergent": first_divergent,
        "unmatched_inputs": info.get("unmatched_inputs") or [],
        "scripted_steps": info.get("scripted_steps") or [],
        "settings": settings,
        "window_ticks": window_ticks,
        "drain_ticks": drain_ticks,
        "elapsed_ticks": total_ticks,
        "real_wall_ms": end.get("real_wall_ms"),
        "window_game_s": window_ticks / 20.0,
        "headway_sim_ms": (settings.get("headwayTicks", 0) * ms_per_tick if is_live
                           else settings.get("headwayMs")),
        "window_sim_s": round(window_sim_ms / 1000.0, 3),
        "totals": {
            **timing_summary([trip for rs in route_stats.values() for trip in rs.timings], ms_per_tick),
            "accepted_after_window": sum(rs.accepted_after_window for rs in route_stats.values()),
            "boarded": len(boarded),
            "reboards": reboards_total,
            "multi_board_riders": sum(1 for ls in rider_legs.values() if len(ls) > 1),
            "multi_board_accepted": sum(1 for rid in accepted if len(rider_legs.get(rid, ())) > 1),
            "max_bounce_all": round(max(bounce_distance_all.values()), 3) if bounce_distance_all else 0.0,
            "max_bounce_accepted": round(max((v for k, v in bounce_distance_all.items() if k in accepted), default=0.0), 3),
            "max_bounce_distance_growth": round(max(bounce_distance_all.values()), 3) if bounce_distance_all else 0.0,
            "inbound_seat_reuses": len(inbound_seat_reuses),
            "inbound_seat_reuses_accepted": sum(1 for e in inbound_seat_reuses if e["new_rider"] in accepted),
            "accepted": len(accepted),
            "paid_riders": total_paid,
            "batches": len(seen_batch_ids),
            "expired": len(expired),
            "in_flight": len(in_flight),
            "board_fare": total_board_fare,
            "treasury_whole": sum(rs.treasury_whole for rs in route_stats.values()),
            "treasury_exact": round(total_treasury_exact, 4),
            "arrivals_per_sim_hour": round(total_paid / window_sim_hours, 3) if window_sim_hours > 0 else None,
            "fare_per_sim_hour": round(total_board_fare / window_sim_hours, 3) if window_sim_hours > 0 else None,
            "treasury_per_sim_hour": round(total_treasury_exact / window_sim_hours, 3) if window_sim_hours > 0 else None,
        },
        "routes": {lkey: rs.summary(window_sim_hours, ms_per_tick) for lkey, rs in route_stats.items()},
        "towns": {
            tkey: {
                "arrivals": town_arrivals[tkey],
                "board_fare": town_income_fare[tkey],
                "treasury_whole": town_income_treasury_whole[tkey],
                "treasury_exact": round(town_income_treasury_exact[tkey], 4),
                "background_money": round(background_money.get(tkey, 0.0), 4),
            }
            for tkey in towns_by_key
        },
        "service_transitions": service_transitions,
        "inbound_seat_reuse_events": inbound_seat_reuses[:20],
        "slot_summary": run_end.get("slot_summary") if run_end else None,
        "replay_command": info.get("replay_command", f"python3 tools/rail_calibration.py check {path}"),
    }


def _pct_delta(ref: float | None, val: float | None) -> float | None:
    if ref is None or val is None or ref == 0:
        return None
    return round((val - ref) / ref * 100.0, 2)


def _abs_delta(ref: float | None, val: float | None) -> float | None:
    if ref is None or val is None:
        return None
    return round(val - ref, 3)


def _aggregate_source(runs: list[dict[str, Any]]) -> dict[str, Any]:
    if not runs:
        return {}
    metrics = ("paid_riders", "board_fare", "treasury_exact", "arrivals_per_sim_hour",
               "fare_per_sim_hour", "treasury_per_sim_hour", *TIMING_METRICS)
    totals: dict[str, Any] = {}
    for m in metrics:
        vals = [r["totals"][m] for r in runs if r.get("totals", {}).get(m) is not None]
        if vals:
            mean = statistics.fmean(vals)
            spread = max(vals) - min(vals)
            totals[m] = {"mean": round(mean, 3), "min": round(min(vals), 3), "max": round(max(vals), 3),
                         "spread": round(spread, 3)}
    all_links = sorted({lk for r in runs for lk in r.get("routes", {})})
    routes: dict[str, Any] = {}
    for lk in all_links:
        r_entries = [r["routes"][lk] for r in runs if lk in r.get("routes", {})]
        rm: dict[str, Any] = {}
        for m in ("paid_riders", "mean_credited_distance", "mean_raw_distance",
                  "mean_journey_sim_s", *TIMING_METRICS, "arrivals_per_sim_hour", "fare_per_sim_hour"):
            vals = [e[m] for e in r_entries if e.get(m) is not None]
            if vals:
                rm[m] = {"mean": round(statistics.fmean(vals), 3), "min": round(min(vals), 3),
                         "max": round(max(vals), 3), "spread": round(max(vals) - min(vals), 3)}
        routes[lk] = rm
    return {
        "runs": len(runs),
        "totals": totals,
        "routes": routes,
        "unmatched_inputs": sorted({x for r in runs for x in r.get("unmatched_inputs", [])}),
        "scripted_steps": sorted({x for r in runs for x in r.get("scripted_steps", [])}),
    }


def compare_runs(groups: dict[str, list[Path]], allow_policy_diff: bool = False) -> dict[str, Any]:
    analyzed: dict[str, list[dict[str, Any]]] = {}
    all_statuses: list[str] = []
    mislabeled: list[str] = []
    for source, paths in groups.items():
        if not paths:
            continue
        runs_for_src = []
        for p in paths:
            r = analyze_run(p)
            actual_src = r.get("source")
            if actual_src and actual_src != source:
                mislabeled.append(f"mislabeled loader for {p.name}: expected '{source}', trace reports '{actual_src}'")
            runs_for_src.append(r)
        analyzed[source] = runs_for_src
        all_statuses.extend(r["status"] for r in runs_for_src)

    if "fail" in all_statuses:
        overall = "fail"
    elif "inconclusive" in all_statuses or not all_statuses:
        overall = "inconclusive"
    else:
        overall = "pass"

    # Comparison eligibility is strictly separate from per-run correctness.
    ineligible: list[str] = list(mislabeled)
    flat_runs = [r for runs in analyzed.values() for r in runs]
    seen_ids: set[str] = set()
    for r in flat_runs:
        rid = r.get("run_id")
        if not rid:
            ineligible.append(f"missing run_id in {r.get('path')}")
        elif rid in seen_ids:
            ineligible.append(f"duplicate run_id '{rid}'")
        else:
            seen_ids.add(rid)
        rev = r.get("full_revision") or r.get("revision")
        if not rev or str(rev).lower() in ("unknown", "none"):
            ineligible.append(f"missing revision in run '{rid or r.get('path')}'")
        dirty = r.get("dirty")
        if dirty is True:
            ineligible.append(f"dirty checkout in run '{rid or r.get('path')}'")
        elif dirty is not False:
            ineligible.append(f"unknown cleanliness (missing or invalid dirty flag) in run '{rid or r.get('path')}'")
    for field_name in ("mode", "plan", "case_id"):
        vals = {r.get(field_name) for r in flat_runs if r.get(field_name) is not None}
        if len(vals) > 1:
            ineligible.append(f"mixed {field_name}: {sorted(str(v) for v in vals)}")
    target_vals = {r.get("target_link") for r in flat_runs if r.get("target_link") is not None}
    if len(target_vals) > 1:
        ineligible.append(f"mixed target_link: {sorted(str(v) for v in target_vals)}")
    revs = {r.get("full_revision") or r.get("revision") for r in flat_runs
            if r.get("full_revision") or r.get("revision")}
    if len(revs) > 1:
        ineligible.append(f"mixed revision: {sorted(str(v) for v in revs)}")
    if not allow_policy_diff:
        inbound_vals = {r.get("inbound_cart") for r in flat_runs if r.get("inbound_cart") is not None}
        if len(inbound_vals) > 1:
            ineligible.append(f"mixed inbound_cart policy: {sorted(str(v) for v in inbound_vals)}")
        delay_vals = {r.get("depart_delay_ticks") for r in flat_runs if r.get("depart_delay_ticks") is not None}
        if len(delay_vals) > 1:
            ineligible.append(f"mixed depart_delay_ticks: {sorted(str(v) for v in delay_vals)}")
        win_vals = {r.get("settings", {}).get("windowTicks") for r in flat_runs
                    if r.get("settings", {}).get("windowTicks") is not None}
        if len(win_vals) > 1:
            ineligible.append(f"mixed windowTicks: {sorted(str(v) for v in win_vals)}")
    # Source-specific settings alone cannot compare headwayTicks with headwayMs.
    if any(r.get("settings", {}).get("headwayTicks", 0) for r in flat_runs):
        for field in ("headway_sim_ms", "window_sim_s"):
            values = {r.get(field) for r in flat_runs}
            if len(values) != 1 or any(v is None or v <= 0 for v in values):
                ineligible.append(f"missing or mismatched scheduled {field}")
        scales = {r.get("settings", {}).get("timeScale") for r in flat_runs}
        if len(scales) != 1:
            ineligible.append("mixed scheduled timeScale")
        # Equal cadence alone does not imply equal service on branching networks.
        offers = []
        for run in flat_runs:
            slots = run.get("slot_summary") or {}
            if not slots or set(slots) != set(run.get("routes", {})):
                ineligible.append(f"incomplete scheduled routes in {run.get('run_id')}")
                continue
            budget = {link: row.get("offered") for link, row in slots.items()}
            if any(type(n) is not int or n < 0 for n in budget.values()):
                ineligible.append(f"invalid slot counts in {run.get('run_id')}")
            offers.append(budget)
        if offers and any(budget != offers[0] for budget in offers[1:]):
            ineligible.append("different offered slots per route")
    eligible = len(ineligible) == 0 and overall == "pass"

    aggregates = {src: _aggregate_source(runs) for src, runs in analyzed.items()}
    discrepancies: list[dict[str, Any]] = []
    ref_src = "headless" if "headless" in aggregates else next(iter(aggregates), None)
    if ref_src:
        ref = aggregates[ref_src]
        for src, agg in aggregates.items():
            if src == ref_src:
                continue
            for lk in sorted(set(ref["routes"]) | set(agg["routes"])):
                r_rt = ref["routes"].get(lk, {})
                s_rt = agg["routes"].get(lk, {})
                entry: dict[str, Any] = {"pair": f"{ref_src}_vs_{src}", "link": lk}
                for m in ("mean_credited_distance", "mean_journey_sim_s", *TIMING_METRICS, "arrivals_per_sim_hour", "fare_per_sim_hour"):
                    rv = r_rt.get(m, {}).get("mean")
                    sv = s_rt.get(m, {}).get("mean")
                    if rv is not None or sv is not None:
                        entry[m] = {
                            ref_src: rv,
                            src: sv,
                            "delta": _abs_delta(rv, sv),
                            "pct": _pct_delta(rv, sv),
                        }
                discrepancies.append(entry)

    # Flag unmatched settings between sources
    settings_diff: dict[str, dict[str, Any]] = {}
    if ref_src and analyzed.get(ref_src):
        ref_settings = analyzed[ref_src][0].get("settings", {})
        for src, runs in analyzed.items():
            if src == ref_src or not runs:
                continue
            cur = runs[0].get("settings", {})
            for k in sorted(set(ref_settings) | set(cur)):
                if ref_settings.get(k) != cur.get(k):
                    settings_diff.setdefault(k, {ref_src: ref_settings.get(k)})[src] = cur.get(k)

    return {
        "schema_version": SCHEMA_VERSION,
        "correctness_status": overall,
        "comparison_eligible": eligible,
        "ineligible_reasons": ineligible,
        "reference_source": ref_src,
        "sources": aggregates,
        "settings_diff": settings_diff,
        "route_discrepancies": discrepancies,
        "runs": flat_runs,
    }


def format_single(result: dict[str, Any]) -> str:
    word = {"pass": "PASS", "fail": "FAIL", "inconclusive": "INCONCLUSIVE"}[result["status"]]
    lines = [
        f"CALIBRATION {word}  source={result.get('source')}  case={result.get('case_id')}  "
        f"plan={result.get('plan')}  mode={result.get('mode')}  run={result.get('run_id')}"
    ]
    t = result.get("totals")
    if t:
        lines.append(
            f"  window={result.get('window_sim_s')}s ({result.get('window_ticks')}t)  "
            f"boarded={t['boarded']} accepted={t['accepted']} paid={t['paid_riders']} "
            f"batches={t['batches']} fare={t['board_fare']} treasury={t['treasury_exact']}"
        )
        if t.get("timed_riders"):
            lines.append(f"  timed={t['timed_riders']} basis={result['timing_kind']}  "
                         "prior/wait/ride/dwell/step_delay economy_s="
                         + "/".join(str(t[k]) for k in TIMING_METRICS)
                         + f"  late={t['accepted_after_window']} unfinished={t['in_flight']}")
    for f in result.get("failures", [])[:5]:
        lines.append(f"  FAIL: {f}")
    for i in result.get("inconclusives", [])[:5]:
        lines.append(f"  INCONCLUSIVE: {i}")
    for n in result.get("notes", [])[:3]:
        lines.append(f"  NOTE: {n}")
    if result.get("first_divergent"):
        lines.append(f"  First divergent: {result['first_divergent']}")
    if result.get("status") != "pass":
        lines.append(f"  Replay: {result.get('replay_command')}")
    return "\n".join(lines)


def format_compare(report: dict[str, Any]) -> str:
    word = {"pass": "PASS", "fail": "FAIL", "inconclusive": "INCONCLUSIVE"}[report["correctness_status"]]
    elig = "ELIGIBLE" if report.get("comparison_eligible") else "INELIGIBLE"
    lines = [f"RAIL CALIBRATION COMPARE  correctness={word}  comparison={elig}  (drift below is advisory)"]
    for reason in report.get("ineligible_reasons", [])[:5]:
        lines.append(f"  INELIGIBLE: {reason}")
    for r in report["runs"]:
        t = r.get("totals", {})
        lines.append(
            f"  [{r['status'].upper():12s}] {r.get('source', 'unknown'):8s} run={r.get('run_id')} "
            f"paid={t.get('paid_riders')} fare={t.get('board_fare')} "
            f"treasury={t.get('treasury_exact')} economy_s={r.get('window_sim_s')} "
            f"service_ticks={r.get('window_ticks')} drain_ticks={r.get('drain_ticks')}"
        )
        for msg in r.get("failures", [])[:2]:
            lines.append(f"      FAIL: {msg}")
        for msg in r.get("inconclusives", [])[:2]:
            lines.append(f"      INCONCLUSIVE: {msg}")
    if report["settings_diff"]:
        lines.append("  Unmatched settings:")
        for k, vals in report["settings_diff"].items():
            lines.append(f"    {k}: {vals}")
    if report["route_discrepancies"]:
        lines.append("  Per-route drift (reference=" + str(report["reference_source"]) + "):")
        for d in report["route_discrepancies"][:16]:
            parts = []
            for m, label in (("mean_credited_distance", "dist"), ("mean_journey_sim_s", "time_s"),
                             ("mean_wait_sim_s", "wait_s"), ("mean_ride_sim_s", "ride_s"),
                             ("mean_dwell_sim_s", "dwell_s"), ("mean_step_delay_sim_s", "step_s"),
                             ("arrivals_per_sim_hour", "arr/h"), ("fare_per_sim_hour", "fare/h")):
                if m in d:
                    v = d[m]
                    pct = f"{v['pct']:+.1f}%" if v["pct"] is not None else "n/a"
                    parts.append(f"{label}={v['delta']:+} ({pct})" if v["delta"] is not None else f"{label}=n/a")
            lines.append(f"    {d['pair']} {d['link']}: " + ", ".join(parts))
    return "\n".join(lines)


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    sub = parser.add_subparsers(dest="cmd", required=True)

    p_check = sub.add_parser("check", help="Validate one calibration JSONL file or server log")
    p_check.add_argument("path", type=Path)
    p_check.add_argument("--json", action="store_true")

    p_cmp = sub.add_parser("compare", help="Compare headless, Forge and Fabric calibration runs")
    p_cmp.add_argument("--headless", type=Path, action="append", default=[])
    p_cmp.add_argument("--forge", type=Path, action="append", default=[])
    p_cmp.add_argument("--fabric", type=Path, action="append", default=[])
    p_cmp.add_argument("--out", type=Path, help="Write full machine-readable JSON report")
    p_cmp.add_argument("--json", action="store_true")
    p_cmp.add_argument("--strict", action="store_true", help="Exit 3 when comparison is ineligible")
    p_cmp.add_argument("--allow-policy-diff", action="store_true",
                       help="Allow differing inbound_cart / depart_delay_ticks / windowTicks as experimental arms")

    args = parser.parse_args()
    if args.cmd == "check":
        result = analyze_run(args.path)
        print(json.dumps(result, indent=2) if args.json else format_single(result))
        return {"pass": 0, "fail": 1, "inconclusive": 3}[result["status"]]

    report = compare_runs({"headless": args.headless, "forge": args.forge, "fabric": args.fabric},
                          allow_policy_diff=args.allow_policy_diff)
    if args.out:
        args.out.parent.mkdir(parents=True, exist_ok=True)
        args.out.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(report, indent=2) if args.json else format_compare(report))
    if report["correctness_status"] != "pass":
        return {"fail": 1, "inconclusive": 3}[report["correctness_status"]]
    if args.strict and not report.get("comparison_eligible"):
        return 3
    return 0


if __name__ == "__main__":
    sys.exit(main())
