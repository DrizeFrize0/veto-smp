# Veto bot

The Veto SMP Discord bot. TypeScript + discord.js v14, runs in Docker on the same machine as the Minecraft server (the Pi for the demo).

## What it does (v0.5)

| Feature | How it works |
| --- | --- |
| **/setup** (admin) | Builds the whole Discord server from `src/setup/layout.ts`: 9 roles with brand colours, 7 categories, 26 channels, every permission, and the info panels. Finds and reuses what's already there (even old names like `mc-chat`), so it's safe to run again any time. Shows live progress, only sends real differences, and carries on when one step fails: the reply lists what didn't work, and running it again finishes just that. `/setup preview:true` only shows what would change. |
| Verify gate | New members only see ✅・verify. They press **Verify** and answer a quick sum (3 wrong = wait 5 min), then get **Member**, which unlocks every other channel and hides #verify. Accounts under 7 days old are flagged in 🧾・server-log as possible alts. The welcome card and DM come after verifying. People already in the server get Member automatically on the first /setup, so they don't have to verify. |
| **/cleanup** (admin) | After /setup, lists old channels and roles that aren't in the new layout. **Archive** moves the channels into a hidden 📦 Archive category (staff can read, nothing lost, old roles untouched, emptied old categories removed). **Delete** removes the channels and roles for good after a second confirm. Never touches ticket channels, threads, or Discord's required rules/updates channels. |
| Chat bridge | Game chat shows in 🎮・mc-chat with each player's name and skin head. Joins, leaves, deaths, advancements and votes are small coloured cards. Linked players can type there and it shows in game as `[Discord] name: message`. Nobody can ping through it. |
| Showing items | `[item]`, `[inv]` or `[ender]` in game chat posts a picture of it, drawn by the bot from Minecraft's own textures. It downloads those from Mojang once (`MINECRAFT_VERSION` in `.env`); without them the card lists the items as text. |
| Discord in game | Messages from mc-chat show in game as `[Discord \| Owner] name to someone » message`, with the role's colour and clickable links and files. |
| Linking | Button in 🔗・link-account (or `/link <code>`). Gives the **Linked** role, plus **Founder** if they're a founder in game. `/unlink` or the Unlink button removes it. |
| `/stats [player] [user]` | Playtime, deaths, mob kills, player kills, blocks mined, distance. Empty = you. |
| `/top <stat>` | Top 10 leaderboard for any of those. |
| Town Hall | A live panel in 🏛・town-hall: the mayor, vetoes left, the election, this month's rules and rule ideas. Linked players run, sign, vote, suggest rules and recall with buttons; the mayor vetoes with a button. New rules, vetoes, elections and recalls are posted there and ping **Town Ping**. Rule ideas go to 📋・staff-log with Approve/Reject buttons. |
| Live status | 📊・server-status always shows online/offline, players and the address, updated every minute. Bot status says "Playing 3/50 on Veto SMP". |
| Down alerts | If the server doesn't answer for 3 minutes, Staff get pinged in 📋・staff-log, and told again when it's back. |
| Welcome | After verifying, new members get a welcome card in 💬・general with buttons to the rules, how-to-join and link channels. Optional welcome DM and goodbye message. Admins edit them with `/welcome message|dm|goodbye <text>` (use `{user}` `{name}` `{count}` `{server}`), and `/welcome test` previews. |
| Prefix commands | Every command also works typed: `!ban @user 7d griefing`, `!kick`, `!purge 20`, `!rank`, `!help`… Quotes keep words together. `.` works the same (`.help`, `.rank`). `/prefix` changes the main prefix; `.` always stays on. `!help` lists what you can use. |
| Levels | 15-25 XP per message (once a minute, so spam doesn't help). Level-ups are announced in 🤖・bot-commands. `/rank`, `/levels` (top 10). |
| Giveaways | `/giveaway start prize:… duration:1d winners:1` posts an Enter button. Ends by itself, `/giveaway end` ends early, `/giveaway reroll` picks again. |
| Fun and info | `/poll` (real Discord poll), `/afk` (tells people who ping you, cleared when you talk), `/userinfo`, `/serverinfo`, `/avatar`, `/ping`, `/help`. |
| **/socials** (admin) | `set` puts a TikTok, YouTube, Instagram, X or Twitch link in ℹ・about-us, `remove` takes it down. Updates at once, no redeploy. |
| **/staff** (admin) | `set` gives a rank and the Staff role in one step and swaps out the old rank, `remove` takes someone off the team, `list` shows everyone by rank plus role mistakes. Admins manage up to Sr. Moderator and the media team; only the owner can touch Head Manager, Admin and Developer. Logged in 📋・staff-log, and the game rank follows for linked players. |
| Ping roles | Buttons in 🎭・roles toggle Events Ping, Vote Ping and Dev-log Ping. |
| Tickets | 🎫・support has **Get help**, **Report a player**, **Report a bug** and **Appeal** buttons. Each opens a short form, then a private numbered channel (`report-0012`) in the hidden TICKETS category. Staff press **Claim**, use `/ticket add|remove @user`, and close with the button or `/close reason`. The transcript (plus an AI summary) goes to 🗂・ticket-logs and the player gets a copy by DM. Tickets quiet for 2 days get a warning, then close after 1 more day. Max 3 open per player. |
| Automod | Free rule checks on every message in the community channels: invite links to other servers, 5+ pings, spam (6 messages in 8s), the same message 3 times, CAPS, and blocked words (with leetspeak, `n00b` = `noob`). The message is deleted, the player gets a 10-second notice, staff get a log in 🔨・mod-log. Staff are never checked. |
| AI moderation | Optional, needs `ANTHROPIC_API_KEY`. Claude Haiku 5.5 reads each message that passes the rules (about $0.00008 each). Clear rule-breaking (slurs, threats, doxxing, scams) gets double-checked by Claude Opus 5.5 before anything is deleted, so jokes and game trash talk are safe. Borderline stuff is only flagged in mod-log with **Delete + warn / Timeout 1h / It's fine** buttons. Hard daily cap (`AI_DAILY_LIMIT`). |
| Warnings | Automod, AI and `/warn` warnings add up: 3 in 24h = 10 min timeout, 5 = 1 hour, 7 = 1 day. `/history @user`, `/clearwarnings @user`. Forgotten after 30 days. |
| Discord moderation | `/ban` (optional `duration:7d` for a temp ban, auto-unbanned, and `delete_days`), `/unban`, `/kick`, `/softban` (ban + unban = kick that deletes their last day of messages), `/timeout`, `/untimeout`, `/warn`. The bot DMs them first, refuses to touch staff or anyone above you, and logs everything in 🔨・mod-log. |
| Discord staff tools | `/purge`, `/say`, `/slowmode`, `/lock`, `/unlock`, `/announce` (form + optional ping), `/automod status|toggle|ai|addword|removeword`. |
| Server log | 🧾・server-log shows deleted and edited messages, joins (with account age, new accounts flagged) and leaves. |
| Changelog | Every 15 min the bot checks for newly merged pull requests and posts them in 🧰・dev-changelog (staff and developers only). **Tell players** on a post opens a form, pre-filled from the PR's `## For players` section (or drafted by Claude if AI is on), and sends plain text to 📝・changelog. Players only ever see what staff send there. `/changelog` posts one by hand. Label a PR `no-changelog` to skip it. |
| Suggestions | Every message in 💡・suggestions gets 👍 👎 and its own discussion thread. |
| Game moderation (staff) | `/mc warn|kick|tempban|ban|unban` run the punishment in game through VetoCore and log it in 🔨・mod-log. `/mc ban discord:true` also bans their linked Discord. |

## The layout

Brand colours from `brand/BRAND-KIT.txt`. Change anything in `src/setup/layout.ts`, redeploy, run `/setup` again.

| Category | Channels | Who can post |
| --- | --- | --- |
| ▬ ❄ START HERE ▬ | 👋・welcome, ℹ・about-us, 📜・rules, ❓・how-to-join, 🔗・link-account, 🎭・roles | Staff (bot panels) |
| ▬ 📣 NEWS ▬ | 📣・announcements, 🛠・dev-log, 🎉・events, 📝・changelog, 🏛・town-hall, 📊・server-status | Staff. Media team too in events, dev-log and (not the Jr.) announcements |
| ▬ 💬 COMMUNITY ▬ | 💬・general, 🎮・mc-chat (linked only), 💡・suggestions, 🛡・clans, 💰・trading, 📸・screenshots, 🤖・bot-commands | Everyone |
| ▬ 🔊 VOICE ▬ | 🔊 Hangout, 🎮 Gaming | Everyone |
| ▬ 🎫 SUPPORT ▬ | 🎫・support (ticket buttons) | Staff |
| ▬ 🎟 TICKETS ▬ | private ticket channels, made by the bot | Hidden; each player sees only their own |
| ▬ 🛡 STAFF ▬ | 🛡・staff-chat, 🧰・dev-changelog, 📋・staff-log, 🔨・mod-log, 🧾・server-log, 🗂・ticket-logs | Staff only, hidden |

Roles and their colours are in `src/setup/layout.ts` (staff ladder, tags, playtime ranks, Member, Linked, pings). `test/theme.test.ts` fails if a colour is hard to read on Discord's dark theme or too close to another one. Server Booster is made by Discord; /setup only recolours it.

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

## AI (optional)

1. Make a key at https://console.anthropic.com → **API keys** (add a few dollars of credit and set a monthly spend limit there too, as a second safety net).
2. On the Pi, put it in `.env` as `ANTHROPIC_API_KEY=sk-ant-...`. Never paste it anywhere else.
3. `docker compose up -d`. The log says `AI moderation on`.

Cost: Haiku 5.5 is $0.10 per million input tokens, so a busy day of 1,000 messages is under 10 cents. Opus 5.5 only runs for double-checks (max 1 per 50 Haiku calls a day), ticket summaries and changelogs. `/automod status` shows today's usage. Without a key, everything except the AI parts still works.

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
npm test          # 67 tests
npm run dev       # runs with auto-reload (needs a filled .env)
```

## Code map

| File | Job |
| --- | --- |
| `src/index.ts` | Starts the bot, routes commands, buttons, forms and game events |
| `src/config.ts` | Reads `.env` and lists every mistake at once |
| `src/context.ts` | The shared `ctx` (config, API, saved IDs, Discord client) and posting helpers |
| `src/brand.ts` | Brand colours, embed styles, panel banners and the server address |
| `src/setup/layout.ts` | **The Discord server as data.** Roles, categories, channels, who can post |
| `src/setup/plan.ts` | Works out what to create, rename or move, and the permission rules. Pure, tested |
| `src/setup/apply.ts` | Does the plan on the real server |
| `src/setup/panels.ts` | The fixed messages (welcome, rules, how to join, link, roles, support) |
| `src/features/verify.ts` | Verify button, captcha, alt flag, existing members skip it |
| `src/setup/cleanup.ts` | `/cleanup`: find leftovers (pure, tested), archive or delete |
| `src/setup/state.ts` | Saves channel, role and message IDs in `data/state.json` |
| `src/features/stats.ts` | `/stats` and `/top` |
| `src/features/town.ts` | Town hall panel: mayor, election, laws, rule ideas, recall (replaces the old Veto Vote) |
| `src/features/status.ts` | Live status message, bot status line, down alerts |
| `src/features/welcome.ts` | Member role, welcome card, DM, goodbye, ping-role buttons |
| `src/features/moderation.ts` | `/mc warn|kick|tempban|ban|unban` (in game) |
| `src/features/discordmod.ts` | Discord ban, tempban, unban, kick, softban, timeout, warn |
| `src/prefix.ts` | `!` text commands (parser is pure and tested) |
| `src/features/pictures.ts`, `src/render/*` | Cards for `[item]`, `[inv]`, `[ender]`, and the code that draws them |
| `src/features/mcchat.ts` | How game chat and events look in mc-chat (webhook with player heads, cards) |
| `src/features/everyone.ts` | `/help /ping /rank /levels /userinfo /serverinfo /avatar /afk /poll /welcome /prefix` |
| `src/features/levels.ts` | XP and levels |
| `src/features/giveaways.ts` | Giveaways |
| `src/features/utility.ts` | Info embeds, polls, AFK |
| `src/ai.ts` | Claude calls: moderation, ticket summaries, changelogs, daily cap |
| `src/features/automod.ts` | Rule checks, AI flags, review buttons |
| `src/features/warnings.ts` | Discord warnings and auto timeouts |
| `src/features/staff.ts` | `/purge /say /slowmode /lock /announce /history /giveaway /automod` (calls discordmod for bans etc.) |
| `src/features/about.ts` | The about-us panel and `/socials` |
| `src/features/staffranks.ts` | `/staff set`, `remove`, `list` (rules are pure, tested) |
| `src/features/logs.ts` | Server log (deletes, edits, joins, leaves) |
| `src/features/changelog.ts` | Merged PRs → 🧰・dev-changelog, Tell players → 📝・changelog |
| `src/features/suggestions.ts` | Reactions + threads in 💡・suggestions |
| `src/commands/` | Slash command list, `/link`, `/unlink`, `/online` |
| `src/tickets.ts` | Tickets: 4 types, claim, add/remove, transcripts, auto-close |
| `src/vetocore.ts` | Talks to the VetoCore plugin API |
| `src/events-server.ts` | Receives events from VetoCore (token protected, localhost only) |
| `src/format.ts` | Turns game events into Discord messages and back, escaping markdown and pings |
