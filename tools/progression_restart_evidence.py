#!/usr/bin/env python3
"""Prepare the disposable progression fixture and independently judge its three server logs."""
import argparse
import json
import math
from pathlib import Path
import re
import sys
from uuid import UUID

from server_fixture import BUNDLED, configure
from economy_selection import run_provenance
from verification_runs import publish

SETTINGS = {"production.enabled": "true", "production.speedMultiplier": "1.0",
            "production.labourAllocation": "false", "research.enabled": "true", "research.speedMultiplier": "1.0",
            "tourists.enabled": "false", "contracts.enabled": "false", "trading.enabled": "false"}
EXTRA = {
    "productions.csv": "lab_mill,Lab Mill,0.05,wood:0.5,,planks:1.5,,\n",
    "upgrades.csv": ("lab_start,cat,Workshop,,,Start mill,0,,stat:pop_cap:10;stat:storage_cap_all:20;unlock:lab_mill\n"
                     "lab_store,cat,Store,,lab_start,More storage,0.1,wood:2;wood:1,stat:storage_cap_all:5\n"),
    "kits.csv": "lab_kit,Restart Lab,Test workshop,minecraft:plains,1,lab_start,pop:3;wood:10\n",
}


def prepare(directory):
    # This fixture must never overwrite a developer's files.
    target = directory / "businesscraft"
    target.mkdir(parents=True, exist_ok=False)
    with (directory / "businesscraft.toml").open("x", encoding="utf-8") as output:
        output.write(configure((BUNDLED / "businesscraft.toml").read_text(encoding="utf-8"), SETTINGS))
    for name, rows in EXTRA.items():
        with (target / name).open("x", encoding="utf-8") as output:
            output.write((BUNDLED / name).read_text(encoding="utf-8").rstrip() + "\n" + rows)


PHASES = {"seed": [("start", 0), ("charged", 0), ("end", 120)],
          "resume": [("loaded", 0), ("end", 40)], "audit": [("loaded", 0), ("end", 40)]}
TOWNS = ("control", "interrupted")


class Missing(Exception):
    """The observation needed to judge this boundary is absent."""


class Failure(Exception):
    """The observed state contradicts the contract."""


def read_boot(run, loader, phase):
    text = (run / f"{phase}.log").read_text(encoding="utf-8", errors="replace")
    if "PROGRESSION_FAIL" in text:
        raise Failure(f"{phase} fixture error, see {phase}.log")
    exits = re.findall(r"^PROGRESSION_EXIT (\d+)$", text, re.M)
    if len(exits) != 1 or exits[0] in ("124", "137"):
        raise Missing(f"{phase} did not complete normally")
    if exits[0] != "0":
        raise Failure(f"{phase} exited with code {exits[0]}")
    rows = [json.loads(line) for line in re.findall(r"PROGRESSION_STATE (.*)", text)]
    if not all(isinstance(row, dict) for row in rows):
        raise Missing(f"{phase} invalid state")
    if [(row.get("point"), row.get("frame")) for row in rows] != PHASES[phase]:
        raise Missing(f"{phase} missing, repeated or unordered observation")
    for row in rows:
        if (row.get("loader"), row.get("phase")) != (loader, phase):
            raise Failure(f"{phase} loader or phase mismatch")
        if row.get("count") != 2:
            raise Failure(f"{phase} expected exactly two towns")
        if not all(isinstance(row.get(town), dict) for town in TOWNS):
            raise Missing(f"{phase} incomplete town data")
    return rows


def expected(seconds, charged=True):
    # Independently count whole cycles and half units. At six seconds the paid project finishes.
    cycles, remainder = divmod(seconds, 3)
    done = seconds == 6
    return dict(wood=10 - (3 if charged else 0) - cycles // 2, planks=3 * cycles // 2,
                woodCarry=(cycles % 2) / 2, planksCarry=(cycles % 2) / 2, millSeconds=remainder,
                project="lab_store" if charged and not done else "", researchSeconds=0 if done else seconds,
                level=int(done), capacity=25 if done else 20, linked=True)


def compare(where, row, target):
    for key, want in target.items():
        if key not in row:
            raise Missing(f"{where} missing {key}")
        got = row[key]
        if type(want) in (int, float):
            ok = type(got) in (int, float) and math.isfinite(got)
            if ok:
                ok = math.isclose(got, want, abs_tol=1e-4, rel_tol=0) if key.endswith("Seconds") else got == want
        else:
            ok = type(got) is type(want) and got == want
        if not ok:
            raise Failure(f"{where} {key} expected {want!r}, got {got!r}")


def verify(run, loader):
    identities = {}
    boots = set()
    for phase in PHASES:
        rows = read_boot(run, loader, phase)
        boot = UUID(rows[0]["boot"])
        if boot in boots:
            raise Missing(f"{phase} reused a server boot")
        boots.add(boot)
        for row in rows:
            point = row["point"]
            if UUID(row["boot"]) != boot:
                raise Failure(f"{phase} mixed server boots")
            for town in TOWNS:
                state = row[town]
                here = f"{phase}/{point}/{town}"
                identity = UUID(state["id"])
                if identities.setdefault(town, identity) != identity or identities.get(TOWNS[0]) == identities.get(TOWNS[1]):
                    raise Failure(f"{here} town identity changed or reused")
                seconds = 6
                if point in ("start", "charged"):
                    seconds = 0
                elif town == "interrupted" and (phase == "seed" or (phase, point) == ("resume", "loaded")):
                    seconds = 4
                compare(here, state, expected(seconds, charged=point != "start"))


def judge(run, loader):
    try:
        verify(run, loader)
    except Failure as exc:
        return {"status": "fail", "note": str(exc)}
    except (Missing, OSError, ValueError, TypeError, KeyError, AttributeError, OverflowError) as exc:
        return {"status": "unknown", "note": str(exc)}
    return {"status": "pass", "note": "3 boots, 2 linked towns, 6 wood, 3 planks, one storage upgrade each"}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument("--prepare", action="store_true")
    mode.add_argument("--finish", action="store_true", help="record the launcher checkout after the final boot")
    parser.add_argument("directory", type=Path)
    args = parser.parse_args()
    if args.prepare:
        prepare(args.directory)
        return 0
    loader = args.directory.name.split("-")[0]
    if loader not in ("forge", "fabric"):
        parser.error("expected a forge-* or fabric-* attempt directory")
    result = judge(args.directory, loader)
    if args.finish:
        first = json.loads((args.directory / "provenance.json").read_text(encoding="utf-8"))
        result.update(run_provenance(Path(__file__).resolve().parents[1], (first["revision"], first["modified"])))
        publish(args.directory / "result.json", result)
    print(f"PROGRESSION  {loader}  {result['status'].upper()}  {result['note']}")
    return {"pass": 0, "fail": 1, "unknown": 3}[result["status"]]


if __name__ == "__main__":
    sys.exit(main())
