#!/usr/bin/env python3
"""Judge one run of tools/verify-tourism-restart.sh from its six server logs.

    python3 tools/tourism_restart_evidence.py common/build/verification/tourism-restarts/forge-XXXXXXXX

Exit 0 pass, 1 fail, 3 inconclusive. The servers only report what their town holds. The expected money is
here, worked out from the fixture: two visitors times 400 blocks at 100 blocks an emerald is 8 emeralds,
and a quarter of that goes to the treasury. tools/evidence_report.py uses the same judge.
"""

from __future__ import annotations

import argparse
import json
from pathlib import Path
import re
import sys

ROOT = Path(__file__).resolve().parents[1]
CASES = ("control", "shutdown")
POINTS = dict(seed=("start", "{seeded}", "stopping"), resume=("loaded", "settled", "stopping"),
              audit=("loaded", "settled", "stopping"))
SEEDED = dict(control="paid", shutdown="accepted")
VISITORS, BLOCKS, FARE, BONUS = 2, 800, 8, 2
# Two dwell checks, a batch window and a look to spare, so a late second payment would be seen.
WATCH_TICKS = 200
SETTINGS = dict(blocksPerEmerald=100, minimumBlocks=100, curve=1.0, milestones=False, bonus="TREASURY",
                bonusPercent=25, production=False, contracts=False)
CONFIG = {"tourists.maxTravelDistanceMultiplier": "2.0", "tourists.arrivalReward": '"treasury"',
          "tourists.arrivalRewardSize": "25", "economy.metersPerEmerald": "100", "economy.minPayoutDistance": "100",
          "economy.payoutCurveExponent": "1.0", "milestones.enabled": "false",
          # Towns must not earn or spend anything themselves.
          "production.enabled": "false", "contracts.enabled": "false", "trading.enabled": "false",
          "research.enabled": "false"}


class Fail(Exception):
    """The mod did something wrong."""


class Unknown(Exception):
    """The run does not show what it set out to show."""


def configure(text: str) -> str:
    """The shipped settings with this fixture's values. A setting that no longer exists is an error."""
    left, section, out = dict(CONFIG), "", []
    for line in text.splitlines():
        header = re.fullmatch(r"\s*\[([\w.]+)\]\s*", line)
        section = header[1] if header else section
        setting = re.match(r"(\s*)(\w+)\s*=", line)
        value = left.pop(f"{section}.{setting[2]}", None) if setting else None
        out.append(line if value is None else f"{setting[1]}{setting[2]} = {value}")
    if left:
        raise SystemExit(f"not in businesscraft.toml: {', '.join(left)}")
    return "\n".join(out) + "\n"


def states(log: Path, loader: str, case: str, phase: str) -> dict[str, dict]:
    """The snapshots of one boot by name, after checking that the server stopped by itself."""
    name = f"{case}/{phase}"
    if not log.is_file():
        raise Unknown(f"{name} is missing")
    text = log.read_text(encoding="utf-8", errors="replace")
    if "TOURISM_FAIL" in text:
        raise Fail(f"{name} stopped with an error")
    code = re.findall(r"^TOURISM_EXIT (\d+)$", text, re.M)
    if len(code) != 1:
        raise Unknown(f"{name} did not finish")
    if code[0] != "0":
        raise Fail(f"{name} exited with code {code[0]}")
    found: dict[str, dict] = {}
    for body in re.findall(r"TOURISM_STATE (\{.*\})\s*$", text, re.M):
        try:
            state = json.loads(body)
        except ValueError:
            raise Unknown(f"{name} has an unreadable state") from None
        if (state.get("loader"), state.get("case"), state.get("phase")) != (loader, case, phase):
            raise Unknown(f"{name} holds another run's log")
        if state.get("settings") != SETTINGS:
            raise Unknown(f"{name} ran with other settings")
        if found.setdefault(state.get("point"), state) is not state:
            raise Unknown(f"{name} reports {state.get('point')} twice")
    for point in POINTS[phase]:
        point = point.format(seeded=SEEDED[case])
        # Without this one the next boot still tells whether the fares were paid.
        if point not in found and not (phase == "seed" and point == "stopping"):
            raise Unknown(f"{name} never reported {point}")
    return found


def paid(where: str, state: dict, start: dict) -> str:
    """Both visitors paid exactly once. Returns the reward ID."""
    for key in ("town", "origin"):
        if state[key] != start[key]:
            raise Fail(f"{where}: {key} changed its ID")
    rewards = [(row["source"], row["status"], row["emeralds"], row["stacks"], row["tourists"], row["blocks"])
               for row in state["rewards"]]
    for what, expected, actual in (
            ("open fares", [("TOURIST_ARRIVAL", "UNCLAIMED", FARE, 1, str(VISITORS), BLOCKS // VISITORS)], rewards),
            ("paid visitors", VISITORS, state["visitors"]),
            ("treasury bonus", BONUS, state["treasury"] - start["treasury"]),
            ("waiting visitors", 0, state["pendingVisitors"]),
            ("tourists still standing", 0, state["standingTourists"]),
            ("town centre linked", True, state["centreLinked"])):
        if expected != actual:
            raise Fail(f"{where}: {what} expected {expected}, got {actual}")
    return state["rewards"][0]["id"]


def unpaid(where: str, state: dict, start: dict) -> None:
    """Both visitors accepted and nothing paid, on a platform that is still running."""
    if state["rewards"] or state["visitors"] or state["treasury"] != start["treasury"]:
        raise Unknown(f"{where}: already paid, so the shutdown had nothing to do")
    if not state["platformLive"]:
        raise Unknown(f"{where}: the platform was not running")
    if state["pendingVisitors"] != VISITORS:
        raise Unknown(f"{where}: {state['pendingVisitors']} visitors waiting")
    if state["pendingBlocks"] != BLOCKS:
        raise Fail(f"{where}: credited {state['pendingBlocks']} blocks, expected {BLOCKS}")


def judge_case(run: Path, loader: str, case: str) -> str:
    """Raises Fail or Unknown, or returns the town ID."""
    boots = {phase: states(run / case / f"{phase}.log", loader, case, phase) for phase in POINTS}
    seed = boots["seed"]
    start = seed["start"]
    if start["rewards"] or start["visitors"] or start["pendingVisitors"] or start["standingTourists"] != VISITORS:
        raise Unknown(f"{case}/seed: not a fresh fixture")
    fares = {}
    if case == "shutdown":
        unpaid("shutdown/seed accepted", seed["accepted"], start)
        if "stopping" in seed:
            unpaid("shutdown/seed stopping", seed["stopping"], start)
            if seed["stopping"]["tick"] != seed["accepted"]["tick"]:
                raise Unknown("shutdown/seed: the server ran on after the stop was requested")
    else:
        for point in ("paid", "stopping"):
            if point in seed:
                fares[f"control/seed {point}"] = paid(f"control/seed {point}", seed[point], start)
    for phase in ("resume", "audit"):
        for point in POINTS[phase]:
            where = f"{case}/{phase} {point}"
            fares[where] = paid(where, boots[phase][point], start)
        loaded, settled = boots[phase]["loaded"], boots[phase]["settled"]
        if not settled["platformLive"] or settled["tick"] - loaded["tick"] < WATCH_TICKS:
            raise Unknown(f"{case}/{phase}: the platform did not run long enough to show a second payment")
    if len(set(fares.values())) != 1:
        raise Fail(f"{case}: the fare changed its ID, {fares}")
    if "stopping" not in seed:
        raise Unknown(f"{case}/seed: nothing recorded at shutdown")
    return start["town"]


def provenance(run: Path) -> dict | None:
    """What both servers ran on, or None when they do not agree."""
    found = []
    for case in CASES:
        try:
            found.append(json.loads((run / case / "provenance.json").read_text(encoding="utf-8")))
        except (OSError, ValueError):
            return None
    return found[0] if found[0] == found[1] and isinstance(found[0], dict) else None


def judge(run: Path, loader: str) -> dict:
    """status is pass, fail or unknown. A failure in either case outranks an incomplete other case."""
    cases, notes, towns = {}, [], {}
    for case in CASES:
        try:
            towns[case] = judge_case(run, loader, case)
            cases[case] = "pass"
        except Fail as problem:
            cases[case] = "fail"
            notes.insert(0, str(problem))
        except Unknown as problem:
            cases[case] = "unknown"
            notes.append(str(problem))
        except (KeyError, TypeError, AttributeError) as problem:
            cases[case] = "unknown"
            notes.append(f"{case}: incomplete state, {problem!r}")
    status = next((s for s in ("fail", "unknown") if s in cases.values()), "pass")
    if status == "pass" and towns["control"] == towns["shutdown"]:
        status, notes = "unknown", ["both cases used the same world"]
    return dict(status=status, note="; ".join(notes) or "fares paid once at shutdown, scripted journeys", cases=cases)


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("run", type=Path, nargs="?", help="run directory, named <loader>-<id>")
    parser.add_argument("--configure", type=Path, metavar="FILE", help="write the fixture's businesscraft.toml and stop")
    args = parser.parse_args()
    if args.configure:
        shipped = ROOT / "common/src/main/resources/assets/businesscraft/config/businesscraft.toml"
        args.configure.parent.mkdir(parents=True, exist_ok=True)
        args.configure.write_text(configure(shipped.read_text(encoding="utf-8")), encoding="utf-8")
        return 0
    if not args.run or not args.run.is_dir():
        parser.error("expected a run directory")
    loader = args.run.resolve().name.split("-")[0]
    result = judge(args.run, loader)
    word = {"pass": "PASS", "fail": "FAIL", "unknown": "INCONCLUSIVE"}[result["status"]]
    print(f"RESULT tourism-restart {loader} {word}  "
          + " ".join(f"{case}={status}" for case, status in result["cases"].items()) + f"  {result['note']}")
    return {"pass": 0, "fail": 1, "unknown": 3}[result["status"]]


if __name__ == "__main__":
    sys.exit(main())
