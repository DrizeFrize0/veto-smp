# Launch checklist: Season 1

**Ready by Wed 23 Dec. Closed beta 24-30 Dec. Launch Sat 2 Jan 2027, 6 PM Amman time.**

Tick a box by editing this file on GitHub (change `[ ]` to `[x]`). If a week slips, cut scope from the next week, never the launch date.

Who: **J** = jado (small, non-technical or needs your hands/accounts). **C** = Claude.

## Already done (Dec 2-5)

- [x] Plan, rules, staff handbook, brand kit, trailer script, server-list texts
- [x] VetoCore: linking, bot API, seasons, Veto Vote, Founder tag, PvP toggle + combat tag, anti-VPN + alt alerts, End lock, warnings, world setup, weekly events, Vulcan alerts, server-list vote rewards
- [x] Discord bot: layout, verify gate, chat bridge, linking, stats, tickets, automod + AI moderation, levels, giveaways
- [x] Install script, auto-config, backups script, landing page, resource pack
- [x] Demo server + bot running on the Pi

## This week (5-11 Dec): decide and get accounts ready

- [ ] **J** Merge open PRs (I ask on a card each time)
- [ ] **J** Decide where the real server runs (Oracle free VM vs paid VPS vs Pi). Needed by **15 Dec** so pregen has time
- [ ] **J** Check you own `vetosmp.net` and do the Cloudflare steps in `site/README.md` (10 min). Site + resource pack need it
- [ ] **J** Drop the Vulcan jar and SimpleClans jar into the Pi's `plugins/` folder (`docs/manual-plugins.md`)
- [ ] **J** Ask 1-2 trusted friends to be staff. Give them `docs/staff-handbook.md`
- [ ] **J** Post the dev-log clips from `posts-week1.md` (3-4 a week)
- [ ] **C** Spawn redo (separate thread) and paste on the Pi
- [ ] **C** Pi check of VetoCore 0.7: test vote, `/sell hand`, `/buyclaimblocks`

## Week 2 (12-18 Dec): real server base

- [ ] **C** Install on the real machine with `infra/setup/install.sh`, then `configure.py`
- [ ] **C** Run `infra/server/luckperms-setup.txt` (ranks, perms, Founder)
- [ ] **C** `/vetosetup world`, then `/chunky start` (10k radius takes many hours on ARM: start it before you sleep)
- [ ] **C** Bot moved next to the server, `/setup` re-run, `bot.url` set
- [ ] **C** Nightly backup to the Pi + **one real test restore** (`infra/backup/RESTORE.md`)
- [ ] **J** Point `play.vetosmp.net` at the server IP in Cloudflare (DNS only, grey cloud)
- [ ] **C** Turn the required resource pack back on once vetosmp.net serves it
- [ ] **C** Paste the spawn, set `/setspawn`, `/warp events`, newbies spawn

## Week 3 (19-23 Dec): build and polish

- [ ] **J** Polish spawn with friends (record it for the hub-reveal clip)
- [ ] **C** Test AuthMe with a cracked and a premium account
- [ ] **J** Record the 30 s trailer (`docs/trailer.md`), post **23 Dec**
- [ ] **C** Check config dates: `founder.until` 16 Jan, `events.first` 2 Jan, `season.end-date` mid-April
- [ ] **J+C** **23 Dec decision point:** anything broken gets cut or replaced, launch date stays

## Closed beta (24-30 Dec)

- [ ] **J** Invite friends + staff (whitelist on). Ask them to break: claims, shops, `/pvp`, login, `/link`, `/sell`, tickets
- [ ] **C** Fix what breaks. Watch spark for lag and Vulcan for false flags
- [ ] **J** List the server on 2-3 sites (`docs/listings-and-announcements.md`), add each vote link to VetoCore `votes.sites`, press each site's test-vote button
- [ ] **J** Post beta clips + daily countdown
- [ ] **C** **30 Dec:** backup, then `infra/setup/wipe.sh --label beta` (resets worlds, money, claims, shops, votes; keeps accounts, ranks, links, Founder tags). Re-run pregen, paste spawn again

## Launch day (Sat 2 Jan)

- [ ] **C** Morning: whitelist off (`whitelist off` + `enforce-whitelist=false`), backup taken, restart
- [ ] **J** 5:30 PM: announcement in Discord + all socials with the season end date
- [ ] **J** 6 PM: open. Be online with staff for the first 4 hours
- [ ] **C** Watch logs, TPS and #anticheat all evening
- [ ] **J** First weekly event at 7 PM (Treasure hunt)

## Launch week (3-9 Jan)

- [ ] **C** Review Vulcan alerts. If no false flags, set `anticheat.punish: true`
- [ ] **J** Post player highlight clips. Track which hook gets the most views
- [ ] **J** First Veto Vote opens by itself Sunday 12 PM; result drops after the Saturday event. Switch the winner on.
- [ ] **C** Founder window closes 16 Jan: check the Founder count

## Targets

| Target | By |
| --- | --- |
| 25+ unique players | End of launch week |
| 8-10 online at peak | Week 2 |
| 10+ active weekly | Week 6 |
