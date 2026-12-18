#!/usr/bin/env bash
# A fresh working directory per loader. Only the first process gets a copy of the template.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"
source "$ROOT/tools/common-lib.sh"

run_restart() {
    local loader="$1" dir server spec template log phase
    mkdir -p "$ROOT/common/build/verification/restarts"
    dir="$(mktemp -d "$ROOT/common/build/verification/restarts/$loader-XXXXXXXX")"
    server="$dir/server"
    spec="$dir/server-command.json"
    echo "RESTART  $loader  $dir"
    mkdir "$server"
    template="$(bc_ensure_template)"
    cp -a "$template" "$server/world"
    if ! grep -q '^eula=true' "$ROOT/$loader/run/eula.txt"; then
        echo "Missing local Minecraft EULA acceptance in $loader/run/eula.txt" >&2
        exit 1
    fi
    cp "$ROOT/$loader/run/eula.txt" "$server/eula.txt"
    bc_write_server_properties "$server/server.properties" "$(bc_free_port 25600)"
    echo "server-ip=127.0.0.1" >>"$server/server.properties"
    if ! bc_gradle ":${loader}:runServer" "${gradle_args[@]}" -PmpSmoke=setup \
            -PmpSmokeDumpCommand="$spec" --console=plain >"$dir/gradle.log" 2>&1; then
        tail -30 "$dir/gradle.log" >&2
        exit 1
    fi
    for phase in seed resume audit; do
        log="$dir/$phase.log"
        if ! timeout -k 20s 180s python3 tools/mp-smoke-launch.py "$spec" --working-dir "$server" \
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
