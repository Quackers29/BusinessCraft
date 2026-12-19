#!/usr/bin/env python3
"""Judge the courier stage of the multiplayer smoke.

    mp_courier_evidence.py <run-dir> --loader forge    writes <run-dir>/courier.json
    mp_courier_evidence.py --self-test

Three sources have to agree: the server's own checks (courier-server.json), what each client was told
about the job, and the order in which the server log says the two requests were handled. A run where
only one request reached the server proves nothing about a race, so it fails.
"""

from __future__ import annotations

import argparse
import copy
import json
from pathlib import Path
import re
import subprocess
import sys

PLAYERS = ("BC_Alpha", "BC_Beta")
QUANTITY = 20
# The order each round asks for. None means both pressed at once and either may win.
ROUNDS = {"alpha-first": "BC_Alpha", "beta-first": "BC_Beta", "winner-disconnects": None, "shared-buffer": "BC_Alpha"}
REQUEST = re.compile(r"Contract ([0-9a-f-]{36}) (courier job accepted by|has no courier job open for) ([0-9a-f-]{36})")


def requests(log: str) -> dict[str, list[tuple[str, str]]]:
    """Courier requests per contract, in the order the server handled them."""
    found: dict[str, list[tuple[str, str]]] = {}
    for contract, outcome, player in REQUEST.findall(log):
        found.setdefault(contract, []).append(("accepted" if "accepted" in outcome else "refused", player))
    return found


def view_issues(label: str, views: dict, expected: dict) -> list[str]:
    issues = []
    for player in PLAYERS:
        seen = views.get(player)
        if seen != expected:
            issues.append(f"{label}: {player} was shown {seen}, expected {expected}")
    return issues


def evaluate(doc: dict, log: str) -> list[str]:
    issues = []
    if doc.get("ok") is not True:
        issues.append(f"server: {doc.get('failure') or 'courier stage did not pass'}")
    players = doc.get("players") or {}
    rounds = doc.get("rounds") or []
    if [row.get("id") for row in rounds] != list(ROUNDS):
        issues.append(f"rounds {[row.get('id') for row in rounds]} are not {list(ROUNDS)}")
    handled = requests(log)
    for row in rounds:
        name = row.get("id")
        for check in row.get("checks") or [{"rule": "any check", "ok": False}]:
            if check.get("ok") is not True:
                issues.append(f"{name}: {check}")
        winner = row.get("winner")
        if winner not in PLAYERS:
            issues.append(f"{name}: no winner was recorded")
            continue
        loser = PLAYERS[1 - PLAYERS.index(winner)]
        wanted = ROUNDS.get(name)
        if wanted and winner != wanted:
            issues.append(f"{name}: {winner} won, but {wanted} asked first")
        # The race itself, then the loser's retries.
        retries = 2 if name == "winner-disconnects" else 1
        expected = [("accepted", players.get(winner))] + [("refused", players.get(loser))] * (1 + retries)
        if handled.get(row.get("contract")) != expected:
            issues.append(f"{name}: server handled {handled.get(row.get('contract'))}, expected {expected}")
        issues += view_issues(f"{name} after the race", row.get("assigned") or {},
                              dict(courier=winner, canAccept=False, delivered=0, finished=False))
        if name in ("alpha-first", "beta-first"):
            issues += view_issues(f"{name} after delivery", row.get("after") or {},
                                  dict(courier=winner, canAccept=False, delivered=QUANTITY, finished=True))
        if name == "winner-disconnects":
            issues += view_issues(f"{name} after the mail", row.get("after") or {},
                                  dict(courier="Snail Mail", canAccept=False, delivered=0, finished=True))
        if name == "shared-buffer" and not isinstance(row.get("cargoTakenByLoser"), int):
            issues.append(f"{name}: the buffer was not probed")
    return issues


def known_gaps(doc: dict) -> list[str]:
    return [f"{row['loserTook']} of {QUANTITY} cargo items left the shared Payment Board buffer with the player who lost the job"
            for row in ({"loserTook": r.get("cargoTakenByLoser")} for r in doc.get("rounds") or []) if row["loserTook"]]


def git(*args: str) -> str | None:
    try:
        return subprocess.run(["git", *args], cwd=Path(__file__).resolve().parent, capture_output=True,
                              text=True, check=True).stdout.strip()
    except (OSError, subprocess.CalledProcessError):
        return None


def judge(run: Path, loader: str) -> dict:
    try:
        doc = json.loads((run / "courier-server.json").read_text(encoding="utf-8"))
        issues = evaluate(doc, (run / "logs" / "server.log").read_text(encoding="utf-8", errors="replace"))
    except (OSError, ValueError) as exc:
        doc, issues = {}, [f"no courier evidence: {exc}"]
    changes = git("status", "--porcelain")
    return dict(version=1, feature="contracts", evidence="multiplayer", status="fail" if issues else "pass",
                run=run.name, loader=loader, revision=git("rev-parse", "HEAD"),
                modified=None if changes is None else bool(changes),
                rounds=[dict(id=row.get("id"), first=row.get("first"), winner=row.get("winner"),
                             checks=len(row.get("checks") or [])) for row in doc.get("rounds") or []],
                failures=issues, knownGaps=known_gaps(doc))


def sample() -> tuple[dict, str]:
    ids = dict(zip(PLAYERS, ("00000000-0000-3000-8000-00000000000a", "00000000-0000-3000-8000-00000000000b")))
    rounds, log = [], []
    for number, (name, first) in enumerate(ROUNDS.items()):
        winner = first or "BC_Beta"
        loser = PLAYERS[1 - PLAYERS.index(winner)]
        contract = f"00000000-0000-4000-8000-{number:012d}"
        log.append(f"[Server thread/INFO]: Contract {contract} courier job accepted by {ids[winner]}")
        log += [f"[Server thread/WARN]: Contract {contract} has no courier job open for {ids[loser]}"] \
            * (3 if name == "winner-disconnects" else 2)
        mail = name == "winner-disconnects"
        view = dict(courier=winner, canAccept=False, delivered=0, finished=False)
        after = dict(courier="Snail Mail" if mail else winner, canAccept=False, delivered=0 if mail else QUANTITY, finished=True)
        row = dict(id=name, contract=contract, winner=winner, checks=[dict(rule="x", ok=True)],
                   assigned={p: dict(view) for p in PLAYERS})
        if name == "shared-buffer":
            row["cargoTakenByLoser"] = 0
        else:
            row["after"] = {p: dict(after) for p in PLAYERS}
        rounds.append(row)
    return dict(ok=True, failure="", players=ids, rounds=rounds), "\n".join(log)


def self_test() -> None:
    doc, log = sample()
    if evaluate(doc, log) or known_gaps(doc):
        raise SystemExit(f"self-test: a clean race was rejected: {evaluate(doc, log)}")
    lines = log.splitlines()

    def rejects(label: str, change=lambda d: None, text: str = log) -> None:
        bad = copy.deepcopy(doc)
        change(bad)
        if not evaluate(bad, text):
            raise SystemExit(f"self-test: accepted {label}")

    rejects("a server log with no requests", text="")
    rejects("a race where the losing request never arrived", text="\n".join(lines[:1] + lines[2:]))
    rejects("two accepted requests for one job", text="\n".join(
        [lines[0], lines[1].replace("has no courier job open for", "courier job accepted by")] + lines[2:]))
    rejects("a refusal logged before the winning request", text="\n".join([lines[1], lines[0]] + lines[2:]))
    rejects("a failed server check", lambda d: d["rounds"][0]["checks"][0].update(ok=False))
    rejects("a round with no checks", lambda d: d["rounds"][0].update(checks=[]))
    rejects("a missing round", lambda d: d["rounds"].pop())
    rejects("a race won by the later request", lambda d: d["rounds"][0].update(winner="BC_Beta"))
    rejects("clients that disagree", lambda d: d["rounds"][0]["assigned"]["BC_Beta"].update(courier="BC_Beta"))
    rejects("a client still offered the job", lambda d: d["rounds"][1]["assigned"]["BC_Alpha"].update(canAccept=True))
    rejects("an incomplete delivery", lambda d: d["rounds"][1]["after"]["BC_Alpha"].update(delivered=19))
    rejects("an unfinished stage", lambda d: d.update(ok=False))
    doc["rounds"][3]["cargoTakenByLoser"] = 20
    if evaluate(doc, log) or len(known_gaps(doc)) != 1:
        raise SystemExit("self-test: the shared buffer should be reported as a known gap")
    print("mp-smoke courier self-test passed")


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("run", type=Path, nargs="?")
    parser.add_argument("--loader", choices=("forge", "fabric"))
    parser.add_argument("--self-test", action="store_true")
    args = parser.parse_args()
    if args.self_test:
        self_test()
        return 0
    if args.run is None or args.loader is None:
        parser.error("give a run directory and --loader, or --self-test")
    verdict = judge(args.run, args.loader)
    (args.run / "courier.json").write_text(json.dumps(verdict, indent=2) + "\n", encoding="utf-8")
    for row in verdict["rounds"]:
        print(f"COURIER  {row['id']}  winner={row['winner']}  {row['checks']} checks")
    for gap in verdict["knownGaps"]:
        print(f"KNOWN GAP  {gap}")
    for issue in verdict["failures"]:
        print(f"  {issue}", file=sys.stderr)
    print(f"COURIER  {verdict['status']}  {args.run / 'courier.json'}")
    return 0 if verdict["status"] == "pass" else 1


if __name__ == "__main__":
    sys.exit(main())
