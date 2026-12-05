#!/usr/bin/env bash
# Checks the server config that 'showcase-play.sh start --production' writes. No Gradle, no game.
#
#   bash tools/showcase-play-config-selftest.sh
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
if [[ "${1:-}" == "-h" || "${1:-}" == "--help" ]]; then
    sed -n '2,4p' "$0"
    exit 0
fi

WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT
(
    # shellcheck source=tools/showcase-play.sh
    source "$ROOT/tools/showcase-play.sh"
    write_server_config production "$WORK"
)

# value <section> <key> <file>
value() {
    awk -v section="[$1]" -v key="$2" '
        /^\[/ { current = $0; sub(/[ \t\r]+$/, "", current) }
        current == section && $0 ~ "^[ \t]*" key "[ \t]*=" {
            sub(/^[^=]*=[ \t]*/, ""); sub(/[ \t\r]+$/, ""); print; exit
        }' "$3"
}

FAILED=0
expect() {
    local got
    got="$(value "$1" "$2" "$WORK/config/businesscraft.toml")"
    if [[ "$got" != "$3" ]]; then
        echo "[$1] $2: expected $3, got '${got}'" >&2
        FAILED=1
    fi
}
expect contracts enabled true
expect production enabled true
expect research enabled true
expect trading enabled true
expect general defaultBorderRadius 10
# The time scale is applied in Java when the world is built; the file keeps the bundled timings.
expect production speedMultiplier 1.0
expect research speedMultiplier 1.0
expect production dailyTickInterval 24000
expect contracts auctionDurationMinutes 1.0

[[ "$FAILED" -eq 0 ]] || exit 1
echo "showcase-play production config self-test passed"
