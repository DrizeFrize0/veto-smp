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

## 3. Install (C, 20 min)

1. `bash ~/vetosmp-repo/infra/setup/install.sh` (Java 25, Purpur 26.3, all auto-download plugins, systemd, firewall)
2. **J** drops the Vulcan jar into `~/vetosmp/plugins/` (`scp Vulcan*.jar ubuntu@<IP>:~/vetosmp/plugins/`)
3. `bash ~/vetosmp-repo/infra/setup/first-start.sh`. It starts the server, applies our settings, starts it again, sends the
   ranks, scoreboard placeholders and world border, and checks that every rank arrived. If Vulcan came later: restart
   once, then `configure.py` with the server stopped.
4. Lock it down: `bash ~/vetosmp-repo/infra/setup/harden.sh --dry-run`, read it, then run it without `--dry-run`.
   Keep the first SSH window open and test a second login (**J** from the laptop) before closing it.
5. **J** joins and registers **before anyone else gets the address**, then `/2fa add`. Only then:
   `console.sh "lp user Nulyx parent add owner"`. Same order for each staff member.

`infra/setup/login-test.cjs` checks the login rules with real network clients (cracked register and login, wrong password,
a stolen premium name). Run it before anyone joins. A real paid account being logged in by itself is **J**'s check.

**The console:** `bash ~/vetosmp-repo/infra/server/console.sh "<command>"` types into the running server and shows the answer.
No RCON, nothing open on the network.

## 4. World + pregen (C, overnight)

1. `console.sh "chunky start"`. On 6 cores this takes roughly 6-10 hours, so start it before bed. It carries on by itself after
   a restart. Progress: `console.sh "chunky progress"`. (The border is already set by first-start.sh.)
2. Hub: the Frost Vault, `docs/hub-move.md` from step 2 (after pregen, so the paste isn't fighting chunk generation)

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
# .env: set VETOCORE_TOKEN to the VPS's api.token (plugins/VetoCore/config.yml). Everything else stays.
docker compose up -d --build && docker compose logs -f
```

Then in VetoCore's config set `bot.url: 'http://127.0.0.1:3000/events'` (match `EVENTS_PORT`), `sudo systemctl restart vetosmp`,
and run `/setup` once in Discord.

## 6. DNS (J, 2 min)

Cloudflare → vetosmp.net → DNS:
- `play` → **A** → `<VPS IP>`, proxy **off (grey cloud)**. Minecraft can't go through the orange cloud.

Check from your laptop: `nslookup play.vetosmp.net` shows the VPS IP. Takes a few minutes.

## 7. Backups to the Pi (C)

1. `bash ~/vetosmp-repo/infra/backup/setup-vps.sh jado@<Pi's Tailscale name>`. The first run prints one line. Add it to
   the Pi's `~/.ssh/authorized_keys` (that key can only move files, not log in), then run the same command again. It makes
   the password and the repo, runs the first backup, turns on the nightly job (05:00 Amman) and does a **test restore**.
2. Optional in `~/.veto-backup.env`: `BACKUP_WEBHOOK=` (a Discord webhook for failures).
3. Off-site copy: add `OFFSITE_REPOSITORY`, `AWS_ACCESS_KEY_ID` and `AWS_SECRET_ACCESS_KEY` (Backblaze B2, see the header of
   `backup.sh`) and run `infra/backup/offsite-setup.sh` once.
4. **J** copies `~/.restic-pass` into your password manager. Without it the backups can't be opened.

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
