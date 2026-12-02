# Veto bot

The Veto SMP Discord bot. TypeScript + discord.js v14, runs in Docker on the same VM as the Minecraft server.

## What it does (v0.1)

| Feature | How it works |
| --- | --- |
| Chat bridge | Minecraft chat, joins, leaves and deaths show up in the bridge channel. Messages typed there show in game as `[Discord] name: message`. Nobody can ping @everyone through it. |
| `/link <code>` | Links a Discord account to a Minecraft account using the code from `/link` in game. Gives the Linked role. 5 tries per 10 minutes. |
| `/unlink` | Removes the link and the role. |
| `/online` | Who's online right now. |
| Tickets | `/ticket-panel` (staff) posts **Get help** and **Appeal** buttons. Each opens a short form, then a private channel for that player and staff. |
| `/close` | Closes a ticket (owner or staff). A transcript goes to the staff log channel. |
| Status | Shows "Playing 3/50 on Veto SMP". |

## One-time Discord setup

1. Go to https://discord.com/developers/applications and click **New Application**, name it "Veto".
2. **Bot** tab: click **Reset Token** and copy it into `.env` as `DISCORD_TOKEN`. Turn on **Message Content Intent**.
3. **General Information**: copy the Application ID into `DISCORD_CLIENT_ID`.
4. **OAuth2 → URL Generator**: tick `bot` and `applications.commands`. Under bot permissions tick Manage Channels, Manage Roles, Send Messages, Attach Files, Read Message History, Add Reactions, View Channels. Open the URL and add the bot to your server.
5. In Discord, create: a `#mc-chat` channel, a **Tickets** category, a `#staff-log` channel, a **Staff** role and a **Linked** role. Drag the bot's role **above** Linked so it can give it out.
6. Turn on Developer Mode (User Settings → Advanced), right-click each one and **Copy ID** into `.env`.

## Run it

```bash
cp .env.example .env        # fill it in
docker compose up -d --build
docker compose run --rm bot node dist/commands/register.js   # registers the slash commands
docker compose logs -f
```

Then in VetoCore's `config.yml` set `bot.url: 'http://127.0.0.1:3000/events'` and restart the server.

## Develop

```bash
npm install
npm test          # 26 tests
npm run dev       # runs with auto-reload (needs a filled .env)
```

## Code map

| File | Job |
| --- | --- |
| `src/index.ts` | Starts the bot, routes commands, buttons and forms |
| `src/config.ts` | Reads `.env` and lists every mistake at once |
| `src/vetocore.ts` | Talks to the VetoCore plugin API |
| `src/events-server.ts` | Receives events from VetoCore (token protected, localhost only) |
| `src/format.ts` | Turns events into Discord messages and back, escaping markdown and pings |
| `src/rate-limit.ts` | Limits `/link` guesses |
| `src/commands/` | `/link`, `/unlink`, `/online`, and the command list |
| `src/tickets.ts` | Help and appeal tickets |
