# Weekly events

One event every weekend, Saturday at 7 PM Amman time (good for Europe too). Rotate through the 8 below, then repeat. Each one is under an hour and needs one host.

| # | Event | How it works | Prize | Setup |
| --- | --- | --- | --- | --- |
| 1 | **Build battle** | 30 minutes to build a theme (e.g. "a tiny castle") in a flat plot. Players vote with /vote or Discord reactions. | $2,000 + Hall of Fame sign | Flat plot area with 10 marked 15x15 plots, near spawn |
| 2 | **Treasure hunt** | 5 chests hidden around spawn and the nearby wilds. Clues drop in chat every 5 minutes. | Whatever's in the chests (diamonds, enchanted books) | Host hides chests 30 minutes before |
| 3 | **PvP tournament** | 1v1 brackets in the arena, kit provided, best of 1, finals best of 3. Players keep their own stuff. | $3,000 + "Champion" tag for a week | Arena at spawn, a kit called `pvpkit` |
| 4 | **Boat race** | Ice-track race, 3 laps. Top 3 win. | $1,500 / $1,000 / $500 | Ice track built once, reused every time |
| 5 | **Clan war** | Clans fight to hold a flag (a beacon) in the arena for 15 minutes in total. | $5,000 to the clan bank + leaderboard points | Arena with a centre point |
| 6 | **Mob hunt** | 45 minutes. Most mob kills, tracked by a scoreboard. | $2,000 | `/scoreboard objectives add mobkills totalKillCount` |
| 7 | **Hide and seek** | Hiders get 2 minutes in the hub, then 2 seekers hunt. The last hider wins. | $1,500 | Hub, glowing effect on seekers |
| 8 | **Market day** | Everyone sets up stalls on market street for one hour, with no shop fees. Best stall voted. | Free shop plot for a month | Market street |

## Big one-off events

| When | Event |
| --- | --- |
| Launch day, Sat 2 Jan | Spawn tour at launch +10 min, then the first event: treasure hunt (easy, everyone can join) |
| Week 4-6 | **End opening race**: an admin runs `/endgate open` live (title + sound for everyone, @everyone in #announcements), first clan to kill the dragon wins the trophy item + Discord role |
| Last week of the season | Final clan war + Hall of Fame ceremony at spawn, then the reset announcement |

## Host checklist

- [ ] Post in #announcements 2 days before (use the template below)
- [ ] Remind in game 10 minutes before with `/broadcast`
- [ ] Record it (good TikTok clips)
- [ ] Hand out prizes with `/eco give` and post the winners in Discord

## Announcement template

```
🏆 EVENT: [Name] — Saturday 7 PM (Amman) / 4 PM (UK)
[One line on how it works]
Prize: [prize]
Meet at /warp events. See you there!
```

## Veto Vote modifiers (automatic, 3 a week)

VetoCore runs the vote by itself (`veto-vote` in config.yml). It opens Sunday 12 PM Amman with 3 random picks from the pool below, and closes 90 minutes after the Saturday event starts (about 8:30 PM), so the result drops right after the event while everyone is still on. Everyone sees the winner as a title, and Discord gets it too. Staff then switch the winner on for the week. `/veto start A | B | C` and `/veto end` still work by hand; a vote opened by hand also closes after the next event.


Double ore drops · No phantoms · Double XP · Keep inventory · Faster crops · Half-price shop fees · PvP arena weekend · Peaceful nights (no mob spawns at night near beds) · Double mob drops · Free /tpa (no cooldown)
