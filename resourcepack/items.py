#!/usr/bin/env python3
"""Draws Veto's custom items (16x16 pixel art) and writes their item and model files.

Run:  python3 resourcepack/items.py   then   python3 resourcepack/build.py
VetoCore gives them with /vitem give <player> <id> (items/VetoItems.java). Keep the ids the same in both.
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


if __name__ == "__main__":
    main()
