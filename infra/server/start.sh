#!/usr/bin/env bash
# Starts Veto SMP. Run inside tmux or screen, or use the systemd unit in this folder.
# Memory: the Oracle VM has 24 GB. 12 GB for Minecraft leaves room for the bot, backups and the OS.
set -euo pipefail
cd "$(dirname "$0")"

MEMORY=12G
JAR=purpur.jar

# Aikar's flags, the standard GC tuning for Paper-based servers.
exec java -Xms$MEMORY -Xmx$MEMORY \
  -XX:+UseG1GC -XX:+ParallelRefProcEnabled -XX:MaxGCPauseMillis=200 \
  -XX:+UnlockExperimentalVMOptions -XX:+DisableExplicitGC -XX:+AlwaysPreTouch \
  -XX:G1NewSizePercent=40 -XX:G1MaxNewSizePercent=50 -XX:G1HeapRegionSize=16M \
  -XX:G1ReservePercent=15 -XX:G1HeapWastePercent=5 -XX:G1MixedGCCountTarget=4 \
  -XX:InitiatingHeapOccupancyPercent=20 -XX:G1MixedGCLiveThresholdPercent=90 \
  -XX:G1RSetUpdatingPauseTimePercent=5 -XX:SurvivorRatio=32 -XX:+PerfDisableSharedMem \
  -XX:MaxTenuringThreshold=1 -Dusing.aikars.flags=https://mcflags.emc.gs -Daikars.new.flags=true \
  -jar "$JAR" --nogui
