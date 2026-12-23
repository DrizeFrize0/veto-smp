# Veto SMP: rework direction, roadmap and design package

Status: **direction approved by jado on 8 Dec 2026** (all 6 cards, recommended options). Phase 0 in progress.
Evidence for every "now" statement is in [AUDIT.md](AUDIT.md). Diagrams are in [design/](design/) and are made by `design/make_diagrams.py` (concept diagrams, not renders of a real build).

## The direction in five lines

1. **Ship what's built before adding more.** Half the "ugly" screenshots are an old plugin, a missing pack and a weather flag. Phase 0 fixes them in a day.
2. **Keep Mayor's Square.** The layout (tree → plaza → mansion) is right and the mayor is the server's whole idea. Rework the finish, not the plan.
3. **One visual language:** dark spruce/dark oak frames, calcite + snow, warm lantern light, gold only for "important" (mayor, #1), ice-blue for Veto UI. Christmas red/green only as accents (garlands, ribbons, presents).
4. **Display entities, owned by VetoCore**, replace floating DecentHolograms: text sits *on* a surface, sized to it; floating items/blocks only where they explain something.
5. **Every feature passes the quality gate** (8 categories ≥ 4/5) in game, with the pack on, before it's called done.

---

## Roadmap

Launch Fri 1 Jan 2027, 6 PM Amman; "ready" target 23 Dec. 15 days. Estimates are Claude working days; ✋ = needs jado.

| # | Piece | Depends on | Est. | Acceptance criteria |
| --- | --- | --- | --- | --- |
| **P0** | **Deploy + safety** | – | 1 | Pi runs VetoCore 0.12 + bot 0.8; pack served and `require-resource-pack=true`; no □ anywhere; `/mayor` works; notice board placeholders resolve; 10 warps land where named; nightly restic backup runs and a restore is tested; RCON bound to 127.0.0.1; whitelist back on until AuthMe passes a test (✋ approve the security changes); PR #31 rebased |
| P0b | Fix broken plugins | P0 | 0.5 | `/clan` opens (SimpleClans update or replacement ✋), Essentials snapshot tested on staging, `%server_max_players%` in TAB, AdvancedPortals + playerstats expansion removed, 9 NPCs skinned, MineSkin key (✋) |
| P1 | Hub finish pass | P0 | 1.5 | weather fixed; cliff terraced; plaza paving recoloured; pets ≥3 blocks from guides; gold block by mayor gone; all edges blended; screenshot set from 6 standard viewpoints scores ≥4 |
| P2 | Display module in VetoCore (`showcase`) | P0 | 1 | text/item/block displays from a YAML file, tagged + cleaned on disable, no dupes after `/reload confirm`, chunk reload or restart; 1 shared update task; entity count logged |
| P3 | Leaderboards + notice board | P2 | 1 | built as in §3/§8; text fits panel at GUI scale 2–4, readable at 8 blocks; values refresh ≤60 s |
| P4 | Navigation | P2, decision | 1 | every destination tested (wild, nether, end lock, mansion, market); old route kept until new one passes |
| P5 | Mayor's House exterior | P1 | 2 | bays, chimneys with smoke, working clock (±1 min Amman time), entry + landscaping |
| P6 | Mayor's House interior | P5 | 2 | 10 rooms per plan, each with one focal point and real-scale furniture; reuses #31's good rooms |
| P7 | AFK gift factory | P2 | 2 | runs only with players nearby; ≤60 entities; no MSPT spike >2 ms; survives restart/chunk unload with no duplicates |
| P8 | TAB/scoreboard/menu polish | P0 | 1 | #30 HUD verified in game; long names (16 chars) + all ranks fit; same look in menus |
| P9 | Crate area | crates plugin jar ✋ | 1.5 | built around the real plugin's events; previews, open, reward, permission flow tested |
| P10 | Production move (OVH) | money ✋ (~23 Dec) | 1 | world + configs restored from backup onto OVH; play.vetosmp.net resolves; backups to the Pi |

Order if time runs short: P0 → P0b → P1 → P3 → P5 → P8 → P10 → P4 → P7 → P6 → P9. P0–P3 + P5 + P8 + P10 is the minimum good launch.

---

## 1. Hub: Mayor's Square ([design/hub-plan.png](design/hub-plan.png))

**Now**: strong plan, weak finish. Grey ring paving, sheer cliff from the paste, attractions far apart (portals 86 blocks out), clutter by the guides, constant snow.

**Concept**: "A small mountain town at midnight on Christmas Eve." Warm windows, lanterns on spruce posts, packed-snow paths edged with spruce slabs, and the tree as the one bright landmark.

- **Plan**: keep all positions; pull navigation in to the plaza's east edge (§4); new gift factory in the empty NE corner; leaderboards become an arc of monuments facing the plaza.
- **Palette**: paths = snow + packed mud/path blocks edged in spruce slabs; plaza = calcite + polished diorite + spruce inlays (no grey-on-grey); structures = dark oak/spruce frames, stripped spruce trim, deepslate tiles for plinths; accents = gold (mayor), red/green (garland only).
- **Lighting**: lanterns at 8-block spacing on paths, soul lanterns only near ice (brand blue); windows lit from inside; tree is the brightest thing.
- **Weather**: `weather-lock` → clear. Snow stays on the ground; falling snow only as a light particle drift near the tree and gate (VetoCore, players within 32 blocks). Option to keep vanilla snowfall (question 2).
- **Edges**: the north-west cliff gets terraced with stepped stone, spruce, boulders and snow layers so it reads as a mountain slope.
- **NPCs**: guides stay in the half ring; pets ≥3 blocks away and on their own "spots" (fox by the market, wolf at the rink…).
- **Acceptance**: 6 standard screenshots (arrival, plaza from tree, mansion approach, east edge, cliff, aerial) all ≥4/5.

## 2. Mayor's House ([design/mansion-plans.png](design/mansion-plans.png))

**Now**: 61×37 box, flat front with ~30 identical windows, one roof plane, white box clock tower, thin chimneys, four red wool stripes. Inside on main: one empty hall. PR #31: 15 rooms, several sparse.

**Concept**: "A town hall you'd actually want to be elected to." Same footprint (no ground re-paste), new front and roof, fewer and better rooms.

- **Elevation**: centre pavilion steps 3 blocks forward with its own gable and the speech balcony; wings set back; dormers break the roof; window rhythm changes per floor (arched / paired / dormer).
- **Chimneys**: two 3×3 brick stacks rising through the ridge, stone cap, hidden campfire under a grate → smoke visible from the plaza. Connected to the living-room and master-suite fireplaces below.
- **Clock**: 7×7 calcite dial, 12 hour marks, two BlockDisplay hands driven by Amman time, 1 update/min. Test: matches real time within a minute.
- **Rooms** (each has a job): ground = entrance, living room (5-wide fireplace, sofas in a U), grand hall + double stair, mayor's office (vault hatch), bar (shelves, 8 stools), kitchen + dining (10 seats). First = council chamber (14-seat table, voting booths), library, Hall of Mayors gallery, ballroom. Top = master suite + ensuite, 2 guest rooms + bath, games room → roof terrace with hot tub.
- **Reuse from #31**: chandelier, library, hot tub, games room hatch, hidden presents. Drop food court, banquet rows, 4 guest rooms.
- **Acceptance**: every room has a focal point and 2-block walkways; no lanterns-on-a-grid lighting; facade passes "distant silhouette" and "approach" views.

## 3. Leaderboards ([design/leaderboards.png](design/leaderboards.png))

**Now**: three 9×12 blue-ice walls, 12 lines of tiny text floating 1.6 blocks in front.

**Concept**: three 7-wide, 10-tall dark-oak monuments with a deepslate-tile face (5×5 text area), little roof + lanterns, a copper plaque with the #1 player's head, and a slowly turning item above that says what the board is (clock = playtime, sword = fighters, gold coin = richest).
- Title + top 5 (not 10); "you are #N" shown on click (Interaction entity) instead of a long list.
- TextDisplay: scale ~0.9, line width fitted, no background, 0.02 blocks off the face, brightness fixed so it's readable at midnight. Exact scale tuned in game at GUI scale 2, 3, 4.
- Updates every 60 s (data changes slowly).

## 4. Navigation ([design/navigation.png](design/navigation.png))

**Now**: 3 water arches 86 blocks east; warps broken; AdvancedPortals unused.

**Options** (question 1): **A** destination plinths at the plaza's east edge (recommended), **B** rebuilt grand gates in the same place, **C** menu only. For A: floating BlockDisplay of the world (grass / magma / cracked ice for the locked End), step on the ring or click → 3 s channel → teleport. The old strip becomes a "Wild Gate" photo spot, not deleted until A is tested.

## 5. AFK area: Santa's gift factory ([design/afk-factory.png](design/afk-factory.png))

~41×27, two storeys, NE corner. Toy benches → paint/wrap → sorting → sleigh bay, watched from a fireside lounge and Santa's mezzanine office.
- Motion: ~40 ItemDisplays moved by one VetoCore task every 10 ticks with matching interpolation; elves are NPCs with arm-swing; sleigh leaves every 10 min.
- Runs only while a player is within 48 blocks; entities tagged `veto:factory`, cleaned on disable, rebuilt on enable.
- Reward question (question 4): none / "Nice List" points with a cap / keys.

## 6. Crates

Waiting on the plugin jar and docs (✋). Design intent: a small "Present Vault" by the market: dark-oak vault doors, a present per crate type on a plinth, the opening shown on a display in front of the vault, not a particle storm. Built only around the plugin's real events once known. Remove VetoCore's own crates then, so there's one system.

## 7. Resource pack, TAB, scoreboard

Don't redesign before we've *seen* PR #30 in game; it was never deployed. P8 = deploy it, test with long names/all ranks/GUI scales 2–4/26.3 + one older Via client, then fix what fails. Shared rules for all UI: Pixelify-style pixel glyphs, ice-blue panel, gold for one highlight per panel, 1 icon per line, consistent left padding. Bump `pack.mcmeta` to the real 26.3 format.

## 8. Notice board, clocks, NPCs, small details ([design/notice-board.png](design/notice-board.png))

- Notice board: 12×8 board with a roof, 3 pinned sheets (mayor big; this week's rule; election), each with its own TextDisplay *on* the paper, red string between sheets, click → `/mayor`.
- Clocks: one real clock (mansion), the rest decorative but still clock-shaped.
- NPCs: face the path players arrive on, 1 block off the path, label ≤2 lines at eye height.
- Seating: every bench faces something (tree, rink, fireplace).

## 9. Quality gate (used for every piece)

Score 1–5: composition, proportion, depth/materials, theme, lighting/readability, flow, function, performance. Anything <4 gets reworked. What can't be tested (e.g. client FPS on a weak PC) is marked "unverified", not passed. In-game screenshots need a client: either jado takes the 6 standard shots per piece, or we set up a headless client bot (later).

---

## Decisions for jado

Answered 8 Dec 2026 (tap cards). **Bold = chosen.**

1. Navigation: **A plinths** / B rebuilt gates / C menu only
2. Hub weather: **clear sky + light snow near the tree** / constant snowfall (today) / normal weather
3. Mansion: **new front + reworked #31 interior** / just polish what's there / new building
4. AFK reward: **Nice List points, capped, no money** / no reward / crate keys
5. Holograms: **VetoCore display entities** / FancyHolograms plugin / keep DecentHolograms
6. Direction + security: **approve, start Phase 0 with whitelist on + RCON local-only** / approve without security changes / change direction
