# Letting friends join the Pi demo server

The demo server runs on the Pi at home. Pick one way in.

## Option A: playit.gg tunnel (recommended)

Free, no router login, and your home IP stays private.

1. On the Pi: install the playit agent from https://playit.gg/download (pick "Raspberry Pi / Debian ARM64"), then run `playit` once.
2. It prints a claim link. Open it, sign in, and approve the agent.
3. On the playit website: **Add tunnel → Minecraft Java**, local port `25565`.
4. It gives you an address like `something.joinmc.link`. That's the demo server address for testers.
5. Optional, for Simple Voice Chat: add a second tunnel, **UDP**, local port `24454`, and put the public port it gives you into `plugins/voicechat/voicechat-server.properties` as `voice_host=<address>:<port>`.

Keep `playit` running as a service (`sudo systemctl enable --now playit` if the installer didn't do it).

## Option B: port forward on your router

Best ping, but it shares your home IP with everyone who joins. Since cracked accounts are allowed, people can try to hit that IP. Only do this with your dad's OK.

1. Give the Pi a fixed IP in the router (DHCP reservation).
2. Forward **TCP 25565** and **UDP 24454** to the Pi.
3. Never forward 8765 (VetoCore API), 3000 (bot) or 22 (SSH).

## Option C: home Wi-Fi only

Nothing to set up. Players on the same Wi-Fi join with the Pi's local IP (`hostname -I` on the Pi).
