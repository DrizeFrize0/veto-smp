# Veto SMP staff handbook

Read this once before your first shift. Questions go to jado.

## Your job

Keep the server fun and fair. You're there to help players first and punish second. Most of the job is answering questions and checking reports.

| Rank | Can do |
| --- | --- |
| Helper | Mute (24 h at most), kick, warn, look up history, inspect blocks with CoreProtect |
| Trial Mod | Everything a helper can, plus tempbans, rollbacks, invsee |
| Mod | Everything a trial mod can, plus bans, vanish, teleport |
| Sr. Mod | Everything a mod can, plus events, the End gate and the whitelist |
| Jr. Media Manager | Post in #dev-log and #events, talk in #staff-chat. No moderation, tickets or logs |
| Media Manager | Same, plus #announcements |
| Sr. Media Manager | Same, plus pings and deleting posts in those channels and #creators |
| Head Manager | Runs the whole team, Admins included. Same powers as Admin; only the owner gives this rank |
| Owner | Everything |

The full list per rank: `docs/permissions.md`.

Admins change ranks with `/staff set` in Discord (never by hand): it swaps the old rank, adds the Staff role (not for Builders and the media team) and updates the game rank if the account is linked. `/staff list` shows the whole team.

## The 5 rules for staff

1. **No evidence, no punishment.** Check CoreProtect, take a screenshot or record before you act.
2. **Same rules for everyone.** Your friends get the same punishment as strangers.
3. **Follow the punishment guide** in #helper-rules (docs/staff-rules/helper.md). Going above it needs a second staff member to agree.
4. **Never handle an appeal for a punishment you gave.** Someone else does it.
5. **Staff powers are for staff work.** No /gamemode, /give or vanish for your own survival game. Breaking this means losing rank.

## How to check griefing

1. `/co i` to turn on the inspector, then left-click a block to see who broke or placed it.
2. `/co lookup u:PlayerName t:24h r:30` shows everything that player did in the last 24 hours within 30 blocks.
3. To undo it: `/co rollback u:PlayerName t:24h r:30`. **Always add a radius**, or you roll back the whole map.
4. Screenshot the lookup before rolling back. That's your evidence for an appeal.

## The /admin menu (Admins)

`/admin` = server page (whitelist, End gate, save, day, weather, health). `/admin <name>` = one player: teleport, inventory, warnings, alts, block log, warn/kick/mute/tempban/ban with preset reasons, and login tools (reset password, mark premium or cracked). Buttons run the normal command as you, so you can only do what your rank allows. Risky ones ask "are you sure?". Every click is saved in `plugins/VetoCore/admin-log.txt` and other staff see it in chat.

Players who forgot their password: ask jado. Only the owner can reset one (whoever can reset passwords can take any account, the owner's too). They `/register` again next join. Staff accounts: turn on `/2fa add`.

## How to punish

| Command | Use |
| --- | --- |
| `/warn Name reason` | First small offence. 3 warnings in 30 days = automatic 1 day ban, 5 = 7 days |
| `/mute Name 1h reason` | Chat problems |
| `/tempban Name 3d reason` | Griefing, PvP tricks |
| `/ban Name reason` | Cheating second offence, doxxing |
| `/banip Name` | Ban evasion you're sure about (check `/alts Name` first) |
| `/warnings Name` | Check before you punish. Repeat offenders get the next step. `/unwarn <id>` removes a wrong one. |

**Write a clear reason every time.** The player sees it, and so does whoever handles the appeal. "Griefing Steve's house at -200 64 300, rolled back" is good. "griefing" is not.

## Cheating reports

- Vulcan flags show in staff chat and in Discord 🚨・anticheat (red = high confidence). One flag is not proof. Lag and old clients cause false flags: the embed says when ping or TPS was bad.
- Spectate in vanish (`/vanish`, then follow them) for at least 2 minutes before acting.
- X-ray: `/co lookup u:Name a:-block b:diamond_ore,deepslate_diamond_ore t:3d` shows if they went straight for diamonds.

## Alts and VPNs

- VetoCore warns staff in chat (and in Discord #staff-log) when an account shares an IP with other accounts. "⚠ BANNED ALT?" means one of them is banned. **Don't auto-ban.** Siblings and friends on the same Wi-Fi are real. Check with `/alts Name`, then ask in a ticket.
- VPNs and proxies are blocked at join. Anyone who needs one for a real reason can ask in a ticket; an admin adds their name to `guard.vpn.bypass` in VetoCore's config.yml.
- `/pvp off Name` (mods) turns someone's PvP off without the cooldown, e.g. after they were tricked into turning it on.

## Tickets

- Answer within 12 hours if you can. Say hi and say you're looking into it, even before you have an answer.
- Close with the button when it's done. The transcript is saved to #staff-log.
- Appeals: read the punishment reason and evidence, then decide: lift, shorten or keep. Explain why in one or two sentences, politely.

## Weekly events

Each event has a host (one staff member) and a helper. The host announces it in Discord 2 days before, runs it, and hands out prizes. See `events.md`.

## Spawn houses

- `/house rentals` lists every rental. `/house evict <house>` ends one: no refund, their things go to `/house collect`. Sr. Mod and up.
- **Games rooms (rule 6.3):** the rules and the odds must be on a sign, winners get paid, in-game money only. Report of a scam: check `/co lookup` and the payments first. First time: warn and make them pay it back. Second time: evict. **Real money or gift cards involved: evict and temp-ban straight away, and tell an admin.**
- Rude signs or builds count like rude chat (rule 5.1): ask them to change it, evict if they don't.

## Creator tag

Players who post a Veto clip (TikTok, Shorts, Reels, YouTube) in #🎬・creators can get the Creator tag. Give it when the clip is real, shows Veto by name or IP, and isn't a 3-second repost.

1. In Discord: give them the **Creator** role.
2. If their account is linked, the bot adds `[Creator]` in game by itself. If not, ask them to `/link`.
3. Tell jado, so the best clips get reposted on Veto's accounts.

Take the role away if they post something that breaks the rules.

## Invites and votes

Players get money for voting (`/vote`) and for bringing friends (`/invitedby`). If someone asks why their invite didn't count: it only works in the new player's first hour, not from the same home Wi-Fi, and it counts after 2 hours of play. `/invites` shows their list. Inviters are paid at 1, 3 and 5 friends ($100, $200, $350), not for every friend.

## When something is on fire

The server is crashing, a dupe is spreading, or there's a raid of hackers:

1. `/whitelist on` stops new joins (Sr. Mod and up).
2. Ping jado in Discord.
3. Don't try to fix the server files yourself.
