#!/bin/sh
# Spigot runs this after /restart (spigot.yml settings.restart-script, set by configure.py).
# Nothing to do: vetosmp.service has Restart=always, so systemd starts the server again.
# (On a server run by hand in tmux, /restart just stops it: start it again with ./start.sh.)
exit 0
