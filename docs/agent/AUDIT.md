# Veto SMP: full audit (phase 1)

Date: 8 Dec 2026. Read-only: nothing on the server, world or repo was changed to write this.
Sources: `origin/main` at `8b0de49`, GitHub PRs/releases/CI, a read-only pass over the Pi (files, `ps`, `ss`, logs, plugin data folders), and jado's in-game screenshots from 8 Dec.
Not verified (needs RCON reads or a client): live TPS/MSPT, entity counts, `papi parse`, how anything looks with the pack actually loaded.

Design proposals are in [DESIGN.md](DESIGN.md). Current state in one page: [WORK_STATE.md](WORK_STATE.md).

---

## 0. The headline

Most of what looked bad in the 8 Dec screenshots is **not a design problem, it's a deployment problem**:

| What the screenshot shows | Real cause |
| --- | --- |
| Boxes (□) instead of icons in scoreboard and TAB | The resource pack isn't loading. `server.properties` points to `http://<tailscale>:8790/VetoSMP.zip`, nothing listens on 8790, and `require-resource-pack=false`, so players join without it. |
| `%vetocore_mayor%` etc. raw on the notice board | The Pi runs **VetoCore 0.11.0**. The mayor placeholders arrived in **0.12.0** (PR #27). |
| "Unknown command /mayor" | Same: 0.11 has no `/mayor`. |
| `%maxplayers%` raw in the TAB footer | Not a TAB built-in on this version; use `%server_max_players%` (PAPI Server expansion, already downloaded). |
| Snow so thick it hides the scene | WorldGuard region `spawn` has `weather-lock: rain` over the whole 195×195 hub, so it snows nonstop. |
| Black/default NPC skins | 9 NPCs have no skin; the mayor uses an offline-mode player skin; MineSkin has no API key. |

The rest (leaderboards, notice board, facade, chimneys, clock, terrain cliff) **is** design, and DESIGN.md covers it.

---

## 1. Architecture and environment (verified)

| Piece | Where | State |
| --- | --- | --- |
| Monorepo | `DrizeFrize0/veto-smp`, public | `main` = `8b0de49`. 30 PRs merged (#1–#30), **#31 open and conflicting** |
| VetoCore (Java plugin) | `core/` | 0.12.0 on main, ~13k lines, 34 packages. CI builds + publishes `VetoCore.jar` to release `vetocore-latest` on every merge (last: 8 Dec 14:07 UTC) |
| Discord bot (TS, discord.js) | `bot/` | 0.8.0 on main, ~5.6k lines. Runs in Docker on the Pi as **0.7.2** (image built 7 Dec) |
| Website | `site/` + `functions/api` on Cloudflare Pages | vetosmp.net. Live data comes from the bot through `/api/live`. Not reachable from this audit's network; not re-verified |
| Resource pack | `resourcepack/` (Python build scripts → zip) | Main has the PR #30 HUD (`sha1 5f1145…`); Pi serves an older zip (`c8a396…`) |
| Spawn | `spawn/build_xmas_hub.py` → `.schem` + `hub-commands.txt` | Mayor's Square pasted on the Pi world at 44,94,919 |
| Install / config | `infra/setup/install.sh`, `configure.py` | Purpur 26.3, Java 25, Modrinth + GitHub plugin downloads |
| Backups | `infra/backup/backup.sh` (restic) | **Never scheduled.** See §8 |
| CI | `.github/workflows/{core,bot,site,infra,coreprotect}.yml` | All green on `8b0de49` |

**Runtime (Pi 5, 8 GB, "jados-pi")**
- `vetosmp.service` (systemd), `/home/jado/vetosmp`, Purpur **26.3-2661**, OpenJDK **25.0.5**, `-Xmx3224M`, Aikar flags. Up since 13:54 on 8 Dec.
- One world `world` (376 MB, 26.x `dimensions/` layout). World spawn 44,94,919. Border centre 0.5,0.5, 20,000 wide (matches the plan).
- Memory: Java uses 3.66 GiB; the Pi has **355 MiB free and swap 100% full**. Other containers on the Pi: llama.cpp (AtomBox AI), convertx, discopanel, tailscale.
- A **Codex agent** also runs on the Pi and wrote `AGENTS.md` and `docs/PROJECT_STATE.md` (untracked) in `~/vetosmp-repo`.
- Pi repo checkout: branch `xmas-hub-pr29` at `f1b0877` (unpushed, but its fixes are in PR #31), plus uncommitted `infra.yml` and `server.properties` edits.

**Production hosting**: memory says jado decided OVH VPS-3 on 8 Dec, to buy around 23 Dec. The repo (`install.sh`, docs) still talks about Oracle. Treat hosting as **decided but not bought**; docs need updating.

**Agent files the rework prompt expects**: `CLAUDE.md`, `docs/agent/PROJECT_BRIEF.md`, `docs/agent/WORK_STATE.md`, `/server-audit`, `/visual-quality` don't exist anywhere (repo, any branch, Pi). This PR adds `docs/agent/`. The two skills were never supplied.

## 2. Plugin / compatibility matrix (Pi, 28 jars)

| Plugin | Version | 26.3 status | Verdict |
| --- | --- | --- | --- |
| Purpur | 26.3-2661 | target | ok |
| VetoCore | 0.11.0 (main 0.12.0) | ours | **update** |
| LuckPerms | 5.5.71 | ok | keep |
| EssentialsX / Chat / Spawn | 2.22.0 | release notes name 26.1.2; README lists 26.3; logs "unsupported server version" | runs; **test 2.22.1 snapshot** on staging |
| AuthMe ReReloaded | 5.7.0-FORK-b53 | ok in use | keep (offline mode needs it) |
| VaultUnlocked | 2.20.3 | ok | keep |
| PlaceholderAPI | 2.12.3 | ok | keep; remove the `playerstats` expansion (plugin missing) |
| TAB | 6.2.1 | ok | keep; config is the pre-#30 one |
| WorldEdit / WorldGuard | 7.4.6 / 7.0.21 | ok | keep |
| GriefPrevention | 16.18.8 | ok | keep |
| **SimpleClans** | 2.19.2 | **broken**: bundled XSeries can't parse "26.3" (`NumberFormatException ".3"`), `/clan` GUI crashes; also "WorldGuard6Provider" error | **replace or update**. Clans guide NPC leads straight into the crash |
| QuickShop-Hikari | 6.3.0.4 | ok (Crowdin OTA warning only) | keep |
| FancyNpcs | 2.12.1 | ok (needs `--location`) | keep |
| **DecentHolograms** | 2.10.2 | listed up to 26.1.2; armor-stand based | **replace** with display entities (VetoCore-native or FancyHolograms, which lists 26.3) |
| **AdvancedPortals** | 2.8.1 | portals/ folder empty | **remove** (VetoCore `/hubportal` does it) |
| Multiverse-Core | 5.8.2 | ok | keep only if more worlds are planned |
| ViaVersion / ViaBackwards | 5.12.3 | ok | keep |
| Simple Voice Chat | 2.6.25 | ok (offline-mode encryption warning) | keep |
| SkinsRestorer | 15.12.6 | ok, but no MineSkin key | add key |
| Skript | 2.17.2 | ok | keep, but move scripts into VetoCore over time |
| Vulcan | 2.9.7.30 (paid) | ok | keep, alert-only at launch |
| packetevents | 2.14.0 | ok | keep (Vulcan) |
| CoreProtect | 25.0 dev (our CI build) | no official 26.3 build | keep, rebuild weekly |
| Chunky | 1.5.66 | ok | keep |
| NuVotifier | 2.7.3 | ok | keep |
| GMusic | 2.5.2 | staged, not installed | decide in PR #31 |
| spark | (Purpur built-in) | 8× "timed out waiting for world statistics" during the paste | watch |

**Duplicates / overlaps**: crates (VetoCore has built-in crates from PR #22, and jado plans to buy a crates plugin), portals (AdvancedPortals + VetoCore), holograms (DecentHolograms + the display entities we'd add).

**Resource pack format**: 26.3 uses pack version 97.1 ([26.3 pre-release 1 notes](https://www.minecraft.net/en-us/article/minecraft-26-3-pre-release-1)). Our `pack.mcmeta` says 46 with a range up to 999, so it loads by range. Bump `min_format` to the real target and test sprite paths on a 26.3 client.

## 3. World / build inventory (Mayor's Square, world `world`)

Hub centre 44,94,919. WorldGuard `spawn` region -53,84,792 → 141,171,986, flags: time-lock 18000 (midnight), weather-lock rain, no pvp/mobs/fall/drops/pearls/melt.

| Place | Coordinates | Purpose | Worst problem (severity) |
| --- | --- | --- | --- |
| Spawn + 6 guides | 44,94,919; guides 35–53, 910–922 | arrival, first steps | pets touching guides (fox at shop/crate elf, wolf at shop) = clutter (**med**); Clans guide → crash (**high**) |
| Christmas tree + parkour | 44,~94,890 | focal point | strong; keep (**ok**) |
| Mayor's Mansion | front wall z≈838, x14..74 (61 × 37) | the mayor's home, balcony speeches | flat 61-block facade, ~30 identical windows, white box clock tower, chimneys don't read, red wool stripes; interior is an empty hall on main, #31 adds rooms (**high**) |
| Mayor NPC | 36.5,94,841.5 | `/mayor` | black skin, gold block jammed beside it, command missing (**high**) |
| Notice board | holo 7.5,100.4,846.6 | town news | random wool squares + raw placeholders (**high**) |
| Hall of Fame | holos 84.5/98.5/112.5, 104.6, 846.6 | 3 leaderboards | 9×12 blue-ice walls with tiny 12-line text (**high**) |
| Portals | x130, z862–916 | wild / nether / end | 86 blocks from spawn, water-in-frame look; End is message-only (**med**) |
| Warps (10) | all at 44.5,94,919.5 | `/warp` | **all broken**: saved at spawn because the setup ran over RCON (**high**) |
| Ice rink, toboggan, snowball arena, market, Letters to Santa | see `spawn/README.md` | fun | read well in renders; not checked in game |
| Hub edges | north-west | terrain | paste cut a sheer flat stone cliff (screenshot 5) (**high**) |
| Plaza paving | ring around tree | — | grey on grey, bare stone feel (**med**) |
| AFK area | — | — | **doesn't exist** |
| Crate area | crate elf at 50.5,910.5 | `/crates` (VetoCore) | no physical crate area; plugin choice pending |

NPCs: 24 FancyNpcs (6 guides, mayor, banker, crate elf, postie, cocoa, toboggan elf, snowball elf, 3 carolers, 8 pets). Holograms: 27 DecentHolograms (list in WORK_STATE). Presents: 11.

**Frozen Rotunda vs Mayor's Square**: the Rotunda stood at the same spot and was replaced by the Mayor's Square paste on 8 Dec (`pre-xmas-hub` tarball is the last copy). Mayor's Square is current.

## 4. Resource pack and custom UI

- 15 KB-ish pack: 12 icon glyphs (``…), 15 rank badges (``…), HUD hearts/hunger, 8 custom items (hats, trophies, snow globe, medal), 2 menu backgrounds (chest3/chest6). PR #30 adds a pack-drawn Christmas scoreboard + TAB (previews: `design/tab-christmas.png`, `design/scoreboard-christmas-vs-winter.png`).
- **Not deployed**: Pi serves the pre-#30 zip, pack server not running, pack not required. Nobody has ever seen #30 in game.
- **Repo vs Pi drift**: repo `server.properties` = `https://vetosmp.net/pack/VetoSMP.zip`, required, whitelist on. Pi = Tailscale URL, not required, whitelist off.
- No fallback check: when the pack is missing, glyphs show as □. With the pack *required* this can't happen, which is the point.
- Not verified: glyph spacing/clipping at GUI scales 2–4, long names, menu alignment, item models in hand. All need a real client with the pack.

## 5. TAB / scoreboard / holograms / leaderboards / portals

- **TAB (live)**: header logo glyph + "VETO SMP" + season days; footer online/ping + IP/Discord. Scoreboard "veto": 11 lines (balance, clan, claims, PvP, bounty, online, event, season, IP). `%maxplayers%` unparsed. Bossbar/layout off but still hold sample text.
- **Holograms**: DecentHolograms text floats in front of panels at fixed heights, sizes not related to the panels behind them.
- **Leaderboards**: `%vetocore_top_<key>_<n>%` 1–10 for playtime, kills, coins. Playtime/kills were empty because 26.x stores stats in `world/players/stats` (fixed in #31, not deployed).
- **Portals**: VetoCore `/hubportal` boxes (wild → `tpr world`, nether → `tpr world_nether`, end → message). Nether destination untested on the 26.x dimension layout.

## 6. Hub and Mayor's House

See DESIGN.md §1–2. Short version: the hub *layout* is right (tree focal point, mansion behind, ring plaza, attractions around); its *finish* is weak: grey paving, bare edges, cliff, clutter, and three badly designed features (leaderboards, notice board, mansion front). The mansion on main is a shell; #31's interior adds 15 rooms but several are sparse/oversized (food court, banquet rows).

## 7. AFK area and crate readiness

- AFK: nothing exists. Design in DESIGN.md §5.
- Crates: VetoCore already has crates (`core/.../crates/`, vote keys, `/crates`, crate elf). jado plans a paid crates plugin. **Missing input: the plugin jar + its docs.** Until then: design only, and decide whether VetoCore crates get removed when it arrives (recommended, to avoid two systems).

## 8. Website / bot / deployment / backup / release

| Area | Finding | Severity |
| --- | --- | --- |
| Backups | No cron/systemd timer for VetoSMP. `~/.veto-backup.env` missing, target SFTP host `vetopi` undefined. Only 3 manual tarballs in `~` (latest `pre-xmas-hub` 8 Dec 13:50) | **critical** |
| Security | `online-mode=false` with **whitelist off**, AuthMe untested; RCON listening on **all interfaces** (25575); Votifier on all interfaces (normal). Home Wi-Fi/Tailscale only, so not internet-exposed today | **high** (before any public IP) |
| Memory | Pi out of RAM + swap full with AtomBox llama.cpp running | **high** for the demo; irrelevant on OVH |
| Deploy gap | Pi: VetoCore 0.11, bot 0.7.2, pre-#30 pack, pre-#30 TAB config. Main: 0.12 / 0.8 / #30 | **high** |
| Two agents | Codex on the Pi edits the same repo checkout | **med** |
| Bot | ~60× "Changelog check failed: fetch failed" (no GITHUB_TOKEN / DNS override to 127.0.0.1), reconnect listener leak (11 listeners on WebSocketShard), AI moderation off (no key) | **med** |
| Docs drift | docs say bot port 3000 (it's 3005); install/docs still Oracle; warps/README assume in-game teleports that RCON can't do | **low** |
| Release | `vetocore-latest` is a rolling prerelease; no tagged versions, so a bad merge goes straight to the next install | **med** |
| VetoCore API | one `TimeoutException` at `ApiServer.players` (8 Dec 13:58) | **low** |

## 9. Unfinished work

**Confirmed, still relevant**
1. PR #31 (mansion interior, hologram lift, `--location` NPCs, 26.x stats path, GMusic): open, conflicts with main on `core/build.gradle.kts` + `VetoCore.java` (0.11.1 vs 0.12.0). Rebase needed.
2. Deploy main to the Pi (VetoCore 0.12, bot 0.8, #30 pack + TAB config) and run the mayor setup lines (`luckperms-setup.txt`, `/setup`, `/mayor admin setmansion`).
3. Backups (restic → Pi/off-site), then production host (OVH VPS-3, ~23 Dec).
4. AuthMe test → then decide whitelist/online-mode policy for launch.
5. SimpleClans fix/replacement.
6. jado's hands-on items: MineSkin key, Discord `/setup` after bot update, crates plugin jar.

**Stale / conflicting notes (don't act on these)**
- "Oracle free" hosting (dropped 8 Dec → OVH).
- "Weekly Veto Vote" (replaced by the mayor system in #27).
- Frozen harbour / Frozen Rotunda spawn (replaced by Mayor's Square).
- Spawn v2 local commit `42baee0` on branch `claude/project-thread-vcr95a` (superseded by #29).
- "AdvancedBan", "PvPManager", "Grim", "LibreLogin", "AntiVPN/AltDetector" in the old plan (replaced by VetoCore / Vulcan / AuthMe).
- Codex's `docs/PROJECT_STATE.md` says origin/main is `cab8487` (now `8b0de49`).
