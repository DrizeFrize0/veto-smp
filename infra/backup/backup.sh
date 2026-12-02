#!/usr/bin/env bash
# Nightly Veto SMP backup to the Raspberry Pi with restic (over SFTP).
#
# One-time setup on the Oracle VM:
#   sudo apt install restic
#   ssh-keygen -t ed25519 -f ~/.ssh/veto_backup -N ""      # then add the .pub key to the Pi's ~/.ssh/authorized_keys
#   echo 'a-long-random-password' > ~/.restic-pass && chmod 600 ~/.restic-pass   # also store it somewhere safe off the VM
#   RESTIC_PASSWORD_FILE=~/.restic-pass restic -r "$REPO" init
#
# The Pi must be reachable from the VM (Tailscale is the easiest way; see README).
#
# Cron (runs at 05:00 server time, the quietest hour):
#   0 5 * * * /home/ubuntu/vetosmp-infra/backup/backup.sh >> /home/ubuntu/backup.log 2>&1
set -euo pipefail

SERVER_DIR=/home/ubuntu/vetosmp
RCON_CMD=${RCON_CMD:-}            # optional: e.g. "mcrcon -p secret" to pause saving during the backup
export RESTIC_REPOSITORY=${RESTIC_REPOSITORY:-sftp:pi@vetopi:/srv/backups/vetosmp}
export RESTIC_PASSWORD_FILE=${RESTIC_PASSWORD_FILE:-$HOME/.restic-pass}

say() { echo "[$(date '+%F %T')] $*"; }

if [[ -n "$RCON_CMD" ]]; then
  $RCON_CMD "save-off" "save-all flush" >/dev/null
  trap '$RCON_CMD "save-on" >/dev/null' EXIT
fi

say "Backing up $SERVER_DIR"
restic backup "$SERVER_DIR" \
  --exclude "$SERVER_DIR/cache" \
  --exclude "$SERVER_DIR/logs" \
  --exclude "$SERVER_DIR/libraries" \
  --exclude "$SERVER_DIR/versions" \
  --tag nightly

say "Pruning old snapshots (keep 7 daily, 4 weekly, 6 monthly)"
restic forget --tag nightly --keep-daily 7 --keep-weekly 4 --keep-monthly 6 --prune

say "Checking 5% of the data"
restic check --read-data-subset=5%

say "Done"
