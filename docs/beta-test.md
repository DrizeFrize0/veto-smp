# Closed beta: 24-30 Dec

The full test list for beta testers (friends + staff). Short messages to send them: `beta-invites.md`. The goal is to **break things now** so they don't break on launch night.
Everything in the beta world gets wiped on 30 Dec. Beta testers keep their account, rank and **Founder** tag.

## Before you join

1. Join the Discord and press **Verify** in #verify
2. Address: `play.vetosmp.net`, Java 1.21+ (ViaVersion lets older versions in too)
3. Accept the resource pack. It's required: the HUD and menus need it
4. Cracked account? `/register <password> <password>`, then `/login <password>` next time.
   Premium account? You're logged in automatically.

## How to report a bug

In Discord, **#support → 🐛 Report a bug**. Each bug gets its own ticket. Write:
- **What you did** (the exact command or click)
- **What happened** vs **what you expected**
- A screenshot or clip if you can, and the time (so staff can find it in the logs)

One bug per ticket. "It's laggy" is useful too: say where you were and what time it was.

## The test list

Do as many as you can. Do them **wrong on purpose** too: wrong numbers, spamming, logging out halfway, full
inventory. That's where bugs hide.

### Day 1: getting in
- [ ] Register/login. Wrong password 3 times. Log in from a second account with the same name
- [ ] `/link` in game, then link in Discord. Did you get $250 once? Unlink and relink: no second $250
- [ ] `/guide` and `/menu`: does every button do something?
- [ ] Spawn: walk to all 6 guides, click every NPC, find 3 hidden presents (`/presents`)
- [ ] All three portals: Wild, Nether, End (End should say **locked**)

### Day 2: land and money
- [ ] Claim land with the golden shovel. Try to break blocks in a friend's claim. `/trust` a friend
- [ ] `/sell hand`, `/sell all`. Do prices make sense?
- [ ] Make a chest shop (QuickShop). Buy from a friend's shop. Buy with not enough money
- [ ] `/ah sell <price>` with something in your hand. Buy a friend's listing. **Log out right after clicking Buy**
- [ ] `/ah mine`: cancel a listing, take it back with a full inventory
- [ ] `/buyhome`, `/sethome` 4 times, `/tpa` a friend, `/tpa` again straight away (cooldown?)

### Day 3: PvP and clans
- [ ] `/pvp` on and off. Hit someone with PvP off. Hit someone, then try `/pvp off` (combat tag)
- [ ] Log out during combat. Did you die?
- [ ] `/clan create`, invite, kick, leave, clan chat `/cc`
- [ ] `/bounty set <friend> 500`, then kill them in PvP. Did you get paid? Try it with an alt on the same Wi-Fi
- [ ] Die with a full inventory: is there a grave? Can someone else loot it?

### Day 4: the town (the main idea of the server)
- [ ] `/laws`: read the rules. Does it make sense to someone new?
- [ ] `/mayor`, `/mayor run <slogan>`, sign for a friend, vote. Sign-ups close at the end of 25 Dec and voting opens 26 Dec. If the
      beta opens later than that, staff run `/mayor admin appoint <player>` so there's a mayor to test with
- [ ] Discord #town-hall: do the buttons work? Does it match the game?
- [ ] Suggest a law (`/laws suggest`) and vote on other ideas
- [ ] Start a recall petition against the beta mayor (if there is one)

### Day 5: everything else
- [ ] `/quests`: finish one. `/crate`: open a key. **Log out mid-open.** Is the key gone?
- [ ] `/vote`: vote on a server list (if staff posted links). Did the reward arrive?
- [ ] `/cosmetics`: buy one, equip it, take it off
- [ ] Discord: `/stats`, `/top`, `/trivia`, levels, a giveaway, a poll
- [ ] Chat from Discord to game and back (#mc-chat)
- [ ] Join with an older Minecraft version (1.20, 1.21)

### Every day
- [ ] Note any lag: where you were and the time
- [ ] Note anything that confused you. "I didn't know what to do" is a bug too

## For staff during beta

- `/vetoac` + Discord #anticheat: Vulcan is alert-only. Write down every false flag (who, which check, what they were doing)
- Lag: `/spark tps`. If it's under 19, `/spark profiler start`, wait 5 minutes, `/spark profiler stop`, post the link
- Every evening, Claude reads the bug tickets and fixes what's real. Close a ticket when it's fixed

## Rewards for testers

- The Founder tag (permanent): everyone who joins before 16 Jan gets it
- Top 3 bug finders: $5,000 in game at launch + a shout-out in #announcements
