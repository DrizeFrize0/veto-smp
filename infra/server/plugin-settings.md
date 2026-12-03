# Plugin settings for Season 1

Install each plugin, start the server once so it writes its default config, then change only what's listed here. Default configs change between versions, so we don't ship whole files.

Get plugins from [Modrinth](https://modrinth.com/plugins), [Hangar](https://hangar.papermc.io) or the plugin's own GitHub. Avoid random re-upload sites.

## World (vanilla commands and Purpur)

| Setting | Value | How |
| --- | --- | --- |
| World border | 10,000 blocks from spawn each way (20,000 wide, confirmed) | `/worldborder center 0 0` then `/worldborder set 20000` |
| Nether border | Same command in the Nether, `/worldborder set 2500` | Nether is 1:8 |
| End | Locked until the opening event | `bukkit.yml`: `settings.allow-end: false`. Set to `true` and restart on event day |
| Pregen | Whole overworld inside the border | Chunky: `/chunky radius 10000` then `/chunky start`. Takes hours, so run it overnight with nobody online |

## EssentialsX (`plugins/Essentials/config.yml`)

| Key | Value |
| --- | --- |
| `sethome-multiple.default` | `3` |
| `tpa-accept-cancellation` | `120` |
| `teleport-cooldown` | `30` |
| `teleport-delay` | `3` (stand still 3 s, stops escape-teleporting from fights) |
| `spawn-on-join` | `false` (only new players go to spawn) |
| `newbies.spawnpoint` | `newbies` |
| `newbies.kit` | `starter` |
| `starting-balance` | `100` |
| `currency-symbol` | `$` |

Starter kit (in `kits.yml`): stone sword, stone pickaxe, stone axe, 16 bread, 1 golden shovel (for claims). Delay `-1` (once per player).

## AuthMe ReReloaded (`plugins/AuthMe/config.yml`)

| Key | Value | Why |
| --- | --- | --- |
| `settings.security.minPasswordLength` | `6` | Short enough to remember, long enough to matter |
| `settings.sessions.enabled` | `true` | No retyping the password every join |
| `settings.sessions.timeout` | `1440` | Session lasts 24 h (minutes) for the same IP |
| `settings.restrictions.timeout` | `60` | Kick after 60 s without logging in |
| `settings.restrictions.maxRegPerIp` | `2` | Slows down alt accounts |

Keys follow HaHaWTH/AuthMeReReloaded's config. Keep `white-list=true` in `server.properties` until you've registered, logged out, logged back in and checked a wrong password gets kicked. Only then turn the whitelist off.

## GriefPrevention (`plugins/GriefPreventionData/config.yml`)

| Key | Value |
| --- | --- |
| `Claims.InitialBlocks` | `200` |
| `Claims.BlocksAccruedPerHour` | `100` |
| `Claims.MaxAccruedBlocks` | `20000` |
| `Claims.AbandonReturnRatio` | `1.0` |
| `PvP.ProtectPlayersInLandClaims` | `true` |

## PvPManager

- Default PvP state for new players: **off**.
- Toggle cooldown: 5 minutes (so nobody turns it off mid-fight).
- Combat tag: 15 s. Logging out while tagged kills the player (matches rule 4.2).

## QuickShop-Hikari

- Shop creation cost: `$50` (stops spam shops).
- Max shops per player: 10.

## SimpleClans

- Clan tag max length: 5.
- Friendly fire: off by default.
- Min members to verify a clan: 3.

## Grim

Defaults are good. Set alerts to go to staff only. Keep the default punishment (setbacks, no auto-ban) for the first 2 weeks and watch for false positives on ViaVersion players before turning on auto-ban.

## AntiVPN / AltDetector

- AntiVPN: block VPN and proxy joins. Use a free API key. Add friends who need a VPN to the whitelist.
- AltDetector: alert staff when an account shares an IP with a banned player. Don't auto-ban: siblings on the same Wi-Fi are real.

## CoreProtect

Defaults. Keep 30 days of data (`/co purge t:30d` monthly) so the database doesn't eat the disk.

## Simple Voice Chat

Open **UDP 24454** in both the Oracle security list and `iptables`/`ufw` on the VM. Without it, voice silently fails.

## NuVotifier

Open TCP 8192 only after you list on a server site that needs it. Put the public key on the site.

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
