#!/usr/bin/env python3
"""Generates the Frost Vault: the underground spawn (jado's pick, 22 Dec 2026).

    python3 spawn/build_frost_vault.py               # everything
    python3 spawn/build_frost_vault.py --no-render   # skip the pictures

Writes:
    spawn/patches/frost-vault.schem   Sponge schematic v2, pasted with /vetosetup patch frost-vault confirm
    spawn/hub-commands-vault.txt      NPCs, holograms, warps, region, portals, presents: run by /vetosetup hub
    spawn/showcase-vault.yml          VetoCore displays: boards, law stone, shop signs, floating items
    spawn/renders/vault-*.jpg         pictures (needs gcc)
and then tests itself: every shop, room, ledge and NPC must be reachable on foot, and bright enough.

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

HERE = Path(__file__).resolve().parent
X0, X1, Y0, Y1, Z0, Z1 = -94, 94, -10, 72, -106, 88      # the box that gets pasted
SPAWN = (0, 62)
PLAZA = (0, 4)
DATA_VERSION = 4189                                       # 1.21.4; newer servers upgrade it
NX, NY, NZ = X1 - X0 + 1, Y1 - Y0 + 1, Z1 - Z0 + 1
rng = np.random.default_rng(2027)

STATES = ["minecraft:air"]
IDS = {"minecraft:air": 0}
grid = np.zeros((NX, NY, NZ), dtype=np.uint16)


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
NPCS, HOLOS, PRESENTS, WARPS, PORTALS, SHOW, PLACES = [], [], [], [], [], [], []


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
    return open_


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
    show("heart", "block", .5, 5.4, cz + .5, block="amethyst_block", scale=1.6, spin=14, bob=.35, glow="#B39DDB")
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
        fill(s * 11, 0, z + 5, s * 11, 5, z + 5, "polished_deepslate")
        put(s * 11, 6, z + 5, "soul_campfire")
    WARPS.append(("spawn", x, 0, z, 180))
    npc("lamplighter", -8, 0, z + 8, "<#FFD54F>Old Lamplighter", *chatter(
        "<#FFD54F>Lit every lamp in this place myself. <gray>All 1,204 of them.",
        "<white>The mayor sleeps upstairs in the Capitol. <gray>Don't tell anyone I said that.",
        "<white>Stairs at the north end of each shore go up to the wall houses.",
        "<gray>There are 14 presents hidden down here. <white>/presents",
        "<white>Don't like the mayor? <gray>Ten signatures and a vote. <white>/recall"))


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
    ("end", 16, "<#B39DDB>", "THE END", "<#FFD54F>Locked until the launch event",
     "say:The End opens at the launch event. Watch #announcements!",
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
        show(f"gate_{name}_title", "text", px + .5, 2.6, z + .5, billboard="center", scale=1.1, width=200,
             text=[f"{col}<b>{title}</b>", sub if sub.startswith("<") else "<#BFD3E6>" + sub, "<gray>Stand on the light"])
        PORTALS.append((f"plinth_{name}", px - 1, 0, z - 1, px + 1, 2, z + 1, action))
        WARPS.append((name, px - 5, 0, z, -90))
        PLACES.append((f"gate {name}", px, 0, z))
    npc("end_guard", 43, 0, 19, "<#B39DDB><b>END GUARD</b>", *chatter(
        "<#B39DDB>Nobody goes in until the launch event. <gray>Not even the mayor.",
        "<#B39DDB>You look like someone who forgets their pickaxe. <gray>Come back with pearls."))


# --- houses ----------------------------------------------------------------------------------------------------
ROOFS = ["deepslate_tile", "warped", "dark_prismarine", "prismarine_brick"]


def frame_of(s, front, zc, y):
    """Local coordinates of a house on side s (-1 west, 1 east): u = blocks in from the front wall, v = along z."""
    out, back = ("east", "west") if s < 0 else ("west", "east")

    def at(u, h, v, b):
        put(front + s * u, y + h, zc + v, b.replace("{in}", back).replace("{out}", out))
    return at


def house(s, front, zc, y, roof, body="calcite", trim="dark_oak", wall=4, light="lantern"):
    """9 x 9 timber-frame house with its door to the lake and a steep stair roof. Open to the rafters inside."""
    at = frame_of(s, front, zc, y)
    for u in range(9):
        for v in range(-4, 5):
            at(u, -1, v, "spruce_planks" if 0 < u < 8 and abs(v) < 4 else "stone_bricks")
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
                at(u, h, v, "yellow_stained_glass")
    for u in (3, 5):
        for v in (-4, 4):
            for h in (1, 2):
                at(u, h, v, "yellow_stained_glass")
    for h in (0, 1):                                                       # open doorway
        at(0, h, 0, "air")
    at(0, 2, 0, f"stripped_{trim}_log[axis=z]")
    for i in range(6):                                                     # roof, eaves 1 out
        v, h = 5 - i, wall + i
        for u in range(-1, 10):
            for sign, f in ((1, "north"), (-1, "south")):
                at(u, h, sign * v, f"{roof}_stairs[facing={f}]" if v else f"{roof}{'s' if roof.endswith(('tile', 'brick')) else '_planks' if roof == 'warped' else ''}")
        if v and i:
            for u in (0, 8):                                               # gables
                for k in range(-v + 1, v):
                    at(u, h, k, body if abs(k) < v - 1 or v == 1 else f"stripped_{trim}_log[axis=y]")
    for u in (0, 8):
        at(u, wall + 2, 0, "yellow_stained_glass")
    for v in (-1, 1):
        at(-1, 2, v, "wall_torch[facing={out}]")
    for u in range(1, 8):                                                  # tie beam with a lantern
        at(u, wall, 0, f"stripped_{trim}_log[axis=x]")
    at(4, wall - 1, 0, light + "[hanging=true]")
    return at


def bookcase(at, u, v, n=3):
    for h in range(n):
        at(u, h, v, "bookshelf")


def shop(s, zc, key, title, col, roof, body, icon, keeper, keeper_title, actions, furnish, warp=None):
    front = s * 46
    at = house(s, front, zc, 0, roof, body)
    furnish(at)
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
    def tavern(at):
        for v in range(-3, 4):
            at(6, 0, v, "spruce_planks" if v else "spruce_slab[type=top]")
        for v in (-3, -1, 1, 3):
            at(7, 1, v, "barrel[facing={out}]")
            at(7, 0, v, "barrel[facing={out}]")
        for v in (-3, 3):
            at(2, 0, v, "spruce_fence")
            at(2, 1, v, "spruce_pressure_plate")
            at(3, 0, v, "spruce_stairs[facing={in}]")
            at(1, 0, v, "spruce_stairs[facing={out}]")
        at(6, 1, -2, "candle[candles=3,lit=true]")
        at(6, 1, 2, "cake")

    def bakery(at):
        for v in (-3, -2, 2, 3):
            at(7, 0, v, "smoker[facing={out},lit=true]")
            at(7, 1, v, "bricks")
            at(7, 2, v, "bricks")
        for v in (-3, -2, 2, 3):
            at(3, 0, v, "birch_planks")
        at(3, 1, -3, "cake")
        at(3, 1, -2, "cake")
        at(3, 1, 3, "cake")
        at(3, 1, 2, "candle[candles=2,lit=true]")
        at(1, 0, -3, "hay_block[axis=y]")

    def library(at):
        for u in (2, 3, 4, 6):
            for v in (-3, 3):
                bookcase(at, u, v)
        for v in (-3, -2, 2, 3):
            bookcase(at, 7, v)
        at(5, 0, -2, "lectern[facing={out}]")
        at(5, 0, 2, "enchanting_table")
        for v in (-2, 2):
            at(2, 0, v, "red_carpet")

    def post(at):
        for v in (-3, -2, -1, 1, 2, 3):
            at(6, 0, v, "spruce_planks")
        for v in range(-3, 4):
            for h in (0, 1, 2):
                if v or h == 2:
                    at(7, h, v, "chiseled_bookshelf[facing={out}]" if (v + h) % 2 else "barrel[facing={out}]")
        for h, b in ((0, "red_concrete"), (1, "red_concrete"), (2, "gold_block")):
            at(-2, h, -3, b)                                                # the letter box outside
        at(2, 0, 3, "white_wool")
        at(2, 0, -3, "brown_wool")

    def crates(at):
        for v, c in ((-3, "ender_chest[facing=north]"), (3, "ender_chest[facing=south]")):
            at(4, 0, v, c)
        for v in (-3, 3):
            at(6, 0, v, "gold_block")
            at(6, 1, v, "chest[facing={out}]")
            at(2, 0, v, "raw_gold_block")
        for v in (-2, 2):
            at(7, 0, v, "amethyst_block")
            at(7, 1, v, "amethyst_cluster[facing=up]")

    def smithy(at):
        for v in (-3, -2):
            at(7, 0, v, "blast_furnace[facing={out},lit=true]")
            at(7, 1, v, "bricks")
            at(7, 2, v, "bricks")
        at(7, 0, 3, "lava_cauldron")
        at(6, 0, 3, "smithing_table")
        at(3, 0, -3, "anvil[facing=north]")
        at(3, 0, 3, "grindstone[face=floor,facing=north]")
        at(1, 0, 3, "iron_block")

    def fishmonger(at):
        for v in (-3, -2, 2, 3):
            at(3, 0, v, "barrel[facing=up]")
            at(7, 0, v, "water_cauldron[level=3]")
        at(3, 1, -3, "blue_ice")
        at(3, 1, 3, "prismarine")
        for v in (-3, 3):
            at(6, 0, v, "dried_kelp_block")

    def tailor(at):
        for i, c in enumerate(("red", "yellow", "light_blue", "white")):
            v = (-3, -2, 2, 3)[i]
            for h in range(3):
                at(7, h, v, f"{('red', 'orange', 'yellow', 'lime', 'light_blue', 'purple')[(i + h * 2) % 6]}_wool")
            at(3, 0, v, "loom[facing={out}]" if i in (0, 3) else c + "_carpet")

    shop(-1, 25, "tavern", "THE FROZEN MUG", "<#D7A27A>", "deepslate_tile", "spruce_planks", "honey_bottle", "innkeeper",
         "<#D7A27A><b>INNKEEPER</b>", [("message", "<#D7A27A>Here you go! <gray>(It's very hot. And very pretend.)"),
                                       ("console_command", "effect give {player} minecraft:speed 30 0 true")], tavern, "tavern")
    shop(-1, 39, "bakery", "BAKERY", "<#FFCC80>", "warped", "calcite", "bread", "baker", "<#FFCC80><b>BAKER</b>", chatter(
        "<#FFCC80>Fresh out of the oven! <gray>Everything here freezes in four minutes.",
        "<#FFCC80>The mayor has bought eleven cakes this week. <gray>Eleven."), bakery)
    shop(-1, -23, "library", "LIBRARY", "<#B39DDB>", "dark_prismarine", "calcite", "enchanted_book", "librarian",
         "<#B39DDB><b>LIBRARIAN</b>", [("player_command", "guide"), ("message", "<#B39DDB>Everything about the server is in this book.")], library, "library")
    shop(-1, -37, "post", "POST OFFICE", "<#FF8A80>", "prismarine_brick", "spruce_planks", "writable_book", "postie",
         "<#FF8A80><b>POSTIE</b>", [("message", "<white>Post your ideas in <#4FC3F7>#suggestions</#4FC3F7> on Discord: <u>vetosmp.net/discord</u>")], post)
    shop(1, 25, "crates", "CRATE VAULT", "<#FFD54F>", "deepslate_tile", "polished_deepslate", "tripwire_hook", "keykeeper",
         "<#FFD54F><b>KEYKEEPER</b>", [("player_command", "crates")], crates, "crates")
    shop(1, 39, "smithy", "BLACKSMITH", "<#FF8A65>", "dark_prismarine", "stone_bricks", "iron_pickaxe", "blacksmith",
         "<#FF8A65><b>BLACKSMITH</b>", chatter("<#FF8A65>Bring your own iron. <gray>And your own pickaxe. Actually, bring everything.",
                                              "<#FF8A65>A netherite sword? <gray>In this economy?"), smithy)
    shop(1, -23, "fish", "FISHMONGER", "<#4FC3F7>", "prismarine_brick", "calcite", "cod", "fishmonger",
         "<#4FC3F7><b>FISHMONGER</b>", chatter("<#4FC3F7>Caught this morning. <gray>Which morning is a private matter.",
                                              "<#4FC3F7>Ask the fisher on the lake about the big one."), fishmonger)
    shop(1, -37, "tailor", "TAILOR", "<#F48FB1>", "warped", "spruce_planks", "leather_chestplate", "tailor",
         "<#F48FB1><b>TAILOR</b>", [("player_command", "cosmetics")], tailor)


LEVEL1, LEVEL2 = 18, 33
ROW1, ROW2 = (-30, -12, 8, 28, 46), (-22, 0, 22)


def home(at, n):
    """Five simple interiors for the wall houses."""
    kind = n % 5
    beds = ["light_blue", "red", "white", "purple", "lime"]
    if kind in (0, 2):
        c = beds[n % 5]
        at(6, 0, -3, f"{c}_bed[facing={{in}},part=foot]")
        at(7, 0, -3, f"{c}_bed[facing={{in}},part=head]")
        at(7, 0, -2, "barrel[facing=up]")
        at(7, 1, -2, "candle[candles=2,lit=true]")
        for u in (3, 4, 5):
            for v in (-1, 0, 1):
                at(u, 0, v, c + "_carpet")
        at(7, 0, 3, "chest[facing={out}]")
        bookcase(at, 6, 3, 2)
    elif kind == 1:
        for v in (-3, -2):
            at(7, 0, v, "furnace[facing={out},lit=true]")
        at(7, 0, 0, "crafting_table")
        at(4, 0, -2, "spruce_fence")
        at(4, 1, -2, "spruce_pressure_plate")
        at(3, 0, -2, "spruce_stairs[facing={out}]")
        at(5, 0, -2, "spruce_stairs[facing={in}]")
        for v in (2, 3):
            at(7, 0, v, "barrel[facing={out}]")
    elif kind == 3:
        for v in (-3, -2, 2, 3):
            bookcase(at, 7, v)
        at(5, 0, 3, "cartography_table")
        at(4, 0, -3, "lectern[facing={out}]")
        at(4, 0, 0, "blue_carpet")
    else:
        for h in range(3):
            at(7, h, -1, "bricks")
            at(7, h, 1, "bricks")
        at(7, 0, 0, "campfire[lit=true]")
        at(7, 2, 0, "bricks")
        for v in (-2, 2):
            at(4, 0, v, f"spruce_stairs[facing={{out}}]")
        for v in (-1, 0, 1):
            at(4, 0, v, "brown_carpet")


def ledges():
    n = 0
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
                house(s, s * (near + 4), z, y, ROOFS[n % 4], "calcite" if n % 3 else "spruce_planks")
                home(frame_of(s, s * (near + 4), z, y), n)
                put(x0, y + 1, z, "lantern")
                PLACES.append((f"wall house {s * near},{y},{z}", s * (near + 7), y, z))
                n += 1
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
        fill(s * 55, LEVEL2, 29, s * 56, LEVEL2 + 3, 29, "air")
        fill(s * 55, LEVEL1, 45, s * 57, LEVEL1 + 2, 46, "air")
        holo(f"stairs_{'west' if s < 0 else 'east'}", s * 57 + .5, 4, -57.5, ["<#D7A27A><b>WALL HOUSES</b>", "<gray>Up the stairs"], 32)


# --- the Capitol ---------------------------------------------------------------------------------------------------
ZF = -78                                                   # the front wall stands one behind this
F1, F2, F3 = 3, 14, 25                                      # standing height on each floor


def column(x, z, y, h, r=1.6):
    k = 3
    for y0, y1, rr, b in ((y, y, r + .9, "smooth_quartz"), (y + 1, y + h - 2, r, "quartz_pillar[axis=y]"), (y + h - 1, y + h - 1, r + .9, "smooth_quartz")):
        shape(lambda a, _, c: np.hypot(a - x, c - z) <= rr, x - k, y0, z - k, x + k, y1, z + k, b)


def chandelier(x, z, top, drop):
    fill(x, top - drop, z, x, top, z, "iron_chain[axis=y]")
    for dx, dz in ((0, 0), (2, 0), (-2, 0), (0, 2), (0, -2), (1, 0), (-1, 0), (0, 1), (0, -1)):
        put(x + dx, top - drop, z + dz, "dark_oak_fence")
        if abs(dx) + abs(dz) != 1:
            put(x + dx, top - drop - 1, z + dz, "lantern[hanging=true]")


def capitol():
    fill(-34, 0, ZF, 34, 50, -60, "air")
    d = (abs(GX) <= 36) & (GZ >= ZF) & (GZ < -50) & (grid[:, 1 - Y0, :] == 0)
    layer(d, -1, "calcite", "polished_diorite", "calcite")
    # shell, floors, three rooms per floor
    zb = ZF - 23
    fill(-33, -1, zb - 1, 33, 40, ZF - 1, "calcite")
    for y in (F1, F2, F3):
        fill(-31, y, zb + 1, 31, y + 9, ZF - 2, "air")
        fill(-31, y - 1, zb + 1, 31, y - 1, ZF - 2, "dark_oak_planks" if y != F1 else "polished_diorite")
        fill(-31, y + 9, zb + 1, 31, y + 9, ZF - 2, "spruce_planks")
        for x in (-11, 11):
            fill(x, y, zb + 1, x, y + 8, ZF - 2, "calcite")
            fill(x, y, zb + 1, x, y, ZF - 2, "polished_deepslate")
            fill(x, y, ZF - 13, x, y + 3, ZF - 11, "air")                        # doorways
            fill(x, y + 4, ZF - 14, x, y + 4, ZF - 10, "stripped_dark_oak_log[axis=z]")
            for z in (ZF - 14, ZF - 10):
                fill(x, y, z, x, y + 3, z, "dark_oak_log[axis=y]")
        for x in (-31, 31):                                                       # wall lights
            for z in (ZF - 5, ZF - 17):
                put(x, y + 4, z, "sea_lantern")
    # front: steps, two rows of columns, balcony, pediment
    fill(-30, 0, ZF, 30, 2, ZF + 7, "polished_diorite")
    for i in range(3):
        fill(-10, i, ZF + 10 - i, 10, i, ZF + 10 - i, "smooth_quartz_stairs[facing=north]")
        fill(-10, 0, ZF + 9 - i, 10, i, ZF + 8, "polished_diorite")
    for x in (-28, -20, -12, -5, 5, 12, 20, 28):
        column(x, ZF + 4, 3, 19)
    fill(-31, 22, ZF, 31, 24, ZF + 7, "smooth_quartz")
    fill(-31, 24, ZF + 7, 31, 24, ZF + 7, "gold_block")
    for x in range(-31, 32):
        put(x, 25, ZF + 7, "polished_diorite" if x % 4 == 0 else "quartz_slab[type=bottom]")
    for x in (-20, -12, -5, 5, 12, 20):
        column(x, ZF + 4, 25, 15)
    fill(-23, 40, ZF, 23, 41, ZF + 7, "smooth_quartz")
    for i in range(12):
        fill(-23 + 2 * i, 42 + i, ZF, 23 - 2 * i, 42 + i, ZF + 5, "smooth_quartz")
    shape(lambda a, q, _: np.hypot(a, q - 46) < 3.2, -4, 42, ZF + 6, 4, 50, ZF + 6, "gold_block")
    for lo, hi, xs in ((5, 10, (-24, -16, 16, 24)), (16, 20, (-24, -16, -8, 0, 8, 16, 24)), (27, 32, (-16, -8, 8, 16, -24, 24))):
        for x in xs:
            fill(x - 1, lo, ZF - 1, x + 1, hi, ZF - 1, "yellow_stained_glass")
    fill(-4, 3, ZF - 1, 4, 11, ZF - 1, "gold_block")
    fill(-2, 3, ZF - 1, 2, 9, ZF - 1, "air")
    for x in (-3, 3):
        fill(x, 3, ZF - 1, x, 10, ZF - 1, "stripped_dark_oak_log[axis=y]")
    fill(-3, 10, ZF - 1, 3, 10, ZF - 1, "stripped_dark_oak_log[axis=x]")
    fill(-2, F3, ZF - 1, 2, F3 + 5, ZF - 1, "air")                                  # balcony doors
    for x in (-24, 24):
        fill(x - 2, 9, ZF + 7, x + 2, 21, ZF + 7, "light_blue_wool")
        fill(x, 12, ZF + 7, x, 18, ZF + 7, "gold_block")
        fill(x - 2, 9, ZF + 7, x - 2, 9, ZF + 7, "air")
        fill(x + 2, 9, ZF + 7, x + 2, 9, ZF + 7, "air")
    put(0, F3, ZF + 6, "lectern[facing=south]")
    for x in (-3, 3):
        put(x, F3, ZF + 6, "sea_lantern")
    show("capitol_name", "text", .5, 22.1, ZF + 8.03, scale=7.0, width=300, text=["<#0B2A4A><b>THE CAPITOL</b>"], shadow=False)
    show("clock_hour", "block", .5, 46.5, ZF + 7.12, block="polished_blackstone", hand="hour", hand_size=(.4, 1.7))
    show("clock_minute", "block", .5, 46.5, ZF + 7.2, block="light_blue_concrete", hand="minute", hand_size=(.25, 2.7))
    # stairs in the hall: east side up to the first floor, west side on up to the mayor
    for x0, y in ((7, F1), (-9, F2)):
        fill(x0, y + 9, ZF - 14, x0 + 2, y + 10, ZF - 5, "air")
        for i in range(11):
            z = ZF - 4 - i
            fill(x0, y + i, z, x0 + 2, y + i + 3, z, "air")
            fill(x0, y + i, z, x0 + 2, y + i, z, "dark_oak_stairs[facing=north]")
            fill(x0, y, z, x0 + 2, y + i - 1, z, "dark_oak_planks") if i else None
        rail = x0 - 1 if x0 > 0 else x0 + 3
        fill(rail, y + 11, ZF - 14, rail, y + 11, ZF - 4, "dark_oak_fence[north=true,south=true]")
        fill(x0, y + 11, ZF - 3, x0 + 2, y + 11, ZF - 3, "dark_oak_fence[east=true,west=true]")
    rooms()


def rooms():
    zb = ZF - 22
    # ground: the hall
    fill(-1, F1, ZF - 19, 1, F1, ZF - 2, "red_carpet")
    chandelier(0, ZF - 9, F1 + 8, 2)
    chandelier(0, ZF - 17, F1 + 8, 2)
    fill(-3, F1, ZF - 20, 3, F1, ZF - 20, "dark_oak_planks")
    put(-3, F1 + 1, ZF - 20, "candle[candles=3,lit=true]")
    put(3, F1 + 1, ZF - 20, "potted_blue_orchid")
    for x in (-10, 10):
        put(x, F1, ZF - 3, "potted_spruce_sapling")
    for z in range(ZF - 21, ZF - 1):                                              # marble floor: a dark line down each side of the carpet
        for x in (-3, 3):
            put(x, F1 - 1, z, "polished_blackstone")
        if z % 4 == 0:
            for x in range(-10, 11):
                if abs(x) > 3:
                    put(x, F1 - 1, z, "polished_blackstone")
    for x in (-5, 5):
        for z in (ZF - 3, ZF - 10, ZF - 17):
            fill(x, F1, z, x, F1 + 8, z, "quartz_pillar[axis=y]")
            put(x, F1, z, "gold_block")
            put(x, F1 + 8, z, "gold_block")
            for q, f in ((1, "west"), (-1, "east")):
                put(x + q, F1 + 8, z, f"smooth_quartz_stairs[facing={f},half=top]")
                put(x + q, F1 + 3, z, f"wall_torch[facing={'east' if q > 0 else 'west'}]")
    shape(lambda a, q, _: np.hypot(a, q - F1 - 5) < 2.6, -3, F1 + 2, zb, 3, F1 + 8, zb, "gold_block")
    shape(lambda a, q, _: np.hypot(a, q - F1 - 5) < 1.5, -3, F1 + 2, zb, 3, F1 + 8, zb, "light_blue_concrete")
    for x in (-8, 6):
        fill(x, F1 + 2, zb, x + 2, F1 + 7, zb, "light_blue_wool")
        fill(x + 1, F1 + 3, zb, x + 1, F1 + 6, zb, "gold_block")
        fill(x, F1 + 8, zb, x + 2, F1 + 8, zb, "stripped_dark_oak_log[axis=x]")
    for z in (ZF - 8, ZF - 9, ZF - 15, ZF - 16):                                      # waiting benches along the west wall
        put(-10, F1, z, "dark_oak_stairs[facing=west]")
    show("room_hall", "text", .5, F1 + 4.6, zb + 1.03, scale=1.5, width=200, shadow=False, text=["<white><b>VETO"])
    for x in (-3, 3):
        npc(f"capitol_guard_{'west' if x < 0 else 'east'}", x, F1, ZF - 2, "<#4FC3F7>Capitol Guard", *chatter(
            "<#4FC3F7>Laws to the left, gold to the right, mayor straight ahead.", "<#4FC3F7>No weapons in the hall. <gray>Snowballs are a grey area.",
            "<#4FC3F7>The mayor's in a meeting. <gray>The mayor is always in a meeting." if x < 0 else "<#4FC3F7>There is no secret archive. <gray>Please stop asking."),
            skin="capitol_guard_v2.png")
    npc("mayor", 0, F1, ZF - 21, "<#FFD54F><b>THE MAYOR</b>", ("player_command", "mayor"))
    # ground west: council chamber with voting booths
    fill(-25, F1, ZF - 16, -17, F1, ZF - 8, "blue_carpet")
    fill(-23, F1, ZF - 15, -19, F1, ZF - 9, "dark_oak_slab[type=top]")
    for z in range(ZF - 15, ZF - 8, 2):
        put(-24, F1, z, "dark_oak_stairs[facing=west]")
        put(-18, F1, z, "dark_oak_stairs[facing=east]")
    put(-21, F1 + 1, ZF - 12, "candle[candles=4,lit=true]")
    chandelier(-21, ZF - 12, F1 + 8, 2)
    for z in (ZF - 4, ZF - 20):
        for x in (-29, -25, -21, -17):
            if z == ZF - 20:
                for dx in (0, 3):
                    fill(x + dx, F1, z - 1, x + dx, F1 + 2, z + 1, "light_blue_wool")
                fill(x + 1, F1, z - 1, x + 2, F1, z - 1, "lectern[facing=south]")
    show("room_council", "text", -20.5, F1 + 5, ZF - 21.4, billboard="center", scale=1, width=240, view_exact=16,
         text=["<#4FC3F7><b>COUNCIL CHAMBER</b>", "<gray>Vote for the mayor here: <white>/mayor"])
    show("booth_click", "click", -21.5, F1, ZF - 20.5, size=(14, 3), command="mayor")
    # ground east: the bank vault
    for x in range(14, 30, 3):
        fill(x, F1, zb, x, F1 + 2 + x % 2, zb, "gold_block")
        put(x + 1, F1, zb, "raw_gold_block")
    fill(13, F1, ZF - 15, 30, F1 + 6, ZF - 15, "iron_bars[east=true,west=true]")
    fill(20, F1, ZF - 15, 22, F1 + 2, ZF - 15, "air")
    for x in (15, 27):
        for z in (ZF - 5, ZF - 9):
            put(x, F1, z, "chest[facing=south]")
            put(x + 1, F1, z, "barrel[facing=up]")
    chandelier(21, ZF - 8, F1 + 8, 2)
    chandelier(21, ZF - 18, F1 + 8, 2)
    show("room_bank", "text", 21.5, F1 + 5, ZF - 13.5, billboard="center", scale=1, width=240, view_exact=16,
         text=["<#FFD54F><b>THE TREASURY</b>", "<gray>Your taxes at work"])
    present(29, F1, zb, "yellow")
    # first floor: Hall of Mayors, library, ballroom
    for i, x in enumerate((-4, 0, 4)):
        fill(x, F2, zb, x, F2, zb, "polished_deepslate")
        put(x, F2 + 1, zb, "gold_block" if x == 0 else "iron_block")
    chandelier(0, ZF - 12, F2 + 8, 2)
    show("room_mayors", "text", .5, F2 + 5, zb + 1.2, scale=1, width=240, view_exact=20, refresh=60,
         text=["<#FFD54F><b>HALL OF MAYORS</b>", "<gray>In office now: <white>%vetocore_mayor%"])
    for z in range(ZF - 20, ZF - 3, 4):
        if not ZF - 15 < z < ZF - 9:
            for x in (-29, -28, -25, -24, -20, -19):
                fill(x, F2, z, x, F2 + 3, z, "bookshelf")
    fill(-24, F2, ZF - 13, -20, F2, ZF - 11, "purple_carpet")
    put(-22, F2, ZF - 12, "lectern[facing=east]")
    chandelier(-21, ZF - 12, F2 + 8, 2)
    fill(14, F2 - 1, zb + 2, 28, F2 - 1, ZF - 4, "polished_diorite")
    for x in range(14, 29):
        for z in range(zb + 2, ZF - 3):
            if (x + z) % 2:
                put(x, F2 - 1, z, "polished_blackstone")
    for x in (13, 30):
        for z in (ZF - 5, ZF - 8, ZF - 18):
            put(x, F2, z, f"red_nether_brick_stairs[facing={'west' if x == 13 else 'east'}]")
    put(21, F2, zb, "jukebox")
    put(20, F2, zb, "note_block")
    put(22, F2, zb, "note_block")
    chandelier(21, ZF - 8, F2 + 8, 2)
    chandelier(21, ZF - 17, F2 + 8, 2)
    show("room_ballroom", "text", 21.5, F2 + 3.4, zb + .6, billboard="center", scale=1, width=240, view_exact=16, text=["<#F48FB1><b>BALLROOM</b>"])
    # top: the mayor's office, bedroom, lounge
    fill(-4, F3, ZF - 18, 4, F3, ZF - 8, "light_blue_carpet")
    fill(-3, F3, ZF - 17, 3, F3, ZF - 17, "dark_oak_planks")
    put(0, F3 + 1, ZF - 17, "bell[attachment=floor]")
    put(-3, F3 + 1, ZF - 17, "candle[candles=3,lit=true]")
    put(0, F3, ZF - 18, "dark_oak_stairs[facing=north]")
    for x in (-6, -5, 5, 6):
        fill(x, F3, zb, x, F3 + 4, zb, "bookshelf")
    chandelier(0, ZF - 11, F3 + 8, 2)
    show("room_office", "text", .5, F3 + 3, ZF - 16.5, billboard="center", scale=1, width=240, view_exact=16, refresh=60,
         text=["<#FFD54F><b>THE MAYOR'S DESK</b>", "<white>%vetocore_mayor%"])
    fill(-26, F3, ZF - 17, -17, F3, ZF - 8, "white_carpet")
    for x in (-22, -21):
        put(x, F3, zb, "light_blue_bed[facing=north,part=head]")
        put(x, F3, zb + 1, "light_blue_bed[facing=north,part=foot]")
    for x in (-24, -19):
        put(x, F3, zb, "barrel[facing=up]")
        put(x, F3 + 1, zb, "lantern")
    fill(-30, F3, ZF - 6, -30, F3 + 3, ZF - 4, "bookshelf")
    chandelier(-21, ZF - 12, F3 + 8, 2)
    for x in (18, 19, 20, 22, 23, 24):
        fill(x, F3, zb, x, F3 + 5, zb, "bricks")
    fill(21, F3 + 2, zb, 21, F3 + 5, zb, "bricks")
    put(21, F3, zb, "campfire[lit=true]")
    fill(18, F3, ZF - 17, 24, F3, ZF - 10, "red_carpet")
    for z in (ZF - 16, ZF - 14, ZF - 12):
        put(17, F3, z, "dark_oak_stairs[facing=west]")
        put(25, F3, z, "dark_oak_stairs[facing=east]")
    chandelier(21, ZF - 9, F3 + 8, 2)
    for name, x, y, z in (("council", -14, F1, ZF - 12), ("treasury", 14, F1, ZF - 12), ("hall of mayors", 0, F2, ZF - 12), ("big library", -14, F2, ZF - 12),
                          ("ballroom", 14, F2, ZF - 12), ("office", 0, F3, ZF - 6), ("bedroom", -14, F3, ZF - 12), ("lounge", 14, F3, ZF - 12),
                          ("balcony", 0, F3, ZF + 3)):
        PLACES.append((name, x, y, z))
    # the secret archive under the treasury: a ladder behind the gold
    fill(24, -8, zb + 1, 30, -4, ZF - 14, "air")
    fill(24, -9, zb + 1, 30, -9, ZF - 14, "deepslate_tiles")
    for y in range(-8, F1):
        put(30, y, ZF - 16, "ladder[facing=west]")
    for z in (zb + 1, zb + 3):
        fill(24, -8, z, 26, -6, z, "bookshelf")
    put(24, -8, ZF - 15, "shroomlight")
    put(31, -5, ZF - 16, "shroomlight")
    present(26, -8, ZF - 14, "purple")
    PLACES.append(("archive", 28, -8, ZF - 16))
    holo("egg_vault", 27.5, -5, ZF - 16.5, ["<#FFD54F>The Mayor's secret archive", "<gray>Every veto ever cast is filed here.", "<gray>You were never here."], 6)
    WARPS.append(("mansion", 0, 0, ZF + 18, 180))


# --- life on the lake, crystals on the walls, lights on chains -------------------------------------------------------
def lake_life():
    for dx in (-1, 0, 1):                                                           # an ice fishing hole
        for dz in (-1, 0, 1):
            put(-28 + dx, -2, -14 + dz, "water")
            put(-28 + dx, -3, -14 + dz, "blue_ice")
    put(-25, -1, -14, "spruce_stairs[facing=east]")
    put(-25, -1, -12, "barrel[facing=up]")
    put(-25, 0, -12, "lantern")
    npc("fisher", -26, -1, -16, "<#4FC3F7><b>ICE FISHER</b>", *chatter(
        "<#4FC3F7>Shh. <gray>You'll wake the big one.", "<#4FC3F7>Eleven years I've been sitting here. <gray>Caught a boot.",
        "<#4FC3F7>That light under the ice? <gray>I don't ask. It doesn't ask."))
    npc("snowball_kid", 27, -1, 26, "<white><b>SNOWBALL KID</b>", ("console_command", "minecraft:give {player} snowball 16"),
        ("message", "<white>16 snowballs. Aim for the mayor!"))
    for x, z in ((24, 22), (31, 24), (30, 30), (22, 28)):
        for i in range(-1, 2):
            put(x + i, -1, z, "snow_block")
        put(x, 0, z, "snow_block")
    holo("snowballs", 27.5, 2.6, 26.5, ["<white><b>SNOWBALL FIGHT</b>", "<gray>Snowballs knock people back"], 24)
    npc("miner", 35, 0, 56, "<#FFA24C><b>LOST MINER</b>", ("player_command", "presents"),
        ("message", "<#FFA24C>I came down here for diamonds and found presents. <gray>14 of them."))
    for x, z in ((37, 58), (36, 58)):
        put(x, 0, z, "raw_iron_block")
    put(37, 0, 57, "coal_block")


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
                       (0, 2, 4, "white"), (-53, 0, 41, "orange"), (53, 0, -21, "light_blue"), (-32, -1, -30, "red"), (-29, F2, ZF - 3, "yellow"),
                       (30, F3, ZF - 21, "red"), (30, 25, ZF + 1, "white"), (12, 0, SPAWN[1], "lime")):
        present(x, y, z, c)
    for i, (x, y, z) in enumerate(PRESENTS):
        PLACES.append((f"present {i + 1}", x, y, z))


# --- light ------------------------------------------------------------------------------------------------------------
GLOW = {"sea_lantern": 15, "shroomlight": 15, "lantern": 15, "soul_lantern": 10, "campfire": 15, "soul_campfire": 10, "torch": 14, "froglight": 15,
        "lava_cauldron": 15, "ender_chest": 7, "crying_obsidian": 10, "enchanting_table": 7, "amethyst_cluster": 5, "magma_block": 3}
OPEN = ("air", "carpet", "torch", "lantern", "candle", "light[", "pressure_plate", "amethyst_cluster", "ladder", "sapling", "orchid",
        "chain", "fence", "slab", "stairs", "glass", "trapdoor", "iron_bars", "campfire", "bed[", "water", "lectern", "pointed_dripstone", "bell",
        "anvil", "grindstone", "cake", "chest[", "cauldron", "enchanting")


def glow_of(b):
    if b.startswith("light["):
        return int(re.search(r"level=(\d+)", b)[1])
    if b.startswith("candle"):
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
WALK_IN = ("carpet", "torch", "light[", "candle", "pressure_plate", "ladder", "lantern", "sapling", "orchid", "amethyst_cluster", "chain")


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
OLD_NPCS = ["guide_santa", "crate_elf", "cocoa", "snowball_elf", "toboggan_elf", "caroler_1", "caroler_2", "caroler_3"]
OLD_HOLOS = ["egg_elves", "egg_clock", "egg_mistletoe", "egg_codex", "egg_room4", "egg_hatch", "egg_hottub", "egg_sleigh", "egg_portal", "rink",
             "slide", "arena", "mailbox", "gate", "carolers", "hint_guide_santa"]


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
            "rg flag -w %world% spawn greeting-title ❄ The Frost Vault ❄", "", "# --- Warps and spawn ---"]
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
            out += [f"    line-width: {o['width']}", f"    shadow: {str(o.get('shadow', True)).lower()}", '    background: "#00000000"',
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


def write_schem(path):
    used, idx = np.unique(grid.transpose(1, 2, 0).ravel(), return_inverse=True)      # y, z, x order
    data = bytearray()
    if len(used) < 128:
        data += idx.astype(np.uint8).tobytes()
    else:                                                                            # varints: 1 byte under 128, else 2
        two = np.stack([np.where(idx < 128, idx, idx & 127 | 128), idx >> 7], 1).astype(np.uint8)
        data += two[np.stack([np.ones(len(idx), bool), idx >= 128], 1)].tobytes()
    integer = lambda n, v: nbt(3, n, struct.pack(">i", v))  # noqa: E731
    short = lambda n, v: nbt(2, n, struct.pack(">h", v))  # noqa: E731
    body = (integer("Version", 2) + integer("DataVersion", DATA_VERSION) + short("Width", NX) + short("Height", NY) + short("Length", NZ)
            + nbt(11, "Offset", struct.pack(">iiii", 3, 0, 0, 0)) + integer("PaletteMax", len(used))
            + nbt(10, "Palette", b"".join(integer(STATES[s], i) for i, s in enumerate(used)) + b"\0")
            + nbt(7, "BlockData", struct.pack(">i", len(data)) + bytes(data))
            + nbt(10, "Metadata", integer("WEOffsetX", X0 - SPAWN[0]) + integer("WEOffsetY", Y0) + integer("WEOffsetZ", Z0 - SPAWN[1]) + b"\0") + b"\0")
    buf = io.BytesIO()
    with gzip.GzipFile(fileobj=buf, mode="wb", mtime=0) as f:
        f.write(nbt(10, "Schematic", body))
    path.write_bytes(buf.getvalue())
    return len(buf.getvalue()), len(used)


def build():
    cave()
    capitol()
    plaza()
    arrival()
    shops()
    ledges()
    boards()
    gates()
    walls()
    lake_life()
    presents()
    add_light()


if __name__ == "__main__":
    build()
    size, kinds = write_schem(HERE / "patches" / "frost-vault.schem")
    write_commands(HERE / "hub-commands-vault.txt")
    write_showcase(HERE / "showcase-vault.yml")
    print(f"frost-vault.schem: {size // 1024} KB, {NX}x{NY}x{NZ}, {kinds} block states; {len(HOLOS)} holograms, {len(SHOW)} displays")
    bad = check()
    print("\n".join(bad) or "all good")
    if "--no-render" not in sys.argv:
        import render_vault
        render_vault.main(sys.modules[__name__])
    sys.exit(bool(bad))
