# The hub on the VPS

Launch hub: the **Frost Vault** (jado's pick, 21 Dec). It's generated from the repo, so nothing has to be copied from
the Pi. Mayor's Square is the backup plan: the copy steps for it are further down.

## Frost Vault (about 10 minutes, after the pregen)

**J** = jado in game (the WorldGuard region needs a player). **C** = Claude over Remote Control.

1. **C**: back up, stop the server, `python3 ~/vetosmp-repo/infra/setup/configure.py ~/vetosmp --hub=vault`, start it.
2. **C**: pick the spot, `<x> -20 <z>`, near the middle of the map. The vault is underground: the land above has to be at
   least Y 55 everywhere in a box from `x-94, z-168` to `x+94, z+26`. Not under an ocean or a river.
3. **J**: `/vetosetup hub <x> -20 <z>` (the people land inside rock for now, that's fine).
4. **C or J**: `/vetosetup patch frost-vault confirm` and wait until it says it's done (3 million blocks).
5. **J**: `/vetosetup hub <x> -20 <z>` again, then `/showcase reload`. **Never** `/vetosetup blend` here.
6. **J**: `/mayor admin setmansion` in the Capitol. Then rejoin with a second account: do you arrive facing the plaza?

After the beta wipe on 30 Dec it's the same steps in the new world (the wipe also clears warps and the spawn point).
Pick the spot again, because the new world has different land.

# Backup plan: moving Mayor's Square from the Pi

The hub on the Pi (Mayor's Square) has hand polish on top of the generated schematic: blended edges, your
fixes, decorations. So we don't re-paste `spawn/mayors-square.schem`. We copy the **Pi's actual blocks** into one
schematic and paste that on the VPS. NPCs, holograms, leaderboards, pets, portals and presents are not blocks:
`/vetosetup hub` makes them again on the VPS from the repo, the same way it did on the Pi.

**J** = jado in game (WorldEdit selections need a player). **C** = Claude over Remote Control. About 20 minutes.
Do it **after the VPS pregen has finished**, and again after the beta wipe on 30 Dec (step 5).

## Numbers (from the Pi, 8-10 Dec)

| What | Where |
| --- | --- |
| Spawn point (sea lantern, paste point) | `44, 94, 919` in `world` |
| Christmas tree | `44, ~, 889` (30 north of spawn) |
| WorldGuard region `spawn` | `-53,84,792` → `141,171,986` |
| Copy box (region + 15 blocks for the blended edges) | `-68,60,777` → `156,180,1001` |

If you moved or grew the hub since, tell Claude. Claude checks the region on the Pi first: `/rg info spawn`.

## 1. Snapshot the Pi first (C)

`~/vetosmp-repo/infra/backup/backup.sh` (or `restic backup ~/vetosmp --tag before-hub-export`). Copying can't
break anything, but a 6-million-block selection can freeze a Pi for a minute.

## 2. Copy on the Pi (J, 5 min)

Stand **exactly on the spawn sea lantern, facing north** (F3: "Facing: north"). The schematic remembers where you
stood, and that's where it lands on the VPS.

```
/tp 44 95 919 180 0
//pos1 -68,60,777
//pos2 156,180,1001
//copy -b
//schem save veto-hub-pi
```

`-b` keeps the snowy biome (so it keeps snowing). No `-e`: entities (pets, display boards) would be duplicated,
because `/vetosetup hub` makes them again. If WorldEdit says the selection is too big, Claude raises `max-blocks-changed`
on the Pi for that one copy.

## 3. Send it over (C)

```bash
scp ~/vetosmp/plugins/WorldEdit/schematics/veto-hub-pi.schem ubuntu@<VPS tailscale IP>:~/vetosmp/plugins/WorldEdit/schematics/
```

It also gets committed nowhere: it's ~5-20 MB and contains the hidden present spots. Claude keeps one copy in the
Pi's backups.

## 4. Paste on the VPS (J + C, 10 min)

1. **C**: snapshot the VPS, then `python3 ~/vetosmp-repo/infra/setup/configure.py ~/vetosmp` (hub commands, skins,
   showcase are up to date)
2. **J**: go to where players should arrive. Near `0, 0` and on **flat land above Y 63** is best (`/chunky` finished,
   so nothing is half generated). Stand at ground height, facing north.
3. **J**: `//schem load veto-hub-pi` then `//paste -b`. Wrong spot? `//undo` and try again.
4. **J**, without moving: `/vetosetup hub`. It sets the region, warps, `/setspawn`, world spawn, NPCs, pets,
   holograms, portals and presents around where you stand.
5. **C**: `/showcase reload`, `/vetosetup blend confirm` (smooths the edge into the new land), copy
   `spawn/skins/*.png` to `plugins/FancyNpcs/skins/`
6. **J**: walk the edge and fix what blend missed. Record it, that's the hub-reveal clip.

Check: rejoin → you spawn on the lantern facing the tree, `/warp wild` works, the three portals work, the
leaderboards show numbers, music plays near the tree.

## 5. After the beta wipe (30 Dec)

`wipe.sh` moves the world away but keeps `plugins/WorldEdit/schematics/`. So: pregen again, then step 4 again with
the same `veto-hub-pi` schematic. If you polished more on the VPS during beta, do step 2 **on the VPS** before the
wipe (same commands, new name `veto-hub-beta`) and paste that one instead.

## Why not just copy the Pi's world folder?

The Pi world is a 4,000-block test map with a different seed, test builds, and a border built for the demo. Season 1
gets a fresh, fully pregenerated 20,000-block world. Only the hub moves.
