#!/usr/bin/env bash
# Locks down the VPS. Run it AFTER install.sh, as your normal user:
#
#   bash ~/vetosmp-repo/infra/setup/harden.sh --dry-run   # only print what it would do
#   bash ~/vetosmp-repo/infra/setup/harden.sh
#   bash ~/vetosmp-repo/infra/setup/harden.sh --votes     # also open 8192 for server-list votes (NuVotifier)
#
# 1. Firewall: everything from the internet is closed except SSH, Minecraft and voice chat (IPv4 and IPv6).
#    A plain OVH image starts with everything OPEN, so any plugin that opens a port would be public.
# 2. SSH: keys only, no passwords, no root login. Skipped if you have no key on the server yet.
#
# Safe to run again. KEEP your current SSH window open and test a second login before you close it.
# Locked out anyway? OVH control panel -> your VPS -> KVM console.
set -euo pipefail

DRY=0; VOTES=0
for arg in "$@"; do
  case "$arg" in
    --dry-run) DRY=1 ;;
    --votes) VOTES=1 ;;
    *) echo "Unknown option: $arg"; exit 2 ;;
  esac
done

say()  { printf '\n\033[1;36m==>\033[0m \033[1m%s\033[0m\n' "$*"; }
info() { printf '    %s\n' "$*"; }
run()  { if (( DRY )); then info "[dry-run] $*"; else "$@"; fi; }

grep -qi "raspberry pi" /proc/device-tree/model 2>/dev/null && { echo "This is for the VPS. The Pi sits behind your home router."; exit 1; }
[[ "$(id -u)" -ne 0 ]] || { echo "Run this as your normal user, not root."; exit 1; }

# Every port SSH uses: from its config, plus the one this session came in on.
ssh_ports() {
  { sudo sshd -T 2>/dev/null | awk '$1=="port"{print $2}'; awk '{print $4}' <<<"${SSH_CONNECTION:-}"; } | grep -E '^[0-9]+$' | sort -un
}
SSH_PORTS="$(ssh_ports || true)"
[[ -n "$SSH_PORTS" ]] || SSH_PORTS=22
TCP_PORTS="$SSH_PORTS 25565"
(( VOTES )) && TCP_PORTS="$TCP_PORTS 8192"
UDP_PORTS="24454 41641"  # Simple Voice Chat, Tailscale direct connections

say "1/2  Firewall"
if command -v ufw >/dev/null 2>&1 && sudo ufw status 2>/dev/null | grep -q "Status: active"; then
  for p in $TCP_PORTS; do run sudo ufw allow "$p/tcp"; done
  for p in $UDP_PORTS; do run sudo ufw allow "$p/udp"; done
  run sudo ufw allow in on tailscale0
  run sudo ufw default deny incoming
else
  for ipt in iptables ip6tables; do
    allow() { sudo "$ipt" -C INPUT "$@" -j ACCEPT 2>/dev/null || run sudo "$ipt" -A INPUT "$@" -j ACCEPT; }
    allow -i lo
    allow -m conntrack --ctstate ESTABLISHED,RELATED
    allow -i tailscale0
    if [[ "$ipt" == iptables ]]; then
      allow -p icmp
    else
      allow -p ipv6-icmp                       # IPv6 stops working without it
      allow -p udp -s fe80::/10 --dport 546    # DHCPv6
    fi
    for p in $TCP_PORTS; do allow -p tcp --dport "$p"; done
    for p in $UDP_PORTS; do allow -p udp --dport "$p"; done
    # Close the door only when the SSH rules are really there.
    if (( ! DRY )); then
      for p in $SSH_PORTS; do
        sudo "$ipt" -C INPUT -p tcp --dport "$p" -j ACCEPT || { echo "SSH rule missing in $ipt, not closing anything."; exit 1; }
      done
    fi
    run sudo "$ipt" -P INPUT DROP
  done
  run sudo netfilter-persistent save
fi
info "Open: TCP $(echo $TCP_PORTS), UDP $UDP_PORTS, and everything inside Tailscale. The rest is closed."

say "2/2  SSH: keys only"
if ! grep -qE '^[^#]*(ssh-|ecdsa-|sk-)' "$HOME/.ssh/authorized_keys" 2>/dev/null; then
  info "!! No SSH key on this server yet, so passwords stay on. From your laptop (PowerShell):"
  info "     ssh-keygen -t ed25519"
  info "     type \$env:USERPROFILE\\.ssh\\id_ed25519.pub | ssh $USER@<this server> \"mkdir -p ~/.ssh && cat >> ~/.ssh/authorized_keys\""
  info "   Then run this script again."
else
  # 00- so it is read before the image's own 50-cloud-init.conf: for sshd the first value wins.
  CONF=/etc/ssh/sshd_config.d/00-veto.conf
  run sh -c "printf 'PasswordAuthentication no\nKbdInteractiveAuthentication no\nPermitRootLogin no\n' | sudo tee $CONF >/dev/null"
  if (( DRY )) || sudo sshd -t; then
    run sudo systemctl reload-or-restart ssh
    info "Passwords off, root login off. Now open a SECOND window and check you can still log in."
  else
    sudo rm -f "$CONF"
    echo "sshd didn't accept the new settings, so they were removed again."; exit 1
  fi
fi
(( DRY )) && info "(dry run: nothing was changed)"
exit 0
