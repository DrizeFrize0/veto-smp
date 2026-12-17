# Launch checklist: Season 1

**Ready by Wed 23 Dec. Closed beta 24-30 Dec. Launch Fri 1 Jan 2027, 6 PM Amman time.** First weekly event Sat 2 Jan, 7 PM.

Tick a box by editing this file on GitHub (change `[ ]` to `[x]`). If something slips, cut scope, never the launch date.

Who: **J** = jado (accounts, money, hands in game, people). **C** = Claude.

Updated 17 Dec. Status: everything is built and runs on the Pi demo. The real server doesn't exist yet, so the
critical path is **buy the VPS → install → pregen**. Pregen of a 10k radius takes many hours, so the VPS has to be
bought by **22 Dec** at the latest.

## Done (2-17 Dec)

- [x] VetoCore (mayor + weekly laws, claims money, clans, AH, quests, bounties, crates, hub, HUD, anti-VPN, alts, PvP toggle, End lock, warnings, events, votes, invites, Vulcan alerts, season wipe)
- [x] Discord bot (layout, verify gate, chat bridge, linking, town hall, tickets, automod + AI, levels, trivia, giveaways, live status)
- [x] Website live on vetosmp.net (live data, Town Hall, guide, rules, legal pages, theme switch, changelog)
- [x] Christmas hub, required resource pack, scoreboard + tab, music
- [x] Install script, auto-config, backup script, wipe script, launch preflight check
- [x] Pi demo server + bot + nightly restic snapshots

## Now → 23 Dec: the real server

Step by step: **`docs/vps-install.md`**. Hub: **`docs/hub-move.md`**.

- [ ] **J** Buy the **OVH VPS-3** (Ubuntu 24.04, Frankfurt) with your dad. Send Claude the IP. **By 22 Dec.**
- [ ] **J** Log in once, run `infra/setup/vps-bootstrap.sh`, start Remote Control (`docs/vps-install.md` step 2)
- [ ] **J** Cloudflare: point `play.vetosmp.net` at the VPS IP (A record, **DNS only / grey cloud**). Delete the old `panel.vetosmp.net` record (it points at a dead IP)
- [ ] **C** `infra/setup/install.sh`, first start, `configure.py`, `luckperms-setup.txt`
- [ ] **J** Drop the Vulcan jar into `plugins/` (`docs/manual-plugins.md`)
- [ ] **C** `/vetosetup world`, then `/chunky start` (10k radius, overnight)
- [ ] **C** Move the hub from the Pi (schematic + patches), `/setspawn`, warps, NPCs, showcase
- [ ] **C** Bot moves to the VPS next to the server, `bot.url` set, `/setup` re-run
- [ ] **C** Nightly backup VPS → Pi over Tailscale, plus **one real test restore** (`infra/backup/RESTORE.md`)
- [ ] **J** Copy `~/.restic-pass` off the Pi and the VPS into your password manager (without it the backups can't be opened)
- [ ] **C** Test AuthMe + FastLogin with a cracked and a premium account
- [ ] **C** `python3 infra/setup/preflight.py ~/vetosmp` shows **0 fail**
- [ ] **J** Ask 1-2 trusted friends to be staff. Give them `docs/staff-handbook.md`
- [ ] **J** Record the 30 s trailer (`docs/trailer.md`, now about the mayor + vetoes), post **23 Dec**
- [ ] **J+C** **23 Dec decision point:** anything broken gets cut or turned off, launch date stays

## Closed beta (24-30 Dec)

- [ ] **J** Invite friends + staff (whitelist on) and send them **`docs/beta-test.md`** (what to break, how to report)
- [ ] **C** Fix what breaks. Watch spark for lag and #anticheat for false flags
- [ ] **J** List the server on 2-3 sites (`docs/listings-and-announcements.md`), add each vote link to VetoCore `votes.sites`, press each site's test-vote button
- [ ] **J** Post beta clips + daily countdown
- [ ] **C** **30 Dec:** backup, then `infra/setup/wipe.sh --label beta` (resets worlds, money, claims, shops, votes, the town and its beta election; keeps accounts, ranks, links, Founder tags). Pregen again, re-apply the hub

## Launch day (Fri 1 Jan)

- [ ] **C** Morning: backup taken, `whitelist off`, `white-list=false` + `enforce-whitelist=false`, restart
- [ ] **C** `python3 infra/setup/preflight.py ~/vetosmp --launch` shows **0 fail**
- [ ] **J** 5:30 PM: announcement in Discord + all socials with the season end date (15 April)
- [ ] **J** 6 PM: open. Be online with staff for the first 4 hours
- [ ] **C** Watch logs, TPS and #anticheat all evening
- [ ] **J** Sat 2 Jan, 7 PM: first weekly event (Treasure hunt)

## Launch week (2-8 Jan)

- [ ] **C** Review Vulcan alerts. If no false flags, set `anticheat.punish: true`
- [ ] **J** Post player highlight clips. Track which hook gets the most views
- [ ] **J** First weekly law drops Fri 8 Jan at noon; the mayor election runs 22 Jan → end of month
- [ ] **C** Founder window closes 16 Jan: check the Founder count

## Targets

| Target | By |
| --- | --- |
| 25+ unique players | End of launch week |
| 8-10 online at peak | Week 2 |
| 10+ active weekly | Week 6 |
