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

16 pixel badges (`src/assets/vetosmp/textures/font/badge/`), drawn by `badges.py`:

| Badge | Character | Badge | Character |
| --- | --- | --- | --- |
| OWNER | `\ue100` | FOUNDER | `\ue108` |
| ADMIN | `\ue101` | CREATOR | `\ue109` |
| DEV | `\ue102` | LEGEND | `\ue10a` |
| SR.MOD | `\ue103` | VETERAN | `\ue10b` |
| MOD | `\ue104` | EXPLORER | `\ue10c` |
| T.MOD | `\ue105` | SETTLER | `\ue10d` |
| HELPER | `\ue106` | BOOSTER | `\ue10e` |
| BUILDER | `\ue107` | AMBASSADOR | `\ue10f` |

LuckPerms prefixes use them (`infra/server/luckperms-setup.txt`), so they show in chat and the tab list.
To change a colour or add a rank: edit `BADGES` in `badges.py`, run `python3 resourcepack/badges.py`, then build.

## Menu backgrounds and spaces

`menus.py` draws the ice-blue chest backgrounds (`\ue200` 3 rows, `\ue201` 6 rows), adds the Veto logo (`\ue202`) and a "space" font: `\uf800`-`\uf807` move text 1-128 px left, `\uf808`-`\uf80f` move it right. VetoCore's `/menu` puts these in the chest title so the picture covers the menu. If you change the picture size, update `MenuTitle.java` too (its test checks the maths).

## Scoreboard and tab list art

`hud.py` draws the framed Christmas scoreboard panel (`\ue300`, plain winter `\ue301`), the tab list
banner (`\ue310` / `\ue311`), the strip under the tab list (`\ue312` / `\ue313`) and six more icons:
crown `\ue00b`, clock `\ue00c`, scroll `\ue00d`, veto stamp `\ue00e`, gift `\ue00f`, snowflake `\ue010`.

The scoreboard title is one big picture that hangs down behind the lines (Minecraft draws the title
before the lines), so no shaders are needed and it survives updates. VetoCore picks Christmas or winter
by date (`%vetocore_hud_board%`). The TAB side is `infra/server/tab/veto-hud.yml`; `configure.py`
applies it. Change `LINES` or `CONTENT` in `hud.py` only together with that file (it explains why).

The pack uses the "clean" look from `hud_themes.py`: only the logo, over Minecraft's own see-through box, in
Christmas and winter. The logo pictures (`art/logo-*.png`) come from `brand/01-branding/logo.mjs`. After running
`hud.py`, always run `python3 resourcepack/hud_themes.py --use clean`: the framed panels `hud.py` draws are solid,
and newer Minecraft versions draw the title on top of the lines, so they would hide the text.

## Custom items

`items.py` draws Veto's items and writes their `items/` and `models/` files: `trophy_gold`, `trophy_silver`, `trophy_bronze`, `snow_globe`, `veto_medal`. In game they're paper with the `item_model` set (Minecraft 1.21.4+), given with `/vitem give <player> <id>`. Crates and events hand them out.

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
