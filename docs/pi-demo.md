# Demo server + bot on the Raspberry Pi 5

The demo runs at home on the Pi until launch. Everything is set up the same way the real server will be, so at release we only move it to a bigger machine.

```
 Discord  ◄──── internet ────►  Pi 5 at home
                                 ├─ Minecraft (Purpur + VetoCore)   port 25565, home Wi-Fi only
                                 │     └─ VetoCore API  127.0.0.1:8765  (never open this)
                                 └─ Veto bot (Docker)
                                       └─ events in     127.0.0.1:3000  (never open this)
```

The bot only makes **outgoing** connections to Discord, so no router changes are needed for it. The bot and the plugin talk over `127.0.0.1` with a shared secret, so nobody outside the Pi can reach either API.

You need: Pi 5 with **64-bit** Raspberry Pi OS, an SSH session (`ssh <user>@<pi-ip>` from Windows Terminal), and about 30 minutes.

## 1. Minecraft server (about 15 min)

```bash
git clone https://github.com/DrizeFrize0/veto-smp ~/vetosmp-repo
bash ~/vetosmp-repo/infra/setup/install.sh
```

It detects the Pi, installs Java and Purpur, and puts the server in `~/vetosmp` as the `vetosmp` service. Friends on your Wi-Fi join with the Pi's IP (`hostname -I`). See `infra/server/pi-network.md` for remote testers later.

Install the newest VetoCore jar (GitHub → Actions → VetoCore → latest run on main → Artifacts) into `~/vetosmp/plugins/`, then `sudo systemctl restart vetosmp`.

## 2. Docker (2 min, once)

```bash
docker --version || sudo apt install -y docker.io docker-compose-v2
sudo usermod -aG docker "$USER"   # then log out and back in once
```

## 3. The bot (10 min)

1. Do **One-time Discord setup** steps 1-6 in `bot/README.md` (make the bot app, Administrator, drag its role to the top).
2. On the Pi:
   ```bash
   cd ~/vetosmp-repo/bot
   cp .env.example .env
   grep token: ~/vetosmp/plugins/VetoCore/config.yml   # this is VETOCORE_TOKEN
   nano .env    # paste DISCORD_TOKEN, DISCORD_CLIENT_ID, DISCORD_GUILD_ID, VETOCORE_TOKEN. Ctrl+O, Enter, Ctrl+X
   docker compose up -d --build     # first build on the Pi takes ~3 min
   docker compose logs -f           # wait for "Slash commands registered", then Ctrl+C
   ```
3. Tell VetoCore where the bot is: in `~/vetosmp/plugins/VetoCore/config.yml` set
   ```yaml
   bot:
     url: 'http://127.0.0.1:3000/events'
   ```
   then `sudo systemctl restart vetosmp`.
4. In Discord, type **/setup**. In about a minute every channel, role and panel exists.
5. Optional, for smarter moderation: add `ANTHROPIC_API_KEY=sk-ant-...` to `.env` (see "AI" in `bot/README.md`), then `docker compose up -d`.

## 4. Check it works (5 min)

| Do this | You should see |
| --- | --- |
| Look at 📊・server-status | 🟢 online, 0/50 |
| Join the server, type in chat | Your message in 🎮・mc-chat |
| `/link` in game, press **Link account** in 🔗・link-account, paste the code | ✅ Linked, you get the Linked role |
| Type in 🎮・mc-chat | `[Discord] you: …` in game |
| `/mayor admin draw` in game | A new rule in 🏛・town-hall, ping for Town Ping. `/mayor admin appoint Nulyx` makes you mayor so you can try `/veto` |
| `/stats` in 🤖・bot-commands | Your stats (they can take ~5 min to appear the first time) |
| Post `discord.gg/test123` in 💬・general from a non-staff account | Deleted, notice shown, log in 🔨・mod-log |
| Press **Report a player** in 🎫・support | A private `report-0001` channel |
| `/automod status` | What's on and AI calls today |
| `sudo systemctl stop vetosmp`, wait 3 min | Status goes 🔴, Staff get pinged in 📋・staff-log |

## Updating

```bash
cd ~/vetosmp-repo && git pull
cd bot && docker compose up -d --build
```

If `layout.ts` changed, run **/setup** again in Discord.

## When something's wrong

| Problem | Fix |
| --- | --- |
| Bot exits with `Bad .env:` | It lists exactly which line is wrong. Fix `.env`, run `docker compose up -d` |
| `/setup` says it needs Administrator | Server Settings → Roles → Veto → Administrator on |
| `/setup` warns a role is above the bot | Drag the Veto bot role to the very top of the role list, run `/setup` again |
| Everything says "server is offline" | Is Minecraft running? `sudo systemctl status vetosmp`. Same token in both files? |
| Game chat doesn't reach Discord | `bot.url` in VetoCore's config.yml, then restart the server |
| No welcome messages | Developer Portal → Bot → turn on **Server Members Intent** |
