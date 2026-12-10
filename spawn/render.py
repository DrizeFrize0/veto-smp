"""Isometric block renders for the spawn generators (Pillow only).

render_iso(blocks, R, H, path, flip=False) draws {(dx, y, dz): "minecraft:block[...]"} seen from the
south-east (flip=True: from the south-west). render_top draws a labelled top-down map.
"""
from pathlib import Path

PARTIAL = {  # block name keyword -> (height 0..1, width 0..1)
    "roots": (0.5, 0.5), "fungus": (0.5, 0.5), "short_grass": (0.5, 0.6), "poppy": (0.6, 0.3),
    "dandelion": (0.5, 0.3), "cornflower": (0.6, 0.3), "oxeye_daisy": (0.6, 0.3), "fern": (0.6, 0.6),
    "snow": (0.15, 1), "carpet": (0.08, 1), "slab": (0.5, 1), "pressure_plate": (0.08, 0.8),
    "fence": (1, 0.3), "wall": (1, 0.55), "lantern": (0.5, 0.45), "chain": (1, 0.15), "trapdoor": (0.2, 1),
    "lectern": (0.9, 0.7), "campfire": (0.4, 1), "torch": (0.6, 0.2), "rail": (0.06, 1),
    "candle": (0.4, 0.25), "end_rod": (1, 0.2), "button": (0.1, 0.4), "_bed": (0.56, 1), "cake": (0.5, 0.85),
    "wall_banner": (0.9, 0.15), "enchanting_table": (0.75, 1), "bell": (0.6, 0.5), "ladder": (1, 0.15),
}

COLOURS = {
    "blackstone": (42, 36, 41), "polished_blackstone_bricks": (48, 42, 48), "nether_wart_block": (115, 3, 2),
    "grass_block": (98, 150, 60), "moss_block": (89, 109, 45), "podzol": (91, 63, 24), "coarse_dirt": (119, 85, 59),
    "mossy_cobblestone": (110, 118, 94), "end_stone": (219, 222, 158), "crying_obsidian": (40, 10, 70),
    "crimson_roots": (126, 8, 41), "crimson_fungus": (141, 44, 29), "short_grass": (110, 170, 70),
    "poppy": (237, 48, 44), "dandelion": (255, 236, 79), "cornflower": (70, 110, 230), "oxeye_daisy": (240, 240, 230),
    "fern": (90, 150, 60), "verdant_froglight": (229, 244, 228), "pearlescent_froglight": (245, 220, 235),
    "snow_block": (238, 246, 252), "snow": (246, 250, 255), "powder_snow": (246, 250, 255),
    "water": (60, 110, 225), "ice": (150, 190, 250), "packed_ice": (141, 180, 250), "blue_ice": (110, 160, 250),
    "polished_diorite": (200, 200, 205), "diorite": (190, 190, 192), "smooth_quartz": (236, 230, 224),
    "quartz_bricks": (234, 228, 220), "quartz_pillar": (236, 232, 226), "quartz_block": (236, 230, 224),
    "quartz_slab": (236, 230, 224), "quartz_stairs": (236, 230, 224), "chiseled_quartz_block": (230, 224, 216),
    "light_blue_concrete": (58, 175, 217), "blue_concrete": (45, 47, 143), "white_concrete": (207, 213, 214),
    "red_concrete": (142, 33, 33), "lime_concrete": (94, 169, 24), "yellow_concrete": (241, 175, 21),
    "purple_concrete": (100, 32, 156), "green_concrete": (73, 91, 36), "orange_concrete": (224, 97, 1),
    "cyan_concrete": (21, 119, 136), "black_concrete": (8, 10, 15), "brown_concrete": (96, 60, 32),
    "red_wool": (161, 39, 34), "green_wool": (84, 109, 27), "white_wool": (234, 236, 237),
    "light_blue_wool": (58, 175, 217), "yellow_wool": (249, 198, 40), "purple_wool": (122, 42, 173),
    "brown_wool": (114, 72, 41), "orange_wool": (240, 118, 19), "water_cauldron": (70, 70, 75), "cauldron": (70, 70, 75), "ladder": (125, 95, 55), "chest": (160, 110, 40), "crafting_table": (140, 100, 60), "red_stained_glass": (200, 50, 50), "pink_wool": (238, 141, 172), "black_carpet": (20, 21, 26),
    "red_carpet": (161, 39, 34), "yellow_carpet": (249, 198, 40), "white_carpet": (234, 236, 237),
    "light_blue_carpet": (58, 175, 217), "green_carpet": (84, 109, 27),
    "sea_lantern": (215, 238, 232), "glowstone": (250, 205, 120), "shroomlight": (240, 146, 70),
    "soul_lantern": (90, 210, 220), "lantern": (250, 190, 90), "gold_block": (246, 208, 62),
    "iron_block": (220, 220, 220), "copper_block": (192, 107, 79), "diamond_block": (98, 237, 228),
    "emerald_block": (42, 203, 87), "amethyst_block": (133, 97, 191), "redstone_lamp": (240, 180, 110),
    "spruce_planks": (114, 84, 48), "spruce_log": (58, 37, 16), "stripped_spruce_log": (115, 89, 52),
    "spruce_fence": (114, 84, 48), "spruce_slab": (114, 84, 48), "spruce_stairs": (114, 84, 48),
    "spruce_trapdoor": (103, 79, 47), "spruce_leaves": (46, 86, 52),
    "dark_oak_planks": (66, 43, 20), "dark_oak_log": (60, 46, 26), "dark_oak_stairs": (66, 43, 20),
    "dark_oak_slab": (66, 43, 20), "dark_oak_fence": (66, 43, 20),
    "oak_planks": (162, 130, 78), "birch_planks": (192, 175, 121), "stripped_birch_log": (196, 176, 118),
    "birch_log": (216, 215, 210), "cherry_planks": (226, 178, 172), "cherry_leaves": (229, 172, 194),
    "mangrove_planks": (117, 54, 48), "bamboo_planks": (193, 173, 80),
    "stone": (125, 125, 125), "dirt": (134, 96, 67), "stone_bricks": (122, 121, 122),
    "mossy_stone_bricks": (115, 121, 105), "smooth_stone": (158, 158, 158), "cobblestone": (127, 127, 127),
    "polished_deepslate": (72, 72, 73), "polished_deepslate_slab": (72, 72, 73), "deepslate_tiles": (54, 54, 55),
    "deepslate_bricks": (70, 70, 71), "cobbled_deepslate_wall": (77, 77, 80), "polished_blackstone": (53, 48, 56),
    "red_nether_bricks": (69, 7, 9), "nether_bricks": (44, 21, 26), "crimson_nylium": (130, 31, 31),
    "end_stone_bricks": (218, 224, 162), "purpur_block": (169, 125, 169), "obsidian": (15, 10, 24),
    "bricks": (150, 97, 83), "terracotta": (152, 94, 68), "brown_terracotta": (77, 51, 36),
    "orange_terracotta": (162, 84, 38), "white_terracotta": (210, 178, 161), "red_terracotta": (143, 61, 47),
    "light_blue_stained_glass": (150, 200, 240), "white_stained_glass": (240, 245, 250),
    "glass": (200, 230, 240), "yellow_stained_glass": (230, 200, 60), "red_stained_glass": (200, 50, 50), "purple_stained_glass": (150, 90, 200), "lime_stained_glass": (130, 210, 80),
    "cyan_stained_glass": (80, 170, 190), "magenta_stained_glass": (200, 90, 200),
    "barrel": (120, 85, 50), "carved_pumpkin": (198, 118, 24), "jack_o_lantern": (230, 160, 40),
    "lectern": (160, 120, 70), "campfire": (90, 60, 30), "chain": (60, 64, 75), "end_rod": (240, 236, 220),
    "candle": (240, 230, 200), "red_candle": (180, 40, 40), "rail": (120, 110, 90), "hay_block": (166, 136, 38),
    "sand": (220, 210, 160), "gravel": (130, 125, 122), "calcite": (223, 224, 220), "mud_bricks": (137, 104, 79),
    "light_weighted_pressure_plate": (246, 208, 62), "bookshelf": (110, 80, 50), "honeycomb_block": (229, 148, 29),
    "prismarine_bricks": (99, 171, 158), "dark_prismarine": (51, 91, 75), "tinted_glass": (44, 38, 46),
    "white_glazed_terracotta": (188, 212, 202), "verdant_froglight": (229, 244, 228),
    "pearlescent_froglight": (245, 240, 239), "ochre_froglight": (251, 245, 207),
    "waxed_chiseled_copper": (184, 100, 72), "stripped_spruce_log": (115, 89, 52), "calcite": (223, 224, 220),
    "light_blue_glazed_terracotta": (94, 164, 208), "deepslate_tile_wall": (54, 54, 55), "deepslate_tile_slab": (54, 54, 55),
    "furnace": (110, 110, 110), "smoker": (95, 85, 75), "cake": (240, 225, 215), "candle_cake": (240, 225, 215),
    "dark_oak_pressure_plate": (66, 43, 20), "blue_carpet": (53, 57, 157), "purple_carpet": (122, 42, 173),
    "brown_carpet": (114, 72, 41), "mangrove_stairs": (140, 50, 45), "bell": (250, 210, 70),
    "note_block": (90, 60, 40), "jukebox": (95, 64, 46), "enchanting_table": (120, 30, 40),
    "ender_chest": (20, 40, 45), "loom": (150, 120, 90), "red_bed": (161, 39, 34), "green_bed": (84, 109, 27),
    "light_blue_bed": (58, 175, 217), "red_wall_banner": (161, 39, 34), "netherrack": (110, 50, 50),
    "polished_blackstone": (53, 48, 56), "light_blue_wool": (58, 175, 217),
}
GLOW = ("sea_lantern", "glowstone", "shroomlight", "soul_lantern", "lantern", "froglight", "redstone_lamp",
        "end_rod", "campfire", "candle")


def key(b):
    return b.split(":")[1].split("[")[0]


def colour(b):
    k = key(b)
    if k in COLOURS:
        return COLOURS[k]
    for name, c in COLOURS.items():
        if k.startswith(name) or name in k:
            return c
    return (255, 0, 255)


def shape(b):
    k = key(b)
    if k in ("snow_block", "packed_ice", "blue_ice", "quartz_block"):
        return 1, 1
    for word, hw in PARTIAL.items():
        if word in k:
            if word == "slab" and "type=top" in b:
                return 0.5, 1
            if word == "snow" and "layers=" in b:
                n = int(b.split("layers=")[1][0])
                return n / 8, 1
            return hw
    return 1, 1


def render_iso(blocks, R, H, path, flip=False, s=8, crop=None, night=False):
    from PIL import Image, ImageDraw
    sx = -1 if flip else 1
    items = []
    solid = {p for p, b in blocks.items() if b != "minecraft:air" and shape(b) == (1, 1)
             and "glass" not in b and "leaves" not in b and "water" not in b}
    for (x, y, z), b in blocks.items():
        if b == "minecraft:air":
            continue
        vx = x * sx
        if (x, y + 1, z) in solid and (x + sx, y, z) in solid and (x, y, z + 1) in solid:
            continue
        items.append((vx + z, y, vx, z, b))
    items.sort()
    w = (2 * R + 2) * 2 * s
    hgt = (2 * R + 2) * s + H * s + 6 * s
    img = Image.new("RGB", (w, hgt), (16, 28, 48))
    d = ImageDraw.Draw(img, "RGBA")
    ox, oy = w // 2, (R + 1) * s + H * s + 3 * s
    glows = []
    if night:
        d.rectangle([0, 0, w, hgt], fill=(6, 10, 22))
    for (_, y, vx, z, b) in items:
        h, wd = shape(b)
        c = colour(b)
        glow = any(g in key(b) for g in GLOW)
        # cube centre in screen space
        cx = ox + (vx - z) * s
        cy = oy + int((vx + z) * s / 2) - y * s
        half = s * wd
        top = cy - h * s + s
        # corners of the top rhombus (unit cube is s wide)
        def pts(yoff):
            return [(cx, yoff - s / 2 * wd), (cx + half, yoff), (cx, yoff + s / 2 * wd), (cx - half, yoff)]
        t = pts(top - s / 2)
        base = top - s / 2 + h * s
        b_ = pts(base)
        f = 1.0 if glow else 1.0
        alpha = 85 if "glass" in b else (215 if "water" in b else 255)

        if night and not glow:
            lit = 0.75 if "stained_glass" in b else 0.33
            c = tuple(int(v * lit) for v in c[:3])
            c = (c[0], c[1], min(255, int(c[2] * 1.25 + 8)))
        if night and glow:
            glows.append((cx, top))

        def sh(k):
            return tuple(min(255, int(v * k)) for v in c) + (alpha,)
        left = [t[3], t[2], b_[2], b_[3]]
        right = [t[2], t[1], b_[1], b_[2]]
        d.polygon(left, fill=sh(0.78 if not glow else 1.0))
        d.polygon(right, fill=sh(0.62 if not glow else 0.95))
        d.polygon(t, fill=sh(1.0 * f if not glow else 1.12))
        if s >= 6 and wd == 1 and alpha == 255:
            d.line(t + [t[0]], fill=sh(0.85), width=1)
    if night and glows:
        from PIL import ImageFilter, ImageChops
        layer = Image.new("RGB", img.size, (0, 0, 0))
        ld = ImageDraw.Draw(layer)
        for (gx, gy) in glows:
            ld.ellipse([gx - 3 * s, gy - 3 * s, gx + 3 * s, gy + 3 * s], fill=(120, 105, 70))
        layer = layer.filter(ImageFilter.GaussianBlur(3 * s))
        img = ImageChops.add(img, layer)
    if crop:
        img = img.crop(img.getbbox())
    else:
        bbox = Image.eval(img, lambda v: 0 if v < (30 if night else 50) else v).getbbox()
        if bbox:
            img = img.crop((max(0, bbox[0] - 20), max(0, bbox[1] - 20), min(w, bbox[2] + 20), min(hgt, bbox[3] + 20)))
    Path(path).parent.mkdir(parents=True, exist_ok=True)
    img.save(path)
    return img


def render_top(blocks, R, H, path, labels=None, s=6):
    from PIL import Image, ImageDraw
    n = 2 * R + 1
    img = Image.new("RGB", (n * s, n * s), (16, 28, 48))
    d = ImageDraw.Draw(img)
    tops = {}
    for (x, y, z), b in blocks.items():
        if b != "minecraft:air" and ((x, z) not in tops or tops[(x, z)][0] < y):
            tops[(x, z)] = (y, b)
    for (x, z), (y, b) in tops.items():
        c = colour(b)
        k = 0.7 + 0.3 * min(1, y / 30)
        c = tuple(min(255, int(v * k)) for v in c)
        px, pz = (x + R) * s, (z + R) * s
        d.rectangle([px, pz, px + s - 1, pz + s - 1], fill=c)
    for name, (x, z) in (labels or {}).items():
        px, pz = (x + R) * s + s // 2, (z + R) * s + s // 2
        d.rectangle([px - 4 * len(name) - 4, pz - 8, px + 4 * len(name) + 4, pz + 8], fill=(11, 42, 74))
        d.text((px, pz), name, fill=(255, 255, 255), anchor="mm")
    d.text((8, 8), "N ^", fill=(255, 255, 255))
    img.save(path)


def render_all(blocks, R, H, out, name, labels=None, s=8):
    out = Path(out)
    render_iso(blocks, R, H, out / f"{name}-iso.png", s=s)
    render_iso(blocks, R, H, out / f"{name}-iso-sw.png", flip=True, s=s)
    render_iso(blocks, R, H, out / f"{name}-night.png", s=s, night=True)
    render_top(blocks, R, H, out / f"{name}-map.png", labels, s=max(3, s - 1))
    print("renders in", out)
