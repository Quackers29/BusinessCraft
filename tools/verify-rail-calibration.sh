#!/usr/bin/env bash
# Run BusinessCraft rail calibration headlessly, on Forge, or on Fabric, and compare results.
#
#   bash tools/verify-rail-calibration.sh headless     [single-link|control|disconnect-restore] [120-chain] [--offline]
#   bash tools/verify-rail-calibration.sh forge        [single-link|control|disconnect-restore] [120-chain] [--offline]
#   bash tools/verify-rail-calibration.sh fabric       [single-link|control|disconnect-restore] [120-chain] [--offline]
#   bash tools/verify-rail-calibration.sh both         [single-link|control|disconnect-restore] [120-chain] [--offline]
#   bash tools/verify-rail-calibration.sh compare      [single-link|control|disconnect-restore] [120-chain] [--offline]
#   bash tools/verify-rail-calibration.sh paired-bounce [120-chain] [--offline]
#   bash tools/verify-rail-calibration.sh protect-pair  [120-chain] [--offline]
#   bash tools/verify-rail-calibration.sh scheduled-compare [single-link|control] [120-chain] [--offline]
#   bash tools/verify-rail-calibration.sh fault        <dup-fare|drop-fare|no-board|no-dismount|bad-vid|bad-board-link|no-depart|no-cart-arrive|bad-riding-subtotal> <calibration.jsonl>
#
# Every attempt writes to a fresh immutable directory under common/build/rail-calibration/runs/.
# Exit codes match tools/rail_calibration.py: 0 pass, 1 fail, 3 inconclusive/ineligible.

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
RUNS_ROOT="$CAL_ROOT/runs"
mkdir -p "$RUNS_ROOT"
REVISION="$(git rev-parse --short HEAD 2>/dev/null || echo unknown)"
FULL_REVISION="$(git rev-parse HEAD 2>/dev/null || echo unknown)"
if [[ -n "$(git status --porcelain 2>/dev/null || true)" ]]; then
    DIRTY="true"
else
    DIRTY="false"
fi
RUN_LABEL="${CAL_RUN_LABEL:-}"
INBOUND_CART="${CAL_INBOUND_CART:-hold}"
DEPART_DELAY_TICKS="${CAL_DEPART_DELAY_TICKS:-20}"
HEADWAY_TICKS="${CAL_HEADWAY_TICKS:-0}"
HEADWAY_MS="${CAL_HEADWAY_MS:-120000}"
SPEED_BPS="${CAL_SPEED_BPS:-6.0}"
TARGET_LINK="${CAL_TARGET_LINK:-0>4}"

usage() {
    sed -n '2,12p' "$0" | sed 's/^# \{0,1\}//' >&2
    exit 2
}

make_unique_dir() {
    local prefix="$1"
    local stamp rand dir
    stamp="$(date -u +%Y%m%d%H%M%S)"
    rand="$(python3 -c 'import secrets; print(secrets.token_hex(3))')"
    dir="$RUNS_ROOT/${prefix}-${stamp}-${rand}"
    if [[ -e "$dir" ]]; then
        echo "Refusing to overwrite existing run directory: $dir" >&2
        exit 2
    fi
    mkdir -p "$dir"
    echo "$dir"
}

write_metadata() {
    local out_dir="$1" source="$2" mode="$3" plan="$4" run_id="$5" seed_desc="$6"
    python3 - "$out_dir/metadata.json" "$run_id" "$source" "$mode" "$plan" "$TARGET_LINK" \
        "$INBOUND_CART" "$DEPART_DELAY_TICKS" "$HEADWAY_TICKS" "$REVISION" "$FULL_REVISION" "$DIRTY" "$seed_desc" <<'PY'
import json, sys, datetime
(path, run_id, source, mode, plan, target_link, inbound_cart, depart_delay,
 headway_ticks, rev, full_rev, dirty, seed_desc) = sys.argv[1:]
data = {
    "run_id": run_id,
    "created_utc": datetime.datetime.now(datetime.timezone.utc).isoformat(),
    "source": source,
    "mode": mode,
    "plan": plan,
    "target_link": target_link,
    "inbound_cart": inbound_cart,
    "depart_delay_ticks": int(depart_delay),
    "headway_ticks": int(headway_ticks),
    "revision": rev,
    "full_revision": full_rev,
    "dirty": dirty.lower() == "true",
    "demand_mode": seed_desc,
}
with open(path, "w", encoding="utf-8") as f:
    json.dump(data, f, indent=2)
    f.write("\n")
PY
}

run_headless() {
    local mode="$1" plan="$2" label="${3:-}"
    local suffix=""
    [[ -n "$label" ]] && suffix="-${label}"
    local prefix="headless-${mode}-${plan}${suffix}"
    local out_dir
    out_dir="$(make_unique_dir "$prefix")"
    local run_id
    run_id="$(basename "$out_dir")"
    local gradle_name="$run_id"
    write_metadata "$out_dir" "headless" "$mode" "$plan" "$run_id" "seeded:${CAL_SEED:-29}"

    local -a extra=()
    [[ -n "$OFFLINE" ]] && extra+=(--offline)
    echo "Running headless calibration: mode=$mode plan=$plan id=$run_id"
    ./gradlew "${extra[@]}" :common:railCalibration \
        -Dcal.name="$gradle_name" \
        -Dcal.mode="$mode" \
        -Dcal.plan="$plan" \
        -Dcal.hours="${CAL_HOURS:-1}" \
        -Dcal.scale="${CAL_SCALE:-20}" \
        -Dcal.seed="${CAL_SEED:-29}" \
        -Dcal.headwayMs="$HEADWAY_MS" \
        -Dcal.speedBlocksPerSec="$SPEED_BPS" \
        -Dcal.targetLink="$TARGET_LINK" \
        -Dcal.runId="$run_id" \
        -Dcal.revision="$REVISION" \
        -Dcal.fullRevision="$FULL_REVISION" \
        -Dcal.dirty="$DIRTY" \
        --console=plain >"$out_dir/gradle.log" 2>&1
    cp -f "$CAL_ROOT/$gradle_name/calibration.jsonl" "$out_dir/calibration.jsonl"
    python3 "$ROOT/tools/rail_calibration.py" check "$out_dir/calibration.jsonl"
    LAST_JSONL="$out_dir/calibration.jsonl"
}

run_live() {
    local loader="$1" mode="$2" plan="$3" label="${4:-}"
    local suffix=""
    [[ -n "$label" ]] && suffix="-${label}"
    local prefix="${loader}-${mode}-${plan}-${INBOUND_CART}${suffix}"
    local run_base
    run_base="$(make_unique_dir "$prefix")"
    local run_id
    run_id="$(basename "$run_base")"
    local server_dir="$run_base/server"
    local log_dir="$run_base/production"
    local server_spec="$run_base/server-command.json"
    local server_console="$run_base/server-console.log"
    local fifo="$run_base/server-stdin"
    mkdir -p "$server_dir" "$log_dir" "$run_base/logs"
    touch "$run_base/logs/.session-start"
    write_metadata "$run_base" "$loader" "$mode" "$plan" "$run_id" "uncontrolled_live"

    local template wanted port
    template="$(bc_ensure_template)"
    wanted="${BC_PLAY_PORT:-25565}"
    [[ -z "${BC_PLAY_PORT:-}" && "$loader" == "fabric" ]] && wanted=25566
    port="$(bc_free_port "$wanted")"

    RUN_DIR="$run_base"
    echo "Resolving :${loader}:runServer launch command (mode=$mode plan=$plan inbound=$INBOUND_CART delay=$DEPART_DELAY_TICKS id=$run_id)"
    local -a extra=()
    [[ -n "$OFFLINE" ]] && extra+=(--offline)
    dump_command "$loader" runServer "$server_spec" -PmpSmoke=play-production "${extra[@]}"

    if ! grep -q '^eula=true' "$ROOT/$loader/run/eula.txt"; then
        echo "Missing local Minecraft EULA acceptance in $loader/run/eula.txt" >&2
        return 1
    fi
    cp "$ROOT/$loader/run/eula.txt" "$server_dir/eula.txt"
    write_server_config "production" "$server_dir"
    write_server_properties "$server_dir/server.properties" "$port"
    echo "server-ip=127.0.0.1" >>"$server_dir/server.properties"
    [[ ! -e "$server_dir/world" ]] || { echo "Expected a fresh calibration directory" >&2; return 1; }
    cp -a "$template" "$server_dir/world"
    rm -f "$server_dir/world/session.lock" "$server_dir/showcase-play-ready.json" "$server_dir/logs/latest.log"

    mkfifo "$fifo"
    local default_ticks=2400
    local default_min_trips=2
    if [[ "$mode" == "control" ]]; then
        default_ticks=1800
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
        --sysprop "businesscraft.calibration.fullRevision=$FULL_REVISION"
        --sysprop "businesscraft.calibration.dirty=$DIRTY"
        --sysprop "businesscraft.calibration.ticks=$ticks"
        --sysprop "businesscraft.calibration.minTrips=$min_trips"
        --sysprop "businesscraft.calibration.targetLink=$TARGET_LINK"
        --sysprop "businesscraft.calibration.disconnectTicks=$disc_ticks"
        --sysprop "businesscraft.calibration.inboundCart=$INBOUND_CART"
        --sysprop "businesscraft.calibration.departDelayTicks=$DEPART_DELAY_TICKS"
        --sysprop "businesscraft.calibration.headwayTicks=$HEADWAY_TICKS"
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
    local stamp
    stamp="$(date -u +%Y%m%d%H%M%S)"
    local dst="$CAL_ROOT/fault-${fault}-${stamp}.jsonl"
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
elif fault == "no-dismount":
    for r in rows:
        if r.get("event") == "dismount":
            injected = True
            continue
        out.append(r)
elif fault == "bad-vid":
    for r in rows:
        if not injected and r.get("event") == "dismount" and r.get("vehicle_id") is not None:
            r = dict(r)
            r["vehicle_id"] = int(r["vehicle_id"]) + 9999
            injected = True
        out.append(r)
elif fault == "bad-board-link":
    links = [f"{l['from_key']}>{l['to_key']}" for l in rows[0].get("links", [])]
    for r in rows:
        if not injected and r.get("event") == "board":
            alt = next((lk for lk in links if lk != r.get("link")), None)
            if alt:
                r = dict(r)
                r["link"] = alt
                r["origin_key"], r["dest_key"] = alt.split(">")
                injected = True
        out.append(r)
elif fault == "no-depart":
    for r in rows:
        if r.get("event") == "depart":
            injected = True
            continue
        out.append(r)
elif fault == "no-cart-arrive":
    for r in rows:
        if r.get("event") == "cart_arrive":
            injected = True
            continue
        out.append(r)
elif fault == "bad-riding-subtotal":
    for r in rows:
        if not injected and r.get("event") == "accept" and isinstance(r.get("distance_breakdown"), dict):
            r = dict(r)
            bd = dict(r["distance_breakdown"])
            bd["riding_blocks"] = round(float(bd.get("riding_blocks", 0.0)) + 5.0, 3)
            r["distance_breakdown"] = bd
            injected = True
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
    if [[ "$fault" == "no-board" || "$fault" == "no-dismount" || "$fault" == "no-depart" || "$fault" == "no-cart-arrive" ]]; then
        if [[ "$code" -eq 3 ]]; then
            echo "FAULT CAUGHT ($fault): checker returned INCONCLUSIVE (exit 3) as required"
            exit 0
        fi
    elif [[ "$code" -eq 1 ]]; then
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
        stamp="$(date -u +%Y%m%d%H%M%S)"
        python3 "$ROOT/tools/rail_calibration.py" compare \
            --forge "$forge_jsonl" --fabric "$fabric_jsonl" \
            --out "$CAL_ROOT/compare-both-${MODE}-${PLAN}-${stamp}.json"
        ;;
    compare)
        run_headless "$MODE" "$PLAN" "$RUN_LABEL"
        headless_jsonl="$LAST_JSONL"
        run_live forge "$MODE" "$PLAN" "$RUN_LABEL"
        forge_jsonl="$LAST_JSONL"
        run_live fabric "$MODE" "$PLAN" "$RUN_LABEL"
        fabric_jsonl="$LAST_JSONL"
        stamp="$(date -u +%Y%m%d%H%M%S)"
        python3 "$ROOT/tools/rail_calibration.py" compare \
            --headless "$headless_jsonl" --forge "$forge_jsonl" --fabric "$fabric_jsonl" \
            --out "$CAL_ROOT/compare-${MODE}-${PLAN}-${stamp}.json"
        ;;
    paired-bounce)
        PLAN="${ARGS[1]:-120-chain}"
        stamp="$(date -u +%Y%m%d%H%M%S)"
        hold_forge=() hold_fabric=() rem_forge=() rem_fabric=()
        for rep in r1 r2; do
            INBOUND_CART="hold" run_live forge control "$PLAN" "bounce-${rep}"
            hold_forge+=("$LAST_JSONL")
            INBOUND_CART="remove-empty" run_live forge control "$PLAN" "bounce-${rep}"
            rem_forge+=("$LAST_JSONL")
            INBOUND_CART="hold" run_live fabric control "$PLAN" "bounce-${rep}"
            hold_fabric+=("$LAST_JSONL")
            INBOUND_CART="remove-empty" run_live fabric control "$PLAN" "bounce-${rep}"
            rem_fabric+=("$LAST_JSONL")
        done
        python3 "$ROOT/tools/rail_calibration.py" compare --strict \
            --forge "${hold_forge[0]}" --forge "${hold_forge[1]}" \
            --fabric "${hold_fabric[0]}" --fabric "${hold_fabric[1]}" \
            --out "$CAL_ROOT/paired-hold-${PLAN}-${stamp}.json"
        python3 "$ROOT/tools/rail_calibration.py" compare --strict \
            --forge "${rem_forge[0]}" --forge "${rem_forge[1]}" \
            --fabric "${rem_fabric[0]}" --fabric "${rem_fabric[1]}" \
            --out "$CAL_ROOT/paired-remove-empty-${PLAN}-${stamp}.json"
        ;;
    protect-pair)
        PLAN="${ARGS[1]:-120-chain}"
        stamp="$(date -u +%Y%m%d%H%M%S)"
        hold_forge=() hold_fabric=() rem_forge=() rem_fabric=() prot_forge=() prot_fabric=()
        for rep in r1 r2; do
            INBOUND_CART="hold" run_live forge control "$PLAN" "arm-${rep}"
            hold_forge+=("$LAST_JSONL")
            INBOUND_CART="remove-empty" run_live forge control "$PLAN" "arm-${rep}"
            rem_forge+=("$LAST_JSONL")
            INBOUND_CART="protect-inbound" run_live forge control "$PLAN" "arm-${rep}"
            prot_forge+=("$LAST_JSONL")
            INBOUND_CART="hold" run_live fabric control "$PLAN" "arm-${rep}"
            hold_fabric+=("$LAST_JSONL")
            INBOUND_CART="remove-empty" run_live fabric control "$PLAN" "arm-${rep}"
            rem_fabric+=("$LAST_JSONL")
            INBOUND_CART="protect-inbound" run_live fabric control "$PLAN" "arm-${rep}"
            prot_fabric+=("$LAST_JSONL")
        done
        python3 "$ROOT/tools/rail_calibration.py" compare --strict \
            --forge "${hold_forge[0]}" --forge "${hold_forge[1]}" \
            --fabric "${hold_fabric[0]}" --fabric "${hold_fabric[1]}" \
            --out "$CAL_ROOT/arm-hold-${PLAN}-${stamp}.json"
        python3 "$ROOT/tools/rail_calibration.py" compare --strict \
            --forge "${rem_forge[0]}" --forge "${rem_forge[1]}" \
            --fabric "${rem_fabric[0]}" --fabric "${rem_fabric[1]}" \
            --out "$CAL_ROOT/arm-remove-empty-${PLAN}-${stamp}.json"
        python3 "$ROOT/tools/rail_calibration.py" compare --strict \
            --forge "${prot_forge[0]}" --forge "${prot_forge[1]}" \
            --fabric "${prot_fabric[0]}" --fabric "${prot_fabric[1]}" \
            --out "$CAL_ROOT/arm-protect-inbound-${PLAN}-${stamp}.json"
        python3 "$ROOT/tools/rail_calibration.py" compare --allow-policy-diff \
            --forge "${hold_forge[0]}" --forge "${prot_forge[0]}" \
            --fabric "${hold_fabric[0]}" --fabric "${prot_fabric[0]}" \
            --out "$CAL_ROOT/arm-hold-vs-protect-${PLAN}-${stamp}.json"
        ;;
    scheduled-compare)
        stamp="$(date -u +%Y%m%d%H%M%S)"
        HEADWAY_TICKS="${CAL_HEADWAY_TICKS:-600}"
        CAL_TICKS="${CAL_TICKS:-2400}"
        CAL_SCALE="${CAL_SCALE:-20}"
        HEADWAY_MS="$(python3 -c "print(int($HEADWAY_TICKS * 50 * $CAL_SCALE))")"
        CAL_HOURS="$(python3 -c "print($CAL_TICKS * 50 * $CAL_SCALE / 3600000.0)")"
        INBOUND_CART="${CAL_INBOUND_CART:-protect-inbound}"
        run_headless "$MODE" "$PLAN" "sched"
        headless_jsonl="$LAST_JSONL"
        run_live forge "$MODE" "$PLAN" "sched"
        forge_jsonl="$LAST_JSONL"
        run_live fabric "$MODE" "$PLAN" "sched"
        fabric_jsonl="$LAST_JSONL"
        python3 "$ROOT/tools/rail_calibration.py" compare --strict \
            --headless "$headless_jsonl" --forge "$forge_jsonl" --fabric "$fabric_jsonl" \
            --out "$CAL_ROOT/scheduled-compare-${MODE}-${PLAN}-${stamp}.json"
        ;;
    fault)
        [[ ${#ARGS[@]} -eq 3 ]] || usage
        run_fault "${ARGS[1]}" "${ARGS[2]}"
        ;;
    *)
        usage
        ;;
esac
