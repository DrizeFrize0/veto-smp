#!/usr/bin/env bash
# Demo only (Pi): serves the resource pack from site/pack/ until vetosmp.net is live.
# Safe to run every minute from cron: does nothing if it's already running.
#   @reboot sleep 20 && ~/vetosmp-repo/infra/server/pack-server.sh
#   * * * * * ~/vetosmp-repo/infra/server/pack-server.sh >/dev/null 2>&1
PORT="${PACK_PORT:-8790}"
DIR="$(cd "$(dirname "$0")/../../site/pack" && pwd)"
ss -ltn 2>/dev/null | grep -q ":$PORT " && exit 0
cd "$DIR" && nohup python3 -m http.server "$PORT" --bind 0.0.0.0 >/dev/null 2>&1 &
