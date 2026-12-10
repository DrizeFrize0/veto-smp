#!/usr/bin/env python3
"""Generates the Christmas hub: "Mayor's Square" (Season 1 spawn, 195 x 195).

    python3 spawn/build_xmas_hub.py            # Christmas version
    python3 spawn/build_xmas_hub.py --plain    # winter version, Christmas-only pieces left out

Writes:
    spawn/mayors-square.schem      Sponge schematic v2 for WorldEdit, with a snowy biome
    spawn/hub-commands.txt         NPCs, pets, holograms, leaderboards, presents, region: run by /vetosetup hub
    spawn/renders/*.png            isometric renders + labelled map (needs Pillow)

The paste point is the SPAWN POINT (the sea lantern south of the tree), so you stand on the spot where
players should arrive, paste, then run /vetosetup hub from the same spot. Players arrive facing north.

Layout, in blocks from the tree (north is -z):
    spawn point         0, +30   6 guides in a half ring around it
    giant tree          0, 0     46 tall, garland, star, presents, parkour to the star, elf room in the trunk
    Mayor's Mansion     0, -68   3 floors, speech balcony, clock tower, secret vault, Santa's sleigh above
    notice board        -50, -44 mayor, election, this month's rule
    Hall of Fame        +38..+68, -44   playtime, kills, coins leaderboards
    portals             +84      Nether, Overworld, End arches (each on its own dimension ground)
    ice rink            -64, 0   benches, polar bear
    toboggan hill       -62, +64 spiral ice chute you ride in a boat
    snowball arena      +60, +60 snow forts
    Christmas market    main path south, hot chocolate stand, Letters to Santa
Every Christmas-only piece checks XMAS, so --plain keeps the town and drops the festive bits.
"""
import gzip
import io
import math
import random
import struct
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
XMAS = "--plain" not in sys.argv
NAME = "mayors-square" if XMAS else "mayors-square-winter"

R = 97                        # half size: 195 x 195
H = 78
SURF = 6                      # ground surface y in the schematic
G = SURF + 1                  # where players stand
DATA_VERSION = 4189           # 1.21.4; WorldEdit upgrades it for newer servers
SPAWN = (0, 30)
rng = random.Random(1225)

blocks = {}                   # (dx, y, dz) -> block state; dx/dz from the tree


RENAMED = {"chain": "iron_chain"}     # 1.21.9 renamed these; the server runs 26.x


def mc(b):
    name, _, state = b.partition("[")
    name = RENAMED.get(name, name)
    b = name + ("[" + state if state else "")
    return b if ":" in b else "minecraft:" + b


def put(x, y, z, b):
    if -R <= x <= R and -R <= z <= R and 0 <= y < H:
        blocks[(x, y, z)] = mc(b)


def get(x, y, z):
    return blocks.get((x, y, z), "minecraft:air")


def air(x, y, z):
    return get(x, y, z) == "minecraft:air"


def fill(x0, y0, z0, x1, y1, z1, b):
    for x in range(min(x0, x1), max(x0, x1) + 1):
        for y in range(min(y0, y1), max(y0, y1) + 1):
            for z in range(min(z0, z1), max(z0, z1) + 1):
                put(x, y, z, b)


def clear(x0, y0, z0, x1, y1, z1):
    fill(x0, y0, z0, x1, y1, z1, "air")


def disc(cx, cz, r, y, b, r_in=-1.0):
    for x in range(int(cx - r) - 1, int(cx + r) + 2):
        for z in range(int(cz - r) - 1, int(cz + r) + 2):
            if r_in < math.hypot(x - cx, z - cz) <= r + 0.3:
                put(x, y, z, b)


# Things /vetosetup hub places. Positions are from the tree; written relative to the spawn point.
NPCS = []        # (id, x, y, z, display, type, skin, actions[])
HOLOS = []       # (id, x, y, z, lines[], range)
PRESENTS = []    # (x, y, z) clickable hidden presents
WARPS = []       # (name, x, y, z, yaw)  yaw: 180 = facing north, -90 = east, 90 = west, 0 = south
PORTAL_BOXES = []  # (name, x1, y1, z1, x2, y2, z2, action)


def npc(id_, x, z, display, actions, type_="PLAYER", skin=None, y=G, yaw=None):
    NPCS.append((id_, x, y, z, display, type_, skin, actions, yaw))


def holo(id_, x, y, z, lines, rng_=48):
    # jado (9 Dec): holograms should show from far away. Signs: at least 64 blocks; egg notes stay secret.
    if not id_.startswith("egg_"):
        rng_ = max(rng_, 64)
    HOLOS.append((id_, x, y, z, lines, rng_))


# Re-paste one area without the rest of the square: x0 z0 x1 z1 from the tree, full height.
PATCHES = {"notice-board": (-71, -50, -33, -15), "hall-of-fame": (33, -50, 87, -15), "plinths": (37, -21, 77, 21), "portals": (69, -40, 97, 40), "mansion": (-34, -92, 34, -42)}   # VIEW_CLEAR + 5 (tree crowns)
VIEW_CLEAR = [(-66, -40, -38, -20), (38, -38, 82, -20), (42, -16, 72, 16)]   # no trees between these boards and the square
RETIRED_HOLOS = ["board", "top_playtime", "top_kills", "top_coins"]
SHOWCASE = []    # VetoCore display entities (showcase.yml): (id, type, x, y, z, options{})


def show(id_, type_, x, y, z, **opt):
    """A VetoCore display entity (text/item/block/click). Replaces DecentHolograms for anything that sits on
    something (jado's pick, 8 Dec). yaw 0 = facing south, toward the square."""
    SHOWCASE.append((id_, type_, x, y, z, opt))


# --- Ground --------------------------------------------------------------------------------------
for x in range(-R, R + 1):
    for z in range(-R, R + 1):
        fill(x, 0, z, x, SURF - 2, z, "stone")
        put(x, SURF - 1, z, "dirt")
        put(x, SURF, z, "snow_block")


def path(x0, z0, x1, z1, w=3, edge="polished_diorite", mid="packed_ice"):
    if x0 == x1:
        for z in range(min(z0, z1), max(z0, z1) + 1):
            for dx in range(-w - 1, w + 2):
                put(x0 + dx, SURF, z, edge if abs(dx) == w + 1 else (mid if (z + dx) % 9 else "blue_ice"))
    else:
        for x in range(min(x0, x1), max(x0, x1) + 1):
            for dz in range(-w - 1, w + 2):
                put(x, SURF, z0 + dz, edge if abs(dz) == w + 1 else (mid if (x + dz) % 9 else "blue_ice"))


# --- Plaza --------------------------------------------------------------------------------------
PLAZA = 42
for x in range(-PLAZA - 1, PLAZA + 2):
    for z in range(-PLAZA - 1, PLAZA + 2):
        d = math.hypot(x, z)
        if d > PLAZA + 0.4:
            continue
        a = math.degrees(math.atan2(z, x)) % 60
        if d > PLAZA - 2.2:
            b = "light_blue_concrete" if d > PLAZA - 1.2 else "polished_deepslate"
        elif d < 19.5:
            b = "snow_block"
        elif abs(d - 32) < 0.7 or abs(d - 22) < 0.6:
            b = "blue_ice"
        elif d > 20 and (a < 1.4 or a > 58.6):
            b = "blue_ice"
        elif 23 < d < 31 and abs(a - 30) < 4.5 - (d - 23) * 0.5:
            b = "packed_ice"
        else:
            b = "polished_diorite" if (x * 7 + z * 13) % 11 else "smooth_quartz"
        put(x, SURF, z, b)

path(0, PLAZA, 0, R, w=3)                 # main path south to the gate
path(0, -PLAZA, 0, -51, w=3)              # to the mansion steps
path(PLAZA, 0, 79, 0, w=3)                # east to the portals
path(-PLAZA, 0, -44, 0, w=3)              # west to the rink
path(0, 64, -38, 64, w=2)                 # to the toboggan hill
path(0, 64, 40, 64, w=2)                  # to the snowball arena

# spawn marker: a snowflake of blue ice, sea lantern under your feet
sx, sz = SPAWN
for d in range(-3, 4):
    put(sx + d, SURF, sz, "blue_ice")
    put(sx, SURF, sz + d, "blue_ice")
for (dx, dz) in [(1, 1), (-1, -1), (1, -1), (-1, 1), (2, 2), (-2, -2), (2, -2), (-2, 2)]:
    put(sx + dx, SURF, sz + dz, "light_blue_concrete")
put(sx, SURF, sz, "sea_lantern")


# --- Props ---------------------------------------------------------------------------------------
LAMP_TOPS = []


def lamp(x, z, h=5, base=G):
    """Spruce lamp post, two soul lanterns (soul light doesn't melt ice), snow cap. Remembered for string lights."""
    fill(x, base, z, x, base + h - 2, z, "spruce_fence")
    put(x, base + h - 1, z, "spruce_planks")
    put(x, base + h, z, "snow[layers=1]")
    for dx in (1, -1):
        put(x + dx, base + h - 1, z, "spruce_trapdoor[half=top,facing=north]")
        put(x + dx, base + h - 2, z, "soul_lantern[hanging=true]")
    if XMAS:
        put(x, base + h - 3, z, "red_wool" if (x + z) % 2 else "green_wool")   # a bow on the post
    LAMP_TOPS.append((x, base + h - 1, z))


LIGHT_COLOURS = ["red_stained_glass", "glowstone", "lime_stained_glass", "glowstone", "light_blue_stained_glass",
                 "glowstone", "yellow_stained_glass", "glowstone"]


def string_lights(a, b, sag=2):
    """A sagging string of coloured lights between two points (x, y, z)."""
    if not XMAS:
        return
    (x0, y0, z0), (x1, y1, z1) = a, b
    n = max(abs(x1 - x0), abs(z1 - z0), 1)
    for i in range(1, n):
        t = i / n
        x, z = round(x0 + (x1 - x0) * t), round(z0 + (z1 - z0) * t)
        y = round(y0 + (y1 - y0) * t - sag * 4 * t * (1 - t))
        if air(x, y, z):
            put(x, y, z, LIGHT_COLOURS[i % len(LIGHT_COLOURS)] if i % 2 == 0 else "chain")


def bench(x, z, facing, n=3):
    """A spruce bench: stairs you sit on (facing = the way the backrest is) with trapdoor arms."""
    along = (1, 0) if facing in ("north", "south") else (0, 1)
    for i in range(n):
        put(x + along[0] * i, G, z + along[1] * i, f"spruce_stairs[facing={facing}]")
    for i in (-1, n):
        put(x + along[0] * i, G, z + along[1] * i, "spruce_fence")


def candy_cane(x, z, east=True, h=6):
    if not XMAS:
        return
    for i in range(h):
        put(x, G + i, z, "red_concrete" if i % 2 else "white_concrete")
    s = 1 if east else -1
    put(x, G + h, z, "red_concrete")
    put(x + s, G + h, z, "white_concrete")
    put(x + 2 * s, G + h - 1, z, "red_concrete")


def snowman(x, z, facing="south", big=False):
    if big:
        disc(x, z, 1.5, G, "snow_block")
        disc(x, z, 1.5, G + 1, "snow_block")
        disc(x, z, 1.0, G + 2, "snow_block")
        put(x, G + 3, z, "snow_block")
        put(x, G + 4, z, f"carved_pumpkin[facing={facing}]")
        put(x, G + 5, z, "black_carpet")
        return
    put(x, G, z, "snow_block")
    put(x, G + 1, z, "snow_block")
    put(x, G + 2, z, f"carved_pumpkin[facing={facing}]")
    put(x, G + 3, z, "black_carpet")


PRESENT_COLOURS = ["red_wool", "green_wool", "light_blue_wool", "white_wool", "purple_wool", "yellow_wool"]


def present(x, y, z, colour, big=False):
    put(x, y, z, colour)
    put(x, y + 1, z, "light_weighted_pressure_plate")
    if big:
        put(x + 1, y, z, colour)
        put(x + 1, y + 1, z, colour)
        put(x, y + 1, z, colour)
        put(x, y + 2, z, "yellow_carpet")
        put(x + 1, y + 2, z, "yellow_carpet")


def hidden_present(x, y, z, colour="red_wool"):
    """One of the hunt's presents: the wool block is the one you right-click."""
    put(x, y, z, colour)
    put(x, y + 1, z, "light_weighted_pressure_plate")
    PRESENTS.append((x, y, z))


def spruce(x, z, h=9, base=G):
    fill(x, base, z, x, base + h - 1, z, "spruce_log")
    for i in range(2, h + 1):
        y = base + i
        r = max(0, int((h - i) * 0.45 + (1 if i % 2 == 0 else 0)))
        for dx in range(-r, r + 1):
            for dz in range(-r, r + 1):
                if abs(dx) + abs(dz) <= r + 0.5 and (dx or dz or i >= h) and air(x + dx, y, z + dz):
                    put(x + dx, y, z + dz, "spruce_leaves[persistent=true]")
    put(x, base + h + 1, z, "spruce_leaves[persistent=true]")
    for dx in range(-5, 6):
        for dz in range(-5, 6):
            for y in range(base + h + 2, base, -1):
                if get(x + dx, y - 1, z + dz).startswith("minecraft:spruce_leaves"):
                    if air(x + dx, y, z + dz):
                        put(x + dx, y, z + dz, "snow[layers=2]")
                    break


def stall(x, z, colour, facing="east", kind="market"):
    """A market stall. kind=cocoa: hot chocolate (brown roof, cauldrons)."""
    fill(x - 3, SURF, z - 3, x + 3, SURF, z + 3, "spruce_planks")
    for (dx, dz) in [(-3, -3), (3, -3), (-3, 3), (3, 3)]:
        fill(x + dx, G, z + dz, x + dx, G + 3, z + dz, "spruce_fence")
    for dx in range(-4, 5):
        for dz in range(-4, 5):
            c = colour if (dx + 10) % 2 else ("white_wool" if kind == "market" else "orange_wool")
            put(x + dx, G + 4, z + dz, c)
    fill(x - 2, G + 5, z - 2, x + 2, G + 5, z + 2, "snow[layers=2]")
    s = 1 if facing == "east" else -1
    for dz in range(-2, 3):
        put(x + s * 3, G, z + dz, "barrel[facing=up]" if kind == "market" else "water_cauldron[level=3]")
    put(x + s * 3, G + 1, z, "soul_lantern")
    string_lights((x - 4, G + 4, z + 4 * s), (x + 4, G + 4, z + 4 * s), sag=1)
    string_lights((x + 4 * s, G + 4, z - 4), (x + 4 * s, G + 4, z + 4), sag=1)


# --- The giant tree (or a big plain spruce) --------------------------------------------------------
TREE_TOP = 46


def giant_tree():
    top = TREE_TOP
    # trunk 5 x 5, hollow at the bottom: the elf break room (Easter egg)
    fill(-2, G, -2, 2, G + top - 6, 2, "spruce_log")
    tiers = [(3, 16, 16.0), (12, 25, 12.5), (20, 33, 9.5), (28, 40, 6.5), (35, 46, 3.8)]
    for (y0, y1, r0) in tiers:
        for i in range(y0, y1 + 1):
            r = r0 * (1 - (i - y0) / (y1 - y0 + 2)) + 0.8
            for x in range(-17, 18):
                for z in range(-17, 18):
                    d = math.hypot(x, z)
                    if d <= r and get(x, G + i, z) != "minecraft:spruce_log":
                        b = "spruce_leaves[persistent=true]"
                        if d > r - 1.3:
                            roll = rng.random()
                            if roll < 0.15:
                                b = rng.choice(["red_concrete", "gold_block", "light_blue_concrete", "red_concrete",
                                                "shroomlight", "sea_lantern", "glowstone", "white_concrete"])
                            elif roll < 0.22:
                                b = "snow_block"          # snow resting on the branches
                        put(x, G + i, z, b)
    # garland of lights spiralling up
    for k in range(0, 1400):
        t = k / 1400
        y = 4 + t * 40
        r = 16.5 * (1 - t) + 1.6
        ang = t * 2 * math.pi * 6
        x, z = round(r * math.cos(ang)), round(r * math.sin(ang))
        yy = G + round(y)
        if not air(x, yy, z):
            put(x, yy, z, "glowstone" if k % 3 == 0 else ("light_blue_stained_glass" if k % 2 else "red_stained_glass"))
    # the star
    sy = G + top + 3
    for (dx, dy) in [(0, 0), (1, 0), (-1, 0), (0, 1), (0, -1), (2, 0), (-2, 0), (0, 2), (0, -2),
                     (3, 0), (-3, 0), (0, 3), (0, -3), (1, 1), (-1, 1), (1, -1), (-1, -1)]:
        put(dx, sy + dy, 0, "gold_block")
        put(0, sy + dy, dx, "gold_block")
    put(0, sy, 0, "glowstone")
    fill(0, G + top - 6, 0, 0, sy - 4, 0, "spruce_log")
    # elf break room inside the trunk: entrance hidden behind the big presents on the west
    clear(-1, G, -1, 1, G + 2, 1)
    clear(-2, G, 0, -2, G + 1, 0)
    put(-1, G + 2, -1, "soul_lantern[hanging=true]")
    put(1, G, 1, "crafting_table")
    put(1, G, -1, "barrel[facing=up]")
    hidden_present(0, G, 1, "green_wool")
    holo("egg_elves", 0.5, G + 1.2, 0.5, ["<#7CB342>Elf Union break room", "<gray>Strike planned for Dec 26."], 5)
    # presents around the trunk, a big pile hides the elf door
    for k in range(26):
        ang = k / 26 * 2 * math.pi + 0.2
        rr = 17.4 + (k % 3) * 0.5
        x, z = round(rr * math.cos(ang)), round(rr * math.sin(ang))
        if air(x, G, z) and not (abs(x) <= 4 and z > 0):
            present(x, G, z, PRESENT_COLOURS[k % 6], big=(k % 4 == 0))
    present(-4, G, -1, "red_wool", big=True)
    present(-4, G, 1, "green_wool", big=True)
    present(-3, G, -2, "light_blue_wool")
    # low fence ring with gaps north and south
    for k in range(120):
        ang = k / 120 * 2 * math.pi
        x, z = round(19.2 * math.cos(ang)), round(19.2 * math.sin(ang))
        if abs(x) > 3:
            put(x, G, z, "spruce_fence")
    for (x, z) in [(4, 19), (-4, 19), (4, -19), (-4, -19)]:
        put(x, G, z, "spruce_log")
        put(x, G + 1, z, "soul_lantern")
    # parkour up the outside of the tree to the star (Easter egg); starts on the north side
    jumps = []
    y = 2
    ang = -math.pi / 2
    while y < top + 2:
        rr = max(4.5, 17.6 * (1 - (y - 2) / (top + 2)) + 3.2)
        x, z = round(rr * math.cos(ang)), round(rr * math.sin(ang))
        jumps.append((x, G + y, z))
        y += 1 if len(jumps) % 3 else 0
        ang += 2.6 / rr
    for i, (x, yy, z) in enumerate(jumps):
        clear(x, yy, z, x, yy + 2, z)
        put(x, yy - 1 if yy > G else yy, z, "packed_ice" if i % 4 else "gold_block")
        if i % 8 == 0:
            put(x, yy, z, "light_blue_carpet")
    (lx, ly, lz) = jumps[-1]
    fill(lx - 1, ly - 1, lz - 1, lx + 1, ly - 1, lz + 1, "gold_block")
    clear(lx - 1, ly, lz - 1, lx + 1, ly + 2, lz + 1)
    hidden_present(lx, ly, lz, "yellow_wool")
    holo("egg_star", lx + 0.5, ly + 2.2, lz + 0.5, ["<#FFD54F>You climbed the tree!", "<gray>Santa is impressed."], 8)
    holo("parkour", jumps[0][0] + 0.5, G + 2.6, jumps[0][2] + 0.5,
         ["<#FFD54F><b>TREE PARKOUR</b>", "<white>Climb to the star", "<gray>there's a present at the top"], 16)


# --- Mayor's Mansion ---------------------------------------------------------------------------------
MX0, MX1, MZ0, MZ1 = -30, 30, -88, -52    # front wall at z = -52


# --- Inside the mansion: every floor furnished ---------------------------------------------------------
# Ground floor (f1): lobby + reception + grand stairs, mayor's office (north), food court + banquet hall (west),
#                    fireplace lounge (east).
# First floor (f2):  gallery over the lobby with the chandelier, Hall of Mayors (north), Council Chamber with
#                    voting booths (west), ballroom + library (east).
# Top floor (f3):    mayor's suite (north), games room (middle), Santa's workshop (north-west), hot tub (north-east),
#                    four guest rooms (south). A hatch in the games room leads up into the clock tower.
def chair(x, y, z, looks):
    """A stair seat; looks = the way you face when sitting on it."""
    back = {"north": "south", "south": "north", "east": "west", "west": "east"}[looks]
    put(x, y, z, f"dark_oak_stairs[facing={back}]")


def sofa(x0, z0, x1, z1, y, looks):
    back = {"north": "south", "south": "north", "east": "west", "west": "east"}[looks]
    fill(x0, y, z0, x1, y, z1, f"mangrove_stairs[facing={back}]")


def table(x0, z0, x1, z1, y, top="dark_oak_slab[type=top]"):
    fill(x0, y, z0, x1, y, z1, top)


def hang(x, y_ceiling, z, drop=1, light="lantern"):
    """A lantern hanging on a chain under the ceiling block at y_ceiling."""
    for y in range(y_ceiling - drop, y_ceiling):
        if air(x, y, z):
            put(x, y, z, "chain")
    if air(x, y_ceiling - drop - 1, z):
        put(x, y_ceiling - drop - 1, z, f"{light}[hanging=true]")


def chandelier(x, z, y_ceiling, drop=2, r=2):
    for y in range(y_ceiling - drop, y_ceiling):
        put(x, y, z, "chain")
    yb = y_ceiling - drop - 1
    put(x, yb, z, "gold_block")
    for dx, dz in [(1, 0), (-1, 0), (0, 1), (0, -1)]:
        for i in range(1, r + 1):
            put(x + dx * i, yb, z + dz * i, "dark_oak_fence")
        put(x + dx * r, yb + 1, z + dz * r, "candle[candles=3,lit=true]")
        put(x + dx * r, yb - 1, z + dz * r, "lantern[hanging=true]")


def rug(x0, z0, x1, z1, y, inner, border, check=None):
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            edge = x in (x0, x1) or z in (z0, z1)
            c = border if edge else (check if check and (x + z) % 2 else inner)
            put(x, y, z, f"{c}_carpet")


def wall_x(x, z0, z1, y0, y1, b="spruce_planks", trim="dark_oak_log"):
    for z in range(z0, z1 + 1):
        for y in range(y0, y1 + 1):
            put(x, y, z, trim if (z - z0) % 6 == 0 or z == z1 else b)


def wall_z(z, x0, x1, y0, y1, b="spruce_planks", trim="dark_oak_log"):
    for x in range(x0, x1 + 1):
        for y in range(y0, y1 + 1):
            put(x, y, z, trim if (x - x0) % 6 == 0 or x == x1 else b)


def doorway(x0, z0, x1, z1, y, h=3):
    clear(x0, y, z0, x1, y + h - 1, z1)


def mini_tree(x, z, y, h=5):
    fill(x, y, z, x, y + h - 1, z, "spruce_log")
    for i in range(1, h + 1):
        r = max(0, (h - i) // 2 + (1 if i < h - 1 else 0))
        for dx in range(-r, r + 1):
            for dz in range(-r, r + 1):
                if (dx or dz) and abs(dx) + abs(dz) <= r + 1 and air(x + dx, y + i, z + dz):
                    put(x + dx, y + i, z + dz, "spruce_leaves[persistent=true]")
    put(x, y + h, z, "spruce_leaves[persistent=true]")
    put(x, y + h + 1, z, "gold_block")
    for k, (dx, dz) in enumerate([(1, 0), (-1, 1), (0, -1), (1, 1), (-1, -1), (0, 1)]):
        yy = y + 1 + k % 3
        if get(x + dx, yy, z + dz).startswith("minecraft:spruce_leaves"):
            put(x + dx, yy, z + dz, ["red_concrete", "gold_block", "light_blue_concrete"][k % 3])
    for k, (dx, dz) in enumerate([(2, 1), (-2, 0), (1, -2), (-1, 2)]):
        present(x + dx, y, z + dz, PRESENT_COLOURS[k])


def bed(x, z, y, colour, head_to):
    dz = {"north": -1, "south": 1}[head_to]
    put(x, y, z, f"{colour}_bed[facing={head_to},part=foot]")
    put(x, y, z + dz, f"{colour}_bed[facing={head_to},part=head]")


def mansion_inside(f1, f2, f3, eave, cz):
    x0, x1, z0, z1 = MX0 + 1, MX1 - 1, MZ0 + 1, MZ1 - 1      # -29..29, -87..-53
    c1, c2, c3 = f2 - 1, f3 - 1, f3 + 5                        # ceiling blocks of each floor (top floor: flat, under the roof)

    # ===== GROUND FLOOR =====================================================================
    # walls: wings at x = +-10, office at z = -73
    for x in (-10, 10):
        wall_x(x, z0, z1, f1, c1 - 1, "quartz_bricks", "quartz_pillar")
        doorway(x, -58, x, -56, f1)                   # lobby -> wings
    wall_z(-73, -9, 9, f1, c1 - 1, "quartz_bricks", "quartz_pillar")
    doorway(-1, -73, 1, -73, f1, 4)
    fill(-2, f1 + 4, -72, 2, f1 + 4, -72, "gold_block")
    # lobby: chequered marble, red carpet from the door to the office, reception, tree, benches, grand stairs
    for x in range(-9, 10):
        for z in range(-72, z1 + 1):
            put(x, f1 - 1, z, "quartz_block" if (x + z) % 2 else "polished_blackstone")
    fill(-1, f1, -72, 1, f1, z1, "red_carpet")
    fill(4, f1, -61, 8, f1, -61, "spruce_planks")                       # reception desk
    fill(4, f1 + 1, -61, 8, f1 + 1, -61, "dark_oak_slab[type=bottom]")
    put(8, f1, -62, "spruce_planks"); put(8, f1 + 1, -62, "dark_oak_slab[type=bottom]")
    put(5, f1 + 2, -61, "lantern"); put(7, f1 + 2, -61, "candle[candles=2,lit=true]")
    put(6, f1 + 2, -61, "bell[attachment=floor,facing=south]")
    fill(2, f1, -64, 5, f1 + 3, -64, "bookshelf")                         # behind the desk, clear of the stairs
    if XMAS:
        mini_tree(-5, -57, f1, 6)
    for (x, z) in [(-4, -61), (-4, -67), (4, -67)]:
        sofa(x, z, x, z + 1, f1, "east" if x < 0 else "west")
    for i in range(7):                                                      # grand double staircase, rising north
        for xs in ((-9, -7), (7, 9)):
            fill(xs[0], f1 + i, -64 - i, xs[1], f1 + i, -64 - i, "dark_oak_stairs[facing=north]")
            if i:
                fill(xs[0], f1, -64 - i, xs[1], f1 + i - 1, -64 - i, "dark_oak_planks")
        for xs in ((-9, -7), (7, 9)):
            if i < 6:
                clear(xs[0], c1, -64 - i, xs[1], c1, -64 - i)              # headroom through the first floor
    for x in (-6, 6):
        for i in range(7):
            put(x, f1 + i, -64 - i, "dark_oak_fence")
    for x in (-8, 8):
        put(x, f1 - 1, -63, "gold_block")
    # mayor's office: desk, chair, bookshelves, rug, flags, guest chairs. The vault trapdoor is behind the chair.
    for x in range(-9, 10):
        for z in range(z0, -73):
            put(x, f1 - 1, z, "dark_oak_planks")
    rug(-6, -86, 6, -76, f1, "blue", "yellow")
    fill(-5, f1, -83, 5, f1, -83, "dark_oak_planks")                     # the desk
    fill(-5, f1 + 1, -83, 5, f1 + 1, -83, "air")
    put(-3, f1 + 1, -83, "lantern"); put(3, f1 + 1, -83, "lectern[facing=north]")
    put(0, f1 + 1, -83, "gold_block")                                     # the VETO stamp
    put(0, f1, -85, "air")
    chair(0, f1, -85, "south")                                            # the mayor's chair
    put(0, f1, -86, "air")                                                # (trapdoor is in the floor here)
    for x in (-2, 2):
        chair(x, f1, -80, "north")
    fill(-9, f1, z0, 9, f1 + 4, z0, "bookshelf")
    for x in (-9, 9):
        fill(x, f1, -86, x, f1 + 3, -76, "bookshelf")
    for x in (-7, 7):
        fill(x, f1, -86, x, f1 + 4, -86, "red_wool")                    # flags behind the desk
        put(x, f1 + 5, -86, "gold_block")
    holo("room_office", 0.5, f1 + 4.6, -74.5, ["<#FFD54F><b>MAYOR'S OFFICE</b>", "<gray>Knock first."], 10)
    # west wing: banquet hall (south) + food court with 4 stalls and a kitchen (north)
    for x in range(x0, -10):
        for z in range(z0, z1 + 1):
            put(x, f1 - 1, z, "dark_oak_planks" if x in (x0, -11) or z in (z0, z1) else "spruce_planks")
    table(-26, -64, -14, -63, f1)
    for x in range(-26, -13):
        chair(x, f1, -65, "south")
        chair(x, f1, -62, "north")
        k = x % 4
        put(x, f1 + 1, -64 if x % 2 else -63, ["cake", "lantern", "candle[candles=4,lit=true]", "candle_cake[lit=true]"][k])
    chair(-27, f1, -64, "east"); chair(-13, f1, -63, "west")
    for x in (-24, -20, -16):
        chandelier(x, -63, c1, 1, 1)
    stalls = [("Gingerbread", "red_wool", -27), ("Mince Pies", "green_wool", -23),
              ("Roast Feast", "orange_wool", -19), ("Cocoa Bar", "brown_wool", -15)]
    for name, colour, sx in stalls:
        fill(sx - 1, f1, -80, sx + 2, f1, -80, "barrel[facing=up]")        # counter
        fill(sx - 1, f1 + 1, -80, sx + 2, f1 + 1, -80, "spruce_slab[type=bottom]")
        for x in range(sx - 1, sx + 3):
            for z in (-80, -79):
                put(x, f1 + 3, z, colour if (x + z) % 2 else "white_wool")
        put(sx - 1, f1 + 2, -80, "dark_oak_fence"); put(sx + 2, f1 + 2, -80, "dark_oak_fence")
        put(sx, f1 + 2, -80, "cake" if name != "Cocoa Bar" else "lantern")
        fill(sx - 1, f1, z0, sx + 2, f1, z0, "smoker[facing=south,lit=true]" if name != "Cocoa Bar"
             else "water_cauldron[level=3]")
        fill(sx - 1, f1 + 1, z0, sx + 2, f1 + 1, z0, "barrel[facing=south]")
        holo(f"stall_{name.split()[0].lower()}", sx + 1.0, f1 + 4.7, -78.5, [f"<#FFD54F>{name}"], 12)
    fill(x0, f1, z0, x0, f1 + 2, -82, "furnace[facing=east,lit=true]")
    for (tx, tz) in [(-25, -74), (-19, -74), (-13, -74), (-22, -70), (-16, -70)]:
        put(tx, f1, tz, "dark_oak_fence"); put(tx, f1 + 1, tz, "dark_oak_pressure_plate")
        chair(tx - 1, f1, tz, "east"); chair(tx + 1, f1, tz, "west")
    for x in (-25, -19, -13):
        hang(x, c1, -77)
    holo("room_food", -19.5, f1 + 4.4, -68.5, ["<#FF8A65><b>FOOD COURT</b>", "<gray>Grab a plate. It's all free."], 14)
    if XMAS:
        put(-28, f1, -86, "barrel[facing=up]")
        hidden_present(-28, f1 + 1, -86, "green_wool")        # hiding behind the kitchen counter
    # east wing: fireplace lounge
    for x in range(11, x1 + 1):
        for z in range(z0, z1 + 1):
            put(x, f1 - 1, z, "dark_oak_planks")
    fill(25, f1, -74, x1, c1 - 1, -66, "bricks")                        # the fireplace
    clear(26, f1, -72, 27, f1 + 3, -68)
    fill(27, f1 - 1, -72, 28, f1 - 1, -68, "netherrack")
    for z in range(-72, -67):
        put(27, f1, z, "campfire[lit=true,facing=west]")
    clear(25, f1, -71, 25, f1 + 2, -69)
    fill(24, f1 + 4, -74, 24, f1 + 4, -66, "dark_oak_slab[type=top]")   # mantelpiece
    for z in range(-74, -65, 2):
        put(24, f1 + 5, z, "candle[candles=3,lit=true]" if z % 4 else "lantern")
    for z in (-73, -72, -68, -67):
        put(24, f1 + 3, z, "red_wall_banner[facing=west]")             # stockings
    fill(22, f1 - 1, -73, 24, f1 - 1, -67, "polished_blackstone")
    rug(15, -74, 21, -66, f1, "red", "white", "green")
    sofa(14, -73, 14, -67, f1, "east")
    sofa(16, -75, 20, -75, f1, "south")
    sofa(16, -65, 20, -65, f1, "north")
    table(17, -71, 19, -69, f1)
    put(18, f1 + 1, -70, "candle[candles=4,lit=true]")
    if XMAS:
        mini_tree(20, -58, f1, 6)
    for x in range(12, x1 + 1):
        if air(x, f1, z0):
            fill(x, f1, z0, x, f1 + 4, z0, "bookshelf")
    for i, x in enumerate(range(13, 21)):                                # piano: white/black keys
        put(x, f1, -84, "black_concrete")
        put(x, f1 + 1, -84, "quartz_slab[type=bottom]" if i % 3 else "black_carpet")
    chair(16, f1, -82, "north"); chair(17, f1, -82, "north")
    put(26, f1, -84, "dark_oak_planks"); fill(26, f1 + 1, -84, 26, f1 + 1, -84, "white_carpet")    # chess table
    put(27, f1, -84, "dark_oak_planks"); put(27, f1 + 1, -84, "black_carpet")
    chair(25, f1, -84, "east"); chair(28, f1, -84, "west")
    for (x, z) in [(14, -58), (26, -58), (14, -80), (24, -80)]:
        chair(x, f1, z, "south" if z < -70 else "north")
        put(x + 1, f1, z, "dark_oak_fence"); put(x + 1, f1 + 1, z, "lantern")
    for (x, z) in [(14, -62), (24, -62), (17, -78), (24, -78), (12, -70)]:
        hang(x, c1, z, 1)
    chandelier(18, -70, c1, 1, 2)
    holo("room_lounge", 18.5, f1 + 4.4, -61.5, ["<#FF7043><b>FIRESIDE LOUNGE</b>", "<gray>Warm your hands. Stay a while."], 14)
    for (x, z) in [(-6, -68), (6, -68), (-6, -55), (6, -55)]:
        hang(x, c1, z, 0)

    # ===== FIRST FLOOR ====================================================================
    for x in (-10, 10):
        wall_x(x, z0, z1, f2, c2 - 1)
        doorway(x, -58, x, -56, f2)
    wall_z(-73, -9, 9, f2, c2 - 1)
    doorway(-1, -73, 1, -73, f2)
    # gallery: atrium over the lobby with the big chandelier, railings round every hole
    clear(-3, c1, -66, 3, c1, -58)
    for x in range(-4, 5):
        for z in range(-67, -56):
            if x in (-4, 4) or z in (-67, -57):
                put(x, f2, z, "dark_oak_fence")
    for z in range(-70, -63):
        put(-6, f2, z, "dark_oak_fence"); put(6, f2, z, "dark_oak_fence")
    for x in list(range(-9, -6)) + list(range(7, 10)):
        put(x, f2, -63, "dark_oak_fence")
    fill(-1, f2, -56, 1, f2, z1, "red_carpet")
    chandelier(0, -62, c2, 3, 3)
    for i in range(7):                                                      # stairs to the top floor, rising south
        for xs in ((-9, -7), (7, 9)):
            fill(xs[0], f2 + i, -60 + i, xs[1], f2 + i, -60 + i, "dark_oak_stairs[facing=south]")
            if i < 6:
                clear(xs[0], c2, -60 + i, xs[1], c2, -60 + i)
    # Hall of Mayors: portraits of past mayors, trophies, a crown on a pedestal
    rug(-2, -86, 2, -74, f2, "red", "yellow")
    for k, x in enumerate((-8, -4, 4, 8)):
        fill(x - 1, f2 + 1, z0, x + 1, f2 + 4, z0, "dark_oak_planks")
        fill(x, f2 + 2, z0, x, f2 + 3, z0, ["red_concrete", "blue_concrete", "green_concrete", "purple_concrete"][k])
        put(x, f2, z0 + 1, "quartz_pillar"); put(x, f2 + 1, z0 + 1, "lantern")
    put(0, f2, -80, "quartz_pillar"); put(0, f2 + 1, -80, "gold_block")
    for x in (-9, 9):
        for z in range(-85, -74, 3):
            put(x if x < 0 else x, f2, z, "quartz_pillar"); put(x, f2 + 1, z, "gold_block" if z % 2 else "diamond_block")
    holo("room_mayors", 0.5, f2 + 3.4, -80.5, ["<#FFD54F><b>HALL OF MAYORS</b>", "<gray>Every mayor gets a portrait.",
                                               "<white>Next one: <#FFD54F>%vetocore_mayor%"], 12)
    hang(-5, c2, -80); hang(5, c2, -80)
    # Council Chamber (west): podium, tiered seats, voting booths, ballot box
    for x in range(x0, -10):
        for z in range(z0, z1 + 1):
            put(x, f2 - 1, z, "dark_oak_planks" if (x + z) % 2 else "spruce_planks")
    fill(x0, f2, -74, -26, f2, -66, "quartz_block")                     # the podium
    fill(x0, f2 + 1, -74, x0, f2 + 5, -66, "red_wool")                  # VETO wall
    fill(x0, f2 + 5, -74, x0, f2 + 5, -66, "gold_block")
    for z in (-73, -71, -69, -67):
        put(x0, f2 + 3, z, "gold_block")
    put(-28, f2 + 1, -70, "gold_block"); put(-28, f2 + 2, -70, "dark_oak_stairs[facing=west]")
    put(-26, f2 + 1, -70, "lectern[facing=east]")
    for k, x in enumerate((-22, -19, -16, -13)):                          # tiered benches facing the podium
        for z in range(-77, -62):
            if k:
                fill(x, f2, z, x + 2, f2 + k - 1, z, "dark_oak_planks")
            if z != -70:
                put(x + 1, f2 + k, z, "spruce_stairs[facing=east]")
    for x in range(-23, -11):
        put(x, f2 - 1, -70, "red_wool")
    for k, bx in enumerate((-27, -23, -19, -15)):                         # voting booths
        fill(bx - 1, f2, z0, bx - 1, f2 + 2, z0 + 3, "spruce_planks")
        fill(bx + 1, f2, z0, bx + 1, f2 + 2, z0 + 3, "spruce_planks")
        fill(bx - 1, f2 + 3, z0, bx + 1, f2 + 3, z0 + 3, "white_wool")
        put(bx, f2, z0, "lectern[facing=south]")
    put(-12, f2, -83, "barrel[facing=up]"); put(-12, f2 + 1, -83, "gold_block")
    holo("room_council", -20.5, f2 + 4.6, -66.5, ["<#FF5252><b>COUNCIL CHAMBER</b>", "<white>This month: <#FFD54F>%vetocore_rule_active%",
                                                   "<gray>Election: %vetocore_election_when%"], 16)
    holo("booths", -21.5, f2 + 4.3, -83.5, ["<white>Voting booths", "<gray>/mayor to vote"], 8)
    for x in (-24, -16):
        chandelier(x, -70, c2, 1, 1)
    hang(-21, c2, -57); hang(-15, c2, -57)
    for x in (-26, -20, -14):
        put(x, f2, -54, "dark_oak_fence"); put(x, f2 + 1, -54, "dark_oak_slab[type=bottom]")  # campaign desks
        chair(x, f2, -55, "south")
        put(x, f2 + 2, -54, "candle[candles=1,lit=true]")
    # east: ballroom (south) + library (north)
    wall_z(-73, 11, x1, f2, c2 - 1)
    doorway(18, -73, 20, -73, f2)
    fill(27, f2, -72, x1, c2 - 1, -68, "bricks")                          # chimney breast from the lounge
    for x in range(11, x1 + 1):
        for z in range(-72, z1 + 1):
            put(x, f2 - 1, z, "quartz_block" if (x + z) % 2 else "polished_blackstone")
    fill(25, f2, -66, x1, f2, -58, "dark_oak_planks")                     # stage
    for z in (-65, -63, -61, -59):
        put(26, f2 + 1, z, "note_block")
    put(27, f2 + 1, -62, "jukebox")
    for z in range(-72, -66):
        if air(26, f2, z):
            chair(26, f2, z, "west")
    chandelier(18, -63, c2, 1, 2)
    if XMAS:
        put(13, c2 - 1, -55, "spruce_leaves[persistent=true]"); put(13, c2 - 2, -55, "red_wool")
        holo("egg_mistletoe", 13.5, f2 + 2.6, -54.5, ["<#7CB342>Mistletoe.", "<gray>Don't look up. Too late."], 4)
    holo("room_ballroom", 18.5, f2 + 4.6, -56.5, ["<#B39DDB><b>BALLROOM</b>", "<gray>New Year's Eve party here."], 14)
    for x in range(11, x1 + 1):
        for z in range(z0, -73):
            put(x, f2 - 1, z, "dark_oak_planks")
    fill(11, f2, z0, x1, f2 + 4, z0, "bookshelf")
    for z in (-84, -81, -78):
        fill(12, f2, z, 16, f2 + 2, z, "bookshelf")
        fill(22, f2, z, 28, f2 + 2, z, "bookshelf")
        put(17, f2 + 3, z, "air")
    rug(17, -86, 21, -74, f2, "brown", "red")
    put(19, f2, -80, "enchanting_table")
    for (x, z) in [(13, -75), (27, -75)]:
        chair(x, f2, z, "east" if x < 20 else "west")
        put(x + (1 if x < 20 else -1), f2, z, "dark_oak_fence"); put(x + (1 if x < 20 else -1), f2 + 1, z, "lantern")
    put(21, f2, -76, "lectern[facing=west]")
    holo("egg_codex", 21.5, f2 + 2.6, -75.5, ["<#FFD54F>The Veto Codex, vol. 1", "<gray>Rule 1: the mayor is always right.",
                                              "<gray>Rule 2: see rule 1. Vetoed."], 5)
    holo("room_library", 19.5, f2 + 4.2, -76.5, ["<#8D6E63><b>LIBRARY</b>"], 10)
    for x in (14, 25):
        hang(x, c2, -79)
    if XMAS:
        hidden_present(28, f2 + 3, -84, "light_blue_wool")     # on top of a bookshelf
        put(28, f2 + 2, -84, "bookshelf")

    # ===== TOP FLOOR ======================================================================
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            if get(x, f3 - 1, z) == "minecraft:dark_oak_planks":
                put(x, f3 - 1, z, "spruce_planks")
    fill(-29, f3 - 1, -70, 29, f3 - 1, -66, "dark_oak_planks")         # corridor
    fill(-28, f3, -68, 28, f3, -68, "red_carpet")
    for z in (-71, -65):
        wall_z(z, x0, -10, f3, f3 + 4)
        wall_z(z, 10, x1, f3, f3 + 4)
    wall_z(-71, -9, 9, f3, f3 + 4)
    for x in (-20, 20):
        wall_x(x, -64, z1, f3, f3 + 4)
    for x in (-10, 10):
        wall_x(x, z0, -72, f3, f3 + 4)
        wall_x(x, -64, z1, f3, f3 + 4)
    for x in range(-28, 29, 8):
        put(x, f3, -66 if x % 16 else -70, "dark_oak_fence"); put(x, f3 + 1, -66 if x % 16 else -70, "lantern")
    # guest rooms
    names = ["Guest Room 1", "Guest Room 2", "Guest Room 3", "Room 4: Booked by Santa"]
    for k, (rx0, rx1) in enumerate([(-29, -21), (-19, -11), (11, 19), (21, 29)]):
        cx_ = (rx0 + rx1) // 2
        doorway(cx_, -65, cx_, -65, f3)
        colour = ["red", "green", "light_blue", "red"][k]
        bed(cx_ - 1, -55, f3, colour, "south"); bed(cx_ + 1, -55, f3, colour, "south")
        put(cx_, f3, -54, "barrel[facing=up]"); put(cx_, f3 + 1, -54, "lantern")
        rug(cx_ - 2, -61, cx_ + 2, -57, f3, "white", colour)
        fill(rx0, f3, -63, rx0, f3 + 2, -62, "barrel[facing=east]")        # wardrobe
        put(rx1, f3, -62, "chest[facing=west]")
        chair(rx1, f3, -58, "west")
        holo(f"room_guest{k + 1}", cx_ + 0.5, f3 + 4.3, -63.5, [f"<white>{names[k]}"], 6)
    holo("egg_room4", 25.5, f3 + 2.4, -58.5, ["<gray>Santa has booked this room", "<gray>every year since 1822.", "<gray>He has never shown up."], 4)
    if XMAS:
        hidden_present(21, f3 + 3, -63, "red_wool")                   # on top of the wardrobe in Santa's room
    # games room in the middle: pool table, darts, arcade, and the secret hatch to the clock room
    fill(-2, f3, -63, 2, f3, -61, "dark_oak_planks")
    fill(-2, f3 + 1, -63, 2, f3 + 1, -61, "green_carpet")
    for (x, z) in [(-2, -63), (2, -63), (-2, -61), (2, -61), (0, -63), (0, -61)]:
        put(x, f3 + 1, z, "black_carpet")
    for x in (-5, 5):
        put(x, f3, -63, "jukebox" if x < 0 else "note_block"); put(x, f3 + 1, -63, "lantern")
    fill(-4, f3, -64, 4, f3, -64, "air")
    chandelier(0, -62, c3, 2, 1)
    # hatch: a quartz column with a ladder up into the clock tower
    fill(0, f3, -55, 0, eave - 1, -55, "quartz_pillar")
    for y in range(f3, eave + 1):
        put(0, y, -56, "ladder[facing=north]")
    holo("room_games", 0.5, f3 + 3.6, -59.5, ["<#4FC3F7><b>GAMES ROOM</b>"], 10)
    holo("egg_hatch", 1.5, f3 + 2.2, -56.5, ["<gray>Is that a ladder?", "<gray>Where does it go?"], 3)
    # mayor's suite
    doorway(-1, -71, 1, -71, f3)
    rug(-6, -86, 6, -74, f3, "purple", "yellow")
    bed(-1, -85, f3, "red", "north"); bed(0, -85, f3, "red", "north"); bed(1, -85, f3, "red", "north")
    for x in (-3, 3):
        put(x, f3, z0, "barrel[facing=up]"); put(x, f3 + 1, z0, "lantern")
    fill(-9, f3, -86, -8, f3 + 2, -84, "barrel[facing=east]")            # wardrobe
    put(8, f3, -78, "ender_chest[facing=west]")
    put(-8, f3, -78, "dark_oak_planks"); chair(-8, f3, -77, "north"); put(-8, f3 + 1, -78, "lantern")
    fill(7, f3, z0, 9, f3 + 3, z0, "bricks")
    put(8, f3, z0, "campfire[lit=true,facing=south]")
    holo("room_suite", 0.5, f3 + 4.2, -72.5, ["<#FFD54F><b>MAYOR'S SUITE</b>", "<gray>Do not disturb. Napping since the election."], 8)
    # Santa's workshop (north-west)
    doorway(-20, -71, -18, -71, f3)
    for x in range(-28, -11, 3):
        put(x, f3, -86, "crafting_table")
        put(x + 1, f3, -86, "loom[facing=south]")
    fill(-27, f3, -80, -13, f3, -80, "rail[shape=east_west]")             # toy conveyor
    # toys riding the conveyor (VetoCore item displays, slowly turning) and wrapped gifts in crates
    toys = ["firework_rocket", "music_disc_cat", "cake", "goat_horn", "golden_apple"]
    for k, x in enumerate(range(-26, -12, 3)):
        show(f"workshop_toy_{k}", "item", x + 0.5, f3 + 1.35, -79.5, item=toys[k % len(toys)], scale=0.7, spin=10, bob=0.05, view=24)
    for x in (-27, -15):
        fill(x, f3, -76, x + 1, f3, -75, "barrel[facing=up]")
        put(x, f3 + 1, -76, "chest[facing=south]")
        put(x + 1, f3 + 1, -75, "candle[candles=3,lit=true]")
        put(x + 1, f3 + 1, -76, "decorated_pot")

    holo("room_workshop", -19.5, f3 + 4.2, -76.5, ["<#7CB342><b>SANTA'S WORKSHOP</b>", "<gray>Elves only. (You're an elf now.)"], 10)
    hang(-24, c3, -80, 2); hang(-16, c3, -80, 2)
    # hot tub (north-east)
    doorway(18, -71, 20, -71, f3)
    fill(14, f3, -84, 22, f3, -78, "quartz_block")
    fill(15, f3, -83, 21, f3, -79, "water")
    fill(15, f3 - 1, -83, 21, f3 - 1, -79, "sea_lantern")
    for x in (14, 22):
        put(x, f3 + 1, -84, "lantern"); put(x, f3 + 1, -78, "lantern")
    fill(26, f3, -86, 28, f3 + 2, -86, "white_wool")                     # towels
    for (x, z) in [(25, -76), (27, -76)]:
        chair(x, f3, z, "north")
    holo("egg_hottub", 18.5, f3 + 2.6, -81.5, ["<#4FC3F7>Hot tub", "<gray>It's warm. (It is not. It's December.)"], 6)
    hang(18, c3, -81, 2)

    # A flat ceiling over the top floor: no looking up into the roof, rooms closed on top. Beams every 6 blocks.
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            if "ladder" in get(x, c3, z):
                continue
            put(x, c3, z, "dark_oak_log[axis=z]" if (x - MX0) % 6 == 0 else "spruce_planks")

def mansion():
    f1, f2, f3, eave = G, G + 7, G + 14, G + 21
    fill(MX0 - 2, SURF, MZ0 - 2, MX1 + 2, SURF, MZ1 + 2, "polished_deepslate")
    for fy in (f1, f2, f3):
        fill(MX0, fy - 1, MZ0, MX1, fy - 1, MZ1, "dark_oak_planks")
    for x in range(MX0, MX1 + 1):
        for z in range(MZ0, MZ1 + 1):
            if x in (MX0, MX1) or z in (MZ0, MZ1):
                for y in range(f1, eave):
                    corner = x in (MX0, MX1) and z in (MZ0, MZ1)
                    post = (x - MX0) % 6 == 0 and z in (MZ0, MZ1) or (z - MZ0) % 6 == 0 and x in (MX0, MX1)
                    if corner or post:
                        b = "quartz_pillar" if y < f3 else "dark_oak_log"
                    elif y == f1:
                        b = "polished_deepslate"                 # stone base course
                    elif y in (f2 - 1, f3 - 1):
                        b = "dark_oak_planks"
                    elif y < f3:
                        b = "quartz_bricks"
                    else:
                        b = "spruce_planks"
                    put(x, y, z, b)
    # Windows change per floor (design §2): arched on the ground floor, paired on the first, short and square
    # under the eaves. Posts every 6 blocks frame each bay.
    def bay_windows(along, fixed, on_x):
        def at(u, y):
            return (u, y, fixed) if on_x else (fixed, y, u)
        for u in along:
            o = u - (MX0 if on_x else MZ0)
            if o % 6 == 3:                                       # ground floor: 3 wide, arched head
                for du in (-1, 0, 1):
                    for y in range(f1 + 1, f1 + 5):
                        put(*at(u + du, y), "glass")
                put(*at(u - 1, f1 + 4), f"quartz_stairs[half=top,facing={'west' if on_x else 'north'}]")
                put(*at(u + 1, f1 + 4), f"quartz_stairs[half=top,facing={'east' if on_x else 'south'}]")
                put(*at(u, f1 + 5), "chiseled_quartz_block")
                for y in (f3 + 2, f3 + 3):                       # top floor: 3 wide, 2 tall
                    for du in (-1, 0, 1):
                        put(*at(u + du, y), "glass")
            if o % 6 in (2, 4):                                  # first floor: a pair, 1 wide, 4 tall
                for y in range(f2 + 1, f2 + 5):
                    put(*at(u, y), "glass")
        return at
    bay_windows(range(MX0 + 1, MX1), MZ0, True)
    bay_windows(range(MX0 + 1, MX1), MZ1, True)
    bay_windows(range(MZ0 + 1, MZ1), MX0, False)
    bay_windows(range(MZ0 + 1, MZ1), MX1, False)
    # roof: dark oak gable along x
    half = (MZ1 - MZ0) // 2 + 1
    for i in range(half + 1):
        y = eave + i
        zn, zs = MZ0 - 1 + i, MZ1 + 1 - i
        if zn > zs:
            break
        for x in range(MX0 - 1, MX1 + 2):
            put(x, y, zn, "dark_oak_stairs[facing=south]")
            put(x, y, zs, "dark_oak_stairs[facing=north]")
            for z in range(zn + 1, zs):
                if x in (MX0, MX1):
                    put(x, y, z, "spruce_planks")
        if XMAS and i == 0:                                      # lights along the front eave
            for x in range(MX0 - 1, MX1 + 2):
                put(x, y - 1, zs + 1, LIGHT_COLOURS[x % len(LIGHT_COLOURS)] if x % 2 == 0 else "chain")
    ridge = eave + half
    fill(MX0 - 1, ridge, (MZ0 + MZ1) // 2, MX1 + 1, ridge, (MZ0 + MZ1) // 2, "dark_oak_slab[type=bottom]")

    # --- Dormers break up the long front slope ------------------------------------------------------
    for cx in (-24, -15, 15, 24):
        fill(cx - 2, eave, MZ1 - 4, cx + 2, eave + 3, MZ1, "spruce_planks")
        clear(cx - 1, eave, MZ1 - 3, cx + 1, eave + 2, MZ1 - 1)
        fill(cx - 1, eave + 1, MZ1, cx + 1, eave + 2, MZ1, "glass")
        put(cx, eave, MZ1, "spruce_trapdoor[half=top,facing=south,open=false]")
        for j in range(4):
            y = eave + 4 + j
            l, r = cx - 3 + j, cx + 3 - j
            if l > r:
                break
            for z in range(MZ1 - 5, MZ1 + 2):
                put(l, y, z, "dark_oak_stairs[facing=east]")
                put(r, y, z, "dark_oak_stairs[facing=west]")
                for x in range(l + 1, r):
                    put(x, y, z, "dark_oak_planks" if l + 1 < r - 1 or j == 3 else "dark_oak_slab[type=bottom]")
            if l == r:
                for z in range(MZ1 - 5, MZ1 + 2):
                    put(l, y, z, "dark_oak_slab[type=bottom]")

    # --- Centre pavilion: steps 3 forward, its own gable, the clock and the speech balcony ----------
    PZ = MZ1 + 3                                                 # pavilion front wall
    for x in range(-9, 10):
        for z in range(MZ1 + 1, PZ + 1):
            if x in (-9, 9) or z == PZ:
                for y in range(f1, eave):
                    post = x in (-9, 9, -3, 3) and z == PZ or x in (-9, 9) and z == MZ1 + 1
                    if post:
                        b = "quartz_pillar"
                    elif y == f1:
                        b = "polished_deepslate"
                    elif y == f2 - 1:
                        b = "gold_block"
                    elif y == f3 - 1:
                        b = "dark_oak_planks"
                    else:
                        b = "quartz_bricks"
                    put(x, y, z, b)
            else:
                for y in range(f1, eave):
                    put(x, y, z, "air")
    for fy in (f1, f2, f3):                                      # floors run into it; wide openings to the house
        fill(-8, fy - 1, MZ1 + 1, 8, fy - 1, PZ - 1, "dark_oak_planks" if fy > f1 else "polished_blackstone")
        clear(-2, fy, MZ1, 2, fy + 3, MZ1)
    fill(-1, f1 - 1, MZ1, 1, f1 - 1, PZ - 1, "red_carpet")
    fill(-1, f1, MZ1, 1, f1, PZ - 1, "red_carpet")
    # front: grand door (gold frame) flanked by arched windows; balcony doors; short top windows
    clear(-2, f1, PZ, 2, f1 + 4, PZ)
    fill(-2, f1 + 5, PZ, 2, f1 + 5, PZ, "gold_block")
    put(-2, f1 + 4, PZ, "quartz_stairs[half=top,facing=west]"); put(2, f1 + 4, PZ, "quartz_stairs[half=top,facing=east]")
    for cx in (-6, 6):
        fill(cx - 1, f1 + 1, PZ, cx + 1, f1 + 4, PZ, "glass")
        put(cx - 1, f1 + 4, PZ, "quartz_stairs[half=top,facing=west]")
        put(cx + 1, f1 + 4, PZ, "quartz_stairs[half=top,facing=east]")
        for x in (cx - 1, cx + 1):
            fill(x, f2 + 1, PZ, x, f2 + 4, PZ, "glass")
        fill(cx - 1, f3 + 1, PZ, cx + 1, f3 + 2, PZ, "glass")
    clear(-1, f2, PZ, 1, f2 + 3, PZ)
    for z in range(MZ1 + 1, PZ):                                 # side windows
        for x in (-9, 9):
            if z == MZ1 + 2:
                fill(x, f1 + 1, z, x, f1 + 4, z, "glass")
                fill(x, f2 + 1, z, x, f2 + 4, z, "glass")
    # the speech balcony on columns, now in front of the pavilion
    fill(-9, f2 - 1, PZ + 1, 9, f2 - 1, MZ1 + 6, "dark_oak_planks")
    fill(-9, f2 - 1, MZ1 + 6, 9, f2 - 1, MZ1 + 6, "gold_block")
    for x in range(-9, 10):
        put(x, f2, MZ1 + 6, "quartz_pillar" if x % 3 == 0 else "quartz_slab[type=bottom]")
    for z in range(PZ + 1, MZ1 + 6):
        put(-9, f2, z, "quartz_slab[type=bottom]")
        put(9, f2, z, "quartz_slab[type=bottom]")
    for x in (-9, -3, 3, 9):
        fill(x, G, MZ1 + 6, x, f2 - 2, MZ1 + 6, "quartz_pillar")
    fill(-1, f2, PZ + 1, 1, f2, MZ1 + 4, "red_carpet")
    put(0, f2, MZ1 + 5, "dark_oak_fence")
    put(0, f2 + 1, MZ1 + 5, "lectern[facing=north]")
    for i in range(1, 4):                                        # steps up to the door, under the balcony
        fill(-6, SURF, PZ + i, 6, SURF, PZ + i, "polished_deepslate")
    fill(-4, G, PZ + 1, 4, G, PZ + 1, "quartz_slab[type=bottom]")
    fill(-1, G, PZ + 1, 1, G, PZ + 1, "red_carpet")
    for x in (-9, -3, 3, 9):
        put(x, f2 + 1, MZ1 + 6, "lantern")
    for x in (-5, 5):
        put(x, f1 + 4, PZ + 1, "lantern")
    # pavilion gable (ridge north-south) meeting the main roof, with a hollow attic behind the clock
    for i in range(11):
        y = eave + i
        l, r = -10 + i, 10 - i
        if l > r:
            break
        zback = MZ1 + 1 - i - 1                                  # just inside the main roof slope
        for z in range(zback, PZ + 2):
            if l == r:
                put(l, y, z, "dark_oak_slab[type=bottom]")
                continue
            put(l, y, z, "dark_oak_stairs[facing=east]")
            put(r, y, z, "dark_oak_stairs[facing=west]")
            for x in range(l + 1, r):
                put(x, y, z, "air")
        for x in range(l + 1, r):                                # the pediment (front gable wall)
            put(x, y, PZ, "quartz_bricks")
    # Clock: a 7-wide calcite dial in a dark oak ring; VetoCore turns the hands to Amman time.
    dial_y = eave
    for dx in range(-4, 5):
        for dy in range(-4, 5):
            d = math.hypot(dx, dy)
            if d <= 3.4:
                put(dx, dial_y + dy, PZ, "calcite")
            elif d <= 4.4:
                put(dx, dial_y + dy, PZ, "stripped_dark_oak_log[axis=z]")
    face = PZ + 1.0
    for h in range(12):
        a = h / 12 * 2 * math.pi
        show(f"clock_mark_{h}", "block", 0.5 + 2.8 * math.sin(a), dial_y + 0.5 + 2.8 * math.cos(a) - (0.2 if h % 3 == 0 else 0.13),
             face, block="gold_block" if h % 3 == 0 else "polished_blackstone", scale=0.4 if h % 3 == 0 else 0.26, view=96)
    show("clock_hour", "block", 0.5, dial_y + 0.5, face + 0.01, block="polished_blackstone", hand="hour",
         hand_size=(0.24, 1.7), view=96)
    show("clock_minute", "block", 0.5, dial_y + 0.5, face + 0.08, block="polished_blackstone", hand="minute",
         hand_size=(0.14, 2.6), view=96)
    show("clock_pin", "block", 0.5, dial_y + 0.38, face + 0.1, block="gold_block", scale=0.24, view=96)
    fill(-8, G + 19, MZ1, 8, G + 19, PZ - 1, "spruce_planks")              # pavilion top floor gets the ceiling too
    put(0, G + 19, MZ1 - 4, "ladder[facing=north]")
    # catwalk from the games-room ladder to the back of the clock (the clock-room Easter egg)
    fill(-1, eave, MZ1 - 3, 1, eave, PZ - 1, "spruce_planks")
    hidden_present(0, eave + 1, PZ - 1, "purple_wool")
    holo("egg_clock", 0.5, eave + 2.6, PZ - 1.5, ["<#B39DDB>Tick tock.", "<gray>The mayor is always late."], 5)
    put(0, eave + 3, PZ - 2, "lantern[hanging=true]")
    put(0, eave + 4, PZ - 2, "chain")

    # --- Chimneys: 3x3 brick stacks through the ridge, stone caps, smoke from a hidden campfire ---------
    rz = (MZ0 + MZ1) // 2
    for cx in (MX0 + 6, MX1 - 6):
        fill(cx - 1, eave, rz - 1, cx + 1, ridge + 4, rz + 1, "bricks")
        put(cx, ridge + 2, rz, "hay_block")
        put(cx, ridge + 3, rz, "campfire[lit=true,signal_fire=true]")
        put(cx, ridge + 4, rz, "air")
        fill(cx - 1, ridge + 5, rz - 1, cx + 1, ridge + 5, rz + 1, "stone_brick_slab[type=bottom]")
        put(cx, ridge + 5, rz, "air")
    hidden_present(MX1 - 3, ridge - 3, rz + 4, "red_wool")
    for x in range(MX0 - 1, MX1 + 2):                 # snow on the roof
        for z in range(MZ0 - 1, PZ + 3):
            for y in range(H - 1, eave - 1, -1):
                b = get(x, y, z)
                if b != "minecraft:air":
                    if ("stairs" in b or "slab" in b) and air(x, y + 1, z) and (x + z) % 3:
                        put(x, y + 1, z, "snow[layers=1]")
                    break
    cz = MZ1 - 4
    # inside: every floor fully furnished (see mansion_inside below)
    fill(MX0 + 1, f1, MZ0 + 1, MX1 - 1, eave - 1, MZ1 - 1, "air")
    for fy in (f2, f3):
        fill(MX0 + 1, fy - 1, MZ0 + 1, MX1 - 1, fy - 1, MZ1 - 1, "dark_oak_planks")
    mansion_inside(f1, f2, f3, eave, cz)
    # secret vault under the desk: trapdoor behind the chair, ladder down (Easter egg)
    vy = G - 7
    fill(-6, vy - 1, MZ0 + 1, 6, vy + 4, MZ0 + 9, "polished_deepslate")
    clear(-5, vy, MZ0 + 2, 5, vy + 3, MZ0 + 8)
    fill(-5, vy - 1, MZ0 + 2, 5, vy - 1, MZ0 + 8, "gold_block")
    put(0, f1 - 1, MZ0 + 2, "spruce_trapdoor[half=top,facing=south]")
    for y in range(vy, f1 - 1):
        put(0, y, MZ0 + 2, "ladder[facing=south]")
        put(0, y, MZ0 + 1, "polished_deepslate")
    for x in (-4, -2, 2, 4):
        put(x, vy, MZ0 + 8, "chest[facing=north]")
    put(-4, vy, MZ0 + 4, "lectern[facing=east]")
    put(4, vy + 3, MZ0 + 5, "soul_lantern[hanging=true]")
    put(-4, vy + 3, MZ0 + 5, "soul_lantern[hanging=true]")
    hidden_present(3, vy, MZ0 + 4, "yellow_wool")
    holo("egg_vault", 0.5, vy + 2.4, MZ0 + 5.5, ["<#FFD54F>The Mayor's secret archive", "<gray>Nothing to see here. Really.",
                                                  "<dark_gray>(Every veto ever cast is filed in here.)"], 6)
    if XMAS:  # wreaths on the front, a tree inside
        for x in (-12, 12):
            for (dx, dy) in [(-1, 0), (1, 0), (0, 1), (0, -1), (-1, 1), (1, 1), (-1, -1), (1, -1)]:
                put(x + dx, f1 + 3 + dy, MZ1 + 1, "spruce_leaves[persistent=true]")
            put(x, f1 + 2, MZ1 + 1, "red_wool")
        sleigh(ridge)
    return ridge


# --- Santa's sleigh flying over the mansion (XMAS) -------------------------------------------------
def sleigh(ridge):
    y0 = ridge + 9
    sz = -70
    # sleigh body: red with gold trim, curled front, runners below; the gift sack hides a present
    fill(8, y0, sz - 2, 16, y0 + 2, sz + 2, "red_concrete")
    clear(9, y0 + 1, sz - 1, 15, y0 + 2, sz + 1)
    fill(8, y0 + 2, sz - 2, 16, y0 + 2, sz - 2, "gold_block")
    fill(8, y0 + 2, sz + 2, 16, y0 + 2, sz + 2, "gold_block")
    fill(16, y0 + 3, sz - 2, 16, y0 + 4, sz + 2, "red_concrete")
    fill(7, y0 + 1, sz - 2, 7, y0 + 2, sz + 2, "red_concrete")
    fill(6, y0 + 2, sz - 2, 6, y0 + 3, sz + 2, "gold_block")
    for z in (sz - 2, sz + 2):
        fill(6, y0 - 1, z, 17, y0 - 1, z, "gold_block")
        put(5, y0, z, "gold_block")
    fill(11, y0 + 1, sz - 1, 14, y0 + 3, sz + 1, "red_wool")      # the sack
    put(12, y0 + 4, sz, "red_wool")
    hidden_present(10, y0 + 1, sz, "green_wool")
    # Santa (seat) and reins to 8 reindeer flying up and away to the west, Rudolph in front
    put(15, y0 + 1, sz, "dark_oak_stairs[facing=east]")
    deer = []
    for k in range(4):
        x = 0 - k * 6
        y = y0 + 2 + k * 2
        for z in (sz - 2, sz + 2):
            deer.append((x, y, z))
    deer.append((-26, y0 + 11, sz))
    for (x, y, z) in deer:
        fill(x, y, z, x + 3, y + 1, z, "brown_terracotta")       # body
        put(x, y - 1, z, "dark_oak_fence")                        # legs
        put(x + 3, y - 1, z, "dark_oak_fence")
        put(x - 1, y + 2, z, "brown_terracotta")                  # neck + head
        put(x - 2, y + 2, z, "brown_terracotta")
        put(x - 3, y + 2, z, "red_concrete" if (x, z) == (-26, sz) else "white_terracotta")
        put(x - 1, y + 3, z, "dark_oak_fence")                    # antlers
        put(x - 1, y + 4, z - 1, "dark_oak_fence")
        put(x - 1, y + 4, z + 1, "dark_oak_fence")
    string = [(6, y0 + 2, sz - 2), (6, y0 + 2, sz + 2)]
    for (a, b) in [(string[0], (3, y0 + 3, sz - 2)), (string[1], (3, y0 + 3, sz + 2)),
                   ((-1, y0 + 4, sz - 2), (-3, y0 + 5, sz)), ((-1, y0 + 4, sz + 2), (-3, y0 + 5, sz)),
                   ((-21, y0 + 9, sz), (-23, y0 + 11, sz))]:
        (x0, y_0, z0), (x1, y1, z1) = a, b
        n = max(abs(x1 - x0), abs(z1 - z0), 1)
        for i in range(n + 1):
            t = i / n
            put(round(x0 + (x1 - x0) * t), round(y_0 + (y1 - y_0) * t), round(z0 + (z1 - z0) * t), "chain")
    holo("egg_sleigh", 12.5, y0 + 6, sz + 0.5, ["<#FF5252>Ho ho ho!", "<gray>Parking ticket: $50"], 10)


# --- Notice board (left of the mansion) -------------------------------------------------------------
def notice_board(cx=-52, z=-44):
    """A roofed board with three pinned sheets (design: docs/agent/design/notice-board.png). Every line of text
    is a VetoCore TextDisplay lying ON its sheet, so nothing floats. Clicking the board opens /mayor."""
    fill(cx - 9, SURF, z - 2, cx + 9, SURF, z + 4, "spruce_planks")
    fill(cx - 8, SURF, z + 1, cx + 8, SURF, z + 1, "stripped_spruce_log[axis=x]")       # threshold in front
    for x in (cx - 6, cx + 6):                                                             # posts stand 1 proud
        fill(x, G, z, x, G + 8, z + 1, "dark_oak_log")
    fill(cx - 5, G, z, cx + 5, G + 8, z, "dark_oak_planks")                                # frame
    fill(cx - 5, G + 2, z, cx + 5, G + 7, z, "spruce_planks")                              # the board ("cork")
    fill(cx - 5, G + 1, z, cx + 5, G + 1, z, "stripped_spruce_log[axis=x]")
    fill(cx - 4, G + 4, z, cx - 1, G + 7, z, "birch_planks")                               # THE MAYOR, 4x4
    fill(cx + 1, G + 6, z, cx + 4, G + 7, z, "birch_planks")                               # THIS WEEK, 4x2
    fill(cx + 1, G + 3, z, cx + 4, G + 4, z, "birch_planks")                               # ELECTION, 4x2
    # roof
    fill(cx - 7, G + 9, z + 1, cx + 7, G + 9, z + 1, "spruce_stairs[facing=north]")
    fill(cx - 7, G + 9, z - 1, cx + 7, G + 9, z - 1, "spruce_stairs[facing=south]")
    fill(cx - 7, G + 9, z, cx + 7, G + 9, z, "spruce_planks")
    fill(cx - 7, G + 10, z, cx + 7, G + 10, z, "spruce_slab[type=bottom]")
    for x in (cx - 7, cx + 7):
        put(x, G + 11, z, "snow[layers=2]")
    for x in (cx - 3, cx + 3):
        put(x, G + 8, z + 1, "lantern[hanging=true]")
    lamp(cx - 10, z + 3)
    lamp(cx + 10, z + 3)
    bench(cx - 3, z + 7, "south", 3)
    ink, faded = "<#2B1D12>", "<#6B5B4B>"
    face = z + 1.02
    show("notice_mayor", "text", cx - 2.0, G + 5.5, face, scale=0.75, width=150, shadow=False, refresh=30, text=[
        "<#8A4B12><b>THE MAYOR</b>", f"{ink}<b>%vetocore_mayor%</b>", "", f"{faded}Vetoes left: %vetocore_vetoes_left%",
        f"{faded}/mayor to vote"])
    show("notice_rule", "text", cx + 3.0, G + 6.8, face, scale=0.55, width=200, shadow=False, refresh=30, text=[
        "<#9B1C1C><b>THIS WEEK'S RULE</b>", f"{ink}%vetocore_rule_active%", f"{faded}Up for veto: %vetocore_rule_next%"])
    show("notice_election", "text", cx + 3.0, G + 3.85, face, scale=0.6, width=180, shadow=False, refresh=30, text=[
        "<#1565C0><b>ELECTION</b>", f"{ink}%vetocore_election_when%"])
    show("notice_click", "click", cx + 0.5, G + 1, z + 1.3, size=(11, 7), command="mayor")


# --- Hall of Fame: three leaderboard monuments (right of the mansion) ---------------------------------
# (centre x, z, board, title, title colour, floating item). The middle one stands 2 back: a shallow arc.
BOARDS = [(40, -44, "playtime", "TOP PLAYTIME", "<#4FC3F7>", "clock"),
          (54, -46, "kills", "TOP FIGHTERS", "<#FF6E6E>", "iron_sword"),
          (68, -44, "coins", "RICHEST", "<#FFD54F>", "gold_ingot")]


def monument(cx, z, key, title, col, icon):
    """7 wide, 11 tall: dark oak posts 1 block proud, a 5x5 deepslate-tile face, spruce trim, a little roof with
    two lanterns and the board's item turning above it (design: docs/agent/design/leaderboards.png)."""
    fill(cx - 4, SURF, z - 1, cx + 4, SURF, z + 2, "polished_deepslate")
    for x in (cx - 3, cx + 3):
        fill(x, G, z, x, G + 8, z + 1, "dark_oak_log")
    fill(cx - 2, G, z, cx + 2, G + 8, z, "spruce_planks")
    fill(cx - 2, G + 1, z, cx + 2, G + 1, z, "stripped_spruce_log[axis=x]")
    fill(cx - 2, G + 7, z, cx + 2, G + 7, z, "stripped_spruce_log[axis=x]")
    fill(cx - 2, G + 2, z, cx + 2, G + 6, z, "deepslate_tiles")
    put(cx, G + 1, z, "waxed_chiseled_copper")                                   # plaque under the face
    fill(cx - 3, G + 8, z, cx + 3, G + 8, z + 1, "dark_oak_log[axis=x]")
    fill(cx - 4, G + 9, z + 1, cx + 4, G + 9, z + 1, "dark_oak_stairs[facing=north]")
    fill(cx - 4, G + 9, z - 1, cx + 4, G + 9, z - 1, "dark_oak_stairs[facing=south]")
    fill(cx - 4, G + 9, z, cx + 4, G + 9, z, "dark_oak_planks")
    fill(cx - 3, G + 10, z, cx + 3, G + 10, z, "dark_oak_slab[type=bottom]")
    for x in (cx - 4, cx + 4):
        put(x, G + 8, z + 1, "lantern[hanging=true]")
    face = z + 1.02
    # Rows: rank + name on the left, value on the right; both fit the 5-block face at GUI scale 2-4.
    names = [f"{c}<b>{n}</b>  <white>%vetocore_top_{key}_{n}_name%"
             for n, c in zip(range(1, 6), ["<#FFD54F>", "<#E0E0E0>", "<#E0A070>", "<#BFD3E6>", "<#BFD3E6>"])]
    values = [f"<#9FB7CC>%vetocore_top_{key}_{n}_value%" for n in range(1, 6)]
    show(f"top_{key}_title", "text", cx + 0.5, G + 5.0, face, scale=1.25, width=200, refresh=0,
         text=[f"{col}<b>{title}</b>", "<#7F93A8>this season"])
    show(f"top_{key}_names", "text", cx - 0.1, G + 3.0, face, scale=1.0, width=120, align="left", refresh=60, text=names)
    show(f"top_{key}_values", "text", cx + 2.05, G + 3.0, face, scale=1.0, width=50, align="right", refresh=60, text=values)
    show(f"top_{key}_icon", "item", cx + 0.5, G + 12.2, z + 0.5, scale=1.3, item=icon, spin=8, bob=0.12)


def hall_of_fame():
    fill(33, SURF, -50, 78, SURF, -36, "calcite")
    for (cx, z, key, title, col, icon) in BOARDS:
        monument(cx, z, key, title, col, icon)
    for x in (34, 47, 61, 74):
        bench(x, -35, "south", 3)
    for x in (33, 47, 61, 75):
        lamp(x, -40)



# --- Dimension ground (jado, 10 Dec): each portal's own world spreads out from it into the snow ----------------
# Floor blocks only (players walk on them), plus walk-through plants away from the paths. Glowing blocks mixed in.
THEMES = {   # floor: (block, weight) ... ; glow blocks count too; plants: on which floor blocks, which plants
    "nether": {"floor": [("netherrack", 40), ("crimson_nylium", 22), ("blackstone", 12), ("nether_wart_block", 8),
                         ("polished_blackstone_bricks", 6), ("shroomlight", 6)],
               "plant_on": {"crimson_nylium"}, "plants": ["crimson_roots", "crimson_fungus", "crimson_roots"],
               "edge": "netherrack"},
    "wild": {"floor": [("grass_block", 46), ("moss_block", 16), ("podzol", 8), ("coarse_dirt", 5),
                       ("mossy_cobblestone", 5), ("verdant_froglight", 5)],
             "plant_on": {"grass_block", "moss_block"},
             "plants": ["short_grass", "short_grass", "poppy", "dandelion", "cornflower", "oxeye_daisy", "fern"],
             "edge": "grass_block"},
    "end": {"floor": [("end_stone", 46), ("end_stone_bricks", 20), ("purpur_block", 10), ("obsidian", 6),
                      ("crying_obsidian", 4), ("pearlescent_froglight", 6)],
            "plant_on": set(), "plants": [], "edge": "end_stone"},
}


def _noise(x, z, seed):
    """Deterministic 0..1 per column (no shared rng, so the trees elsewhere don't move)."""
    h = (x * 73856093) ^ (z * 19349663) ^ (seed * 83492791)
    h = (h ^ (h >> 13)) * 1274126177 & 0xFFFFFFFF
    return (h & 0xFFFF) / 0xFFFF


def _pick(options, u):
    total = sum(w for _, w in options)
    u *= total
    for b, w in options:
        u -= w
        if u <= 0:
            return b
    return options[-1][0]


def dimension_ground(centres, reach, keep_clear=()):
    """centres: [(theme, x, z)]. Each column goes to its nearest centre; inside ~half the reach it is fully that
    dimension, then it thins out into the snow with a ragged edge. keep_clear: boxes (x0, z0, x1, z1) with no plants."""
    xs = [x for _, x, _ in centres]
    zs = [z for _, _, z in centres]
    for x in range(min(xs) - reach - 2, max(xs) + reach + 3):
        for z in range(min(zs) - reach - 2, max(zs) + reach + 3):
            theme, cx, cz = min(centres, key=lambda c: math.hypot(x - c[1], z - c[2]))
            d = math.hypot(x - cx, z - cz)
            edge = reach * (0.75 + 0.35 * _noise(x // 2, z // 2, 7))      # ragged outline, in 2x2 lumps
            if d > edge:
                continue
            fade = 1.0 if d < reach * 0.6 else max(0.0, (edge - d) / max(0.5, edge - reach * 0.6))
            if _noise(x, z, 11) > fade * 1.3:
                continue                                                    # leave the snow: it thins out
            t = THEMES[theme]
            if get(x, SURF, z) == "minecraft:air":
                continue
            b = t["edge"] if fade < 0.35 and _noise(x, z, 13) < 0.6 else _pick(t["floor"], _noise(x, z, 17))
            put(x, SURF, z, b)
            if get(x, G, z) == "minecraft:snow":
                put(x, G, z, "air")
            if (b in t["plant_on"] and air(x, G, z) and _noise(x, z, 19) < 0.22
                    and not any(a <= x <= c and bb <= z <= dd for a, bb, c, dd in keep_clear)):
                put(x, G, z, t["plants"][int(_noise(x, z, 23) * len(t["plants"])) % len(t["plants"])])


# --- Portal arches (east) -----------------------------------------------------------------------------
PORTALS = [(-24, "nether", "red_nether_bricks", "crimson_nylium", "<#FF5252><b>THE NETHER</b>"),
           (0, "wild", "mossy_stone_bricks", "spruce_leaves[persistent=true]", "<#7CB342><b>THE OVERWORLD</b>"),
           (24, "end", "end_stone_bricks", "purpur_block", "<#B39DDB><b>THE END</b>")]   # Overworld in the middle (jado, 10 Dec)
PX = 86


def portals():
    fill(PX - 6, SURF, -32, PX + 4, SURF, 32, "polished_deepslate")
    dimension_ground([(key, PX - 2, z) for (z, key, *_rest) in PORTALS], 12,
                     keep_clear=[(PX - 6, -32, PX + 4, 32)])          # the walkway in front of the arches stays bare
    for (z, key, frame, trim, title) in PORTALS:
        for y in range(G, G + 10):
            for dz in range(-4, 5):
                edge = abs(dz) == 4 or y == G + 9
                put(PX, y, z + dz, frame if edge else "water")  # WorldGuard water-flow deny keeps it still
        fill(PX, G + 10, z - 3, PX, G + 10, z + 3, trim)
        fill(PX, G + 11, z - 1, PX, G + 11, z + 1, trim)
        put(PX - 1, SURF, z, "sea_lantern")
        fill(PX, SURF, z - 3, PX, SURF, z + 3, frame)
        for dz in (-5, 5):
            fill(PX - 1, G, z + dz, PX - 1, G + 2, z + dz, frame)
            put(PX - 1, G + 3, z + dz, "soul_lantern")
        holo(f"portal_{key}", PX - 1.5, G + 12.5, z + 0.5, [title], 40)
        WARPS.append((key, PX - 3, G, z, -90))
        action = {"wild": "tpr world", "nether": "tpr world_nether",
                  "end": "say:The End opens at the launch event. Watch #announcements!"}[key]
        PORTAL_BOXES.append((key, PX, G, z - 3, PX, G + 8, z + 3, action))
    hidden_present(PX + 2, G, 33, "light_blue_wool")          # tucked behind the End arch
    holo("egg_portal", PX + 2.5, G + 2.2, 33.5, ["<gray>You looked behind the portal.", "<gray>Nobody looks behind the portal."], 5)
    for z in (-12, 12):
        lamp(PX - 4, z)


# --- Destination plinths at the plaza's east edge (P4, jado picked "A: plinths", 8 Dec) -----------------------
# Stand on a ring for 3 seconds to go. The old arches further east stay as a photo spot until these pass in game.
TERRACE = (56, 0, 12)          # centre x, z, radius
PLINTHS = [  # key, x, z, block that floats above, glow, title colour, title, subtitle, action
    # One straight row across the square's east axis, Overworld in the middle (jado, 10 Dec)
    ("nether", 58, -8, "magma_block", "#FF5252", "<#FF5252>", "THE NETHER", "A random spot in the Nether",
     "wait:3 tpr world_nether"),
    ("wild", 58, 0, "grass_block", "#7CB342", "<#7CB342>", "THE OVERWORLD", "A random spot in the overworld",
     "wait:3 tpr world"),
    ("end", 58, 8, "end_stone", "#B39DDB", "<#B39DDB>", "THE END", "<#FFD54F>Locked until the launch event",
     "say:The End opens at the launch event. Watch #announcements!"),
]
PAD = {"nether": ("crimson_nylium", "shroomlight", "lantern"), "wild": ("moss_block", "verdant_froglight", "lantern"),
       "end": ("purpur_block", "pearlescent_froglight", "soul_lantern")}    # ring tiles, glowing centre, corner light


def plinths():
    cx, cz, r = TERRACE
    for x in range(cx - r, cx + r + 1):
        for z in range(cz - r, cz + r + 1):
            d = math.hypot(x - cx, z - cz)
            if d <= r + 0.4:
                put(x, SURF, z, "spruce_planks" if d > r - 0.8 else
                    ("polished_diorite" if (x + z) % 2 else "calcite"))
    # each pad's own dimension spreads out from it; plants stay off the paths and the benches' side
    dimension_ground([(key, x, z) for (key, x, z, *_rest) in PLINTHS], 11,
                     keep_clear=[(PLAZA, -5, 79, 5), (cx - 12, -6, cx - 5, 6)])
    for (key, x, z, block, glow, col, title, sub, action) in PLINTHS:
        tile, light, lantern = PAD[key]
        fill(x - 2, SURF, z - 2, x + 2, SURF, z + 2, "polished_deepslate")
        clear(x - 2, G, z - 2, x + 2, G + 2, z + 2)
        for dx in range(-2, 3):
            for dz in range(-2, 3):
                ring = max(abs(dx), abs(dz)) == 2
                if ring and abs(dx) == 2 and abs(dz) == 2:
                    fill(x + dx, G, z + dz, x + dx, G + 1, z + dz, "deepslate_tile_wall")
                    put(x + dx, G + 2, z + dz, lantern)
                elif ring:
                    put(x + dx, G, z + dz, "deepslate_tile_slab[type=bottom]")
        for dx, dz in ((-1, -1), (-1, 1), (1, -1), (1, 1), (-1, 0), (1, 0), (0, -1), (0, 1)):
            put(x + dx, SURF, z + dz, tile)
        put(x, SURF, z, light)                                             # glows under your feet
        # block and text share the pad's exact centre; the text always turns to face you
        show(f"plinth_{key}_world", "block", x + 0.5, G + 3.4, z + 0.5, block=block, scale=1.4, spin=12, bob=0.15,
             glow=glow)
        show(f"plinth_{key}_title", "text", x + 0.5, G + 5.3, z + 0.5, yaw=90, scale=1.4, width=200, billboard="center",
             text=[f"{col}<b>{title}</b>", f"<#BFD3E6>{sub}" if not sub.startswith("<") else sub, "<gray>Stand on the ring"])
        PORTAL_BOXES.append((f"plinth_{key}", x - 1, G, z - 1, x + 1, G + 2, z + 1, action))
    for z in (-13, 13):
        lamp(cx, z)
    for z in (-5, 5):
        bench(cx - 9, z, "west", 2)


# --- Ice rink (west) ------------------------------------------------------------------------------------
RINK = (-66, 0, 18, 28)


def rink():
    cx, cz, rx, rz = RINK
    for x in range(cx - rx - 3, cx + rx + 4):
        for z in range(cz - rz - 3, cz + rz + 4):
            e = ((x - cx) / (rx + 0.5)) ** 2 + ((z - cz) / (rz + 0.5)) ** 2
            if e <= 1:
                put(x, SURF, z, "packed_ice" if (x * 3 + z) % 11 else "blue_ice")
            elif e <= 1.3:
                put(x, SURF, z, "spruce_planks")
                if e > 1.1 and not (abs(z - cz) <= 3 and x > cx):
                    put(x, G, z, "spruce_fence")
    for (x, z) in [(cx - rx - 2, cz - 12), (cx - rx - 2, cz + 12), (cx, cz - rz - 2), (cx, cz + rz + 2),
                   (cx + rx + 2, cz - 14), (cx + rx + 2, cz + 14)]:
        lamp(x, z, 6)
    for z in (-18, -6, 6, 18):
        bench(cx + rx + 4, z - 1, "east", 3)
    holo("rink", cx + rx + 3.5, G + 4, cz + 0.5, ["<#4FC3F7><b>ICE RINK</b>", "<gray>Grab a friend and skate"], 30)
    if XMAS:
        snowman(cx, cz, "east", big=True)
        put(cx - 1, G + 2, cz, "spruce_fence")
        put(cx + 1, G + 2, cz, "spruce_fence")
        # lights criss-crossing over the ice
        string_lights((cx - rx - 2, G + 4, cz - 12), (cx + rx + 2, G + 4, cz + 14), sag=3)
        string_lights((cx - rx - 2, G + 4, cz + 12), (cx + rx + 2, G + 4, cz - 14), sag=3)
    hidden_present(cx - rx - 3, G, cz + 22, "white_wool")    # white on snow, at the rink's far corner


# --- Toboggan hill (south-west) -------------------------------------------------------------------------
HILL = (-62, 64, 28, 24)


def toboggan():
    cx, cz, hr, top = HILL
    for x in range(cx - hr - 2, cx + hr + 3):
        for z in range(cz - hr - 2, cz + hr + 3):
            d = math.hypot(x - cx, z - cz)
            h = int(top * max(0.0, 1 - d / hr) ** 0.9)
            if h > 0:
                fill(x, G, z, x, G + h - 2, z, "snow_block")
                put(x, G + h - 1, z, "snow_block")
    fill(cx - 2, G + top - 1, cz - 2, cx + 2, G + top - 1, cz + 2, "spruce_planks")
    clear(cx - 2, G + top, cz - 2, cx + 2, G + top + 3, cz + 2)
    # the chute: spirals out from the top, 1.6 turns, one-block drops (boats keep sliding on ice)
    turns = 1.6
    steps = 900
    prev = None
    for k in range(steps + 1):
        t = k / steps
        ang = -math.pi / 2 + t * turns * 2 * math.pi
        r = 4 + t * (hr - 6)
        y = G + top - 2 - round(t * (top - 2))
        x, z = round(cx + r * math.cos(ang)), round(cz + r * math.sin(ang))
        if (x, z) == prev:
            continue
        prev = (x, z)
        for dx in (-1, 0, 1):
            for dz in (-1, 0, 1):
                fill(x + dx, G, z + dz, x + dx, y - 1, z + dz, "snow_block")   # support
                put(x + dx, y - 1, z + dz, "blue_ice")
                clear(x + dx, y, z + dz, x + dx, y + 3, z + dz)
        nx, nz = math.cos(ang), math.sin(ang)
        for side in (-2, 2):
            wx, wz = round(x + nx * side), round(z + nz * side)
            if air(wx, y, wz) and get(wx, y - 1, wz) != "minecraft:blue_ice":
                put(wx, y, wz, "snow_block" if k % 7 else "light_blue_concrete")
    end_x, end_z = x, z
    holo("slide", cx + 0.5, G + top + 3, cz + 0.5, ["<#4FC3F7><b>TOBOGGAN RUN</b>", "<white>Hop in a boat and slide down",
                                                   "<gray>get a boat from the Toboggan Elf"], 30)
    # stairs up the north side of the hill
    for i in range(top):
        x, z = cx, cz - hr + 1 + i
        fill(x - 1, G + i, z, x + 1, G + i, z, "spruce_stairs[facing=south]")
        fill(x - 1, G + i + 1, z, x + 1, G + i + 3, z, "air")
        if i > 0:
            fill(x - 1, G, z, x + 1, G + i - 1, z, "snow_block")
    put(cx - 2, G + top, cz - 3, "soul_lantern")
    put(cx + 2, G + top, cz - 3, "soul_lantern")
    # hidden present at the bottom of the run, behind a snow pile
    hidden_present(end_x + 3, G, end_z + 4, "red_wool")
    fill(end_x + 2, G, end_z + 3, end_x + 4, G + 1, end_z + 3, "snow_block")
    return end_x, end_z


# --- Snowball arena (south-east) -------------------------------------------------------------------------
ARENA = (62, 64, 20, 17)


def arena():
    cx, cz, rx, rz = ARENA
    for x in range(cx - rx - 2, cx + rx + 3):
        for z in range(cz - rz - 2, cz + rz + 3):
            e = ((x - cx) / (rx + 0.5)) ** 2 + ((z - cz) / (rz + 0.5)) ** 2
            if e <= 1:
                put(x, SURF, z, "snow_block")
            elif e <= 1.22 and not (abs(z - cz) <= 2 and x < cx):
                fill(x, G, z, x, G + 1, z, "snow_block")
                put(x, G + 2, z, "packed_ice" if (x + z) % 4 else "light_blue_concrete")
    forts = [(-12, -8), (12, 8), (-12, 8), (12, -8), (0, -11), (0, 11), (-4, 0), (4, 0)]
    for (dx, dz) in forts:
        x, z = cx + dx, cz + dz
        for (ox, oz) in [(-1, -1), (0, -1), (1, -1), (-1, 0), (1, 0), (-1, 1), (1, 1)]:
            put(x + ox, G, z + oz, "snow_block")
            if (ox + oz) % 2:
                put(x + ox, G + 1, z + oz, "snow_block")
    hidden_present(cx + 12, G, cz - 8, "purple_wool")      # inside a fort
    for (x, z) in [(cx - rx - 3, cz - 6), (cx - rx - 3, cz + 6)]:
        lamp(x, z, 5)
    string_lights((cx - rx, G + 6, cz), (cx + rx, G + 6, cz), sag=3)
    holo("arena", cx - rx - 1.5, G + 5, cz + 0.5, ["<#FFFFFF><b>SNOWBALL ARENA</b>", "<gray>Snowballs knock people back",
                                                  "<gray>Get snowballs from the Snowball Elf"], 30)


# --- Christmas market + gate (south) ---------------------------------------------------------------------
def market_and_gate():
    for z in range(PLAZA + 4, R - 2, 8):
        lamp(6, z)
        lamp(-6, z)
        if (z // 8) % 2:
            string_lights((6, G + 4, z), (-6, G + 4, z), sag=2)
    for z in range(PLAZA + 4, R - 10, 8):
        string_lights((6, G + 4, z), (6, G + 4, z + 8), sag=1)
        string_lights((-6, G + 4, z), (-6, G + 4, z + 8), sag=1)
    for z in range(PLAZA + 8, R - 6, 8):
        candy_cane(8, z, True)
        candy_cane(-8, z, False)
    for z in range(PLAZA + 10, R - 8, 16):
        bench(-5, z - 1, "west", 3)
        bench(5, z - 1, "east", 3)
    if XMAS:
        stall(16, 52, "red_wool", "west")
        stall(-16, 52, "green_wool", "east")
        stall(16, 70, "green_wool", "west")
        stall(-16, 86, "red_wool", "east")
        stall(16, 86, "red_wool", "west")
        stall(-16, 70, "brown_wool", "east", kind="cocoa")      # hot chocolate stand
        hidden_present(19, G, 86, "light_blue_wool")              # behind a stall's barrels
        # Letters to Santa: a red mailbox
        put(10, G, 46, "red_concrete")
        put(10, G + 1, 46, "red_concrete")
        put(10, G + 2, 46, "gold_block")
        holo("mailbox", 10.5, G + 3.6, 46.5, ["<#FF5252><b>LETTERS TO SANTA</b>", "<gray>Ideas for the server? Post them!"], 16)
        snowman(12, 40, "north", big=True)
        snowman(-12, 40, "north", big=True)
    # the gate arch at the south end
    gz = R - 4
    for x in (-8, 8):
        fill(x - 1, G, gz - 1, x + 1, G + 11, gz + 1, "quartz_bricks")
        put(x, G + 12, gz, "soul_lantern")
    fill(-9, G + 10, gz, 9, G + 11, gz, "quartz_bricks")
    fill(-9, G + 12, gz, 9, G + 12, gz, "gold_block")
    if XMAS:
        for x in range(-7, 8):
            put(x, G + 9, gz, LIGHT_COLOURS[x % len(LIGHT_COLOURS)])
        for x in (-8, 8):
            for (dx, dy) in [(-1, 0), (1, 0), (0, 1), (0, -1)]:
                put(x + dx, G + 7 + dy, gz - 2, "spruce_leaves[persistent=true]")
            put(x, G + 7, gz - 2, "red_wool")
    holo("gate", 0.5, G + 15, gz + 0.5, ["<#4FC3F7>❄ <white><b>VETO SMP</b> <#4FC3F7>❄", "<gray>play.vetosmp.net"], 60)


# --- Benches, lamps and lights around the plaza -----------------------------------------------------------
def plaza_ring():
    n = 20
    for k in range(n):
        ang = k / n * 2 * math.pi + math.pi / n
        x, z = round((PLAZA + 1.5) * math.cos(ang)), round((PLAZA + 1.5) * math.sin(ang))
        if abs(x) < 7 or abs(z) < 7:
            continue
        lamp(x, z, 6)
    tops = sorted(LAMP_TOPS[-20:], key=lambda p: math.atan2(p[2], p[0]))
    for a, b in zip(tops, tops[1:] + tops[:1]):
        if math.dist((a[0], a[2]), (b[0], b[2])) < 30:
            string_lights(a, b, sag=3)
    # strings from the ring up to the tree, like a maypole
    for (x, y, z) in tops[::2]:
        string_lights((x, y, z), (round(x * 0.42), G + 16, round(z * 0.42)), sag=2)
    # benches facing the tree, between the lamps
    for k in range(12):
        ang = k / 12 * 2 * math.pi
        x, z = round(37 * math.cos(ang)), round(37 * math.sin(ang))
        if abs(x) < 8 or abs(z) < 8 or (abs(x) < 16 and z > 20):
            continue
        facing = ("east" if x > 0 else "west") if abs(x) > abs(z) else ("south" if z > 0 else "north")
        bench(x - (1 if facing in ("north", "south") else 0), z - (1 if facing in ("east", "west") else 0), facing, 3)


# --- NPC pedestals around the spawn point ---------------------------------------------------------------------
GUIDES = [  # id, angle (deg from north, clockwise), colour, title, command, hint
    ("guide_wild", -110, "lime_concrete", "<#7CB342><b>WILD</b>", "tpr", "Teleports you somewhere random to start"),
    ("guide_shop", -66, "yellow_concrete", "<#FFD54F><b>SHOP</b>", "ah", "The auction house: buy and sell"),
    ("guide_clans", -22, "red_concrete", "<#FF5252><b>CLANS</b>", "clan", "Make or join a clan"),
    ("guide_events", 22, "purple_concrete", "<#B39DDB><b>EVENTS</b>", "event", "Weekly events, Saturday 7 PM"),
    ("guide_rules", 66, "light_blue_concrete", "<#4FC3F7><b>RULES</b>", "rules", "Read the rules"),
    ("guide_santa", 110, "red_wool", "<#FF5252><b>SANTA</b>", "quests", "Daily quests, Santa's list"),
]
GUIDE_R = 10


def pedestals():
    for gid, ang, colour, title, cmd, hint in GUIDES:
        a = math.radians(ang)
        x = SPAWN[0] + round(GUIDE_R * math.sin(a))
        z = SPAWN[1] - round(GUIDE_R * math.cos(a))
        for dx in (-1, 0, 1):
            for dz in (-1, 0, 1):
                put(x + dx, G, z + dz, "polished_deepslate_slab[type=bottom]" if dx or dz else colour)
        put(x, SURF, z, "sea_lantern")
        npc(gid, x + 0.5, z + 0.5, title, [("player_command", cmd)], skin=f"{gid}.png", y=G + 1)
        holo(f"hint_{gid}", x + 0.5, G + 3.7, z + 0.5, [f"<gray>{hint}"], 12)
    holo("welcome", SPAWN[0] + 0.5, G + 5.5, SPAWN[1] - 6.5, [
        "<#4FC3F7>❄ <white><b>WELCOME TO VETO SMP</b> <#4FC3F7>❄",
        "<#FF8A80>%vetocore_holiday%",
        "<gray>Click a guide to get started",
        "<gray>/music turns the carols off"], 40)
    WARPS.append(("spawn", SPAWN[0], G, SPAWN[1], 180))


# --- Everyone else: helpers, carolers, pets --------------------------------------------------------------------
def people_and_pets(end_slide):
    npc("mayor", -6.5, MZ1 + 4.5, "<#FFD54F><b>THE MAYOR</b>", [("player_command", "mayor")], skin="Nulyx", y=G + 1)
    npc("banker", 30.5, -39.5, "<#FFD54F><b>BANKER</b>", [("player_command", "balance"),
                                                         ("message", "<gold>Richest players are on the boards behind me.")])
    npc("crate_elf", 6.5, 21.5, "<#7CB342><b>CRATE ELF</b>", [("player_command", "crates")])
    npc("cocoa", -12.5, 70.5, "<#D7A27A><b>HOT CHOCOLATE</b>", [
        ("message", "<#D7A27A>Here you go! <gray>(It's very hot. And very pretend.)"),
        ("console_command", "effect give {player} minecraft:speed 30 0 true")])
    npc("postie", 11.5, 47.5, "<#FF5252><b>SANTA'S POSTIE</b>", [
        ("message", "<white>Post your ideas in <#4FC3F7>#suggestions</#4FC3F7> on Discord: <u>discord.gg/Hdzr5E5dHb</u>")])
    cx, cz, rx, rz = ARENA
    npc("snowball_elf", cx - rx - 2.5, cz + 3.5, "<white><b>SNOWBALL ELF</b>", [
        ("console_command", "minecraft:give {player} snowball 16"), ("message", "<white>16 snowballs. Aim for the hat!")])
    hx, hz, hr, top = HILL
    npc("toboggan_elf", hx + 3.5, hz - hr - 1.5, "<#4FC3F7><b>TOBOGGAN ELF</b>", [
        ("console_command", "minecraft:give {player} spruce_boat 1"), ("message", "<white>Climb the hill, hop in, hold on!")])
    lines = [
        "<#FF5252>♪ Jingle bells, jingle bells... <gray>you know the rest.",
        "<#7CB342>♪ Deck the halls with boughs of holly! <gray>Fa la la la la.",
        "<#FFD54F>♪ We wish you a merry Christmas! <gray>And a happy new season!",
        "<#4FC3F7>♪ Silent night... <gray>shh, the mayor is sleeping.",
        "<gray>Have you found all the hidden presents yet? <white>/presents",
    ]
    for i, (x, z) in enumerate([(-24.5, 22.5), (-26.5, 20.5), (-22.5, 20.5)]):
        npc(f"caroler_{i + 1}", x, z, "<#FFD54F>Caroler", [("execute_random_action", "")] + [("message", l) for l in lines])
    holo("carolers", -24.5, G + 3.4, 21.5, ["<#FFD54F>♪ <white>The Veto Carolers <#FFD54F>♪"], 16)
    pets = [  # id, type, x, z, name, line
        ("pet_fox", "FOX", 9.5, 17.5, "<#FFA040>Pip the fox", "<#FFA040>Pip sniffs the presents. He thinks one of them is a chicken."),
        ("pet_wolf", "WOLF", -9.5, 26.5, "<white>Biscuit", "<white>Biscuit wags. Good boy. Best boy."),
        ("pet_cat", "CAT", -51.5, -36.5, "<gray>Mayor Whiskers", "<gray>Mayor Whiskers won the last election. Nobody knows how."),
        ("pet_bear", "POLAR_BEAR", -66.5, -30.5, "<white>Frost", "<white>Frost is the rink's lifeguard. Very serious."),
        ("pet_parrot", "PARROT", 6.5, MZ1 + 6.5, "<#7CB342>Polly", "<#7CB342>Polly: \"VETO! VETO!\""),
        ("pet_rabbit", "RABBIT", 30.5, 30.5, "<white>Snowdrop", "<white>Snowdrop hops away. Then hops back."),
        ("pet_golem", "SNOW_GOLEM", 14.5, 40.5, "<#4FC3F7>Mr. Flurry", "<#4FC3F7>Mr. Flurry is melting? No. He's fine. Probably."),
        ("pet_panda", "PANDA", 52.5, 52.5, "<white>Bamboo", "<white>Bamboo came for the snowball fight. Stayed for the snacks."),
    ]
    for pid, ptype, x, z, name, line in pets:
        npc(pid, x, z, name, [("message", line), ("play_sound", "entity.experience_orb.pickup")], type_=ptype)


# --- Forest and snow ------------------------------------------------------------------------------------------
def forest():
    spots = []
    taken = [(-35, -95, 35, -46), (-64, -50, -38, -38), (30, -50, 78, -36), (78, -36, 97, 36),
             (-87, -31, -45, 31), (-92, 34, -32, 94), (40, 45, 85, 85), (-22, 40, 22, 97)]
    for _ in range(1500):
        if len(spots) >= 90:
            break
        x, z = rng.randint(-R + 3, R - 3), rng.randint(-R + 3, R - 3)
        if math.hypot(x, z) < PLAZA + 6:
            continue
        if any(a - 3 <= x <= c + 3 and b - 3 <= z <= d + 3 for a, b, c, d in taken):
            continue
        if abs(x) < 8 or abs(z) < 7 and x > 0 or abs(z - 64) < 5:
            continue
        if any(abs(x - a) < 7 and abs(z - b) < 7 for a, b in spots):
            continue
        spots.append((x, z))
        h = rng.randint(9, 15)
        # Keep the view to the notice board and the Hall of Fame open from the square. The spot still counts
        # (and still uses its random number), so every other tree stays exactly where it was.
        if any(a <= x <= c and b <= z <= d for a, b, c, d in VIEW_CLEAR):
            continue
        spruce(x, z, h=h)
    for x in range(-R, R + 1):
        for z in range(-R, R + 1):
            if get(x, SURF, z) == "minecraft:snow_block" and air(x, G, z) and math.hypot(x, z) > 20 \
                    and rng.random() < 0.3:
                put(x, G, z, "snow[layers=1]")


if XMAS:
    giant_tree()
else:
    spruce(0, 0, h=24)
ridge = mansion()
notice_board()
hall_of_fame()
portals()
plinths()
rink()
end_slide = toboggan()
arena()
market_and_gate()
plaza_ring()
pedestals()
people_and_pets(end_slide)
forest()
put(-7, G, MZ1 + 4, "gold_block")          # the mayor stands on this, by the steps
put(-7, SURF, MZ1 + 4, "sea_lantern")
WARPS += [("mansion", 0, G, MZ1 + 9, 180), ("rink", RINK[0] + RINK[2] + 6, G, 0, 90),
          ("arena", ARENA[0] - ARENA[2] - 5, G, ARENA[1], -90), ("slide", HILL[0] + 6, G, HILL[1] - HILL[2] - 3, 180),
          ("market", 0, G, 60, 180), ("halloffame", 54, G, -36, 180)]


# --- hub-commands.txt ---------------------------------------------------------------------------------------
PASSABLE = ("air", "carpet", "snow[layers=1]", "pressure_plate", "rail", "candle", "torch", "lantern", "flower",
            "banner", "button", "ladder", "sapling", "vine", "light[", "redstone_wire", "tripwire", "lever")


def passable(b):
    b = b.split(":", 1)[-1]
    return b == "air" or any(k in b for k in PASSABLE if k != "air") and "candle_cake" not in b


def free_npcs():
    """Moves any NPC standing in a block (fence, slab, cauldron...) to the nearest clear spot: 2 blocks of air,
    solid ground, nothing solid in the ring around it, and pets 3+ blocks from the guides. jado (9 Dec): animals
    looked stuck in fences."""
    guides = [(x, z) for (nid, x, y, z, *_r) in NPCS if nid.startswith("guide_")]

    def clear(x, y, z, pet):
        bx, bz = math.floor(x), math.floor(z)
        if not (passable(get(bx, y, bz)) and passable(get(bx, y + 1, bz))) or passable(get(bx, y - 1, bz)):
            return False
        if pet and any(not passable(get(bx + dx, y, bz + dz)) for dx in (-1, 0, 1) for dz in (-1, 0, 1)):
            return False
        return not pet or all(math.hypot(x - gx, z - gz) >= 3 for gx, gz in guides)

    moved = []
    for i, (nid, x, y, z, disp, typ, skin, act, yaw) in enumerate(NPCS):
        pet = typ != "PLAYER"
        if clear(x, y, z, pet):
            continue
        best = None
        for r in range(1, 7):
            for dx in range(-r, r + 1):
                for dz in range(-r, r + 1):
                    if max(abs(dx), abs(dz)) == r and clear(x + dx, y, z + dz, pet):
                        d = math.hypot(dx, dz)
                        if best is None or d < best[0]:
                            best = (d, x + dx, z + dz)
            if best:
                break
        if best:
            NPCS[i] = (nid, best[1], y, best[2], disp, typ, skin, act, yaw)
            moved.append(f"{nid} -> {best[1]},{best[2]}")
        else:
            moved.append(f"{nid}: NO FREE SPOT")
    return moved


def walk_test(x0, z0, x1, z1, start, targets):
    """Walks the building like a player (2 blocks of head room, something to stand on, steps of 1 up or down,
    ladders) from start, and says which targets (id, x, y, z) can't be reached. Catches furniture across
    doorways, sealed rooms and stairs with no head room."""
    from collections import deque

    def stand(x, y, z):
        return (x0 <= x <= x1 and z0 <= z <= z1 and passable(get(x, y, z)) and passable(get(x, y + 1, z))
                and (not passable(get(x, y - 1, z)) or "ladder" in get(x, y, z)))
    seen = {start}
    todo = deque([start])
    while todo:
        x, y, z = todo.popleft()
        steps = [(dx, dy, dz) for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)) for dy in (0, 1, -1)]
        if "ladder" in get(x, y, z) or "ladder" in get(x, y - 1, z):
            steps += [(0, 1, 0), (0, -1, 0)]
        for dx, dy, dz in steps:
            n = (x + dx, y + dy, z + dz)
            if n in seen:
                continue
            if dy == 1 and not passable(get(x, y + 2, z)):
                continue                                         # no head room to step up
            if stand(*n):
                seen.add(n)
                todo.append(n)
    missing = []
    for (tid, tx, ty, tz) in targets:
        near = any((round(tx) + dx, ty, round(tz) + dz) in seen for dx in range(-3, 4) for dz in range(-3, 4))
        if not near:
            missing.append(tid)
    return missing, len(seen)


def rel(v, axis):
    """A position from the tree as an offset from the spawn point (the paste point)."""
    base = {"x": SPAWN[0], "y": G, "z": SPAWN[1]}[axis]
    off = round(v - base, 2)
    if off == int(off):
        off = int(off)
    return f"%{axis}{'+' if off >= 0 else ''}{off}%"


def write_commands(path):
    out = ["# Mayor's Square hub setup. Written by spawn/build_xmas_hub.py, do not edit by hand.",
           "# Stand on the spawn point (where you pasted the hub) and run /vetosetup hub.",
           "# Safe to run again: everything is removed first, so the '✖ remove' lines on the first run are normal.",
           ""]
    out.append("# --- WorldGuard spawn region (you make the selection, so these run as you) ---")
    out += [f"player: //pos1 {rel(-R, 'x')},{rel(G - 10, 'y')},{rel(-R, 'z')}",
            f"player: //pos2 {rel(R, 'x')},{rel(H + 6, 'y')},{rel(R, 'z')}",
            "player: /rg define spawn",
            "player: /rg redefine spawn",
            "player: //sel"]
    for flag, value in [("pvp", "deny"), ("mob-spawning", "deny"), ("item-drop", "deny"), ("ice-melt", "deny"),
                        ("snow-melt", "deny"), ("ice-form", "deny"), ("snow-fall", "deny"), ("leaf-decay", "deny"),
                        ("water-flow", "deny"), ("fire-spread", "deny"), ("creeper-explosion", "deny"),
                        ("other-explosion", "deny"), ("vehicle-place", "allow"), ("vehicle-destroy", "allow"),
                        ("time-lock", "18000"), ("weather-lock", "clear"), ("fall-damage", "deny"),
                        ("greeting-title", "❄ Mayor's Square ❄")]:
        out.append(f"rg flag -w %world% spawn {flag} {value}")
    out += ["", "# --- Hub centre for music, fireworks and snowballs is saved automatically. Warps: ---"]
    for (name, x, y, z, yaw) in WARPS:
        out.append(f"player: /tp @s {rel(x + 0.5, 'x')} {rel(y, 'y')} {rel(z + 0.5, 'z')} {yaw} 0")
        out.append(f"player: /setwarp {name}")
    out.append(f"player: /tp @s {rel(SPAWN[0] + 0.5, 'x')} {rel(G, 'y')} {rel(SPAWN[1] + 0.5, 'z')} 180 0")
    out.append("player: /setspawn")
    out.append(f"setworldspawn {rel(SPAWN[0], 'x')} {rel(G, 'y')} {rel(SPAWN[1], 'z')}")
    out += ["", "# --- NPC guides, helpers, carolers and pets (FancyNpcs) ---"]
    for (nid, x, y, z, display, ntype, skin, actions, yaw) in NPCS:
        out.append(f"npc remove {nid}")
        type_arg = "" if ntype == "PLAYER" else f" --type {ntype}"
        out.append(f"npc create {nid} --location {rel(x, 'x')} {rel(y, 'y')} {rel(z, 'z')} --world %world%{type_arg}")
        out.append(f"npc displayname {nid} {display}")
        out.append(f"npc turn_to_player {nid} true")
        if skin:
            out.append(f"npc skin {nid} {skin}")
        for (kind, value) in actions:
            out.append(f"npc action {nid} any_click add {kind} {value}".rstrip())
    out += ["", "# --- Old DecentHolograms now drawn by VetoCore displays (showcase.yml): remove them ---"]
    out += [f"dh h delete {old}" for old in RETIRED_HOLOS]
    out += ["", "# --- Holograms (DecentHolograms): signs, Easter egg notes ---"]
    for (hid, x, y, z, lines, view) in HOLOS:
        y = lift(x, y, z, len(lines))
        out.append(f"dh h delete {hid}")
        out.append(f"dh h create {hid} -l:%world%:{rel(x, 'x')}:{rel(y, 'y')}:{rel(z, 'z')} {dh(lines[0])}")
        for line in lines[1:]:
            out.append(f"dh lines add {hid} 1 {dh(line)}")
        out.append(f"dh h setdisplayrange {hid} {view}")
    out += ["", "# --- Walk-through portals (VetoCore /hubportal) ---", "hubportal clear"]
    for (name, x1, y1, z1, x2, y2, z2, action) in PORTAL_BOXES:
        out.append(f"hubportal add {name} %world% {rel(x1, 'x')} {rel(y1, 'y')} {rel(z1, 'z')} "
                   f"{rel(x2, 'x')} {rel(y2, 'y')} {rel(z2, 'z')} {action}")
    out += ["", "# --- Hidden presents for the hunt (/presents) ---", "presents clear"]
    for (x, y, z) in PRESENTS:
        out.append(f"presents add %world% {rel(x, 'x')} {rel(y, 'y')} {rel(z, 'z')}")
    path.write_text("\n".join(out) + "\n", encoding="utf-8")
    return len(out)


def write_showcase(path):
    """showcase.yml for VetoCore (/showcase reload). Positions are from the spawn point, like hub-commands.txt."""
    def num(v):
        v = round(v, 3)
        return int(v) if v == int(v) else v

    def q(t):
        return '"' + t.replace("\\", "\\\\").replace('"', '\\"') + '"'

    out = ["# VetoCore display entities around the hub. Written by spawn/build_xmas_hub.py, do not edit by hand.",
           "# configure.py copies it to plugins/VetoCore/showcase.yml; /showcase reload applies it.",
           "# at: [x, y, z] from hub.center (the spawn point). Format: core/.../showcase/ShowcaseSpec.java", "displays:"]
    for (sid, typ, x, y, z, o) in SHOWCASE:
        out.append(f"  {sid}:")
        out.append(f"    type: {typ}")
        out.append(f"    at: [{num(x - SPAWN[0])}, {num(y - G)}, {num(z - SPAWN[1])}]")
        if typ != "click":
            out.append(f"    yaw: {o.get('yaw', 0)}")
        if typ == "text":
            out.append("    text:")
            out += [f"      - {q(line)}" for line in o["text"]]
            out.append(f"    scale: {o.get('scale', 1.0)}")
            out.append(f"    line-width: {o.get('width', 200)}")
            out.append(f"    align: {o.get('align', 'center')}")
            out.append(f"    shadow: {str(o.get('shadow', True)).lower()}")
            out.append(f"    background: \"#00000000\"")
            out.append(f"    brightness: 15")
            if o.get("billboard"):
                out.append(f"    billboard: {o['billboard']}")
            out.append(f"    refresh: {o.get('refresh', 0)}")
            out.append(f"    view: {max(o.get('view', 32), 96)}")
        elif typ in ("item", "block"):
            out.append(f"    {typ}: {o[typ]}")
            out.append(f"    scale: {o.get('scale', 1.0)}")
            out.append(f"    spin: {o.get('spin', 0)}")
            out.append(f"    bob: {o.get('bob', 0)}")
            out.append(f"    brightness: 15")
            if o.get("glow"):
                out.append(f"    glow: \"{o['glow']}\"")
            out.append(f"    view: {o.get('view', 48) if o.get('view', 48) < 30 else max(o.get('view', 48), 96)}")
            if o.get("hand"):
                out.append(f"    hand: {o['hand']}")
                out.append(f"    hand-size: [{o['hand_size'][0]}, {o['hand_size'][1]}]")
                out.append("    zone: Asia/Amman")
        else:
            w, h = o["size"]
            out.append(f"    size: [{w}, {h}]")
            out.append(f"    command: {o['command']}")
    path.write_text("\n".join(out) + "\n", encoding="utf-8")
    return len(SHOWCASE)


SEE_THROUGH = ("carpet", "pressure_plate", "lantern", "chain", "candle", "torch", "rail", "banner")


def lift(x, y, z, n_lines):
    """DecentHolograms hangs lines DOWN from the top line, 0.3 apart. Raise a hologram whose lowest line would
    sit in or on a block so every line floats at least 1.4 above the surface under it."""
    bx, bz = math.floor(x), math.floor(z)
    low = y - 0.3 * (n_lines - 1)
    yy = math.floor(low)
    while yy > 0 and (air(bx, yy, bz) or any(w in get(bx, yy, bz) for w in SEE_THROUGH)
                      or get(bx, yy, bz).startswith("minecraft:snow[")):
        yy -= 1
    surface = yy + 1
    if low < surface + 1.4:
        y = round(y + (surface + 1.4 - low), 2)
    return y


def dh(text):
    """DecentHolograms reads & codes and <#RRGGBB>, not MiniMessage names: convert the few we use."""
    for a, b in [("<gray>", "&7"), ("<white>", "&f"), ("<dark_gray>", "&8"), ("<b>", "&l"), ("</b>", ""),
                 ("<u>", "&n"), ("</u>", "")]:
        text = text.replace(a, b)
    return text


# --- Sponge schematic v2 writer -----------------------------------------------------------------------------
def nbt_string(s):
    b = s.encode("utf-8")
    return struct.pack(">H", len(b)) + b


def tag(tid, name, payload):
    return bytes([tid]) + nbt_string(name) + payload


def varint(n):
    out = bytearray()
    while True:
        byte = n & 0x7F
        n >>= 7
        if n:
            out.append(byte | 0x80)
        else:
            out.append(byte)
            return bytes(out)


def build_schem(x0=-R, z0=-R, x1=R, z1=R):
    """The whole square, or (for patches) just the box x0..x1, z0..z1 from the tree, full height. A patch pastes
    from the same spot as the full schematic and lines up with it."""
    W, L = x1 - x0 + 1, z1 - z0 + 1
    palette = {"minecraft:air": 0}
    data = bytearray()
    for y in range(H):
        for z in range(z0, z1 + 1):
            for x in range(x0, x1 + 1):
                b = blocks.get((x, y, z), "minecraft:air")
                idx = palette.get(b)
                if idx is None:
                    idx = palette[b] = len(palette)
                data += varint(idx)
    pal = b"".join(tag(3, k, struct.pack(">i", v)) for k, v in palette.items()) + b"\x00"
    biome = tag(3, "minecraft:snowy_plains", struct.pack(">i", 0)) + b"\x00"
    biome_data = bytes(W * L)                                   # every column snowy plains (index 0)
    # Paste point = the spawn point, one block above the ground (where you stand).
    meta = (tag(3, "WEOffsetX", struct.pack(">i", x0 - SPAWN[0])) +
            tag(3, "WEOffsetY", struct.pack(">i", -G)) +
            tag(3, "WEOffsetZ", struct.pack(">i", z0 - SPAWN[1])) + b"\x00")
    body = (
        tag(3, "Version", struct.pack(">i", 2)) +
        tag(3, "DataVersion", struct.pack(">i", DATA_VERSION)) +
        tag(2, "Width", struct.pack(">h", W)) +
        tag(2, "Height", struct.pack(">h", H)) +
        tag(2, "Length", struct.pack(">h", L)) +
        tag(11, "Offset", struct.pack(">i", 3) + struct.pack(">iii", 0, 0, 0)) +
        tag(3, "PaletteMax", struct.pack(">i", len(palette))) +
        tag(10, "Palette", pal) +
        tag(7, "BlockData", struct.pack(">i", len(data)) + bytes(data)) +
        tag(3, "BiomePaletteMax", struct.pack(">i", 1)) +
        tag(10, "BiomePalette", biome) +
        tag(7, "BiomeData", struct.pack(">i", len(biome_data)) + biome_data) +
        tag(10, "Metadata", meta) +
        b"\x00"
    )
    buf = io.BytesIO()
    with gzip.GzipFile(fileobj=buf, mode="wb", mtime=0) as f:
        f.write(tag(10, "Schematic", body))
    return buf.getvalue(), palette


if __name__ == "__main__":
    for line in free_npcs():
        print("npc moved:", line)
    schem, palette = build_schem()
    (HERE / f"{NAME}.schem").write_bytes(schem)
    n = write_commands(HERE / ("hub-commands.txt" if XMAS else "hub-commands-winter.txt"))
    write_showcase(HERE / ("showcase.yml" if XMAS else "showcase-winter.yml"))
    # Patches: re-paste one area without touching the rest of the square (same paste point, //paste without -a
    # so air clears the old build). Box = from the tree, full height.
    (HERE / "patches").mkdir(exist_ok=True)
    for pname, box in PATCHES.items():
        (HERE / "patches" / f"{pname}{'' if XMAS else '-winter'}.schem").write_bytes(build_schem(*box)[0])
    print(f"{NAME}.schem: {len(schem)} bytes, {len(palette)} block types, {2 * R + 1}x{H}x{2 * R + 1}, "
          f"{sum(1 for b in blocks.values() if b != 'minecraft:air')} blocks; {len(NPCS)} NPCs, {len(HOLOS)} holograms, {len(SHOWCASE)} displays, "
          f"{len(PRESENTS)} hidden presents, {n} setup lines")
    rooms = [(h[0], h[1], next(fy for fy in (G + 14, G + 7, G) if h[2] >= fy), h[3]) for h in HOLOS if h[0].startswith("room_")]
    missing, cells = walk_test(MX0 - 3, MZ0 - 1, MX1 + 3, MZ1 + 12, (0, G, MZ1 + 10), rooms)
    print(f"walk test: {cells} standing spots reached, {len(rooms)} rooms, "
          + ("all reachable" if not missing else "CAN'T REACH: " + ", ".join(missing)))
    if "--no-render" not in sys.argv:
        import render
        render.render_all(blocks, R, H, HERE / "renders", NAME, labels={
            "SPAWN": SPAWN, "Tree": (0, 0), "Mansion": (0, -70), "Notice board": (-52, -40), "Hall of Fame": (54, -40),
            "Portals": (PX, 0), "Ice rink": (RINK[0], RINK[1]), "Toboggan": (HILL[0], HILL[1]),
            "Snowball arena": (ARENA[0], ARENA[1]), "Market": (0, 70)}, s=5)
