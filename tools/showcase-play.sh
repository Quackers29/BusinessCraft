#!/usr/bin/env bash
# Playable multiplayer showcase: bring up a dedicated dev server with a built-out BusinessCraft
# world, join it from your own launcher (or an opt-in dev client), then shut everything down.
#
#   bash tools/showcase-play.sh start [forge|fabric] [--client]   # server only; --client also opens one
#   bash tools/showcase-play.sh start --production [forge|fabric] # production world, event log on
#   bash tools/showcase-play.sh verify-rail [forge|fabric]        # isolated server, check both lines and stop
#   bash tools/showcase-play.sh verify-network [forge|fabric] [120-chain] # production network
#   bash tools/showcase-play.sh client                            # open a dev client on the running server
#   bash tools/showcase-play.sh status                            # running? loader, port, how to join, logs
#   bash tools/showcase-play.sh stop                              # save and stop what this script launched
#
# start builds the world once (towns, ticket machines in every destination mode, a rail line
# with tourists, contracts, signs, a guide chest), waits for the server's "Done (" line, prints
# the address to join and leaves the server running. No client is started unless you pass
# --client (or run 'client' later); join from your own launcher, or with ./gradlew runClient.
# --production builds a different world: [production], [research] and [contracts] are switched
# on in this server's own config (<loader>/run-play-server/config), never in your normal config.
# Twelve towns on a 4x3 grid, each with a biome kit and sign. The default spacing is 26 blocks.
# verify-network also builds a rail layout with the requested spacing. The world runs 20x faster
# (ShowcaseProductionLayout.TIME_SCALE), and so do the Town Centre graphs (a graph hour is 3 real minutes). On stop the event log writes production-report-*.md,
# a per-town time series and one row per auction next to the CSV. It also replaces that
# server's items.csv, productions.csv, needs.csv, upgrades.csv, biomes.csv, kits.csv and tourist_trades.csv with the bundled copies, and
# writes the production event CSV into showcase-output/<run>/production/. The game never
# overwrites an existing CSV; this start does, because a run dir created before the bundled
# install still has the old generated files (different biomes column order, and no
# farming_advanced). A plain 'start' restores the tour world and removes the production toml
# marker. The event log stays off unless you pass --production.
# stop ends only the processes recorded in the session file. A client you started yourself is
# left alone. Both are safe to repeat, with or without a client.
#
# Environment: SHOWCASE_TEMPLATE (superflat template world), BC_PLAY_NAME (player name of the
# dev client, default BC_Player), BC_PLAY_PORT (first port to try;
# default 25565 forge / 25566 fabric), BC_NO_DAEMON=1 (no Gradle daemon).
# Output: showcase-output/<timestamp>_play_<loader>/ (logs). See tools/SHOWCASE-TESTBED.md.

set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"
# shellcheck source=tools/showcase-output-lib.sh
source "$ROOT/tools/showcase-output-lib.sh"

SESSION_FILE="${SHOWCASE_OUTPUT_ROOT:-$ROOT/showcase-output}/play-session.env"
PLAY_NAME="${BC_PLAY_NAME:-BC_Player}"
READY_TIMEOUT=480
VERIFY_RAIL=0
RAIL_PLAN=""

usage() {
    sed -n '2,32p' "$0" | sed 's/^# \{0,1\}//' >&2
    exit 2
}

# ---- process helpers ------------------------------------------------------------------------

# Field 22 of /proc/<pid>/stat: the process start time. A pid whose start time differs from the
# recorded one was reused by something else, and is never signalled.
pid_start() {
    local pid="$1" stat
    [[ -n "$pid" && -r "/proc/$pid/stat" ]] || return 1
    stat="$(cat "/proc/$pid/stat")"
    stat="${stat##*) }"
    set -- $stat
    echo "${20}"
}

# pid_alive <pid> <recorded-start-time>
pid_alive() {
    local pid="$1" want="$2" have
    [[ -n "$pid" && -n "$want" ]] || return 1
    kill -0 "$pid" 2>/dev/null || return 1
    have="$(pid_start "$pid" 2>/dev/null)" || return 1
    [[ "$have" == "$want" ]]
}

stop_pid() {
    local pid="$1" want="$2" i
    pid_alive "$pid" "$want" || return 0
    kill_tree "$pid" TERM
    for i in 1 2 3 4 5 6 7 8 9 10 11 12 13 14 15; do
        pid_alive "$pid" "$want" || return 0
        sleep 1
    done
    kill_tree "$pid" KILL
}

# ---- session file ---------------------------------------------------------------------------

save_session() {
    mkdir -p "$(dirname "$SESSION_FILE")"
    {
        for key in LOADER PORT RUN_DIR SERVER_DIR CLIENT_DIR SERVER_PID SERVER_START CLIENT_PID CLIENT_START \
                STARTED_AT READY_SECONDS DETAIL PLAYER SCENARIO PRODUCTION LOG_DIR; do
            printf '%s=%q\n' "$key" "${!key:-}"
        done
    } >"$SESSION_FILE.tmp"
    mv -f "$SESSION_FILE.tmp" "$SESSION_FILE"
}

load_session() {
    LOADER="" PORT="" RUN_DIR="" SERVER_DIR="" CLIENT_DIR="" SERVER_PID="" SERVER_START=""
    CLIENT_PID="" CLIENT_START="" STARTED_AT="" READY_SECONDS="" DETAIL="" PLAYER="" SCENARIO="" PRODUCTION="" LOG_DIR=""
    [[ -f "$SESSION_FILE" ]] || return 1
    # shellcheck disable=SC1090
    source "$SESSION_FILE"
}

server_running() { pid_alive "${SERVER_PID:-}" "${SERVER_START:-}"; }
client_running() { pid_alive "${CLIENT_PID:-}" "${CLIENT_START:-}"; }

# ---- join information -----------------------------------------------------------------------

lan_addresses() {
    local out="" ip
    if command -v powershell.exe >/dev/null 2>&1; then
        out="$(timeout 8 powershell.exe -NoProfile -Command \
            "(Get-NetIPConfiguration | Where-Object { \$_.IPv4DefaultGateway -ne \$null } | ForEach-Object { \$_.IPv4Address.IPAddress }) -join ' '" \
            2>/dev/null | tr -d '\r' || true)"
        if [[ -n "${out// /}" ]]; then
            printf 'windows:%s\n' "$out"
        fi
    fi
    ip="$(hostname -I 2>/dev/null | awk '{print $1}' || true)"
    if [[ -n "$ip" ]]; then
        printf 'wsl:%s\n' "$ip"
    fi
}

print_join() {
    local host_ips
    echo "  Join:     localhost:${PORT}   (Minecraft 1.20.1, ${LOADER}, offline mode, any username)"
    host_ips="$(lan_addresses)"
    if [[ -n "$host_ips" ]]; then
        local line
        while IFS= read -r line; do
            case "$line" in
                windows:*)
                    local ip
                    for ip in ${line#windows:}; do
                        [[ "$ip" == 169.254.* ]] && continue
                        echo "  LAN:      ${ip}:${PORT}   (this PC's address for another machine; the Windows firewall must allow it)"
                    done
                    ;;
                wsl:*) echo "  WSL addr: ${line#wsl:}:${PORT}   (only reachable from this PC unless WSL uses mirrored networking)" ;;
            esac
        done <<<"$host_ips"
    else
        echo "  LAN:      address not found; use this machine's IP with port ${PORT}"
    fi
    echo "  Mods:     a client you join with must have BusinessCraft for ${LOADER} (1.20.1) installed"
    echo "  Stop:     bash tools/showcase-play.sh stop   (ends the server and a dev client this script opened,"
    echo "            not a client you started yourself)"
}

# ---- start ----------------------------------------------------------------------------------

dump_command() {
    local loader="$1" task="$2" dest="$3"
    shift 3
    local log="$RUN_DIR/logs/gradle-${task}.log" code
    echo "Resolving :${loader}:${task} launch command (Gradle)"
    set +e
    bc_gradle ":${loader}:${task}" "$@" -PmpSmokeDumpCommand="$dest" --console=plain >"$log" 2>&1
    code=$?
    set -e
    if [[ ! -s "$dest" ]]; then
        echo "Gradle did not write ${dest} (exit ${code})" >&2
        tail -n 40 "$log" >&2 || true
        return 1
    fi
}

write_server_properties() {
    local file="$1" port="$2"
    bc_write_server_properties "$file" "$port"
    # Walkable world: towns are 120+ blocks apart and the cart line must stay loaded.
    sed -i -e 's/^view-distance=.*/view-distance=10/' \
        -e 's/^simulation-distance=.*/simulation-distance=10/' \
        -e 's/^motd=.*/motd=BusinessCraft showcase tour/' "$file"
}

# Config of the production world. The server's own config dir is the only place it is written;
# it is the bundled businesscraft.toml with [production], [research] and [contracts] switched on and
# general.defaultBorderRadius pinned to ShowcaseProductionLayout.BORDER_RADIUS. The time scale
# (ShowcaseProductionLayout.TIME_SCALE: pace dials up, contract timers and the research AI's daily
# window down by the same factor) is applied in memory when the world is built, so this file keeps
# the bundled timings. A marker lets a later plain start remove that file. The four CSVs are copied over whatever is
# already there: CsvConfig.ensureInstalled leaves an existing file alone, so a pre-bundled run dir
# would otherwise keep feeding the seeder the old ids. Bundled defaults and CSVs are not edited.
PRODUCTION_CONFIG_MARKER="# showcase-play: production scenario"
BUNDLED_CONFIG_DIR="$ROOT/common/src/main/resources/assets/businesscraft/config"
BUNDLED_TOML="$BUNDLED_CONFIG_DIR/businesscraft.toml"
BUNDLED_CSVS=(items.csv productions.csv needs.csv upgrades.csv biomes.csv kits.csv tourist_trades.csv)

install_bundled_csvs() {
    local dest="$1/config/businesscraft" name
    mkdir -p "$dest"
    for name in "${BUNDLED_CSVS[@]}"; do
        if [[ ! -f "$BUNDLED_CONFIG_DIR/$name" ]]; then
            echo "Bundled config file is missing: $BUNDLED_CONFIG_DIR/$name" >&2
            return 1
        fi
        cp -f "$BUNDLED_CONFIG_DIR/$name" "$dest/$name"
    done
    echo "Installed bundled CSVs into $dest"
}

write_server_config() {
    local scenario="$1" file="$2/config/businesscraft.toml"
    if [[ "$scenario" == "production" ]]; then
        mkdir -p "$2/config"
        {
            echo "$PRODUCTION_CONFIG_MARKER"
            awk '/^\[/ { section = $0 }
                (section == "[production]" || section == "[research]" || section == "[contracts]") \
                    && /^[ \t]*enabled[ \t]*=/ {
                    sub(/=.*/, "= true")
                }
                section == "[general]" && /^[ \t]*defaultBorderRadius[ \t]*=/ {
                    sub(/=.*/, "= 10")
                }
                { print }' "$BUNDLED_TOML"
        } >"$file"
        install_bundled_csvs "$2"
    elif [[ -f "$file" ]] && head -n 1 "$file" | grep -qxF "$PRODUCTION_CONFIG_MARKER"; then
        rm -f "$file"
    fi
}

prepare_client_dir() {
    local dir="$1"
    mkdir -p "$dir"
    if [[ ! -f "$dir/options.txt" ]]; then
        cp "$ROOT/tools/showcase-options.txt" "$dir/options.txt"
        sed -i \
            -e 's/^renderDistance:.*/renderDistance:12/' \
            -e 's/^simulationDistance:.*/simulationDistance:10/' \
            -e 's/^maxFps:.*/maxFps:144/' \
            -e 's/^enableVsync:.*/enableVsync:false/' \
            -e 's/^guiScale:.*/guiScale:0/' \
            "$dir/options.txt"
    fi
    sed -i -e 's/^pauseOnLostFocus:.*/pauseOnLostFocus:false/' "$dir/options.txt"
    grep -q '^pauseOnLostFocus:' "$dir/options.txt" || echo 'pauseOnLostFocus:false' >>"$dir/options.txt"
    grep -q '^onboardAccessibility:' "$dir/options.txt" || echo 'onboardAccessibility:false' >>"$dir/options.txt"
    grep -q '^skipMultiplayerWarning:' "$dir/options.txt" || echo 'skipMultiplayerWarning:true' >>"$dir/options.txt"
    sed -i -e 's/^skipMultiplayerWarning:.*/skipMultiplayerWarning:true/' "$dir/options.txt"
}

offline_uuid() {
    python3 - "$1" <<'PY'
import hashlib, sys, uuid
digest = bytearray(hashlib.md5(("OfflinePlayer:" + sys.argv[1]).encode("utf-8")).digest())
digest[6] = (digest[6] & 0x0F) | 0x30
digest[8] = (digest[8] & 0x3F) | 0x80
print(uuid.UUID(bytes=bytes(digest)))
PY
}

have_real_display() {
    [[ -n "${DISPLAY:-}" || -e /tmp/.X11-unix/X1 || -e /tmp/.X11-unix/X0 || -n "${WAYLAND_DISPLAY:-}" ]]
}

wait_server_ready() {
    local pid="$1" start="$2" server_log="$3" console="$4" ready="$5"
    local deadline=$((SECONDS + READY_TIMEOUT))
    local done_seen=0
    while (( SECONDS < deadline )); do
        if [[ -f "$server_log" ]] && grep -q 'Done (' "$server_log" 2>/dev/null; then
            done_seen=1
        fi
        if [[ -f "$ready" ]]; then
            if python3 -c 'import json,sys; sys.exit(0 if json.load(open(sys.argv[1])).get("ok") is True else 1)' "$ready"; then
                if [[ "$done_seen" -eq 1 ]]; then
                    return 0
                fi
            else
                echo "The world build reported a failure:" >&2
                cat "$ready" >&2 || true
                return 1
            fi
        fi
        if grep -q "PLAY_FAILED" "$server_log" "$console" 2>/dev/null; then
            echo "Server reported PLAY_FAILED" >&2
            return 1
        fi
        if grep -qE "Failed to start the minecraft server|Mod Loading has failed|Could not execute entrypoint" "$server_log" "$console" 2>/dev/null; then
            echo "Dedicated server failed during startup" >&2
            return 1
        fi
        if ! pid_alive "$pid" "$start"; then
            echo "Server process exited before it was ready" >&2
            return 1
        fi
        sleep 2
    done
    echo "Timed out after ${READY_TIMEOUT}s waiting for the server" >&2
    return 1
}

START_BEGUN=0
start_abort() {
    if [[ "$START_BEGUN" -eq 1 ]]; then
        echo "Start did not finish; shutting down what was launched" >&2
        do_stop || true
    fi
}

do_start() {
    local loader="forge" want_client=0 scenario="tour" arg
    for arg in "$@"; do
        case "$arg" in
            --client) want_client=1 ;;
            --production) scenario="production" ;;
            forge | fabric) loader="$arg" ;;
            *)
                echo "Unknown argument: $arg (use forge or fabric, and optionally --client or --production)" >&2
                exit 2
                ;;
        esac
    done
    case "$loader" in
        forge | fabric) ;;
        *)
            echo "Unknown loader: $loader (use forge or fabric)" >&2
            exit 2
            ;;
    esac

    if load_session && { server_running || client_running; }; then
        echo "A showcase session is already running (loader ${LOADER}, port ${PORT})."
        echo "Run 'bash tools/showcase-play.sh stop' first, or 'status' for the join details."
        return 0
    fi
    rm -f "$SESSION_FILE"

    local began=$SECONDS
    showcase_output_init "play" "$loader" "$ROOT"
    RUN_DIR="$SHOWCASE_RUN_DIR"
    LOADER="$loader"
    PLAYER="$PLAY_NAME"
    SCENARIO="$scenario"
    echo "Output: $RUN_DIR"

    local template wanted
    if ! template="$(bc_ensure_template)"; then
        echo "Showcase template could not be built" >&2
        return 1
    fi
    wanted="${BC_PLAY_PORT:-25565}"
    [[ -z "${BC_PLAY_PORT:-}" && "$loader" == "fabric" ]] && wanted=25566
    if ! PORT="$(bc_free_port "$wanted")"; then
        echo "No free port from ${wanted}" >&2
        return 1
    fi
    [[ "$PORT" != "$wanted" ]] && echo "Port ${wanted} is busy; using ${PORT}"

    if [[ "$want_client" -eq 1 ]]; then
        if have_real_display; then
            export BC_IN_XVFB=1 # a window for a person: never re-run under xvfb, which would end with this script
            bc_ensure_display "$0" "$@"
        else
            want_client=0
            echo "No display found (DISPLAY, WSLg and X sockets are all absent): starting the server only." >&2
        fi
    fi

    START_BEGUN=1
    trap start_abort EXIT
    trap 'exit 130' INT TERM

    SERVER_DIR="$ROOT/$loader/run-play-server"
    if [[ "$VERIFY_RAIL" == 1 ]]; then
        SERVER_DIR="$RUN_DIR/server"
    fi
    CLIENT_DIR="$ROOT/$loader/run-play-client"
    local server_spec="$RUN_DIR/server-command.json"
    local smoke_mode="play"
    [[ "$scenario" == "production" ]] && smoke_mode="play-production"
    dump_command "$loader" runServer "$server_spec" -PmpSmoke="$smoke_mode"

    mkdir -p "$SERVER_DIR"
    printf 'eula=true\n' >"$SERVER_DIR/eula.txt"
    write_server_config "$scenario" "$SERVER_DIR"
    write_server_properties "$SERVER_DIR/server.properties" "$PORT"
    if [[ "$VERIFY_RAIL" == 1 ]]; then
        echo "server-ip=127.0.0.1" >>"$SERVER_DIR/server.properties"
    fi
    rm -rf "$SERVER_DIR/world"
    cp -a "$template" "$SERVER_DIR/world"
    rm -f "$SERVER_DIR/world/session.lock" "$SERVER_DIR/showcase-play-ready.json" "$SERVER_DIR/logs/latest.log"
    # collect_logs joins server logs rolled after this point (a midnight rollover) into server.log.
    mkdir -p "$RUN_DIR/logs"
    touch "$RUN_DIR/logs/.session-start"

    local fifo="$RUN_DIR/server-stdin"
    mkfifo "$fifo"
    local server_console="$RUN_DIR/logs/server-console.log"
    local -a prod_props=()
    PRODUCTION=0
    LOG_DIR=""
    if [[ "$scenario" == "production" ]]; then
        PRODUCTION=1
        LOG_DIR="$RUN_DIR/production"
        mkdir -p "$LOG_DIR"
        prod_props=(
            --sysprop businesscraft.debug.productionEventLog=true
            --sysprop "businesscraft.debug.productionEventLogDir=$LOG_DIR"
        )
    fi
    if [[ -n "$RAIL_PLAN" ]]; then
        prod_props+=(--sysprop "businesscraft.showcase.railPlan=$RAIL_PLAN")
    fi
    setsid python3 "$ROOT/tools/mp-smoke-launch.py" "$server_spec" --working-dir "$SERVER_DIR" \
        --xmx 2048m "${prod_props[@]}" --append-arg nogui <>"$fifo" >"$server_console" 2>&1 &
    SERVER_PID=$!
    sleep 1
    SERVER_START="$(pid_start "$SERVER_PID" || true)"
    STARTED_AT="$(date -u +%Y-%m-%dT%H:%M:%SZ)"
    save_session
    echo "Server pid ${SERVER_PID} on port ${PORT}; building the world as soon as it is up"

    if ! wait_server_ready "$SERVER_PID" "$SERVER_START" "$SERVER_DIR/logs/latest.log" "$server_console" \
            "$SERVER_DIR/showcase-play-ready.json"; then
        tail -n 60 "$server_console" >&2 || true
        tail -n 30 "$SERVER_DIR/logs/latest.log" >&2 || true
        return 1
    fi
    DETAIL="$(python3 -c 'import json,sys; print(json.load(open(sys.argv[1])).get("detail",""))' \
        "$SERVER_DIR/showcase-play-ready.json" 2>/dev/null || true)"
    READY_SECONDS=$((SECONDS - began))
    echo "Server is ready (${READY_SECONDS}s): ${DETAIL%% layout=*}"
    print_production_log

    save_session
    if [[ "$want_client" -eq 1 ]]; then
        launch_client || echo "The client did not start; the server keeps running" >&2
    fi

    if [[ "$VERIFY_RAIL" == 1 ]]; then
        local deadline=$((SECONDS + 180)) result=1
        if [[ -n "$RAIL_PLAN" ]]; then
            deadline=$((SECONDS + 240))
        fi
        trap 'do_stop || true' EXIT
        while server_running && (( SECONDS < deadline )); do
            if grep -q 'PLAY_RAIL_PASS segments=' "$SERVER_DIR/logs/latest.log"; then
                if [[ -n "$RAIL_PLAN" ]] && ! grep 'PLAY_EXPIRY_PASS ' "$SERVER_DIR/logs/latest.log"; then
                    echo "NETWORK FAIL - missing tourist lifetime check" >&2
                    return 1
                fi
                grep -E 'PLAY_RAIL_(VISIT|PASS)' "$SERVER_DIR/logs/latest.log"
                result=0
                break
            fi
            sleep 1
        done
        if (( result != 0 )); then
            echo "RAIL FAIL - incomplete scenario. See $RUN_DIR/logs/server.log" >&2
            return 1
        fi
        do_stop
        trap - EXIT
        if [[ -n "$RAIL_PLAN" ]]; then
            verify_network_report "$LOG_DIR"
        fi
        return 0
    fi
    START_BEGUN=0
    trap - EXIT
    echo
    echo "Showcase is running ($(( SECONDS - began ))s since start)."
    print_status_body
}

# Require a clean final ledger in addition to the server's live passenger and completion checks.
verify_network_report() {
    local dir="$1"
    local -a files=("$dir"/production-metrics-*.csv)
    if [[ ${#files[@]} -ne 1 || ! -s "${files[0]}" ]]; then
        echo "NETWORK FAIL - missing or ambiguous metrics in $dir" >&2
        return 1
    fi
    awk -F, '
        { m[$1]=$2 }
        END {
            if (m["checks.failed"] != "0" || m["visits.arrivals"]+0 < 1 || m["visits.distance"]+0 <= 0 ||
                    m["contracts.delivered"]+0 < 1 || m["research.bought"]+0 < 1 || m["completions.tourism"]+0 < 1) {
                print "NETWORK FAIL - inspect " FILENAME
                exit 1
            }
            printf "NETWORK PASS  towns=%d  arrivals=%d  fares=%d  deliveries=%d  research_started=%d\n",
                m["run.towns"], m["visits.arrivals"], m["visits.fares"], m["contracts.delivered"], m["research.bought"]
        }
    ' "${files[0]}"
}

# Opens one dev client against the recorded server. Needs a loaded session with a running server.
launch_client() {
    local client_spec="$RUN_DIR/client-command.json"
    dump_command "$LOADER" runClient "$client_spec" || return 1
    prepare_client_dir "$CLIENT_DIR"
    local uuid client_console="$RUN_DIR/logs/client-console.log"
    uuid="$(offline_uuid "$PLAYER")"
    # The client run has no smoke property: nothing is scripted.
    setsid python3 "$ROOT/tools/mp-smoke-launch.py" "$client_spec" --working-dir "$CLIENT_DIR" \
        --xmx 3072m --username "$PLAYER" --uuid "$uuid" --game-dir "$CLIENT_DIR" \
        --append-arg=--quickPlayMultiplayer --append-arg="localhost:${PORT}" \
        --append-arg=--width --append-arg=1280 --append-arg=--height --append-arg=720 \
        </dev/null >"$client_console" 2>&1 &
    CLIENT_PID=$!
    sleep 1
    CLIENT_START="$(pid_start "$CLIENT_PID" || true)"
    save_session
    echo "Client pid ${CLIENT_PID} (player ${PLAYER}) is opening and will connect to localhost:${PORT}"
    wait_client_joined "$CLIENT_PID" "$CLIENT_START" "$SERVER_DIR/logs/latest.log" || true
}

do_client() {
    if ! load_session || ! server_running; then
        echo "No running showcase server. Run 'bash tools/showcase-play.sh start' first." >&2
        return 1
    fi
    if client_running; then
        echo "A dev client is already running (pid ${CLIENT_PID})."
        return 0
    fi
    if ! have_real_display; then
        echo "No display found (DISPLAY, WSLg and X sockets are all absent): cannot open a client." >&2
        return 1
    fi
    export BC_IN_XVFB=1
    bc_ensure_display "$0" "$@"
    launch_client
}

wait_client_joined() {
    local pid="$1" start="$2" server_log="$3"
    local deadline=$((SECONDS + 240))
    while (( SECONDS < deadline )); do
        if grep -q "PLAY_WELCOME ${PLAYER}" "$server_log" 2>/dev/null; then
            echo "${PLAYER} joined the server"
            return 0
        fi
        pid_alive "$pid" "$start" || {
            echo "The client exited before joining; see ${RUN_DIR}/logs/client-console.log" >&2
            return 1
        }
        sleep 2
    done
    echo "The client has not joined after 240s; it may still be loading" >&2
    return 1
}

# ---- status ---------------------------------------------------------------------------------

print_production_log() {
    [[ "${PRODUCTION:-0}" == "1" && -n "${LOG_DIR:-}" ]] || return 0
    echo "  Production log: ${LOG_DIR}"
    local file
    shopt -s nullglob
    for file in "$LOG_DIR"/production-events-*.csv "$LOG_DIR"/production-summary-*.csv "$LOG_DIR"/production-summary-*.md; do
        echo "    $file"
    done
    shopt -u nullglob
}

print_status_body() {
    local client_note="none (join from your own launcher, or run 'client')"
    if [[ -n "${CLIENT_PID:-}" ]]; then
        if client_running; then client_note="running (pid ${CLIENT_PID}, player ${PLAYER})"; else client_note="not running"; fi
    fi
    echo "  Loader:   ${LOADER}   Port: ${PORT}   Scenario: ${SCENARIO:-tour}"
    echo "  Server:   running (pid ${SERVER_PID})   Client: ${client_note}"
    [[ -n "${STARTED_AT:-}" ]] && echo "  Started:  ${STARTED_AT}   ready after ${READY_SECONDS:-?}s"
    print_join
    echo "  World:    ${DETAIL%% layout=*}"
    echo "  Layout:   ${DETAIL#*layout=}"
    echo "  Logs:     ${RUN_DIR}/logs  (server: ${SERVER_DIR}/logs/latest.log)"
    print_production_log
    local problems
    problems="$(showcase_log_problems "$SERVER_DIR/logs/latest.log" || true)"
    if [[ -n "$problems" ]]; then
        echo "  Server log problems (known noise hidden):"
        echo "$problems" | sed 's/^/    /'
    fi
}

do_status() {
    if ! load_session; then
        echo "Showcase play session: not running (no session file)."
        return 1
    fi
    if ! server_running; then
        echo "Showcase play session: not running (server pid ${SERVER_PID:-?} is gone)."
        echo "  Logs of the last session: ${RUN_DIR}/logs"
        echo "  Run 'bash tools/showcase-play.sh stop' to clear the record, or 'start' to begin again."
        return 1
    fi
    echo "Showcase play session: RUNNING"
    print_status_body
}

# ---- stop -----------------------------------------------------------------------------------

# The server's whole run: latest.log only holds what came after the last midnight rollover, so the
# rolled logs written since this session started are joined in front of it, oldest first. The
# console capture (logs/server-console.log) has everything as well. The client log is copied only
# when this session started a client; otherwise it would be an old file from another session.
collect_logs() {
    [[ -n "${RUN_DIR:-}" && -d "$RUN_DIR/logs" ]] || return 0
    local out="$RUN_DIR/logs/server.log" since="$RUN_DIR/logs/.session-start" rolled
    : >"$out"
    if [[ -f "$since" ]]; then
        while IFS= read -r rolled; do
            gzip -dc "$rolled" >>"$out" 2>/dev/null || true
        done < <(find "$SERVER_DIR/logs" -maxdepth 1 -name '*.log.gz' -newer "$since" -print 2>/dev/null | sort)
    fi
    cat "$SERVER_DIR/logs/latest.log" >>"$out" 2>/dev/null || true
    if [[ -n "${CLIENT_PID:-}" ]]; then
        cp -f "$CLIENT_DIR/logs/latest.log" "$RUN_DIR/logs/client.log" 2>/dev/null || true
    fi
}

do_stop() {
    if ! load_session; then
        echo "Nothing to stop: no showcase play session is recorded."
        return 0
    fi
    local was_running=0
    if client_running; then
        was_running=1
        echo "Stopping the client (pid ${CLIENT_PID})"
        stop_pid "$CLIENT_PID" "$CLIENT_START"
    fi
    if server_running; then
        was_running=1
        echo "Saving the world and stopping the server (pid ${SERVER_PID})"
        # The stdin pipe is held open by the server; RDWR never blocks even if it is gone.
        if [[ -p "$RUN_DIR/server-stdin" ]]; then
            { printf 'save-all flush\nstop\n' >&3; } 3<>"$RUN_DIR/server-stdin" 2>/dev/null || true
        fi
        local i
        for i in $(seq 1 60); do
            server_running || break
            sleep 1
        done
        if server_running; then
            echo "The server did not stop on its own; sending SIGTERM"
            stop_pid "$SERVER_PID" "$SERVER_START"
        fi
    fi
    collect_logs
    print_production_log
    rm -f "$SESSION_FILE" "$RUN_DIR/server-stdin" 2>/dev/null || true
    if [[ "$was_running" -eq 1 ]]; then
        echo "Stopped."
    else
        echo "Nothing was running (cleared a stale session record)."
    fi
    echo "Logs: ${RUN_DIR}/logs"
}

# ---- main -----------------------------------------------------------------------------------

# Sourced by tools/showcase-play-config-selftest.sh so it can call write_server_config. A normal run falls through.
if [[ "${BASH_SOURCE[0]}" != "$0" ]]; then
    return 0
fi

case "${1:-}" in
    verify-rail|verify-network)
        [[ "${2:-forge}" =~ ^(forge|fabric)$ ]] || usage
        if [[ "$1" == verify-network ]]; then
            RAIL_PLAN="${3:-120-chain}"
            [[ $# -le 3 && "$RAIL_PLAN" =~ ^[0-9]{2,3}c?-(chain|columns|bypass|islands)$ ]] || usage
        else
            [[ $# -le 2 ]] || usage
        fi
        VERIFY_RAIL=1
        mkdir -p "$ROOT/common/build"
        SHOWCASE_OUTPUT_ROOT="$(mktemp -d "$ROOT/common/build/rail-check.XXXXXXXX")"
        SESSION_FILE="$SHOWCASE_OUTPUT_ROOT/play-session.env"
        if [[ -n "$RAIL_PLAN" ]]; then
            do_start "${2:-forge}" --production
        else
            do_start "${2:-forge}"
        fi
        ;;
    start) shift; do_start "$@" ;;
    client) do_client ;;
    status) do_status ;;
    stop) do_stop ;;
    *) usage ;;
esac
