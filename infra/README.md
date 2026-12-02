# Server infrastructure

Veto SMP runs on one Oracle Cloud Always Free ARM VM (4 cores, 24 GB RAM, Ubuntu). The Raspberry Pi 5 at home only stores backups.

```
Oracle VM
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
| `server/start.sh` | Starts the server with Aikar's flags, 12 GB RAM |
| `server/vetosmp.service` | systemd unit so the server starts on boot and restarts on crash |
| `server/server.properties` | The settings that matter (cracked, difficulty, view distance) |
| `server/luckperms-setup.txt` | Console commands that create the ranks |
| `server/plugin-settings.md` | What to change in each plugin's config, plus firewall ports |
| `backup/backup.sh` | Nightly restic backup to the Pi |
| `backup/RESTORE.md` | How to restore, and how to test it |

## Fresh server setup, in order

Fastest way: `git clone https://github.com/DrizeFrize0/veto-smp ~/vetosmp-repo && bash ~/vetosmp-repo/infra/setup/install.sh`, then do steps 5-9 below. The manual steps are here so you know what the script does.

1. Stop and archive the old Veto world and the friends' server (zip them to the Pi first).
2. `mkdir ~/vetosmp`, download the latest Purpur jar as `purpur.jar`, copy `start.sh` in.
3. Install Java 21 (or what the Purpur version needs): `sudo apt install openjdk-21-jre-headless`.
4. Start once, accept the EULA (`eula=true`), stop.
5. Merge `server.properties`, drop the plugins in `plugins/`, start, stop.
6. Change plugin configs per `plugin-settings.md`, run `luckperms-setup.txt`.
7. Set the border and run Chunky overnight.
8. Install the systemd unit and the backup cron. **Test a restore.**
9. Open the firewall ports (Oracle security list **and** the VM's own firewall).

## Getting the Pi and the VM talking

The Pi is behind your home router, so the VM can't reach it directly. Install [Tailscale](https://tailscale.com) (free) on both. They get private IPs that work anywhere, with no port forwarding. Then use the Pi's Tailscale name in `RESTIC_REPOSITORY`.
