"""Run ownership, atomic receipts and the catalogue of stateful test adapters."""
from contextlib import contextmanager
import hashlib
import json
import os
from pathlib import Path
import tempfile

# One entry per runnable JVM campaign. The first entry keeps the v1 CLI default.
WALKS = {
    "contracts": "ContractWalkTest",
    "shared-inventory": "SharedInventoryWalkTest",
    "tourism": "TourismWalkTest",
    "production": "ProductionWalkTest",
    "research": "ResearchWalkTest",
}


class RunBusy(Exception):
    pass


@contextmanager
def exclusive_run(out):
    """A checkout has one Gradle test-results directory. Don't race its writers."""
    with (out / "runner.lock").open("a+b") as lock:
        try:
            if os.name == "nt":
                import msvcrt
                lock.seek(0)
                msvcrt.locking(lock.fileno(), msvcrt.LK_NBLCK, 1)
            else:
                import fcntl
                fcntl.flock(lock.fileno(), fcntl.LOCK_EX | fcntl.LOCK_NB)
        except (BlockingIOError, PermissionError) as exc:
            raise RunBusy("another common verification owns this checkout") from exc
        # Closing the handle releases the lock even if the process is interrupted.
        yield


def publish(path, body):
    """Readers always see complete JSON, including when the writer is interrupted."""
    temp = tempfile.NamedTemporaryFile(dir=path.parent, delete=False, mode="w", encoding="utf-8")
    staging = Path(temp.name)
    try:
        with temp:
            json.dump(body, temp, indent=2)
            temp.write("\n")
        os.replace(staging, path)
    finally:
        staging.unlink(missing_ok=True)


def xml_fingerprint(directory):
    """Bind the receipt to the exact JUnit results instead of guessing from totals."""
    digest = hashlib.sha256()
    for path in sorted(directory.glob("TEST-*.xml")):
        digest.update(path.name.encode("utf-8") + b"\0")
        digest.update(hashlib.sha256(path.read_bytes()).digest())
    return digest.hexdigest()


def read_trace(path):
    doc = json.loads(path.read_text(encoding="utf-8"))
    if not isinstance(doc, dict) or doc.get("version") != 1 or doc.get("scenario") not in tuple(WALKS):
        raise ValueError("expected a version 1 trace for " + ", ".join(WALKS))
    actions = doc.get("actions")
    if not isinstance(actions, list) or not actions or not all(isinstance(a, str) and a for a in actions):
        raise ValueError("expected nonempty concrete actions")
    return doc


def trace_scenario(path):
    return read_trace(path)["scenario"]


def validate_corpus(directory, name, report, budget):
    """An exploration is only complete if every reported edge has a saved, runnable example."""
    stats = report.get("exploration")
    keys = ("actionsPerArm", "prefixActions", "control", "guided", "union", "cases", "replayActions")
    if not isinstance(stats, dict) or any(type(stats.get(k)) is not int for k in keys):
        raise ValueError("missing exploration statistics")
    if stats["actionsPerArm"] != budget or report["actions"] != budget * 2 or not 0 <= stats["prefixActions"] <= budget:
        raise ValueError("unequal exploration budget")
    edges = set(report["transitions"])
    for side, other in [("control", "guided"), ("guided", "control")]:
        unique = stats.get(side + "Only")
        if (not isinstance(unique, list) or not all(isinstance(k, str) for k in unique)
                or len(set(unique)) != len(unique) or not set(unique) <= edges
                or len(edges) - len(unique) != stats[other] or not 0 < stats[side] <= budget):
            raise ValueError("invalid arm comparison")
    if set(stats["controlOnly"]) & set(stats["guidedOnly"]):
        raise ValueError("overlapping exclusive transitions")
    index = json.loads((directory / "index.json").read_text(encoding="utf-8"))
    if (not isinstance(index, dict) or stats["union"] != len(edges) or not 1 <= stats["cases"] <= len(edges)
            or set(index) != {f"case-{i + 1}.json" for i in range(stats["cases"])}):
        raise ValueError("invalid corpus index")
    covered = set()
    replayed = 0
    for filename, sequence in index.items():
        trace = read_trace(directory / filename)
        if (trace["scenario"] != name or not isinstance(sequence, list)
                or not all(isinstance(k, str) for k in sequence)
                or len(sequence) != len(trace["actions"])):
            raise ValueError(f"invalid witness {filename}")
        covered.update(sequence)
        replayed += len(sequence)
    if covered != edges or replayed != stats["replayActions"]:
        raise ValueError("corpus did not reproduce reported coverage")


def collect_walks(root, out, run_id, required, explore_budget=None):
    """Verify every required adapter. A missing result must never count as passing."""
    summaries = {}
    for name in required:
        path = out / name / run_id / "summary.json"
        relative = str(path.relative_to(root))
        try:
            report = json.loads(path.read_text(encoding="utf-8"))
            if not isinstance(report, dict):
                raise ValueError("invalid summary")
            if report.get("status") == "fail":
                reduced = path.with_name("reduced.json")
                if reduced.is_file():
                    report["replay"] = f"./bc-test replay {reduced.relative_to(root)}"
            else:
                counts = report.get("transitions")
                if (report.get("status") != "pass" or not isinstance(counts, dict) or not counts
                        or any(type(v) is not int or v <= 0 for v in counts.values())
                        or type(report.get("actions")) is not int or sum(counts.values()) != report["actions"]):
                    raise ValueError("expected one counted transition per action")
                if explore_budget is not None:
                    validate_corpus(path.parent / "corpus", name, report, explore_budget)
        except (OSError, ValueError) as exc:
            report = dict(status="incomplete", detail=str(exc))
        summaries[name] = dict(report, evidence=relative)
    return summaries
