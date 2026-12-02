# VetoCore

The custom plugin for Veto SMP. Runs on Purpur/Paper 1.21+, Java 21.

## What it does (v0.2)

| Feature | How |
| --- | --- |
| Discord linking | `/link` gives a 6-digit code (5 min). The player pastes it into the bot's `/link` in Discord. `/unlink` removes it. One Minecraft account per Discord account. |
| Bot API | Small HTTP API on `127.0.0.1:8765` that the Discord bot calls. Token protected. |
| Chat bridge (game to Discord) | Chat, joins, leaves and deaths are POSTed to `bot.url`. |
| Chat bridge (Discord to game) | The bot POSTs to `/api/chat`, shown as `[Discord] name: message`. |
| Seasons | `/season` shows the season and days until reset. |
| Veto Vote | Staff: `/veto start Double ore \| No phantoms \| Keep inventory`. Players: `/veto` shows clickable options, `/veto 2` votes (changeable). Staff: `/veto end` announces the winner. Votes survive restarts (`votes.yml`). Start and end are posted to Discord. |
| Founder tag | Everyone who joins before `founder.until` (default 16 Jan 2027) gets the commands in `founder.commands` run once, which adds them to the LuckPerms `founder` group. Stored in `founders.db`, so it carries over every season. |

## Build

```bash
cd core
./gradlew build
# jar: core/build/libs/VetoCore-0.1.0.jar
```

Every push also builds the jar on GitHub Actions (Actions tab, then the VetoCore run, then Artifacts).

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
| `POST /api/chat` | `{"author":"name","message":"hi"}` | 204 |

A link looks like `{"uuid","name","discordId","linkedAt"}`.

Events sent to `bot.url` (POST, same Bearer token):

```json
{"type": "chat", "data": {"name": "Steve", "uuid": "…", "message": "hello"}, "time": 1767355200000}
```

Types: `chat`, `join`, `quit`, `death` (data has `message`), `unlink`, `vote_start` (`options`), `vote_end` (`options`, `tally`, `winner`, `votes`).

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
| `listener/BridgeListener.java` | Listens for chat, joins, leaves, deaths |
| `command/*` | `/link`, `/unlink`, `/season`, `/veto` |
| `vote/*` | Veto Vote logic and saving |
| `founder/*` | Founder tag window, storage and join listener |
