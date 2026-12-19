#!/usr/bin/env bash
# Are tourists accepted just before a normal server stop paid, once? Two disposable worlds per loader, each
# booted three times. Exit 0 pass, 1 fail, 3 inconclusive: the run did not catch the fares waiting.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"
source "$ROOT/tools/common-lib.sh"
RUNS="$ROOT/common/build/verification/tourism-restarts"

usage() {
    echo "usage: bash tools/verify-tourism-restart.sh [forge|fabric|both] [--offline] [--fault no-flush|no-hook]" >&2
    echo "  --fault  break a throwaway copy of the code. The shutdown case must fail and the control pass." >&2
    echo "           no-flush: the mod's stop handler pays nothing. no-hook: the loader never calls it." >&2
    exit 2
}

# Three boots of one world. A phase that ends badly leaves the later ones missing.
run_case() {
    local dir="$1" case="$2" phase code
    for phase in seed resume audit; do
        code=0
        timeout -k 20s 180s python3 tools/mp-smoke-launch.py "$dir/server-command.json" --working-dir "$dir/server" \
            --xmx 2048m --sysprop "businesscraft.tourismRestart=$case:$phase" --append-arg nogui \
            </dev/null >"$dir/$phase.log" 2>&1 || code=$?
        printf '\nTOURISM_EXIT %s\n' "$code" >>"$dir/$phase.log"
        if (( code != 0 )); then return; fi
    done
}

# Builds one world per case and names the run in $dir. Gradle runs one at a time.
prepare() {
    local loader="$1" case port=25600
    # Apart, so two loaders can be started together.
    if [[ "$loader" == fabric ]]; then port=25660; fi
    mkdir -p "$RUNS"
    dir="$(mktemp -d "$RUNS/$loader-XXXXXXXX")"
    echo "TOURISM  $loader  $dir"
    for case in control shutdown; do
        mkdir "$dir/$case"
        bc_disposable_server "$loader" "$dir/$case" ${gradle_args[@]+"${gradle_args[@]}"} || return 1
        python3 tools/tourism_restart_evidence.py --configure "$dir/$case/server/config/businesscraft.toml" || return 1
        # Both servers run at once, so a port that is free now is not enough.
        port="$(bc_free_port "$port")" || return 1
        sed -i "s/^server-port=.*/server-port=$port/" "$dir/$case/server/server.properties"
        port=$((port + 1))
    done
}

# A copy of the tracked and new files with one fault, run by its own copy of this script.
run_fault() {
    local copy results file files loader caught=1
    mkdir -p "$ROOT/common/build" "$RUNS"
    # Two checkouts building at once can wreck Fabric Loom's shared cache.
    exec 9>"$ROOT/common/build/tourism-fault.lock"
    flock 9
    copy="$(mktemp -d "$ROOT/common/build/tourism-fault-XXXXXXXX")"
    results="$RUNS/fault-$fault-${copy##*-}"
    git ls-files -z --cached --others --exclude-standard | tar --null -T - -cf - | tar -xf - -C "$copy"
    if [[ "$fault" == no-flush ]]; then
        files=(common/src/main/java/com/quackers29/businesscraft/town/TownManager.java)
        sed -i 's|platformTourists\.flushPendingVisits(level);|// injected fault: nothing is paid|' "$copy/${files[0]}"
    else
        files=(forge/src/main/java/com/quackers29/businesscraft/forge/BusinessCraftForge.java
               fabric/src/main/java/com/quackers29/businesscraft/fabric/BusinessCraftFabric.java)
        sed -i 's|TownManager\.get(.*level)\.onServerStopping();|// injected fault: never called|' "${files[@]/#/$copy/}"
    fi
    for file in "${files[@]}"; do
        if diff "$file" "$copy/$file"; then
            echo "FAIL  the fault $fault no longer matches $file" >&2
            rm -rf "$copy"
            return 1
        fi
    done
    for loader in "${loaders[@]}"; do
        mkdir -p "$copy/$loader/run"
        cp "$ROOT/$loader/run/eula.txt" "$copy/$loader/run/"
    done
    SHOWCASE_TEMPLATE="$(bc_ensure_template)" bash "$copy/tools/verify-tourism-restart.sh" "$which" \
        ${gradle_args[@]+"${gradle_args[@]}"} 2>&1 | tee "$copy/verdict.txt" || true
    mkdir -p "$results"
    cp "$copy/verdict.txt" "$results/"
    (cd "$copy/common/build/verification/tourism-restarts/" && tar -cf - --exclude server -- *) | tar -xf - -C "$results" || true
    rm -rf "$copy"
    for loader in "${loaders[@]}"; do
        if grep -q "^RESULT tourism-restart $loader FAIL  control=pass shutdown=fail" "$results/verdict.txt"; then
            echo "RESULT tourism-restart-fault $loader $fault CAUGHT  $results"
        else
            echo "RESULT tourism-restart-fault $loader $fault MISSED  $results"
            caught=0
        fi
    done
    (( caught ))
}

which=both
loaders=(forge fabric)
gradle_args=()
fault=
while (( $# )); do
    case "$1" in
        forge|fabric) which="$1"; loaders=("$1") ;;
        both) which=both; loaders=(forge fabric) ;;
        --offline) gradle_args+=(--offline) ;;
        --fault) fault="${2:-}"; [[ "$fault" == no-flush || "$fault" == no-hook ]] || usage; shift ;;
        *) usage ;;
    esac
    shift
done
if [[ -n "$fault" ]]; then
    run_fault || exit 1
    exit 0
fi
worst=0
# A failure outranks an inconclusive run.
note_status() { if (( $1 == 1 || ($1 != 0 && worst == 0) )); then worst=$1; fi; }

dirs=()
for loader in "${loaders[@]}"; do
    if prepare "$loader"; then dirs+=("$dir"); else note_status 1; fi
done
for dir in ${dirs[@]+"${dirs[@]}"}; do
    run_case "$dir/control" control &
    run_case "$dir/shutdown" shutdown &
done
wait
for dir in ${dirs[@]+"${dirs[@]}"}; do
    status=0
    python3 tools/tourism_restart_evidence.py "$dir" || status=$?
    note_status "$status"
done
exit "$worst"
