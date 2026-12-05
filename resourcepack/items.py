#!/usr/bin/env python3
"""Draws Veto's custom items (16x16 pixel art) and writes their item and model files.

Run:  python3 resourcepack/items.py   then   python3 resourcepack/build.py
VetoCore gives them with /vitem give <player> <id> (items/VetoItems.java). Keep the ids the same in both.
Hats (hat_<id>) are sold in /cosmetics; their ids match cosmetics.hats in VetoCore's config.yml.
"""
import json
import pathlib

from PIL import Image

ROOT = pathlib.Path(__file__).resolve().parent
ASSETS = ROOT / "src" / "assets" / "vetosmp"

CUP = [
    "................",
    "..############..",
    ".#HHHHHHHHHHMM#.",
    "##HMMMMMMMMMMD##",
    "#.#MMMMMMMMMD#.#",
    "#.#MMMMMMMMMD#.#",
    ".##MMMMMMMMMD##.",
    "...#MMMMMMMD#...",
    "....#MMMMMD#....",
    ".....##MD##.....",
    "......#MD#......",
    "......#MD#......",
    ".....#MMMD#.....",
    "....#NNNNNN#....",
    "....#NNNNNN#....",
    "....########....",
]
GLOBE = [
    "................",
    ".....######.....",
    "...##WWWWWW##...",
    "..#WWWWWWWWLW#..",
    "..#WWWWSWWWWW#..",
    ".#WWWWSSSWWWLW#.",
    ".#WWWSSSSSWWWW#.",
    ".#WWWWWTWWWLWW#.",
    ".#WWWWWTWWWWWW#.",
    "..#GGGGGGGGGG#..",
    "..#GGGGGGGGGG#..",
    "...##GGGGGG##...",
    "...#NNNNNNNNN#..",
    "..#NNNNNNNNNNN#.",
    "..#############.",
    "................",
]
MEDAL = [
    "...RR......RR...",
    "...RRR....RRR...",
    "....RRR..RRR....",
    ".....RRRRRR.....",
    "......RRRR......",
    ".....######.....",
    "....#HHMMMM#....",
    "...#HVMMMVMD#...",
    "...#MVMMMVMD#...",
    "...#MMVMVMMD#...",
    "...#MMVMVMMD#...",
    "...#MMMVMMDD#...",
    "....#MMMDDD#....",
    ".....######.....",
    "................",
    "................",
]


def shades(hex_colour: str):
    h = hex_colour.lstrip("#")
    r, g, b = int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16)
    light = tuple(min(255, int(c * 1.25 + 30)) for c in (r, g, b)) + (255,)
    dark = tuple(int(c * 0.6) for c in (r, g, b)) + (255,)
    return (r, g, b, 255), light, dark


def paint(grid, palette):
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y, row in enumerate(grid):
        for x, ch in enumerate(row):
            if ch in palette:
                img.putpixel((x, y), palette[ch])
    return img


OUTLINE = (11, 42, 74, 255)
NAVY_BASE = (21, 101, 192, 255)


def trophy(colour):
    mid, light, dark = shades(colour)
    return paint(CUP, {"#": OUTLINE, "H": light, "M": mid, "D": dark, "N": NAVY_BASE})


ITEMS = {
    "trophy_gold": lambda: trophy("#FFC629"),
    "trophy_silver": lambda: trophy("#B8C4CC"),
    "trophy_bronze": lambda: trophy("#C8743F"),
    "snow_globe": lambda: paint(GLOBE, {"#": OUTLINE, "W": (191, 233, 255, 255), "L": (255, 255, 255, 255), "S": (46, 125, 50, 255),
                                        "T": (93, 64, 55, 255), "G": (255, 255, 255, 255), "N": NAVY_BASE}),
    "veto_medal": lambda: paint(MEDAL, {"#": OUTLINE, "R": (79, 195, 247, 255), "H": (255, 241, 180, 255),
                                        "M": (255, 213, 79, 255), "D": (191, 144, 0, 255), "V": OUTLINE}),
}


# ------------------------------------------------------------------ hats (/cosmetics)
# 3D models worn in the head slot. In the head slot Minecraft draws the model scaled so the player's
# head fills about x/z 1.6-14.4 and y 1.6-14.4, so a hat sits from y 14.4 up. VetoCore gives them as
# paper with item_model vetosmp:hat_<id> and an equippable (head) component (cosmetics/Cosmetics.java).

def swatch(hex_colour, seed):
    """A 16x16 texture of one colour with a little pixel noise, so it doesn't look flat."""
    mid, light, dark = shades(hex_colour)
    img = Image.new("RGBA", (16, 16), mid)
    n = seed
    for y in range(16):
        for x in range(16):
            n = (n * 1103515245 + 12345) & 0x7FFFFFFF
            r = n % 7
            if r == 0:
                img.putpixel((x, y), light)
            elif r == 1:
                img.putpixel((x, y), dark)
    return img


def box(frm, to, texture):
    faces = {f: {"texture": texture} for f in ("north", "south", "east", "west", "up", "down")}
    return {"from": frm, "to": to, "faces": faces}


def crown_elements():
    walls = [
        box([1.5, 14.5, 1.5], [14.5, 17.5, 2.5], "#main"),
        box([1.5, 14.5, 13.5], [14.5, 17.5, 14.5], "#main"),
        box([1.5, 14.5, 2.5], [2.5, 17.5, 13.5], "#main"),
        box([13.5, 14.5, 2.5], [14.5, 17.5, 13.5], "#main"),
    ]
    points = []
    for x, z in [(1.5, 1.5), (12.5, 1.5), (1.5, 12.5), (12.5, 12.5), (7, 1.5), (7, 12.5), (1.5, 7), (12.5, 7)]:
        points.append(box([x, 17.5, z], [x + 2, 19.5, z + 2], "#main"))
    gems = [box([7.25, 15.25, 1.25], [8.75, 16.75, 1.5], "#accent"), box([7.25, 15.25, 14.5], [8.75, 16.75, 14.75], "#accent")]
    return walls + points + gems


HATS = {
    "top_hat": {
        "main": ("#0B2A4A", 3), "accent": ("#4FC3F7", 5),
        "elements": [
            box([-1, 14.4, -1], [17, 15.4, 17], "#main"),
            box([2, 15.4, 2], [14, 25, 14], "#main"),
            box([1.9, 15.4, 1.9], [14.1, 17.4, 14.1], "#accent"),
        ],
    },
    "beanie": {
        "main": ("#4FA3D9", 7), "accent": ("#EAF6FF", 11),
        "elements": [
            box([1.2, 11.5, 1.2], [14.8, 16.2, 14.8], "#main"),
            box([1, 11, 1], [15, 13, 15], "#accent"),
            box([6, 16.2, 6], [10, 19.2, 10], "#accent"),
        ],
    },
    "crown": {"main": ("#FFC629", 13), "accent": ("#4FC3F7", 17), "elements": crown_elements()},
}

HAT_DISPLAY = {
    "head": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]},
    "gui": {"rotation": [30, 225, 0], "translation": [0, -9, 0], "scale": [0.7, 0.7, 0.7]},
    "ground": {"rotation": [0, 0, 0], "translation": [0, -6, 0], "scale": [0.5, 0.5, 0.5]},
    "fixed": {"rotation": [0, 0, 0], "translation": [0, -9, 0], "scale": [0.7, 0.7, 0.7]},
    "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, -4, -2], "scale": [0.4, 0.4, 0.4]},
    "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0, -4, 0], "scale": [0.4, 0.4, 0.4]},
}


def write_hats() -> None:
    for hat_id, hat in HATS.items():
        textures = {}
        for part in ("main", "accent"):
            colour, seed = hat[part]
            name = f"hat_{hat_id}_{part}"
            swatch(colour, seed).save(ASSETS / "textures" / "item" / f"{name}.png")
            textures[part] = f"vetosmp:item/{name}"
        textures["particle"] = textures["main"]
        model = {"textures": textures, "elements": hat["elements"], "display": HAT_DISPLAY}
        (ASSETS / "models" / "item" / f"hat_{hat_id}.json").write_text(json.dumps(model, indent=2) + "\n")
        (ASSETS / "items" / f"hat_{hat_id}.json").write_text(json.dumps(
            {"model": {"type": "minecraft:model", "model": f"vetosmp:item/hat_{hat_id}"}}, indent=2) + "\n")
        print(f"hat_{hat_id}")


def main() -> None:
    for d in ("items", "models/item", "textures/item"):
        (ASSETS / d).mkdir(parents=True, exist_ok=True)
    for item_id, draw in ITEMS.items():
        img = draw()
        img.save(ASSETS / "textures" / "item" / f"{item_id}.png")
        (ASSETS / "models" / "item" / f"{item_id}.json").write_text(json.dumps(
            {"parent": "minecraft:item/generated", "textures": {"layer0": f"vetosmp:item/{item_id}"}}, indent=2) + "\n")
        (ASSETS / "items" / f"{item_id}.json").write_text(json.dumps(
            {"model": {"type": "minecraft:model", "model": f"vetosmp:item/{item_id}"}}, indent=2) + "\n")
        print(item_id)
    write_hats()


if __name__ == "__main__":
    main()
