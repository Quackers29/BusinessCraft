#!/usr/bin/env bash
# Unload a buyer's chunk halfway through a delivery, in a disposable world per loader.
# Exit 0 pass, 1 fail, 3 inconclusive: the chunk never unloaded, so nothing was shown.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"
source "$ROOT/tools/common-lib.sh"

usage() {
    echo "usage: bash tools/verify-chunk-unload.sh [forge|fabric|both] [--offline] [--hold]" >&2
    echo "  --hold  keep the chunks loaded on purpose. The run must then be inconclusive." >&2
    exit 2
}

run_unload() {
    local loader="$1" dir log
    mkdir -p "$ROOT/common/build/verification/chunk-unload"
    dir="$(mktemp -d "$ROOT/common/build/verification/chunk-unload/$loader-XXXXXXXX")"
    log="$dir/server.log"
    echo "CHUNKS  $loader  $dir"
    bc_disposable_server "$loader" "$dir" ${gradle_args[@]+"${gradle_args[@]}"} || return 1
    timeout -k 20s 300s python3 tools/mp-smoke-launch.py "$dir/server-command.json" --working-dir "$dir/server" \
        --xmx 2048m --sysprop "businesscraft.chunkUnload=$mode" --append-arg nogui </dev/null >"$log" 2>&1 || true
    grep -oE 'CHUNK_(UNLOADED|RELOADED) .*' "$log" || true
    if grep -q 'CHUNK_FAIL' "$log"; then
        grep -A4 'CHUNK_FAIL' "$log" >&2
        echo "RESULT chunk-unload $loader FAIL  $log"
        return 1
    elif grep -q 'CHUNK_PASS ' "$log"; then
        echo "RESULT chunk-unload $loader PASS"
    elif grep -q 'CHUNK_INCONCLUSIVE ' "$log"; then
        grep -o 'CHUNK_INCONCLUSIVE .*' "$log" >&2
        echo "RESULT chunk-unload $loader INCONCLUSIVE  $log"
        return 3
    else
        tail -20 "$log" >&2
        echo "RESULT chunk-unload $loader FAIL  no verdict in $log"
        return 1
    fi
}

loaders=(forge fabric)
gradle_args=()
mode=unload
for arg in "$@"; do
    case "$arg" in
        forge|fabric) loaders=("$arg") ;;
        both) loaders=(forge fabric) ;;
        --offline) gradle_args+=(--offline) ;;
        --hold) mode=hold ;;
        *) usage ;;
    esac
done
worst=0
for loader in "${loaders[@]}"; do
    status=0
    run_unload "$loader" || status=$?
    # A failure outranks an inconclusive run.
    if (( status == 1 || (status != 0 && worst == 0) )); then worst=$status; fi
done
exit "$worst"
