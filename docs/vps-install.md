# Real server install: OVH VPS-3

jado does Part 1 in one sitting (about 25 minutes), then three short jobs in Part 2. Claude does the rest.
**J** = jado. **C** = Claude (over Remote Control on the VPS).

# Part 1: jado, in one sitting

## 1. Buy it (10 min)

OVH → VPS → **VPS-3** (6 vCore, 12 GB) · **Ubuntu 24.04** · **Frankfurt**. Leave OVH's "Network Firewall" **off**.
When the email arrives, send Claude the **IPv4 address**.

Meanwhile, download the newest **Vulcan** jar from your [SpigotMC purchases](https://www.spigotmc.org/resources/83626/) into Downloads.

## 2. From your laptop (5 min)

PowerShell. Put the real IP in the first line, then paste line by line:

```powershell
$IP = "1.2.3.4"
ssh ubuntu@$IP
```

Type the password from the email. If it makes you pick a new one, do it. Then type `exit` and paste the rest:

```powershell
if (!(Test-Path ~\.ssh\id_ed25519.pub)) { ssh-keygen -t ed25519 }
Get-Content ~\.ssh\id_ed25519.pub | ssh "ubuntu@$IP" "mkdir -p ~/.ssh && cat >> ~/.ssh/authorized_keys"
$jar = (Get-ChildItem ~\Downloads\Vulcan*.jar | Sort-Object LastWriteTime | Select-Object -Last 1).FullName
scp $jar "ubuntu@${IP}:"
ssh "ubuntu@$IP"
```

The last line should log you in **without** the server password. (If you gave `ssh-keygen` a passphrase, it asks for that.)

## 3. On the server (10 min)

```bash
curl -fsSL https://raw.githubusercontent.com/DrizeFrize0/veto-smp/main/infra/setup/vps-bootstrap.sh -o bootstrap.sh && bash bootstrap.sh
```

At the end it prints a Tailscale link: open it and approve the server. Then one at a time:

```bash
cd ~/vetosmp-repo && tmux new -s rc
claude                   # log in, say yes to trusting the folder, then type /exit
claude remote-control    # leave it running: Ctrl+B, then D
```

Tell Claude "Remote Control is on".

## 4. DNS (2 min)

Cloudflare → vetosmp.net → DNS → add: type **A**, name `play`, address `<IP>`, proxy **off (grey cloud)**.

# Part 2: jado, when Claude says so

1. **SSH check** (1 min): open a second PowerShell, `ssh ubuntu@<IP>`. Tell Claude if it works. Keep the first window open.
2. **Join first** (5 min): join `play.vetosmp.net`, register, then `/2fa add`. Nobody else gets the address before this.
3. **Hub** (5 min, the next day after the pregen): Claude sends you the commands to paste in game.

Also copy the password Claude points you to (`~/.restic-pass`) into your password manager. Without it the backups can't be opened.

# Part 3: Claude

## 5. Install (20 min)

1. `bash ~/vetosmp-repo/infra/setup/install.sh` (Java 25, Purpur 26.3, all auto-download plugins, systemd, firewall)
2. `mv ~/Vulcan*.jar ~/vetosmp/plugins/` (jado uploaded it in step 2)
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

## 6. World + pregen (overnight)

1. `console.sh "chunky start"`. On 6 cores this takes roughly 6-10 hours, so start it before bed. It carries on by itself after
   a restart. Progress: `console.sh "chunky progress"`. (The border is already set by first-start.sh.)
2. Hub: the Frost Vault, `docs/hub-move.md` from step 2 (after pregen, so the paste isn't fighting chunk generation)

## 7. Bot moves from the Pi (15 min, Discord stays the same)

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

## 8. Check the DNS

`getent hosts play.vetosmp.net` on the VPS shows the VPS IP. If not: step 4 (`play` has to be grey cloud, Minecraft can't
go through the orange one).

## 9. Backups to the Pi

1. `bash ~/vetosmp-repo/infra/backup/setup-vps.sh jado@<Pi's Tailscale name>`. The first run prints one line. Add it to
   the Pi's `~/.ssh/authorized_keys` (that key can only move files, not log in), then run the same command again. It makes
   the password and the repo, runs the first backup, turns on the nightly job (05:00 Amman) and does a **test restore**.
2. Optional in `~/.veto-backup.env`: `BACKUP_WEBHOOK=` (a Discord webhook for failures).
3. Off-site copy: add `OFFSITE_REPOSITORY`, `AWS_ACCESS_KEY_ID` and `AWS_SECRET_ACCESS_KEY` (Backblaze B2, see the header of
   `backup.sh`) and run `infra/backup/offsite-setup.sh` once.
4. **J** copies `~/.restic-pass` into your password manager. Without it the backups can't be opened.

## 10. Ready check

```bash
python3 ~/vetosmp-repo/infra/setup/preflight.py ~/vetosmp
```

0 FAIL = ready for beta. On launch morning the same with `--launch`.

## Updating plugins later

Stop the server, run install.sh again, start it: `sudo systemctl stop vetosmp && bash ~/vetosmp-repo/infra/setup/install.sh && sudo systemctl start vetosmp`.
It fetches newer releases and moves each old jar to `~/vetosmp/old-plugins/`. To go back, swap the jars.

## If something goes wrong

- Server won't start: `journalctl -u vetosmp -n 100`
- Out of disk: `du -sh ~/vetosmp/* | sort -h`. Logs and old backups first.
- Can't connect: `sudo ss -tlnp | grep 25565` (listening?), `sudo iptables -S INPUT` (25565 allowed?), then OVH's Network Firewall (should be off), then DNS.
- Lag: `/spark profiler start`, play 5 minutes, `/spark profiler stop`, send Claude the link.
