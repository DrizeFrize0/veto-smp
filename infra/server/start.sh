#!/usr/bin/env bash
# Starts Veto SMP. Run inside tmux or screen, or use the systemd unit in this folder.
# Memory: set MEMORY (e.g. MEMORY=4G) to force a size. Otherwise it uses 60% of the machine's RAM,
# capped at 12G, which leaves room for the bot, backups and the OS.
#   Pi 5 4 GB -> ~2.4G   Pi 5 8 GB -> ~4.8G   Pi 5 16 GB -> ~9.6G   Oracle 24 GB -> 12G
set -euo pipefail
cd "$(dirname "$0")"

if [[ -z "${MEMORY:-}" ]]; then
  total_mb=$(awk '/MemTotal/ {print int($2/1024)}' /proc/meminfo)
  heap_mb=$(( total_mb * 60 / 100 ))
  (( heap_mb > 12288 )) && heap_mb=12288
  (( heap_mb < 1024 )) && heap_mb=1024
  MEMORY="${heap_mb}M"
fi
JAR=purpur.jar

# Aikar's flags, the standard GC tuning for Paper-based servers.
# IPv4 only: play.vetosmp.net has no IPv6 address, and one IPv6 user owns billions of addresses, which would
# get around the accounts-per-IP limits, alt alerts and IP bans.
exec java -Djava.net.preferIPv4Stack=true -Xms$MEMORY -Xmx$MEMORY \
  -XX:+UseG1GC -XX:+ParallelRefProcEnabled -XX:MaxGCPauseMillis=200 \
  -XX:+UnlockExperimentalVMOptions -XX:+DisableExplicitGC -XX:+AlwaysPreTouch \
  -XX:G1NewSizePercent=40 -XX:G1MaxNewSizePercent=50 -XX:G1HeapRegionSize=16M \
  -XX:G1ReservePercent=15 -XX:G1HeapWastePercent=5 -XX:G1MixedGCCountTarget=4 \
  -XX:InitiatingHeapOccupancyPercent=20 -XX:G1MixedGCLiveThresholdPercent=90 \
  -XX:G1RSetUpdatingPauseTimePercent=5 -XX:SurvivorRatio=32 -XX:+PerfDisableSharedMem \
  -XX:MaxTenuringThreshold=1 -Dusing.aikars.flags=https://mcflags.emc.gs -Daikars.new.flags=true \
  -jar "$JAR" --nogui
