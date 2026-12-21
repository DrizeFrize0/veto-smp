#!/usr/bin/env python3
"""Five new-vision spawn concepts for Season 1, built from real Minecraft blocks at real scale and rendered.

    python3 spawn/concepts/vision/visions.py                      # all five, full quality
    python3 spawn/concepts/vision/visions.py colossus --draft     # one, quick

Writes renders/<name>-hero.jpg (from the air), -spawn.jpg (what a player sees on join) and -map.jpg (straight down).
Concept sketches for picking a direction, like ../concepts.py: the picked one gets a full generator like
../../build_xmas_hub.py. Coordinates: x east, z south, y up from the ground (y=0 is where players stand).
Needs numpy, Pillow and gcc.
"""
import math
import sys
from pathlib import Path

import numpy as np
from PIL import Image

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
import render3d  # noqa: E402

SKINS = HERE.parents[1] / "skins"
N, NY, BASE = 288, 184, 60      # grid is N x NY x N; y=0 sits at BASE, so there is room to dig
HALF = N // 2
NOISE, PLANK, BRICK, LOG, TILE, SMOOTH, LEAF, ICE = range(8)
FULL = [(0, 0, 0, 1, 1, 1)]
SLAB = [(0, 0, 0, 1, .5, 1)]
POST = [(.375, 0, .375, .625, 1, .625)]
HANG = [(.3, .1, .3, .7, .6, .7), (.45, .6, .45, .55, 1, .55)]

# name: rgb, texture, glow rgb (0..1), boxes, opacity
BLOCKS = {
    "snow_block": ((240, 247, 252), SMOOTH), "snow": ((244, 249, 254), SMOOTH, None, [(0, 0, 0, 1, .25, 1)]),
    "stone": ((125, 125, 126), NOISE), "andesite": ((136, 136, 137), NOISE), "cobblestone": ((122, 122, 122), NOISE),
    "stone_bricks": ((122, 121, 122), BRICK), "cracked_stone_bricks": ((112, 111, 112), BRICK),
    "deepslate": ((80, 80, 84), NOISE), "deepslate_bricks": ((71, 71, 73), BRICK),
    "deepslate_tiles": ((55, 55, 58), TILE), "polished_deepslate": ((73, 73, 76), TILE),
    "calcite": ((223, 224, 221), NOISE), "polished_diorite": ((196, 197, 200), TILE), "diorite": ((190, 190, 192), NOISE),
    "smooth_quartz": ((236, 231, 224), SMOOTH), "quartz_pillar": ((236, 231, 225), LOG),
    "quartz_bricks": ((234, 229, 221), BRICK), "quartz_slab": ((236, 231, 224), SMOOTH, None, SLAB),
    "packed_ice": ((142, 181, 250), ICE), "blue_ice": ((104, 158, 252), ICE),
    "ice": ((150, 192, 250), ICE, None, FULL, .55),
    "gold_block": ((250, 212, 70), SMOOTH), "light_blue_concrete": ((36, 137, 199), SMOOTH),
    "blue_concrete": ((45, 47, 143), SMOOTH), "cyan_terracotta": ((87, 91, 91), SMOOTH),
    "prismarine_bricks": ((99, 171, 158), BRICK), "dark_prismarine": ((52, 92, 76), TILE),
    "warped_planks": ((43, 105, 99), PLANK),
    "spruce_planks": ((115, 85, 49), PLANK), "spruce_log": ((59, 38, 17), LOG),
    "stripped_spruce_log": ((116, 90, 52), LOG), "spruce_slab": ((115, 85, 49), PLANK, None, SLAB),
    "spruce_fence": ((115, 85, 49), PLANK, None, POST), "dark_oak_planks": ((67, 43, 20), PLANK),
    "dark_oak_log": ((61, 47, 26), LOG), "stripped_dark_oak_log": ((97, 77, 50), LOG),
    "dark_oak_slab": ((67, 43, 20), PLANK, None, SLAB), "oak_planks": ((162, 131, 79), PLANK),
    "birch_planks": ((193, 175, 121), PLANK), "deepslate_tile_slab": ((55, 55, 58), TILE, None, SLAB),
    "spruce_leaves": ((56, 92, 62), LEAF), "iron_bars": ((130, 132, 134), SMOOTH, None, POST),
    "iron_chain": ((60, 66, 80), SMOOTH, None, [(.42, 0, .42, .58, 1, .58)]),
    "lantern": ((255, 200, 110), SMOOTH, (1, .62, .26), HANG), "soul_lantern": ((120, 225, 240), SMOOTH, (.22, .66, .85), HANG),
    "sea_lantern": ((200, 228, 226), TILE, (.62, .85, .95)), "shroomlight": ((250, 160, 80), NOISE, (1, .58, .22)),
    "glowstone": ((250, 205, 120), NOISE, (1, .74, .38)),
    "campfire": ((250, 140, 40), NOISE, (1, .5, .14), [(0, 0, 0, 1, .45, 1), (.25, .4, .25, .75, 1, .75)]),
    "soul_campfire": ((90, 210, 235), NOISE, (.2, .75, .95), [(0, 0, 0, 1, .45, 1), (.25, .4, .25, .75, 1, .75)]),
    "redstone_lamp": ((240, 178, 105), TILE, (1, .66, .32)), "yellow_stained_glass": ((255, 206, 110), SMOOTH, (.72, .46, .17)),
    "magma_block": ((190, 74, 26), NOISE, (.95, .28, .06)), "end_rod": ((250, 245, 235), SMOOTH, (.9, .88, .85), POST),
    "light_blue_stained_glass": ((130, 190, 235), SMOOTH, None, FULL, .45),
    "amethyst_block": ((133, 98, 192), NOISE), "crying_obsidian": ((50, 14, 90), NOISE, (.22, .06, .45)),
    "obsidian": ((18, 12, 28), NOISE), "nether_portal": ((120, 40, 200), ICE, (.55, .2, .95)),
    "warped_wart_block": ((22, 120, 121), NOISE), "grass_block": ((104, 158, 66), NOISE), "end_stone": ((219, 222, 158), NOISE),
    "netherrack": ((110, 50, 50), NOISE), "bookshelf": ((120, 86, 52), PLANK), "hay_block": ((166, 136, 38), LOG),
    "barrel": ((122, 88, 52), PLANK), "water": ((58, 108, 220), SMOOTH, None, [(0, 0, 0, 1, .88, 1)]),
    "copper_block": ((192, 108, 80), TILE), "oxidized_copper": ((82, 162, 132), TILE),
    "bricks": ((150, 97, 83), BRICK),
}
for _c, _con, _wool in (("white", (207, 213, 214), (234, 236, 236)), ("light_gray", (125, 125, 115), (142, 142, 134)),
                        ("gray", (55, 58, 62), (63, 68, 71)), ("black", (10, 11, 16), (21, 21, 26)),
                        ("brown", (96, 60, 32), (114, 72, 41)), ("red", (142, 33, 33), (161, 39, 35)),
                        ("orange", (224, 97, 1), (241, 118, 20)), ("yellow", (241, 175, 21), (249, 198, 40)),
                        ("lime", (94, 169, 24), (112, 185, 26)), ("green", (73, 91, 36), (85, 110, 28)),
                        ("cyan", (21, 119, 136), (21, 138, 145)), ("light_blue", (36, 137, 199), (58, 175, 217)),
                        ("blue", (45, 47, 143), (53, 57, 157)), ("purple", (100, 32, 156), (122, 42, 173)),
                        ("magenta", (169, 48, 159), (190, 69, 180)), ("pink", (214, 101, 143), (238, 141, 172))):
    BLOCKS[_c + "_concrete"] = (_con, SMOOTH)
    BLOCKS[_c + "_wool"] = (_wool, NOISE)
for _c, _t in (("white", (210, 178, 161)), ("orange", (162, 84, 38)), ("yellow", (186, 133, 35)), ("pink", (162, 78, 79)),
               ("red", (143, 61, 47)), ("brown", (77, 51, 36)), ("gray", (58, 42, 36)), ("blue", (74, 60, 91)),
               ("green", (76, 83, 42)), ("light_gray", (135, 107, 98))):
    BLOCKS[_c + "_terracotta"] = (_t, SMOOTH)
SKINNABLE = [n for n in BLOCKS if n.endswith(("_concrete", "_wool", "_terracotta")) and n != "blue_terracotta"] + [
    "gold_block", "smooth_quartz", "stripped_spruce_log", "birch_planks", "deepslate_tiles", "polished_deepslate"]
# people, for scale: one block of legs, one of body + head
GUIDES = ["lime", "yellow", "red", "purple", "light_blue", "white"]
for _c in GUIDES + ["blue"]:
    BLOCKS["body_" + _c] = (BLOCKS[_c + "_wool"][0], SMOOTH, None, [(.22, 0, .36, .78, .5, .64), (.27, .5, .27, .73, .95, .73)])
BLOCKS["legs"] = ((44, 48, 70), SMOOTH, None, [(.27, 0, .37, .73, 1, .63)])
ID = {name: i + 1 for i, name in enumerate(BLOCKS)}
ID["air"] = 0


def palette():
    out = np.zeros((len(BLOCKS) + 1, 21), dtype=np.float32)
    for name, spec in BLOCKS.items():
        rgb, pat, *rest = spec
        glow, boxes, alpha = (rest + [None, None, 1][len(rest):])
        g, boxes = glow or (0, 0, 0), boxes or FULL
        flat = [v for b in boxes for v in b] + [0] * (12 - 6 * len(boxes))
        out[ID[name]] = [*render3d.linear(rgb), *g, alpha, pat, len(boxes), *flat]
    return out


X, Z = np.meshgrid(np.arange(N) - HALF, np.arange(N) - HALF, indexing="ij")
RAD = np.hypot(X, Z)


def noise(scale, seed, octaves=3):
    """Smooth value noise in 0..1 over the whole map."""
    rng = np.random.default_rng(seed)
    total, amp, out = 0, 1, np.zeros((N, N))
    for o in range(octaves):
        s = scale / 2 ** o
        k = int(N / s) + 3
        grid = rng.random((k, k))
        fx, fz = np.arange(N) / s, np.arange(N) / s
        ix, iz = fx.astype(int), fz.astype(int)
        tx, tz = fx - ix, fz - iz
        tx, tz = (tx * tx * (3 - 2 * tx))[:, None], (tz * tz * (3 - 2 * tz))[None]
        g = (grid[ix][:, iz] * (1 - tx) * (1 - tz) + grid[ix + 1][:, iz] * tx * (1 - tz)
             + grid[ix][:, iz + 1] * (1 - tx) * tz + grid[ix + 1][:, iz + 1] * tx * tz)
        out += g * amp
        total += amp
        amp *= .5
    return out / total


def lab(rgb):
    """CIE Lab, so skin colours land on the block that looks closest."""
    c = (np.asarray(rgb, float) / 255) ** 2.2
    xyz = c @ np.array([[.4124, .2126, .0193], [.3576, .7152, .1192], [.1805, .0722, .9505]]) / [.95, 1, 1.089]
    f = np.cbrt(xyz)
    return np.stack([116 * f[..., 1] - 16, 500 * (f[..., 0] - f[..., 1]), 200 * (f[..., 1] - f[..., 2])], -1)


def smooth(a, b, x):
    t = np.clip((x - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


class Hub:
    def __init__(self, seed):
        self.g = np.zeros((N, NY, N), dtype=np.uint8)
        self.rng = np.random.default_rng(seed)
        self.h = np.zeros((N, N), dtype=int)

    # --- basics ---
    def put(self, x, y, z, b):
        x, y, z = int(round(x)) + HALF, int(round(y)) + BASE, int(round(z)) + HALF
        if 0 <= x < N and 0 <= y < NY and 0 <= z < N:
            self.g[x, y, z] = ID[b]

    def at(self, x, y, z):
        return self.g[int(x) + HALF, int(y) + BASE, int(z) + HALF]

    def fill(self, x0, y0, z0, x1, y1, z1, b):
        (x0, x1), (y0, y1), (z0, z1) = sorted((x0, x1)), sorted((y0, y1)), sorted((z0, z1))
        self.g[max(0, x0 + HALF):x1 + HALF + 1, max(0, y0 + BASE):y1 + BASE + 1, max(0, z0 + HALF):z1 + HALF + 1] = ID[b]

    def mask(self, m, y0, y1, b):
        """Fills y0..y1 wherever the N x N map m is true."""
        i, k = np.nonzero(m)
        self.g[i, max(0, y0 + BASE):y1 + BASE + 1, k] = ID[b]

    def mix(self, m, y, blocks):
        """Random pick per column, for floors and rock that should not look flat."""
        i, k = np.nonzero(m)
        self.g[i, y + BASE, k] = np.array([ID[b] for b in blocks])[self.rng.integers(0, len(blocks), len(i))]

    def solid(self, inside, x0, y0, z0, x1, y1, z1, b):
        """Fills the box wherever inside(x, y, z) is true (arrays in, bools out)."""
        x, y, z = np.meshgrid(np.arange(x0, x1 + 1), np.arange(y0, y1 + 1), np.arange(z0, z1 + 1), indexing="ij")
        m = inside(x, y, z)
        x, y, z = x[m] + HALF, y[m] + BASE, z[m] + HALF
        ok = (x >= 0) & (x < N) & (y >= 0) & (y < NY) & (z >= 0) & (z < N)
        self.g[x[ok], y[ok], z[ok]] = ID[b]

    # --- land ---
    def land(self, h, rock=1.6):
        """Terrain from a height map (h = y of the first air block). Steep parts show rock."""
        self.h = h = h.round().astype(int)
        gx, gz = np.gradient(h.astype(float))
        steep = np.hypot(gx, gz) > rock
        n = noise(9, 71)
        ys = np.arange(NY)[None, :, None] - BASE
        top = h[:, None, :]
        g = self.g
        g[np.broadcast_to(ys < top, g.shape)] = ID["stone"]
        band = np.broadcast_to((ys < top) & ((ys + (n * 14).astype(int)[:, None, :]) % 11 < 3), g.shape)
        g[band] = ID["andesite"]
        deep = np.broadcast_to(ys < np.minimum(top - 1, -14 + (n * 8)[:, None, :]), g.shape)
        g[deep] = ID["deepslate"]
        snowy = np.broadcast_to((ys < top) & (ys >= top - 2) & ~steep[:, None, :], g.shape)
        g[snowy] = ID["snow_block"]

    def spruce(self, x, z, h=None, y=None):
        h = h or int(self.rng.integers(9, 19))
        y = self.h[x + HALF, z + HALF] if y is None else y
        self.fill(x, y, z, x, y + h - 2, z, "spruce_log")
        r0 = h * .27 + .6
        for i in range(2, h + 1):
            t = (i - 2) / (h - 2)
            r = r0 * (1 - t) * (1 if i % 3 else .62) + (.4 if i < h else 0)
            k = int(r + 1)
            self.solid(lambda a, b, c: (np.hypot(a - x, c - z) <= r) & ~((a == x) & (c == z) & (b < y + h - 1)),
                       x - k, y + i, z - k, x + k, y + i, z + k, "spruce_leaves")
            if i % 3 == 0 or i == h:
                self.solid(lambda a, b, c: (np.hypot(a - x, c - z) <= r + .2) & (np.hypot(a - x, c - z) > r * .35 - .1)
                           & ((a * 7 + c * 13 + b) % 5 > 0), x - k, y + i + 1, z - k, x + k, y + i + 1, z + k, "snow")

    def forest(self, where, n, seed=3, hmin=9, hmax=20):
        rng = np.random.default_rng(seed)
        gx, gz = np.gradient(self.h.astype(float))
        ok = where & (np.hypot(gx, gz) < 1.8) & (noise(34, seed + 40, 2) > .42)
        spots = np.argwhere(ok)
        used = []
        for i in rng.permutation(len(spots))[:n * 6]:
            a, c = spots[i]
            if len(used) >= n:
                break
            if 5 < a < N - 6 and 5 < c < N - 6 and all((a - p) ** 2 + (c - q) ** 2 > 22 for p, q in used):
                used.append((a, c))
                self.spruce(int(a) - HALF, int(c) - HALF, int(rng.integers(hmin, hmax)))

    # --- town pieces ---
    def lamp(self, x, z, y=0, h=5, light="lantern", wood="spruce_fence", cap="spruce_slab"):
        self.put(x, y, z, "polished_deepslate")
        self.fill(x, y + 1, z, x, y + h - 1, z, wood)
        for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1), (0, 0)):
            self.put(x + dx, y + h, z + dz, cap)
        self.put(x + 1, y + h - 1, z, light)
        self.put(x - 1, y + h - 1, z, light)

    def person(self, x, z, y=0, colour="blue"):
        self.put(x, y, z, "legs")
        self.put(x, y + 1, z, "body_" + colour)

    def guides(self, x, z, r=7, y=0, a0=200, a1=340, plinth="polished_deepslate"):
        """The six NPC guides in an arc north of the spawn point, with room to walk between."""
        for i, c in enumerate(GUIDES):
            a = math.radians(a0 + (a1 - a0) * i / 5)
            px, pz = round(x + r * math.cos(a)), round(z + r * math.sin(a))
            self.put(px, y, pz, plinth)
            self.person(px, pz, y + 1, c)

    def house(self, x, z, w, d, y=0, wall=5, roof="light_blue_concrete", body="calcite", frame="dark_oak_log",
              along="x", base="stone_bricks", dig=0, light="yellow_stained_glass"):
        """Timber-frame house centred on x, z: w wide (x), d deep (z), steep roof with its ridge along x or z."""
        x0, x1, z0, z1 = x - w // 2, x + w // 2, z - d // 2, z + d // 2
        self.fill(x0, y - 1 - dig, z0, x1, y - 1, z1, base)
        self.fill(x0, y, z0, x1, y + wall, z1, body)
        self.fill(x0 + 1, y, z0 + 1, x1 - 1, y + wall, z1 - 1, "air")
        self.fill(x0, y, z0, x1, y, z1, base)
        for a in (x0, x1):
            for c in (z0, z1):
                self.fill(a, y, c, a, y + wall, c, frame)
        for yy in (y + wall,):
            for c in (z0, z1):
                self.fill(x0, yy, c, x1, yy, c, frame)
            for a in (x0, x1):
                self.fill(a, yy, z0, a, yy, z1, frame)
        for a in range(x0 + 2, x1 - 1, 3):
            for c in (z0, z1):
                self.fill(a, y + 2, c, a, y + 3, c, light)
        for c in range(z0 + 2, z1 - 1, 3):
            for a in (x0, x1):
                self.fill(a, y + 2, c, a, y + 3, c, light)
        half = (d if along == "x" else w) // 2 + 1
        for i in range(half + 1):
            yy = y + wall + 1 + i + max(0, i - half // 2) // 2
            lo = y + wall + 1 + i - 1 + max(0, i - 1 - half // 2) // 2
            for s in (-1, 1):
                if along == "x":
                    self.fill(x0 - 1, lo + (i == 0), z + s * (half - i), x1 + 1, yy, z + s * (half - i), roof)
                else:
                    self.fill(x + s * (half - i), lo + (i == 0), z0 - 1, x + s * (half - i), yy, z1 + 1, roof)
            if i < half:            # gable walls
                k = half - i - 1
                for e in ((x0, x1) if along == "x" else (z0, z1)):
                    if along == "x":
                        self.fill(e, yy, z - k, e, yy, z + k, body if k else frame)
                    else:
                        self.fill(x - k, yy, e, x + k, yy, e, body if k else frame)
        ridge = y + wall + 1 + half + max(0, half - half // 2) // 2
        for e in ((x0, x1) if along == "x" else (z0, z1)):
            for i in (0, 1):
                self.put(e if along == "x" else x, y + wall + 2 + i, z if along == "x" else e, light)
        if along == "x":
            self.fill(x0 - 1, ridge + 1, z, x1 + 1, ridge + 1, z, "snow")
        else:
            self.fill(x, ridge + 1, z0 - 1, x, ridge + 1, z1 + 1, "snow")
        self.fill(x0 + 2, y + wall, z0 + 2, x0 + 2, ridge + 2, z0 + 2, "bricks")
        return ridge

    def board(self, x, z, y=0, axis="z", face=1, h=9, frame="dark_oak_log", panel="deepslate_tiles", accent="gold_block"):
        """Leaderboard monument, 7 wide: frame, dark panel, lit rows, gold crown."""
        for i in range(-3, 4):
            a, c = (x + i, z) if axis == "x" else (x, z + i)
            self.fill(a, y, c, a, y + h, c, frame if abs(i) == 3 else panel)
            self.put(a, y + h + 1, c, accent if abs(i) < 2 else frame)
            fa, fc = (a, c + face) if axis == "x" else (a + face, c)
            self.put(fa, y, fc, "polished_deepslate")
        for r in range(5):
            for i in range(-2, 2 - r % 2):
                a, c = (x + i, z) if axis == "x" else (x, z + i)
                if r % 1 == 0 and (i + r) % 4:
                    self.put(a, y + h - 1 - r * 2 + (r > 3), c, "gold_block" if r == 0 else "light_blue_concrete") if r < 4 else None
        a, c = (x, z)
        self.put(a, y + h + 2, c, "gold_block")

    def portal(self, x, z, kind, y=0, axis="z", w=2, h=7):
        """A walk-in portal arch. kind: wild, nether or end."""
        frame, fill, ground = {"wild": ("oak_planks", "light_blue_stained_glass", "grass_block"),
                               "nether": ("crying_obsidian", "nether_portal", "netherrack"),
                               "end": ("end_stone", "obsidian", "end_stone")}[kind]
        for i in range(-w - 1, w + 2):
            for j in range(h + 1):
                a, c = (x + i, z) if axis == "x" else (x, z + i)
                edge = abs(i) == w + 1 or j == h
                self.put(a, y + j, c, frame if edge else fill)
                if edge:
                    for s in (-1, 1):
                        self.put(*((a, y + j, c + s) if axis == "x" else (a + s, y + j, c)), "polished_deepslate" if j < h else frame)
        self.solid(lambda a, b, c: (np.hypot(a - x, c - z) < w + 4) & ((a * 5 + c * 3) % 7 > 1), x - 8, y - 1, z - 8, x + 8, y - 1, z + 8, ground)
        self.put(x, y + h + 1, z, "sea_lantern")

    def banner(self, x, y, z, h, colour="light_blue", w=3, axis="x"):
        for i in range(w):
            for j in range(h - (0 if i % 2 == (w // 2) % 2 and i == w // 2 else 1)):
                a, c = (x + i - w // 2, z) if axis == "x" else (x, z + i - w // 2)
                self.put(a, y - j, c, colour + "_wool" if not (i == w // 2 and 1 < j < 4) else "gold_block")

    def column(self, x, z, y, h, r=1.5, b="quartz_pillar"):
        k = int(r + 1)
        for yy0, yy1, rr, bb in ((y, y, r + .9, "smooth_quartz"), (y + 1, y + h - 2, r, b), (y + h - 1, y + h - 1, r + .9, "smooth_quartz")):
            self.solid(lambda a, q, c: np.hypot(a - x, c - z) <= rr, x - k - 1, yy0, z - k - 1, x + k + 1, yy1, z + k + 1, bb)

    def dome(self, x, y, z, r, b, rib=None, squash=1.0, shell=1.4):
        def f(a, q, c):
            d = np.sqrt((a - x) ** 2 + ((q - y) / squash) ** 2 + (c - z) ** 2)
            return (d <= r + .3) & (d > r - shell) & (q >= y)
        k, t = int(r + 1), int(r * squash + 1)
        self.solid(f, x - k, y, z - k, x + k, y + t, z + k, b)
        if rib:
            def ribs(a, q, c):
                ang = np.degrees(np.arctan2(c - z, a - x)) % 45
                w = 70 / np.maximum(np.hypot(a - x, c - z), 1)
                return f(a, q, c) & ((ang < w / 2) | (ang > 45 - w / 2))
            self.solid(ribs, x - k, y, z - k, x + k, y + t, z + k, rib)

    def ring(self, x, z, r0, r1, y, b, y1=None):
        self.solid(lambda a, q, c: (np.hypot(a - x, c - z) <= r1 + .3) & (np.hypot(a - x, c - z) > r0 - .3),
                   int(x - r1 - 1), y, int(z - r1 - 1), int(x + r1 + 1), y if y1 is None else y1, int(z + r1 + 1), b)

    def plaza(self, x, z, r, y=-1, inlay="blue_ice", spokes=12):
        """Pale stone circle with an ice-blue compass set into it."""
        d, ang = np.hypot(X - x, Z - z), np.degrees(np.arctan2(Z - z, X - x)) % (360 / spokes)
        self.mix(d <= r + .3, y, ["calcite", "calcite", "polished_diorite", "diorite"])
        for q in (r - 1, r * .72, r * .42):
            self.mask(abs(d - q) < .8, y, y, "polished_deepslate" if q == r - 1 else inlay)
        w = 40 / np.maximum(d, 1)
        self.mask((d < r * .72) & (d > r * .42) & ((ang < w) | (ang > 360 / spokes - w)), y, y, inlay)

    def road(self, x0, z0, x1, z1, w=3, y=-1, edge="polished_deepslate", mid=("calcite", "polished_diorite", "andesite")):
        """Flat road, any angle."""
        L = math.hypot(x1 - x0, z1 - z0)
        ux, uz = (x1 - x0) / L, (z1 - z0) / L
        t, s = (X - x0) * ux + (Z - z0) * uz, abs((X - x0) * -uz + (Z - z0) * ux)
        on = (t >= 0) & (t <= L)
        self.mix(on & (s <= w), y, mid)
        self.mask(on & (s > w) & (s <= w + 1), y, y, edge)

    def stairs(self, x0, x1, z, y0, y1, dz=-1, b="smooth_quartz", under="stone_bricks", tread=1):
        """A flight along z, one block up per tread blocks."""
        for i in range((y1 - y0) * tread):
            y = y0 + i // tread
            self.fill(x0, y0 - 2, z + dz * i, x1, y - 1, z + dz * i, under)
            self.fill(x0, y, z + dz * i, x1, y, z + dz * i, b)

    # --- players as statues ---
    def statue(self, skin, x, y, z, s=1, arm_up=False, head_only=False):
        """A standing statue from a real 64x64 player skin, s blocks per pixel, facing south. Returns the raised hand."""
        im = np.asarray(Image.open(SKINS / skin).convert("RGBA")).astype(int)
        cols = lab([BLOCKS[n][0] for n in SKINNABLE])
        ids = [ID[n] for n in SKINNABLE]

        def part(u, v, w, h, d, ox, oy, oz, flip=False, over=None):
            """Box part of the skin at texture u, v; ox, oy, oz = its low corner in pixels."""
            for i in range(w):
                for j in range(h):
                    for k in range(d):
                        if 0 < i < w - 1 and 0 < j < h - 1 and 0 < k < d - 1:
                            continue
                        if k == d - 1:
                            tu, tv = u + d + i, v + d + h - 1 - j                      # front
                        elif k == 0:
                            tu, tv = u + 2 * d + w + (w - 1 - i), v + d + h - 1 - j    # back
                        elif i == 0:
                            tu, tv = u + k, v + d + h - 1 - j
                        elif i == w - 1:
                            tu, tv = u + d + w + (d - 1 - k), v + d + h - 1 - j
                        elif j == h - 1:
                            tu, tv = u + d + i, v + k
                        else:
                            tu, tv = u + d + w + i, v + k
                        px = im[tv, tu]
                        if over:
                            o = im[tv + over[1], tu + over[0]]
                            px = o if o[3] > 128 else px
                        b = ids[int(((cols - lab(px[:3])) ** 2).sum(-1).argmin())]
                        jj = h - 1 - j if flip else j
                        kk = d - 1 - k if flip else k
                        a0, b0, c0 = x + HALF + (ox + i) * s, y + BASE + (oy + jj) * s, z + HALF + (oz + kk) * s
                        self.g[a0:a0 + s, b0:b0 + s, c0:c0 + s] = b
        if head_only:
            part(0, 0, 8, 8, 8, -4, 0, -4, over=(32, 0))
            return None
        part(0, 16, 4, 12, 4, -4, 0, -2, over=(0, 16))
        part(16, 48, 4, 12, 4, 0, 0, -2, over=(-16, 0))
        part(16, 16, 8, 12, 4, -4, 12, -2, over=(0, 16))
        part(32, 48, 4, 12, 4, 4, 12, -2, over=(16, 0))
        if arm_up:
            part(40, 16, 4, 12, 4, -8, 20, -2, flip=True, over=(0, 16))
        else:
            part(40, 16, 4, 12, 4, -8, 12, -2, over=(0, 16))
        part(0, 0, 8, 8, 8, -4, 24, -4, over=(32, 0))
        return x - 6 * s, y + 32 * s, z

    def gavel(self, p, axis, handle, hl=50, hr=2.2, r=9, half=14, wood="dark_oak_planks", grip="stripped_dark_oak_log"):
        """A gavel: head centred on p with its long axis along `axis`, handle leaving the head along `handle`."""
        p, a, hd = np.array(p, float), np.array(axis, float), np.array(handle, float)
        a, hd = a / np.linalg.norm(a), hd / np.linalg.norm(hd)
        k = int(half + r + 3)
        lo, hi = (p - k).round().astype(int), (p + k).round().astype(int)

        def cyl(t0, t1, rad, o, ax):
            def f(x, y, z):
                q = [x - o[0], y - o[1], z - o[2]]
                t = q[0] * ax[0] + q[1] * ax[1] + q[2] * ax[2]
                d2 = q[0] ** 2 + q[1] ** 2 + q[2] ** 2 - t * t
                return (t >= t0) & (t <= t1) & (d2 <= rad * rad)
            return f
        e = p + hd * hl
        l2, h2 = np.minimum(p, e).round().astype(int) - 5, np.maximum(p, e).round().astype(int) + 5
        self.solid(cyl(0, hl, hr, p, hd), *l2, *h2, grip)
        for t in (hl * .30, hl * .36, hl - 2):
            self.solid(cyl(t, t + 2, hr + .9, p, hd), *l2, *h2, "gold_block")
        self.solid(cyl(-half, half, r, p, a), *lo, *hi, wood)
        self.solid(cyl(-half * .42, half * .42, r - 1.2, p, a), *lo, *hi, wood)
        for t0, t1, rad, b in ((-half, -half + 2, r + 1, "stripped_dark_oak_log"), (half - 2, half, r + 1, "stripped_dark_oak_log"),
                               (-half * .5 - 1.4, -half * .5 + .6, r + .9, "gold_block"), (half * .5 - .6, half * .5 + 1.4, r + .9, "gold_block")):
            self.solid(cyl(t0, t1, rad, p, a), *lo, *hi, b)


def tablet(hub, x, z, state, axis="x", y=0, w=11, h=20, face=1, icon=None):
    """A law: a standing stone slab. active = lit blue carving, vetoed = snapped with red cracks, blank = next one."""
    rng = np.random.default_rng(abs(x * 31 + z))
    half = w // 2

    def cell(i, j, k, b):
        if axis == "x":
            hub.put(x + i, y + j, z + k, b)
        else:
            hub.put(x + k, y + j, z + i, b)
    for i in range(-half - 1, half + 2):
        for k in range(-2, 3):
            cell(i, 0, k, "polished_deepslate")
    for i in range(-half, half + 1):
        top = h - (abs(i) > half - 1) - (abs(i) > half - 2)
        cut = top if state != "vetoed" else int(h * .52 + i * .7 + rng.integers(-1, 2))
        for j in range(1, min(top, cut) + 1):
            for k in (-1, 0, 1):
                edge = abs(i) == half or j >= top - 1
                cell(i, j, k, "polished_diorite" if edge else ("calcite" if rng.random() < .8 else "diorite"))
        if state == "vetoed":
            cell(i, cut, 0, "magma_block")
            if rng.random() < .6:
                cell(i, cut - 1, face, "magma_block")
    if state == "vetoed":
        for _ in range(26):
            a, c = int(rng.integers(-half - 3, half + 4)), int(rng.integers(2, 7)) * face
            for j in range(int(rng.integers(1, 3))):
                cell(a, j, c, rng.choice(["calcite", "polished_diorite", "diorite"]))
        for i in range(4):
            cell(i - 3, 4 + i, face, "magma_block")
            cell(i, 8 - i - 1, face, "magma_block")
        return
    glow = "sea_lantern" if state == "active" else "polished_deepslate"
    for r, line in enumerate(icon or ["1111111", "0000000", "1111100", "0000000", "1111110", "0000000", "1110000"]):
        for c, bit in enumerate(line):
            if bit == "1":
                cell((c - len(line) // 2) * face, h - 5 - r, face, glow)


# ------------------------------------------------------------------------------------------ concepts
def colossus():
    """A 64-block statue of whoever is mayor right now, in their real skin, holding the gavel."""
    hub = Hub(1)
    ridge = smooth(74, 135, RAD) * (10 + 34 * noise(60, 5)) + noise(30, 6) * 3 * smooth(66, 80, RAD)
    ridge += 34 * np.exp(-(((X + 15) / 70) ** 2 + ((Z + 128) / 26) ** 2)) * (.6 + .6 * noise(26, 9))
    hub.land(ridge * (1 - .75 * smooth(70, 130, Z)) * smooth(48, 84, np.hypot(X * .8, Z - 74)))
    hub.plaza(0, 0, 58)
    # pedestal: three steps, a carved base, the office door
    for r, y0, y1, b in ((27, 0, 0, "polished_diorite"), (25, 1, 1, "polished_diorite"), (23, 2, 2, "smooth_quartz")):
        hub.solid(lambda a, q, c: (abs(a) <= r) & (abs(c) <= r) & (abs(a) + abs(c) <= r * 1.55), -r, y0, -r, r, y1, r, b)
    oct_ = lambda r: (lambda a, q, c: (abs(a) <= r) & (abs(c) <= r) & (abs(a) + abs(c) <= r * 1.5))  # noqa: E731
    hub.solid(oct_(18), -18, 3, -18, 18, 16, 18, "deepslate_tiles")
    hub.solid(oct_(19), -19, 3, -19, 19, 4, 19, "polished_deepslate")
    hub.solid(oct_(20), -20, 16, -20, 20, 17, 20, "smooth_quartz")
    hub.solid(oct_(19), -19, 15, -19, 19, 15, 19, "gold_block")
    hub.solid(oct_(17), -17, 18, -17, 17, 18, 17, "polished_diorite")
    for x in (-12, -7, 7, 12):
        hub.column(x, 19, 5, 10, .9)
    hub.fill(-3, 3, 18, 3, 10, 19, "gold_block")
    hub.fill(-2, 3, 17, 2, 9, 19, "yellow_stained_glass")
    hub.fill(-1, 3, 18, 1, 7, 19, "dark_oak_planks")
    hub.stairs(-5, 5, 27, 0, 3)
    for x in (-15, 15):
        hub.banner(x, 14, 20, 9, "light_blue")
    hx, hy, hz = hub.statue("mayor_v2.png", 0, 19, 0, s=2, arm_up=True)
    hub.gavel((hx, hy + 12, hz + 3), (0, 0, 1), (0, -1, 0), hl=19, hr=1.5, r=5.5, half=9)
    # avenue of past mayors: their heads on plinths, one more every month
    for i, skin in enumerate(["guide_wild_v2.png", "guide_clans_v2.png", "guide_shop_v2.png", "banker_v2.png", "postie_v2.png",
                              "guide_rules_v2.png"]):
        a = math.radians(-160 + 28 * i)
        x, z = round(46 * math.cos(a)), round(46 * math.sin(a))
        hub.solid(lambda p, q, c: (abs(p - x) <= 5) & (abs(c - z) <= 5), x - 5, 0, z - 5, x + 5, 0, z + 5, "polished_diorite")
        hub.fill(x - 3, 1, z - 3, x + 2, 7, z + 2, "deepslate_tiles")
        hub.fill(x - 4, 7, z - 4, x + 3, 7, z + 3, "gold_block" if i == 5 else "smooth_quartz")
        hub.statue(skin, x, 8, z, head_only=True)
    # curved colonnade behind them
    for i in range(23):
        a = math.radians(-172 + 164 * i / 22)
        hub.column(round(63 * math.cos(a)), round(63 * math.sin(a)), 0, 17, 1.4)
    ang = np.degrees(np.arctan2(Z, X))
    arc = (abs(RAD - 63) < 3) & (ang < -7) & (ang > -173)
    hub.mask(arc, -1, -1, "polished_deepslate")
    hub.mask(arc, 17, 18, "smooth_quartz")
    hub.mask(arc & (abs(RAD - 63) < 2), 19, 19, "light_blue_concrete")
    hub.mask(arc & (abs(RAD - 63) < 1), 20, 20, "snow_block")
    # arrival
    hub.road(0, 112, 0, 56, 5)
    hub.plaza(0, 82, 15, spokes=8)
    hub.fill(0, -1, 82, 0, -1, 82, "sea_lantern")
    hub.person(0, 82)
    hub.guides(0, 80, 10, a0=195, a1=345)
    for z in (62, 100, 108):
        for s in (-1, 1):
            hub.lamp(6 * s, z, light="soul_lantern")
    for i in range(16):
        a = math.radians(i * 22.5 + 11)
        hub.lamp(round(54 * math.cos(a)), round(54 * math.sin(a)), h=6)
    # east: portals, west: leaderboards, south corners: shop and clan hall
    for i, k in enumerate(("nether", "wild", "end")):
        hub.portal(53, -10 + i * 14 + 2, k)
        hub.board(-53, -10 + i * 14 + 2, axis="z")
    for x, z, w, d, roof in ((-36, 62, 15, 11, "light_blue_concrete"), (36, 62, 15, 11, "light_blue_concrete"), (-60, 44, 11, 13, "blue_concrete"),
                             (60, 44, 11, 13, "blue_concrete"), (-56, 66, 11, 9, "light_blue_concrete"), (57, 66, 11, 9, "light_blue_concrete"),
                             (-27, 80, 13, 11, "blue_concrete"), (27, 80, 13, 11, "blue_concrete")):
        hub.house(x, z, w, d, roof=roof, along="x" if w > d else "z", wall=6)
    hub.forest((RAD > 80) & (abs(X) > 9), 330)
    for x, z in ((-12, 36), (13, 30), (-30, 20), (24, -20), (4, 60), (-2, 70), (32, 34)):
        hub.person(x, z, 0, "red")
    return hub, {
        "hero": ((78, 58, 130), (3, 46, 0), 74, "sunset"), "spawn": ((0, 1.7, 89), (0, 38, 0), 100, "sunset"),
        "map": ((0, 100, 0), (0, 0, 0), -190, "morning")}


def summit():
    """A mountain capital: three terraces of town, one straight stair, the Capitol under the peak."""
    hub = Hub(2)
    d = np.hypot(X * 1.0, Z + 64)
    back = np.clip(-(Z + 78), 0, None)
    wild = smooth(78, 140, RAD) * (8 + 30 * noise(56, 15)) * (1 - .6 * smooth(40, 110, Z)) * smooth(56, 92, np.hypot(X, Z - 66))
    peak = np.maximum(0, 118 - np.hypot(X * .95, (Z + 124) * 1.1) * 1.25 + 26 * (noise(30, 21) - .5) + 9 * (noise(9, 22) - .5))
    shoulder = np.maximum(0, 74 - np.hypot((X - 74) * .9, (Z + 104)) * 1.2 + 22 * (noise(24, 23) - .5))
    shoulder2 = np.maximum(0, 66 - np.hypot((X + 82) * .9, (Z + 96)) * 1.15 + 22 * (noise(24, 24) - .5))
    rock = np.maximum.reduce([peak, shoulder, shoulder2, wild])
    level = np.select([d < 38, d < 64, d < 92], [42, 26, 12], 0)
    town = (Z > -86) & (d < 92)
    h = np.where(town, np.maximum(level, np.where((abs(X) > 60) | (Z < -72), rock, 0)), rock)
    hub.land(h)
    for r, y0, y1 in ((38, 26, 42), (64, 12, 26), (92, 0, 12)):          # retaining walls with buttresses
        face = (d < r) & (d > r - 2.2) & (Z > -72) & (hub.h == y1)
        hub.mask(face, y0 - 1, y1 - 1, "stone_bricks")
        hub.mask((d < r) & (d > r - 1.4) & (Z > -72) & (hub.h == y1), y1, y1, "polished_diorite")
        for i in range(-13, 14):
            a = math.radians(90 + i * 6.6)
            x, z = round((r + 1) * math.cos(a)), round((r + 1) * math.sin(a) - 64)
            if abs(x) > 9 and z > -70 and hub.at(x, y0, z) == 0:
                hub.fill(x - 1, y0, z, x + 1, y1 - 3, z, "polished_deepslate")
                hub.fill(x, y1 - 2, z, x, y1 - 2, z, "lantern")
    for lo, hi, y in ((0, 36, 42), (38, 62, 26), (64, 90, 12)):          # paved fronts
        band = (d < hi) & (d > lo) & (hub.h == y) & (Z > -76)
        hub.mix(band & ((d > hi - 9) | (abs(X) < 12)), y - 1, ["calcite", "polished_diorite", "diorite", "calcite"])
    for z, y0, y1 in ((-25, 26, 42), (0, 12, 26), (28, 0, 12)):
        z0 = z + (y1 - y0) - 1
        hub.stairs(-6, 6, z0, y0, y1)
        for s in (-1, 1):                                                 # stone sides with lamps
            for i in range(y1 - y0 + 1):
                hub.fill(s * 7, y0 - 1, z0 - i + 1, s * 8, y0 + i, z0 - i + 1, "polished_deepslate")
            hub.lamp(s * 8, z0 + 2, y0, 6, "lantern")
            hub.lamp(s * 8, z - 2, y1, 5, "lantern")
    # frozen waterfalls down both sides of the stair
    for s in (-1, 1):
        for x in range(17, 24):
            hub.fill(s * x, 41, -46, s * x, 41, -30, "blue_ice")
        for z in range(-34, 37):
            for x in range(17, 24):
                y = hub.h[s * x + HALF, z + HALF]
                prev = hub.h[s * x + HALF, z - 1 + HALF]
                hub.put(s * x, y - 1, z, "blue_ice" if (x + z) % 5 else "packed_ice")
                if prev > y:
                    for k in range(1 + (x % 3 == 0)):
                        hub.fill(s * x, y, z + k, s * x, prev - 1 - k * 3, z + k, "packed_ice" if x % 2 else "blue_ice")
        hub.solid(lambda a, q, c: np.hypot(a - s * 20, c - 36) < 7, s * 20 - 10, -1, 26, s * 20 + 10, -1, 46, "blue_ice")
        hub.ring(s * 20, 36, 7, 8, 0, "polished_diorite")
    # the Capitol
    y = 42
    hub.fill(-24, y, -78, 24, y + 1, -46, "polished_diorite")
    hub.stairs(-8, 8, -44, y, y + 2)
    hub.fill(-22, y + 2, -76, 22, y + 16, -52, "calcite")
    hub.fill(-23, y + 17, -77, 23, y + 18, -48, "smooth_quartz")
    hub.fill(-22, y + 19, -76, 22, y + 19, -50, "light_blue_concrete")
    for x in (-21, -15, -9, -4, 4, 9, 15, 21):
        hub.column(x, -49, y + 2, 15, 1.1)
    for x in (-18, -12, 12, 18):
        hub.fill(x - 1, y + 5, -52, x + 1, y + 12, -52, "yellow_stained_glass")
    hub.fill(-3, y + 2, -52, 3, y + 12, -52, "yellow_stained_glass")
    hub.fill(-2, y + 2, -52, 2, y + 8, -52, "dark_oak_planks")
    for i in range(9):                                                    # pediment
        hub.fill(-12 + i, y + 19 + i // 2, -51, 12 - i, y + 19 + i // 2, -48, "smooth_quartz")
    hub.fill(-2, y + 20, -47, 2, y + 21, -47, "gold_block")
    hub.solid(lambda a, q, c: np.hypot(a, c + 64) <= 13, -14, y + 19, -78, 14, y + 21, -50, "smooth_quartz")
    hub.solid(lambda a, q, c: (np.hypot(a, c + 64) <= 11.3) & (np.hypot(a, c + 64) > 9), -12, y + 22, -76, 12, y + 28, -52, "calcite")
    for i in range(12):
        a = math.radians(i * 30 + 15)
        hub.fill(round(11 * math.cos(a)), y + 23, round(11 * math.sin(a)) - 64, round(11 * math.cos(a)), y + 27, round(11 * math.sin(a)) - 64, "yellow_stained_glass")
    hub.ring(0, -64, 0, 13, y + 29, "smooth_quartz")
    hub.dome(0, y + 30, -64, 12, "light_blue_concrete", "gold_block", 1.05)
    hub.solid(lambda a, q, c: np.hypot(a, c + 64) <= 2.6, -3, y + 42, -67, 3, y + 45, -61, "smooth_quartz")
    hub.fill(0, y + 46, -64, 0, y + 53, -64, "gold_block")
    hub.fill(1, y + 50, -64, 6, y + 53, -64, "light_blue_wool")
    # town: rows of houses along each terrace
    roofs = ["light_blue_concrete", "blue_concrete", "deepslate_tiles", "light_blue_concrete"]
    n = 0
    for r, y, angs in ((53, 26, (-62, -45, -30, 30, 45, 62)), (79, 12, (-66, -54, -42, -31, -20, 20, 31, 42, 54, 66))):
        for a in angs:
            t = math.radians(90 + a)
            x, z = round(r * math.cos(t)), round(r * math.sin(t) - 64)
            if hub.h[x + HALF, z + HALF] == y and abs(abs(x) - 20) > 8:
                hub.house(x, z, 11 + 2 * (n % 2), 9 + 2 * (n % 3 == 0), y, 5 + 2 * (n % 3 == 1), roofs[n % 4], along="z" if n % 2 else "x", body="calcite" if n % 3 else "white_terracotta")
                n += 1
    # arrival plaza
    hub.plaza(0, 66, 28)
    hub.fill(0, -1, 62, 0, -1, 62, "sea_lantern")
    hub.person(0, 62)
    hub.guides(0, 60, 10, a0=195, a1=345)
    hub.road(0, 124, 0, 94, 4)
    for i, k in enumerate(("nether", "wild", "end")):
        hub.portal(38, 56 + i * 13, k)
        hub.board(-38, 56 + i * 13)
    for x, z, w, dd in ((-24, 100, 15, 11), (24, 100, 15, 11), (-54, 48, 13, 11), (54, 48, 13, 11), (-56, 68, 11, 13), (56, 68, 11, 13)):
        hub.house(x, z, w, dd, roof="blue_concrete" if w > 13 else "light_blue_concrete", wall=6, along="x" if w > dd else "z")
    for i in range(12):
        a = math.radians(i * 30 + 15)
        hub.lamp(round(26 * math.cos(a)), round(66 + 26 * math.sin(a)))
    hub.forest((d > 100) & (np.hypot(X, Z - 66) > 62) & (abs(X) > 7) & (hub.h < 74), 330)
    for x, z in ((-12, 60), (10, 56), (4, 90), (-3, 46)):
        hub.person(x, z, 0, "red")
    return hub, {"hero": ((66, 50, 112), (-2, 34, -40), 72, "morning"), "spawn": ((0, 1.7, 68), (0, 25, 0), 100, "morning"),
                 "map": ((0, 122, 0), (0, 0, 0), -200, "morning")}


def divide():
    """A city split by a glacier: west side keeps the law, east side vetoes it, the Capitol bridges the gap."""
    hub = Hub(3)
    edge = 27 + 7 * (noise(22, 31) - .5) + 4 * (noise(7, 32) - .5)
    ax = abs(X)
    hill = smooth(76, 138, RAD) * (6 + 30 * noise(50, 33))
    wall = np.clip((ax - edge + 14) / 14, 0, 1)                            # leaning, stepped cliff
    steps = np.select([wall >= 1, wall > .62, wall > .28], [0, -15, -31], -48)
    h = np.where(ax < edge, steps, hill)
    h = np.where((ax < edge - 14), -48 + 2 * noise(9, 34), h)
    hub.land(h, rock=2.5)
    floor = ax < edge - 13
    y = hub.h[floor]
    i, k = np.nonzero(floor)
    vein = abs(noise(26, 35) - .5) < .022
    hub.g[i, y + BASE - 1, k] = np.where(vein[floor], ID["sea_lantern"], np.where((i + k) % 7 > 0, ID["blue_ice"], ID["packed_ice"]))
    i, k = np.nonzero((abs(noise(19, 37) - .5) < .03) & (ax < edge + 3) & (ax > edge - 15))      # ice seams in the cliffs
    for q in range(-46, -2):
        hub.g[i, q + BASE, k] = np.where(hub.g[i, q + BASE, k] > 0, ID["packed_ice"], 0)
    # paved rims
    west, east = X < 0, X > 0
    rim = (ax >= edge) & (ax < 58) & (abs(Z) < 92) & (hub.h <= 3)
    hub.mask(rim, 0, 4, "air")
    hub.mix(rim, -1, ["calcite", "polished_diorite", "andesite", "diorite"])
    lip = rim & (ax < edge + 1.2)
    hub.mask(lip, 0, 0, "polished_deepslate")
    # main bridge, arrival platform
    hub.solid(lambda a, q, c: np.hypot(a, c - 74) <= 15.3 - np.maximum(0, -2 - q) * 1.0, -16, -14, 58, 16, -2, 90, "stone_bricks")
    hub.plaza(0, 74, 15, spokes=8)
    hub.ring(0, 74, 15, 15.6, 0, "polished_deepslate")
    hub.road(0, 60, 0, -40, 4, mid=("calcite", "polished_diorite"))
    hub.fill(-5, -3, -40, 5, -2, 60, "stone_bricks")
    for s in (-1, 1):
        for z in range(-38, 60):
            hub.put(s * 5, 0, z, "stone_bricks" if z % 6 else "polished_deepslate")
        for z in range(-30, 58, 12):
            hub.fill(s * 5, 0, z, s * 5, 5, z, "polished_deepslate")
            hub.put(s * 5, 6, z, "lantern" if s < 0 else "soul_lantern")
            hub.put(s * 5, 6, z, "shroomlight" if s < 0 else "sea_lantern")
            hub.put(s * 5, 7, z, "polished_deepslate")
    for z in (20,):                                                       # crossing: arches down to the river
        hub.fill(-34, -1, z - 3, 34, -1, z + 3, "polished_diorite")
        hub.fill(-34, -3, z - 3, 34, -2, z + 3, "stone_bricks")
        for s in (-1, 1):
            for x in range(8, 30):
                hub.put(s * x, 0, z - 3, "stone_bricks")
                hub.put(s * x, 0, z + 3, "stone_bricks")
    hub.fill(-5, -1, 17, 5, -1, 23, "polished_diorite")
    hub.fill(-5, 0, 17, 5, 0, 23, "air")
    for z in (20, 74 - 6):
        hub.solid(lambda a, q, c: (abs(a) <= 4 + np.maximum(0, q + 12) * .12) & (abs(c - z) <= 3), -7, -50, z - 4, 7, -3, z + 4, "stone_bricks")
        hub.fill(-5, -46, z - 4, 5, -43, z + 4, "polished_deepslate")
    # Capitol across the canyon
    def body(a, q, c):
        arch = np.hypot(a, (q + 34) * .8) < 22
        return (abs(a) <= 38) & (abs(c + 54) <= 13) & ~((q < -5) & arch)
    hub.solid(body, -38, -44, -67, 38, -2, -41, "stone_bricks")
    hub.fill(-38, -1, -68, 38, -1, -40, "polished_diorite")
    for x0, x1, b, roof, light in ((-36, -11, "white_terracotta", "red_terracotta", "yellow_stained_glass"), (11, 36, "calcite", "light_blue_concrete", "sea_lantern")):
        hub.fill(x0, 0, -65, x1, 17, -44, b)
        hub.fill(x0 - 1, 9, -66, x1 + 1, 9, -43, "polished_deepslate")
        for i in range(12):
            hub.fill(x0 - 1, 18 + i, -66 + i, x1 + 1, 18 + i, -43 - i, roof)
        for x in range(x0 + 3, x1 - 1, 5):
            for yy in (2, 11):
                hub.fill(x, yy, -44, x + 1, yy + 4, -44, light)
                hub.fill(x, yy, -65, x + 1, yy + 4, -65, light)
        for x in range(x0, x1 + 1, 5):
            hub.fill(x, 0, -43, x, 17, -43, "dark_oak_log" if x < 0 else "polished_deepslate")
    for x0, x1, b, cap, light in ((-10, -1, "white_terracotta", "red_terracotta", "yellow_stained_glass"), (0, 10, "calcite", "light_blue_concrete", "sea_lantern")):
        hub.fill(x0, 0, -64, x1, 52, -42, b)
        hub.fill(x0, 34, -65, x1, 35, -41, "gold_block")
        hub.fill(x0, 17, -65, x1, 18, -41, "polished_deepslate")
        for yy in (21, 27):
            for x in (x0 + 2, x0 + 6):
                hub.fill(x, yy, -42, x + 1, yy + 4, -42, light)
        for i in range(12):
            w = 11 - i
            hub.fill(max(x0 - 1, -w) if x0 < 0 else 0, 53 + i * 2, -64 + i, -1 if x0 < 0 else w, 54 + i * 2, -42 - i, cap)
    hub.solid(lambda a, q, c: np.hypot(a, q - 43) <= 7.4, -8, 35, -41, 8, 51, -41, "polished_deepslate")
    hub.solid(lambda a, q, c: (np.hypot(a, q - 43) <= 6.3), -7, 36, -41, 0, 50, -41, "yellow_stained_glass")
    hub.solid(lambda a, q, c: (np.hypot(a, q - 43) <= 6.3), 0, 36, -41, 7, 50, -41, "sea_lantern")
    for i in range(7):                                                    # vote dial: the needle leans to the side that's winning
        hub.fill(round(-i * .55), 40 + i, -40, round(-i * .55) + (i < 4), 40 + i, -40, "polished_deepslate")
    hub.fill(-1, 38, -40, 1, 39, -40, "gold_block")
    hub.fill(-3, 0, -42, 3, 9, -42, "dark_oak_planks")
    hub.fill(-4, 0, -41, -4, 11, -41, "gold_block")
    hub.fill(4, 0, -41, 4, 11, -41, "gold_block")
    hub.fill(-4, 11, -41, 4, 11, -41, "gold_block")
    # two vote beacons
    for s, fire, trim in ((-1, "shroomlight", "red_terracotta"), (1, "sea_lantern", "light_blue_concrete")):
        x, z = s * 42, 20
        hub.solid(lambda a, q, c: np.hypot(a - x, c - z) <= 5.2 - q * .09, x - 6, 0, z - 6, x + 6, 26, z + 6, "stone_bricks")
        hub.ring(x, z, 0, 6, 27, "polished_deepslate")
        hub.ring(x, z, 5, 6, 28, trim, 29)
        rng = np.random.default_rng(5)
        for a in range(-4, 5):
            for c in range(-4, 5):
                t = 10 * max(0, 1 - math.hypot(a, c) / 4.6) + rng.random() * 3
                if math.hypot(a, c) < 4.4:
                    hub.fill(x + a, 28, z + c, x + a, 28 + int(t), z + c, fire if rng.random() < .75 else ("yellow_stained_glass" if s < 0 else "light_blue_stained_glass"))
        hub.fill(x - 1, 0, z + (0), x + 1, 0, z, "stone_bricks")
        for yy in (8, 17):
            hub.ring(x, z, 5, 5.4, yy, trim)
    # houses on the rims and hanging on the ledges
    n = 0
    for s, roofs, light, body_ in ((-1, ["red_terracotta", "orange_terracotta", "brown_terracotta"], "yellow_stained_glass", "white_terracotta"),
                                   (1, ["light_blue_concrete", "blue_concrete", "cyan_terracotta"], "sea_lantern", "calcite")):
        for z in (-26, -8, 38, 52, 68, 84):
            hub.house(s * 42, z, 13, 11, 0, 5 + 3 * (n % 2), roofs[n % 3], body_, along="x" if n % 2 else "z", light=light)
            n += 1
        for z in (-30, -14, 2, 34, 46, 60):
            hub.house(s * 56, z + 4, 11, 11, 0, 5, roofs[(n + 1) % 3], body_, along="z", light=light)
            n += 1
        for y0, off, zs in ((-15, 20, (-24, -6, 8, 36, 52)), (-31, 16, (-16, 32, 46))):
            for z in zs:
                x = s * off
                hub.fill(x - 6, y0 - 1, z - 6, x + 6, y0 - 1, z + 6, "spruce_planks")
                for a, c in ((-5, -5), (5, -5), (-5, 5), (5, 5)):
                    hub.fill(x + a, y0 - 8, z + c, x + a, y0 - 2, z + c, "spruce_log")
                hub.house(x + s * 1, z, 9, 9, y0, 4, roofs[n % 3], body_, along="z", light=light)
                n += 1
        for z in range(-34, 90, 11):
            hub.lamp(s * 33, z, 0, 5, "lantern" if s < 0 else "soul_lantern")
    hub.fill(0, -1, 78, 0, -1, 78, "sea_lantern")
    hub.person(0, 78)
    hub.guides(0, 78, 10, a0=195, a1=345)
    for i, k in enumerate(("nether", "wild", "end")):                      # portals at the far end of the crossing
        hub.portal(70, 6 + i * 14, k)
        hub.board(-70, 6 + i * 14)
    hub.forest((RAD > 84) & (ax > edge + 6) & ~((ax < 76) & (abs(Z) < 92)), 260)
    for x, z in ((1, 40), (-2, 6), (2, -18), (12, 20), (-14, 21), (36, 30), (-36, 44)):
        hub.person(x, z, 0, "red")
    return hub, {"hero": ((13, 52, 134), (0, 15, 0), 80, "night"), "spawn": ((0, 1.7, 86), (0, 17, -10), 100, "night"),
                 "map": ((0, 122, 0), (0, 0, 0), -200, "morning")}


FONT = {"L": "10000 10000 10000 10000 10000 10000 11111", "A": "01110 10001 10001 11111 10001 10001 10001",
        "W": "10001 10001 10001 10101 10101 11011 10001"}


def broken_law():
    """A gavel the size of a ship has just smashed a law. The four laws of the month stand around the crater."""
    hub = Hub(4)
    hill = smooth(88, 142, RAD) * (8 + 34 * noise(54, 43)) * (1 - .5 * smooth(80, 140, Z))
    bowl = np.where(RAD < 58, -np.ceil((58 - RAD) / 3).clip(0, 10), 0)
    bowl = np.where(RAD < 28, -10, bowl)
    hub.land(np.where(RAD < 88, bowl, hill), rock=9)
    d = RAD
    seat = (d < 58.5) & (d >= 28)
    i, k = np.nonzero(seat)
    row = np.floor((58 - d) / 3)
    hub.g[i, hub.h[seat] + BASE - 1, k] = np.where((58 - d - row * 3)[seat] < 1, ID["polished_deepslate"], ID["polished_diorite"])
    hub.mix((d < 28), -11, ["deepslate_tiles", "polished_deepslate", "deepslate_bricks", "deepslate_tiles"])
    hub.mix((d >= 58.5) & (d < 76), -1, ["calcite", "calcite", "polished_diorite", "diorite"])
    hub.mask(abs(d - 59.5) < 1, 0, 0, "polished_deepslate")
    hub.mask(abs(d - 75.5) < 1, -1, -1, "polished_deepslate")
    hub.mask(abs(d - 67) < .8, -1, -1, "blue_ice")
    # cracks running out from the hit
    rng = np.random.default_rng(12)
    for q in range(9):
        a = q * 40 + rng.random() * 18
        x = z = 0.
        for t in range(74):
            a += rng.normal() * 9
            x += math.cos(math.radians(a))
            z += math.sin(math.radians(a))
            if t < 14 or math.hypot(x, z) > 72:
                continue
            xi, zi = round(x), round(z)
            y = hub.h[xi + HALF, zi + HALF] - 1
            for dx, dz in ((0, 0), (1, 0), (0, 1)) if t < 46 else ((0, 0),):
                yy = hub.h[xi + dx + HALF, zi + dz + HALF] - 1
                hub.put(xi + dx, yy, zi + dz, "sea_lantern" if (t + q) % 6 == 0 and dx + dz == 0 else "blue_ice")
    # the law: a giant slab, tilted to face the arrivals, snapped where the gavel landed
    t = math.radians(48)
    su, cu = math.sin(t), math.cos(t)
    oy, oz = 7, 2
    x, y, z = np.meshgrid(np.arange(-34, 35), np.arange(-16, 34), np.arange(-34, 36), indexing="ij")
    v = (z - oz) * cu - (y - oy) * su                                     # along the slab, + = toward the viewer
    n = (z - oz) * su + (y - oy) * cu                                     # out of the slab
    crack = np.minimum.reduce([abs(x * .9 + 5 * np.sin(v * .45) + 2 - .25 * v), abs(x * .35 - v - 8 + 3 * np.sin(x * .5)), abs(-x * .5 - v - 11 + 2.5 * np.sin(x * .6))])
    hitd = np.hypot(x - 1, v + 9)
    inside = (abs(x) <= 30) & (abs(v) <= 23) & (n <= 0) & (n > -6)
    gap = crack < np.clip(3.2 - hitd * .07, .8, 3)
    hub_ = lambda m, b: hub.g.__setitem__((x[m] + HALF, y[m] + BASE, z[m] + HALF), ID[b])  # noqa: E731
    hub_((abs(x) <= 28) & (abs(v) <= 21) & (n <= -6) & (y >= -10) & (z > -26), "deepslate_bricks")
    hub_(inside, "calcite")
    hub_(inside & ((x * 7 + y * 3 + z * 5) % 11 == 0), "polished_diorite")
    hub_(inside & ((abs(x) > 27.5) | (abs(v) > 20.5)), "polished_diorite")
    hub_(inside & (abs(x) > 25.4) & (abs(x) < 26.6) & (abs(v) < 19) | inside & (abs(v) > 18) & (abs(v) < 19.2) & (abs(x) < 26.6), "gold_block")
    for i, ch in enumerate("LAW"):
        for r, line in enumerate(FONT[ch].split()):
            for c, bit in enumerate(line):
                if bit == "1":
                    u0, v0 = -22 + i * 16 + c * 2.4, 0 + r * 2.3
                    hub_(inside & (n > -2) & (x >= u0) & (x < u0 + 2.4) & (v >= v0) & (v < v0 + 2.3), "deepslate_tiles")
    hub_(inside & gap, "air")
    hub_(inside & gap & (n < -3), "shroomlight")
    # rubble
    for _ in range(150):
        a, r = rng.random() * math.tau, 20 + rng.random() * 14
        xx, zz = round(r * math.cos(a)), round(r * math.sin(a))
        y0 = hub.h[xx + HALF, zz + HALF]
        s = int(rng.integers(0, 3))
        if zz < 20:
            hub.fill(xx, y0, zz, xx + s, y0 + int(rng.integers(0, 3)), zz + int(rng.integers(0, 2)), rng.choice(["calcite", "polished_diorite", "diorite"]))
    # the gavel
    axis = np.array([.42, -.86, -.12])
    handle = np.array([.86, .42, -.10])
    handle -= axis * handle.dot(axis) / axis.dot(axis)
    c = np.array([-7, 34, -6])
    hub.gavel(c, axis, handle, hl=66, hr=3.2, r=13, half=20)
    a = axis / np.linalg.norm(axis)
    front = np.array([0, 0, 1.]) - a * a[2]
    front /= np.linalg.norm(front)
    side = np.cross(a, front)
    for w in (-6, 0, 6):                                                  # lit windows: the mayor's office is in the head
        for du in np.arange(-1.5, 2, .5):
            for dv in np.arange(-3, 3.5, .5):
                p = c + side * (w + du) + a * dv
                for q in np.arange(9, 14, .5):
                    r = p + front * q
                    if hub.at(*np.round(r)) != 0:
                        hub.put(*r, "yellow_stained_glass")
    # the four laws of the month, on the rim
    for deg, state in ((-150, "active"), (-116, "active"), (-64, "blank"), (-30, "vetoed")):
        q = math.radians(deg)
        tablet(hub, round(67 * math.cos(q)), round(67 * math.sin(q)), state, w=13, h=26, axis="x")
    # arrival
    hub.road(0, 118, 0, 62, 5)
    hub.fill(0, -1, 68, 0, -1, 68, "sea_lantern")
    hub.person(0, 68)
    hub.guides(0, 68, 10, a0=200, a1=340, plinth="polished_deepslate")
    hub.mask((abs(X) < 5) & (Z > 28) & (Z < 59), 0, 1, "air")
    for i in range(24):
        q = math.radians(i * 15 + 7.5)
        if abs(math.cos(q)) > .15 or math.sin(q) < 0:
            hub.lamp(round(72 * math.cos(q)), round(72 * math.sin(q)), h=6, light="soul_lantern")
    for i, k in enumerate(("nether", "wild", "end")):
        a_ = math.radians(-6 + i * 13)
        hub.portal(round(70 * math.cos(a_)), round(70 * math.sin(a_)), k)
        hub.board(-round(70 * math.cos(a_)), round(70 * math.sin(a_)))
    n = 0
    for deg in (34, 47, 60, 73, 107, 120, 133, 146, -10 - 170 + 16, 16):
        q = math.radians(deg)
        hub.house(round(87 * math.cos(q)), round(87 * math.sin(q)), 13, 11, 0, 5 + 2 * (n % 2), ["light_blue_concrete", "blue_concrete", "deepslate_tiles"][n % 3], along="x" if n % 2 else "z")
        n += 1
    hub.forest((RAD > 97) & (abs(X) > 8), 330)
    for x, z in ((-12, 62), (14, 63), (3, 80), (-3, 96), (-30, 60)):
        hub.person(x, z, 0, "red")
    return hub, {"hero": ((30, 50, 112), (6, 21, -8), 80, "dusk"), "spawn": ((0, 1.7, 76), (0, 20, 0), 100, "dusk"),
                 "map": ((0, 122, 0), (0, 0, 0), -200, "morning")}


def vault():
    """A hidden city inside a glacier: closed in, no edges to blend, lit by crystals and one shaft of daylight."""
    hub = Hub(5)
    g = hub.g
    ys = np.arange(NY) - BASE
    n1, n2 = noise(26, 51), noise(10, 52)
    cz, ry = -6, 62
    for j, y in enumerate(ys):
        col = "deepslate" if y < 4 else "packed_ice"
        g[:, j, :] = ID[col]
        r = np.sqrt((X / 78) ** 2 + ((Z - cz) / 92) ** 2 + (max(0, y) / ry) ** 2) + (n1 - .5) * .22 + (n2 - .5) * .10 + .02 * math.sin(y * .7)
        band = (np.floor(y + n1 * 26) % 13)
        layer = np.where(band < 5, ID["blue_ice"], np.where(band < 6, ID["snow_block"], ID["packed_ice"]))
        layer = np.where(y + n2 * 14 < 12, np.where(n1 * 9 % 1 < .3, ID["andesite"], ID["deepslate"]), layer)
        g[:, j, :] = layer
        if y >= -4:
            g[:, j, :][r < 1] = 0
    shaft = np.hypot(X, Z - 4) < 15 + 3 * (n2 - .5)
    hub.mask(shaft, 30, NY - BASE - 1, "air")
    # floor: frozen lake with light under the ice, islands for the town
    inside = g[:, BASE + 2, :] == 0
    hub.mask(inside, -4, -4, "deepslate")
    hub.mask(inside & (abs(noise(22, 55) - .5) < .02), -4, -4, "sea_lantern")
    hub.mask(inside, -3, -3, "blue_ice")
    hub.mask(inside & (noise(17, 56) > .6), -3, -3, "packed_ice")
    hub.mask(inside & (abs(noise(24, 57) - .5) < .018), -3, -3, "sea_lantern")
    shore = inside & ((abs(X) > 44 + 6 * (n1 - .5)) | (Z < -52) | (Z > 58))
    hub.mask(shore, -3, -1, "stone_bricks")
    hub.mix(shore, -1, ["calcite", "polished_diorite", "andesite", "diorite"])
    hub.mask(np.hypot(X, Z - 4) < 26, -3, -2, "stone_bricks")
    hub.plaza(0, 4, 26)
    hub.road(0, 72, 0, 30, 4)
    hub.road(0, -22, 0, -56, 4)
    hub.road(-50, 4, -26, 4, 3)
    hub.road(50, 4, 26, 4, 3)
    # centre: the Veto Crystal under the daylight
    hub.solid(lambda a, q, c: np.hypot(a, c - 4) <= 9 - q * 2, -10, 0, -6, 10, 2, 14, "polished_deepslate")

    def shard(x, y, z, dx, dy, dz, ln, r, glow="sea_lantern", shell="light_blue_stained_glass"):
        a = np.array([dx, dy, dz], float)
        a /= np.linalg.norm(a)
        k = int(ln + r + 1)

        def f(rad, tip):
            def inner(p, q, s):
                t = (p - x) * a[0] + (q - y) * a[1] + (s - z) * a[2]
                d2 = (p - x) ** 2 + (q - y) ** 2 + (s - z) ** 2 - t * t
                rr = np.where(t > ln * tip, rad * (ln - t) / (ln * (1 - tip)), rad)
                return (t > -1) & (t < ln) & (np.sqrt(np.maximum(d2, 0)) <= rr)
            return inner
        hub.solid(f(r, .62), x - k, y - 2, z - k, x + k, y + k, z + k, shell)
        hub.solid(f(r * .55, .6), x - k, y - 2, z - k, x + k, y + k, z + k, glow)
    shard(0, 3, 4, .05, 1, 0, 21, 3.6)
    shard(-3, 3, 6, -.6, 1, .2, 13, 2.6)
    shard(4, 3, 3, .65, 1, .1, 14, 2.6)
    shard(1, 3, 1, .1, 1, -.6, 11, 2.2)
    # Capitol cut into the north wall
    zf = -78
    hub.fill(-32, 0, zf - 10, 32, 46, zf - 1, "calcite")
    hub.mask((abs(X) <= 34) & (Z >= zf) & (Z < -56), 0, 50, "air")
    hub.mix((abs(X) <= 34) & (Z >= zf) & (Z < -50), -1, ["calcite", "polished_diorite"])
    hub.fill(-32, 0, zf - 1, 32, 48, zf - 1, "calcite")
    hub.fill(-30, 0, zf, 30, 2, zf + 7, "polished_diorite")
    hub.stairs(-10, 10, zf + 10, 0, 3)
    for y0, hgt, xs in ((3, 19, (-28, -20, -12, -5, 5, 12, 20, 28)), (26, 14, (-20, -12, -5, 5, 12, 20))):
        for x in xs:
            hub.column(x, zf + 4, y0, hgt, 1.6)
    hub.fill(-31, 22, zf, 31, 24, zf + 7, "smooth_quartz")
    hub.fill(-31, 25, zf + 6, 31, 25, zf + 7, "gold_block")
    hub.fill(-23, 40, zf, 23, 41, zf + 7, "smooth_quartz")
    for i in range(12):
        hub.fill(-23 + 2 * i, 42 + i, zf, 23 - 2 * i, 42 + i, zf + 5, "smooth_quartz")
    hub.solid(lambda a, q, c: np.hypot(a, q - 46) < 3.2, -4, 42, zf + 6, 4, 50, zf + 6, "gold_block")
    for x in (-24, -16, 16, 24):
        hub.fill(x - 1, 6, zf - 1, x + 1, 17, zf - 1, "yellow_stained_glass")
    for x in (-16, -8, 8, 16):
        hub.fill(x - 1, 28, zf - 1, x + 1, 37, zf - 1, "yellow_stained_glass")
    hub.fill(-3, 26, zf - 1, 3, 37, zf - 1, "yellow_stained_glass")
    hub.fill(-4, 3, zf - 1, 4, 18, zf - 1, "gold_block")
    hub.fill(-3, 3, zf - 1, 3, 16, zf - 1, "yellow_stained_glass")
    hub.fill(-2, 3, zf - 1, 2, 11, zf - 1, "dark_oak_planks")
    for x in (-24, 24):
        hub.banner(x, 21, zf + 8, 14, "light_blue", 5)
    # houses on the shore and on wooden ledges up the walls
    roofs, k = ["light_blue_concrete", "deepslate_tiles", "blue_concrete", "cyan_terracotta"], 0
    for s in (-1, 1):
        for z in (-38, -24, 26, 40):
            hub.house(s * 54, z, 13, 11, 0, 5 + 2 * (k % 2), roofs[k % 4], "spruce_planks" if k % 3 == 1 else "calcite", along="z" if k % 2 else "x")
            k += 1
        for y0, off, zs in ((17, 60, (-30, -12, 8, 28, 46)), (32, 52, (-22, 0, 22))):
            for z in zs:
                x = s * off
                hub.fill(x - 6, y0 - 1, z - 7, x + 6, y0 - 1, z + 7, "spruce_planks")
                hub.fill(x - 6, y0, z - 7, x + 6, y0 + 12, z + 7, "air")
                for c in (-6, 0, 6):
                    for q in range(6):
                        hub.fill(x - s * (5 - q), y0 - 2 - q, z + c, x + s * 8, y0 - 2 - q, z + c, "spruce_log")
                for c in range(-7, 8, 2):
                    hub.put(x - s * 6, y0, z + c, "spruce_fence")
                hub.house(x + s * 2, z, 9, 9, y0, 4, roofs[k % 4], "calcite" if k % 3 else "spruce_planks", along="z")
                hub.put(x - s * 6, y0 + 1, z - 7, "lantern")
                k += 1
            for z0, z1 in zip(zs, zs[1:]):                                # rope bridges along the wall
                for z in range(z0 + 7, z1 - 6):
                    sag = round(1.5 * math.sin(math.pi * (z - z0 - 7) / max(1, z1 - z0 - 14)))
                    hub.fill(s * off - 1, y0 - 1 - sag, z, s * off + 1, y0 - 1 - sag, z, "spruce_slab")
    # icicles, hanging lanterns, crystals on the walls
    rng = np.random.default_rng(8)
    ceil = np.where(g[:, BASE + 24:, :] != 0, 1, 0).argmax(1) + 24
    open_ = (g[:, BASE + 24, :] == 0) & (ceil > 24) & ~(np.hypot(X, Z - 4) < 22)
    spots = np.argwhere(open_)
    for q in rng.permutation(len(spots))[:260]:
        a, c = spots[q] - HALF
        y1, ln = int(ceil[a + HALF, c + HALF]), int(rng.integers(5, 19))
        r0 = ln / 7
        for j in range(ln):
            r = r0 * (1 - j / ln)
            hub.solid(lambda p, q_, s: np.hypot(p - a, s - c) <= r, a - 3, y1 - j, c - 3, a + 3, y1 - j, c + 3, "packed_ice" if q % 3 else "blue_ice")
    for q in rng.permutation(len(spots))[:120]:
        a, c = spots[q] - HALF
        if math.hypot(a - 30, c - 56) < 24:                               # keep the render camera's view clear
            continue
        y1, ln = int(ceil[a + HALF, c + HALF]), int(rng.integers(8, 30))
        if y1 - ln > 14 and not g[a + HALF, BASE + y1 - ln - 1:BASE + y1 - 2, c + HALF].any():
            hub.fill(a, y1 - ln + 1, c, a, y1 + 1, c, "iron_chain")
            hub.put(a, y1 - ln, c, "shroomlight" if q % 4 == 0 else "lantern")
    for x, y, z, dx, dy, dz, ln, r in ((-46, 0, 50, .7, 1, -.3, 18, 3.4), (-50, 0, 54, 1, .6, -.5, 13, 2.6), (44, 0, 56, -.6, 1, -.4, 20, 3.6), (49, 0, 58, -1, .5, -.2, 12, 2.6),
                                       (-44, 0, -52, .4, 1, .4, 20, 3.4), (44, 0, -52, -.4, 1, .4, 22, 3.6), (-50, 0, -50, .9, .7, .3, 13, 2.5), (49, 0, -48, -.9, .7, .3, 12, 2.5)):
        shard(x, y, z, dx, dy, dz, ln, r, glow="amethyst_block" if x * z > 0 else "sea_lantern", shell="light_blue_stained_glass")
    # arrival, boards, portals
    hub.solid(lambda a, q, c: np.hypot(a, c - 60) <= 13, -14, -3, 46, 14, -2, 74, "stone_bricks")
    hub.plaza(0, 60, 13, spokes=8)
    hub.mask(np.hypot(X, Z - 60) < 13, 0, 24, "air")
    hub.fill(0, -1, 62, 0, -1, 62, "sea_lantern")
    hub.person(0, 62)
    hub.guides(0, 61, 9, a0=195, a1=345)
    for i, kind in enumerate(("nether", "wild", "end")):
        hub.portal(47, -8 + i * 12, kind)
        hub.board(-47, -8 + i * 12)
    for i in range(12):
        a = math.radians(i * 30 + 15)
        hub.lamp(round(23 * math.cos(a)), round(4 + 23 * math.sin(a)), h=6)
    for z in (36, 46, -30, -40, -50):
        for s in (-1, 1):
            hub.lamp(s * 6, z, h=5)
    for x, z in ((3, 40), (-3, 30), (14, 10), (-16, -4), (2, -40), (30, 4), (-34, 5)):
        hub.person(x, z, 0, "red")
    cut = g.copy()
    cut[:, BASE + 15:, :] = 0
    return hub, {"hero": ((30, 36, 58), (-4, 10, -30), 92, "cave"), "spawn": ((0, 1.7, 70), (0, 17, 0), 100, "cave"),
                 "map": ((0, 120, 0), (0, 0, 0), -200, "morning", {"grid": cut})}


CONCEPTS = {"colossus": colossus, "summit": summit, "divide": divide, "broken-law": broken_law, "vault": vault}


def main():
    draft = "--draft" in sys.argv
    names = [a for a in sys.argv[1:] if a in CONCEPTS] or list(CONCEPTS)
    only = [a[2:] for a in sys.argv if a in ("--hero", "--spawn", "--map")]
    out = HERE / "renders"
    out.mkdir(exist_ok=True)
    for name in names:
        hub, shots = CONCEPTS[name]()
        print(name)
        views = {}
        for shot, spec in shots.items():
            if only and shot not in only:
                continue
            cam, look, fov, mood, *opt = spec
            opt = opt[0] if opt else {}
            grid = opt.get("grid", hub.g)
            if id(grid) not in views:
                views = {id(grid): render3d.View(grid, palette(), BASE - 1)}
            off = np.array([HALF, BASE, HALF])
            size = (1000, 1000) if shot == "map" else (1600, 900)
            if draft:
                size = (size[0] // 2, size[1] // 2)
            path = out / f"{name}-{shot}.jpg"
            views[id(grid)].shot(path, np.array(cam) + off + .5, np.array(look) + off + .5, fov, mood, size, 5 if draft else 32,
                                 opt.get("exposure", 1), opt.get("fog", 1))


if __name__ == "__main__":
    main()
