#!/usr/bin/env python3
"""Ten Christmas hub concepts, built from real Minecraft blocks and rendered (sketch quality).

    python3 spawn/concepts/concepts.py      -> spawn/concepts/renders/NN-name.png

These are concept sketches for picking a direction, not final builds. The picked one gets its own
full generator like spawn/build_xmas_hub.py (concept 1).
"""
import math
import random
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent))
import render  # noqa: E402

R, H = 36, 46
SURF = 5
G = SURF + 1
NPC_COLOURS = ["lime_concrete", "yellow_concrete", "red_concrete", "purple_concrete", "light_blue_concrete",
               "white_concrete"]


def mc(b):
    return b if ":" in b else "minecraft:" + b


class Scene:
    def __init__(self, seed=1):
        self.b = {}
        self.rng = random.Random(seed)

    def put(self, x, y, z, b):
        if -R <= x <= R and -R <= z <= R and 0 <= y < H:
            self.b[(x, y, z)] = mc(b)

    def get(self, x, y, z):
        return self.b.get((x, y, z), "minecraft:air")

    def fill(self, x0, y0, z0, x1, y1, z1, b):
        for x in range(min(x0, x1), max(x0, x1) + 1):
            for y in range(min(y0, y1), max(y0, y1) + 1):
                for z in range(min(z0, z1), max(z0, z1) + 1):
                    self.put(x, y, z, b)

    def clear(self, x0, y0, z0, x1, y1, z1):
        for x in range(min(x0, x1), max(x0, x1) + 1):
            for y in range(min(y0, y1), max(y0, y1) + 1):
                for z in range(min(z0, z1), max(z0, z1) + 1):
                    self.b.pop((x, y, z), None)

    # ground and floors
    def ground(self, top="snow_block", water_from=None):
        for x in range(-R, R + 1):
            for z in range(-R, R + 1):
                self.fill(x, 0, z, x, SURF - 2, z, "stone")
                self.put(x, SURF - 1, z, "dirt")
                if water_from is not None and z >= water_from:
                    self.put(x, SURF - 1, z, "sand")
                    self.put(x, SURF, z, "ice" if (x * 3 + z) % 9 else "packed_ice")
                else:
                    self.put(x, SURF, z, top)

    def disc(self, cx, cz, r, y, b, r_in=-1):
        for x in range(cx - int(r) - 1, cx + int(r) + 2):
            for z in range(cz - int(r) - 1, cz + int(r) + 2):
                d = math.hypot(x - cx, z - cz)
                if r_in < d <= r + 0.3:
                    self.put(x, y, z, b)

    def plaza(self, cx, cz, r):
        for x in range(cx - r - 1, cx + r + 2):
            for z in range(cz - r - 1, cz + r + 2):
                d = math.hypot(x - cx, z - cz)
                if d <= r + 0.3:
                    b = "light_blue_concrete" if d > r - 1 else ("blue_ice" if abs(d - r * 0.6) < 0.6 else
                                                                 ("polished_diorite" if (x + 2 * z) % 7 else "smooth_quartz"))
                    self.put(x, SURF, z, b)

    def path(self, x0, z0, x1, z1, w=1, b="packed_ice"):
        if x0 == x1:
            for z in range(min(z0, z1), max(z0, z1) + 1):
                for dx in range(-w, w + 1):
                    self.put(x0 + dx, SURF, z, b)
        else:
            for x in range(min(x0, x1), max(x0, x1) + 1):
                for dz in range(-w, w + 1):
                    self.put(x, SURF, z0 + dz, b)

    def snow_dust(self, p=0.3, keep_clear=lambda x, z: False):
        for x in range(-R, R + 1):
            for z in range(-R, R + 1):
                if self.get(x, SURF, z) == "minecraft:snow_block" and self.get(x, G, z) == "minecraft:air" \
                        and not keep_clear(x, z) and self.rng.random() < p:
                    self.put(x, G, z, "snow[layers=1]")

    # props
    def lamp(self, x, z, h=4, light="soul_lantern", base=None):
        base = base if base is not None else G
        self.fill(x, base, z, x, base + h - 2, z, "spruce_fence")
        self.put(x, base + h - 1, z, "spruce_planks")
        self.put(x, base + h, z, "snow[layers=1]")
        self.put(x + 1, base + h - 2, z, "%s[hanging=true]" % light)
        self.put(x - 1, base + h - 2, z, "%s[hanging=true]" % light)
        self.put(x + 1, base + h - 1, z, "spruce_trapdoor[half=top]")
        self.put(x - 1, base + h - 1, z, "spruce_trapdoor[half=top]")

    def npc(self, x, z, colour, y=None, pedestal=True):
        """A guide on a pedestal: legs, body in the guide colour, head."""
        y = G if y is None else y
        if pedestal:
            for dx in (-1, 0, 1):
                for dz in (-1, 0, 1):
                    self.put(x + dx, y, z + dz, "polished_deepslate_slab[type=bottom]")
            self.put(x, y, z, colour)
            y += 1
        self.put(x, y, z, "blue_concrete")
        self.put(x, y + 1, z, colour)
        self.put(x, y + 2, z, "brown_terracotta" if (x + z) % 2 else "white_terracotta")

    def board(self, x, z, axis="x", top="gold_block", y=None):
        """A leaderboard board: blue ice panel with quartz posts, gold crown, a podium in front."""
        y = G if y is None else y
        for i in range(-3, 4):
            px, pz = (x + i, z) if axis == "x" else (x, z + i)
            self.fill(px, y, pz, px, y + 6, pz, "quartz_pillar" if abs(i) == 3 else "blue_ice")
            self.put(px, y + 7, pz, top)
        self.put(x, y + 8, z, top)

    def spruce(self, x, z, h=8, base=None):
        base = G if base is None else base
        self.fill(x, base, z, x, base + h - 1, z, "spruce_log")
        for i in range(2, h + 1):
            y = base + i
            r = max(0, int((h - i) * 0.45 + (1 if i % 2 == 0 else 0)))
            for dx in range(-r, r + 1):
                for dz in range(-r, r + 1):
                    if abs(dx) + abs(dz) <= r + 0.5 and (dx or dz or i >= h):
                        if self.get(x + dx, y, z + dz) == "minecraft:air":
                            self.put(x + dx, y, z + dz, "spruce_leaves")
        self.put(x, base + h + 1, z, "spruce_leaves")
        for dx in range(-5, 6):
            for dz in range(-5, 6):
                for y in range(base + h + 2, base, -1):
                    if self.get(x + dx, y - 1, z + dz).startswith("minecraft:spruce_leaves"):
                        if self.get(x + dx, y, z + dz) == "minecraft:air":
                            self.put(x + dx, y, z + dz, "snow[layers=2]")
                        break

    def forest(self, n, avoid, hmin=7, hmax=11):
        spots = []
        for _ in range(n * 6):
            if len(spots) >= n:
                break
            x, z = self.rng.randint(-R + 2, R - 2), self.rng.randint(-R + 2, R - 2)
            if avoid(x, z) or any(abs(x - a) < 6 and abs(z - b) < 6 for a, b in spots):
                continue
            spots.append((x, z))
            self.spruce(x, z, self.rng.randint(hmin, hmax))

    def xmas_tree(self, cx, cz, top=20, r0=7.0, base=None, lights=True):
        base = G if base is None else base
        self.fill(cx, base, cz, cx, base + top - 2, cz, "spruce_log")
        tiers = [(2, 0.45), (0.38, 0.7), (0.62, 0.9), (0.82, 1.0)]
        starts = [2, int(top * 0.38), int(top * 0.62), int(top * 0.82)]
        ends = [int(top * 0.5), int(top * 0.74), int(top * 0.9), top]
        radii = [r0, r0 * 0.75, r0 * 0.52, r0 * 0.3]
        for y0, y1, rr in zip(starts, ends, radii):
            for i in range(y0, y1 + 1):
                r = rr * (1 - (i - y0) / (y1 - y0 + 2)) + 0.5
                for x in range(-int(r0) - 1, int(r0) + 2):
                    for z in range(-int(r0) - 1, int(r0) + 2):
                        d = math.hypot(x, z)
                        if d <= r and self.get(cx + x, base + i, cz + z) != "minecraft:spruce_log":
                            b = "spruce_leaves"
                            if lights and d > r - 1.2 and self.rng.random() < 0.18:
                                b = self.rng.choice(["red_concrete", "gold_block", "light_blue_concrete",
                                                     "glowstone", "sea_lantern", "red_concrete"])
                            self.put(cx + x, base + i, cz + z, b)
        sy = base + top + 1
        for d in range(-1, 2):
            self.put(cx + d, sy, cz, "gold_block")
            self.put(cx, sy + d, cz, "gold_block")
            self.put(cx, sy, cz + d, "gold_block")
        self.put(cx, sy, cz, "glowstone")
        cols = ["red_wool", "green_wool", "light_blue_wool", "white_wool", "purple_wool", "yellow_wool"]
        for k in range(10):
            a = k / 10 * 2 * math.pi
            x, z = cx + round((r0 + 0.8) * math.cos(a)), cz + round((r0 + 0.8) * math.sin(a))
            if self.get(x, base, z) == "minecraft:air":
                self.put(x, base, z, cols[k % 6])
                self.put(x, base + 1, z, "light_weighted_pressure_plate")

    def present(self, x, z, c, y=None):
        y = G if y is None else y
        self.put(x, y, z, c)
        self.put(x, y + 1, z, "light_weighted_pressure_plate")

    def candy_cane(self, x, z, east=True, y=None):
        y = G if y is None else y
        for i in range(5):
            self.put(x, y + i, z, "red_concrete" if i % 2 else "white_concrete")
        s = 1 if east else -1
        self.put(x, y + 5, z, "red_concrete")
        self.put(x + s, y + 5, z, "white_concrete")
        self.put(x + s, y + 4, z, "red_concrete")

    def snowman(self, x, z, facing="south"):
        self.put(x, G, z, "snow_block")
        self.put(x, G + 1, z, "snow_block")
        self.put(x, G + 2, z, "carved_pumpkin[facing=%s]" % facing)
        self.put(x, G + 3, z, "black_carpet")

    def house(self, x0, z0, x1, z1, wall="spruce_planks", frame="spruce_log", roof="dark_oak", h=4,
              door="south", glass="light_blue_stained_glass", base=None, snow=True, trim=None):
        base = G if base is None else base
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                self.put(x, base - 1, z, "spruce_planks")
                if x in (x0, x1) or z in (z0, z1):
                    for y in range(base, base + h):
                        corner = x in (x0, x1) and z in (z0, z1)
                        self.put(x, y, z, frame if corner else wall)
                    if trim:
                        self.put(x, base + h - 1, z, trim)
        for x in range(x0 + 2, x1 - 1, 3):
            for z in (z0, z1):
                self.put(x, base + 1, z, glass)
                self.put(x, base + 2, z, glass)
        for z in range(z0 + 2, z1 - 1, 3):
            for x in (x0, x1):
                self.put(x, base + 1, z, glass)
                self.put(x, base + 2, z, glass)
        mx, mz = (x0 + x1) // 2, (z0 + z1) // 2
        dx, dz = {"south": (mx, z1), "north": (mx, z0), "east": (x1, mz), "west": (x0, mz)}[door]
        self.clear(dx, base, dz, dx, base + 1, dz)
        self.gable(x0, z0, x1, z1, base + h, roof, snow, along="x" if (x1 - x0) >= (z1 - z0) else "z")
        self.put(dx + (1 if door in ("south", "north") else 0), base + 2,
                 dz + (0 if door in ("south", "north") else 1), "soul_lantern")

    def gable(self, x0, z0, x1, z1, y0, roof="dark_oak", snow=True, along="x"):
        stair = roof + "_stairs" if roof not in ("red_wool", "white_wool") else roof
        if along == "x":
            n = (z1 - z0) // 2 + 1
            for i in range(n + 1):
                for x in range(x0 - 1, x1 + 2):
                    a, b = z0 - 1 + i, z1 + 1 - i
                    if a > b:
                        continue
                    self.put(x, y0 + i, a, stair + ("[facing=south]" if "stairs" in stair else ""))
                    self.put(x, y0 + i, b, stair + ("[facing=north]" if "stairs" in stair else ""))
                    if x in (x0, x1):
                        for z in range(a + 1, b):
                            self.put(x, y0 + i, z, "spruce_planks")
                    if snow and (x + i) % 3 and self.get(x, y0 + i + 1, a) == "minecraft:air":
                        self.put(x, y0 + i + 1, a, "snow[layers=1]")
                        self.put(x, y0 + i + 1, b, "snow[layers=1]")
        else:
            n = (x1 - x0) // 2 + 1
            for i in range(n + 1):
                for z in range(z0 - 1, z1 + 2):
                    a, b = x0 - 1 + i, x1 + 1 - i
                    if a > b:
                        continue
                    self.put(a, y0 + i, z, stair + ("[facing=east]" if "stairs" in stair else ""))
                    self.put(b, y0 + i, z, stair + ("[facing=west]" if "stairs" in stair else ""))
                    if z in (z0, z1):
                        for x in range(a + 1, b):
                            self.put(x, y0 + i, z, "spruce_planks")
                    if snow and (z + i) % 3 and self.get(a, y0 + i + 1, z) == "minecraft:air":
                        self.put(a, y0 + i + 1, z, "snow[layers=1]")
                        self.put(b, y0 + i + 1, z, "snow[layers=1]")

    def stall(self, x, z, colour="red_wool"):
        for (dx, dz) in [(-2, -1), (2, -1), (-2, 1), (2, 1)]:
            self.fill(x + dx, G, z + dz, x + dx, G + 2, z + dz, "spruce_fence")
        for dx in range(-3, 4):
            for dz in range(-2, 3):
                self.put(x + dx, G + 3, z + dz, colour if dx % 2 else "white_wool")
        self.fill(x - 1, G, z + 1, x + 1, G, z + 1, "barrel")
        self.put(x, G + 1, z + 1, "soul_lantern")

    def portal(self, x, z, frame, axis="z", inner="water", h=6, half=2):
        for y in range(G, G + h + 1):
            for d in range(-half - 1, half + 2):
                px, pz = (x, z + d) if axis == "z" else (x + d, z)
                edge = abs(d) == half + 1 or y == G + h
                self.put(px, y, pz, frame if edge else inner)

    def string_lights(self, a, b, y, sag=2):
        (x0, z0), (x1, z1) = a, b
        n = max(abs(x1 - x0), abs(z1 - z0))
        for i in range(n + 1):
            t = i / n
            x, z = round(x0 + (x1 - x0) * t), round(z0 + (z1 - z0) * t)
            yy = y - round(sag * 4 * t * (1 - t))
            self.put(x, yy, z, ["red_stained_glass", "glowstone", "lime_stained_glass", "light_blue_stained_glass"][i % 4]
                     if i % 2 == 0 else "chain")


# --- The concepts ------------------------------------------------------------------------
def c02_snow_globe():
    s = Scene(2)
    s.ground()
    s.plaza(0, 0, 30)
    # the globe's plinth: a deep blue base with a gold band
    s.disc(0, 0, 21, G, "blue_concrete")
    s.disc(0, 0, 21, G + 1, "gold_block")
    s.disc(0, 0, 21, G + 2, "blue_concrete")
    s.disc(0, 0, 20, G + 2, "snow_block")
    base = G + 3
    # glass dome (half sphere), see-through ice blue
    for x in range(-21, 22):
        for z in range(-21, 22):
            for y in range(0, 22):
                d = math.sqrt(x * x + z * z + (y * 1.0) ** 2)
                if 19.4 < d <= 20.4 and not (abs(x) <= 1 and z > 0 and y < 4):
                    s.put(x, base + y, z, "light_blue_stained_glass" if (x + y + z) % 5 else "white_stained_glass")
    # inside: a tiny village around a tree, and the mayor's hall
    s.xmas_tree(0, 2, top=13, r0=4.5, base=base)
    s.house(-6, -14, 6, -8, wall="quartz_bricks", frame="quartz_pillar", roof="dark_oak", h=5, base=base, trim="gold_block")
    s.house(-15, -2, -10, 3, h=3, base=base, door="east")
    s.house(10, -2, 15, 3, h=3, base=base, door="west", roof="spruce")
    for x in range(-16, 17, 4):
        s.put(x, base, 9 if abs(x) > 4 else 10, "snow[layers=2]")
    # entrance tunnel from the south
    s.fill(-1, G, 18, 1, G + 2, 23, "air")
    s.path(0, 21, 0, R, w=1)
    # outside the globe: NPCs in an arc, leaderboards and portals around the base
    for i, c in enumerate(NPC_COLOURS):
        a = math.radians(-75 + i * 30)
        s.npc(round(26 * math.sin(a)), round(26 * math.cos(a)), c)
    s.board(-26, -18, axis="z")
    s.board(26, -18, axis="z")
    s.board(0, -27)
    for k in range(12):
        a = k / 12 * 2 * math.pi
        s.lamp(round(31 * math.cos(a)), round(31 * math.sin(a)))
    s.forest(14, lambda x, z: math.hypot(x, z) < 33)
    s.snow_dust()
    return s


def c03_ice_palace():
    s = Scene(3)
    s.ground()
    # courtyard
    for x in range(-18, 19):
        for z in range(-14, 19):
            s.put(x, SURF, z, "packed_ice" if (x + z) % 4 else "blue_ice")
    # outer walls with crenels
    for x in range(-20, 21):
        for z in range(-16, 21):
            if x in (-20, 20) or z in (-16, 20):
                if z == 20 and abs(x) <= 2:
                    continue  # gate
                s.fill(x, G, z, x, G + 6, z, "packed_ice")
                if (x + z) % 2:
                    s.put(x, G + 7, z, "packed_ice")
                s.put(x, G + 3, z, "blue_ice")
    # towers at the corners: round, with blue ice spires
    for (tx, tz) in [(-20, -16), (20, -16), (-20, 20), (20, 20)]:
        for y in range(G, G + 12):
            s.disc(tx, tz, 3, y, "packed_ice", r_in=2.0)
        for i in range(8):
            s.disc(tx, tz, max(0.2, 3.2 - i * 0.45), G + 12 + i, "blue_ice")
        s.put(tx, G + 20, tz, "sea_lantern")
    # gate arch
    s.fill(-3, G + 4, 20, 3, G + 9, 20, "blue_ice")
    s.fill(-2, G, 20, 2, G + 4, 20, "air")
    s.put(0, G + 8, 20, "gold_block")
    # the keep: the mayor's throne hall with a balcony facing the courtyard
    for x in range(-11, 12):
        for z in range(-14, -4):
            if x in (-11, 11) or z in (-14, -5):
                s.fill(x, G, z, x, G + 14, z, "packed_ice" if (x + z) % 5 else "white_concrete")
    s.fill(-11, G + 15, -14, 11, G + 15, -5, "blue_ice")
    for i in range(10):
        s.disc(0, -10, max(0.2, 5 - i * 0.55), G + 16 + i, "light_blue_stained_glass" if i % 3 else "blue_ice")
    s.put(0, G + 26, -10, "gold_block")
    s.fill(-2, G, -5, 2, G + 5, -5, "air")
    s.fill(-5, G + 7, -4, 5, G + 7, -2, "blue_ice")      # balcony
    s.fill(-5, G + 8, -2, 5, G + 8, -2, "light_blue_stained_glass")
    s.put(0, G + 8, -3, "gold_block")
    for x in (-8, -4, 4, 8):
        s.fill(x, G + 9, -5, x, G + 12, -5, "light_blue_stained_glass")
    # frozen fountain in the middle, NPCs lining the courtyard
    s.disc(0, 7, 4, G, "packed_ice")
    s.disc(0, 7, 3, G, "blue_ice")
    s.fill(0, G + 1, 7, 0, G + 5, 7, "packed_ice")
    s.put(0, G + 6, 7, "sea_lantern")
    for i, c in enumerate(NPC_COLOURS):
        x = -14 if i < 3 else 14
        s.npc(x, 0 + (i % 3) * 6, c)
    s.board(-17, -10, axis="z", top="blue_ice")
    s.board(17, -10, axis="z", top="blue_ice")
    s.board(0, -1, top="gold_block") if False else None
    for z in range(-2, 19, 5):
        s.put(-17, G, z, "soul_lantern")
        s.put(17, G, z, "soul_lantern")
    s.xmas_tree(-10, 14, top=9, r0=3)
    s.xmas_tree(10, 14, top=9, r0=3)
    s.path(0, 21, 0, R, w=2)
    s.forest(12, lambda x, z: -24 < x < 24 and -20 < z < 24 or abs(x) < 4)
    s.snow_dust()
    return s


def c04_gingerbread():
    s = Scene(4)
    s.ground()
    s.plaza(0, 4, 10)
    s.path(0, 14, 0, R, w=2, b="white_concrete")
    s.path(-R, 4, R, 4, w=1, b="white_concrete")
    def ginger(x0, z0, x1, z1, h=4, door="south", big=False):
        s.house(x0, z0, x1, z1, wall="orange_terracotta", frame="brown_terracotta", roof="white_wool", h=h,
                door=door, glass="yellow_stained_glass", trim="white_concrete")
        for x in range(x0, x1 + 1, 2):
            s.put(x, G + h, z1 + 1, "red_wool" if x % 4 else "lime_concrete")   # gumdrops on the eaves
    ginger(-9, -22, 9, -12, h=7, big=True)                 # gingerbread town hall (mayor)
    s.fill(-1, G + 7, -11, 1, G + 7, -10, "white_concrete")
    s.put(0, G + 8, -10, "gold_block")
    for x in (-3, 3):
        s.candy_cane(x, -9, east=x > 0)
    ginger(-26, -8, -16, 0, door="east")
    ginger(16, -8, 26, 0, door="west")
    ginger(-26, 10, -16, 18, door="east")
    ginger(16, 10, 26, 18, door="west")
    # gumdrop bushes and lollipops
    for (x, z, c) in [(-12, 20, "red_wool"), (12, 22, "lime_concrete"), (-30, 26, "purple_wool"), (30, -26, "yellow_wool")]:
        s.disc(x, z, 2, G, c)
        s.disc(x, z, 1.4, G + 1, c)
        s.put(x, G + 2, z, c)
    for (x, z) in [(-6, 26), (6, 26), (-6, 32), (6, 32)]:
        s.fill(x, G, z, x, G + 3, z, "white_concrete")
        s.disc(x, z, 1.2, G + 4, "pink_wool")
        s.put(x, G + 4, z, "red_wool")
    s.xmas_tree(0, 4, top=12, r0=4)
    for i, c in enumerate(NPC_COLOURS):
        a = math.radians(-90 + i * 36)
        s.npc(round(9 * math.sin(a)), 4 + round(9 * math.cos(a)) if i not in (0, 5) else 4 + 2, c)
    s.board(-13, -15, axis="z", top="white_concrete")
    s.board(13, -15, axis="z", top="white_concrete")
    for z in range(16, R, 6):
        s.candy_cane(3, z)
        s.candy_cane(-3, z, east=False)
    s.forest(12, lambda x, z: abs(x) < 30 and -26 < z < 24 or abs(x) < 9)
    s.snow_dust()
    return s


def c05_market_harbour():
    s = Scene(5)
    s.ground(water_from=14)
    s.plaza(0, -4, 12)
    # stone quay
    s.fill(-R, SURF, 12, R, SURF, 14, "stone_bricks")
    # piers with market stalls
    for px in (-20, 0, 20):
        s.fill(px - 2, SURF, 14, px + 2, SURF, R - 2, "spruce_planks")
        for z in range(16, R - 2, 4):
            s.put(px - 2, G, z, "spruce_fence")
            s.put(px + 2, G, z, "spruce_fence")
            s.put(px + 2, G + 1, z, "soul_lantern")
    for (x, z, c) in [(-26, 20, "red_wool"), (-14, 26, "green_wool"), (-6, 20, "red_wool"), (6, 28, "green_wool"),
                      (14, 20, "red_wool"), (26, 26, "green_wool")]:
        s.fill(x - 3, SURF, z - 3, x + 3, SURF, z + 3, "spruce_planks")
        s.stall(x, z, c)
    # boats frozen in, with lights on the masts
    for (bx, bz) in [(-31, 31), (11, 33), (31, 18)]:
        for dx in range(-3, 4):
            s.put(bx + dx, G, bz, "dark_oak_planks")
            s.put(bx + dx, G, bz - 1, "dark_oak_planks" if abs(dx) < 3 else "air")
            s.put(bx + dx, G, bz + 1, "dark_oak_planks" if abs(dx) < 3 else "air")
        s.fill(bx, G + 1, bz, bx, G + 7, bz, "spruce_fence")
        s.string_lights((bx - 3, bz), (bx, bz), G + 7, sag=1)
        s.string_lights((bx, bz), (bx + 3, bz), G + 7, sag=1)
    # mayor's lighthouse-hall at the end of the long middle pier
    for y in range(G, G + 16):
        s.disc(0, R - 4, 2.6, y, "white_concrete" if (y // 3) % 2 else "red_concrete", r_in=1.6)
    s.disc(0, R - 4, 3.2, G + 16, "dark_oak_planks")
    s.disc(0, R - 4, 2.2, G + 17, "light_blue_stained_glass")
    s.put(0, G + 17, R - 4, "sea_lantern")
    s.disc(0, R - 4, 2.4, G + 19, "gold_block")
    # town hall + houses along the back
    s.house(-8, -26, 8, -18, wall="quartz_bricks", frame="quartz_pillar", h=6, trim="gold_block")
    s.house(-28, -22, -18, -14, door="south")
    s.house(18, -22, 28, -14, roof="spruce")
    s.xmas_tree(0, -4, top=14, r0=4.5)
    for i, c in enumerate(NPC_COLOURS):
        s.npc(-15 + i * 6, 9, c)
    s.board(-16, -6, axis="z")
    s.board(16, -6, axis="z")
    for x in range(-R + 2, R, 8):
        s.lamp(x, 12)
    s.string_lights((-20, 14), (0, 14), G + 5)
    s.string_lights((0, 14), (20, 14), G + 5)
    s.forest(10, lambda x, z: z > -30 and not (abs(x) > 30))
    s.snow_dust(keep_clear=lambda x, z: z > 10)
    return s


def c06_sky_island():
    s = Scene(6)
    # clouds far below
    for _ in range(40):
        x, z = s.rng.randint(-R, R), s.rng.randint(-R, R)
        for dx in range(-3, 4):
            for dz in range(-2, 3):
                if s.rng.random() < 0.7:
                    s.put(x + dx, 1, z + dz, "white_wool")
    top = 18
    # island: snowy top, rocky cone underneath
    for x in range(-R, R + 1):
        for z in range(-R, R + 1):
            d = math.hypot(x * 1.0, z * 1.15) + 2 * math.sin(x * 0.4) * math.cos(z * 0.3)
            if d <= 30:
                depth = int((30 - d) * 0.5) + 1
                s.fill(x, top - depth, z, x, top - 1, z, "stone" if depth > 2 else "dirt")
                s.put(x, top, z, "snow_block")
    for x in range(-12, 13):
        for z in range(-12, 13):
            if math.hypot(x, z) <= 12:
                s.put(x, top, z, "polished_diorite" if (x + z) % 5 else "blue_ice")
    # frozen waterfall pouring off the south edge
    for x in range(-3, 4):
        for y in range(top - 14, top + 1):
            s.put(x, y, 30 if abs(x) < 3 else 29, "packed_ice" if (x + y) % 3 else "blue_ice")
    # mayor's spire tower at the back
    base = top + 1
    for y in range(base, base + 22):
        s.disc(0, -20, 4.6, y, "quartz_bricks", r_in=3.6)
        if y % 5 == 2:
            s.disc(0, -20, 4.6, y, "light_blue_stained_glass", r_in=3.6)
    s.disc(0, -20, 6, base + 12, "dark_oak_planks")  # speech ring
    s.disc(0, -20, 6, base + 13, "spruce_fence", r_in=5.2)
    for i in range(9):
        s.disc(0, -20, max(0.2, 5.4 - i * 0.6), base + 22 + i, "dark_oak_planks" if i < 8 else "gold_block")
    s.put(0, base + 31, -20, "gold_block")
    s.xmas_tree(0, 0, top=14, r0=4.5, base=base)
    for i, c in enumerate(NPC_COLOURS):
        a = math.radians(-75 + i * 30)
        s.npc(round(9 * math.sin(a)), 3 + round(9 * math.cos(a)) - 2, c, y=base)
    # portals at the island edges: jump through them
    s.portal(-24, 0, "mossy_stone_bricks", axis="z") if False else None
    for (x, frame) in [(-22, "mossy_stone_bricks"), (22, "red_nether_bricks")]:
        for y in range(base, base + 7):
            for d in range(-3, 4):
                s.put(x, y, d, frame if abs(d) == 3 or y == base + 6 else "water")
    s.board(-12, -16, axis="z")
    s.board(12, -16, axis="z")
    for k in range(10):
        a = k / 10 * 2 * math.pi
        s.lamp(round(14 * math.cos(a)), round(14 * math.sin(a)), base=base)
    for (x, z) in [(-20, 14), (18, 18), (-24, -12), (24, -10), (-10, 22), (10, -26), (-14, -24)]:
        s.spruce(x, z, 8, base=base)
    return s


def c07_amphitheatre():
    s = Scene(7)
    s.ground()
    # stage at the north: where mayor candidates give speeches and debates
    s.fill(-9, G, -24, 9, G + 1, -18, "dark_oak_planks")
    s.fill(-9, G + 2, -24, 9, G + 2, -24, "gold_block")
    s.fill(-9, G + 2, -24, -9, G + 10, -24, "quartz_pillar")
    s.fill(9, G + 2, -24, 9, G + 10, -24, "quartz_pillar")
    s.fill(-8, G + 2, -25, 8, G + 10, -25, "red_wool")
    s.fill(-9, G + 11, -25, 9, G + 11, -23, "gold_block")
    s.put(0, G + 2, -19, "lectern[facing=south]")
    s.fill(-2, G + 2, -18, 2, G + 2, -18, "red_carpet")
    # stepped seating in a half circle facing the stage
    for ring in range(6):
        r = 12 + ring * 2
        for a in range(0, 181, 2):
            ang = math.radians(a)
            x, z = round(r * math.cos(ang)), -20 + round(r * math.sin(ang))
            for rr in (0, 1):
                xx, zz = round((r + rr) * math.cos(ang)), -20 + round((r + rr) * math.sin(ang))
                if abs(xx) <= 2 and zz > 0:
                    continue  # aisle
                s.fill(xx, G, zz, xx, G + ring, zz, "polished_deepslate" if ring % 2 else "quartz_bricks")
                s.put(xx, G + ring + 1, zz, "light_blue_carpet" if ring % 2 else "red_carpet")
    # aurora: colourful glass ribbons arching high over the arena
    for k, glass in enumerate(["lime_stained_glass", "cyan_stained_glass", "magenta_stained_glass"]):
        for x in range(-R, R + 1):
            y = G + 26 + k * 2 + round(3 * math.sin(x / 7 + k))
            z = -14 + k * 5 + round(4 * math.sin(x / 11 + k * 2))
            s.put(x, y, z, glass)
            s.put(x, y + 1, z, glass)
    # the floor in front of the stage = the plaza with the tree
    s.plaza(0, -8, 9)
    s.xmas_tree(0, -8, top=10, r0=3)
    s.path(0, 0, 0, R, w=1)
    for i, c in enumerate(NPC_COLOURS):
        x = -22 - (i % 3) * 4 if i < 3 else 22 + (i % 3) * 4
        s.npc(x, 12, c)
    s.board(-29, -18, axis="z")
    s.board(29, -18, axis="z")
    s.house(-34, -34, -22, -27, wall="quartz_bricks", frame="quartz_pillar", trim="gold_block", h=5)
    s.forest(8, lambda x, z: math.hypot(x, z + 20) < 30 or abs(x) < 4)
    s.snow_dust()
    return s


def c08_polar_express():
    s = Scene(8)
    s.ground()
    # station platform and tracks running east-west
    s.fill(-R, SURF, 2, R, SURF, 6, "gravel")
    for x in range(-R, R + 1):
        s.put(x, G, 3, "rail")
        s.put(x, G, 5, "rail")
    s.fill(-R, SURF, -6, R, G, 1, "polished_deepslate")
    s.fill(-R, G, 1, R, G, 1, "gold_block")
    # the train: engine + carriages, each carriage a feature (shop car, clans car...)
    def car(x0, colour, roofc="dark_oak_planks"):
        s.fill(x0, G, 3, x0 + 8, G + 4, 5, colour)
        s.fill(x0 + 1, G + 2, 3, x0 + 7, G + 3, 3, "yellow_stained_glass")
        s.fill(x0, G + 5, 3, x0 + 8, G + 5, 5, roofc)
        s.fill(x0 + 4, G, 3, x0 + 4, G + 1, 3, "air")
    s.fill(-30, G, 3, -21, G + 3, 5, "black_concrete")
    s.disc(-30, 4, 1.5, G + 4, "black_concrete")
    s.fill(-25, G + 4, 3, -21, G + 7, 5, "black_concrete")
    s.fill(-29, G + 4, 4, -29, G + 7, 4, "black_concrete")
    s.put(-29, G + 8, 4, "campfire[lit=true]")
    s.put(-31, G + 2, 4, "sea_lantern")
    s.fill(-32, G, 3, -32, G, 5, "red_concrete")
    for i, colour in enumerate(["red_concrete", "green_concrete", "red_concrete", "green_concrete"]):
        car(-19 + i * 10, colour)
        s.string_lights((-19 + i * 10, 5), (-11 + i * 10, 5), G + 6, sag=0)
    # station hall with a clock tower = the mayor's office
    s.house(-12, -24, 12, -8, wall="bricks", frame="dark_oak_log", h=7, trim="gold_block", door="south")
    for y in range(G, G + 22):
        s.fill(-2, y, -11, 2, y, -11, "bricks" if y < G + 16 else "quartz_bricks")
    s.disc(0, -10, 2, G + 18, "white_concrete")
    s.put(0, G + 18, -9, "gold_block")
    for i in range(5):
        s.disc(0, -11, max(0.2, 3 - i * 0.7), G + 22 + i, "dark_oak_planks")
    s.fill(-14, G, -7, 14, G + 4, -7, "spruce_fence") if False else None
    # platform canopy
    for x in range(-28, 29, 7):
        s.fill(x, G + 1, -4, x, G + 5, -4, "dark_oak_log")
    s.fill(-29, G + 6, -6, 29, G + 6, -2, "dark_oak_slab[type=bottom]")
    s.fill(-29, G + 7, -6, 29, G + 7, -2, "snow[layers=2]")
    for i, c in enumerate(NPC_COLOURS):
        s.npc(-20 + i * 8, -1 if i % 2 else -3, c, pedestal=False)
    s.board(-22, -15, axis="z")
    s.board(22, -15, axis="z")
    s.xmas_tree(0, 16, top=14, r0=5)
    s.plaza(0, 16, 9)
    s.fill(-1, SURF, 7, 1, SURF, R, "packed_ice")
    s.forest(14, lambda x, z: -28 < z < 26 and abs(x) < 34 or abs(x) < 3)
    s.snow_dust(keep_clear=lambda x, z: -8 < z < 8)
    return s


def c09_treehouses():
    s = Scene(9)
    s.ground()
    deck = G + 12
    trees = [(0, -14, 3, "mayor"), (-20, 0, 2, "a"), (20, 0, 2, "b"), (-12, 18, 2, "c"), (12, 18, 2, "d")]
    for (tx, tz, r, name) in trees:
        h = 30 if name == "mayor" else 24
        for y in range(G, G + h):
            s.disc(tx, tz, r - 0.4, y, "spruce_log")
        for i in range(17, h + 3):
            rr = (h + 3 - i) * 0.32 + r
            if i % 2 == 1:
                s.disc(tx, tz, rr, G + i, "spruce_leaves", r_in=r - 1)
                s.disc(tx, tz, rr, G + i + 1, "snow[layers=2]", r_in=rr - 1)
                for k in range(5):
                    a = k / 5 * 6.28 + i
                    s.put(tx + round(rr * math.cos(a)), G + i, tz + round(rr * math.sin(a)),
                          ["red_concrete", "gold_block", "glowstone"][k % 3])
        s.disc(tx, tz, r + 5 if name == "mayor" else r + 4, deck, "spruce_planks")
        s.disc(tx, tz, r + 5 if name == "mayor" else r + 4, deck + 1, "spruce_fence",
               r_in=(r + 4.2 if name == "mayor" else r + 3.2))
        for k in range(6):
            a = k / 6 * 2 * math.pi
            s.put(tx + round((r + 3) * math.cos(a)), deck + 3, tz + round((r + 3) * math.sin(a)), "soul_lantern")
    # mayor's lodge on the big tree
    s.house(-6, -21, 6, -16, h=4, base=deck + 1, wall="spruce_planks", trim="gold_block", door="south")
    # rope bridges between the trees
    def bridge(a, b):
        (x0, z0), (x1, z1) = a, b
        n = max(abs(x1 - x0), abs(z1 - z0))
        for i in range(n + 1):
            t = i / n
            x, z = round(x0 + (x1 - x0) * t), round(z0 + (z1 - z0) * t)
            y = deck - round(2 * 4 * t * (1 - t))
            s.put(x, y, z, "spruce_slab[type=top]")
            if i % 4 == 0:
                s.put(x, y + 1, z, "soul_lantern")
    bridge((0, -14), (-20, 0)); bridge((0, -14), (20, 0)); bridge((-20, 0), (-12, 18)); bridge((20, 0), (12, 18))
    bridge((-12, 18), (12, 18))
    # spiral stair up the first tree near spawn, spawn on the ground in the middle
    for i in range(14):
        a = i * 0.7
        s.fill(-12 + round(4 * math.cos(a)), G + i - 1, 18 + round(4 * math.sin(a)),
               -12 + round(4 * math.cos(a)), G + i - 1, 18 + round(4 * math.sin(a)), "spruce_slab[type=top]")
    s.plaza(0, 4, 8)
    s.xmas_tree(0, 4, top=10, r0=3)
    for i, c in enumerate(NPC_COLOURS):
        (tx, tz, r, _) = trees[1 + i % 4] if i < 4 else trees[0]
        s.npc(tx + (2 if i % 2 else -2) + (3 if i >= 4 else 0) * (1 if i == 4 else -1), tz + 3 + r, c, y=deck + 1, pedestal=False)
    s.board(-8, 12, axis="z")
    s.board(8, 12, axis="z")
    s.forest(10, lambda x, z: abs(x) < 30 and -26 < z < 28)
    s.snow_dust()
    return s


def c10_village_crossroads():
    s = Scene(10)
    s.ground()
    s.path(0, -R, 0, R, w=2, b="polished_diorite")
    s.path(-R, 0, R, 0, w=2, b="polished_diorite")
    s.plaza(0, 0, 7)
    s.xmas_tree(0, 0, top=16, r0=5)
    # one house per guide, each with its NPC at its door (shop, clans, events, rules, wild, santa)
    homes = [(-18, -12, "south", "red_wool"), (18, -12, "south", "green_wool"), (-18, 12, "north", "green_wool"),
             (18, 12, "north", "red_wool"), (-30, -12, "south", "red_wool"), (30, 12, "north", "green_wool")]
    for i, (hx, hz, door, roofc) in enumerate(homes):
        s.house(hx - 4, hz - 3, hx + 4, hz + 3, roof="dark_oak" if i % 2 else "spruce", door=door, h=4)
        s.npc(hx, hz + (5 if door == "south" else -5), NPC_COLOURS[i])
        s.string_lights((hx - 4, hz + (4 if door == "south" else -4)), (hx + 4, hz + (4 if door == "south" else -4)), G + 4, sag=1)
    # town hall closes the north street, notice board and leaderboards at the crossroads
    s.house(-9, -33, 9, -22, wall="quartz_bricks", frame="quartz_pillar", h=7, trim="gold_block")
    s.fill(-2, G + 8, -21, 2, G + 8, -20, "gold_block")
    s.board(-6, -12, axis="x")
    s.board(6, -12, axis="x")
    s.board(0, 14, axis="x")
    for (x, z) in [(-5, -5), (5, -5), (-5, 5), (5, 5)]:
        s.lamp(x, z)
    for z in range(10, R, 6):
        s.candy_cane(3, z)
        s.candy_cane(-3, z, east=False)
    s.stall(-12, 26, "red_wool")
    s.stall(12, 26, "green_wool")
    s.snowman(-8, 30)
    s.forest(12, lambda x, z: abs(x) < 34 and abs(z) < 18 or abs(x) < 12 and z < -18 or abs(x) < 16 and z > 20)
    s.snow_dust()
    return s


CONCEPTS = [
    ("02-snow-globe", c02_snow_globe),
    ("03-ice-palace", c03_ice_palace),
    ("04-gingerbread-town", c04_gingerbread),
    ("05-christmas-market-harbour", c05_market_harbour),
    ("06-sky-island", c06_sky_island),
    ("07-aurora-amphitheatre", c07_amphitheatre),
    ("08-polar-express-station", c08_polar_express),
    ("09-treehouse-grove", c09_treehouses),
    ("10-village-crossroads", c10_village_crossroads),
]

if __name__ == "__main__":
    only = sys.argv[1:] or None
    for name, fn in CONCEPTS:
        if only and not any(o in name for o in only):
            continue
        scene = fn()
        render.render_iso(scene.b, R, H, HERE / "renders" / f"{name}.png", s=9)
        print(name, sum(1 for v in scene.b.values() if v != "minecraft:air"), "blocks")
