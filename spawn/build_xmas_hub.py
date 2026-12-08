#!/usr/bin/env python3
"""Generates the Christmas hub: "Mayor's Square".

    python3 spawn/build_xmas_hub.py

Writes:
    spawn/mayors-square.schem   Sponge schematic v2 for WorldEdit (the hub with Christmas decorations)
    spawn/renders/*.png         top-down map + two isometric renders (needs Pillow)

Layout (blocks from the paste point = the tree's trunk, north is up):
    spawn point        0, +19   players arrive facing north: NPC guides, the tree, the mansion
    giant tree         0, 0     28 tall, lights, ornaments, star, presents around it
    Mayor's Mansion    0, -36   balcony for speeches, gold trim, notice board to its left
    Hall of Fame       +26, -26 three leaderboard boards (playtime, kills, coins)
    portals            +40      three arches: Wild, Nether, End
    ice rink           -36, 0   skating rink with lights
    market             south path, four stalls
Every Christmas-only piece is drawn by a function marked XMAS, so a plain winter version can be
generated after the holidays (python3 spawn/build_xmas_hub.py --plain).
"""
import gzip
import io
import math
import random
import struct
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
PLAIN = "--plain" in sys.argv
NAME = "mayors-square-winter" if PLAIN else "mayors-square"

R = 48                        # half size: the schematic is 97 x 97
W = L = 2 * R + 1
H = 44
SURF = 5                      # ground surface y in the schematic; players stand at SURF + 1
DATA_VERSION = 4189           # 1.21.4; WorldEdit upgrades it for newer servers
rng = random.Random(1225)

blocks = {}                   # (dx, y, dz) -> block state, dx/dz relative to the centre


def put(x, y, z, b):
    if -R <= x <= R and -R <= z <= R and 0 <= y < H:
        blocks[(x, y, z)] = b


def get(x, y, z):
    return blocks.get((x, y, z), "minecraft:air")


def fill(x0, y0, z0, x1, y1, z1, b):
    for x in range(min(x0, x1), max(x0, x1) + 1):
        for y in range(min(y0, y1), max(y0, y1) + 1):
            for z in range(min(z0, z1), max(z0, z1) + 1):
                put(x, y, z, b)


def mc(name):
    return name if ":" in name else "minecraft:" + name


G = SURF + 1                  # first block above the ground

# --- Ground -------------------------------------------------------------------
for x in range(-R, R + 1):
    for z in range(-R, R + 1):
        fill(x, 0, z, x, SURF - 2, z, "minecraft:stone")
        put(x, SURF - 1, z, "minecraft:dirt")
        put(x, SURF, z, "minecraft:snow_block")


def path(x0, z0, x1, z1, w=2):
    """A packed-ice path with polished diorite edges and a little snow drift on the sides."""
    if x0 == x1:
        for z in range(min(z0, z1), max(z0, z1) + 1):
            for dx in range(-w - 1, w + 2):
                put(x0 + dx, SURF, z, mc("polished_diorite" if abs(dx) == w + 1 else "packed_ice"))
    else:
        for x in range(min(x0, x1), max(x0, x1) + 1):
            for dz in range(-w - 1, w + 2):
                put(x, SURF, z0 + dz, mc("polished_diorite" if abs(dz) == w + 1 else "packed_ice"))


# --- Plaza --------------------------------------------------------------------
PLAZA = 24
for x in range(-PLAZA, PLAZA + 1):
    for z in range(-PLAZA, PLAZA + 1):
        d = math.hypot(x, z)
        if d > PLAZA + 0.4:
            continue
        a = math.degrees(math.atan2(z, x)) % 60
        if d > PLAZA - 1.2:
            b = "light_blue_concrete"
        elif d < 10.5:
            b = "snow_block"                         # the tree stands in snow
        elif abs(d - 17) < 0.6:
            b = "blue_ice"
        elif d > 11 and (a < 2.2 or a > 57.8):
            b = "blue_ice"                           # six snowflake spokes
        elif d < 13 and (abs(a - 30) < 6):
            b = "packed_ice"
        else:
            b = "polished_diorite" if (x * 7 + z * 13) % 11 else "smooth_quartz"
        put(x, SURF, z, mc(b))

path(0, PLAZA, 0, R, w=2)                             # main path south to the gate
path(0, -PLAZA, 0, -27, w=2)                          # to the mansion steps
path(PLAZA, 0, 38, 0, w=2)                            # east to the portals
path(-PLAZA, 0, -27, 0, w=2)                          # west to the rink

# spawn marker: a snowflake of blue ice with a sea lantern under the feet
SPAWN = (0, 19)
for (dx, dz) in [(0, 0), (1, 0), (-1, 0), (0, 1), (0, -1), (2, 0), (-2, 0), (0, 2), (0, -2)]:
    put(SPAWN[0] + dx, SURF, SPAWN[1] + dz, mc("blue_ice"))
put(SPAWN[0], SURF, SPAWN[1], mc("sea_lantern"))
for (dx, dz) in [(1, 1), (-1, -1), (1, -1), (-1, 1)]:
    put(SPAWN[0] + dx, SURF, SPAWN[1] + dz, mc("light_blue_concrete"))


# --- Small builders -----------------------------------------------------------
def lamp(x, z, h=4):
    """Spruce post with a soul lantern (soul light doesn't melt ice)."""
    fill(x, G, z, x, G + h - 2, z, mc("spruce_fence"))
    put(x, G + h - 1, z, mc("spruce_planks"))
    put(x, G + h, z, mc("snow[layers=1]"))
    for (dx, dz) in [(1, 0), (-1, 0)]:
        put(x + dx, G + h - 1, z + dz, mc("spruce_trapdoor[half=top,facing=north,open=false]"))
        put(x + dx, G + h - 2, z + dz, mc("soul_lantern[hanging=true]"))


def candy_cane(x, z, facing_east=True):  # XMAS
    for i in range(5):
        put(x, G + i, z, mc("red_concrete" if i % 2 else "white_concrete"))
    s = 1 if facing_east else -1
    put(x, G + 5, z, mc("red_concrete"))
    put(x + s, G + 5, z, mc("white_concrete"))
    put(x + s, G + 4, z, mc("red_concrete"))


def snowman(x, z, facing="south"):  # XMAS
    put(x, G, z, mc("snow_block"))
    put(x, G + 1, z, mc("snow_block"))
    put(x, G + 2, z, mc(f"carved_pumpkin[facing={facing}]"))
    put(x, G + 3, z, mc("black_carpet"))


def present(x, z, colour, big=False):  # XMAS
    ribbon = "gold_block" if colour in ("red_wool", "green_wool") else "red_concrete"
    put(x, G, z, mc(colour))
    put(x, G + 1, z, mc("light_weighted_pressure_plate" if not big else colour))
    if big:
        put(x + 1, G, z, mc(colour))
        put(x + 1, G + 1, z, mc(colour))
        put(x, G + 2, z, mc(ribbon.replace("block", "") + "carpet" if "concrete" in ribbon else "yellow_carpet"))
        put(x + 1, G + 2, z, mc("yellow_carpet"))


def spruce(x, z, h=8, snowy=True):
    """A snowy spruce, cone shaped."""
    fill(x, G, z, x, G + h - 1, z, mc("spruce_log"))
    for i in range(2, h + 1):
        y = G + i
        r = max(0, int((h - i) * 0.45 + (1 if i % 2 == 0 else 0)))
        for dx in range(-r, r + 1):
            for dz in range(-r, r + 1):
                if abs(dx) + abs(dz) <= r + 0.5 and (dx or dz or i >= h):
                    if get(x + dx, y, z + dz) == "minecraft:air":
                        put(x + dx, y, z + dz, mc("spruce_leaves[persistent=true]"))
    put(x, G + h + 1, z, mc("spruce_leaves[persistent=true]"))
    if snowy:
        for dx in range(-4, 5):
            for dz in range(-4, 5):
                for y in range(G + h + 2, G, -1):
                    if get(x + dx, y - 1, z + dz).startswith("minecraft:spruce_leaves"):
                        if get(x + dx, y, z + dz) == "minecraft:air":
                            put(x + dx, y, z + dz, mc("snow[layers=2]"))
                        break


# --- The giant tree (XMAS) ------------------------------------------------------
def giant_tree():
    top = 28
    fill(-1, G, -1, 1, G + top - 4, 1, mc("spruce_log"))
    tiers = [(2, 10, 9.5), (8, 16, 7.5), (13, 21, 5.8), (18, 25, 4.0), (22, 28, 2.4)]
    for (y0, y1, r0) in tiers:
        for i in range(y0, y1 + 1):
            r = r0 * (1 - (i - y0) / (y1 - y0 + 2)) + 0.6
            for x in range(-10, 11):
                for z in range(-10, 11):
                    d = math.hypot(x, z)
                    if d <= r and get(x, G + i, z) != "minecraft:spruce_log":
                        edge = d > r - 1.2
                        b = "spruce_leaves[persistent=true]"
                        if edge and rng.random() < 0.16:
                            b = rng.choice(["red_concrete", "gold_block", "light_blue_concrete",
                                            "shroomlight", "sea_lantern", "red_concrete", "glowstone"])
                        put(x, G + i, z, mc(b))
    # lights spiral: a garland of glowstone and light blue glass winding up the tree
    for k in range(0, 520):
        t = k / 520
        y = 3 + t * 24
        r = 9.0 * (1 - t) + 1.2
        ang = t * 2 * math.pi * 4.5
        x, z = round(r * math.cos(ang)), round(r * math.sin(ang))
        yy = G + round(y)
        if get(x, yy, z) != "minecraft:air":
            put(x, yy, z, mc("glowstone" if k % 3 == 0 else "light_blue_stained_glass"))
    # the star
    sy = G + top + 2
    for (dx, dy) in [(0, 0), (1, 0), (-1, 0), (0, 1), (0, -1), (2, 0), (-2, 0), (0, 2), (0, -2),
                     (1, 1), (-1, 1), (1, -1), (-1, -1)]:
        put(dx, sy + dy, 0, mc("gold_block"))
        put(0, sy + dy, dx, mc("gold_block"))
    put(0, sy, 0, mc("glowstone"))
    put(0, sy - 3, 0, mc("spruce_log"))
    # presents and a low fence ring
    colours = ["red_wool", "green_wool", "light_blue_wool", "white_wool", "purple_wool", "yellow_wool"]
    for k in range(18):
        ang = k / 18 * 2 * math.pi + 0.2
        rr = 9.2 + (k % 3) * 0.35
        x, z = round(rr * math.cos(ang)), round(rr * math.sin(ang))
        if get(x, G, z) == "minecraft:air" and abs(x) > 1 and not (abs(x) <= 3 and z > 6):
            present(x, z, colours[k % len(colours)], big=(k % 4 == 0))
    for k in range(64):
        ang = k / 64 * 2 * math.pi
        x, z = round(10.6 * math.cos(ang)), round(10.6 * math.sin(ang))
        if abs(x) > 2 or abs(z) < 8:                  # gaps north and south to walk up to the tree
            put(x, G, z, mc("spruce_fence"))
    for (x, z) in [(3, 11), (-3, 11), (3, -11), (-3, -11)]:
        put(x, G, z, mc("spruce_log"))
        put(x, G + 1, z, mc("soul_lantern"))


# --- Mayor's Mansion ------------------------------------------------------------
MX0, MX1, MZ0, MZ1 = -15, 15, -46, -28                # footprint: front wall at z = -28


def mansion():
    f1, f2, eave = G, G + 6, G + 12
    # foundation and floors
    fill(MX0 - 1, SURF, MZ0 - 1, MX1 + 1, SURF, MZ1 + 1, mc("polished_deepslate"))
    fill(MX0, G - 1, MZ0, MX1, G - 1, MZ1, mc("dark_oak_planks"))
    fill(MX0, f2 - 1, MZ0, MX1, f2 - 1, MZ1, mc("dark_oak_planks"))
    # walls: quartz below, spruce above, dark oak frame
    for x in range(MX0, MX1 + 1):
        for z in range(MZ0, MZ1 + 1):
            if x in (MX0, MX1) or z in (MZ0, MZ1):
                for y in range(f1, eave):
                    corner = x in (MX0, MX1) and z in (MZ0, MZ1)
                    post = (x - MX0) % 6 == 0 and z in (MZ0, MZ1) or (z - MZ0) % 6 == 0 and x in (MX0, MX1)
                    if corner or post:
                        b = "quartz_pillar" if y < f2 else "dark_oak_log"
                    elif y == f2 - 1:
                        b = "gold_block"                 # gold band between the floors
                    elif y < f2:
                        b = "quartz_bricks"
                    else:
                        b = "spruce_planks"
                    put(x, y, z, mc(b))
    # windows (two tall per bay, both floors)
    for x in range(MX0 + 2, MX1 - 1):
        if (x - MX0) % 6 in (2, 4):
            for z in (MZ0, MZ1):
                for y in (f1 + 1, f1 + 2, f1 + 3, f2 + 1, f2 + 2, f2 + 3):
                    put(x, y, z, mc("light_blue_stained_glass"))
    for z in range(MZ0 + 2, MZ1 - 1):
        if (z - MZ0) % 6 in (2, 4):
            for x in (MX0, MX1):
                for y in (f1 + 1, f1 + 2, f1 + 3, f2 + 1, f2 + 2, f2 + 3):
                    put(x, y, z, mc("light_blue_stained_glass"))
    # big front door (3 wide, 4 tall) with a gold frame
    fill(-1, f1, MZ1, 1, f1 + 3, MZ1, "minecraft:air")
    fill(-2, f1 + 4, MZ1, 2, f1 + 4, MZ1, mc("gold_block"))
    for x in (-2, 2):
        fill(x, f1, MZ1, x, f1 + 3, MZ1, mc("quartz_pillar"))
    # steps up to the door
    for i, z in enumerate(range(MZ1 + 1, MZ1 + 4)):
        fill(-4, SURF, z, 4, SURF, z, mc("polished_deepslate"))
    fill(-3, G - 1, MZ1 + 1, 3, G - 1, MZ1 + 1, mc("quartz_slab[type=top]"))
    # balcony for speeches, over the door
    fill(-6, f2 - 1, MZ1 + 1, 6, f2 - 1, MZ1 + 4, mc("dark_oak_planks"))
    fill(-6, f2 - 1, MZ1 + 4, 6, f2 - 1, MZ1 + 4, mc("gold_block"))
    for x in range(-6, 7):
        put(x, f2, MZ1 + 4, mc("quartz_slab[type=bottom]") if x % 2 else mc("quartz_pillar"))
    for z in range(MZ1 + 1, MZ1 + 4):
        put(-6, f2, z, mc("quartz_pillar"))
        put(6, f2, z, mc("quartz_pillar"))
    for x in (-6, 6):
        fill(x, G, MZ1 + 4, x, f2 - 2, MZ1 + 4, mc("quartz_pillar"))
    fill(-1, f2, MZ1, 1, f2 + 3, MZ1, "minecraft:air")      # balcony doors
    fill(-2, f2, MZ1 + 1, 2, f2, MZ1 + 1, mc("red_carpet"))
    put(0, f2, MZ1 + 3, mc("dark_oak_fence"))                # the speaker's lectern
    put(0, f2 + 1, MZ1 + 3, mc("lectern[facing=north]"))
    # banners: red with gold (gold blocks as stand-ins) hanging from the eave either side of the balcony
    for x in (-10, 10):
        fill(x, f2, MZ1 + 1, x, eave - 1, MZ1 + 1, mc("red_wool"))
        put(x, f2, MZ1 + 1, mc("gold_block"))
        put(x, eave - 2, MZ1 + 1, mc("gold_block"))
    # pitched roof along x, dark oak stairs with a gold ridge
    depth = MZ1 - MZ0
    half = depth // 2 + 1
    for i in range(half + 1):
        y = eave + i
        for x in range(MX0 - 1, MX1 + 2):
            zn, zs = MZ0 - 1 + i, MZ1 + 1 - i
            if zn <= zs:
                put(x, y, zn, mc("dark_oak_stairs[facing=south]"))
                put(x, y, zs, mc("dark_oak_stairs[facing=north]"))
                if zn + 1 < zs:
                    for z in range(zn + 1, zs):
                        if x in (MX0 - 1, MX1 + 1):
                            continue
                        if x in (MX0, MX1):
                            put(x, y, z, mc("spruce_planks"))  # gable ends
                        elif y == eave:
                            put(x, y, z, mc("dark_oak_planks"))
    ridge = eave + half
    fill(MX0 - 1, ridge, -37, MX1 + 1, ridge, -37, mc("gold_block"))
    # snow on the roof
    for x in range(MX0 - 1, MX1 + 2):
        for z in range(MZ0 - 1, MZ1 + 2):
            for y in range(H - 1, eave - 1, -1):
                b = get(x, y, z)
                if b != "minecraft:air":
                    if "stairs" in b and get(x, y + 1, z) == "minecraft:air" and (x + z) % 3:
                        put(x, y + 1, z, mc("snow[layers=1]"))
                    break
    # a dormer clock tower in the middle of the front slope with a gold bell
    fill(-2, eave, MZ1 - 2, 2, ridge + 3, MZ1 - 2, mc("quartz_bricks"))
    fill(-1, ridge, MZ1 - 2, 1, ridge + 2, MZ1 - 2, mc("light_blue_stained_glass"))
    put(0, ridge + 1, MZ1 - 2, mc("gold_block"))
    fill(-3, ridge + 4, MZ1 - 3, 3, ridge + 4, MZ1 - 1, mc("dark_oak_slab[type=bottom]"))
    put(0, ridge + 5, MZ1 - 2, mc("gold_block"))
    # chimneys with smoke
    for x in (MX0 + 3, MX1 - 3):
        fill(x, eave, -40, x, ridge + 2, -40, mc("bricks"))
        put(x, ridge + 3, -40, mc("campfire[lit=true,signal_fire=true]"))
    # interior: red carpet to the mayor's desk, stairs up
    fill(MX0 + 1, f1, MZ0 + 1, MX1 - 1, eave - 1, MZ1 - 1, "minecraft:air")
    fill(MX0 + 1, f2 - 1, MZ0 + 1, MX1 - 1, f2 - 1, MZ1 - 1, mc("dark_oak_planks"))
    fill(-1, f1 - 1, MZ0 + 2, 1, f1 - 1, MZ1 - 1, mc("red_wool"))
    fill(-3, f1, MZ0 + 3, 3, f1, MZ0 + 3, mc("dark_oak_planks"))  # desk
    put(0, f1, MZ0 + 2, mc("dark_oak_stairs[facing=south]"))        # the mayor's chair
    put(-3, f1 + 1, MZ0 + 3, mc("soul_lantern"))
    put(3, f1 + 1, MZ0 + 3, mc("soul_lantern"))
    for i in range(6):                                            # staircase along the west wall
        fill(MX0 + 1, f1 + i, MZ1 - 2 - i, MX0 + 2, f1 + i, MZ1 - 2 - i,
             mc("dark_oak_stairs[facing=north]"))
        fill(MX0 + 1, f2 - 1, MZ1 - 2 - i, MX0 + 2, f2 - 1, MZ1 - 2 - i, "minecraft:air")
    for x in range(MX0 + 2, MX1 - 1, 4):                          # ceiling lights
        put(x, eave - 1, -37, mc("soul_lantern[hanging=true]"))
        put(x, f2 - 2, -37, mc("soul_lantern[hanging=true]"))
    if not PLAIN:  # XMAS: wreaths on the front, a small tree inside
        for x in (-6, 6):
            for (dx, dy) in [(-1, 0), (1, 0), (0, 1), (0, -1), (-1, 1), (1, 1), (-1, -1), (1, -1)]:
                put(x + dx, f1 + 2 + dy, MZ1 + 1, mc("spruce_leaves[persistent=true]"))
            put(x, f1 + 1, MZ1 + 1, mc("red_wool"))
        spruce_small = [(MX1 - 3, MZ0 + 3)]
        for (x, z) in spruce_small:
            fill(x, f1, z, x, f1 + 3, z, mc("spruce_log"))
            for y, r in [(f1 + 1, 1), (f1 + 2, 1), (f1 + 3, 1), (f1 + 4, 0)]:
                for dx in range(-r, r + 1):
                    for dz in range(-r, r + 1):
                        if (dx or dz or y == f1 + 4):
                            put(x + dx, y, z + dz, mc("spruce_leaves[persistent=true]"))
            put(x + 1, f1 + 2, z, mc("red_concrete"))
            put(x, f1 + 5, z, mc("gold_block"))


# --- Notice board (left of the mansion) --------------------------------------------
def notice_board(x0=-28, z=-24):
    for x in (x0, x0 + 8):
        fill(x, G, z, x, G + 5, z, mc("dark_oak_log"))
    fill(x0 + 1, G + 1, z, x0 + 7, G + 4, z, mc("dark_oak_planks"))
    fill(x0 + 2, G + 2, z, x0 + 6, G + 3, z, mc("white_wool"))   # posters
    put(x0 + 3, G + 3, z, mc("red_wool"))
    put(x0 + 5, G + 2, z, mc("light_blue_wool"))
    fill(x0 - 1, G + 6, z - 1, x0 + 9, G + 6, z + 1, mc("dark_oak_slab[type=bottom]"))
    fill(x0, G + 6, z, x0 + 8, G + 6, z, mc("dark_oak_planks"))
    fill(x0 - 1, G + 7, z - 1, x0 + 9, G + 7, z + 1, mc("snow[layers=2]"))
    put(x0 + 4, G + 5, z + 1, mc("soul_lantern[hanging=true]"))
    put(x0 + 4, G + 6, z + 1, mc("dark_oak_fence"))
    fill(x0 - 1, SURF, z - 1, x0 + 9, SURF, z + 3, mc("spruce_planks"))
    lamp(x0 - 2, z + 2)
    lamp(x0 + 10, z + 2)


# --- Hall of Fame: three leaderboard boards (right of the mansion) ------------------
BOARDS = [(19, -24, "playtime"), (27, -24, "kills"), (35, -24, "coins")]


def hall_of_fame():
    fill(16, SURF, -26, 38, SURF, -20, mc("polished_diorite"))
    fill(16, SURF, -20, 38, SURF, -20, mc("light_blue_concrete"))
    for (cx, z, _) in BOARDS:
        for x in (cx - 3, cx + 3):
            fill(x, G, z, x, G + 7, z, mc("quartz_pillar"))
        fill(cx - 2, G, z, cx + 2, G + 7, z, mc("blue_ice"))
        fill(cx - 3, G + 8, z, cx + 3, G + 8, z, mc("gold_block"))
        put(cx, G + 9, z, mc("gold_block"))
        put(cx - 1, G + 9, z, mc("gold_block"))
        put(cx + 1, G + 9, z, mc("gold_block"))
        put(cx, G + 10, z, mc("gold_block"))
        fill(cx - 3, G + 9, z, cx + 3, G + 9, z, mc("snow[layers=1]")) if PLAIN else None
        # podium in front: 2nd, 1st, 3rd
        put(cx, G, z + 2, mc("gold_block"))
        put(cx, G + 1, z + 2, mc("gold_block"))
        put(cx - 1, G, z + 2, mc("iron_block"))
        put(cx + 1, G, z + 2, mc("copper_block"))
        put(cx - 3, G, z + 2, mc("soul_lantern"))
        put(cx + 3, G, z + 2, mc("soul_lantern"))


# --- Portal arches (east) ----------------------------------------------------------
PORTALS = [(-12, "wild", "mossy_stone_bricks", "spruce_leaves[persistent=true]"),
           (0, "nether", "red_nether_bricks", "crimson_nylium"),
           (12, "end", "end_stone_bricks", "purpur_block")]
PX = 41


def portals():
    fill(PX - 3, SURF, -17, PX + 3, SURF, 17, mc("polished_deepslate"))
    for (z, _, frame, trim) in PORTALS:
        for y in range(G, G + 7):
            for dz in range(-3, 4):
                edge = abs(dz) == 3 or y == G + 6
                if edge:
                    put(PX, y, z + dz, mc(frame))
                else:
                    put(PX, y, z + dz, mc("water"))       # WorldGuard water-flow deny keeps it still
        fill(PX, G + 7, z - 2, PX, G + 7, z + 2, mc(trim))
        put(PX, G + 8, z, mc(trim))
        put(PX - 1, G - 1, z, mc("sea_lantern"))
        for dz in (-4, 4):
            put(PX, G, z + dz, mc("soul_lantern"))
        # basin so the curtain has a floor
        fill(PX, SURF, z - 2, PX, SURF, z + 2, mc(frame))


# --- Ice rink (west) ----------------------------------------------------------------
def rink(cx=-37, cz=0, rx=9, rz=13):
    for x in range(cx - rx - 1, cx + rx + 2):
        for z in range(cz - rz - 1, cz + rz + 2):
            e = ((x - cx) / (rx + 0.5)) ** 2 + ((z - cz) / (rz + 0.5)) ** 2
            if e <= 1:
                put(x, SURF, z, mc("packed_ice" if (x + z) % 7 else "blue_ice"))
            elif e <= 1.28:
                put(x, SURF, z, mc("spruce_planks"))
                if e > 1.08 and not (abs(z - cz) <= 2 and x > cx):
                    put(x, G, z, mc("spruce_fence"))
    for (x, z) in [(cx - rx - 1, cz - 6), (cx - rx - 1, cz + 6), (cx, cz - rz - 1), (cx, cz + rz + 1)]:
        lamp(x, z, 5)
    if not PLAIN:  # XMAS
        snowman(cx, cz)
        put(cx - 1, G + 1, cz, mc("spruce_fence"))


# --- Market stalls (south path, XMAS) -------------------------------------------------
def stall(x, z, colour, facing):
    fill(x - 2, SURF, z - 2, x + 2, SURF, z + 2, mc("spruce_planks"))
    for (dx, dz) in [(-2, -2), (2, -2), (-2, 2), (2, 2)]:
        fill(x + dx, G, z + dz, x + dx, G + 2, z + dz, mc("spruce_fence"))
    for dx in range(-3, 4):
        for dz in range(-3, 4):
            put(x + dx, G + 3, z + dz, mc(colour if (dx + 10) % 2 else "white_wool"))
    fill(x - 1, G + 4, z - 1, x + 1, G + 4, z + 1, mc("snow[layers=2]"))
    sx = 1 if facing == "east" else -1
    fill(x + sx * 2, G, z - 1, x + sx * 2, G, z + 1, mc("barrel[facing=up]"))
    put(x + sx * 2, G + 1, z, mc("soul_lantern"))


def decorations():
    for z in range(PLAZA + 3, R - 2, 6):                       # lamps and canes along the main path
        lamp(4, z)
        lamp(-4, z)
    if not PLAIN:
        for z in range(PLAZA + 6, R - 2, 6):
            candy_cane(5, z, True)
            candy_cane(-5, z, False)
        stall(10, 32, "red_wool", "west")
        stall(-10, 32, "green_wool", "east")
        stall(10, 41, "green_wool", "west")
        stall(-10, 41, "red_wool", "east")
        snowman(7, 22, "south")
        snowman(-7, 22, "south")
    # lamps around the plaza
    for k in range(16):
        ang = k / 16 * 2 * math.pi + math.pi / 16
        x, z = round(25.5 * math.cos(ang)), round(25.5 * math.sin(ang))
        lamp(x, z)
    # snowy forest ring
    spots = []
    for k in range(160):
        x, z = rng.randint(-R + 2, R - 2), rng.randint(-R + 2, R - 2)
        d = math.hypot(x, z)
        if d < 30 or abs(x) < 7 and z > 0 or abs(z) < 6 and abs(x) > 20:
            continue
        if MX0 - 4 <= x <= MX1 + 4 and z <= -22:
            continue
        if -31 <= x <= 40 and -28 <= z <= -18:
            continue
        if x > 34 and abs(z) < 20:
            continue
        if x < -25 and abs(z) < 17:
            continue
        if abs(x) < 15 and z > 26:
            continue
        if any(abs(x - a) < 6 and abs(z - b) < 6 for a, b in spots):
            continue
        spots.append((x, z))
        spruce(x, z, h=rng.randint(7, 12))
    # snow layers sprinkled on the open snow
    for x in range(-R, R + 1):
        for z in range(-R, R + 1):
            if get(x, SURF, z) == "minecraft:snow_block" and get(x, G, z) == "minecraft:air" \
                    and math.hypot(x, z) > 11 and rng.random() < 0.35:
                put(x, G, z, mc("snow[layers=1]"))


# --- NPC pedestals around the spawn point ---------------------------------------------
# name, angle from north (degrees, clockwise), colour of the centre block. Same names as the Rotunda guides.
GUIDES = [("guide_wild", -105, "lime_concrete"), ("guide_shop", -63, "yellow_concrete"),
          ("guide_clans", -21, "red_concrete"), ("guide_events", 21, "purple_concrete"),
          ("guide_rules", 63, "light_blue_concrete"), ("guide_santa", 105, "red_wool")]
GUIDE_R = 6.5


def guide_spots():
    out = []
    for name, ang, colour in GUIDES:
        a = math.radians(ang)
        x = SPAWN[0] + round(GUIDE_R * math.sin(a))
        z = SPAWN[1] - round(GUIDE_R * math.cos(a))
        out.append((name, x, z, colour))
    return out


def pedestals():
    for name, x, z, colour in guide_spots():
        for dx in (-1, 0, 1):
            for dz in (-1, 0, 1):
                put(x + dx, G, z + dz, mc("polished_deepslate_slab[type=bottom]") if dx or dz else mc(colour))
        put(x, SURF, z, mc("sea_lantern"))


if not PLAIN:
    giant_tree()
else:
    spruce(0, 0, h=16)
mansion()
notice_board()
hall_of_fame()
portals()
rink()
pedestals()
decorations()
# mayor pedestal beside the steps
put(-6, G, -23, mc("gold_block"))
put(-6, SURF, -23, mc("sea_lantern"))


# --- Sponge schematic v2 writer --------------------------------------------------------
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


def build_schem():
    palette = {"minecraft:air": 0}
    data = bytearray()
    for y in range(H):
        for z in range(-R, R + 1):
            for x in range(-R, R + 1):
                b = get(x, y, z)
                if b not in palette:
                    palette[b] = len(palette)
                data += varint(palette[b])
    pal = b"".join(tag(3, k, struct.pack(">i", v)) for k, v in palette.items()) + b"\x00"
    # The paste point is the tree trunk, one block above the ground (where you stand).
    meta = (tag(3, "WEOffsetX", struct.pack(">i", -R)) +
            tag(3, "WEOffsetY", struct.pack(">i", -G)) +
            tag(3, "WEOffsetZ", struct.pack(">i", -R)) + b"\x00")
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
        tag(10, "Metadata", meta) +
        b"\x00"
    )
    buf = io.BytesIO()
    with gzip.GzipFile(fileobj=buf, mode="wb", mtime=0) as f:
        f.write(tag(10, "Schematic", body))
    return buf.getvalue(), palette


if __name__ == "__main__":
    schem, palette = build_schem()
    (HERE / f"{NAME}.schem").write_bytes(schem)
    print(f"{NAME}.schem: {len(schem)} bytes, {len(palette)} block types, {W}x{H}x{L}, "
          f"{sum(1 for b in blocks.values() if b != 'minecraft:air')} blocks")
    try:
        import render
        render.render_all(blocks, R, H, HERE / "renders", NAME, labels={
            "SPAWN": SPAWN, "Mansion": (0, -37), "Notice board": (-24, -24), "Hall of Fame": (27, -24),
            "Portals": (PX, 0), "Ice rink": (-37, 0), "Market": (0, 36)})
    except ImportError as e:
        print("No renders:", e)
