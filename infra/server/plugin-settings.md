# Plugin settings for Season 1

Install each plugin, start the server once so it writes its default config, stop it, then run:

```bash
python3 ~/vetosmp-repo/infra/setup/configure.py ~/vetosmp --check   # see what it would change
python3 ~/vetosmp-repo/infra/setup/configure.py ~/vetosmp           # change it
```

It sets every value below (Essentials, kits, AuthMe, GriefPrevention, QuickShop, bukkit.yml, spigot.yml, paper-world-defaults.yml), keeps the plugins' own comments and backs each file up first. Anything it can't find in your plugin version is listed at the end to set by hand. Default configs change between versions, so we edit in place instead of shipping whole files.

Get plugins from [Modrinth](https://modrinth.com/plugins), [Hangar](https://hangar.papermc.io) or the plugin's own GitHub. Avoid random re-upload sites.

## World (vanilla commands and Purpur)

| Setting | Value | How |
| --- | --- | --- |
| World border | 10,000 blocks from spawn each way (20,000 wide, confirmed) | `/worldborder center 0 0` then `/worldborder set 20000` |
| Nether border | Same command in the Nether, `/worldborder set 2500` | Nether is 1:8 |
| End | Locked until the opening event | `bukkit.yml` `settings.allow-end: true` (configure.py sets it). VetoCore blocks End portals until an admin runs `/endgate open` at the event |
| /restart | systemd brings the server back | `spigot.yml` `settings.restart-script: ./restart.sh` (configure.py sets it; the script does nothing). `vetosmp.service` has `Restart=always`. The default `./start.sh` would start a second server. To really stop: `sudo systemctl stop vetosmp` |
| Performance | Fewer natural mobs, merged drops, light collisions | `bukkit.yml` `spawn-limits` monsters 55 / animals 8; `spigot.yml` `merge-radius` item 3.5 / exp 4.0; `config/paper-world-defaults.yml` `optimize-explosions`, `redstone-implementation: ALTERNATE_CURRENT`, `max-entity-collisions: 2`, `max-auto-save-chunks-per-tick: 8`, `disable-chest-cat-detection` |
| Anti-xray | Ores hidden from x-ray | `config/paper-world-defaults.yml` `anticheat.anti-xray.enabled: true`, `engine-mode: 1` (configure.py sets both) |
| Pregen | Whole overworld inside the border | Chunky: `/chunky radius 10000` then `/chunky start`. Takes hours, so run it overnight with nobody online |

## EssentialsX (`plugins/Essentials/config.yml`)

| Key | Value |
| --- | --- |
| `sethome-multiple.default` | `3` |
| `tpa-accept-cancellation` | `120` |
| `teleport-cooldown` | `30` |
| `teleport-delay` | `3` (stand still 3 s, stops escape-teleporting from fights) |
| `spawn-on-join` | `false` (only new players go to spawn) |
| `newbies.spawnpoint` | `default` |
| `newbies.kit` | `starter` |
| `starting-balance` | `100` |
| `currency-symbol` | `$` |
| `max-mute-time` | `86400` (helpers mute for 24 h at most; Trial Mods and up have `essentials.mute.unlimited`) |

`commands.yml` also gets an alias that sends `/info` to Essentials: WorldEdit has a command with the same name and wins otherwise.

Starter kit (in `kits.yml`): stone sword, stone pickaxe, stone axe, 16 bread, 1 golden shovel (for claims). Delay `-1` (once per player).

## Login security: AuthMe ReReloaded + FastLogin

Cracked players log in with a password (AuthMe). Premium players are auto-logged in by FastLogin, but **only after a real Mojang check** during the join, the same check an online-mode server does. A username alone proves nothing, so it's never trusted. FastLogin needs ProtocolLib; install.sh downloads both.

### AuthMe (`plugins/AuthMe/config.yml`)

| Key | Value | Why |
| --- | --- | --- |
| `settings.security.passwordHash` | `BCRYPT` | Slow, salted hashing. A stolen database is useless for years |
| `settings.security.legacyHashes` | `[SHA256]` | Old accounts still log in and get upgraded to BCRYPT |
| `ExternalBoardOptions.bCryptLog2Round` | `12` | About 0.25 s per login on the Pi: fine for us, painful for a cracker |
| `settings.security.minPasswordLength` / `passwordMaxLength` | `8` / `64` | |
| `settings.security.unsafePasswords` | 20 most leaked + `minecraft`, `vetosmp` | Refused at /register |
| `settings.sessions.enabled` / `timeout` | `true` / `60` | Same IP within 60 min skips the password |
| `settings.restrictions.allowChat` / `allowMovement` | `false` | Nothing before login |
| `settings.restrictions.ProtectInventoryBeforeLogIn`, `settings.applyBlindEffect` | `true` | Can't see inventory or world. (This AuthMe has no setting to hide the tab list) |
| `settings.restrictions.timeout` | `60` | Kick after 60 s without logging in |
| `settings.restrictions.kickOnWrongPassword` | `true` | |
| `settings.restrictions.ForceSingleSession` | `true` | A logged-in name can't be kicked off by a second login |
| `settings.restrictions.allowedNicknameCharacters` / `maxNicknameLength` | `[a-zA-Z0-9_]*` / `16` | Real Minecraft names only |
| `settings.restrictions.maxRegPerIp` / `maxLoginPerIp` / `maxJoinPerIp` | `2` / `2` / `3` | Slows alts and bots |
| `Security.captcha.*` | on, after 3 wrong tries, also at /register | Stops password-guessing bots |
| `Security.tempban.*` | on, 5 wrong tries = 60 min IP ban | |

Staff: turn on two-factor with `/2fa add` (any authenticator app). A stolen staff password is the worst case.

### FastLogin (`plugins/FastLogin/config.yml`)

| Key | Value | Why |
| --- | --- | --- |
| `autoRegister` | `true` | A new name owned by a paid account is locked to it: a cracked player can't take it |
| `secondAttemptCracked` | `false` | Failing the premium check never lets you in as cracked on try two |
| `premiumUuid` | `false` | Everyone keeps their offline UUID, so homes, claims and stats stay |
| `nameChangeCheck` | `true` | Handles premium players who renamed |
| `autoLogin` | `true` | Premium = no password |
| `respectIpLimit` | `true` | AuthMe's per-IP limits still count |

Existing players with a paid account type `/premium` once (then rejoin). Staff can do it from `/admin <name>` too.

Keep `white-list=true` in `server.properties` until you've checked: cracked register, wrong password kicks, captcha shows, premium auto-login works, and a cracked client using a premium name gets kicked.

## GriefPrevention (`plugins/GriefPreventionData/config.yml`)

| Key | Value |
| --- | --- |
| `Claims.InitialBlocks` | `200` |
| `Claims.Claim Blocks Accrued Per Hour.Default` (older: `Claims.BlocksAccruedPerHour`) | `100` |
| `Claims.MaxAccruedBlocks` | `20000` |
| `Claims.AbandonReturnRatio` | `1.0` |
| `PvP.ProtectPlayersInLandClaims` | `true` |
| `Spam.LoginCooldownSeconds` | `5` (default 60: a crash would lock a player out for a minute) |

## PvP toggle and combat tag (VetoCore, `plugins/VetoCore/config.yml` → `pvp`)

Built in since VetoCore 0.4, so no PvPManager.

- New players start with PvP **off** (`default-on: false`). `/pvp on` / `/pvp off`.
- A hit only counts if **both** players have PvP on. Covers melee, arrows, tridents, harmful potions, TNT, tamed wolves, and lava or fire placed within 4 blocks of a protected player.
- Turning PvP off has a 5 minute cooldown (`toggle-cooldown-seconds: 300`). Turning it on is instant.
- Combat tag: 15 s (`combat-tag-seconds`). While tagged: no `/pvp off`, no `/spawn /home /tpa /back /warp...` (`blocked-commands-in-combat`), and logging out kills you (rule 4.2). Kicks and server restarts don't count.
- TAB placeholders: `%vetocore_pvp%` (ON / OFF / ⚔ 12s) and `%vetocore_combat%`.

## QuickShop-Hikari

- Shop creation cost: `$50` (stops spam shops).
- Max shops per player: 10.

## Clans (VetoCore)

SimpleClans was dropped on 8 Dec 2026 (abandoned, crashes on 26.3). Clans live in VetoCore: `clans:` in `plugins/VetoCore/config.yml` (fee $2,500, 10 members, friendly fire off).

## Vulcan anti-cheat (`plugins/Vulcan/config.yml`)

Paid, jado owns it: download from your SpigotMC purchases and drop it in `plugins/`. Replaces Grim (never run two anti-cheats).

`configure.py` wires it up:
- `alerts.custom-commands` → `vetoac alert ...` so every alert reaches the bot.
- every check's `punishment-commands` → `vetoac punish ...` (and `broadcast-punishment: false`, no public shaming).
- Vulcan's own Discord webhook off: the bot posts nicer **Veto Shield** embeds in 🚨・anticheat (run `/setup` once to create the channel). Colour shows confidence (VL / max VL): sky blue low, gold medium, red high. Repeats within 60 s are folded into one message. High ping or low TPS gets a "could be lag" note.
- Check thresholds (max-violations, buffers) stay at Vulcan's defaults. The dev tunes those against real cheats; guessing them makes detections worse, not better.

Punishments: VetoCore `anticheat.punish` is **false at launch** (alert-only). Week 1: staff watch the alerts and note any check that flags clean players (ViaVersion players on old versions are the usual ones). For those checks set `punishable: false` in Vulcan's config. Then set `anticheat.punish: true` and Vulcan punishments become the rules' 30-day tempban (`anticheat.punish-command`).

**VERIFY on first start:** run `/vulcan reload`, then `vetoac alert YourName Test A 1 10` in the console. An embed should appear in #anticheat. If Vulcan names the alert placeholders differently in your version, fix them in `alerts.custom-commands`.

## Anti-VPN and alt alerts (VetoCore, `config.yml` → `guard`)

Built in since VetoCore 0.4, so no AntiVPN or AltDetector.

- VPN/proxy joins are blocked using proxycheck.io. Works with no key (100 new IPs a day); a free key from proxycheck.io gives 1,000. Put it in `guard.vpn.proxycheck-key`. If the API is down, players get in (fail open). Home Wi-Fi and Tailscale IPs are never checked.
- Friends who need a VPN: add their name to `guard.vpn.bypass`.
- Staff with `vetocore.alerts` get a chat alert (and Discord #staff-log) when an account shares an IP with others, marked **BANNED ALT?** if one is banned. Never auto-bans: siblings share Wi-Fi. `/alts Name` lists them.
- IPs are stored only as salted hashes in `guard.db`, kept 180 days (`keep-days`).
- "Banned" means the vanilla ban list, which EssentialsX `/ban` and `/tempban` use, so every ban we make shows up.

## Warnings and bans (VetoCore + EssentialsX, no AdvancedBan)

- `/warn Name reason` (helpers+). Saved in VetoCore's `warns.db`. The player sees it now, or on next join if offline.
- `/warnings` shows your own; staff `/warnings Name` shows ids, `/unwarn <id>` removes one.
- Only the last 30 days count (`warn.count-days`). 3 warnings = 1 day tempban, 5 = 7 days (`warn.escalation`).
- Mute, kick, tempban, ban, unban: EssentialsX (`/mute Name 1h reason`, `/tempban Name 7d reason`, `/ban Name reason`).
- Discord `/mc` punishments run the same commands (`punish.commands` in VetoCore's config).

## World setup (`/vetosetup world`)

Run once after the spawn is placed (it uses the world spawn as the centre): sets the 20,000-wide border, the Nether border, `playersSleepingPercentage 50`, and Chunky's centre + radius. Then `/chunky start` overnight. The command list is `setup.world-commands` in VetoCore's config.

## Weekly events (VetoCore `events`)

Saturday 7 PM Amman, rotating through the 8 events in `docs/events.md`, starting with the treasure hunt on launch day. Reminders are automatic (Discord the day before + at the start with the Events Ping role, in game 1 h and 10 min before). Players: `/event`, `/event list`. Make `/warp events` with EssentialsX at the event area. Change the order or wording in `events.rotation`.

## Backups (`infra/backup/backup.sh`)

Nightly restic backup. VetoCore flushes the worlds and pauses autosave while it runs, then turns it back on even if the backup fails. Put `BACKUP_WEBHOOK=<Discord webhook URL>` in `~/.veto-backup.env` (make the webhook in a staff channel) to get a message if a backup fails.

## CoreProtect

`configure.py` adds the login commands to `plugins/CoreProtect/blacklist.txt`. Without that CoreProtect saves `/login <password>` as plain text, and anyone with `/co lookup` could read it. After adding it on a server that already had players: `/co reload`, and ask those players to `/changepassword`.

The rest is default. Keep 30 days of data (`/co purge t:30d` monthly) so the database doesn't eat the disk.

## Simple Voice Chat

Open **UDP 24454** in the VPS firewall (`install.sh` and `harden.sh` do it). Without it, voice silently fails.

## NuVotifier and vote rewards (VetoCore `votes`)

NuVotifier receives votes from server lists; VetoCore pays them out. Each vote: **$250 + 100 claim blocks** (jado's pick, 4 Dec). A player who votes while offline gets it the next time they join. The same site re-sending a vote within 20 hours is ignored. Votes for a name that has never joined are dropped.

1. List the server on a site (see `docs/listings-and-announcements.md`).
2. Open TCP 8192: `bash infra/setup/harden.sh --votes`.
3. On the site's Votifier settings: your server IP, port 8192, and the public key from `plugins/Votifier/rsa/public.key` (paste it as one line).
4. Put the site's **vote page** link in VetoCore `votes.sites` so `/vote` shows it, then `/reload confirm` or restart.
5. Test: most sites have a "test vote" button. You should see the vote in chat and in Discord #mc-chat.

`/topvoters` shows this month's top 10. On the 1st of each month the bot posts last month's top 3 in #announcements.

## Invite rewards (VetoCore `invites`)

A new player types `/invitedby <friend>` in their first hour. After they've played 2 hours (Minecraft's own play-time stat) the invite counts and the new player gets $250.

The friend is paid at milestones, each once: **1 invite = $100, 3 = $200 more, 5 = $350 more** ($650 in total, jado's pick, 22 Dec). Paid next time they're online. Same home network (shared IP, from the alt detector) doesn't count. That's checked at `/invitedby` and again when the invite would count.

`/invites` shows your friends and rewards, `/invites top` the leaderboard. For a hologram: `%vetocore_top_invites_1%` to `_10%`.

**The race (`invites.race`)**: most counted invites from launch (1 Jan 2027, 6 PM Amman) to 15 Jan, 6 PM wins the **Ambassador** rank for 30 days. VetoCore picks the winner by itself, posts it in game and in Discord, and runs `lp user NAME parent addtemp ambassador 30d`. LuckPerms takes the rank away after that. Ties go to whoever got there first; banned players and names in `exclude` can't win. The `ambassador` group must exist first (`luckperms-setup.txt`). Next season: set new dates.

Season wipes clear all invites, so beta invites don't count for the race.

## In-game guide (EssentialsX text files)

`infra/server/essentials/` holds `motd.txt` (shown on join) and `info.txt` (`/info`, with pages `start`, `claims`, `money`, `pvp`, `clans`, `discord`, `commands`). `configure.py` copies them in. `/rules` is a Skript script now: `infra/skript/veto/rules.sk` (see `infra/skript/README.md`). `configure.py` turns the EssentialsX one off (`disabled-commands`). Edit them in the repo, not on the server, or the next `configure.py` run puts the repo version back (the old file is kept once as `.veto-backup`).

## Selling to the server (EssentialsX `/sell`)

Prices are in `infra/server/essentials/worth.yml`; `configure.py` copies it in. Only farm, mob and fish items, logs and common ores sell, at low prices. Diamonds, emeralds and netherite never sell, so player shops matter. Check a price in game with `/worth hand`. If an item says it can't be sold, its name in the file is wrong (use the item id without underscores).

Money sink: GriefPrevention `/buyclaimblocks` at $2 a block. Selling claim blocks back is off.

## Quality of life: GSit + extras (configure.py sets these)

Everyone gets these by default (no LuckPerms lines needed). Staff nodes are in `luckperms-setup.txt`.

| Plugin | What players do | Our settings |
| --- | --- | --- |
| GSit | `/sit` `/lay` `/crawl` `/bellyflop` `/spin`, right-click stairs/slabs/carpet/snow to sit, sit on a friend | Stand up when hit (no dodging fights), no sitting on hub NPCs, max 3 stacked, can't `/tpa` `/home` `/spawn` `/warp` while sitting |
| AxGraves | Die and your items + XP go in a grave (your head + hologram) | Only you or staff can open it, 15 min then it spills, max 3 graves each |
| AxTrade | `/trade NAME` or shift-right-click a player: both put items in, both confirm | Not between accounts on the same IP (alts), 10 blocks max |
| AxInventoryRestore | Staff: `/axir NAME` to see death/quit/join backups and give items back | Autosave 10 min, no backup on chest close (SD card), keep 7 days |
| ChestSort | Double-click an empty slot to sort a chest, shulker or your inventory | Defaults |
| ArmorStandEditor | Hold flint, right-click an armor stand to pose it, `/ase` for modes | Scale limited to 0.5-2x |

Season wipe (`wipe.sh`) also clears graves and inventory backups, because they point at the old world.

**VERIFY on the Pi:** double-click inside `/menu`, `/ah` and a crate: ChestSort must not reorder VetoCore menus. If it does, set ChestSort's permission off for menus or drop ChestSort.

## Scoreboard, tab list and chat format

See `tab-config.md` (TAB + PlaceholderAPI, brand colours and icons).

## Resource pack

Required. Settings are already in `server.properties`. After changing the pack, run `python3 resourcepack/build.py` and paste the new SHA-1.

## Firewall summary

| Port | Protocol | Open to | Why |
| --- | --- | --- | --- |
| 25565 | TCP | Everyone | Minecraft |
| 24454 | UDP | Everyone | Simple Voice Chat |
| 8192 | TCP | Everyone (later) | NuVotifier |
| 8765 | TCP | **Nobody** | VetoCore bot API, localhost only |
| 22 | TCP | Your IP only, if you can | SSH |
