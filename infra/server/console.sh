#!/usr/bin/env bash
# Types commands into the running server's console (no RCON, nothing listens on the network) and shows the answer.
#
#   bash ~/vetosmp-repo/infra/server/console.sh "chunky progress"
#   bash ~/vetosmp-repo/infra/server/console.sh --file commands.txt   # one command per line, # = comment
#
# WAIT=5 waits 5 seconds for the answer instead of 2.
set -euo pipefail
SERVER_DIR=${SERVER_DIR:-$HOME/vetosmp}
PIPE=${PIPE:-/run/vetosmp.stdin}
LOG="$SERVER_DIR/logs/latest.log"

[[ $# -ge 1 ]] || { sed -n '2,8p' "$0"; exit 2; }
# Without this check the write would hang (no reader) or systemd would start a stopped server.
[[ -p "$PIPE" ]] || { echo "No console at $PIPE. Is the server running? sudo systemctl status vetosmp"; exit 1; }

before=$(stat -c %s "$LOG" 2>/dev/null || echo 0)
if [[ "$1" == "--file" ]]; then
  [[ -f "${2:-}" ]] || { echo "No such file: ${2:-}"; exit 2; }
  # A short pause per line: the server reads its console once a tick.
  grep -vE '^[[:space:]]*(#|$)' "$2" | while IFS= read -r line; do printf '%s\n' "$line" > "$PIPE"; sleep 0.06; done
else
  printf '%s\n' "$*" > "$PIPE"
fi
sleep "${WAIT:-2}"
tail -c "+$((before + 1))" "$LOG"
