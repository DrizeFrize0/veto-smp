#!/usr/bin/env bash
# From "install.sh finished" to "configured server", without typing in the console. Run it once, as your normal user:
#
#   bash ~/vetosmp-repo/infra/setup/first-start.sh                # the launch server: Frost Vault hub
#   bash ~/vetosmp-repo/infra/setup/first-start.sh --hub square
#
# 1. First start: the plugins write their default settings. Then it stops.
# 2. configure.py puts our settings in.
# 3. Second start: ranks (luckperms-setup.txt), scoreboard placeholders, world border + Chunky area.
# 4. Checks that every rank and permission really arrived.
#
# It does NOT: start the pregen, place the hub, turn the whitelist off, or make anyone owner. Owner comes after
# you have joined and registered, or someone else could claim your name first.
# Safe to run again: the same settings and ranks are just set again. It restarts the server, so not with players on.
set -euo pipefail

REPO_DIR="$(cd "$(dirname "$0")/../.." && pwd)"
export SERVER_DIR="${SERVER_DIR:-$HOME/vetosmp}"
HUB=vault
while (( $# )); do
  case "$1" in
    --hub) shift; HUB="${1:-}" ;;
    *) echo "Unknown option: $1"; exit 2 ;;
  esac
  shift
done
LOG="$SERVER_DIR/logs/latest.log"
RANKS="$REPO_DIR/infra/server/luckperms-setup.txt"
BOOT_TIMEOUT="${BOOT_TIMEOUT:-900}"

say()     { printf '\n\033[1;36m==>\033[0m \033[1m%s\033[0m\n' "$*"; }
info()    { printf '    %s\n' "$*"; }
console() { bash "$REPO_DIR/infra/server/console.sh" "$@"; }

[[ -f "$SERVER_DIR/purpur.jar" ]] || { echo "No server in $SERVER_DIR. Run install.sh first."; exit 1; }
[[ -f /etc/systemd/system/vetosmp.socket ]] || { echo "No console pipe (vetosmp.socket). This server was installed by an older install.sh."; exit 1; }
ls "$SERVER_DIR"/plugins/Vulcan*.jar >/dev/null 2>&1 || info "!! No Vulcan jar yet. Fine for now: add it later, start once, then run configure.py again."

boot() {
  local started; started=$(date +%s)
  sudo systemctl restart vetosmp
  while :; do
    if [[ -f "$LOG" ]] && (( $(stat -c %Y "$LOG") >= started )) && grep -q 'Done (' "$LOG"; then break; fi
    if (( $(date +%s) - started > BOOT_TIMEOUT )); then
      echo "The server didn't finish starting in $BOOT_TIMEOUT seconds. Last lines:"
      sudo journalctl -u vetosmp -n 40 --no-pager
      exit 1
    fi
    sleep 3
  done
  info "Started in $(( $(date +%s) - started )) s"
  sleep 5  # plugins that finish loading a moment after "Done"
}

say "1/4  First start (writes the default settings, makes the world)"
boot
sudo systemctl stop vetosmp

say "2/4  Our settings"
python3 "$REPO_DIR/infra/setup/configure.py" "$SERVER_DIR" "--hub=$HUB"

say "3/4  Second start: ranks, placeholders, border"
boot
WAIT=5 console --file "$RANKS" > "$SERVER_DIR/logs/ranks-setup.log"
info "Ranks sent (answers in logs/ranks-setup.log)"
for expansion in Vault Player Server GriefPrevention; do WAIT=4 console "papi ecloud download $expansion" | tail -1; done
WAIT=3 console "papi reload" | tail -1
WAIT=4 console "vetosetup world" | tail -3

say "4/4  Check the ranks"
rm -f "$SERVER_DIR/plugins/LuckPerms/first-start.json.gz"
WAIT=6 console "lp export first-start --without-users" >/dev/null
python3 "$REPO_DIR/infra/setup/check_ranks.py" "$RANKS" "$SERVER_DIR/plugins/LuckPerms/first-start.json.gz"
rm -f "$SERVER_DIR/plugins/LuckPerms/first-start.json.gz"

say "Done. Next"
info "1. jado joins as the first player and registers, then: console.sh 'lp user <name> parent add owner'"
info "2. Overnight: console.sh 'chunky start'"
info "3. Hub, after the pregen: docs/hub-move.md, from step 2. Then harden.sh, infra/backup/setup-vps.sh, preflight.py"
