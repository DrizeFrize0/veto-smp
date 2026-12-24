#!/usr/bin/env bash
# Veto SMP: one-command server install. Works on a fresh Ubuntu 24.04 VPS (OVH, x86 or ARM; Oracle images too)
# and on a Raspberry Pi 5 running 64-bit Raspberry Pi OS (the demo server). It detects which.
#
#   git clone https://github.com/DrizeFrize0/veto-smp ~/vetosmp-repo
#   bash ~/vetosmp-repo/infra/setup/install.sh            # do everything
#   bash ~/vetosmp-repo/infra/setup/install.sh --dry-run  # only print what it would do
#
# Safe to run again: each step skips what's already done, and plugins with a newer release are updated (the old jar
# goes to old-plugins/). Stop the server first when you re-run it to update, then start it again.
# It does NOT touch a cloud provider's own firewall panel (OVH Network Firewall, Oracle security list)
# and never deletes worlds.
set -euo pipefail

REPO_DIR="$(cd "$(dirname "$0")/../.." && pwd)"
SERVER_DIR="${SERVER_DIR:-$HOME/vetosmp}"
# Pinned for Season 1. "latest" would take 26.4.x, which only has experimental Purpur builds and no EssentialsX yet.
# Move it at a season reset, after checking every plugin.
MC_VERSION="${MC_VERSION:-26.3}"
JAVA_PKG="${JAVA_PKG:-openjdk-25-jre-headless}"  # Minecraft 26.x needs Java 25
DRY_RUN=0
[[ "${1:-}" == "--dry-run" ]] && DRY_RUN=1

# Plugins downloaded automatically from Modrinth (slug on modrinth.com).
MODRINTH_PLUGINS=(
  luckperms vaultunlocked authmerereloaded viaversion viabackwards
  simple-voice-chat multiverse-core chunky skinsrestorer quickshop-hikari worldedit
  packetevents       # needed by Vulcan (anti-cheat)
  griefprevention    # land claims (GitHub releases have no jar, Modrinth does)
  worldguard         # spawn protection (needs worldedit)
  fancynpcs          # spawn NPCs that send players to warps
  decentholograms    # floating text at spawn
  gmusic             # Christmas songs (.nbs) from a jukebox at the spawn tree
  advanced-portals   # walk-through portals at spawn
  skript             # quick features in .sk files (infra/skript), e.g. /rules
  gsit               # /sit /lay /crawl /bellyflop /spin, right-click stairs/slabs to sit
  # Extras (PR "GSit + extras"): jado picks which stay. Settings in configure.py.
  axgraves           # death chest: your items wait in a grave instead of despawning
  axtrade            # /trade or shift-right-click a player: safe trade window, no drop scams
  axinventoryrestore # staff: /axir restores a player's inventory from a death/quit backup
  chestsort          # double-click an empty slot to sort a chest or your inventory
  armorstandeditor-reborn  # pose armor stands with flint (decorating bases, Christmas builds)
)
# EssentialsX has no 26.x build on Modrinth, so these come from its GitHub releases.
ESSENTIALS_MODULES=(EssentialsX EssentialsXChat EssentialsXSpawn)
# Plugins from GitHub releases: "owner/repo  regex-for-the-jar-name". Newest release, no pre-releases.
GITHUB_PLUGINS=(
  "NEZNAMY/TAB                         ^TAB\.v[0-9.]+\.jar$"
  "NuVotifier/NuVotifier               ^nuvotifier.*\.jar$"
)
# Plugins you download by hand (SpigotMC pages need a browser). Script lists them at the end.
# Built into VetoCore instead: PvP toggle, anti-VPN, alt alerts (0.4), warnings (0.5; bans via EssentialsX).
MANUAL_PLUGINS=(
  "Vulcan (paid, you own it)           your SpigotMC purchases page. Anti-cheat: replaces Grim"
)

say()  { printf '\n\033[1;31m==>\033[0m \033[1m%s\033[0m\n' "$*"; }
info() { printf '    %s\n' "$*"; }
run()  { if (( DRY_RUN )); then info "[dry-run] $*"; else "$@"; fi; }

need_cmd() { command -v "$1" >/dev/null 2>&1; }

# The name a plugin gives itself in its jar (plugin.yml), e.g. FancyNpcs. Empty if the file isn't a plugin.
plugin_name() {
  { unzip -p "$1" paper-plugin.yml 2>/dev/null || unzip -p "$1" plugin.yml 2>/dev/null || true; } \
    | tr -d "\r\"'" | sed -n 's/^name:[[:space:]]*\([^[:space:]#]*\).*/\1/p' | sed -n 1p
}
# retire_old JAR: move every other jar of the same plugin out of plugins/, so a re-run is an update and the
# server never sees two versions. Kept in old-plugins/ in case the new one misbehaves.
retire_old() {
  local new="$SERVER_DIR/plugins/$1" name jar
  if (( DRY_RUN )) || [[ ! -f "$new" ]]; then return 0; fi
  name="$(plugin_name "$new")"
  if [[ -z "$name" ]]; then return 0; fi
  for jar in "$SERVER_DIR"/plugins/*.jar; do
    if [[ "$jar" == "$new" || "$(plugin_name "$jar")" != "$name" ]]; then continue; fi
    mkdir -p "$SERVER_DIR/old-plugins"
    mv -f "$jar" "$SERVER_DIR/old-plugins/"
    info "   replaces $(basename "$jar") (moved to old-plugins/)"
  done
}

IS_PI=0
grep -qi "raspberry pi" /proc/device-tree/model 2>/dev/null && IS_PI=1
if (( IS_PI )); then
  info "Raspberry Pi detected: demo-server mode (no VPS firewall, Docker left to the bot setup)."
  [[ "$(uname -m)" == "aarch64" ]] || { echo "Needs 64-bit Raspberry Pi OS (uname -m says $(uname -m))."; exit 1; }
fi

# ---------------------------------------------------------------------------
say "1/8  System packages"
if (( IS_PI )); then
  PKGS=(curl jq unzip tmux restic ca-certificates gnupg)
  # Older Raspberry Pi OS (Bookworm) has no Java 21 package; use Eclipse Temurin's apt repo then.
  if dpkg -s "$JAVA_PKG" >/dev/null 2>&1 || apt-cache policy "$JAVA_PKG" 2>/dev/null | grep -q 'Candidate: [0-9]'; then
    PKGS+=("$JAVA_PKG")
  elif ! dpkg -s temurin-25-jre >/dev/null 2>&1; then
    info "No $JAVA_PKG in this OS, adding the Adoptium (Temurin) repo"
    run sudo mkdir -p /etc/apt/keyrings
    run sh -c "curl -fsSL https://packages.adoptium.net/artifactory/api/gpg/key/public | sudo gpg --dearmor -o /etc/apt/keyrings/adoptium.gpg"
    run sh -c "echo 'deb [signed-by=/etc/apt/keyrings/adoptium.gpg] https://packages.adoptium.net/artifactory/deb $(. /etc/os-release; echo "$VERSION_CODENAME") main' | sudo tee /etc/apt/sources.list.d/adoptium.list >/dev/null"
    PKGS+=(temurin-25-jre)
  fi
else
  PKGS=(curl jq unzip tmux restic iptables-persistent docker.io docker-compose-v2)
  # Ubuntu 24.04 has openjdk-25 in noble-updates. If this image doesn't, fall back to Temurin like the Pi.
  if dpkg -s "$JAVA_PKG" >/dev/null 2>&1 || apt-cache policy "$JAVA_PKG" 2>/dev/null | grep -q 'Candidate: [0-9]'; then
    PKGS+=("$JAVA_PKG")
  elif ! dpkg -s temurin-25-jre >/dev/null 2>&1; then
    info "No $JAVA_PKG in this OS, adding the Adoptium (Temurin) repo"
    run sudo mkdir -p /etc/apt/keyrings
    run sh -c "curl -fsSL https://packages.adoptium.net/artifactory/api/gpg/key/public | sudo gpg --dearmor -o /etc/apt/keyrings/adoptium.gpg"
    run sh -c "echo 'deb [signed-by=/etc/apt/keyrings/adoptium.gpg] https://packages.adoptium.net/artifactory/deb $(. /etc/os-release; echo "$VERSION_CODENAME") main' | sudo tee /etc/apt/sources.list.d/adoptium.list >/dev/null"
    PKGS+=(temurin-25-jre)
  fi
fi
MISSING=()
for p in "${PKGS[@]}"; do dpkg -s "$p" >/dev/null 2>&1 || MISSING+=("$p"); done
if (( ${#MISSING[@]} )); then
  info "Installing: ${MISSING[*]}"
  run sudo apt-get update -qq
  run sudo DEBIAN_FRONTEND=noninteractive apt-get install -y -qq "${MISSING[@]}"
else
  info "All installed"
fi
if ! (( DRY_RUN )) && need_cmd docker; then
  groups "$USER" | grep -q docker || { run sudo usermod -aG docker "$USER"; info "Added $USER to docker group (log out and in once)"; }
fi

# ---------------------------------------------------------------------------
say "2/8  Purpur"
if [[ "$MC_VERSION" == "latest" ]]; then
  MC_VERSION="$(curl -fsS https://api.purpurmc.org/v2/purpur | jq -r '.versions[-1]')"
fi
info "Minecraft version: $MC_VERSION"
run mkdir -p "$SERVER_DIR/plugins"
if [[ -f "$SERVER_DIR/purpur.jar" && -f "$SERVER_DIR/.purpur-version" && "$(cat "$SERVER_DIR/.purpur-version")" == "$MC_VERSION" ]]; then
  info "purpur.jar for $MC_VERSION already there"
else
  run curl -fsSL -o "$SERVER_DIR/purpur.jar" "https://api.purpurmc.org/v2/purpur/$MC_VERSION/latest/download"
  (( DRY_RUN )) || echo "$MC_VERSION" > "$SERVER_DIR/.purpur-version"
fi
JAVA_MAJOR="$(java -version 2>&1 | sed -n 's/.*version "\([0-9]*\).*/\1/p' | head -1 || true)"
info "Java: ${JAVA_MAJOR:-not found}"
if [[ "$MC_VERSION" == 26.* ]] && [[ -n "$JAVA_MAJOR" ]] && (( JAVA_MAJOR < 25 )); then
  info "!! Minecraft $MC_VERSION needs Java 25 but this is Java $JAVA_MAJOR. Install openjdk-25-jre-headless (or temurin-25-jre)"
  info "!! and pick it with: sudo update-alternatives --config java"
fi

# ---------------------------------------------------------------------------
say "3/8  Server files"
run cp -n "$REPO_DIR/infra/server/start.sh" "$SERVER_DIR/start.sh"
run cp -n "$REPO_DIR/infra/server/restart.sh" "$SERVER_DIR/restart.sh"  # /restart: systemd brings it back
run cp -n "$REPO_DIR/infra/server/server-icon.png" "$SERVER_DIR/server-icon.png"
run chmod +x "$SERVER_DIR/start.sh" "$SERVER_DIR/restart.sh"
if [[ ! -f "$SERVER_DIR/eula.txt" ]]; then
  info "By running this you accept the Minecraft EULA: https://aka.ms/MinecraftEULA"
  (( DRY_RUN )) || echo "eula=true" > "$SERVER_DIR/eula.txt"
fi
if [[ ! -f "$SERVER_DIR/server.properties" ]]; then
  # Our file only has the settings that matter; Purpur fills in the rest on first start.
  run sh -c "grep -v '^#' '$REPO_DIR/infra/server/server.properties' | grep -v '^$' > '$SERVER_DIR/server.properties'"
else
  info "server.properties exists, not overwriting. Compare with infra/server/server.properties."
fi

# ---------------------------------------------------------------------------
say "4/8  Plugins from Modrinth"
for slug in "${MODRINTH_PLUGINS[@]}"; do
  url="https://api.modrinth.com/v2/project/$slug/version?loaders=%5B%22paper%22%2C%22purpur%22%2C%22bukkit%22%2C%22spigot%22%5D&game_versions=%5B%22$MC_VERSION%22%5D"
  file_json="$(curl -fsS "$url" 2>/dev/null | jq -c '[.[] | select(.version_type=="release")][0].files | (map(select(.primary))[0] // .[0])' 2>/dev/null || true)"
  if [[ -z "$file_json" || "$file_json" == "null" ]]; then
    # Some plugins work on new versions before they're tagged. Use the newest release then.
    file_json="$(curl -fsS "${url%%&game_versions=*}" 2>/dev/null | jq -c '[.[] | select(.version_type=="release")][0].files | (map(select(.primary))[0] // .[0])' 2>/dev/null || true)"
    if [[ -z "$file_json" || "$file_json" == "null" ]]; then
      info "!! $slug: no release on Modrinth. Download it by hand."
      continue
    fi
    info "?? $slug: not tagged for $MC_VERSION yet, using its newest release. Check the log after starting."
  fi
  name="$(jq -r .filename <<<"$file_json")"
  want="$(jq -r .hashes.sha512 <<<"$file_json")"
  # Compare the contents too: some plugins (GriefPrevention.jar, SkinsRestorer.jar) use the same file name every release.
  if [[ -f "$SERVER_DIR/plugins/$name" && "$(sha512sum "$SERVER_DIR/plugins/$name" | cut -d' ' -f1)" == "$want" ]]; then
    info "ok $name (already there)"
    retire_old "$name"
    continue
  fi
  if (( DRY_RUN )); then info "[dry-run] download $name"; continue; fi
  curl -fsSL -o "$SERVER_DIR/plugins/$name.part" "$(jq -r .url <<<"$file_json")"
  got="$(sha512sum "$SERVER_DIR/plugins/$name.part" | cut -d' ' -f1)"
  if [[ "$want" != "$got" ]]; then
    rm -f "$SERVER_DIR/plugins/$name.part"
    info "!! $slug: checksum mismatch, skipped. Try again later."
    continue
  fi
  mv "$SERVER_DIR/plugins/$name.part" "$SERVER_DIR/plugins/$name"
  info "ok $name"
  retire_old "$name"
done

# GitHub allows 60 API calls an hour without a token. Set GITHUB_TOKEN (any read-only token) if re-runs say "couldn't read".
gh_api() {
  if [[ -n "${GITHUB_TOKEN:-}" ]]; then curl -fsS -H "Authorization: Bearer $GITHUB_TOKEN" "$1"; else curl -fsS "$1"; fi
}
say "4/8  Plugins from GitHub (EssentialsX)"
ESS_TAG="$(gh_api https://api.github.com/repos/EssentialsX/Essentials/releases/latest 2>/dev/null | jq -r .tag_name 2>/dev/null || true)"
if [[ -z "$ESS_TAG" || "$ESS_TAG" == "null" ]]; then
  info "!! Couldn't read the latest EssentialsX release. Download EssentialsX, Chat and Spawn from https://github.com/EssentialsX/Essentials/releases"
else
  for mod in "${ESSENTIALS_MODULES[@]}"; do
    name="$mod-$ESS_TAG.jar"
    if [[ -f "$SERVER_DIR/plugins/$name" ]]; then info "ok $name (already there)"; retire_old "$name"; continue; fi
    if (( DRY_RUN )); then info "[dry-run] download $name"; continue; fi
    if curl -fsSL -o "$SERVER_DIR/plugins/$name.part" "https://github.com/EssentialsX/Essentials/releases/download/$ESS_TAG/$name"; then
      mv "$SERVER_DIR/plugins/$name.part" "$SERVER_DIR/plugins/$name"
      info "ok $name"
      retire_old "$name"
    else
      rm -f "$SERVER_DIR/plugins/$name.part"
      info "!! $name: download failed. Get it from https://github.com/EssentialsX/Essentials/releases"
    fi
  done
fi

say "4/8  Plugins from GitHub releases"
# get_jar NAME URL: download to plugins/ unless a file with that name is already there. ProtocolLib.jar, FastLoginBukkit.jar
# and nuvotifier.jar have no version in the name: delete them first if you want a newer build.
get_jar() {
  if [[ -f "$SERVER_DIR/plugins/$1" ]]; then info "ok $1 (already there)"; retire_old "$1"; return; fi
  if (( DRY_RUN )); then info "[dry-run] download $1"; return; fi
  if curl -fsSL -o "$SERVER_DIR/plugins/$1.part" "$2"; then
    mv "$SERVER_DIR/plugins/$1.part" "$SERVER_DIR/plugins/$1"; info "ok $1"
    retire_old "$1"
  else
    rm -f "$SERVER_DIR/plugins/$1.part"; info "!! $1: download failed ($2)"
  fi
}
for entry in "${GITHUB_PLUGINS[@]}"; do
  read -r gh_repo pattern <<<"$entry"
  asset="$(gh_api "https://api.github.com/repos/$gh_repo/releases/latest" 2>/dev/null \
    | jq -c --arg re "$pattern" '[.assets[] | select(.name | test($re))][0]' 2>/dev/null || true)"
  if [[ -z "$asset" || "$asset" == "null" ]]; then
    info "!! $gh_repo: no matching jar in the latest release. Get it from https://github.com/$gh_repo/releases"
    continue
  fi
  get_jar "$(jq -r .name <<<"$asset")" "$(jq -r .browser_download_url <<<"$asset")"
done
# CoreProtect: the official Modrinth build when it supports this Minecraft version, otherwise our
# CI's unofficial build from CoreProtect's latest source (.github/workflows/coreprotect.yml).
cp_json="$(curl -fsS "https://api.modrinth.com/v2/project/coreprotect/version?loaders=%5B%22paper%22%2C%22bukkit%22%5D&game_versions=%5B%22$MC_VERSION%22%5D" 2>/dev/null \
  | jq -c '[.[] | select(.version_type=="release")][0].files | (map(select(.primary))[0] // .[0])' 2>/dev/null || true)"
if [[ -n "$cp_json" && "$cp_json" != "null" ]]; then
  rm -f "$SERVER_DIR"/plugins/CoreProtect-dev.jar
  get_jar "$(jq -r .filename <<<"$cp_json")" "$(jq -r .url <<<"$cp_json")"
else
  info "?? CoreProtect has no official build for $MC_VERSION yet: using our unofficial dev build"
  if (( ! DRY_RUN )); then
    # Only one CoreProtect at a time, and always the newest dev build.
    find "$SERVER_DIR/plugins" -maxdepth 1 -iname 'CoreProtect*.jar' -delete
  fi
  get_jar "CoreProtect-dev.jar" "https://github.com/DrizeFrize0/veto-smp/releases/download/coreprotect-dev/CoreProtect-dev.jar"
fi
# PlaceholderAPI lives on Hangar (PaperMC's plugin site).
# Premium auto-login: FastLogin (official builds from its CodeMC CI) needs ProtocolLib. ProtocolLib's
# "dev-build" GitHub release follows new Minecraft versions first. Set FASTLOGIN_URL to override.
pl_asset="$(gh_api "https://api.github.com/repos/dmulloy2/ProtocolLib/releases/tags/dev-build" 2>/dev/null \
  | jq -c '[.assets[] | select(.name | test("^ProtocolLib.*\\.jar$"))][0]' 2>/dev/null || true)"
if [[ -n "$pl_asset" && "$pl_asset" != "null" ]]; then
  get_jar "ProtocolLib.jar" "$(jq -r .browser_download_url <<<"$pl_asset")"
else
  info "!! ProtocolLib: no dev-build jar found. Get it from https://github.com/dmulloy2/ProtocolLib/releases"
fi
get_jar "FastLoginBukkit.jar" "${FASTLOGIN_URL:-https://ci.codemc.io/job/Games647/job/FastLogin/lastSuccessfulBuild/artifact/bukkit/target/FastLoginBukkit.jar}"
# A CI page can answer with HTML instead of the jar: never leave a broken jar in plugins/.
if [[ -f "$SERVER_DIR/plugins/FastLoginBukkit.jar" ]] && ! unzip -tq "$SERVER_DIR/plugins/FastLoginBukkit.jar" >/dev/null 2>&1; then
  rm -f "$SERVER_DIR/plugins/FastLoginBukkit.jar"
  info "!! FastLogin: download wasn't a jar. Get FastLoginBukkit.jar from https://ci.codemc.io/job/Games647/job/FastLogin/"
fi
PAPI_VER="$(curl -fsS https://hangar.papermc.io/api/v1/projects/HelpChat/PlaceholderAPI/latestrelease 2>/dev/null || true)"
if [[ "$PAPI_VER" =~ ^[0-9A-Za-z._-]+$ ]]; then
  get_jar "PlaceholderAPI-$PAPI_VER.jar" "https://hangar.papermc.io/api/v1/projects/HelpChat/PlaceholderAPI/versions/$PAPI_VER/PAPER/download"
else
  info "!! PlaceholderAPI: couldn't read Hangar. Get it from https://hangar.papermc.io/HelpChat/PlaceholderAPI"
fi
# VetoCore: CI publishes every main build to the "vetocore-latest" release as VetoCore.jar.
# Always replaced, so re-running the script updates it.
if (( DRY_RUN )); then
  info "[dry-run] download VetoCore.jar"
elif curl -fsSL -o "$SERVER_DIR/plugins/VetoCore.jar.part" "https://github.com/DrizeFrize0/veto-smp/releases/download/vetocore-latest/VetoCore.jar"; then
  rm -f "$SERVER_DIR"/plugins/VetoCore-*.jar  # old hand-copied builds
  mv "$SERVER_DIR/plugins/VetoCore.jar.part" "$SERVER_DIR/plugins/VetoCore.jar"; info "ok VetoCore.jar (latest main build)"
else
  rm -f "$SERVER_DIR/plugins/VetoCore.jar.part"
  info "!! VetoCore: no release yet. GitHub -> Actions -> latest VetoCore run on main -> Artifacts"
fi

# ---------------------------------------------------------------------------
if (( IS_PI )); then
say "5/8  Network (Pi)"
info "Nothing to open on the Pi itself. Demo is home Wi-Fi only: players join with this Pi's local IP (hostname -I). See infra/server/pi-network.md."
info "Never forward 8765 (VetoCore API) or the bot's EVENTS_PORT (3000 by default) on your router."
else
say "5/8  Firewall on the VPS"
if need_cmd ufw && sudo ufw status 2>/dev/null | grep -q "Status: active"; then
  # Ubuntu's own firewall is on (some OVH images): open the ports there.
  run sudo ufw allow 25565/tcp comment "Minecraft"
  run sudo ufw allow 24454/udp comment "Simple Voice Chat"
  info "ufw: opened 25565/tcp and 24454/udp"
else
  open_port() { # proto port comment
    if sudo iptables -C INPUT -p "$1" --dport "$2" -j ACCEPT 2>/dev/null; then
      info "ok $1/$2 ($3) already open"
    else
      # Oracle images end INPUT with a REJECT rule, so insert near the top (rule 5 keeps their SSH and
      # loopback rules first). A plain OVH image has an empty chain: then rule 1, because iptables
      # refuses to insert past the end ("Index of insertion too big").
      local rules pos
      rules=$(sudo iptables -S INPUT 2>/dev/null | grep -c '^-A' || true)
      pos=$(( rules >= 4 ? 5 : 1 ))
      run sudo iptables -I INPUT "$pos" -p "$1" --dport "$2" -m state --state NEW -j ACCEPT
      info "opened $1/$2 ($3)"
    fi
  }
  open_port tcp 25565 "Minecraft"
  open_port udp 24454 "Simple Voice Chat"
  run sudo netfilter-persistent save
fi
info "Port 8765 (VetoCore API) and 3000 (bot) stay closed on purpose."
info "If your provider has its own firewall panel (OVH: Network Firewall in the control panel; Oracle: VCN"
info "Security List), allow TCP 25565 and UDP 24454 there too, or leave that firewall off."
fi

# ---------------------------------------------------------------------------
say "6/8  systemd service"
if [[ ! -f /etc/systemd/system/vetosmp.service ]]; then
  run sh -c "sed -e 's#/home/ubuntu/vetosmp\([ /]\|\$\)#$SERVER_DIR\1#g' -e 's#/home/ubuntu/vetosmp-repo#$REPO_DIR#g' -e 's#/home/ubuntu#$HOME#g' -e 's#^User=ubuntu#User=$USER#' '$REPO_DIR/infra/server/vetosmp.service' | sudo tee /etc/systemd/system/vetosmp.service >/dev/null"
  run sh -c "sed 's#^SocketUser=ubuntu#SocketUser=$USER#' '$REPO_DIR/infra/server/vetosmp.socket' | sudo tee /etc/systemd/system/vetosmp.socket >/dev/null"
  run sudo systemctl daemon-reload
  run sudo systemctl enable vetosmp
  info "Installed and enabled (not started yet)"
else
  info "Already installed"
fi

# ---------------------------------------------------------------------------
say "7/8  Nightly backup"
if crontab -l 2>/dev/null | grep -q "backup.sh"; then
  info "Cron job already there"
else
  info "Not added yet: first set up Tailscale + restic (see infra/backup/backup.sh header), then run:"
  info "  (crontab -l 2>/dev/null; echo '0 5 * * * $REPO_DIR/infra/backup/backup.sh >> $HOME/backup.log 2>&1') | crontab -"
fi

# ---------------------------------------------------------------------------
say "8/8  Discord bot"
if [[ -f "$REPO_DIR/bot/.env" ]]; then
  info "bot/.env found. Start it with: cd $REPO_DIR/bot && docker compose up -d --build"
else
  info "No bot/.env yet. Fill in $REPO_DIR/bot/.env.example, save it as .env, then: docker compose up -d --build"
fi

# ---------------------------------------------------------------------------
say "Download these by hand into $SERVER_DIR/plugins/"
for line in "${MANUAL_PLUGINS[@]}"; do info "- $line"; done

say "Next"
info "1. Put the Vulcan jar in $SERVER_DIR/plugins/"
info "2. bash $REPO_DIR/infra/setup/first-start.sh   (first start, plugin settings, ranks, border: about 10 minutes)"
if (( IS_PI )); then
  info "3. Demo world: /worldborder center 0 0, /worldborder set 4000, /chunky radius 2000, /chunky start"
  info "   (small on purpose: a full 20k pregen takes days on a Pi and wears the SD card)"
  info "4. Resource pack from the Pi until vetosmp.net is live: infra/server/pack-server.sh (port 8790), see infra/server/pi-network.md"
else
  info "3. Pregen overnight: bash $REPO_DIR/infra/server/console.sh 'chunky start'   (progress: 'chunky progress')"
fi
(( IS_PI )) || info "Lock the VPS down (firewall + SSH keys only): bash $REPO_DIR/infra/setup/harden.sh --dry-run, then without --dry-run"
info "Before beta and on launch morning: python3 $REPO_DIR/infra/setup/preflight.py $SERVER_DIR [--launch]"
(( DRY_RUN )) && info "(dry run: nothing was changed)"
exit 0
