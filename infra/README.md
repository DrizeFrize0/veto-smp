# Server infrastructure

At launch Veto SMP runs on one OVH VPS-3 (6 vCores, 12 GB RAM, Ubuntu 24.04, Frankfurt). Install guide: `docs/vps-install.md`.

**Right now (Dec 2026) the demo server runs on jado's Raspberry Pi 5 (8 GB).** The same `infra/setup/install.sh` detects the Pi and switches to demo mode: Java 25 from Temurin if the OS lacks it, no VPS firewall step, a small demo world. Memory is sized automatically by `start.sh`. To let friends in, see `server/pi-network.md`.

```
OVH VPS
├── Purpur server (systemd: vetosmp)     port 25565 TCP, 24454 UDP
│     └── VetoCore bot API               127.0.0.1:8765 (never public)
└── Discord bot (Docker, network_mode: host)
        │
        └── nightly restic backup ──────► Raspberry Pi 5 (over Tailscale)
```

## Files

| File | What it's for |
| --- | --- |
| `setup/install.sh` | **One command that does most of the setup below** (packages, Purpur, Modrinth plugins with checksum check, firewall, service). Safe to rerun. `--dry-run` to preview. |
| `server/start.sh` | Starts the server with Aikar's flags, 60% of the machine's RAM |
| `server/vetosmp.service` | systemd unit so the server starts on boot and restarts on crash |
| `setup/first-start.sh` | After install.sh: first start, our settings, ranks, border, and a check that the ranks arrived |
| `setup/login-test.cjs` | Joins as a cracked player, with a wrong password and with a stolen premium name, and checks each result |
| `server/console.sh` | Types a command into the running server (through `vetosmp.socket`) and shows the answer |
| `server/server.properties` | The settings that matter (cracked, difficulty, view distance) |
| `server/luckperms-setup.txt` | Console commands that create the ranks (who gets what: `docs/permissions.md`) |
| `server/plugin-settings.md` | What to change in each plugin's config, plus firewall ports |
| `setup/wipe.sh` | Season reset / beta wipe: moves worlds, money, claims, shops and votes to an archive, keeps accounts and ranks. `--dry-run` first |
| `backup/backup.sh` | Nightly restic backup to the Pi |
| `backup/setup-vps.sh` | One-time backup setup on the VPS, ends with a test restore |
| `backup/test-restore.sh` | Proves the newest backup opens. Run it monthly |
| `backup/RESTORE.md` | How to restore, and how to test it |

## Fresh server setup, in order

Fastest way: `git clone https://github.com/DrizeFrize0/veto-smp ~/vetosmp-repo && bash ~/vetosmp-repo/infra/setup/install.sh`, then do steps 5-9 below. The manual steps are here so you know what the script does.

1. Stop and archive the old Veto world and the friends' server (zip them to the Pi first).
2. `mkdir ~/vetosmp`, download the latest Purpur jar as `purpur.jar`, copy `start.sh` in.
3. Install Java 25 (Minecraft 26.x needs it): `sudo apt install openjdk-25-jre-headless`.
4. Start once, accept the EULA (`eula=true`), stop.
5. Merge `server.properties`, drop the plugins in `plugins/`, start, stop.
6. Change plugin configs per `plugin-settings.md`, run `luckperms-setup.txt`.
7. Set the border and run Chunky overnight.
8. Install the systemd unit and the backup cron. **Test a restore.**
9. Open the firewall ports (`setup/install.sh` does it), then lock the rest down with `setup/harden.sh`.

## Getting the Pi and the VPS talking

The Pi is behind your home router, so the VPS can't reach it directly. Install [Tailscale](https://tailscale.com) (free) on both. They get private IPs that work anywhere, with no port forwarding. Then use the Pi's Tailscale name in `RESTIC_REPOSITORY`.
