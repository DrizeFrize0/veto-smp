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
#   0 5 * * * $HOME/vetosmp-repo/infra/backup/backup.sh >> $HOME/backup.log 2>&1
#
# While it runs, VetoCore writes the worlds to disk and pauses autosave (through its local API),
# so the backup never catches a half-written chunk. Saving turns back on even if the backup fails.
# Optional: BACKUP_WEBHOOK=<Discord webhook URL> in ~/.veto-backup.env posts to Discord if it fails.
#
# Off-site copy (second repo in the cloud, so a dead disk or SD card loses nothing). In ~/.veto-backup.env:
#   OFFSITE_REPOSITORY=s3:https://<endpoint>/<bucket>/vetosmp     (Backblaze B2 or Cloudflare R2, S3 API)
#   AWS_ACCESS_KEY_ID=...  AWS_SECRET_ACCESS_KEY=...                (the bucket's application key)
# After the local backup, every new snapshot is copied there with "restic copy" (only new data is uploaded),
# then the same keep-policy prunes it. Same password file for both. One-time init (shares chunking, so the
# copy deduplicates): restic -r "$OFFSITE_REPOSITORY" init --from-repo "$RESTIC_REPOSITORY" --copy-chunker-params
set -euo pipefail

if [[ -f "$HOME/.veto-backup.env" ]]; then
  set -a  # export everything in it: restic reads the cloud keys from its environment
  source "$HOME/.veto-backup.env"
  set +a
fi
SERVER_DIR=${SERVER_DIR:-$HOME/vetosmp}
export RESTIC_REPOSITORY=${RESTIC_REPOSITORY:-sftp:pi@vetopi:/srv/backups/vetosmp}
export RESTIC_PASSWORD_FILE=${RESTIC_PASSWORD_FILE:-$HOME/.restic-pass}
VETOCORE_CONFIG="$SERVER_DIR/plugins/VetoCore/config.yml"
VETOCORE_URL=${VETOCORE_URL:-http://127.0.0.1:8765}

say() { echo "[$(date '+%F %T')] $*"; }

# Reads api.token from VetoCore's config (the line "  token: 'abc'" under api:).
vetocore_token() {
  [[ -f "$VETOCORE_CONFIG" ]] || return 0
  awk '/^api:/{a=1;next} /^[^ #]/{a=0} a && /^[ ]+token:/{gsub(/[^A-Za-z0-9_-]/,"",$2); print $2; exit}' "$VETOCORE_CONFIG"
}
saving() { # pause | resume
  [[ -n "$TOKEN" ]] || return 0
  curl -fsS -m 130 -X POST -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" \
    -d "{\"mode\":\"$1\"}" "$VETOCORE_URL/api/save" >/dev/null \
    && say "Saving: $1" || say "Couldn't $1 saving (server off?). Backing up anyway."
}
on_exit() {
  local code=$?
  saving resume
  if (( code != 0 )); then
    say "BACKUP FAILED (exit $code)"
    if [[ -n "${BACKUP_WEBHOOK:-}" ]]; then
      curl -fsS -m 15 -H "Content-Type: application/json" \
        -d "{\"username\":\"Veto Backups\",\"embeds\":[{\"title\":\"Backup failed\",\"description\":\"Nightly backup on $(hostname) failed with exit code $code. Check ~/backup.log.\",\"color\":16735354}]}" \
        "$BACKUP_WEBHOOK" >/dev/null || true
    fi
  fi
}

TOKEN="$(vetocore_token || true)"
trap on_exit EXIT
saving pause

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

if [[ -n "${OFFSITE_REPOSITORY:-}" ]]; then
  say "Copying new snapshots off-site"
  restic -r "$OFFSITE_REPOSITORY" copy --from-repo "$RESTIC_REPOSITORY" --from-password-file "$RESTIC_PASSWORD_FILE" --tag nightly
  restic -r "$OFFSITE_REPOSITORY" forget --tag nightly --keep-daily 7 --keep-weekly 4 --keep-monthly 6 --prune
  say "Checking 1% of the off-site data"   # small: every byte read from the cloud can cost money
  restic -r "$OFFSITE_REPOSITORY" check --read-data-subset=1%
fi

say "Done"
