#!/usr/bin/env bash
# Run BusinessCraft rail calibration headlessly, on Forge, or on Fabric, and compare results.
#
#   bash tools/verify-rail-calibration.sh headless [single-link|control|disconnect-restore] [120-chain] [--offline]
#   bash tools/verify-rail-calibration.sh forge    [single-link|control|disconnect-restore] [120-chain] [--offline]
#   bash tools/verify-rail-calibration.sh fabric   [single-link|control|disconnect-restore] [120-chain] [--offline]
#   bash tools/verify-rail-calibration.sh both     [single-link|control|disconnect-restore] [120-chain] [--offline]
#   bash tools/verify-rail-calibration.sh compare  [single-link|control|disconnect-restore] [120-chain] [--offline]
#   bash tools/verify-rail-calibration.sh fault    <dup-fare|drop-fare|no-board> <calibration.jsonl>
#
# Exit codes match tools/rail_calibration.py: 0 pass, 1 fail, 3 inconclusive.
# Existing tools/showcase-play.sh verify-network and production CSV logs are unchanged.

set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"
# shellcheck source=tools/showcase-output-lib.sh
source "$ROOT/tools/showcase-output-lib.sh"
# shellcheck source=tools/showcase-play.sh
source "$ROOT/tools/showcase-play.sh"

OFFLINE=""
ARGS=()
for arg in "$@"; do
    if [[ "$arg" == "--offline" ]]; then
        OFFLINE="--offline"
        BC_OFFLINE=1
    else
        ARGS+=("$arg")
    fi
done

TARGET="${ARGS[0]:-}"
MODE="${ARGS[1]:-single-link}"
PLAN="${ARGS[2]:-120-chain}"
CAL_ROOT="$ROOT/common/build/rail-calibration"
mkdir -p "$CAL_ROOT"
REVISION="$(git rev-parse --short HEAD 2>/dev/null || echo unknown)"
RUN_LABEL="${CAL_RUN_LABEL:-}"

usage() {
    sed -n '2,9p' "$0" | sed 's/^# \{0,1\}//' >&2
    exit 2
}

run_headless() {
    local mode="$1" plan="$2" label="${3:-}"
    local suffix=""
    [[ -n "$label" ]] && suffix="-${label}"
    local name="headless-${mode}-${plan}${suffix}"
    local out_dir="$CAL_ROOT/$name"
    local run_id="${name}-$(date -u +%Y%m%d%H%M%S)"
    rm -rf "$out_dir"
    local -a extra=()
    [[ -n "$OFFLINE" ]] && extra+=(--offline)
    echo "Running headless calibration: mode=$mode plan=$plan id=$run_id"
    ./gradlew "${extra[@]}" :common:railCalibration \
        -Dcal.name="$name" \
        -Dcal.mode="$mode" \
        -Dcal.plan="$plan" \
        -Dcal.hours="${CAL_HOURS:-1}" \
        -Dcal.scale="${CAL_SCALE:-20}" \
        -Dcal.seed="${CAL_SEED:-29}" \
        -Dcal.targetLink="${CAL_TARGET_LINK:-0>4}" \
        -Dcal.runId="$run_id" \
        -Dcal.revision="$REVISION" \
        --console=plain >"$CAL_ROOT/${name}.gradle.log" 2>&1
    python3 "$ROOT/tools/rail_calibration.py" check "$out_dir/calibration.jsonl"
    LAST_JSONL="$out_dir/calibration.jsonl"
}

run_live() {
    local loader="$1" mode="$2" plan="$3" label="${4:-}"
    local suffix=""
    [[ -n "$label" ]] && suffix="-${label}"
    local name="${loader}-${mode}-${plan}${suffix}"
    local run_id="${name}-$(date -u +%Y%m%d%H%M%S)"
    local run_base="$CAL_ROOT/live-${name}"
    rm -rf "$run_base"
    mkdir -p "$run_base"
    local server_dir="$run_base/server"
    local log_dir="$run_base/production"
    local server_spec="$run_base/server-command.json"
    local server_console="$run_base/server-console.log"
    local fifo="$run_base/server-stdin"
    mkdir -p "$server_dir" "$log_dir" "$run_base/logs"
    touch "$run_base/logs/.session-start"

    local template wanted port
    template="$(bc_ensure_template)"
    wanted="${BC_PLAY_PORT:-25565}"
    [[ -z "${BC_PLAY_PORT:-}" && "$loader" == "fabric" ]] && wanted=25566
    port="$(bc_free_port "$wanted")"

    RUN_DIR="$run_base"
    echo "Resolving :${loader}:runServer launch command (mode=$mode plan=$plan id=$run_id)"
    dump_command "$loader" runServer "$server_spec" -PmpSmoke=play-production

    printf 'eula=true\n' >"$server_dir/eula.txt"
    write_server_config "production" "$server_dir"
    write_server_properties "$server_dir/server.properties" "$port"
    echo "server-ip=127.0.0.1" >>"$server_dir/server.properties"
    rm -rf "$server_dir/world"
    cp -a "$template" "$server_dir/world"
    rm -f "$server_dir/world/session.lock" "$server_dir/showcase-play-ready.json" "$server_dir/logs/latest.log"

    mkfifo "$fifo"
    local default_ticks=2400
    local default_min_trips=2
    if [[ "$mode" == "control" ]]; then
        default_ticks=3600
        default_min_trips=1
    elif [[ "$mode" == "disconnect-restore" ]]; then
        default_ticks=4800
        default_min_trips=1
    fi
    local ticks="${CAL_TICKS:-$default_ticks}"
    local min_trips="${CAL_MIN_TRIPS:-$default_min_trips}"
    local disc_ticks="${CAL_DISCONNECT_TICKS:-800}"

    local -a props=(
        --sysprop businesscraft.debug.productionEventLog=true
        --sysprop "businesscraft.debug.productionEventLogDir=$log_dir"
        --sysprop "businesscraft.showcase.railPlan=$plan"
        --sysprop "businesscraft.calibration.mode=$mode"
        --sysprop "businesscraft.calibration.loader=$loader"
        --sysprop "businesscraft.calibration.runId=$run_id"
        --sysprop "businesscraft.calibration.revision=$REVISION"
        --sysprop "businesscraft.calibration.ticks=$ticks"
        --sysprop "businesscraft.calibration.minTrips=$min_trips"
        --sysprop "businesscraft.calibration.targetLink=${CAL_TARGET_LINK:-0>4}"
        --sysprop "businesscraft.calibration.disconnectTicks=$disc_ticks"
    )

    local spid="" sstart=""
    cleanup_live() {
        if [[ -n "$spid" ]] && pid_alive "$spid" "$sstart"; then
            if [[ -p "$fifo" ]]; then
                { printf 'save-all flush\nstop\n' >&3; } 3<>"$fifo" 2>/dev/null || true
            fi
            for _ in $(seq 1 60); do
                pid_alive "$spid" "$sstart" || break
                sleep 1
            done
            stop_pid "$spid" "$sstart" || true
        fi
        rm -f "$fifo" 2>/dev/null || true
    }
    trap cleanup_live EXIT

    setsid python3 "$ROOT/tools/mp-smoke-launch.py" "$server_spec" --working-dir "$server_dir" \
        --xmx 2048m "${props[@]}" --append-arg nogui <>"$fifo" >"$server_console" 2>&1 &
    spid=$!
    sleep 1
    sstart="$(pid_start "$spid" || true)"

    if ! wait_server_ready "$spid" "$sstart" "$server_dir/logs/latest.log" "$server_console" \
            "$server_dir/showcase-play-ready.json"; then
        tail -n 40 "$server_console" >&2 || true
        tail -n 30 "$server_dir/logs/latest.log" >&2 || true
        return 1
    fi

    local deadline=$((SECONDS + ${CAL_TIMEOUT:-420}))
    local saw_done=0
    while pid_alive "$spid" "$sstart" && (( SECONDS < deadline )); do
        if grep -q 'CAL_DONE ' "$server_dir/logs/latest.log" 2>/dev/null; then
            saw_done=1
            break
        fi
        sleep 2
    done
    cleanup_live
    trap - EXIT

    # Extract CAL_EVENT lines into a standalone JSONL file for portable replay/comparison.
    local jsonl="$run_base/calibration.jsonl"
    python3 - "$server_dir/logs/latest.log" "$jsonl" <<'PY'
import re, sys
src, dst = sys.argv[1], sys.argv[2]
pat = re.compile(r"CAL_EVENT\s+(\{.*\})\s*$")
count = 0
with open(src, encoding="utf-8", errors="replace") as fin, open(dst, "w", encoding="utf-8") as fout:
    for line in fin:
        m = pat.search(line)
        if m:
            fout.write(m.group(1) + "\n")
            count += 1
print(f"Extracted {count} CAL_EVENT line(s) -> {dst}")
PY
    if (( saw_done != 1 )); then
        echo "CALIBRATION INCONCLUSIVE: $loader did not log CAL_DONE before timeout (see $server_dir/logs/latest.log)" >&2
    fi
    grep -E 'PLAY_CART_STUCK|CAL_TIMEOUT' "$server_dir/logs/latest.log" 2>/dev/null || true
    python3 "$ROOT/tools/rail_calibration.py" check "$jsonl"
    LAST_JSONL="$jsonl"
}

run_fault() {
    local fault="$1" src="$2"
    [[ -f "$src" ]] || { echo "Missing source JSONL: $src" >&2; exit 2; }
    local dst="$CAL_ROOT/fault-${fault}.jsonl"
    python3 - "$fault" "$src" "$dst" <<'PY'
import json, sys
fault, src, dst = sys.argv[1], sys.argv[2], sys.argv[3]
rows = [json.loads(line) for line in open(src, encoding="utf-8") if line.strip()]
out = []
injected = False
if fault == "dup-fare":
    for r in rows:
        out.append(r)
        if not injected and r.get("event") == "batch_paid" and r.get("member_ids"):
            dup = dict(r)
            dup["batch_id"] = str(r["batch_id"]) + "-dup"
            dup["reward_id"] = (str(r["reward_id"]) + "-dup") if r.get("reward_id") else None
            dup["seq"] = 999999
            out.append(dup)
            injected = True
elif fault == "drop-fare":
    for r in rows:
        if not injected and r.get("event") == "batch_paid" and r.get("member_ids"):
            injected = True
            continue
        out.append(r)
elif fault == "no-board":
    for r in rows:
        if not injected and r.get("event") == "board":
            injected = True
            continue
        if r.get("event") == "accept" and injected and r.get("from_origin_observed") is True:
            r = dict(r)
            r["from_origin_observed"] = False
        out.append(r)
else:
    raise SystemExit(f"Unknown fault: {fault}")
if not injected:
    raise SystemExit(f"Could not inject fault {fault}: no matching event in {src}")
with open(dst, "w", encoding="utf-8") as f:
    for r in out:
        f.write(json.dumps(r) + "\n")
PY
    set +e
    python3 "$ROOT/tools/rail_calibration.py" check "$dst"
    local code=$?
    set -e
    if [[ "$fault" == "no-board" && "$code" -eq 3 ]]; then
        echo "FAULT CAUGHT ($fault): checker returned INCONCLUSIVE (exit 3) as required"
        exit 0
    elif [[ "$fault" != "no-board" && "$code" -eq 1 ]]; then
        echo "FAULT CAUGHT ($fault): checker returned FAIL (exit 1) as required"
        exit 0
    fi
    echo "FAULT MISSED ($fault): expected non-pass, got exit $code" >&2
    exit 1
}

LAST_JSONL=""
case "$TARGET" in
    headless)
        run_headless "$MODE" "$PLAN" "$RUN_LABEL"
        ;;
    forge|fabric)
        run_live "$TARGET" "$MODE" "$PLAN" "$RUN_LABEL"
        ;;
    both)
        run_live forge "$MODE" "$PLAN" "$RUN_LABEL"
        forge_jsonl="$LAST_JSONL"
        run_live fabric "$MODE" "$PLAN" "$RUN_LABEL"
        fabric_jsonl="$LAST_JSONL"
        python3 "$ROOT/tools/rail_calibration.py" compare \
            --forge "$forge_jsonl" --fabric "$fabric_jsonl" \
            --out "$CAL_ROOT/compare-both-${MODE}-${PLAN}.json"
        ;;
    compare)
        run_headless "$MODE" "$PLAN" "$RUN_LABEL"
        headless_jsonl="$LAST_JSONL"
        run_live forge "$MODE" "$PLAN" "$RUN_LABEL"
        forge_jsonl="$LAST_JSONL"
        run_live fabric "$MODE" "$PLAN" "$RUN_LABEL"
        fabric_jsonl="$LAST_JSONL"
        python3 "$ROOT/tools/rail_calibration.py" compare \
            --headless "$headless_jsonl" --forge "$forge_jsonl" --fabric "$fabric_jsonl" \
            --out "$CAL_ROOT/compare-${MODE}-${PLAN}.json"
        ;;
    fault)
        [[ ${#ARGS[@]} -eq 3 ]] || usage
        run_fault "${ARGS[1]}" "${ARGS[2]}"
        ;;
    *)
        usage
        ;;
esac
