# The Frost Vault (new spawn, picked 21 Dec 2026)

![Arriving](renders/vault-arrive.jpg)

A city inside a glacier, 189 x 195 blocks and 83 high, completely underground. You arrive facing north: six guides, then the law stone between two giant crystals, then the Capitol cut into the far wall.

`build_frost_vault.py` makes everything: `patches/frost-vault.schem`, `hub-commands-vault.txt` (NPCs, holograms, warps, region, portals, presents), `showcase-vault.yml` (boards, law stone, signs, floating items), `vault-homes.yml` (the 16 rentable houses) and `renders/vault-*.jpg`. It also tests itself: every shop, room, ledge, present and NPC has to be reachable on foot and bright enough, nothing may float, overlap or block a door or window, and a house emptied by a tenant must still be closed. `render_vault.py [names] [--draft]` redraws only the pictures. They use the game's own light (no shaders), plain colours instead of real textures, and made-up names on the boards.

| Where (from the spawn point) | What |
| --- | --- |
| 0, 0 | Guides: Wild, Shop, Clans, Events, Rules, Quests, between two fire pits. Behind you: an open lodge with a fireplace and the Old Lamplighter |
| +27, -35 | Crate island (`/warp crates`): Vote and Event crates. Click one: it opens if you have a key, else it shows the prizes |
| 0, -58 | Plaza and law stone: mayor, this week's law, next election. Click it for `/mayor`. Behind it, under the amethyst heart: the AFK lounge (`/warp afk`) |
| 0, -140 | The Capitol: hall, council chamber, treasury / Hall of Mayors, library, ballroom / office, bedroom, lounge, speech balcony |
| -46 (west shore) | Tavern, Bakery, Library, Post Office, three leaderboards, Banker |
| +46 (east shore) | Crate Vault, Blacksmith, Fishmonger, Tailor, portals to the Nether, the wild and the End |
| 18 and 33 up | Houses on the walls joined by bridges. Stairs at the north end of each shore |

## The Capitol and the houses

![All 16 houses](renders/vault-houses.jpg)

- `vault_capitol.py`: the mayor's mansion. Two staircases on the hall's side walls go up all three floors. Each side room is one function (`council`, `treasury`, `library`, `ballroom`, `bedroom`, `lounge`). Furniture goes in with `put`, which reports anything placed on top of something else.
- `vault_homes.py`: what every house and shop looks like. A room is a floor plan in letters, one per height: door at the top, back wall at the bottom, `KEY` says what each letter is. To change a house, change a letter and run the script.
- Every house keeps the same 7 x 7 x 6 room (`min`..`max` in `vault-homes.yml`), so renting can empty it or put it back without touching a wall.

14 hidden presents (text appears over one when you get close) and one secret room. Where they are is in the script, so don't show the code on stream.

## Putting it in the world

Needs VetoCore 0.24+ (run once, so its config has the new settings). Pick a spot where the ground is at least Y 55 everywhere in the box: not under an ocean. Spawn point about Y -20, so the box goes from Y -30 to Y 52.

1. Back up the world. Stop the server, `python3 infra/setup/configure.py <server> --hub=vault`, start it.
2. `/vetosetup hub <x> -20 <z>`: sets the hub centre. NPCs land inside solid rock for now, that's fine.
3. `/vetosetup patch frost-vault confirm`: 3 million blocks, spread over ticks.
4. `/vetosetup hub <x> -20 <z>` again, then `/showcase reload`.
5. Walk it. Then `/setspawn` is already done, but check `/spawn` with a second account.

Never run `/vetosetup blend` here (VetoCore refuses it). Back to Mayor's Square: `configure.py <server> --hub=square`, then `/vetosetup hub` with its old spawn point. The square itself is untouched by all this if the vault gets its own spot.

**Updating a vault that is already there:** back up, update VetoCore, step 1, then steps 3 and 4 with the same spot. The paste freezes the server for up to a minute.

**The AFK lounge** gives 1 Nice List point per 15 minutes, 8 a day at most, never money. 40 points unlock the Dreamer chat tag. Settings: `nice-list` in VetoCore's config. When the End has a date, put it in `end.opens-at` and the End gate counts down.

**Removing the old Mayor's Square above the vault (Pi only):** `/vetosetup patch clear-old-square confirm` puts snowy hills and spruces where it stood ([top view](renders/clear-old-square.png), made by `clear_old_square.py`). It only fits a vault whose spawn point is 114 blocks under the square's. Never paste it anywhere else: it replaces 195 x 195 blocks of whatever is there. After this, going back to the square means pasting `mayors-square.schem` again.

# Christmas spawn: Mayor's Square

![Night render](renders/mayors-square-night.png)

A 195 x 195 winter town built around the mayor. You arrive on the spawn point facing north: six guides in a half ring around you, a 46-block Christmas tree, and the Mayor's Mansion behind it with a speech balcony and Santa's sleigh flying over the roof. It's always midnight there, under a clear sky with snow on the ground.

`mayors-square.schem` and `hub-commands.txt` are made by `build_xmas_hub.py`. Change the script, run `python3 spawn/build_xmas_hub.py`, and the schematic, the setup commands and the renders in `renders/` all update. `--plain` makes the winter version (no tree, lights, candy canes or sleigh) for after the holidays.

| Where (from the tree) | What |
| --- | --- |
| 0, +30 | Spawn point (the paste point), guides: Wild, Shop, Clans, Events, Rules, Santa (daily quests) |
| 0, 0 | Tree, presents, Crate Elf, carolers to the west |
| 0, -70 | Mayor's Mansion, Mayor NPC by the steps, notice board to the west, Hall of Fame (3 leaderboards) to the east |
| +86, 0 | Portals: Wild, Nether, End (VetoCore `/hubportal`, no portal plugin) |
| -66, 0 | Ice rink with benches |
| -62, +64 | Toboggan hill: get a boat from the Toboggan Elf, climb the stairs, slide down the spiral |
| +62, +64 | Snowball arena: snowballs from the Snowball Elf knock people back (VetoCore) |
| 0, +45..+95 | Christmas market, hot chocolate stand, Letters to Santa, the gate |

Pets (NPCs, so they never wander or die): Pip the fox, Biscuit, Mayor Whiskers, Frost the polar bear, Polly, Snowdrop, Mr. Flurry, Bamboo. Click them.

Easter eggs: 14 hidden presents (`/presents` shows progress, all of them = $5,000 + 3 vote keys), the mayor's secret vault, the elf break room, the clock room, and jokes on holograms that only show when you're close. Where they are is in the script, so don't show the code on stream.

## Putting it in the world

Needs WorldEdit, WorldGuard, FancyNpcs, DecentHolograms, PlaceholderAPI and VetoCore 0.11+ (the install script gets them all).

1. Copy `mayors-square.schem` into `plugins/WorldEdit/schematics/`. Run `python3 infra/setup/configure.py <server>` so `plugins/VetoCore/hub-commands.txt` is up to date.
2. Back up the world. Then stand where players should arrive (on the old spawn, the Rotunda's spawn point is fine), facing north.
3. `//schem load mayors-square` then `//paste -b` (`-b` pastes the snowy biome too, so it snows). The spawn point's sea lantern lands under your feet. `//undo` takes it back.
4. Without moving, run `/vetosetup hub`. It sets the WorldGuard region (always night, snow, no melting, no PvP), warps, `/setspawn` and the world spawn, all NPCs, pets and holograms, the portals and the hidden presents. Red lines on a first run that say `remove` or `delete` are normal.
5. Skins for the guides: copy the PNGs from `skins/` to `plugins/FancyNpcs/skins/` (they're set by the setup).
6. Clean up: `/dh list` and delete the Rotunda's old holograms, `/portal remove` the old AdvancedPortals ones. Then blend the edges of the square into the land around it (your polish job).

## Leaderboards and notice board (VetoCore displays)

The Hall of Fame monuments and the notice board are drawn by VetoCore display entities, not DecentHolograms: `showcase.yml` (made by the generator, copied by configure.py to `plugins/VetoCore/showcase.yml`). Text sits on the boards and is sized to them. `/showcase reload` applies changes, `/showcase info` counts them. Every position and size is in `build_xmas_hub.py` (`show(...)`), so tune it there.

To rebuild just those two areas without re-pasting the whole square (no 1-minute freeze): back up, stand on the spawn point facing north, then `//schem load patches/notice-board` + `//paste` and `//schem load patches/hall-of-fame` + `//paste` (no `-a`: the air in the patch clears the old boards). Then `/vetosetup hub` (deletes the old holograms) and `/showcase reload`.

## Changing it later

- Move or reword an NPC, hologram or present: edit `build_xmas_hub.py`, run it, run configure.py, then `/vetosetup hub` again from the spawn point. It removes and re-creates everything, so it's safe to repeat.
- After the holidays: paste `mayors-square-winter.schem` the same way and run `/vetosetup hub` with `hub-commands-winter.txt` (set `setup.hub-file` in VetoCore's config).
- Music: `hub.music` / `hub.music-radius` in VetoCore's config. Players turn it off with `/music`.

<details><summary>Old spawns (harbour, Frozen Rotunda)</summary>


![Top-down preview](preview.png)

An 81 x 81 snowy harbour: a round ice plaza with the spawn point in the middle, a gavel monument to the north, four halls around it, and docks with a little lighthouse to the south. Ice-blue roofs and lanterns match the brand.

`frozen-harbour.schem` is generated by `build_harbour.py`. Change the script, run `python3 spawn/build_harbour.py`, and both the schematic and `preview.png` update.

## Putting it in the world

Needs WorldEdit on the server (the install script downloads it). Pick a flat-ish spot next to the sea, ideally near 0,0.

1. Copy `frozen-harbour.schem` into `plugins/WorldEdit/schematics/`.
2. In game, stand where the plaza centre should be, facing north, at the height the ground should be.
3. `//schem load frozen-harbour` then `//paste`. The plaza floor lands one block under your feet and the harbour opens to the south.
4. Stand on the sea lantern in the middle of the plaza and run `/setspawn` (EssentialsX) and `/setworldspawn`.
5. Warps (stand at each door): `/setwarp market`, `/setwarp clans`, `/setwarp rules`, `/setwarp events`, `/setwarp docks` (end of the main pier).
6. Protect it with a GriefPrevention admin claim: `/adminclaims`, then right-click two opposite corners of the area with a golden shovel.

`//undo` takes the paste back if the spot is wrong.

## jado's polish list

The generator builds the layout. Making it feel alive is the fun part:

- Signs on every door (Market, Clans, Rules, Events + Veto Vote, Harbour master, Fish market).
- Blend the edges into the real terrain: hills, more trees, snow layers.
- Interiors: tables and chests in the Clan hall, a notice board in Rules, a podium in Events.
- Boats at the piers, item frames with fish in the Fish market, banners in brand colours.
- Anything that looks good in a clip for TikTok.

| Spot | Where (blocks from the plaza centre) |
| --- | --- |
| Spawn point | 0, 0 |
| Gavel monument | 9 north |
| Market hall | west, door at 21 west |
| Clan hall | east, door at 21 east |
| Rules + info | north-west corner |
| Events + Veto Vote | north-east corner |
| Main pier + lighthouse | south, 20 to 38 |

## Live spawn: Frozen Rotunda (Dec 2026)

The harbour above was replaced by the Frozen Rotunda at 44 94 919 (built over RCON from `~/pi-work/spawnscan` on the Pi). What's set up around it:

- **WorldGuard region `spawn`**: no ice/snow melt, no ice forming, no leaf decay, no item drops, no PvP or mob spawns.
- **Guides** (FancyNpcs, each on a stone pedestal with a coloured centre): Wild (random teleport), Shop (`/ah`), Clans (`/clan`), Events (`/event`), Rules (`/rules`). Every NPC's skin is painted by `skins/npc_skins.py` (ours, no player skins): `skins/<npc>_v2.png`, preview in `skins/preview.png`. configure.py copies them to `plugins/FancyNpcs/skins/` and hub-commands.txt runs `npc skin <npc> <npc>_v2.png`. Change the pictures? Bump VERSION in npc_skins.py and SKIN_VERSION in build_xmas_hub.py, because FancyNpcs caches skins by file name.
- **Portals** (AdvancedPortals, water curtains in the three deepslate arches): north = Wild (`tpr world`), east = Nether (`tpr world_nether`), west = The End (message only until `/endgate open`; then give it a destination). Random-teleport ranges are in `plugins/Essentials/tpr.yml` under `locations`.

</details>
