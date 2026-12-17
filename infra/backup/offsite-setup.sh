#!/usr/bin/env bash
# One-time: create the off-site restic repo and upload every snapshot that exists now.
# Needs OFFSITE_REPOSITORY + the bucket key in ~/.veto-backup.env (see the header of backup.sh).
# After this, backup.sh copies each new nightly snapshot by itself. Safe to run again.
set -euo pipefail
if [[ -f "$HOME/.veto-backup.env" ]]; then set -a; source "$HOME/.veto-backup.env"; set +a; fi
export RESTIC_REPOSITORY=${RESTIC_REPOSITORY:-sftp:pi@vetopi:/srv/backups/vetosmp}
export RESTIC_PASSWORD_FILE=${RESTIC_PASSWORD_FILE:-$HOME/.restic-pass}
[[ -n "${OFFSITE_REPOSITORY:-}" ]] || { echo "Set OFFSITE_REPOSITORY (and the bucket key) in ~/.veto-backup.env first."; exit 2; }

say() { echo "[$(date '+%F %T')] $*"; }
off() { restic -r "$OFFSITE_REPOSITORY" "$@"; }

if off cat config >/dev/null 2>&1; then
  say "Off-site repo already exists"
else
  say "Creating the off-site repo (same password and chunking as the local one, so copies deduplicate)"
  off init --from-repo "$RESTIC_REPOSITORY" --from-password-file "$RESTIC_PASSWORD_FILE" --copy-chunker-params
fi
say "Uploading all existing snapshots (first time can take a while)"
off copy --from-repo "$RESTIC_REPOSITORY" --from-password-file "$RESTIC_PASSWORD_FILE"
say "Checking it"
off check
off snapshots --compact
say "Done. Nightly backups now copy themselves off-site."
