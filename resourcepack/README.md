# Veto SMP resource pack

Required for everyone (players get it automatically when they join). About 15 KB.

## What's in it

| Part | Where | What it does |
| --- | --- | --- |
| 11 text icons | `src/assets/vetosmp/textures/font/` + `src/assets/minecraft/font/default.json` | Turns `\ue000`-`\ue00a` into pixel icons usable in chat, scoreboard, tab list and plugin messages |
| Hearts and hunger | `src/assets/minecraft/textures/gui/sprites/hud/` | The Veto-styled health and hunger bars |

| Icon | Character | Icon | Character |
| --- | --- | --- | --- |
| coin | `\ue000` | shop | `\ue006` |
| claim flag | `\ue001` | warning | `\ue007` |
| clan shield | `\ue002` | heart | `\ue008` |
| vote | `\ue003` | skull | `\ue009` |
| event star | `\ue004` | player head | `\ue00a` |
| home | `\ue005` | | |

In YAML configs write them as `"\ue000"` (double quotes). In LuckPerms/TAB text you can paste the actual character.

## Rank badges

14 pixel badges (`src/assets/vetosmp/textures/font/badge/`), drawn by `badges.py`:

| Badge | Character | Badge | Character |
| --- | --- | --- | --- |
| OWNER | `\ue100` | FOUNDER | `\ue108` |
| ADMIN | `\ue101` | CREATOR | `\ue109` |
| DEV | `\ue102` | LEGEND | `\ue10a` |
| SR.MOD | `\ue103` | VETERAN | `\ue10b` |
| MOD | `\ue104` | EXPLORER | `\ue10c` |
| T.MOD | `\ue105` | SETTLER | `\ue10d` |
| HELPER | `\ue106` | | |
| BUILDER | `\ue107` | | |

LuckPerms prefixes use them (`infra/server/luckperms-setup.txt`), so they show in chat and the tab list.
To change a colour or add a rank: edit `BADGES` in `badges.py`, run `python3 resourcepack/badges.py`, then build.

## Build and publish

```bash
python3 resourcepack/build.py
```

This writes `site/pack/VetoSMP.zip` and `site/pack/VetoSMP.sha1`. Commit both. Cloudflare Pages then serves the pack at `https://vetosmp.net/pack/VetoSMP.zip`.

Then in `server.properties`:

```
resource-pack=https://vetosmp.net/pack/VetoSMP.zip
resource-pack-sha1=<the SHA-1 it printed>
require-resource-pack=true
resource-pack-prompt={"text":"Veto SMP needs its tiny icon pack (10 KB).","color":"aqua"}
```

**Every time the pack changes, the SHA-1 changes.** Update `server.properties` and restart, or players keep the old cached pack.

## Version support

`pack.mcmeta` declares formats 46 and up (Minecraft 1.21.4 and newer), so newer clients don't show "made for an older version". ViaVersion players on older clients may see a warning but it still loads.

## Source

Icons and HUD sprites come from the Claude Design brand kit (`brand/02-in-game/`).
