# Server list submissions

Checked 24 Dec 2026. **Submit on 31 Dec**, after the beta wipe and the new hub, not during the beta. The server has to be online and
reachable to be added, and a listing for a whitelisted beta only sends people to a kick screen.

## Don't use these three

Our old picks all ban cracked servers, and we allow cracked. Listing there gets us deleted, so don't hide it to get in.

| Site | Their rule |
| --- | --- |
| minecraftservers.org | ["Cracked servers of any kind are strictly forbidden"](https://minecraftservers.org/terms) |
| minecraft-mp.com | ["We don't accept that servers make advertisement for cracked or offline mode"](https://minecraft-mp.com/help/) |
| minecraft-server-list.com | ["We do not accept 'cracked' servers"](https://minecraft-server-list.com/terms-of-use/) |

## Use these three

| | minecraft-serverlist.com | topg.org | topminecraftservers.org |
| --- | --- | --- | --- |
| Cracked | [Allowed "without any restrictions"](https://minecraft-serverlist.com/help) | Has a [Cracked category](https://topg.org/minecraft-servers/type/cracked/) (364 servers) | Has a [Cracked category](https://topminecraftservers.org/type/Cracked) |
| Add page | [Dashboard > Add server](https://minecraft-serverlist.com/dashboard/servers/add) | [topg.org/add](https://topg.org/add) | [Register](https://topminecraftservers.org/register.php), then Account > Add Server |
| Banner | Size is shown on the form | 468x60 | 468x60 |
| Votes | Votifier. **It sends a test vote when you submit, and that has to arrive** | Votifier (Edit server > Voting & rewards, has a test button) | Votifier |
| Players can vote | Once a day | Every 6 hours | Once a day |
| Good to know | "Bump" is free every 6 hours. Hidden after 14 days offline | Not ranked until it has 2 votes | One listing per network |

TopG and topminecraftservers.org don't write a cracked rule in their terms. The category is the evidence. If a form disagrees with this
page, the form wins (we couldn't see the forms without an account).

All three are free. Skip their paid spots.

## Before you submit

- [ ] **J** Make the three accounts now (any day). Use a different password on each
- [ ] **C** `infra/setup/harden.sh --votes` on the VPS (opens port 8192)
- [ ] **C** Send jado the Votifier key: `plugins/Votifier/rsa/public.key`, as one line
- [ ] **J** Phone on mobile data: does `play.vetosmp.net` show as online on a server status site?

## Paste this (same for all three)

**Server name** (the name only, no slogan)

```
Veto SMP
```

**Address** `play.vetosmp.net` · **Port** `25565` · **Edition** Java · **Version** 26.3 (also tick 1.21 and up if you can pick several)
**Country** where the VPS is: Germany for Frankfurt · **Website** `https://vetosmp.net` · **Discord** `https://vetosmp.net/discord`

**Short description**

```
Survival where players vote on the rules and a mayor can veto them
```

**Full description**

```
Minecraft survival where the players vote on the rules, and the mayor can veto them.

Every week a new law changes the game, like double ore or no sleeping. Every month the players elect a mayor, who gets 2 vetoes to stop laws before they start. Bad mayor? 10 signatures start a recall, and a 60% vote removes them.

What you get:
- Land claims with a golden shovel
- Clans, player chest shops and an auction house
- PvP that stays off until you turn it on
- Daily quests and playtime ranks
- Proximity voice chat (Simple Voice Chat, optional)
- An event every Saturday, 7 PM Amman (4 PM UTC)

Season 1 opens Friday 1 January 2027, 6 PM Amman (3 PM UTC), with a fresh world. The first election starts at launch: sign up 1 to 4 January, vote 5 to 7 January. Everyone who joins by 16 January keeps the Founder tag.

Java Edition 1.21 and newer. Premium and cracked accounts can join. A resource pack is required and downloads by itself.

IP: play.vetosmp.net
Discord: https://vetosmp.net/discord
Website: https://vetosmp.net
```

**After launch**, change the "Season 1 opens" paragraph to this:

```
Season 1 started on 1 January 2027. Everyone who joins by 16 January keeps the Founder tag.
```

**Tags.** Pick from the top if there's a limit:

| Site | Tags |
| --- | --- |
| minecraft-serverlist.com | Survival, Economy, Events, Quests, PvE, Auctions, Ranks. Set access to **Cracked** if it asks |
| topg.org | SMP, Survival, Cracked, Economy, Land Claim, Clans, Events, Quests |
| topminecraftservers.org | Survival, Cracked, Economy, PvE |

**Images**

| What | File |
| --- | --- |
| Banner 468x60 | `brand/03-website-discord/server-list-banner-468x60.png` |
| Icon 64x64 | `brand/01-branding/server-icon.png` (most sites read it from the server) |

**Votifier**

| Field | Value |
| --- | --- |
| Host | `play.vetosmp.net` |
| Port | `8192` |
| Public key | the line Claude sends you |

## After each one

- [ ] **J** Press the site's test-vote button (minecraft-serverlist.com does it when you submit)
- [ ] **J** Send Claude the **vote page** link
- [ ] **C** Add it to VetoCore `votes.sites`, restart, check `/vote` shows it

VetoCore pays one vote per site every 20 hours, so voting on TopG every 6 hours helps our rank but only pays once.
Never pay real money for votes or swap votes with other servers: these sites remove you for it.
