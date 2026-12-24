#!/usr/bin/env bash
# First 10 minutes on a fresh OVH VPS (Ubuntu 24.04), before install.sh. Run it as the "ubuntu" user:
#
#   curl -fsSL https://raw.githubusercontent.com/DrizeFrize0/veto-smp/main/infra/setup/vps-bootstrap.sh -o bootstrap.sh
#   less bootstrap.sh          # read it first, it uses sudo
#   bash bootstrap.sh          # or: bash bootstrap.sh --dry-run
#
# What it does (each step skips itself if already done):
#   1. Updates the system and turns on automatic security updates
#   2. Adds a 4 GB swap file (so a memory spike slows the server instead of killing it)
#   3. fail2ban: blocks IPs that keep guessing SSH passwords
#   4. Tailscale: the private network the nightly backups use to reach the Pi
#   5. Clones the repo to ~/vetosmp-repo
#   6. Installs Claude Code, so Claude can run the rest through Remote Control
#   7. Logs in to Tailscale (prints a link to open)
# It does NOT change SSH settings or the provider's firewall, and it never touches a Minecraft world.
# Then: the last commands in "Part 1" of docs/vps-install.md.
set -euo pipefail

DRY=0
[[ "${1:-}" == "--dry-run" ]] && DRY=1
REPO_URL="https://github.com/DrizeFrize0/veto-smp.git"
REPO_DIR="$HOME/vetosmp-repo"

say()  { printf '\n\033[1;36m==>\033[0m \033[1m%s\033[0m\n' "$*"; }
info() { printf '    %s\n' "$*"; }
run()  { if (( DRY )); then info "[dry-run] $*"; else "$@"; fi; }

[[ "$(id -u)" -ne 0 ]] || { echo "Run this as your normal user (ubuntu), not root. It uses sudo where it needs to."; exit 1; }
. /etc/os-release
[[ "${ID:-}" == "ubuntu" ]] || info "!! Made for Ubuntu 24.04, this is ${PRETTY_NAME:-unknown}. Carrying on."

say "1/6  System updates"
run sudo apt-get update -qq
run sudo DEBIAN_FRONTEND=noninteractive apt-get upgrade -y -qq
run sudo DEBIAN_FRONTEND=noninteractive apt-get install -y -qq unattended-upgrades git curl tmux
run sudo dpkg-reconfigure -f noninteractive unattended-upgrades
info "Security updates install by themselves. A kernel update needs a reboot: do it at a quiet hour."

say "2/6  Swap"
if swapon --show | grep -q .; then
  info "Swap already on: $(swapon --show --noheadings | awk '{print $1, $3}' | head -1)"
else
  run sudo fallocate -l 4G /swapfile
  run sudo chmod 600 /swapfile
  run sudo mkswap /swapfile
  run sudo swapon /swapfile
  if ! grep -q '^/swapfile' /etc/fstab; then run sh -c "echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab >/dev/null"; fi
  # Only use swap when RAM is really full: the Java heap must never be swapped out in normal play.
  run sh -c "echo 'vm.swappiness=10' | sudo tee /etc/sysctl.d/99-veto-swap.conf >/dev/null"
  run sudo sysctl -q -p /etc/sysctl.d/99-veto-swap.conf
  info "4 GB swap on, swappiness 10"
fi

say "3/6  fail2ban (SSH)"
if dpkg -s fail2ban >/dev/null 2>&1; then
  info "Already installed"
else
  run sudo DEBIAN_FRONTEND=noninteractive apt-get install -y -qq fail2ban
  run sudo systemctl enable --now fail2ban
  info "On. 5 wrong SSH logins = 10 minute ban for that IP."
fi

say "4/6  Tailscale (private link to the Pi for backups)"
if command -v tailscale >/dev/null 2>&1; then
  info "Already installed: $(tailscale ip -4 2>/dev/null | head -1 || echo 'not logged in yet')"
else
  run sh -c "curl -fsSL https://tailscale.com/install.sh | sh"
fi

say "5/6  The repo"
if [[ -d "$REPO_DIR/.git" ]]; then
  run git -C "$REPO_DIR" pull --ff-only
else
  run git clone "$REPO_URL" "$REPO_DIR"
fi

say "6/6  Claude Code (for Remote Control)"
if command -v claude >/dev/null 2>&1 || [[ -x "$HOME/.local/bin/claude" ]]; then
  info "Already installed"
else
  run sh -c "curl -fsSL https://claude.ai/install.sh | bash"
fi

# Last, because it waits for a person: everything above is already done if this one gets interrupted.
say "Tailscale login"
if tailscale ip -4 >/dev/null 2>&1; then
  info "Already logged in: $(tailscale ip -4 | sed -n 1p)"
else
  info "Open the link below on your laptop and approve this server. The script waits here until you do."
  run sudo tailscale up --ssh=false
fi

say "Done. Now type these, one at a time"
info "cd ~/vetosmp-repo && tmux new -s rc"
info "claude                  (log in, say yes to trusting the folder, then type /exit)"
info "claude remote-control   (leave it running: press Ctrl+B, then D)"
info "Then tell Claude it's on. Claude does the rest (docs/vps-install.md)."
(( DRY )) && info "(dry run: nothing was changed)"
exit 0
