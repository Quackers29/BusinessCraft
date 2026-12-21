#!/usr/bin/env bash
# Two towns, one normal stop during paid work, then a clean restart and an audit boot.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"
source "$ROOT/tools/common-lib.sh"
runs="$ROOT/common/build/verification/progression-restarts"

usage() {
    echo "usage: bash tools/verify-progression-restart.sh [forge|fabric|both] [--offline]" >&2
    exit 2
}

run_progression() {
    local loader="$1" dir phase code log
    mkdir -p "$runs"
    dir="$(mktemp -d "$runs/$loader-XXXXXXXX")"
    echo "PROGRESSION  $loader  $dir"
    bc_disposable_server "$loader" "$dir" "${gradle_args[@]}"
    python3 tools/progression_restart_evidence.py --prepare "$dir/server/config"
    for phase in seed resume audit; do
        log="$dir/$phase.log"
        code=0
        timeout -k 20s 180s python3 tools/mp-smoke-launch.py "$dir/server-command.json" --working-dir "$dir/server" \
            --xmx 2048m --sysprop "businesscraft.progressionRestart=$phase" --append-arg nogui \
            </dev/null >"$log" 2>&1 || code=$?
        printf '\nPROGRESSION_EXIT %s\n' "$code" >>"$log"
        if (( code != 0 )) || grep -q 'PROGRESSION_FAIL' "$log" || ! grep -q 'PROGRESSION_STATE' "$log"; then
            break
        fi
    done
    python3 tools/progression_restart_evidence.py --finish "$dir"
}

if (( $# > 2 )) || [[ -n "${2:-}" && "$2" != --offline ]]; then usage; fi
gradle_args=()
if [[ "${2:-}" == --offline ]]; then gradle_args+=(--offline); fi
case "${1:-both}" in
    forge|fabric) run_progression "$1" ;;
    both) run_progression forge; run_progression fabric ;;
    *) usage ;;
esac
