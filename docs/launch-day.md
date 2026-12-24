# Launch day: Friday 1 January 2027

**Doors open 6:00 PM Amman = 3 PM UTC = 3 PM UK.** All times below are Amman. **J** = jado, **S** = staff, **C** = Claude.

**The whitelist stays on until 6:00 PM.** If it goes off in the morning, early players get a head start and "everyone starts from zero" is a lie.

## The night before (31 Dec)

- [ ] **C** Already done by now: beta wiped (30 Dec), new world pregenerated, Frost Vault in, 0 fail in preflight
- [ ] **C** Whitelist holds only jado and staff. The wipe keeps beta testers on it, so remove them or they get in early
- [ ] **J** Server lists submitted (`server-lists.md`)
- [ ] **J** Post the launch-date image and the group message. Tell staff: online by 5:30 PM tomorrow
- [ ] **J** Sleep. Nothing new gets added after tonight

## The day

| Time | Who | What |
| --- | --- | --- |
| 11:00 AM | **C** | Backup. Restart. Read the log for errors. Server stays up, because the first law is announced at noon |
| 12:00 PM | **C** | Check the first law showed up in game and Discord. It goes live Sun 3 Jan, 12 PM |
| 3:00 PM | **J** | Whitelist a second account and join with it like a normal player: register, spawn, `/menu`, `/sethome`. Try your phone's data, not only home Wi-Fi. Then take that account off the whitelist |
| 4:00 PM | **J + C** | **Go / no-go** (table below) |
| 5:00 PM | **C** | `preflight.py ~/vetosmp --launch`. The only FAIL allowed is "whitelist is still ON". Backup again |
| 5:30 PM | **J** | Post "30 minutes" in Discord + stories. Staff online and in voice |
| 5:55 PM | **J** | Stand at spawn. Start recording: you only get one opening |
| **6:00 PM** | **C** | `console.sh "whitelist off"`, then preflight again: 0 FAIL |
| 6:01 PM | **J** | Join from the second account to prove it's open, **then** post "LIVE" in #announcements and on socials |
| 6:10 PM | **J** | Spawn tour: Capitol, portals, how to claim, `/mayor` |
| 6:00-7:00 PM | **S** | One at spawn answering questions, one on tickets |
| 7:00 PM | **J** | Remind chat: election sign-ups are open (you need 1 hour played and 5 signatures) |
| 8:00 PM | **J** | Post a clip from the opening |
| 10:00 PM | **J + S** | 5 minutes: what broke, what confused people. Send Claude the list |
| 10:30 PM | **C** | Backup. Fix list for the morning. Only crash or dupe fixes go in tonight |

## Go / no-go at 4 PM

| If this is broken | Then |
| --- | --- |
| Can't join, login fails, server crashes, no backup | **Fix it or move the time.** Say so by 5 PM with a new time |
| Lag with only staff online | Fix it or move the time |
| One feature (crates, cosmetics, a menu) | Turn it off and open anyway |
| Discord bot, website, a server list | Open anyway |

## What Claude watches

Claude can only see the VPS while **Remote Control is running there**. **J**: check at 5 PM that it's on, and message Claude in the
launch thread. Between checks Claude isn't looking, so if something feels wrong, say it. Don't wait.

| Check | Fine | Act |
| --- | --- | --- |
| Speed (`/spark tps`) | 19-20 | Under 18 for 5 minutes: run `/spark profiler`, lower view distance |
| Log | No repeating errors | Same error over and over: find the plugin |
| #anticheat | A few flags | It only alerts this week. Staff spectate before punishing |
| Joins | People get past the resource pack and login | Joining and leaving in a minute: check the pack, then login |
| Disk and memory | Under 80% | Clear old logs |

Checks at 6:05, 6:15, 6:30, 7:00, 8:00, 9:00 and 10:30 PM.

## If it goes wrong

- **Raid or dupe:** `/whitelist on` (in game or `/admin`). It stops new joins. Then tell Claude.
- **Crash:** the server restarts by itself. Not back in 3 minutes? Tell Claude, and post the "back soon" message.
- **Nobody comes:** normal for the first hour. Message the beta testers by name. 8 people in one place looks alive, 8 spread out looks dead.

## Messages to paste

**5:30 PM**

```
Veto SMP opens in 30 minutes. 6 PM Amman, 3 PM UTC
IP: play.vetosmp.net (Java 1.21 or newer, cracked is fine)
It's whitelisted until 6, so if you get kicked, you're early. Spawn tour at 6:10
```

**6:01 PM:** the "Launch day" message in `listings-and-announcements.md`.

**Something broke**

```
Server's down for a bit, we know and we're on it. Your stuff is saved. Next update here in 15 minutes
```

**We have to move the time**

```
We're opening at [TIME] instead of 6. Something isn't ready and I'd rather open late than broken. Everyone still starts from zero
```

## The next morning (Sat 2 Jan)

- [ ] **C** Overnight log and backup check, small fixes, restart before noon
- [ ] **J** 6:30 PM: hide the 5 treasure chests. **7:00 PM: first event**
