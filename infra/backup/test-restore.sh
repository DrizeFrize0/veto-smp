#!/usr/bin/env bash
# Proves the newest backup opens: restores the settings, level.dat and the biggest region file to a temp folder,
# checks them, and deletes the copy again. Never touches the live server. Run it monthly:
#
#   bash ~/vetosmp-repo/infra/backup/test-restore.sh
set -euo pipefail
if [[ -f "$HOME/.veto-backup.env" ]]; then set -a; source "$HOME/.veto-backup.env"; set +a; fi
export RESTIC_REPOSITORY=${RESTIC_REPOSITORY:-sftp:pi@vetopi:/srv/backups/vetosmp}
export RESTIC_PASSWORD_FILE=${RESTIC_PASSWORD_FILE:-$HOME/.restic-pass}
SERVER_DIR=$(readlink -f "${SERVER_DIR:-$HOME/vetosmp}")

OUT=$(mktemp -d "${TMPDIR:-/tmp}/veto-restore-test.XXXXXX")
trap 'rm -rf "$OUT"' EXIT
fail() { echo "RESTORE TEST FAILED: $*"; exit 1; }

region=$(restic ls latest --json | jq -rs '[.[] | select(.type=="file" and (.path|endswith(".mca")))] | max_by(.size) | .path // empty')
[[ -n "$region" ]] || fail "no region files (*.mca) in the backup, so no world"
restic restore latest --target "$OUT" --include "$SERVER_DIR/world/level.dat" --include "$SERVER_DIR/server.properties" \
  --include "$SERVER_DIR/plugins/VetoCore/config.yml" --include "$region"

got="$OUT$SERVER_DIR"
[[ -s "$got/server.properties" ]] || fail "server.properties missing"
[[ -s "$got/plugins/VetoCore/config.yml" ]] || fail "VetoCore's config missing"
gzip -t "$got/world/level.dat" || fail "level.dat is damaged"
[[ -s "$OUT$region" ]] || fail "$(basename "$region") is empty"
echo "RESTORE TEST OK: settings, level.dat and $(basename "$region") ($(du -h "$OUT$region" | cut -f1)) from $(restic snapshots latest --json | jq -r '.[0].time[:16]')"
