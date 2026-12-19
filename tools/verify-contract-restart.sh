#!/usr/bin/env bash
# A fresh working directory per loader. Only the first process gets a copy of the template.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"
source "$ROOT/tools/common-lib.sh"

run_restart() {
    local loader="$1" dir log phase
    mkdir -p "$ROOT/common/build/verification/restarts"
    dir="$(mktemp -d "$ROOT/common/build/verification/restarts/$loader-XXXXXXXX")"
    echo "RESTART  $loader  $dir"
    bc_disposable_server "$loader" "$dir" ${gradle_args[@]+"${gradle_args[@]}"} || exit 1
    for phase in seed resume audit; do
        log="$dir/$phase.log"
        if ! timeout -k 20s 180s python3 tools/mp-smoke-launch.py "$dir/server-command.json" --working-dir "$dir/server" \
                --xmx 2048m --sysprop "businesscraft.contractRestart=$phase" --append-arg nogui \
                </dev/null >"$log" 2>&1 || ! grep -q "RESTART_PASS phase=$phase " "$log"; then
            echo "FAIL  $loader $phase  $log" >&2
            grep -A8 'RESTART_FAIL' "$log" >&2 || tail -20 "$log" >&2
            exit 1
        fi
        grep -m1 -o "RESTART_PASS phase=$phase .*" "$log"
    done
    echo "RESULT restart $loader PASS"
}

if (( $# > 2 )) || [[ -n "${2:-}" && "$2" != --offline ]]; then
    echo "usage: bash tools/verify-contract-restart.sh [forge|fabric|both] [--offline]" >&2
    exit 2
fi
gradle_args=()
if [[ "${2:-}" == --offline ]]; then gradle_args+=(--offline); fi
case "${1:-both}" in
    forge|fabric) run_restart "$1" ;;
    both) run_restart forge; run_restart fabric ;;
    *) echo "usage: bash tools/verify-contract-restart.sh [forge|fabric|both] [--offline]" >&2; exit 2 ;;
esac
