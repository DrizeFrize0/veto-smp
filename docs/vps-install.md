# Real server install: OVH VPS-3

From "just bought it" to "friends can join the beta" in one evening, plus the pregen overnight.
**J** = jado. **C** = Claude (over Remote Control on the VPS). About 30 minutes of jado's time in total.

## 1. Buy it (J, 10 min)

- OVH → VPS → **VPS-3** (6 vCore, 12 GB). Image: **Ubuntu 24.04**. Location: **Frankfurt** (best ping from Amman and Europe).
- Add your SSH key during the order if it asks (on Windows: `ssh-keygen` in PowerShell, paste the `.pub` file).
  Otherwise OVH emails a password for the user `ubuntu`.
- When it's ready, send Claude the **IPv4 address**. Nothing else is secret about it.
- Leave OVH's "Network Firewall" **off**. install.sh opens the ports on the VPS itself.

## 2. First login + bootstrap (J, 10 min)

From PowerShell on your laptop:

```bash
ssh ubuntu@<IP>
curl -fsSL https://raw.githubusercontent.com/DrizeFrize0/veto-smp/main/infra/setup/vps-bootstrap.sh -o bootstrap.sh
bash bootstrap.sh
sudo tailscale up --ssh=false        # open the link it prints and approve the VPS in your Tailscale account
cd ~/vetosmp-repo && claude          # log in once, then /exit
claude remote-control                # leave this running (tmux: `tmux new -s rc` first, Ctrl+B D to leave it)
```

Tell Claude when Remote Control is on. From here Claude does the rest.

## 3. Install (C)

1. `bash ~/vetosmp-repo/infra/setup/install.sh` (Java 25, Purpur, all auto-download plugins, systemd, firewall)
2. **J** drops the Vulcan jar into `~/vetosmp/plugins/` (WinSCP or `scp Vulcan*.jar ubuntu@<IP>:~/vetosmp/plugins/`)
3. First start, wait for "Done", stop. Then `python3 ~/vetosmp-repo/infra/setup/configure.py ~/vetosmp`
4. Start again. Console: everything in `infra/server/luckperms-setup.txt`, then `lp user Nulyx parent add owner`
5. `papi ecloud download Vault`, `Player`, `Server`, `GriefPrevention`, then `papi reload`
6. Copy `plugins/VetoCore/config.yml` → `api.token` into the bot's `.env` (step 5)

7. Lock it down: `bash ~/vetosmp-repo/infra/setup/harden.sh --dry-run`, read it, then run it without `--dry-run`.
   Keep the first SSH window open and test a second login (**J** from the laptop) before closing it.
8. **J** joins as Nulyx and registers **before anyone else gets the address**, then `/2fa add`. Same for each staff member.

## 4. World + pregen (C, overnight)

1. `/vetosetup world` (border 20k wide around spawn, difficulty, gamerules)
2. `/chunky radius 10000` then `/chunky start`. On 6 cores this takes roughly 6-10 hours. Start it before bed.
   Players can't join during pregen (whitelist is on anyway).
3. Hub: the Frost Vault, `docs/hub-move.md` (after pregen, so the paste isn't fighting chunk generation)

## 5. Bot moves from the Pi (C, 15 min, Discord stays the same)

The bot's memory (channel and role IDs, levels, trivia, wallet, invite) is in the Docker volume `bot_bot-data` on
the Pi. Move it so `/setup` doesn't rebuild anything:

```bash
# On the Pi: stop it FIRST, so two bots never run with one token
cd ~/vetosmp-repo/bot && docker compose down
docker run --rm -v bot_bot-data:/d -v "$PWD":/o alpine tar czf /o/bot-data.tgz -C /d .
scp bot-data.tgz .env ubuntu@<VPS tailscale IP>:~/vetosmp-repo/bot/

# On the VPS
cd ~/vetosmp-repo/bot
docker volume create bot_bot-data
docker run --rm -v bot_bot-data:/d -v "$PWD":/o alpine tar xzf /o/bot-data.tgz -C /d
# .env: set VETOCORE_TOKEN to the VPS's api.token (step 3.6). Everything else stays.
docker compose up -d --build && docker compose logs -f
```

Then in VetoCore's config set `bot.url: 'http://127.0.0.1:3000/events'` (match `EVENTS_PORT`), `sudo systemctl restart vetosmp`,
and run `/setup` once in Discord.

## 6. DNS (J, 2 min)

Cloudflare → vetosmp.net → DNS:
- `play` → **A** → `<VPS IP>`, proxy **off (grey cloud)**. Minecraft can't go through the orange cloud.
- Delete `panel` (it points at a dead IP).

Check from your laptop: `nslookup play.vetosmp.net` shows the VPS IP. Takes a few minutes.

## 7. Backups to the Pi (C)

1. On the VPS: `ssh-keygen -t ed25519 -f ~/.ssh/veto_backup -N ""`. **J** adds the `.pub` line to the Pi's
   `~/.ssh/authorized_keys` (Claude on the Pi can do it too).
2. `~/.veto-backup.env` on the VPS:
   `RESTIC_REPOSITORY=sftp:jado@<Pi tailscale name>:/home/jado/veto-backups-vps` (+ `BACKUP_WEBHOOK=` a Discord webhook for failures)
   For the off-site copy, add `OFFSITE_REPOSITORY`, `AWS_ACCESS_KEY_ID` and `AWS_SECRET_ACCESS_KEY` (Backblaze B2,
   see the header of `backup.sh`) and run `infra/backup/offsite-setup.sh` once after step 3.
3. A password into `~/.restic-pass`, `restic init`, one manual `backup.sh` run, then the cron line from install.sh
4. **Test restore**: `infra/backup/RESTORE.md`. A backup nobody has restored is a guess.
5. **J** copies `~/.restic-pass` into your password manager. Without it the backups can't be opened.

## 8. Ready check (C)

```bash
python3 ~/vetosmp-repo/infra/setup/preflight.py ~/vetosmp
```

0 FAIL = ready for beta. On launch morning the same with `--launch`.

## If something goes wrong

- Server won't start: `journalctl -u vetosmp -n 100`
- Out of disk: `du -sh ~/vetosmp/* | sort -h`. Logs and old backups first.
- Can't connect: `sudo ss -tlnp | grep 25565` (listening?), `sudo iptables -S INPUT` (25565 allowed?), then OVH's Network Firewall (should be off), then DNS.
- Lag: `/spark profiler start`, play 5 minutes, `/spark profiler stop`, send Claude the link.
