"""Pictures of the Frost Vault for people who aren't on the server: what a player would see, NPCs and floating text included.

Called by build_frost_vault.py. Uses the ray tracer in concepts/vision (needs gcc). The light is the game's own: 15 levels,
one colour, no sun, so nothing looks brighter here than it does without shaders. Block textures are plain colours.
"""
import math
import re
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFont

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE / "concepts" / "vision"))
import render3d  # noqa: E402
from visions import BLOCKS, BRICK, HANG, ICE, LEAF, LOG, NOISE, PLANK, POST, SLAB, SMOOTH, TILE  # noqa: E402

FONT = "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"
TOP = [(0, .5, 0, 1, 1, 1)]
CARPET = [(0, 0, 0, 1, .07, 1)]
BED = [(0, .15, 0, 1, .56, 1)]
CROSS = [(.3, 0, .3, .7, .7, .7)]
POT = [(.31, 0, .31, .69, .38, .69), (.35, .38, .35, .65, 1, .65)]
WHITE = (1, .93, .82) * 3

# Blocks the concepts never used, or that need another shape here: rgb, texture, glow, boxes.
CANDLES = [(.3, 0, .3, .7, .4, .7), (.42, .4, .42, .58, .6, .58)]
MORE = {
    "white_stained_glass": ((245, 245, 245), SMOOTH, None, None, .6), "chiseled_quartz_block": ((232, 226, 214), TILE),
    "red_candle": ((170, 45, 40), SMOOTH, None, CANDLES), "purple_candle": ((115, 45, 160), SMOOTH, None, CANDLES),
    "cobbled_deepslate": ((77, 77, 80), NOISE),
    "yellow_stained_glass": ((255, 214, 120), SMOOTH, None, None, .45), "red_stained_glass": ((200, 40, 40), SMOOTH, None, None, .7),
    "lime_stained_glass": ((130, 210, 60), SMOOTH, None, None, .7), "black_stained_glass": ((24, 20, 40), SMOOTH, None, None, .85),
    "light_blue_stained_glass": ((130, 190, 235), SMOOTH, None, None, .45),
    "raw_gold_block": ((221, 169, 46), NOISE), "iron_block": ((220, 220, 220), SMOOTH), "raw_iron_block": ((166, 135, 107), NOISE),
    "coal_block": ((20, 20, 22), NOISE), "polished_blackstone": ((53, 48, 56), TILE), "blackstone": ((42, 36, 41), NOISE),
    "candle": ((235, 205, 160), SMOOTH, None, [(.3, 0, .3, .7, .4, .7), (.42, .4, .42, .58, .6, .58)]),
    "potted_blue_orchid": ((60, 150, 210), LEAF, None, POT), "potted_spruce_sapling": ((60, 95, 60), LEAF, None, POT),
    "lectern": ((140, 105, 62), PLANK, None, [(.3, 0, .3, .7, .9, .7), (0, .85, 0, 1, 1.0, 1)]),
    "chest": ((165, 115, 45), PLANK, None, [(.06, 0, .06, .94, .88, .94)]), "ender_chest": ((28, 44, 48), TILE, None, [(.06, 0, .06, .94, .88, .94)]),
    "light_weighted_pressure_plate": ((250, 212, 70), SMOOTH, None, CARPET), "spruce_pressure_plate": ((115, 85, 49), PLANK, None, CARPET),
    "jukebox": ((120, 78, 55), PLANK), "note_block": ((100, 65, 45), PLANK), "bell": ((250, 200, 60), SMOOTH, None, CROSS),
    "ladder": ((124, 97, 54), PLANK, None, [(.9, 0, 0, 1, 1, 1)]), "amethyst_cluster": ((180, 140, 230), SMOOTH, None, CROSS),
    "wall_torch": ((255, 210, 120), SMOOTH, (1, .74, .38), POST), "cake": ((245, 235, 230), SMOOTH, None, [(.06, 0, .06, .94, .5, .94)]),
    "smoker": ((110, 95, 80), BRICK), "blast_furnace": ((90, 88, 92), TILE), "furnace": ((110, 110, 110), BRICK),
    "enchanting_table": ((130, 40, 45), TILE, None, [(0, 0, 0, 1, .75, 1)]), "chiseled_bookshelf": ((150, 110, 65), PLANK),
    "lava_cauldron": ((230, 95, 20), NOISE), "water_cauldron": ((58, 90, 160), SMOOTH), "smithing_table": ((60, 62, 75), TILE),
    "anvil": ((70, 70, 72), SMOOTH, None, [(.15, 0, .15, .85, .3, .85), (0, .6, .2, 1, 1, .8)]), "grindstone": ((140, 140, 140), NOISE, None, CROSS),
    "prismarine": ((99, 156, 151), NOISE), "dried_kelp_block": ((50, 58, 38), LEAF), "loom": ((150, 120, 90), PLANK),
    "crafting_table": ((130, 90, 55), PLANK), "cartography_table": ((90, 65, 45), PLANK), "crimson_nylium": ((130, 31, 31), NOISE),
    "moss_block": ((89, 110, 45), NOISE), "podzol": ((92, 63, 24), NOISE), "mossy_stone_bricks": ((115, 121, 105), BRICK),
    "end_stone_bricks": ((218, 224, 162), BRICK), "purpur_block": ((170, 126, 170), TILE), "verdant_froglight": ((211, 234, 208), SMOOTH),
    "pearlescent_froglight": ((245, 240, 240), SMOOTH), "pointed_dripstone": ((134, 107, 92), NOISE, None, [(.35, .3, .35, .65, 1, .65)]),
    "spruce_trapdoor": ((104, 78, 47), PLANK, None, [(0, .82, 0, 1, 1, 1)]), "light": ((0, 0, 0), SMOOTH, None, []),
    "white_bed": ((235, 238, 238), NOISE, None, BED), "light_blue_bed": ((58, 175, 217), NOISE, None, BED),
    "deepslate_tile": BLOCKS["deepslate_tiles"], "prismarine_brick": BLOCKS["prismarine_bricks"], "warped": BLOCKS["warped_planks"],
    "spruce": BLOCKS["spruce_planks"], "dark_oak": BLOCKS["dark_oak_planks"], "red_nether_brick": ((70, 8, 10), BRICK),
}
WOODS = {"oak": (162, 131, 79), "birch": (193, 175, 121), "jungle": (160, 115, 81), "acacia": (168, 90, 50), "mangrove": (118, 54, 49), "cherry": (227, 179, 173),
         "bamboo": (194, 174, 82), "pale_oak": (228, 218, 216), "crimson": (101, 49, 71)}
for _w, _rgb in WOODS.items():
    MORE[_w] = MORE[_w + "_planks"] = (_rgb, PLANK)
    MORE[f"stripped_{_w}_log"] = MORE[f"stripped_{_w}_block"] = (_rgb, LOG)
    MORE[_w + "_log"] = (tuple(int(c * .55) for c in _rgb), LOG)
MORE.update({
    "waxed_copper": BLOCKS["copper_block"], "waxed_exposed_copper": ((161, 126, 104), TILE), "waxed_weathered_copper": ((108, 153, 110), TILE),
    "waxed_oxidized_copper": BLOCKS["oxidized_copper"], "copper_block": BLOCKS["copper_block"], "raw_copper_block": ((154, 105, 79), NOISE),
    "deepslate_brick": BLOCKS["deepslate_bricks"], "brick": BLOCKS["bricks"], "purpur": ((170, 126, 170), TILE), "quartz": BLOCKS["smooth_quartz"],
    "quartz_block": BLOCKS["smooth_quartz"], "chiseled_quartz_block": BLOCKS["quartz_bricks"], "mud_bricks": ((137, 104, 79), BRICK), "red_nether_bricks": ((70, 8, 10), BRICK),
    "polished_blackstone_bricks": ((48, 43, 50), BRICK), "diorite_wall": ((190, 190, 192), NOISE, None, [(.31, 0, .31, .69, 1, .69), (.18, 0, .18, .82, .85, .82)]),
    "purple_terracotta": ((118, 70, 86), SMOOTH), "target": ((226, 170, 158), TILE), "composter": ((112, 70, 31), PLANK), "carved_pumpkin": ((200, 118, 24), NOISE),
    "brewing_stand": ((150, 120, 90), SMOOTH, None, CROSS), "stonecutter": ((120, 118, 116), TILE, None, SLAB), "lightning_rod": ((192, 108, 80), SMOOTH, None, POST),
    "white_candle": ((235, 230, 220), SMOOTH, None, [(.42, 0, .42, .58, .45, .58)]), "azalea": ((101, 125, 48), LEAF), "flowering_azalea": ((130, 120, 80), LEAF),
    "flowering_azalea_leaves": ((130, 115, 85), LEAF), "cherry_leaves": ((229, 173, 194), LEAF), "seagrass": ((40, 120, 90), LEAF, None, CROSS),
    "potted_fern": ((80, 120, 60), LEAF, None, POT), "potted_bamboo": ((95, 140, 40), LEAF, None, POT), "potted_flowering_azalea_bush": ((150, 120, 90), LEAF, None, POT),
    "potted_pink_tulip": ((230, 160, 190), LEAF, None, POT), "crimson_fungus": ((150, 40, 30), LEAF, None, CROSS),
    **{f: (c, LEAF, None, CROSS) for f, c in (("poppy", (200, 45, 35)), ("cornflower", (70, 106, 230)), ("allium", (180, 125, 220)), ("red_tulip", (210, 60, 40)))},
    **{c + "_stained_glass": (BLOCKS[c + "_wool"][0], SMOOTH, None, None, .5) for c in ("white", "orange", "magenta", "pink", "purple", "blue")},
})
QUARTER = {("north", "left"): (0, .5, 0, .5, 1, .5), ("north", "right"): (.5, .5, 0, 1, 1, .5), ("south", "left"): (.5, .5, .5, 1, 1, 1), ("south", "right"): (0, .5, .5, .5, 1, 1),
           ("west", "left"): (0, .5, .5, .5, 1, 1), ("west", "right"): (0, .5, 0, .5, 1, .5), ("east", "left"): (.5, .5, 0, 1, 1, .5), ("east", "right"): (.5, .5, .5, 1, 1, 1)}
EDGE = {"north": (0, 0, .8, 1, 1, 1), "south": (0, 0, 0, 1, 1, .2), "west": (.8, 0, 0, 1, 1, 1), "east": (0, 0, 0, .2, 1, 1)}         # a door or ladder facing that way
HALVES = {"north": (0, .5, 0, 1, 1, .5), "south": (0, .5, .5, 1, 1, 1), "west": (0, .5, 0, .5, 1, 1), "east": (.5, .5, 0, 1, 1, 1)}


def spec(state, glow_of):
    """One palette row for a block state: (rgb, texture, light level, boxes, opacity)."""
    name, _, props = state.partition("[")
    props = dict(p.split("=") for p in props.rstrip("]").split(",") if p)
    base, boxes = name, None
    if name.endswith("_stairs"):
        shape = props.get("shape", "straight")
        base, boxes = name[:-7], [SLAB[0], QUARTER[props["facing"], shape[6:]] if shape.startswith("outer") else HALVES[props["facing"]]]
        if props.get("half") == "top":
            boxes = [(x0, 1 - y1, z0, x1, 1 - y0, z1) for x0, y0, z0, x1, y1, z1 in boxes]
    elif name.endswith("_slab"):
        base, boxes = name[:-5], TOP if props.get("type") == "top" else SLAB
    elif name.endswith("_carpet"):
        base, boxes = name[:-7] + "_wool", CARPET
    elif name.endswith("_door"):
        base, boxes = name[:-5], [EDGE[props["facing"]]]
    elif name.endswith("_wall_banner"):
        base, boxes = name[:-12] + "_wool", [EDGE[props["facing"]]]
    elif name.endswith("_bed"):
        base, boxes = name[:-4] + "_wool", BED
    elif name.endswith("_pressure_plate") and name not in MORE:
        base, boxes = name[:-15], CARPET
    elif name == "ladder":
        boxes = [EDGE[props["facing"]]]
    elif "fence" in name or name == "iron_bars":
        on = {d for d in ("north", "south", "east", "west") if props.get(d) == "true"}
        arms = []
        if on & {"east", "west"}:
            arms.append((0 if "west" in on else .42, .1, .42, 1 if "east" in on else .58, .95, .58))
        if on & {"north", "south"}:
            arms.append((.42, .1, 0 if "north" in on else .42, .58, .95, 1 if "south" in on else .58))
        base, boxes = name.replace("_fence", ""), arms if len(arms) == 2 else POST + arms
    elif name == "snow":
        base, boxes = "snow_block", [(0, 0, 0, 1, int(props["layers"]) / 8, 1)]
    elif name in ("lantern", "soul_lantern") and "hanging" not in props:
        boxes = [(.3, 0, .3, .7, .55, .7)]
    elif name == "iron_chain":
        boxes = [(.45, 0, .45, .55, 1, .55)]
    look = next((t[k] for k in (base, "quartz_block" if base == "quartz" else base, "smooth_" + base) for t in (MORE, BLOCKS) if k in t), None)
    if look is None:
        raise KeyError(f"no colour for {state}: add it to MORE in render_vault.py")
    rgb, pattern, *rest = look
    _, own, alpha = (rest + [None, None, 1][len(rest):])
    return rgb, pattern, glow_of(state), boxes or (own if own is not None else [(0, 0, 0, 1, 1, 1)]), alpha


def palette(b, cam):
    """The grid again with one byte per block, and what each number looks like. There is room for 255 looks: when the build has more,
    the ones farthest from the camera borrow the most similar look that made it."""
    looks, ids, state_look = [], {}, np.zeros(len(b.STATES), dtype=int)
    for i, state in enumerate(b.STATES):
        if state == "minecraft:air":
            continue
        rgb, pattern, level, boxes, alpha = spec(state[10:], b.glow_of)
        key = (rgb, pattern, level, tuple(boxes), alpha)
        if key not in ids:
            ids[key] = len(looks) + 1
            g = level / 15
            flat = [v for q in boxes for v in q] + [0] * (12 - 6 * len(boxes))
            looks.append([*render3d.linear(rgb), g, g * .9, g * .8, alpha, pattern, len(boxes), *flat])
        state_look[i] = ids[key]
    looks = np.array([[0.] * 21] + looks, dtype=np.float32)
    grid = state_look[b.grid]
    if len(looks) > 256:
        x, y, z = (np.arange(n) + o - c for n, o, c in zip(b.grid.shape, (b.X0, b.Y0, b.Z0), cam))
        far = np.sqrt((x ** 2)[:, None, None] + (2 * y ** 2)[None, :, None] + (z ** 2)[None, None, :])
        nearest = np.full(len(looks), np.inf)
        np.minimum.at(nearest, grid.ravel(), far.ravel())
        nearest[0] = -1
        order = np.argsort(nearest, kind="stable")
        kept, number = order[:256], np.zeros(len(looks), dtype=int)
        number[kept] = np.arange(256)
        for q in order[256:]:
            unlike = np.abs(looks[kept[1:], :3] - looks[q, :3]).sum(1) + 3 * np.abs(looks[kept[1:], 3:] - looks[q, 3:]).sum(1)
            number[q] = 1 + int(unlike.argmin())
        grid, looks = number[grid], looks[kept]
    return grid.astype(np.uint8), looks


# --- things that aren't blocks: people, text, floating items ------------------------------------------------------
SAMPLE = {"vetocore_mayor": "Alex", "vetocore_vetoes_left": "2", "vetocore_rule_active": "Double ore drops", "vetocore_rule_next": "No beds at night",
          "vetocore_end_status": "Sealed until the live opening", "vetocore_election_when": "Voting opens on the 26th"}
PEOPLE = ["Alex", "Steve", "Ari", "Zuri", "Kai"]
ICONS = {   # 8x8 pictures: one letter per pixel
    "honey_bottle": ("...w....|..www...|...a....|..aoa...|.aoooa..|.aoooa..|.aoooa..|..aaa...", {"w": "#D9A066", "a": "#E8D5A8", "o": "#FF9F1C"}),
    "bread": ("........|.....bb.|...bbob.|..bobob.|.bobob..|bobob...|bbob....|.bb.....", {"b": "#9C6A2E", "o": "#D8A04C"}),
    "enchanted_book": (".pppppp.|.pvvvvp.|.pvgvvp.|.pvvgvp.|.pvvvvp.|.pppppp.|.wwwwww.|.pppppp.", {"p": "#7B3FC4", "v": "#A56BEA", "g": "#FFE066", "w": "#F5F0E0"}),
    "writable_book": (".bbbb.w.|.brrbw..|.brrw...|.brwrb..|.bwrrb..|.bbbbb..|.wwwww..|.bbbbb..", {"b": "#6B4226", "r": "#8A5A34", "w": "#F2F2F2"}),
    "tripwire_hook": ("..ggg...|.g...g..|.g...g..|..ggg...|...g....|...gg...|...g....|...gg...", {"g": "#FFD54F"}),
    "iron_pickaxe": (".iiiii..|.....ii.|....bii.|...b..i.|..b...i.|.b......|b.......|........", {"i": "#E0E0E0", "b": "#8A5A2B"}),
    "cod": ("........|......c.|..ccc.cc|.cwcccc.|.cccccc.|..ccc.cc|......c.|........", {"c": "#C9A97C", "w": "#1A1A1A"}),
    "leather_chestplate": ("ll....ll|lll..lll|llllllll|.llllll.|.lLLLLl.|.llllll.|.llllll.|.llllll.", {"l": "#A0522D", "L": "#C77B4A"}),
    "clock": ("..gggg..|.gbbbbg.|gbbwbbbg|gbbwbbbg|gbbwwwbg|gbbbbbbg|.gbbbbg.|..gggg..", {"g": "#FFD54F", "b": "#3A6EA5", "w": "#FFFFFF"}),
    "iron_sword": ("......ii|.....iii|....iii.|b..iii..|bbiii...|.bbi....|.bbb....|b..bb...", {"i": "#E8E8E8", "b": "#6B4226"}),
    "gold_ingot": ("........|...yyyy.|..yYYYy.|.yYYYyy.|yyyyyyo.|yoooooo.|yooooo..|........", {"y": "#FFE873", "Y": "#FFF6B0", "o": "#E0A526"}),
    "amethyst_shard": ("......p.|.....ppp|....pPp.|...pPpp.|..pPpp..|.pPpp...|.ppp....|..p.....", {"p": "#8E5FD0", "P": "#D7BBFF"}),
    "mace": (".mmmm...|mMMMMm..|mMMMMm..|mMMMMm..|.mmmmb..|....bbb.|.....bbb|......bb", {"m": "#4A4E57", "M": "#7A808C", "b": "#8FB8D8"}),
}


def icon(name):
    rows, colours = ICONS[name]
    im = Image.new("RGBA", (8, 8))
    for y, row in enumerate(rows.split("|")):
        for x, c in enumerate(row):
            if c != ".":
                im.putpixel((x, y), tuple(bytes.fromhex(colours[c][1:])) + (255,))
    return im


def sample(text):
    text = re.sub(r"%vetocore_top_\w+?_(\d)_name%", lambda m: PEOPLE[int(m[1]) - 1], text)
    text = re.sub(r"%vetocore_top_(\w+?)_(\d)_value%", lambda m: {"playtime": f"{60 - 9 * int(m[2])}h", "kills": str(40 - 7 * int(m[2])),
                                                                   "coins": f"${12 - 2 * int(m[2])},400"}[m[1]], text)
    return re.sub(r"%(\w+)%", lambda m: SAMPLE.get(m[1], m[1]), text)


def label(lines, plate=True, width=400, px=5, back=(0, 0, 0, 70)):
    """MiniMessage lines as a picture. One font pixel is px pixels here and 1/40 block in the game. Returns image, width, height in blocks."""
    font, runs = ImageFont.truetype(FONT, 8 * px), []
    for line in lines:
        colour, row, used = "#FFFFFF", [], 0
        for part in re.split(r"(<[^>]*>)", sample(line)):
            if part.startswith("<"):
                colour = {"<gray>": "#AAAAAA", "<white>": "#FFFFFF"}.get(part, part[1:-1] if part.startswith("<#") else colour)
            elif part:
                for word in re.findall(r"\S+\s*|\s+", part):                                   # wraps like the game does
                    long = font.getlength(word.rstrip()) * .86 / px
                    if row and used + long > width:
                        runs.append(row)
                        row, used = [], 0
                    row.append((word, colour))
                    used += font.getlength(word) * .86 / px
        runs.append(row)
    widths = [sum(font.getlength(t) for t, _ in row) * .86 for row in runs]
    w, h = int(max(widths) / .86) + 4 * px, (10 * len(runs) + 1) * px
    im = Image.new("RGBA", (w, h), back if plate else (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    for i, row in enumerate(runs):
        x = (w - widths[i] / .86) / 2
        for t, c in row:
            if plate:
                d.text((x + px * .7, i * 10 * px + px * .7), t, font=font, fill="#1C1C1C")
            d.text((x, i * 10 * px), t, font=font, fill=c)
            x += font.getlength(t)
    return im, w / px / 40 * .86, h / px / 40


class Quads:
    """Flat pictures in the world: each is an origin corner, two edges and an RGBA texture. Drawn with depth over the traced picture."""

    def __init__(self):
        self.items = []

    def add(self, corner, right, down, tex, bright=1.0, smooth=False):
        self.items.append((np.array(corner, float), np.array(right, float), np.array(down, float), np.asarray(tex.convert("RGBA")), bright, smooth))

    def box(self, centre, yaw, lo, hi, faces, bright):
        """faces: top, bottom, right, front, left, back pictures. yaw as in the game: 0 looks south (+z)."""
        a = math.radians(yaw)
        fwd, side = np.array([-math.sin(a), 0, math.cos(a)]), np.array([math.cos(a), 0, math.sin(a)])     # side: the model's left hand
        up = np.array([0, 1, 0])

        def at(u, v, w):
            return np.array(centre) + side * u + up * v + fwd * w
        (x0, y0, z0), (x1, y1, z1) = lo, hi
        dx, dy, dz = x1 - x0, y1 - y0, z1 - z0
        for k, (corner, r, d, shade) in enumerate((
                (at(x0, y1, z0), side * dx, fwd * dz, 1), (at(x0, y0, z0), side * dx, fwd * dz, .5),
                (at(x0, y1, z0), fwd * dz, up * -dy, .62), (at(x0, y1, z1), side * dx, up * -dy, .82),
                (at(x1, y1, z1), fwd * -dz, up * -dy, .62), (at(x1, y1, z0), side * -dx, up * -dy, .82))):
            if faces[k] is not None:
                self.add(corner, r, d, faces[k], bright * shade)

    def paint(self, im, cam, look, fov, ss=2):
        cam = np.array(cam, float)
        f = np.array(look, float) - cam
        f /= np.linalg.norm(f)
        r = np.array([-f[2], 0, f[0]])
        r /= np.linalg.norm(r)
        u = np.cross(r, f)
        w, h = im.width * ss, im.height * ss
        k = math.tan(math.radians(fov) / 2)
        out = np.asarray(im.resize((w, h), Image.BICUBIC), dtype=np.float32).copy()
        origin = np.array([-X0, -Y0, -Z0])
        order = sorted(self.items, key=lambda q: -np.linalg.norm(q[0] + q[1] / 2 + q[2] / 2 - cam))
        for corner, right, down, tex, bright, smooth in order:
            pts = np.array([corner, corner + right, corner + down, corner + right + down]) - cam
            z = pts @ f
            if z.min() < .2 or z.min() > 170:
                continue
            sx, sy = ((pts @ r) / z / k + 1) * w / 2, (1 - (pts @ u) / z / k * w / h) * h / 2
            x0, x1, y0, y1 = max(0, int(sx.min())), min(w, int(sx.max()) + 2), max(0, int(sy.min())), min(h, int(sy.max()) + 2)
            if x0 >= x1 or y0 >= y1:
                continue
            gx, gy = np.meshgrid(np.arange(x0, x1) + .5, np.arange(y0, y1) + .5)
            a, c = (gx * 2 / w - 1) * k, (1 - gy * 2 / h) * k * h / w
            d = f + a[..., None] * r + c[..., None] * u
            n = np.cross(right, down)
            t = ((corner - cam) @ n) / (d @ n + 1e-12)
            p = d * t[..., None] - (corner - cam)
            s, v = p @ right / (right @ right), p @ down / (down @ down)
            on = (t > 0) & (s >= 0) & (s < 1) & (v >= 0) & (v < 1)
            if not on.any():
                continue
            rays, ln = d[on].astype(np.float32), np.linalg.norm(d[on], axis=1)
            rays = np.ascontiguousarray(rays / ln[:, None], dtype=np.float32)
            free, eye = np.zeros(len(rays), np.float32), (cam + origin).astype(np.float32)
            render3d.lib().probe(eye.ctypes.data, rays.ctypes.data, len(rays), free.ctypes.data)
            seen = np.zeros_like(on)
            seen[on] = t[on] * ln < free + .02
            th, tw = tex.shape[:2]
            step = np.linalg.norm(right) / tw / (z.mean() * 2 * k / w)                        # screen pixels per texture pixel
            px = tex
            if step < .7 and min(th, tw) > 8:                                                  # far away: shrink first, or it flickers
                size = (max(1, round(tw * step)), max(1, round(th * step)))
                px = np.asarray(Image.fromarray(tex).resize(size, Image.BOX))
                th, tw = px.shape[:2]
            col = px[(v[seen] * th).astype(int), (s[seen] * tw).astype(int)].astype(np.float32)
            alpha = col[:, 3:] / 255
            box = out[y0:y1, x0:x1]
            box[seen] = box[seen] * (1 - alpha) + col[:, :3] * bright * alpha
        return Image.fromarray(np.clip(out, 0, 255).astype(np.uint8)).resize((im.width, im.height), Image.BOX)


# body part: texture corner, size in pixels, where it sits (x, y, z in pixels, feet at 0), its second layer's corner
PARTS = (((0, 0), (8, 8, 8), (-4, 24, -4), (32, 0)), ((16, 16), (8, 12, 4), (-4, 12, -2), (16, 32)),
         ((40, 16), (4, 12, 4), (-8, 12, -2), (40, 32)), ((32, 48), (4, 12, 4), (4, 12, -2), (48, 48)),
         ((0, 16), (4, 12, 4), (-4, 0, -2), (0, 32)), ((16, 48), (4, 12, 4), (0, 0, -2), (0, 48)))


def person(quads, skin, x, y, z, yaw, bright):
    skin = Image.open(skin).convert("RGBA")
    k = 1.8 / 32
    for corner, (w, h, d), (px, py, pz), over in PARTS:
        for (u, v), grow in ((corner, 0), (over, .3)):
            cut = [(u + d, v, w, d), (u + d + w, v, w, d), (u, v + d, d, h), (u + d, v + d, w, h), (u + d + w, v + d, d, h), (u + 2 * d + w, v + d, w, h)]
            faces = [skin.crop((a, b, a + c, b + e)) for a, b, c, e in cut]
            faces = [q if q.getextrema()[3][1] else None for q in faces]
            quads.box((x, y, z), yaw, [(q - grow) * k for q in (px, py, pz)], [(q + s + grow) * k for q, s in zip((px, py, pz), (w, h, d))], faces, bright)


def scene(b, cam, view=1.0):
    """Everything /vetosetup hub and /showcase would put in front of this camera."""
    quads, lit = Quads(), b.light_map()

    def bright(x, y, z):
        i, j, k = (int(np.clip(math.floor(v) - o, 0, n - 1)) for v, o, n in zip((x, y + .5, z), (b.X0, b.Y0, b.Z0), b.grid.shape))
        return .35 + .65 * (lit[i, j, k] / 15) ** 1.3

    def text(x, y, z, lines, yaw=None, scale=1., plate=True, hang=False, width=400, back=(0, 0, 0, 70)):
        im, w, h = label(lines, plate, width, back=back)
        w, h = w * scale, h * scale
        if yaw is None:
            d = np.array([cam[0] - x, 0, cam[2] - z])
            d /= np.linalg.norm(d) + 1e-9
        else:
            d = np.array([-math.sin(math.radians(yaw)), 0, math.cos(math.radians(yaw))])
        right = np.array([d[2], 0, -d[0]])
        top = np.array([x, y if hang else y + h, z])
        quads.add(top - right * w / 2, right * w, (0, -h, 0), im)

    def near(x, z, limit):
        return math.hypot(x - cam[0], z - cam[2]) < limit * view

    for name, x, y, z, title, skin, _ in b.NPCS:
        yaw = math.degrees(math.atan2(-(cam[0] - x), cam[2] - z))
        person(quads, HERE / "skins" / skin, x, y, z, yaw, bright(x, y, z))
        if near(x, z, 48):
            text(x, y + 2.05, z, [title])
    for _, x, y, z, lines, view_at in b.HOLOS:
        if near(x, z, view_at):
            text(x, y, z, lines, hang=True)
    for name, kind, x, y, z, o in b.SHOW:
        yaw = o.get("yaw", 0)
        if kind == "text":
            if near(x, z, o.get("view_exact", 90)):
                turns, argb = "billboard" in o, bytes.fromhex(o.get("background", "#00000000")[1:])
                text(x, y, z, o["text"], None if turns else yaw, o.get("scale", 1), turns or argb[0] > 0, width=o.get("width", 200),
                     back=(*argb[1:], argb[0]) if argb[0] else (0, 0, 0, 70))
        elif kind == "item":
            s, a = o["scale"] * .9, math.radians(yaw + 25)
            r = np.array([math.cos(a), 0, math.sin(a)]) * s
            quads.add(np.array([x, y + s / 2, z]) - r / 2, r, (0, -s, 0), icon(o["item"]))
        elif kind == "block" and not o.get("hand"):
            s, rgb = o["scale"], spec(o["block"], b.glow_of)[0]
            im = Image.fromarray(np.clip(np.array(rgb) * np.random.default_rng(1).uniform(.86, 1.04, (16, 16, 1)), 0, 255).astype(np.uint8))
            quads.box((x, y, z), 30, (-s / 2, 0, -s / 2), (s / 2, s, s / 2), [im] * 6, 1)
        elif kind == "block":
            long, turn = o["hand_size"][1], math.radians(300 if o["hand"] == "hour" else 60)
            d, side = np.array([math.sin(turn), math.cos(turn), 0]), np.array([math.cos(turn), -math.sin(turn), 0]) * o["hand_size"][0]
            im = Image.new("RGB", (1, 1), spec(o["block"], b.glow_of)[0])
            quads.add(np.array([x, y, z]) + d * long - side / 2, side, -d * long, im)
    return quads


SHOTS = {   # camera, look at, field of view
    "arrive": ((0.5, 2.7, 74.5), (0.5, 7, 0), 78),
    "plaza": ((10, 3.2, 27), (-1.5, 6, 4), 80),
    "capitol": ((0.5, 5, -34), (0.5, 17, -78), 88),
    "west-shore": ((-36, 3.2, 47), (-49, 4, 22), 80),
    "gates": ((33, 3.2, -9), (54, 5, 8), 82),
    "tavern": ((-45.6, 1.75, 25.5), (-56, 1.3, 24.4), 92),
    "smithy": ((46.6, 1.75, 39.5), (57, 1.3, 40.5), 92),
    "hall": ((0.5, 5.2, -77), (0.5, 8, -99), 92),
    "council": ((-13, 6.5, -81.6), (-26, 4.5, -97), 95),
    "treasury": ((14, 6.5, -81.6), (24, 5, -99), 95),
    "mayors": ((-5.5, 16, -81), (4, 14, -99), 95),
    "big-library": ((-13.6, 17, -81.6), (-26, 17, -97), 98),
    "ballroom": ((13.6, 17.5, -81.6), (26, 16, -98), 98),
    "office": ((0.5, 27.5, -80.5), (0.5, 26.5, -97), 95),
    "bedroom": ((-13.6, 28.5, -81.6), (-24, 26, -97), 98),
    "lounge": ((13.6, 28.5, -81.6), (26, 26, -96), 98),
    "ledge": ((-46.5, 35, 21), (14, 6, -30), 80),
    "lodge": ((0.5, 9, 46), (0.5, 0, 68), 88),
    "crates": ((27.5, 3.2, 18.5), (27.5, 1.8, 30), 78),
    "afk": ((0.5, 7, -14), (0.5, 3, 6), 80),
    "clock": ((-17, 27, -62), (3, 45, -80), 85),
    "glacier": ((-15.5, 44.5, 39.5), (4, 8, -30), 92),
}
X0 = Y0 = Z0 = 0


def houses(b, size=(640, 360), spp=16):
    """One picture of all 16 wall houses, outside and inside, for renders/vault-houses.jpg."""
    sheet = Image.new("RGB", (size[0] * 4, (size[1] + 28) * 8), "#0B2A4A")
    d, font, off = ImageDraw.Draw(sheet), ImageFont.truetype(FONT, 17), np.array([-X0, -Y0, -Z0])
    for n, (key, h) in enumerate(b.HOUSES.items()):
        s = -1 if h["yaw"] == 90 else 1
        x, y, z = h["door"][0] + b.SPAWN[0] + .5, h["door"][1], h["door"][2] + b.SPAWN[1] + .5
        left, top = n // 8 * 2 * size[0], n % 8 * (size[1] + 28)
        side = -1 if key.endswith("-5") else 1                                            # a crystal stands in front of the fifth ones
        for k, (cam, look, fov) in enumerate((((x - s * (13 if side > 0 else 7), y + 5, z + side * 7), (x + s * 2, y + 2.5, z), 62 if side > 0 else 85),
                                              ((x + s, y + 2.7, z - 2.9), (x + s * 6.2, y + .6, z + 1.6), 100))):
            quads, tmp = scene(b, cam), HERE / "renders" / "house.tmp.jpg"
            render3d.View(*palette(b, cam), -500, lamps=(15, WHITE)).shot(tmp, tuple(np.array(cam) + off), tuple(np.array(look) + off), fov, "game", size, spp,
                                                                       paint=lambda im: quads.paint(im, cam, look, fov))
            sheet.paste(Image.open(tmp), (left + k * size[0], top + 28))
            tmp.unlink()
        d.text((left + 8, top + 4), f"{h['name']}: {h['feature']}", font=font, fill="#FFD54F")
    sheet.save(HERE / "renders" / "vault-houses.jpg", quality=86)
    print("renders/vault-houses.jpg")


def main(b, only=None, size=(1600, 900), spp=32):
    global X0, Y0, Z0
    X0, Y0, Z0 = b.X0, b.Y0, b.Z0
    out = HERE / "renders"
    off = np.array([-X0, -Y0, -Z0])
    for name, (cam, look, fov) in SHOTS.items():
        if only and name not in only:
            continue
        quads = scene(b, cam)
        view = render3d.View(*palette(b, cam), -500, lamps=(15, WHITE))
        view.shot(out / f"vault-{name}.jpg", tuple(np.array(cam) + off), tuple(np.array(look) + off), fov, "game", size, spp,
                  paint=lambda im: quads.paint(im, cam, look, fov))
        print(f"renders/vault-{name}.jpg")
    if not only or "houses" in only:
        houses(b)


if __name__ == "__main__":
    import build_frost_vault
    build_frost_vault.build()
    names = [a for a in sys.argv[1:] if not a.startswith("--")]
    draft = "--draft" in sys.argv
    main(build_frost_vault, names, (960, 540) if draft else (1600, 900), 6 if draft else 32)
