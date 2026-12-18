#!/usr/bin/env python3
"""Run the JVM checks locally. Keep full logs and a small machine-readable verdict."""
import argparse
import json
from pathlib import Path
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
BUILD = ROOT / "common" / "build"
OUT = BUILD / "verification"
QUICK = ("*.config.*", "*.debug.production.*", "*.economy.*", "*.contract.*", "*.production.*",
         "*.town.components.*", "*.town.data.*")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--quick", action="store_true", help="focus on config and economy packages")
    parser.add_argument("--tests", action="append", help="pass a Gradle test filter, repeat as needed")
    parser.add_argument("--offline", action="store_true", help="require cached dependencies")
    args = parser.parse_args()
    if args.quick and args.tests:
        parser.error("use --quick or --tests")
    filters = QUICK if args.quick else args.tests or []
    command = ["bash", "./gradlew", ":common:test", "--console=plain"]
    if args.offline:
        command.append("--offline")
    if args.quick:
        command.append("-PquickEconomy")
    for pattern in filters:
        command.extend(["--tests", pattern])

    OUT.mkdir(parents=True, exist_ok=True)
    log = OUT / "gradle.log"
    verdict = OUT / "result.json"
    verdict.write_text('{"status":"incomplete"}\n', encoding="utf-8")
    start = time.monotonic()
    with log.open("wb") as stream:
        status = subprocess.run(command, cwd=ROOT, stdout=stream, stderr=subprocess.STDOUT).returncode
    elapsed = round(time.monotonic() - start, 1)
    # On compile / launcher failure Gradle may have left another invocation's XML.
    output = log.read_text(encoding="utf-8", errors="replace")
    completed = status == 0 or "tests completed," in output
    total = skipped = 0
    failures = []
    if completed:
        for path in sorted((BUILD / "test-results" / "test").glob("TEST-*.xml")):
            root = ET.parse(path).getroot()
            total += int(root.attrib["tests"])
            skipped += int(root.attrib.get("skipped", "0"))
            for case in root.findall("testcase"):
                for error in case.findall("failure") + case.findall("error"):
                    failures.append(dict(test=case.get("classname"), name=case.get("name"),
                                         reason=error.get("message", "").split("\n")[0][:300],
                                         evidence=str(path.relative_to(ROOT))))
    ok = status == 0 and not failures and total > skipped
    result = dict(status="pass" if ok else "fail", total=total, skipped=skipped, failures=failures,
                  seconds=elapsed, command=command, log=str(log.relative_to(ROOT)))
    verdict.write_text(json.dumps(result, indent=2) + "\n", encoding="utf-8")
    print(f"{result['status'].upper()}  {total} tests  {len(failures)} failures  {skipped} skipped  "
          f"{elapsed}s  {verdict.relative_to(ROOT)}")
    for item in failures[:5]:
        print(f"{item['test']}.{item['name']}  {item['reason']}")
    if not ok:
        if not failures:
            lines = [line for line in output.splitlines() if "error:" in line or line.startswith("> ")]
            print("\n".join((lines or output.splitlines())[-6:]))
        print(f"Log  {log.relative_to(ROOT)}")
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main())
