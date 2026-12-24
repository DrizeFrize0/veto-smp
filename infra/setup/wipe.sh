#!/usr/bin/env bash
# Wipes the world for a new season (or after the closed beta) and keeps what belongs to players.
#
#   bash ~/vetosmp-repo/infra/setup/wipe.sh --dry-run          # show what would move, change nothing
#   bash ~/vetosmp-repo/infra/setup/wipe.sh --label beta       # do it (asks you to type WIPE)
#
# Nothing is deleted. Everything that resets is MOVED to ~/vetosmp-archive/<label>-<date>/ with the
# same folder layout, so putting a file back is one mv. Delete the archive yourself once you're sure.
#
# Resets: the three worlds (and with them Minecraft's stats), money + homes (Essentials userdata),
#   warps and spawn point, land claims, CoreProtect history, chest shops, vote counts, invites,
#   quests, bounties, auctions, crate keys, bought extra homes, rented spawn houses, the town (mayor, this month's laws,
#   rule ideas, election and recall: otherwise a beta election would crown a mayor on launch night).
# Keeps: accounts + passwords (AuthMe), ranks (LuckPerms), Discord links, Founder tags, warnings,
#   bans, whitelist, ops, PvP choice, alt history, cosmetics (/cosmetics), every plugin's settings.
#   Clans too, unless --reset-clans.
#
# Options: --dry-run   --yes (don't ask)   --label NAME (default: wipe)   --reset-clans
# The server must be stopped first: sudo systemctl stop vetosmp
set -euo pipefail

SERVER_DIR=${SERVER_DIR:-$HOME/vetosmp}
ARCHIVE_ROOT=${ARCHIVE_ROOT:-$HOME/vetosmp-archive}
DRY=0; YES=0; LABEL=wipe; RESET_CLANS=0
while (( $# )); do
  case "$1" in
    --dry-run) DRY=1 ;;
    --yes) YES=1 ;;
    --reset-clans) RESET_CLANS=1 ;;
    --label) shift; LABEL=${1:-wipe} ;;
    -h|--help) sed -n '2,17p' "$0"; exit 0 ;;
    *) echo "Unknown option: $1 (try --help)"; exit 2 ;;
  esac
  shift
done
[[ "$LABEL" =~ ^[A-Za-z0-9_-]+$ ]] || { echo "--label: letters, numbers, - and _ only"; exit 2; }

[[ -f "$SERVER_DIR/server.properties" ]] || { echo "$SERVER_DIR has no server.properties. Set SERVER_DIR."; exit 2; }
if command -v systemctl >/dev/null 2>&1 && systemctl is-active --quiet vetosmp 2>/dev/null; then
  echo "The server is running. Stop it first: sudo systemctl stop vetosmp"; exit 1
fi
if [[ -f "$SERVER_DIR/world/session.lock" ]] && command -v fuser >/dev/null 2>&1 && fuser "$SERVER_DIR/world/session.lock" >/dev/null 2>&1; then
  echo "Something still has the world open. Stop the server first."; exit 1
fi

WORLD=$(grep -E '^level-name=' "$SERVER_DIR/server.properties" | head -1 | cut -d= -f2- | tr -d '\r')
WORLD=${WORLD:-world}

TARGETS=(
  "$WORLD" "${WORLD}_nether" "${WORLD}_the_end"
  plugins/Essentials/userdata
  plugins/Essentials/warps
  plugins/Essentials/spawn.yml
  plugins/GriefPreventionData/ClaimData
  plugins/GriefPreventionData/PlayerData
  plugins/CoreProtect/database.db
  plugins/VetoCore/votes.db
  plugins/VetoCore/invites.db
  plugins/VetoCore/quests.db
  plugins/VetoCore/bounties.db
  plugins/VetoCore/auction.db
  plugins/VetoCore/crates.db
  plugins/VetoCore/homes.db   # extra homes bought with /buyhome (cosmetics.db is kept)
  plugins/VetoCore/houses.db  # rented spawn houses and what waits in /house collect
  plugins/VetoCore/town.json  # mayor, laws, ideas, election, recall: the new season starts with no mayor
)
# Chest shops: QuickShop-Hikari keeps them in an H2 or SQLite file whose name changes between versions.
shopt -s nullglob
for f in "$SERVER_DIR"/plugins/QuickShop-Hikari/*.db; do  # also matches .mv.db and .trace.db
  TARGETS+=("${f#"$SERVER_DIR"/}")
done
# Graves and inventory backups point at the old world: clear them too.
for f in "$SERVER_DIR"/plugins/AxGraves/data* "$SERVER_DIR"/plugins/AxInventoryRestore/*.db; do
  TARGETS+=("${f#"$SERVER_DIR"/}")
done
if (( RESET_CLANS )); then
  TARGETS+=("plugins/VetoCore/clans.db")
fi
shopt -u nullglob

FOUND=()
for t in "${TARGETS[@]}"; do
  [[ -e "$SERVER_DIR/$t" ]] && FOUND+=("$t")
done
if (( ${#FOUND[@]} == 0 )); then
  echo "Nothing to wipe in $SERVER_DIR."; exit 0
fi

DEST="$ARCHIVE_ROOT/$LABEL-$(date +%Y%m%d-%H%M)"
echo "Server: $SERVER_DIR (world: $WORLD)"
echo "These move to $DEST:"
for t in "${FOUND[@]}"; do echo "  $t"; done
(( RESET_CLANS )) || echo "Clans are kept (add --reset-clans to reset them too)."
if (( DRY )); then echo; echo "Dry run: nothing changed."; exit 0; fi

if (( ! YES )); then
  echo; echo "Take a backup first if you haven't (infra/backup/backup.sh)."
  read -r -p "Type WIPE to go ahead: " answer
  [[ "$answer" == "WIPE" ]] || { echo "Stopped. Nothing changed."; exit 1; }
fi

mkdir -p "$DEST"
for t in "${FOUND[@]}"; do
  mkdir -p "$DEST/$(dirname "$t")"
  mv "$SERVER_DIR/$t" "$DEST/$t"
done
echo "Moved ${#FOUND[@]} items to $DEST."
cat <<NEXT

Next steps:
  1. New seed? Edit level-seed in server.properties now (empty = random).
  2. New season? In plugins/VetoCore/config.yml set season.number, season.name, season.end-date,
     and the events.first date. Founder tags stay, so founder.enabled can be false after season 1.
  3. sudo systemctl start vetosmp
  4. In game: /vetosetup world, then /chunky start (pregen takes hours, run it overnight).
  5. Paste the spawn: spawn/README.md steps 1-6 (setspawn, warps, admin claim).
  6. Starter money is given again by Essentials on first join of the new world.
NEXT
