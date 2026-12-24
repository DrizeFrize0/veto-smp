#!/usr/bin/env python3
"""Generates the Frost Vault: the underground spawn (jado's pick, 22 Dec 2026).

    python3 spawn/build_frost_vault.py               # everything
    python3 spawn/build_frost_vault.py --no-render   # skip the pictures

Writes:
    spawn/patches/frost-vault.schem   Sponge schematic v2, pasted with /vetosetup patch frost-vault confirm
    spawn/hub-commands-vault.txt      NPCs, holograms, warps, region, portals, presents: run by /vetosetup hub
    spawn/showcase-vault.yml          VetoCore displays: boards, law stone, shop signs, floating items
    spawn/vault-homes.yml             the 16 rentable houses: room, door, sign spot, name
    spawn/renders/vault-*.jpg         pictures (needs gcc)
and then tests itself: every shop, room, ledge and NPC must be reachable on foot and bright enough, nothing may float,
overlap or pop off, and an emptied house must still be closed.

The Capitol is in vault_capitol.py, what houses and shops look like in vault_homes.py, stair corners and fences in vault_shapes.py.

A city inside a glacier. Nothing shows above ground, so it needs about 75 blocks of ground over the spawn point:
put the spawn point around Y -20. Players arrive on (0, 62) facing north. x east, z south, y=0 is where you stand.

    spawn platform    0, 62      six guides in an arc
    crystal plaza     0, 4       law stone (mayor, this week's rule, election), crystals
    the Capitol       0, -78     three floors cut into the north wall, speech balcony
    west shore        -50        Tavern, Bakery, Library, Post Office; leaderboards at z -8..16
    east shore        +50        Crate Vault, Blacksmith, Fishmonger, Tailor; portals at z -8..16
    ledges            y 18, 33   houses on the walls, joined by bridges, stairs at the north end of each shore
"""
import gzip
import io
import math
import re
import struct
import sys
from collections import deque
from pathlib import Path

import numpy as np

import vault_capitol
import vault_homes
import vault_shapes

HERE = Path(__file__).resolve().parent
X0, X1, Y0, Y1, Z0, Z1 = -94, 94, -10, 72, -106, 88      # the box that gets pasted
SPAWN = (0, 62)
PLAZA = (0, 4)
DATA_VERSION = 4189                                       # 1.21.4; newer servers upgrade it
NX, NY, NZ = X1 - X0 + 1, Y1 - Y0 + 1, Z1 - Z0 + 1
ZF = -78                                                   # the Capitol's front wall stands one behind this
rng = np.random.default_rng(2027)

STATES = ["minecraft:air"]
IDS = {"minecraft:air": 0}
grid = np.zeros((NX, NY, NZ), dtype=np.uint16)
ROCK = np.zeros_like(grid)                                # the cave before anything was built in it


def sid(b):
    b = b if ":" in b else "minecraft:" + b
    if b not in IDS:
        IDS[b] = len(STATES)
        STATES.append(b)
    return IDS[b]


def inside(x, y, z):
    return X0 <= x <= X1 and Y0 <= y <= Y1 and Z0 <= z <= Z1


def put(x, y, z, b):
    x, y, z = round(x), round(y), round(z)
    if inside(x, y, z):
        grid[x - X0, y - Y0, z - Z0] = sid(b)


def get(x, y, z):
    return STATES[grid[x - X0, y - Y0, z - Z0]][10:] if inside(x, y, z) else "stone"


def fill(x0, y0, z0, x1, y1, z1, b):
    (x0, x1), (y0, y1), (z0, z1) = sorted((x0, x1)), sorted((y0, y1)), sorted((z0, z1))
    grid[max(0, x0 - X0):x1 - X0 + 1, max(0, y0 - Y0):y1 - Y0 + 1, max(0, z0 - Z0):z1 - Z0 + 1] = sid(b)


def shape(test, x0, y0, z0, x1, y1, z1, b):
    """Fills the box wherever test(x, y, z) is true (arrays in, bools out)."""
    x, y, z = np.meshgrid(np.arange(max(x0, X0), min(x1, X1) + 1), np.arange(max(y0, Y0), min(y1, Y1) + 1),
                          np.arange(max(z0, Z0), min(z1, Z1) + 1), indexing="ij")
    m = test(x, y, z)
    grid[x[m] - X0, y[m] - Y0, z[m] - Z0] = sid(b)


GX, GZ = np.meshgrid(np.arange(X0, X1 + 1), np.arange(Z0, Z1 + 1), indexing="ij")


def layer(mask, y, *blocks):
    """One floor layer from a map, a random pick of blocks per column."""
    i, k = np.nonzero(mask)
    grid[i, y - Y0, k] = np.array([sid(b) for b in blocks])[rng.integers(0, len(blocks), len(i))]


def noise(scale, seed):
    """Smooth 0..1 noise over the map, three octaves."""
    r, out, total, amp = np.random.default_rng(seed), np.zeros((NX, NZ)), 0, 1
    for o in range(3):
        s = scale / 2 ** o
        g = r.random((int(NX / s) + 3, int(NZ / s) + 3))
        fx, fz = np.arange(NX) / s, np.arange(NZ) / s
        ix, iz = fx.astype(int), fz.astype(int)
        tx, tz = fx - ix, fz - iz
        tx, tz = (tx * tx * (3 - 2 * tx))[:, None], (tz * tz * (3 - 2 * tz))[None]
        out += amp * (g[ix][:, iz] * (1 - tx) * (1 - tz) + g[ix + 1][:, iz] * tx * (1 - tz)
                      + g[ix][:, iz + 1] * (1 - tx) * tz + g[ix + 1][:, iz + 1] * tx * tz)
        total, amp = total + amp, amp / 2
    return out / total


# --- what /vetosetup hub and /showcase place ---------------------------------------------------------------
NPCS, HOLOS, PRESENTS, WARPS, PORTALS, SHOW, PLACES, AFK = [], [], [], [], [], [], [], []


def npc(name, x, y, z, title, *actions, skin=None):
    """actions: (kind, value) for FancyNpcs. Several lines plus "random" pick one line per click."""
    NPCS.append((name, x + .5, y, z + .5, title, skin or f"{name}_v2.png", list(actions)))
    PLACES.append((f"npc {name}", x, y, z))


def chatter(*lines):
    return [("execute_random_action", "")] + [("message", line) for line in lines]


def holo(name, x, y, z, lines, view=64):
    HOLOS.append((name, x, y, z, lines, view))


def show(name, kind, x, y, z, **opt):
    SHOW.append((name, kind, x, y, z, opt))


def present(x, y, z, colour="red"):
    """One of the 14 hidden presents: the wool block is the one you right-click."""
    put(x, y, z, colour + "_wool")
    put(x, y + 1, z, "light_weighted_pressure_plate")
    PRESENTS.append((x, y, z))


EAST, WEST, SOUTH = -90, 90, 0           # yaw a display faces


# --- the cave ----------------------------------------------------------------------------------------------
def cave():
    n1, n2 = noise(26, 51), noise(10, 52)
    for j in range(NY):
        y = Y0 + j
        r = np.sqrt((GX / 75) ** 2 + ((GZ + 6) / 89) ** 2 + (max(0, y) / 62) ** 2) + (n1 - .5) * .22 + (n2 - .5) * .10 \
            + .02 * math.sin(y * .7)
        band = np.floor(y + n1 * 26) % 13
        ice = np.where(band < 5, sid("blue_ice"), np.where(band < 6, sid("snow_block"), sid("packed_ice")))
        low = np.where(n1 * 9 % 1 < .3, sid("andesite"), sid("deepslate"))
        col = np.where(y + n2 * 14 < 11, low, ice)
        col = np.where(r > 1.14, sid("deepslate" if y < 0 else "stone"), col)      # plain rock behind the ice
        if y >= 0:
            wall = (abs(GX) > 90) | (GZ < Z0 + 4) | (GZ > Z1 - 4) | (y > 67)        # never thinner than 4 at the box edge
            col = np.where((r < 1) & ~wall, 0, col)
        grid[:, j, :] = col
    # floor: a frozen lake with light under the ice, stone shores around it
    open_ = grid[:, 2 - Y0, :] == 0
    lake = open_ & (abs(GX) < 41 + 5 * (n1 - .5)) & (GZ > -50) & (GZ < 54)
    layer(open_, -1, "calcite", "polished_diorite", "andesite", "diorite", "calcite")
    layer(lake, -1, "air")
    layer(lake, -2, "blue_ice", "blue_ice", "blue_ice", "packed_ice")
    layer(lake & (abs(noise(24, 57) - .5) < .02), -2, "sea_lantern")
    i, k = np.nonzero(lake)
    grid[i, -3 - Y0, k] = sid("blue_ice")
    edge = open_ & ~lake & (np.roll(lake, 1, 0) | np.roll(lake, -1, 0) | np.roll(lake, 1, 1) | np.roll(lake, -1, 1))
    layer(edge, -1, "polished_deepslate")
    # the skylight: a shaft in the roof that ends in glowing ice, so it looks like day from below
    shape(lambda x, y, z: np.hypot(x, z - 4) < 15 - (y - 40) * .06, -16, 45, -12, 16, 68, 20, "air")
    shape(lambda x, y, z: np.hypot(x, z - 4) < 16, -16, 69, -12, 16, 69, 20, "light_blue_stained_glass")
    shape(lambda x, y, z: np.hypot(x, z - 4) < 16, -16, 70, -12, 16, 70, 20, "sea_lantern")
    ROCK[:] = grid
    return open_


def capitol_vault():
    """The Capitol was cut out of the rock as a plain box. This closes the box and opens an arched ice vault over the roof instead."""
    x, y, z = np.meshgrid(np.arange(X0, X1 + 1), np.arange(Y0, Y1 + 1), np.arange(Z0, Z1 + 1), indexing="ij")
    arch = (x / 34.6) ** 2 + (np.maximum(y - 30, 0) / 30) ** 2 < 1
    here = (y > 30) & (z >= ZF) & (z < -50) & (abs(x) <= 36)
    was_rock = ROCK != 0
    grid[here & ~arch & was_rock & (grid == 0)] = sid("packed_ice")
    grid[here & arch & was_rock & (grid == ROCK) & (z < -57)] = 0


def ice_skin():
    """No bare rock above the shore: wherever a cut shows plain stone, it gets the glacier's own bands."""
    n1 = noise(26, 51)[:, None, :]
    y = np.arange(Y0, Y1 + 1)[None, :, None]
    air = grid == 0
    near = np.zeros_like(air)
    for axis in range(3):
        for step in (1, -1):
            near |= np.roll(air, step, axis)
    bare = np.isin(grid, [sid("stone"), sid("deepslate"), sid("andesite")]) & (grid == ROCK)
    band = np.broadcast_to(np.floor(y + n1 * 26) % 13, grid.shape)
    ice = np.where(band < 5, sid("blue_ice"), np.where(band < 6, sid("snow_block"), sid("packed_ice")))
    change = near & bare & (y >= 12)
    grid[change] = ice[change]


def disc(cx, cz, r, y, b, r_in=-1.):
    shape(lambda x, _, z: (np.hypot(x - cx, z - cz) <= r + .3) & (np.hypot(x - cx, z - cz) > r_in), int(cx - r) - 1, y, int(cz - r) - 1,
          int(cx + r) + 1, y, int(cz + r) + 1, b)


def paving(cx, cz, r, spokes):
    d, a = np.hypot(GX - cx, GZ - cz), np.degrees(np.arctan2(GZ - cz, GX - cx)) % (360 / spokes)
    for y in (-4, -3, -2):
        layer(d <= r + .3, y, "stone_bricks")
    for y in range(0, 12):
        layer(d <= r + .3, y, "air")
    layer(d <= r + .3, -1, "calcite", "calcite", "polished_diorite", "diorite")
    layer(abs(d - r + .6) < .8, -1, "polished_deepslate")
    for q in (r * .72, r * .42):
        layer(abs(d - q) < .8, -1, "blue_ice")
    w = 40 / np.maximum(d, 1)
    layer((d < r * .72) & (d > r * .42) & ((a < w) | (a > 360 / spokes - w)), -1, "blue_ice")


def road(x0, z0, x1, z1, w=3):
    """Causeway over the lake along x or z, 2w+1 wide plus a dark kerb."""
    along_x = z0 == z1
    s, t = (abs(GZ - z0), GX) if along_x else (abs(GX - x0), GZ)
    lo, hi = sorted((x0, x1) if along_x else (z0, z1))
    on = (t >= lo) & (t <= hi)
    for y in (-4, -3, -2):
        layer(on & (s <= w + 1), y, "stone_bricks")
    layer(on & (s <= w), -1, "calcite", "polished_diorite", "andesite")
    layer(on & (s == w + 1), -1, "polished_deepslate")


def lamp(x, z, y=0, h=5, light="lantern"):
    put(x, y, z, "polished_deepslate")
    fill(x, y + 1, z, x, y + h - 1, z, "spruce_fence")
    put(x, y + h, z, "spruce_planks")
    for dx, dz, f in ((1, 0, "west"), (-1, 0, "east"), (0, 1, "north"), (0, -1, "south")):
        put(x + dx, y + h, z + dz, f"spruce_trapdoor[facing={f},half=top]")
    for dx in (1, -1):
        put(x + dx, y + h, z, "spruce_slab[type=top]")
        put(x + dx, y + h - 1, z, light + "[hanging=true]")


def bench(x, z, facing, n=3):
    """n stairs in a row; you sit looking the way of facing (GSit)."""
    back = {"south": "north", "north": "south", "east": "west", "west": "east"}[facing]
    for i in range(n):
        put(*((x + i, 0, z) if facing in ("north", "south") else (x, 0, z + i)), f"spruce_stairs[facing={back}]")


def crystal(x, y, z, d, ln, r, core="sea_lantern", shell="light_blue_stained_glass"):
    """A leaning glass spike with a lit core."""
    a = np.array(d, float)
    a /= np.linalg.norm(a)
    k = int(ln + r + 1)
    for rad, tip, b in ((r, .62, shell), (r * .5, .6, core)):
        def test(p, q, s, rad=rad, tip=tip):
            t = (p - x) * a[0] + (q - y) * a[1] + (s - z) * a[2]
            d2 = (p - x) ** 2 + (q - y) ** 2 + (s - z) ** 2 - t * t
            rr = np.where(t > ln * tip, rad * (ln - t) / (ln * (1 - tip)), rad)
            return (t > -1) & (t < ln) & (np.sqrt(np.maximum(d2, 0)) <= rr)
        shape(test, x - k, y - 1, z - k, x + k, y + k, z + k, b)


# --- plaza: crystals and the law stone -----------------------------------------------------------------------
def plaza():
    cx, cz = PLAZA
    paving(cx, cz, 26, 12)
    road(0, 30, 0, 50)
    road(0, -22, 0, -56)
    road(-26, 4, -44, 4)
    road(26, 4, 44, 4)
    for q, (r, b) in enumerate(((11, "polished_deepslate"), (9.5, "deepslate_tiles"))):
        disc(cx, cz, r, q, b)
    # two crystal wings, so from the spawn the Capitol stands framed between them
    for s in (-1, 1):
        crystal(cx + s * 7, 2, cz, (s * .38, 1, 0), 24, 3.0)
        crystal(cx + s * 8, 2, cz + 3, (s * .9, 1, .35), 14, 2.2)
        crystal(cx + s * 7, 2, cz - 4, (s * .5, 1, -.6), 15, 2.2)
        crystal(cx + s * 5, 2, cz + 2, (s * .1, 1, .5), 8, 1.6, core="amethyst_block")
        put(cx + s * 4, 2, cz + 4, "amethyst_cluster")
        put(cx + s * 4, 2, cz - 1, "amethyst_cluster")
    # the law stone, facing the spawn
    z = cz + 8
    fill(-7, 0, z - 1, 7, 1, z + 1, "polished_deepslate")
    fill(-6, 2, z, 6, 9, z, "polished_diorite")
    fill(-5, 3, z, 5, 8, z, "calcite")
    for x in (-6, 6):
        fill(x, 2, z, x, 9, z, "quartz_pillar[axis=y]")
        put(x, 10, z, "sea_lantern")
    fill(-5, 10, z, 5, 10, z, "gold_block")
    fill(-1, 3, z, -1, 8, z, "polished_diorite")
    fill(0, 5, z, 5, 5, z, "polished_diorite")
    face, ink, soft = z + 1.02, "<#0B2A4A>", "<#45627F>"
    show("law_mayor", "text", -2.9, 4.5, face, scale=1.6, width=100, shadow=False, refresh=30, text=[
        "<#8A4B12><b>THE MAYOR</b>", f"{ink}<b>%vetocore_mayor%</b>", "", f"{soft}Vetoes left: %vetocore_vetoes_left%",
        f"{soft}Click to vote"])
    show("law_rule", "text", 3, 6.15, face, scale=1.2, width=195, shadow=False, refresh=30, text=[
        "<#9B1C1C><b>THIS WEEK'S LAW</b>", f"{ink}%vetocore_rule_active%", f"{soft}Up for veto: %vetocore_rule_next%"])
    show("law_election", "text", 3, 3.2, face, scale=1.3, width=180, shadow=False, refresh=30, text=[
        "<#1565C0><b>ELECTION</b>", f"{ink}%vetocore_election_when%"])
    show("law_click", "click", .5, 3, z + 1.3, size=(11, 6), command="mayor")
    show("law_gavel", "item", .5, 12.6, z + .5, item="mace", scale=2.2, spin=10, bob=.15)
    lounge(cx, cz)
    PLACES.append(("law stone", 0, 0, z + 4))
    for i in range(12):
        a = math.radians(i * 30 + 15)
        lamp(round(23 * math.cos(a)), round(cz + 23 * math.sin(a)), h=6)
    for x, z, f in ((-16, 12, "east"), (16, 12, "west"), (-16, -6, "east"), (16, -6, "west")):
        bench(x, z, f)
    for z in (36, 45, -30, -39, -48):
        for s in (-1, 1):
            lamp(s * 5, z, light="soul_lantern" if z < 0 else "lantern")
    holo("vault_lake", 22.5, 3.4, 34.5, ["<#4FC3F7><b>THE GLOWING LAKE</b>", "<gray>Nobody knows what's under there."], 24)


def lounge(cx, cz):
    """The amethyst heart behind the law stone is the AFK lounge: sit in the ring, collect Nice List points (VetoCore hub/AfkLounge)."""
    disc(cx, cz, 2.4, 2, "purple_carpet", 1.3)
    disc(cx, cz, 1.3, 1, "amethyst_block")
    for s, f in ((-1, "west"), (1, "east")):                                      # two sofas along the crystals
        for z in range(cz - 1, cz + 2):
            put(cx + s * 3, 2, z, f"dark_oak_stairs[facing={f}]")
        for z in (cz - 2, cz + 2):
            put(cx + s * 3, 2, z, "dark_oak_planks")
            put(cx + s * 3, 3, z, "lantern" if z > cz else "purple_candle[candles=3,lit=true]")
    for x in range(cx - 1, cx + 2):                                               # one with its back to the law stone
        put(x, 2, cz + 5, "dark_oak_stairs[facing=south]")
    for x in (cx - 2, cx + 2):
        put(x, 2, cz + 5, "dark_oak_planks")
        put(x, 3, cz + 5, "potted_blue_orchid")
    show("heart", "block", cx + .5, 5.0, cz + .5, block="amethyst_block", scale=1.9, spin=14, bob=.35, glow="#B39DDB")
    for i in range(4):                                                            # shards around it
        a = math.radians(45 + i * 90)
        show(f"heart_shard_{i}", "item", cx + .5 + 2.1 * math.cos(a), 5.2 + .5 * (i % 2), cz + .5 + 2.1 * math.sin(a),
             item="amethyst_shard", scale=.8, spin=6 + i, bob=.2)
    show("afk_sign", "text", cx + .5, 7.9, cz + .5, billboard="center", scale=1.3, width=260, view_exact=40, text=[
        "<#B39DDB><b>THE AFK LOUNGE</b>", "<#E6E0FF>Rest by the heart, earn Nice List points", "<gray>1 point every 15 minutes, up to 8 a day"])
    AFK.append((cx - 4, 1, cz - 6, cx + 4, 6, cz + 6))
    WARPS.append(("afk", cx, 2, cz - 5, 0))
    PLACES.append(("afk lounge", cx, 2, cz - 3))


# --- arrival -------------------------------------------------------------------------------------------------
GUIDES = [("guide_wild", -75, "lime", "<#7CB342><b>WILD</b>", "tpr", "Teleports you somewhere random to start"),
          ("guide_shop", -45, "yellow", "<#FFD54F><b>SHOP</b>", "ah", "The auction house: buy and sell"),
          ("guide_clans", -18, "red", "<#FF5252><b>CLANS</b>", "clan", "Make or join a clan"),
          ("guide_events", 18, "purple", "<#B39DDB><b>EVENTS</b>", "event", "Weekly events, Saturday 7 PM"),
          ("guide_rules", 45, "light_blue", "<#4FC3F7><b>RULES</b>", "rules", "Read the rules"),
          ("guide_quests", 75, "orange", "<#FFA24C><b>QUESTS</b>", "quests", "Daily quests, real rewards")]


def arrival():
    x, z = SPAWN
    paving(x, z, 13, 8)
    put(x, -1, z, "sea_lantern")
    for name, deg, colour, title, cmd, hint in GUIDES:
        a = math.radians(deg)
        gx, gz = x + round(10 * math.sin(a)), z - round(10 * math.cos(a))
        for dx in (-1, 0, 1):
            for dz in (-1, 0, 1):
                put(gx + dx, 0, gz + dz, colour + "_concrete" if not (dx or dz) else "polished_deepslate_slab[type=bottom]")
        npc(name, gx, 1, gz, title, ("player_command", cmd))
        holo("hint_" + name, gx + .5, 4.3, gz + .5, ["<gray>" + hint], 16)
    holo("welcome", .5, 7, z - 8.5, ["<#4FC3F7>❄ <white><b>WELCOME TO VETO SMP</b> <#4FC3F7>❄", "<gray>Click a guide to get started",
                                     "<gray>The mayor makes the laws. You pick the mayor."], 40)
    for s in (-1, 1):                                                 # gate posts onto the causeway
        fill(s * 5, 0, 49, s * 5, 6, 49, "quartz_pillar[axis=y]")
        put(s * 5, 7, 49, "sea_lantern")
    WARPS.append(("spawn", x, 0, z, 180))
    lodge(z)
    npc("lamplighter", -5, 0, z + 9, "<#FFD54F>Old Lamplighter", *chatter(
        "<#FFD54F>Lit every lamp in this place myself. <gray>All 1,204 of them.",
        "<white>The mayor sleeps upstairs in the Capitol. <gray>Don't tell anyone I said that.",
        "<white>Stairs at the north end of each shore go up to the wall houses.",
        "<gray>There are 14 presents hidden down here. <white>/presents",
        "<white>Don't like the mayor? <gray>Ten signatures and a vote. <white>/recall"))


def tree(x, z, h, y=0):
    """A snowy spruce in the round."""
    for j in range(2, h):
        r = (h - j) * .42 * (1 if j % 2 else .72)
        shape(lambda a, _, c, r=r: np.hypot(a - x, c - z) <= r + .2, x - 5, y + j, z - 5, x + 5, y + j, z + 5, "spruce_leaves[persistent=true]")
        if j % 2 and r > 1:                                                       # snow lies on the wide layers, outside the next one up
            r2 = (h - j - 1) * .42 * .72
            shape(lambda a, _, c, r=r, r2=r2: (np.hypot(a - x, c - z) <= r + .2) & (np.hypot(a - x, c - z) > r2 + .2),
                  x - 5, y + j + 1, z - 5, x + 5, y + j + 1, z + 5, "snow[layers=1]")
    fill(x, y, z, x, y + h - 2, z, "spruce_log[axis=y]")
    put(x, y + h - 1, z, "spruce_leaves[persistent=true]")
    put(x, y + h, z, "snow[layers=1]")


def garland(x0, z0, x1, z1, y):
    """Fir garland between two posts, sagging, with lanterns under it."""
    n = max(abs(x1 - x0), abs(z1 - z0))
    for i in range(1, n):
        t = i / n
        gx, gz = round(x0 + (x1 - x0) * t), round(z0 + (z1 - z0) * t)
        sag = round(1.4 * math.sin(math.pi * t))
        put(gx, y - sag, gz, "spruce_leaves[persistent=true]")
        if i % 3 == 2 and i < n - 1:
            put(gx, y - sag - 1, gz, "lantern[hanging=true]")


def lodge(z):
    """Where you arrive: a rug and a ring of garlands round the platform, two fire pits, and an open lodge with a fireplace behind you."""
    disc(0, z, 3.3, 0, "red_carpet", 1.6)
    disc(0, z, 4.3, 0, "white_carpet", 3.3)
    posts = [(round(12.4 * math.sin(math.radians(d))), z - round(12.4 * math.cos(math.radians(d)))) for d in (102, 128, 154)]
    for s in (-1, 1):
        for (x, pz) in posts:
            fill(s * x, 0, pz, s * x, 5, pz, "spruce_log[axis=y]")
            put(s * x, 0, pz, "polished_deepslate")
            put(s * x, 6, pz, "spruce_slab[type=bottom]")
        for a, b in zip(posts, posts[1:]):
            garland(s * a[0], a[1], s * b[0], b[1], 5)
        # fire pit: a fire in a stone ring with seats on three sides, open to the platform
        fx, fz = s * 7, z + 6
        for dx in (-1, 0, 1):
            for dz in (-1, 0, 1):
                put(fx + dx, 0, fz + dz, "campfire[lit=true]" if not (dx or dz) else "cobbled_deepslate_slab[type=bottom]" if dx and dz else
                    "polished_deepslate_slab[type=bottom]")
        out = "east" if s > 0 else "west"
        for dz in (-1, 0, 1):
            put(fx + s * 3, 0, fz + dz, f"spruce_stairs[facing={out}]")
        for dx in (-1, 0, 1):
            put(fx + dx, 0, fz + 3, "spruce_stairs[facing=south]")
        put(fx + s * 3, 0, fz + 3, "spruce_log[axis=y]")
        put(fx + s * 3, 1, fz + 3, "lantern")
    # the lodge
    z0, z1, w = z + 12, z + 18, 7
    fill(-w - 1, 0, z0 - 1, w + 1, 9, z1, "air")
    fill(-w, -1, z0, w, -1, z1, "spruce_planks")
    fill(-w - 1, -1, z0 - 1, w + 1, -1, z0 - 1, "stripped_spruce_log[axis=x]")
    fill(-w, 0, z1, w, 4, z1, "spruce_planks")
    fill(-w, 0, z1, w, 0, z1, "stone_bricks")
    for x in (-w, w):
        fill(x, 0, z0 + 2, x, 4, z1, "spruce_planks")
        fill(x, 0, z0 + 2, x, 0, z1, "stone_bricks")
        fill(x, 2, z0 + 3, x, 3, z0 + 4, "yellow_stained_glass")
        for pz in (z0, z1):
            fill(x, 0, pz, x, 4, pz, "dark_oak_log[axis=y]")
    for x in (-3, 3):
        fill(x, 0, z0, x, 4, z0, "dark_oak_log[axis=y]")
    fill(-w, 5, z0, w, 5, z0, "dark_oak_log[axis=x]")
    fill(-w, 5, z1, w, 5, z1, "dark_oak_log[axis=x]")
    for i in range(4):                                                                # roof: ridge along x, eaves 1 out
        for pz, f in ((z0 - 1 + i, "south"), (z1 + 1 - i, "north")):
            fill(-w - 1, 5 + i, pz, w + 1, 5 + i, pz, f"deepslate_tile_stairs[facing={f}]")
        for x in (-w, w):
            if i:
                fill(x, 4 + i, z0 + i, x, 4 + i, z1 - i, "spruce_planks")
    fill(-w - 1, 9, z0 + 3, w + 1, 9, z0 + 3, "deepslate_tile_slab[type=bottom]")
    fill(-w, 8, z0 + 3, w, 8, z0 + 3, "stripped_dark_oak_log[axis=x]")
    for x in (-w, w):                                                                  # side walls reach the roof
        fill(x, 5, z0 + 1, x, 5, z1 - 1, "stripped_dark_oak_log[axis=z]")
    for x in range(-w + 1, w):                                                         # garland on the beam
        if x % 3:
            put(x, 4, z0, "spruce_leaves[persistent=true]") if abs(x) != 3 else None
        elif abs(x) != 3:
            put(x, 4, z0, "lantern[hanging=true]")
    for x, y0, y1 in ((-2, 0, 4), (2, 0, 4)):                                            # fireplace in the back wall, chimney through the roof
        fill(x, y0, z1 - 1, x, y1, z1, "bricks")
    fill(-1, 2, z1 - 1, 1, 4, z1, "bricks")
    fill(-1, 0, z1, 1, 1, z1, "bricks")
    fill(-1, 5, z1 - 1, 1, 10, z1, "bricks")
    put(0, 0, z1 - 1, "campfire[lit=true]")
    for x in (-1, 1):
        put(x, 0, z1 - 1, "spruce_log[axis=z]")
        put(x, 1, z1 - 1, "bricks")
    fill(-2, 2, z1 - 2, 2, 2, z1 - 2, "dark_oak_slab[type=top]")                         # mantel
    for x, b in ((-2, "red_candle[candles=3,lit=true]"), (-1, "potted_spruce_sapling"), (1, "potted_blue_orchid"), (2, "red_candle[candles=2,lit=true]")):
        put(x, 3, z1 - 2, b)
    fill(-2, 0, z0 + 1, 2, 0, z1 - 3, "red_carpet")
    for s, f in ((-1, "west"), (1, "east")):
        for pz in (z0 + 2, z0 + 3):                                                    # sofas either side of the rug
            put(s * 4, 0, pz, f"dark_oak_stairs[facing={f}]")
        put(s * 4, 0, z0 + 4, "barrel[facing=up]")
        put(s * 4, 1, z0 + 4, "lantern")
        for h in range(3):
            fill(s * 4, h, z1 - 1, s * 6, h, z1 - 1, "bookshelf")
        put(s * 6, 0, z0 + 3, "barrel[facing=up]")
        put(s * 6, 1, z0 + 3, "potted_spruce_sapling")
        put(s * 5, 3, z1 - 1, "candle[candles=3,lit=true]")
        put(s * 4, 7, z0 + 3, "iron_chain[axis=y]")
        put(s * 4, 6, z0 + 3, "lantern[hanging=true]")
    PLACES.append(("lodge", 0, 0, z0 + 2))
    for x, pz, h in ((-13, z + 13, 11), (13, z + 14, 12), (-19, z + 7, 9), (19, z + 8, 10), (-11, z + 19, 8), (24, z + 1, 8), (-25, z + 2, 9)):
        if get(x, 1, pz) == "air":
            tree(x, pz, h)
    show("lodge_name", "text", .5, 6.05, z0 - 1.3, yaw=180, scale=1.6, width=300, text=["<#FFD9A0><b>THE LODGE</b>"])
    r, a = noise(9, 71), np.hypot(GX, GZ - z)                                              # drifts of snow on the stone round the platform
    drift = (r > .52) & (a > 14.5) & (GZ > 55) & (grid[:, -Y0, :] == 0)
    drift &= np.isin(grid[:, -1 - Y0, :], [sid(b) for b in ("calcite", "polished_diorite", "andesite", "diorite")])
    layer(drift, 0, "snow[layers=1]", "snow[layers=2]", "snow[layers=1]")


# --- leaderboards (west shore) and portals (east shore) --------------------------------------------------------
def boards():
    x = -47
    for z, key, title, col, icon in ((-8, "playtime", "TOP PLAYTIME", "<#4FC3F7>", "clock"),
                                     (4, "kills", "TOP FIGHTERS", "<#FF6E6E>", "iron_sword"),
                                     (16, "coins", "RICHEST", "<#FFD54F>", "gold_ingot")):
        fill(x - 1, -1, z - 4, x + 2, -1, z + 4, "polished_deepslate")
        fill(x, 0, z - 3, x, 8, z + 3, "spruce_planks")
        fill(x, 2, z - 2, x, 6, z + 2, "deepslate_tiles")
        for dz in (-3, 3):
            fill(x, 0, z + dz, x + 1, 8, z + dz, "dark_oak_log[axis=y]")
        for y in (1, 7):
            fill(x, y, z - 2, x, y, z + 2, "stripped_spruce_log[axis=z]")
        fill(x, 8, z - 3, x + 1, 8, z + 3, "dark_oak_log[axis=z]")
        fill(x + 1, 9, z - 4, x + 1, 9, z + 4, "dark_oak_stairs[facing=west]")
        fill(x - 1, 9, z - 4, x - 1, 9, z + 4, "dark_oak_stairs[facing=east]")
        fill(x, 9, z - 4, x, 9, z + 4, "dark_oak_planks")
        fill(x, 10, z - 3, x, 10, z + 3, "dark_oak_slab[type=bottom]")
        for dz in (-4, 4):
            put(x + 1, 8, z + dz, "lantern[hanging=true]")
        face = x + 1.02
        rows = [f"{c}<b>{n}</b> <white>%vetocore_top_{key}_{n}_name%  <#9FB7CC>%vetocore_top_{key}_{n}_value%"
                for n, c in zip(range(1, 6), ("<#FFD54F>", "<#E0E0E0>", "<#E0A070>", "<#BFD3E6>", "<#BFD3E6>"))]
        show(f"top_{key}_title", "text", face, 5.3, z + .5, yaw=EAST, scale=1.6, width=200, text=[f"{col}<b>{title}</b>", "<#7F93A8>this season"])
        show(f"top_{key}_rows", "text", face, 2.9, z + .5, yaw=EAST, scale=1.3, width=200, refresh=60, text=rows)
        show(f"top_{key}_icon", "item", x + .5, 12.2, z + .5, yaw=EAST, item=icon, scale=1.3, spin=8, bob=.12)
        PLACES.append((f"board {key}", x + 4, 0, z))
    npc("banker", -42, 0, 10, "<#FFD54F><b>BANKER</b>", ("player_command", "balance"),
        ("message", "<gold>Richest players are on the board behind me."))
    WARPS.append(("halloffame", -39, 0, 4, 90))


GATES = [  # name, z, title, subtitle, action, frame, filling, ground, glowing middle, floating block, glow
    ("nether", -8, "<#FF5252>", "THE NETHER", "A random spot in the Nether", "wait:3 tpr world_nether",
     "crying_obsidian", "red_stained_glass", ("netherrack", "crimson_nylium", "blackstone"), "shroomlight", "magma_block", "#FF5252"),
    ("wild", 4, "<#7CB342>", "THE OVERWORLD", "A random spot in the overworld", "wait:3 tpr world",
     "mossy_stone_bricks", "lime_stained_glass", ("grass_block", "moss_block", "podzol"), "verdant_froglight", "grass_block", "#7CB342"),
    ("end", 16, "<#B39DDB>", "THE END", "%vetocore_end_status%", "end",
     "end_stone_bricks", "black_stained_glass", ("end_stone", "end_stone_bricks", "purpur_block"), "pearlescent_froglight", "end_stone", "#B39DDB")]


def gates():
    """An arch per dimension with its pad in front: stand on the glowing middle for 3 seconds."""
    x, px = 53, 48
    for name, z, col, title, sub, action, frame, pane, ground, light, block, glow in GATES:
        shape(lambda a, _, c: (np.hypot(a - px, c - z) < 5.6) & ((a * 5 + c * 3) % 7 > 1), px - 6, -1, z - 5, px + 6, -1, z + 5, ground[0])
        shape(lambda a, _, c: (np.hypot(a - px, c - z) < 4.6) & ((a * 3 + c * 5) % 6 == 1), px - 6, -1, z - 5, px + 6, -1, z + 5, ground[1])
        shape(lambda a, _, c: (np.hypot(a - px, c - z) < 5.6) & ((a * 7 + c * 2) % 11 == 3), px - 6, -1, z - 5, px + 6, -1, z + 5, ground[2])
        fill(x, 0, z - 4, x + 1, 9, z + 4, "air")
        for dz in range(-4, 5):
            for y in range(0, 10):
                edge = math.hypot(dz, max(0, y - 5)) if y > 5 else abs(dz)
                if edge > 4.6:
                    continue
                rim = edge > 3.2 or abs(dz) == 4
                put(x, y, z + dz, frame if rim else pane)
                if rim:
                    put(x - 1, y, z + dz, frame)
                if not rim:
                    put(x + 1, y, z + dz, light)                            # lit from behind
        for dx, dz in ((0, 0), (1, 0), (-1, 0), (0, 1), (0, -1), (1, 1), (1, -1), (-1, 1), (-1, -1)):
            put(px + dx, -1, z + dz, light if not (dx or dz) else "polished_deepslate")
        show(f"gate_{name}_block", "block", px + .5, 1.0, z + .5, block=block, scale=1.0, spin=12, bob=.12, glow=glow)
        show(f"gate_{name}_title", "text", px + .5, 2.6, z + .5, billboard="center", scale=1.1, width=200, refresh=30 if name == "end" else 0,
             text=[f"{col}<b>{title}</b>", "<#BFD3E6>" + sub, "<gray>Stand on the light"])
        PORTALS.append((f"plinth_{name}", px - 1, 0, z - 1, px + 1, 2, z + 1, action))
        WARPS.append((name, px - 5, 0, z, -90))
        PLACES.append((f"gate {name}", px, 0, z))
    npc("end_guard", 43, 0, 19, "<#B39DDB><b>END GUARD</b>", *chatter(
        "<#B39DDB>Sealed. <gray>It opens at a live event, and not even the mayor gets in early.",
        "<#B39DDB>You look like someone who forgets their pickaxe. <gray>Come back with pearls."))


# --- houses ----------------------------------------------------------------------------------------------------
def frame_of(s, front, zc, y):
    """Local coordinates of a house on side s (-1 west, 1 east): u = blocks in from the front wall, v = along z."""
    out, back = ("east", "west") if s < 0 else ("west", "east")

    def at(u, h, v, b):
        put(front + s * u, y + h, zc + v, b.replace("{in}", back).replace("{out}", out))
    return at


def house(s, front, zc, y, roof, body="calcite", trim="dark_oak", wall=4, glass="yellow", floor="spruce_planks", door=None):
    """9 x 9 timber-frame house facing the lake, with a steep stair roof. Open to the rafters inside. door: a kind of wood or copper, or an open doorway."""
    at = frame_of(s, front, zc, y)
    pane, ridge = f"{glass}_stained_glass", roof_block(roof)
    for u in range(9):
        for v in range(-4, 5):
            at(u, -1, v, floor if 0 < u < 8 and abs(v) < 4 else "stone_bricks")
            for h in range(0, wall + 9):
                if abs(v) + max(0, h - wall) <= 5:
                    at(u, h, v, "air")
            if u in (0, 8) or abs(v) == 4:
                for h in range(wall + 1):
                    corner = u in (0, 8) and abs(v) == 4
                    beam = f"{trim}_log[axis={'z' if u in (0, 8) else 'x'}]"
                    at(u, h, v, f"{trim}_log[axis=y]" if corner else beam if h == wall else "stone_bricks" if h == 0 else body)
    for v in (-2, 2):                                                    # front and back windows
        for u in (0, 8):
            for h in (1, 2):
                at(u, h, v, pane)
    for u in (3, 5):
        for v in (-4, 4):
            for h in (1, 2):
                at(u, h, v, pane)
    for h, half in ((0, "lower"), (1, "upper")):
        at(0, h, 0, f"{door}_door[facing={{in}},half={half},hinge=left,open=false]" if door else "air")
    at(0, 2, 0, f"stripped_{trim}_log[axis=z]")
    for i in range(6):                                                     # roof, eaves 1 out
        v, h = 5 - i, wall + i
        for u in range(-1, 10):
            for sign, f in ((1, "north"), (-1, "south")):
                at(u, h, sign * v, f"{roof}_stairs[facing={f}]" if v else ridge)
        if v and i:
            for u in (0, 8):                                               # gables
                for k in range(-v + 1, v):
                    at(u, h, k, body if abs(k) < v - 1 or v == 1 else f"stripped_{trim}_log[axis=y]")
    for u in (0, 8):
        at(u, wall + 2, 0, pane)
    for v in (-1, 1):
        at(-1, 2, v, "wall_torch[facing={out}]")
    for u in range(1, 8):                                                  # ridge beam with two lanterns, above the part a tenant can change
        at(u, wall + 4, 0, f"stripped_{trim}_log[axis=x]")
    for u in (2, 6):
        at(u, wall + 3, 0, "lantern[hanging=true]")
    return at


def roof_block(roof):
    """The full block that goes with a stair: brick stairs, bricks."""
    if roof in ("dark_prismarine",):
        return roof
    if roof in ("purpur", "quartz"):
        return roof + "_block"
    return roof + ("s" if roof.endswith(("tile", "brick")) else "_planks")


def reader(s, front, zc, y):
    return lambda u, h, v: get(front + s * u, y + h, zc + v)


def shop(s, zc, key, title, col, roof, body, icon, keeper, keeper_title, actions, warp=None):
    front = s * 46
    at = house(s, front, zc, 0, roof, body)
    vault_homes.furnish(at, reader(s, front, zc, 0), vault_homes.SHOPS[key], f"shop {key}")
    npc(keeper, front + s * 5, 0, zc, keeper_title, *actions)
    for v in range(-2, 3):
        at(0, 3, v, "dark_oak_planks")                                    # sign board over the door
    yaw = EAST if s < 0 else WEST
    x = front - s * .1 + (1 if s < 0 else 0)
    show(f"sign_{key}", "text", x - s * .15, 2.95, zc + .5, yaw=yaw, scale=1.4, width=200, text=[f"{col}<b>{title}</b>"])
    show(f"icon_{key}", "item", front - s * 1.6 + .5, 6.4, zc + .5, yaw=yaw, item=icon, scale=1.2, spin=9, bob=.12)
    put(front - s * 1, 0, zc - 3, "barrel[facing=up]")
    put(front - s * 1, 0, zc + 3, "potted_spruce_sapling")
    PLACES.append((f"shop {key}", front + s * 3, 0, zc))
    if warp:
        WARPS.append((warp, front - s * 4, 0, zc, 90 if s < 0 else -90))


def shops():
    shop(-1, 25, "tavern", "THE FROZEN MUG", "<#D7A27A>", "deepslate_tile", "spruce_planks", "honey_bottle", "innkeeper",
         "<#D7A27A><b>INNKEEPER</b>", [("message", "<#D7A27A>Here you go! <gray>(It's very hot. And very pretend.)"),
                                       ("console_command", "effect give {player} minecraft:speed 30 0 true")], "tavern")
    shop(-1, 39, "bakery", "BAKERY", "<#FFCC80>", "warped", "calcite", "bread", "baker", "<#FFCC80><b>BAKER</b>", chatter(
        "<#FFCC80>Fresh out of the oven! <gray>Everything here freezes in four minutes.",
        "<#FFCC80>The mayor has bought eleven cakes this week. <gray>Eleven."))
    shop(-1, -23, "library", "LIBRARY", "<#B39DDB>", "dark_prismarine", "calcite", "enchanted_book", "librarian",
         "<#B39DDB><b>LIBRARIAN</b>", [("player_command", "guide"), ("message", "<#B39DDB>Everything about the server is in this book.")], "library")
    shop(-1, -37, "post", "POST OFFICE", "<#FF8A80>", "prismarine_brick", "spruce_planks", "writable_book", "postie",
         "<#FF8A80><b>POSTIE</b>", [("message", "<white>Post your ideas in <#4FC3F7>#suggestions</#4FC3F7> on Discord: <u>vetosmp.net/discord</u>")])
    shop(1, 25, "crates", "CRATE VAULT", "<#FFD54F>", "deepslate_tile", "polished_deepslate", "tripwire_hook", "keykeeper",
         "<#FFD54F><b>KEYKEEPER</b>", [("player_command", "crates")])
    shop(1, 39, "smithy", "BLACKSMITH", "<#FF8A65>", "dark_prismarine", "stone_bricks", "iron_pickaxe", "blacksmith",
         "<#FF8A65><b>BLACKSMITH</b>", chatter("<#FF8A65>Bring your own iron. <gray>And your own pickaxe. Actually, bring everything.",
                                              "<#FF8A65>A netherite sword? <gray>In this economy?"))
    shop(1, -23, "fish", "FISHMONGER", "<#4FC3F7>", "prismarine_brick", "calcite", "cod", "fishmonger",
         "<#4FC3F7><b>FISHMONGER</b>", chatter("<#4FC3F7>Caught this morning. <gray>Which morning is a private matter.",
                                              "<#4FC3F7>Ask the fisher on the lake about the big one."))
    shop(1, -37, "tailor", "TAILOR", "<#F48FB1>", "warped", "spruce_planks", "leather_chestplate", "tailor",
         "<#F48FB1><b>TAILOR</b>", [("player_command", "cosmetics")])


LEVEL1, LEVEL2 = 18, 33
ROW1, ROW2 = (-30, -12, 8, 28, 46), (-22, 0, 22)


HOUSE_BOX = (-70, -1, -46, 70, 46, 54)                        # shops and wall houses
HOUSES = {}                                                  # id -> what spawn/vault-homes.yml says about it


def home(s, front, z, y):
    """The next rentable house: each has its own look in vault_homes.py."""
    n = len(HOUSES)
    key, look = f"{'west' if s < 0 else 'east'}-{n % 8 + 1}", vault_homes.HOMES[n]
    at = house(s, front, z, y, look["roof"], look["body"], look["trim"], glass=look["glass"], floor=look["floor"], door=look["door"])
    read = reader(s, front, z, y)
    vault_homes.furnish(at, read, look, look["name"])
    for u, h, v, block in look["yard"]:
        if read(u, h, v) != "air" and not (abs(v) == 5 and h == 4):                 # a chimney goes through the eaves
            vault_homes.CLASHES.append(f"{look['name']} yard: {block} on top of {read(u, h, v)} at u {u}, h {h}, v {v}")
        at(u, h, v, block)

    def spot(u, h, v):
        return front + s * u - SPAWN[0], y + h, z + v - SPAWN[1]
    a, c = spot(1, 0, -3), spot(7, 5, 3)
    HOUSES[key] = dict(name=look["name"], feature=look["feature"], tier="low" if y == LEVEL1 else "high", min=[min(p) for p in zip(a, c)],
                       max=[max(p) for p in zip(a, c)], door=spot(0, 0, 0), sign=spot(-1, 1, 1), spawn=spot(1, 0, 0), yaw=90 if s < 0 else -90)
    PLACES.append((f"{key} {look['name']}", front + s, y, z))
    if any("ladder" in p for p in map(str, look["plan"])) or "#" in str(look["plan"]):
        PLACES.append((f"{key} upstairs", front + s * 6, y + 5, z))


def ledges():
    for s in (-1, 1):
        for y, near, zs in ((LEVEL1, 54, ROW1), (LEVEL2, 46, ROW2)):
            for z in zs:
                x0, x1 = s * near, s * (near + 12)
                fill(x0, y, z - 7, x1, y + 12, z + 7, "air")
                fill(x0, y - 1, z - 7, x1, y - 1, z + 7, "spruce_planks")
                fill(x0, y - 2, z - 7, x0, y - 2, z + 7, "stripped_spruce_log[axis=z]")
                for c in (-6, 0, 6):                                        # brackets back into the ice
                    for q in range(4):
                        fill(s * (near + 1 + q), y - 2 - q, z + c, s * (near + 13), y - 2 - q, z + c, "spruce_log[axis=x]")
                for c in range(-7, 8):
                    put(x0, y, z + c, "spruce_fence[north=true,south=true]")
                for e in (-7, 7):
                    for u in range(0, 13):
                        put(s * (near + u), y, z + e, "spruce_fence[east=true,west=true]")
                home(s, s * (near + 4), z, y)
                put(x0, y + 1, z, "lantern")
                for u in range(near + 13, 91):                                 # ice shelf from the deck back to the glacier: no gap behind the house
                    for c in range(-7, 8):
                        for d in (1, 2, 3):
                            if get(s * u, y - d, z + c) == "air":
                                put(s * u, y - d, z + c, "snow_block" if d == 1 else "packed_ice")
            for a, b in zip(zs, zs[1:]):                                    # sagging bridges between ledges
                z0, z1 = a + 7, b - 7
                bx = s * (near + 2)
                fill(bx - 1, y, z0, bx + 1, y + 3, z1, "air")
                span = z1 - z0
                for z in range(z0 + 1, z1):
                    half = min(round(4 * math.sin(math.pi * (z - z0) / span) * min(1, span / 8)), 2 * min(z - z0, z1 - z))
                    top = y - half / 2                                       # walking height, in half blocks
                    b = math.floor(top - .5 + 1e-6)
                    fill(bx - 1, b, z, bx + 1, b, z, "spruce_slab[type=%s]" % ("top" if top == b + 1 else "bottom"))
                    for side in (-2, 2):
                        put(bx + side, b, z, "spruce_planks")
                        put(bx + side, b + 1, z, "spruce_fence[north=true,south=true]")
        # stairs: shore -> level 1 at the north end, level 1 -> level 2 near the south end
        for i in range(LEVEL1):
            z = -55 + i
            fill(s * 56, i, z, s * 58, i + 4, z, "air")
            fill(s * 56, i, z, s * 58, i, z, "spruce_stairs[facing=south]")
            fill(s * 56, max(-1, i - 1), z, s * 58, max(-1, i - 1), z, "spruce_planks")
            for x in (55, 59):
                put(s * x, i, z, "stripped_spruce_log[axis=z]")
                put(s * x, i + 1, z, "spruce_fence")
            if i % 6 == 3:
                put(s * 55, i + 2, z, "lantern")
        fill(s * 56, 0, -58, s * 58, 3, -56, "air")
        fill(s * 46, -1, -60, s * 58, -1, -56, "stone_bricks")
        fill(s * 46, 0, -60, s * 58, 3, -56, "air")
        fill(s * 56, LEVEL1, -37, s * 58, LEVEL1 + 3, -36, "air")
        fill(s * 56, LEVEL1 - 1, -37, s * 58, LEVEL1 - 1, -37, "spruce_planks")
        for i in range(LEVEL2 - LEVEL1):
            z, y = 44 - i, LEVEL1 + i
            fill(s * 55, y, z, s * 56, y + 4, z, "air")
            fill(s * 55, y, z, s * 56, y, z, "spruce_stairs[facing=north]")
            put(s * 55, y - 1, z, "spruce_planks") if i else None
            put(s * 56, y - 1, z, "spruce_planks") if i else None
            for x in (54, 57):                                                 # rails, where there's room for one
                if i > (0 if x == 54 else 2) and get(s * x, y, z) == "air":
                    put(s * x, y, z, "stripped_spruce_log[axis=z]")
                    if get(s * x, y + 1, z) == "air":
                        put(s * x, y + 1, z, "spruce_fence")
        fill(s * 55, LEVEL2, 29, s * 56, LEVEL2 + 3, 29, "air")
        fill(s * 55, LEVEL1, 45, s * 57, LEVEL1 + 2, 46, "air")
        holo(f"stairs_{'west' if s < 0 else 'east'}", s * 57 + .5, 4, -57.5, ["<#D7A27A><b>WALL HOUSES</b>", "<gray>Up the stairs"], 32)


# --- the Capitol: the building itself is in vault_capitol.py ---
def clock():
    """The Capitol clock: a frosted glass dial lit from behind, gold rim, twelve numerals, and hands on Amman time."""
    cy, z = 47, ZF + 6
    dial = lambda r: lambda a, q, _: np.hypot(a, q - cy) < r  # noqa: E731
    shape(dial(5.4), -6, 42, z - 1, 6, 53, z, "gold_block")
    shape(dial(4.4), -5, 42, z - 1, 5, 52, z - 1, "sea_lantern")
    shape(dial(4.4), -5, 42, z, 5, 52, z, "white_stained_glass")
    for x in (-1, 0, 1):                                                         # keystone on top, scrolls at the sides
        put(x, 53, z, "quartz_slab[type=bottom]" if x else "chiseled_quartz_block")
    for s, f in ((-1, "east"), (1, "west")):
        fill(s * 6, 42, z, s * 7, 43, z, "smooth_quartz")
        put(s * 6, 44, z, f"smooth_quartz_stairs[facing={f}]")
        put(s * 8, 42, z, f"smooth_quartz_stairs[facing={f}]")
    front = z + 1.02
    for i, numeral in enumerate(("XII", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X", "XI")):
        a = math.radians(i * 30)
        size = 3.6 if i % 3 == 0 else 2.4
        show(f"clock_{i or 12}", "text", .5 + 3.55 * math.sin(a), cy + .5 + 3.55 * math.cos(a) - size * .125, front, scale=size, width=100,
             shadow=False, text=[f"<#0B2A4A><b>{numeral}</b>"])
    show("clock_hour", "block", .5, cy + .5, z + 1.1, block="polished_blackstone", hand="hour", hand_size=(.42, 2.1))
    show("clock_minute", "block", .5, cy + .5, z + 1.2, block="blue_concrete", hand="minute", hand_size=(.26, 3.3))
    show("clock_pin", "block", .5, cy + .2, z + 1.2, block="gold_block", scale=.6)


# --- life on the lake, crystals on the walls, lights on chains -------------------------------------------------------
def lake_life():
    disc(-28, -14, 3.1, -1, "snow[layers=2]", 1.6)                                    # an ice fishing hole, snow shovelled round it
    disc(-28, -14, 1.4, -2, "water")
    disc(-28, -14, 1.4, -3, "blue_ice")
    put(-25, -1, -14, "spruce_stairs[facing=east]")
    put(-25, -1, -12, "barrel[facing=up]")
    put(-25, 0, -12, "lantern")
    npc("fisher", -26, -1, -16, "<#4FC3F7><b>ICE FISHER</b>", *chatter(
        "<#4FC3F7>Shh. <gray>You'll wake the big one.", "<#4FC3F7>Eleven years I've been sitting here. <gray>Caught a boot.",
        "<#4FC3F7>That light under the ice? <gray>I don't ask. It doesn't ask."))
    npc("miner", 35, 0, 56, "<#FFA24C><b>LOST MINER</b>", ("player_command", "presents"),
        ("message", "<#FFA24C>I came down here for diamonds and found presents. <gray>14 of them."))
    for x, z in ((37, 58), (36, 58)):
        put(x, 0, z, "raw_iron_block")
    put(37, 0, 57, "coal_block")


def crate_court():
    """A round island on the lake with the crates on it (was the snowball fight). Click one: a key opens it, no key shows the prizes."""
    cx, cz, r = 27, 27, 8
    road(12, cz, cx - r, cz, 1)
    road(cx + r, cz, 44, cz, 1)
    for y in (-4, -3, -2):
        disc(cx, cz, r + 1, y, "stone_bricks")
    disc(cx, cz, r, -1, "polished_deepslate")
    disc(cx, cz, r - 1, -1, "calcite")
    disc(cx, cz, 3.6, -1, "gold_block", 2.6)
    disc(cx, cz, 1.3, -1, "polished_diorite")
    put(cx, -1, cz, "sea_lantern")
    for s in (-1, 1):                                                                 # crystals behind the crates, leaning out
        crystal(cx + s * 6, 0, cz + 4, (s * .4, 1, .3), 9, 1.7, core="amethyst_block" if s < 0 else "sea_lantern")
        lamp(cx + s * 5, cz - 5, h=5)
    fill(cx - 2, 0, cz + 5, cx + 2, 3, cz + 5, "spruce_planks")                         # how-to board at the back
    for x in (cx - 3, cx + 3):
        fill(x, 0, cz + 5, x, 4, cz + 5, "dark_oak_log[axis=y]")
    fill(cx - 3, 4, cz + 5, cx + 3, 4, cz + 5, "dark_oak_log[axis=x]")
    fill(cx - 4, 5, cz + 5, cx + 4, 5, cz + 5, "deepslate_tile_slab[type=bottom]")
    show("crate_help", "text", cx + .5, .3, cz + 4.95, yaw=180, scale=1.5, width=130, shadow=False, text=[
        "<#FFD54F><b>GET A KEY</b>", "<white>/vote or events", "<white>or find all presents", "", "<#FFD54F><b>CLICK A CRATE</b>", "<white>No key? See the prizes"])
    show("crate_sign", "text", cx + .5, 1.6, cz + 6.05, yaw=0, scale=2.6, width=200, text=["<#FFD54F><b>CRATES</b>"])
    for s, key, block, col, title, sub in ((-1, "vote", "chest[facing=north]", "<#4FC3F7>", "VOTE CRATE", "Keys from /vote"),
                                           (1, "event", "ender_chest[facing=north]", "<#B39DDB>", "EVENT CRATE", "Keys from Saturday events")):
        x, z = cx + s * 4, cz + 1
        for dx in (-1, 0, 1):
            for dz in (-1, 0, 1):
                put(x + dx, 0, z + dz, "polished_deepslate_stairs[facing=%s]" % ({(0, -1): "south", (0, 1): "north", (-1, 0): "east", (1, 0): "west"}[(dx, dz)])
                    if (dx == 0) != (dz == 0) else "polished_deepslate_slab[type=bottom]" if dx else "gold_block" if key == "vote" else "amethyst_block")
        put(x, 1, z, block)
        show(f"crate_{key}_title", "text", x + .5, 3.1, z + .5, billboard="center", scale=1.1, width=200, view_exact=40,
             text=[f"{col}<b>{title}</b>", f"<#BFD3E6>{sub}", "<gray>Click to open"])
        show(f"crate_{key}_key", "item", x + .5, 2.35, z + .5, item="tripwire_hook", scale=.8, spin=5, bob=.1)
        show(f"crate_{key}_click", "click", x + .5, .95, z + .5, size=(1.3, 1.3), command=f"crates open {key}")
        PLACES.append((f"crate {key}", x, 0, z - 2))
    WARPS.append(("crates", cx, 0, cz - 4, 0))


def walls():
    for x, z, d, ln, r, core in ((-46, 53, (.7, 1, -.3), 18, 3.4, "sea_lantern"), (-51, 56, (1, .6, -.5), 13, 2.6, "amethyst_block"),
                                 (46, 57, (-.4, 1, -.4), 19, 3.4, "amethyst_block"), (52, 56, (-1, .5, -.2), 12, 2.4, "sea_lantern"),
                                 (-40, -53, (.4, 1, .4), 20, 3.2, "sea_lantern"), (40, -53, (-.4, 1, .4), 22, 3.4, "amethyst_block")):
        crystal(x, 0, z, d, ln, r, core)
    busy = np.zeros((NX, NZ), bool)
    busy |= np.hypot(GX, GZ - 4) < 20
    busy |= (abs(GX) < 36) & (GZ < -58)
    busy |= abs(GX) > 43                                                              # ledges and stairs
    solid = grid != 0
    up = solid[:, 24 - Y0:, :]
    ceil = np.where(up.any(1), up.argmax(1) + 24, 0)
    spots = np.argwhere(~solid[:, 24 - Y0, :] & (ceil > 34) & ~busy)
    order = rng.permutation(len(spots))
    for n, q in enumerate(order[:190]):                                                # icicles
        x, z = spots[q] + (X0, Z0)
        top, ln = int(ceil[spots[q][0], spots[q][1]]), int(rng.integers(5, 17))
        for j in range(ln):
            r = ln / 7 * (1 - j / ln)
            shape(lambda a, _, c: np.hypot(a - x, c - z) <= r, x - 3, top - j, z - 3, x + 3, top - j, z + 3, "packed_ice" if n % 3 else "blue_ice")
        if n % 3 == 0:
            put(x, top - ln, z, "pointed_dripstone[thickness=tip,vertical_direction=down]")
    for n, q in enumerate(order[190:330]):                                             # lanterns on chains
        x, z = spots[q] + (X0, Z0)
        top, ln = int(ceil[spots[q][0], spots[q][1]]), int(rng.integers(8, 28))
        y = top - ln
        if y > 14 and not grid[x - X0, y - Y0 - 1:top - Y0 - 1, z - Z0].any():
            fill(x, y + 1, z, x, top, z, "iron_chain[axis=y]")
            put(x, y, z, "shroomlight" if n % 4 == 0 else "lantern[hanging=true]")


def presents():
    """Twelve more, somewhere a curious player gets to on foot (the test checks)."""
    for x, y, z, c in ((-59, LEVEL1, -4, "red"), (65, LEVEL1, 34, "lime"), (-57, LEVEL2, 28, "light_blue"), (57, LEVEL2, -28, "purple"),
                       (0, 2, 4, "white"), (-53, 0, 41, "orange"), (53, 0, -21, "light_blue"), (-32, -1, -30, "red"), (-29, vault_capitol.F2, vault_capitol.ZF - 3, "yellow"),
                       (30, vault_capitol.F3, vault_capitol.ZF - 21, "red"), (30, 25, vault_capitol.ZF + 1, "white"), (12, 0, SPAWN[1], "lime")):
        present(x, y, z, c)
    for i, (x, y, z) in enumerate(PRESENTS):
        PLACES.append((f"present {i + 1}", x, y, z))


# --- fences and bars ---------------------------------------------------------------------------------------------------
def is_full(b):
    return b not in ("air", "water") and not any(k in b for k in OPEN if k != "glass") and not b.startswith(("light", "potted", "candle", "end_rod"))


def join_fences():
    """Joins every fence and bar to what is next to it, the way the game does when you place one. A rail that climbs gets a second
    fence at each step, so it never breaks up into loose posts."""
    kind = np.array([1 if s.partition("[")[0].endswith("_fence") else 2 if s.startswith("minecraft:iron_bars") else 0 for s in STATES])
    def fences():
        return kind[grid] == 1
    f = fences()
    air = np.array([s[10:] == "air" for s in STATES])[grid]
    lamp_ = np.array([s == "minecraft:lantern" for s in STATES])[grid]
    for i, j, k in np.argwhere(f[1:-1, :-3, 1:-1]) + (1, 0, 1):
        beside = [(i + 1, k), (i - 1, k), (i, k + 1), (i, k - 1)]
        if f[i, j + 1, k] or not any(f[a, j + 1, c] and not f[a, j, c] for a, c in beside):
            continue
        if air[i, j + 1, k]:
            grid[i, j + 1, k] = grid[i, j, k]
        elif lamp_[i, j + 1, k] and air[i, j + 2, k]:
            grid[i, j + 2, k], grid[i, j + 1, k] = grid[i, j + 1, k], grid[i, j, k]
    f = fences()
    full = np.array([is_full(s[10:]) for s in STATES])[grid]
    bars = np.array([s.startswith("minecraft:iron_bars") for s in STATES])[grid]
    for i, j, k in np.argwhere(f | bars):
        name, same = STATES[grid[i, j, k]].partition("[")[0], f if f[i, j, k] else bars
        sides = [d for d, a, c in (("east", 1, 0), ("north", 0, -1), ("south", 0, 1), ("west", -1, 0))
                 if 0 <= i + a < NX and 0 <= k + c < NZ and (same[i + a, j, k + c] or full[i + a, j, k + c])]
        grid[i, j, k] = sid(name + ("[" + ",".join(d + "=true" for d in sides) + "]" if sides else ""))


# --- light ------------------------------------------------------------------------------------------------------------
GLOW = {"sea_lantern": 15, "shroomlight": 15, "lantern": 15, "soul_lantern": 10, "campfire": 15, "soul_campfire": 10, "torch": 14, "froglight": 15,
        "lava_cauldron": 15, "ender_chest": 7, "crying_obsidian": 10, "enchanting_table": 7, "amethyst_cluster": 5, "magma_block": 3}
OPEN = ("air", "carpet", "snow[", "leaves", "torch", "lantern", "candle", "light[", "pressure_plate", "amethyst_cluster", "ladder", "sapling", "orchid",
        "chain", "fence", "slab", "stairs", "glass", "trapdoor", "iron_bars", "campfire", "bed[", "water", "lectern", "pointed_dripstone", "bell",
        "anvil", "grindstone", "_door[", "banner", "leaves", "azalea", "brewing_stand", "_wall", "seagrass", "poppy", "cornflower", "allium", "tulip", "fungus", "cake", "chest[", "cauldron", "enchanting")


def glow_of(b):
    if b.startswith("light["):
        return int(re.search(r"level=(\d+)", b)[1])
    if "candle[" in b:
        return 3 * int(re.search(r"candles=(\d)", b)[1]) if "lit=true" in b else 0
    if "lit=true" in b and "furnace" in b or b.startswith("smoker"):
        return 13
    return next((v for k, v in sorted(GLOW.items(), key=lambda kv: -len(kv[0])) if k in b), 0)


def see_through(b):
    return b == "air" or any(k in b for k in OPEN)


def light_map():
    glow = np.array([glow_of(s[10:]) for s in STATES], dtype=np.uint8)[grid]
    clear = np.array([see_through(s[10:]) for s in STATES])[grid]
    lit = glow.copy()
    for level in range(15, 1, -1):
        at = lit == level
        near = np.zeros_like(at)
        near[1:] |= at[:-1]
        near[:-1] |= at[1:]
        near[:, 1:] |= at[:, :-1]
        near[:, :-1] |= at[:, 1:]
        near[:, :, 1:] |= at[:, :, :-1]
        near[:, :, :-1] |= at[:, :, 1:]
        near &= clear & (lit < level - 1)
        lit[near] = level - 1
    return lit


def add_light():
    """Invisible light blocks: a soft glow through the whole cave, then extra ones wherever a floor is still dark."""
    for x in range(X0 + 6, X1 - 3, 6):
        for y in range(5, 68, 6):
            for z in range(Z0 + 6, Z1 - 3, 6):
                if get(x, y, z) == "air":
                    put(x, y, z, f"light[level={11 if y < 20 else 10}]")
    for _ in range(6):                                                                # stairs and slabs too: every spot you can stand on
        lit = light_map()
        dark = sorted(p for p in walk() if lit[p] < 8)
        if not dark:
            break
        taken = set()
        for i, j, k in dark:
            cell = (i // 5, j // 4, k // 5)
            up = next((d for d in (1, 0, 2) if grid[i, j + d, k] == 0), None)
            if cell not in taken and up is not None:
                taken.add(cell)
                grid[i, j + up, k] = sid("light[level=12]")


# --- tests -------------------------------------------------------------------------------------------------------------
WALK_IN = ("_door[", "banner", "fungus", "poppy", "cornflower", "allium", "tulip", "carpet", "snow[", "torch", "light[", "candle", "pressure_plate", "ladder",
           "lantern", "sapling", "orchid", "amethyst_cluster", "chain")


def walk_in(b):
    return b == "air" or any(k in b for k in WALK_IN) and not b.startswith(("sea_lantern", "candle_cake", "potted"))


def height(b):
    """How high a block's top is, for stepping on it. Fences and walls can't be stepped on."""
    if walk_in(b) or b.startswith("water"):
        return None
    if "fence" in b or "_wall" in b or "iron_bars" in b:
        return 1.5
    return .5 if "slab[type=bottom" in b else 1


def walk():
    """Every spot a player can walk to from the spawn point (steps and jumps up to 1, drops of 1, ladders)."""
    free = np.array([walk_in(s[10:]) or "slab[type=bottom" in s for s in STATES])[grid]
    room = np.array([walk_in(s[10:]) for s in STATES])[grid]
    stand = np.array([height(s[10:]) in (.5, 1) for s in STATES])[grid]
    ladder = np.array(["ladder" in s for s in STATES])[grid]
    ok = np.zeros_like(free)
    ok[:, 1:-1] = free[:, 1:-1] & room[:, 2:] & (stand[:, :-2] | ladder[:, 1:-1])
    slab = np.array(["slab[type=bottom" in s for s in STATES])[grid]
    ok |= slab & np.roll(room, -1, 1)
    start = (SPAWN[0] - X0, -Y0, SPAWN[1] - Z0)
    seen, todo = {start}, deque([start])
    while todo:
        x, y, z = todo.popleft()
        steps = [(x + dx, y + dy, z + dz) for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)) for dy in (0, 1, -1, -2)]
        if ladder[x, y, z] or ladder[x, y - 1, z]:
            steps += [(x, y + 1, z), (x, y - 1, z)]
        for n in steps:
            if n in seen or not (0 <= n[0] < NX and 1 <= n[1] < NY - 2 and 0 <= n[2] < NZ) or not ok[n]:
                continue
            if n[1] > y and (n[0], n[2]) != (x, z) and not room[x, y + 2, z]:
                continue
            if n[1] < y and not (room[n[0], y, n[2]] and room[n[0], y + 1, n[2]]):
                continue
            seen.add(n)
            todo.append(n)
    return seen


def furniture(seen):
    """The Capitol, the shops and the wall houses: nothing broken, nothing overlapping, no window or doorway blocked."""
    me = sys.modules[__name__]
    out = vault_capitol.CLASHES + vault_homes.CLASHES + vault_shapes.broken(me, vault_capitol.BOX) + vault_capitol.check(seen)
    for key, h in HOUSES.items():
        s, (dx, dy, dz) = -1 if h["yaw"] == 90 else 1, h["door"]
        front, z = dx + SPAWN[0], dz + SPAWN[1]
        box = sorted((front - s * 4, front + s * 9))
        out += [f"{key} ({h['name']}): {p}" for p in vault_shapes.broken(me, (box[0], dy - 1, z - 7, box[1], dy + 10, z + 7))]
        read = reader(s, front, z, dy)
        for u in range(9):                                                             # empty the room in your head: is the shell still closed?
            for v in range(-4, 5):
                for y in range(-1, 6):
                    if (u in (0, 8) or abs(v) == 4 or y == -1) and read(u, y, v) == "air":
                        out.append(f"{key}: hole in the shell at u {u}, h {y}, v {v}")
        for u, y, v in [(1, y, v) for y in (1, 2) for v in (-2, 2)] + [(7, y, v) for y in (1, 2) for v in (-2, 2)] + [
                (u, y, v) for u in (3, 5) for y in (1, 2) for v in (-3, 3)]:
            if not see_through(read(u, y, v)):
                out.append(f"{key}: {read(u, y, v)} blocks a window at u {u}, h {y}, v {v}")
        for v in range(-2, 3):
            for y in (3, 4):
                if read(-1, y, v) != "air" and not read(-1, y, v).startswith("light["):
                    out.append(f"{key}: the rent board has no room, {read(-1, y, v)}")
    for text in (SHOW, HOLOS):
        for name, *rest in text:
            x, y, z = rest[1:4] if text is SHOW else rest[:3]
            if vault_shapes.full(get(math.floor(x), math.floor(y + .1), math.floor(z))):
                out.append(f"{name} hangs inside {get(math.floor(x), math.floor(y + .1), math.floor(z))}")
    return out


def check():
    seen, problems = walk(), []
    lit = light_map()
    for name, x, y, z in PLACES:
        near = 2 if name.startswith(("npc", "present")) else 1
        if not any((x + a - X0, y + b - Y0, z + c - Z0) in seen for a in range(-near, near + 1) for b in (-1, 0, 1) for c in range(-near, near + 1)):
            problems.append(f"can't walk to: {name} ({x}, {y}, {z})")
    for name, x, y, z, *_ in NPCS:
        a, b, c = math.floor(x), math.floor(y), math.floor(z)
        if not (walk_in(get(a, b, c)) and walk_in(get(a, b + 1, c))) or height(get(a, b - 1, c)) is None:
            problems.append(f"no room for npc {name}: {get(a, b - 1, c)}, {get(a, b, c)}, {get(a, b + 1, c)}")
        if not (HERE / "skins" / _[1]).exists():
            problems.append(f"no skin {_[1]}")
    for name, x, y, z, yaw in WARPS:
        if (x - X0, y - Y0, z - Z0) not in seen:
            problems.append(f"warp {name} is not a clear spot")
    dark = [p for p in seen if lit[p] < 8]
    if dark:
        problems.append(f"{len(dark)} walkable spots darker than 8, first at {[int(v) + o for v, o in zip(dark[0], (X0, Y0, Z0))]}")
    if len(PRESENTS) != 14:
        problems.append(f"{len(PRESENTS)} presents, the NPCs say 14")
    problems += furniture(seen)
    print(f"walk test: {len(seen)} spots reached, {len(PLACES)} places and {len(NPCS)} NPCs checked, darkest spot {min(lit[p] for p in seen)}")
    return problems


# --- writers --------------------------------------------------------------------------------------------------------------
def rel(v, axis):
    off = round(v - {"x": SPAWN[0], "y": 0, "z": SPAWN[1]}[axis], 2)
    off = int(off) if off == int(off) else off
    return f"%{axis}{'+' if off >= 0 else ''}{off}%"


def dh(text):
    """DecentHolograms wants & codes, not MiniMessage names."""
    for a, b in (("<gray>", "&7"), ("<white>", "&f"), ("<b>", "&l"), ("</b>", "")):
        text = text.replace(a, b)
    return text


# Mayor's Square NPCs and holograms that have no place here: removed if this server had that hub first.
OLD_NPCS = ["guide_santa", "crate_elf", "cocoa", "snowball_elf", "snowball_kid", "toboggan_elf", "caroler_1", "caroler_2", "caroler_3"]
OLD_HOLOS = ["egg_elves", "egg_clock", "egg_mistletoe", "egg_codex", "egg_room4", "egg_hatch", "egg_hottub", "egg_sleigh", "egg_portal", "rink",
             "slide", "arena", "mailbox", "gate", "carolers", "hint_guide_santa", "snowballs"]


def write_commands(path):
    out = ["# Frost Vault hub setup. Written by spawn/build_frost_vault.py, do not edit by hand.",
           "# Run with /vetosetup hub <x y z of the spawn point>. Safe to run again: '✖ remove' lines the first time are normal.", "",
           "# --- WorldGuard spawn region (you make the selection, so these run as you) ---",
           f"player: //pos1 {rel(X0, 'x')},{rel(Y0, 'y')},{rel(Z0, 'z')}", f"player: //pos2 {rel(X1, 'x')},{rel(Y1 + 3, 'y')},{rel(Z1, 'z')}",
           "player: /rg define spawn", "player: /rg redefine spawn", "player: //sel"]
    for flag in ("pvp", "mob-spawning", "item-drop", "ice-melt", "snow-melt", "ice-form", "snow-fall", "leaf-decay", "water-flow", "lava-flow",
                 "fire-spread", "creeper-explosion", "other-explosion", "vehicle-place", "fall-damage"):
        out.append(f"rg flag -w %world% spawn {flag} deny")
    out += ["rg flag -w %world% spawn time-lock 18000", "rg flag -w %world% spawn weather-lock clear",
            # VetoCore draws the welcome now (hub/SpawnWelcome). No value = take WorldGuard's plain one away.
            "rg flag -w %world% spawn greeting-title", "", "# --- Warps and spawn ---"]
    for name, x, y, z, yaw in WARPS:
        out += [f"player: /tp @s {rel(x + .5, 'x')} {rel(y, 'y')} {rel(z + .5, 'z')} {yaw} 0", f"player: /setwarp {name}"]
    out += [f"player: /tp @s {rel(SPAWN[0] + .5, 'x')} {rel(0, 'y')} {rel(SPAWN[1] + .5, 'z')} 180 0", "player: /setspawn",
            f"setworldspawn {rel(SPAWN[0], 'x')} {rel(0, 'y')} {rel(SPAWN[1], 'z')}", "", "# --- NPCs (FancyNpcs) ---"]
    out += [f"npc remove {n}" for n in OLD_NPCS]
    for name, x, y, z, title, skin, actions in NPCS:
        out += [f"npc remove {name}", f"npc create {name} --location {rel(x, 'x')} {rel(y, 'y')} {rel(z, 'z')} --world %world%",
                f"npc displayname {name} {title}", f"npc turn_to_player {name} true", f"npc skin {name} {skin}"]
        out += [f"npc action {name} any_click add {kind} {value}".rstrip() for kind, value in actions]
    out += ["", "# --- Holograms (DecentHolograms) ---"] + [f"dh h delete {h}" for h in OLD_HOLOS]
    for name, x, y, z, lines, view in HOLOS:
        out += [f"dh h delete {name}", f"dh h create {name} -l:%world%:{rel(x, 'x')}:{rel(y, 'y')}:{rel(z, 'z')} {dh(lines[0])}"]
        out += [f"dh lines add {name} 1 {dh(line)}" for line in lines[1:]] + [f"dh h setdisplayrange {name} {view}"]
    out += ["", "# --- Portals (VetoCore /hubportal) ---", "hubportal clear"]
    out += [f"hubportal add {n} %world% {rel(a, 'x')} {rel(b, 'y')} {rel(c, 'z')} {rel(d, 'x')} {rel(e, 'y')} {rel(f, 'z')} {action}"
            for n, a, b, c, d, e, f, action in PORTALS]
    out += ["", "# --- Hidden presents (/presents) ---", "presents clear"]
    out += [f"presents add %world% {rel(x, 'x')} {rel(y, 'y')} {rel(z, 'z')}" for x, y, z in PRESENTS]
    out += ["", "# --- AFK lounge (/nicelist) ---", "nicelist zone clear"]
    out += [f"nicelist zone add %world% {rel(a, 'x')} {rel(b, 'y')} {rel(c, 'z')} {rel(d, 'x')} {rel(e, 'y')} {rel(f, 'z')}" for a, b, c, d, e, f in AFK]
    path.write_text("\n".join(out) + "\n", encoding="utf-8")


def write_showcase(path):
    def num(v):
        v = round(v, 3)
        return int(v) if v == int(v) else v
    out = ["# VetoCore displays in the Frost Vault. Written by spawn/build_frost_vault.py, do not edit by hand.",
           "# at: [x, y, z] from hub.center (the spawn point). Format: core/.../showcase/ShowcaseSpec.java", "displays:"]
    for name, kind, x, y, z, o in SHOW:
        out += [f"  {name}:", f"    type: {kind}", f"    at: [{num(x - SPAWN[0])}, {num(y)}, {num(z - SPAWN[1])}]"]
        if kind == "click":
            out += [f"    size: [{o['size'][0]}, {o['size'][1]}]", f"    command: {o['command']}"]
            continue
        out.append(f"    yaw: {o.get('yaw', SOUTH)}")
        if kind == "text":
            out.append("    text:")
            out += ['      - "' + t.replace("\\", "\\\\").replace('"', '\\"') + '"' for t in o["text"]]
            out += [f"    line-width: {o['width']}", f"    shadow: {str(o.get('shadow', True)).lower()}", f'    background: "{o.get("background", "#00000000")}"',
                    f"    refresh: {o.get('refresh', 0)}"]
            if "billboard" in o:
                out.append(f"    billboard: {o['billboard']}")
        else:
            out += [f"    {kind}: {o[kind]}", f"    spin: {o.get('spin', 0)}", f"    bob: {o.get('bob', 0)}"]
            if "glow" in o:
                out.append(f"    glow: \"{o['glow']}\"")
            if "hand" in o:
                out += [f"    hand: {o['hand']}", f"    hand-size: [{o['hand_size'][0]}, {o['hand_size'][1]}]", "    zone: Asia/Amman"]
        out += [f"    scale: {o.get('scale', 1.0)}", "    brightness: 15", f"    view: {o.get('view_exact', 96)}"]
    path.write_text("\n".join(out) + "\n", encoding="utf-8")


def nbt(tid, name, payload):
    n = name.encode()
    return bytes([tid]) + struct.pack(">H", len(n)) + n + payload


def write_schem(path, box=None, states=None, offset=(X0 - SPAWN[0], Y0, Z0 - SPAWN[1])):
    """offset: where the box's lowest corner goes, counted from the spawn point."""
    box, states = grid if box is None else box, STATES if states is None else states
    (w, h, d) = box.shape
    used, idx = np.unique(box.transpose(1, 2, 0).ravel(), return_inverse=True)      # y, z, x order
    data = bytearray()
    if len(used) < 128:
        data += idx.astype(np.uint8).tobytes()
    else:                                                                            # varints: 1 byte under 128, else 2
        two = np.stack([np.where(idx < 128, idx, idx & 127 | 128), idx >> 7], 1).astype(np.uint8)
        data += two[np.stack([np.ones(len(idx), bool), idx >= 128], 1)].tobytes()
    integer = lambda n, v: nbt(3, n, struct.pack(">i", v))  # noqa: E731
    short = lambda n, v: nbt(2, n, struct.pack(">h", v))  # noqa: E731
    body = (integer("Version", 2) + integer("DataVersion", DATA_VERSION) + short("Width", w) + short("Height", h) + short("Length", d)
            + nbt(11, "Offset", struct.pack(">iiii", 3, 0, 0, 0)) + integer("PaletteMax", len(used))
            + nbt(10, "Palette", b"".join(integer(states[s], i) for i, s in enumerate(used)) + b"\0")
            + nbt(7, "BlockData", struct.pack(">i", len(data)) + bytes(data))
            + nbt(10, "Metadata", integer("WEOffsetX", offset[0]) + integer("WEOffsetY", offset[1]) + integer("WEOffsetZ", offset[2]) + b"\0") + b"\0")
    buf = io.BytesIO()
    with gzip.GzipFile(fileobj=buf, mode="wb", mtime=0) as f:
        f.write(nbt(10, "Schematic", body))
    path.write_bytes(buf.getvalue())
    return len(buf.getvalue()), len(used)


def build():
    cave()
    vault_capitol.build(sys.modules[__name__])
    clock()
    capitol_vault()
    plaza()
    arrival()
    shops()
    ledges()
    boards()
    gates()
    ice_skin()
    walls()
    lake_life()
    crate_court()
    presents()
    join_fences()
    for box in (HOUSE_BOX, vault_capitol.BOX):
        vault_shapes.settle(sys.modules[__name__], box)
    add_light()


if __name__ == "__main__":
    build()
    size, kinds = write_schem(HERE / "patches" / "frost-vault.schem")
    write_commands(HERE / "hub-commands-vault.txt")
    write_showcase(HERE / "showcase-vault.yml")
    vault_homes.write_yaml(HERE / "vault-homes.yml", HOUSES)
    print(f"frost-vault.schem: {size // 1024} KB, {NX}x{NY}x{NZ}, {kinds} block states; {len(HOLOS)} holograms, {len(SHOW)} displays")
    bad = check()
    print("\n".join(bad) or "all good")
    if "--no-render" not in sys.argv:
        import render_vault
        render_vault.main(sys.modules[__name__])
    sys.exit(bool(bad))
