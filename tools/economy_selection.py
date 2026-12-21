"""Conservative feedback for edits. A heuristic selection is never a full verification run."""
from collections import defaultdict
from pathlib import PurePosixPath
import re
import subprocess


def checkout_state(root):
    """Snapshot the inputs for a run, including staged and untracked files."""
    def git(*args):
        return subprocess.check_output(["git", *args], cwd=root, stderr=subprocess.DEVNULL)

    try:
        head = git("rev-parse", "--verify", "HEAD").strip().decode("ascii")
        return head, bool(git("status", "--porcelain", "--untracked-files=all"))
    except (OSError, subprocess.CalledProcessError):
        return None, None


def run_provenance(root, initial):
    """Only attest a clean run if both snapshots agree on the same clean revision."""
    head, modified = initial
    final_head, final_modified = checkout_state(root)
    if head is None or final_head is None:
        return dict(revision=head, modified=None)
    return dict(revision=head, modified=modified or final_modified or head != final_head)


def changed_files(root, base):
    def git(*args):
        return subprocess.check_output(["git", *args], cwd=root).decode("utf-8", "surrogateescape")

    revision = git("rev-parse", "--verify", "--end-of-options", base + "^{commit}").strip()
    tracked = git("diff", "--no-renames", "--name-only", "-z", revision, "--")
    others = git("ls-files", "--others", "--exclude-standard", "-z")
    return revision, sorted(set(filter(None, (tracked + others).split("\0"))))


def selection(root, paths, smoke):
    """Use direct Java type references, including chains of test helpers, and widen on blind spots."""
    selected = set(smoke)
    reasons = []
    notes = []
    targets = set()
    data = False
    for name in paths:
        path = PurePosixPath(name)
        if name in {"tools/verification_runs.py", "tools/test_economy_runs.py", "tools/verify-economy.py",
                    "tools/economy_selection.py", "tools/economy_checks.py",
                    "tools/test_economy_checks.py", "tools/test_economy_graph.py", "tools/economy_graph.py",
                    "tools/testlab/graph.py", "tools/testlab/observations.py", "tools/testlab/__init__.py"}:
            continue  # The runner executes its Python checks before selection-based JVM tests.
        if path.suffix.lower() in {".md", ".txt"} and not name.startswith("common/src/"):
            continue
        if name.startswith(("forge/", "fabric/")):
            notes.append("Loader edits need separate loader checks. This run covers common code only.")
        if name.startswith("common/src/") and path.suffix == ".java":
            targets.add(path.stem)
        elif name.startswith("common/src/main/resources/") and path.suffix == ".csv":
            data = True
        else:
            reasons.append(f"unmapped file {name}")
    if data:
        selected.update(("*.config.*", "*.production.*", "*.debug.production.*", "*.town.components.*",
                         "*.town.ai.*", "*.economy.*", "*.contract.*", "*.town.data.*", "*TouristTrade*Test"))
    if targets and not reasons:
        index = defaultdict(set)
        tests = set()
        for file in (root / "common/src/test/java").rglob("*.java"):
            text = file.read_text(encoding="utf-8")
            if file.stem.endswith("Test") and re.search(r"@(Test|ParameterizedTest|RepeatedTest|TestFactory|TestTemplate)\b", text):
                tests.add(file.stem)
            for token in set(re.findall(r"\b[A-Z][A-Za-z0-9_]*\b", text)):
                index[token].add(file.stem)
        for target in sorted(targets):
            queue = [target]
            seen = set()
            while queue:
                token = queue.pop()
                if token not in seen:
                    seen.add(token)
                    queue.extend(index[token] - seen)
            matches = seen & tests
            if not matches:
                reasons.append(f"no test reference for {target}")
            selected.update("*." + name for name in matches)
    if not data and not targets and not reasons:
        notes.append("No JVM or data changes detected. Running the diagnostic test classes.")
    if len(selected) > 90:
        reasons.append("broad change")
    return dict(scope="all common" if reasons else "selected common",
                filters=[] if reasons else sorted(selected),
                reasons=reasons, notes=sorted(set(notes)), files=paths)
