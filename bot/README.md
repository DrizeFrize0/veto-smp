# Veto bot

The Veto SMP Discord bot. TypeScript + discord.js v14, runs in Docker on the same machine as the Minecraft server (the Pi for the demo).

## What it does (v0.2)

| Feature | How it works |
| --- | --- |
| **/setup** (admin) | Builds the whole Discord server from `src/setup/layout.ts`: 9 roles with brand colours, 6 categories, 23 channels, every permission, and the info panels. Finds and reuses what's already there (even old names like `mc-chat`), so it's safe to run again any time. `/setup preview:true` only shows what would change. |
| Chat bridge | Game chat, joins, leaves and deaths show in 🎮・mc-chat. Linked players can type there and it shows in game as `[Discord] name: message`. Nobody can ping through it. |
| Linking | Button in 🔗・link-account (or `/link <code>`). Gives the **Linked** role, plus **Founder** if they're a founder in game. `/unlink` or the Unlink button removes it. |
| `/stats [player] [user]` | Playtime, deaths, mob kills, player kills, blocks mined, distance. Empty = you. |
| `/top <stat>` | Top 10 leaderboard for any of those. |
| Veto Vote | When staff run `/veto start` in game, a vote with one button per option appears in 🗳・veto-vote and pings **Vote Ping**. Linked players vote from Discord or in game, the bars update live, results show when it ends. |
| Live status | 📊・server-status always shows online/offline, players and the address, updated every minute. Bot status says "Playing 3/50 on Veto SMP". |
| Down alerts | If the server doesn't answer for 3 minutes, Staff get pinged in 📋・staff-log, and told again when it's back. |
| Welcome | New members get the **Member** role and a hello in 💬・general. |
| Ping roles | Buttons in 🎭・roles toggle Events Ping, Vote Ping and Dev-log Ping. |
| Tickets | 🎫・support has **Get help** and **Appeal** buttons. Each opens a form, then a private channel for that player and Staff. `/close` saves a transcript to 📋・staff-log. |
| Moderation (staff) | `/warn`, `/kick`, `/tempban`, `/ban`, `/unban` run the punishment in game through VetoCore and log it in 🔨・mod-log. `/ban discord:true` also bans their linked Discord. |

## The layout

Brand colours from `brand/BRAND-KIT.txt`. Change anything in `src/setup/layout.ts`, redeploy, run `/setup` again.

| Category | Channels | Who can post |
| --- | --- | --- |
| ▬ ❄ START HERE ▬ | 👋・welcome, 📜・rules, ❓・how-to-join, 🔗・link-account, 🎭・roles | Staff (bot panels) |
| ▬ 📣 NEWS ▬ | 📣・announcements, 🛠・dev-log, 🎉・events, 🗳・veto-vote, 📊・server-status | Staff |
| ▬ 💬 COMMUNITY ▬ | 💬・general, 🎮・mc-chat (linked only), 🛡・clans, 💰・trading, 📸・screenshots, 🤖・bot-commands | Everyone |
| ▬ 🔊 VOICE ▬ | 🔊 Hangout, 🎮 Gaming | Everyone |
| ▬ 🎫 SUPPORT ▬ | 🎫・support + private ticket channels | Staff |
| ▬ 🛡 STAFF ▬ | 🛡・staff-chat, 📋・staff-log, 🔨・mod-log | Staff only, hidden |

Roles, top to bottom: **Owner** `#FF5C7A`, **Staff** `#4FC3F7`, **Founder** `#FFD54F`, (Server Booster `#F47FFF`, made by Discord), **Clan Leader** `#FFA24C`, **Member** `#7EE2A8`, **Linked**, and the three ping roles.

The Discord is open to everyone. Linking is the perk: it unlocks talking in mc-chat, voting from Discord and your own /stats.

> `/setup` **resets permissions** on every channel in the layout to what's written in `layout.ts`. Make permission changes in the file, not by hand, or the next `/setup` undoes them. Channels that aren't in the layout are never touched.

## One-time Discord setup

1. https://discord.com/developers/applications → **New Application**, name it "Veto".
2. **Bot** tab: **Reset Token**, copy it into `.env` as `DISCORD_TOKEN`. Turn on **Server Members Intent** and **Message Content Intent**.
3. **General Information**: copy the Application ID into `DISCORD_CLIENT_ID`.
4. **OAuth2 → URL Generator**: tick `bot` and `applications.commands`, then under bot permissions tick **Administrator**. Open the URL and add the bot to the Veto server. (Administrator because /setup creates roles and sets permissions; it can only hand out permissions it has itself.)
5. Discord: **Server Settings → Roles**, drag the **Veto** bot role to the **top** of the list, above Owner. The bot can only manage roles below its own.
6. Turn on Developer Mode (User Settings → Advanced), right-click the server icon → **Copy Server ID** into `DISCORD_GUILD_ID`.
7. Start the bot (below), then type **/setup** in any channel. Done.

## Run it

```bash
cp .env.example .env        # fill it in
docker compose up -d --build
docker compose logs -f      # should say "Logged in" and "Slash commands registered"
```

Then in VetoCore's `config.yml` set `bot.url: 'http://127.0.0.1:3000/events'` and restart the server. Full Pi walkthrough: `docs/pi-demo.md`.

Update after a new merge: `git pull && docker compose up -d --build`.

## Develop

```bash
npm install
npm test          # 53 tests
npm run dev       # runs with auto-reload (needs a filled .env)
```

## Code map

| File | Job |
| --- | --- |
| `src/index.ts` | Starts the bot, routes commands, buttons, forms and game events |
| `src/config.ts` | Reads `.env` and lists every mistake at once |
| `src/context.ts` | The shared `ctx` (config, API, saved IDs, Discord client) and posting helpers |
| `src/brand.ts` | Brand colours and the server address |
| `src/setup/layout.ts` | **The Discord server as data.** Roles, categories, channels, who can post |
| `src/setup/plan.ts` | Works out what to create, rename or move, and the permission rules. Pure, tested |
| `src/setup/apply.ts` | Does the plan on the real server |
| `src/setup/panels.ts` | The fixed messages (welcome, rules, how to join, link, roles, support) |
| `src/setup/state.ts` | Saves channel, role and message IDs in `data/state.json` |
| `src/features/stats.ts` | `/stats` and `/top` |
| `src/features/vote.ts` | Veto Vote message and buttons |
| `src/features/status.ts` | Live status message, bot status line, down alerts |
| `src/features/welcome.ts` | Member role, hello message, ping-role buttons |
| `src/features/moderation.ts` | `/warn /kick /tempban /ban /unban` |
| `src/commands/` | Slash command list, `/link`, `/unlink`, `/online` |
| `src/tickets.ts` | Help and appeal tickets |
| `src/vetocore.ts` | Talks to the VetoCore plugin API |
| `src/events-server.ts` | Receives events from VetoCore (token protected, localhost only) |
| `src/format.ts` | Turns game events into Discord messages and back, escaping markdown and pings |
