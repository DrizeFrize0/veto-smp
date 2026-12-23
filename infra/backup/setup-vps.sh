#!/usr/bin/env bash
# One-time: nightly backups from the VPS to the Pi over Tailscale, plus a real test restore.
#
#   bash ~/vetosmp-repo/infra/backup/setup-vps.sh jado@<Pi's Tailscale name>
#
# The first run makes an SSH key and prints ONE line to add on the Pi. Add it, run the same command again, done:
# password file, restic repo, first backup, nightly job at 05:00 Amman, test restore. Safe to run again.
# Backblaze B2 on top: put the bucket lines in ~/.veto-backup.env, then offsite-setup.sh.
set -euo pipefail

HERE="$(cd "$(dirname "$0")" && pwd)"
SERVER_DIR=${SERVER_DIR:-$HOME/vetosmp}
KEY="$HOME/.ssh/veto_backup"
ENV_FILE="$HOME/.veto-backup.env"
PASS="$HOME/.restic-pass"
TARGET="${1:-}"
umask 077

say()  { printf '\n\033[1;36m==>\033[0m \033[1m%s\033[0m\n' "$*"; }
info() { printf '    %s\n' "$*"; }

[[ "$TARGET" =~ ^[A-Za-z0-9._-]+@[A-Za-z0-9._-]+$ ]] || { sed -n '2,8p' "$0"; exit 2; }
[[ -d "$SERVER_DIR" ]] || { echo "No server in $SERVER_DIR."; exit 1; }

say "1/5  The link to the Pi"
mkdir -p "$HOME/.ssh"
[[ -f "$KEY" ]] || ssh-keygen -q -t ed25519 -f "$KEY" -N "" -C "veto-vps-backup"
# restic calls plain "ssh veto-pi", so the key has to be in the SSH config.
if ! grep -qsx 'Host veto-pi' "$HOME/.ssh/config"; then
  printf '\nHost veto-pi\n  HostName %s\n  User %s\n  IdentityFile %s\n  IdentitiesOnly yes\n  StrictHostKeyChecking accept-new\n  ServerAliveInterval 60\n' \
    "${TARGET#*@}" "${TARGET%@*}" "$KEY" >> "$HOME/.ssh/config"
fi
if ! echo "pwd" | sftp -q -b - -o BatchMode=yes -o ConnectTimeout=15 veto-pi >/dev/null 2>&1; then
  info "The Pi doesn't know this key yet. On the Pi, add this line to ~/.ssh/authorized_keys, then run this again:"
  # File transfer only: this key can't open a shell on the Pi.
  printf '\nrestrict,command="internal-sftp" %s\n\n' "$(cat "$KEY.pub")"
  info "(Added it already? Then check that 'tailscale status' shows the Pi and SSH is on there.)"
  exit 1
fi
info "Connected"

say "2/5  Password and settings"
if [[ ! -s "$PASS" ]]; then
  openssl rand -base64 33 > "$PASS"
  info "New backup password in $PASS. jado: save it in your password manager, without it no backup opens."
fi
grep -qs '^RESTIC_REPOSITORY=' "$ENV_FILE" || echo 'RESTIC_REPOSITORY=sftp:veto-pi:veto-backups-vps' >> "$ENV_FILE"
set -a; source "$ENV_FILE"; set +a
export RESTIC_PASSWORD_FILE="$PASS"
info "Backups go to $RESTIC_REPOSITORY"

say "3/5  First backup"
restic cat config >/dev/null 2>&1 || restic init
bash "$HERE/backup.sh" 2>&1 | tee -a "$HOME/backup.log"

say "4/5  Every night at 05:00 Amman"
if crontab -l 2>/dev/null | grep -q 'backup\.sh'; then
  info "Already there"
else
  hour=$(date -d 'TZ="Asia/Amman" 05:00' +%-H)
  { crontab -l 2>/dev/null || true; echo "0 $hour * * * $HERE/backup.sh >> $HOME/backup.log 2>&1"; } | crontab -
  info "On (hour $hour in this machine's time)"
fi

say "5/5  Test restore"
bash "$HERE/test-restore.sh"
