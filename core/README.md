# VetoCore

The custom plugin for Veto SMP. Runs on Purpur/Paper 1.21+, Java 21.

## What it does (v0.6)

| Feature | How |
| --- | --- |
| Discord linking | `/link` gives a 6-digit code (5 min). The player pastes it into the bot's `/link` in Discord. `/unlink` removes it. One Minecraft account per Discord account. |
| Bot API | Small HTTP API on `127.0.0.1:8765` that the Discord bot calls. Token protected. |
| Chat bridge (game to Discord) | Chat, joins, leaves, deaths and advancements are POSTed to `bot.url`. |
| Chat bridge (Discord to game) | The bot POSTs to `/api/chat`, shown as `[Discord \| Role] name » message` with clickable links and files. |
| Show items in chat | `[item]`, `[inv]`, `[ender]` (or `[i]`, `[ec]`): hover or click to look, nothing can be taken. `share.cooldown-seconds`. Saying someone's name turns it gold for them, with a soft sound. |
| Seasons | `/season` shows the season and days until reset. |
| Mayor + monthly rules | The heart of Veto (`town:` in config.yml). Every month: nominations days 22-25 (`/mayor run <slogan>`, 5 signatures with `/mayor sign`), voting 26-end (`/mayor vote`), winner takes office on the 1st (max 2 terms in a row). A new rule on the 1st, 8th, 15th and 22nd: goes live 48h later unless the mayor vetoes it (`/veto`, 2 a month); all rules end with the month. Players suggest rules (`/laws suggest`), staff approve, the top-voted idea becomes rule 2. `/recall sign`: 10 signatures open a 48h vote, 60% yes removes the mayor (runner-up takes over). Mayor perks: $1,000/day, `/mayor tax 0-5` (extra /ah tax paid to them), `announce`, `weather`, `time`, `mansion`, gold [Mayor] tag. 20 built-in rule effects (`town/RuleEffects.java`). Saved in `town.json`. Staff: `/mayor admin`. |
| Bot features | Stats, leaderboards, voting from Discord and punishments from Discord, all through the API below. |
| Founder tag | Everyone who joins before `founder.until` (default 16 Jan 2027) gets the commands in `founder.commands` run once, which adds them to the LuckPerms `founder` group. Stored in `founders.db`, so it carries over every season. |
| PvP toggle + combat tag | `/pvp on\|off`. New players start OFF; a hit only lands if both have PvP on (melee, arrows, potions, TNT, pets, lava/fire nearby). Turning it off has a 5 min cooldown. A hit tags both players for 15 s: no `/pvp off`, no `/home /spawn /tpa...`, and logging out kills you. Mods: `/pvp off Name`. Saved in `pvp.db`. PlaceholderAPI: `%vetocore_pvp%`, `%vetocore_combat%`. |
| Anti-VPN + alt alerts | Blocks VPN/proxy joins via proxycheck.io (fails open). Staff with `vetocore.alerts` see who shares an IP with whom (banned ones flagged) in chat and Discord #staff-log. `/alts Name`. IPs are stored only as salted hashes (`guard.db`). |
| Warnings | `/warn Name reason`, `/warnings [Name]`, `/unwarn id`. Last 30 days count; 3 = 1 day tempban, 5 = 7 days (config `warn.escalation`). Offline players see it on next join. Posted to Discord #mod-log. Saved in `warns.db`. |
| World setup | `/vetosetup world` runs `setup.world-commands` around the world spawn: border, Nether border, gamerules, Chunky area. |
| Weekly events | Rotation in `events.rotation`, Saturdays 7 PM Amman. Discord #events the day before (Events Ping), in game 1 h and 10 min before, title + Discord ping at the start. `/event`, `/event list`. |
| Anti-cheat bridge | Vulcan runs `vetoac alert/punish` (set up by `infra/setup/configure.py`). Alerts are throttled per player + check and sent to the bot's #anticheat. `anticheat.punish: false` = alert-only. |
| Backup-safe saving | `POST /api/save {"mode":"pause"/"resume"}`: `backup.sh` flushes worlds and pauses autosave while restic runs. |
| Extra homes | `/buyhome`: one more home than your rank gives, $5k then double each time, up to 5 (`extra-homes`). Gives `essentials.sethome.multiple.vh<total>` (tiers added by configure.py). Season-only (`homes.db`). |
| Spawn houses | `/house`: rent a house at spawn by the week ($1,500 low floor, $2,500 high, `houses:` in config.yml), build inside it, `trust`/`ban` players, pick a `type` for the board (shop, clan office, campaign HQ, games room, gallery, lounge), `pay` ahead, `unrent`. Where they are: `houses.yml` (spawn generator, copied by configure.py). VetoCore makes two WorldGuard regions per house (`house-<id>`, `house-<id>-door`) above `spawn`. Rent comes out of the balance by itself, 15% goes to the mayor, and after 3 unpaid days the house empties. Whatever the renter put inside goes to `/house collect` and the room goes back to a snapshot taken when they moved in. Pasting the hub again skips rented rooms. Staff (`vetocore.house.admin`): `/house rentals`, `evict`, `reset`, `tp`. Season-only (`houses.db`). |
| Cosmetics | `/cosmetics`: trails, name colours, chat tags (LuckPerms meta at priority 200) and hats (pack items worn on the head). Click twice to buy. Kept across seasons (`cosmetics.db`). |
| End lock | End portals do nothing until an admin runs `/endgate open` (title, sound, Discord @everyone). `/endgate close` locks it again. |

## Build

```bash
cd core
./gradlew build
# jar: core/build/libs/VetoCore-0.4.0.jar
```

Every push also builds the jar on GitHub Actions. Merges to `main` publish it as `VetoCore.jar` in the [`vetocore-latest` release](https://github.com/DrizeFrize0/veto-smp/releases/tag/vetocore-latest), which `install.sh` downloads.

## Install

1. Drop the jar in `plugins/` and start the server once.
2. Open `plugins/VetoCore/config.yml`. A random `api.token` was generated. Copy it into the bot's `.env` as `VETOCORE_TOKEN`.
3. Set `bot.url` once the bot is running, then restart.
4. **Never** open port 8765 in the firewall. The bot reaches it from the same machine.

## Bot API

Every request needs `Authorization: Bearer <api.token>`.

| Method and path | Body / query | Response |
| --- | --- | --- |
| `GET /api/health` | | `{"ok":true}` |
| `GET /api/players` | | `{"online":3,"max":50,"players":[{"name","uuid"}]}` |
| `GET /api/link` | `?discordId=…` or `?uuid=…` | link, or 404 `not_linked` |
| `POST /api/link` | `{"code":"123456","discordId":"…"}` | 200 link, 404 `invalid_code`, 409 `discord_taken` |
| `DELETE /api/link` | `?discordId=…` | 200 removed link, or 404 |
| `POST /api/chat` | `{"author":"name","message":"hi"}`, optional `role`, `color`, `replyTo`, `discordId`, `files` | 204 |
| `GET /api/stats` | `?name=…`, `?uuid=…` or `?discordId=…` | `{"name","uuid","founder","stats":{"playtime","deaths","kills","pvp","mined","walked"}}`, or 404 |
| `GET /api/top` | `?stat=playtime&limit=10` (stat: playtime, deaths, kills, pvp, mined, walked) | `{"stat","entries":[{"name","uuid","value"}]}` |
| `GET /api/vote` | | `{"open":false}` or `{"open":true,"options","tally","votes"}` |
| `POST /api/vote` | `{"discordId":"…","option":2}` | 200 vote + `option`, `previous`; 404 `not_linked`; 409 `no_vote`; 400 `invalid_option` |
| `POST /api/punish` | `{"action":"tempban","player":"Steve","duration":"7d","reason":"…","staff":"jado"}` | 200 `{"command"}`; 400 `invalid_player`, `invalid_duration`, `action_disabled`; 502 `command_failed` |

Stats come from Minecraft's own `world/stats/<uuid>.json` files, read off the main thread. Minecraft saves them every few minutes, so they can lag a little. Playtime is in minutes, walked in km. Leaderboards are cached for 2 minutes.

Punishments run the console commands in `punish.commands` (VetoCore `/warn` and EssentialsX `kick/tempban/ban/unban` by default). Names must be `[A-Za-z0-9_]{1,16}`, durations like `30m 12h 7d 2w 1mo`, and the reason is stripped of control characters and cut to 180 characters, so nothing from Discord can add extra commands. Set an action to `''` to block it from Discord, or `punish.enabled: false` to block all of them.

A link looks like `{"uuid","name","discordId","linkedAt"}`.

Events sent to `bot.url` (POST, same Bearer token):

```json
{"type": "chat", "data": {"name": "Steve", "uuid": "…", "message": "hello"}, "time": 1767355200000}
```

Types: `chat`, `join`, `quit`, `death` (data has `message`, and `killer` if a player did it), `advancement` (`title`, `description`, `frame`: `TASK`, `GOAL` or `CHALLENGE`), `unlink`, `vote_start` (`options`), `vote_end` (`options`, `tally`, `winner`, `votes`). The player events (`chat` to `advancement`) also carry `skin`, the texture ID of the skin they're wearing, when known; `join` has `first: true` the first time. `chat` has `shares` when the message shows something: `{"kind":"item","item":{…}}` or `{"kind":"inv"|"ender","slots":[…]}` (see `share/ItemJson.java`). `advancement` has `icon`, an item ID.

**Security notes**
- The bot must rate-limit `/link` per Discord user (for example 5 tries per 10 minutes). Codes are 6 digits, so without a limit someone could guess them.
- Messages from Discord are shown as plain text, so nobody can inject colours or click events.

## Code map

| File | Job |
| --- | --- |
| `VetoCore.java` | Starts everything, reads config, makes the API token |
| `link/LinkCodes.java` | Creates and checks the 6-digit codes |
| `link/LinkStore.java` | Saves links in `links.db` (SQLite) |
| `link/LinkService.java` | Ties codes, database, bot and players together |
| `api/ApiServer.java` | The HTTP API |
| `api/Requests.java` | Token check, input validation |
| `bot/BotNotifier.java` | Sends events to the bot |
| `share/*` | `[item]`, `[inv]`, `[ender]` and name mentions in chat |
| `listener/BridgeListener.java` | Listens for chat, joins, leaves, deaths, advancements |
| `stats/*` | Reads stats files, leaderboards |
| `punish/Punishments.java` | Checks a punishment from Discord and builds the console command |
| `command/*` | `/link`, `/unlink`, `/season` |
| `town/*` | Mayor, elections, weekly rules, vetoes, recalls, rule ideas (`Town.java` is pure and tested), rule effects, `/mayor /veto /laws /recall` |
| `founder/*` | Founder tag window, storage and join listener |
| `pvp/PvpRules.java` | PvP toggle, cooldown and combat tag rules (pure logic, tested) |
| `pvp/PvpListener.java` | Blocks hits, potions, lava; combat tag timer; combat-log death |
| `pvp/PvpCommand.java`, `pvp/PvpStore.java`, `pvp/PvpPlaceholders.java` | `/pvp`, saving to `pvp.db`, TAB placeholders |
| `guard/GuardStore.java` | Hashed IP history in `guard.db`, alt lookups |
| `guard/VpnChecker.java` | proxycheck.io call, cache, private-IP skip |
| `guard/GuardListener.java`, `guard/AltsCommand.java` | Join-time VPN block + alt alerts, `/alts` |
| `endgate/EndGate.java` | End portal lock and `/endgate` |
| `warn/*` | Warnings storage, escalation rules, `/warn /warnings /unwarn` |
| `setup/*` | `/vetosetup world` and its template filler |
| `events/*` | Weekly event calendar (tested) and reminders, `/event` |
| `anticheat/*` | `/vetoac` bridge from Vulcan, alert throttle (tested) |
