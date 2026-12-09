#!/usr/bin/env python3
"""Tiny pixel font for the scoreboard and tab list (jado, 9 Dec: "tiny font for it all").

    python3 resourcepack/tiny_font.py     -> assets/vetosmp/font/tiny.json + textures/font/tiny.png

Letters are 5 px tall small caps (lowercase draws the same as uppercase), digits 3x5. Anything the tiny
font lacks (icons, rank badges, accents) falls back to the normal font, so badges and ● ⚔ ♛ still show.
Use it in TAB / MiniMessage text as <font:vetosmp:tiny>text</font>.
"""
import json
import pathlib

from PIL import Image

from badges import GLYPHS as BADGE_GLYPHS

ROOT = pathlib.Path(__file__).resolve().parent
PNG = ROOT / "src" / "assets" / "vetosmp" / "textures" / "font" / "tiny.png"
JSON = ROOT / "src" / "assets" / "vetosmp" / "font" / "tiny.json"

G = {k: v for k, v in BADGE_GLYPHS.items() if k != " "}
G.update({
    "J": ["..#", "..#", "..#", "#.#", ".#."],
    "K": ["#.#", "#.#", "##.", "#.#", "#.#"],
    "Q": [".#.", "#.#", "#.#", "#.#", ".##"],
    "Y": ["#.#", "#.#", ".#.", ".#.", ".#."],
    "Z": ["###", "..#", ".#.", "#..", "###"],
    "0": ["###", "#.#", "#.#", "#.#", "###"],
    "1": [".#", "##", ".#", ".#", ".#"],
    "2": ["##.", "..#", ".#.", "#..", "###"],
    "3": ["##.", "..#", ".#.", "..#", "##."],
    "4": ["#.#", "#.#", "###", "..#", "..#"],
    "5": ["###", "#..", "##.", "..#", "##."],
    "6": [".##", "#..", "###", "#.#", "###"],
    "7": ["###", "..#", ".#.", ".#.", ".#."],
    "8": ["###", "#.#", "###", "#.#", "###"],
    "9": ["###", "#.#", "###", "..#", "##."],
    ",": [".", ".", ".", "#", "#"],
    ":": [".", "#", ".", "#", "."],
    ";": [".", "#", ".", "#", "#"],
    "!": ["#", "#", "#", ".", "#"],
    "?": ["##.", "..#", ".#.", "...", ".#."],
    "'": ["#", "#", ".", ".", "."],
    '"': ["#.#", "#.#", "...", "...", "..."],
    "-": ["...", "...", "###", "...", "..."],
    "+": ["...", ".#.", "###", ".#.", "..."],
    "=": ["...", "###", "...", "###", "..."],
    "_": ["...", "...", "...", "...", "###"],
    "/": ["..#", "..#", ".#.", "#..", "#.."],
    "(": [".#", "#.", "#.", "#.", ".#"],
    ")": ["#.", ".#", ".#", ".#", "#."],
    "%": ["#.#", "..#", ".#.", "#..", "#.#"],
    "#": [".#.#.", "#####", ".#.#.", "#####", ".#.#."],
    "&": [".#.", "#.#", ".#.", "#.#", ".##"],
    "@": [".##.", "#..#", "#.##", "#...", ".##."],
    "$": [".##", "##.", ".#.", ".##", "##."],
    "·": [".", ".", "#", ".", "."],
    "<": ["..#", ".#.", "#..", ".#.", "..#"],
    ">": ["#..", ".#.", "..#", ".#.", "#.."],
    "[": ["##", "#.", "#.", "#.", "##"],
    "]": ["##", ".#", ".#", ".#", "##"],
})

CELL = 8
COLS = 16


def main():
    chars = list(G) + [c.lower() for c in G if c.isalpha()]
    rows = (len(chars) + COLS - 1) // COLS
    img = Image.new("RGBA", (COLS * CELL, rows * CELL), (0, 0, 0, 0))
    grid = []
    for i, ch in enumerate(chars):
        glyph = G[ch.upper()]
        cx, cy = (i % COLS) * CELL, (i // COLS) * CELL
        for r, line in enumerate(glyph):
            for c, px in enumerate(line):
                if px == "#":
                    img.putpixel((cx + c, cy + 2 + r), (255, 255, 255, 255))   # rows 2-6: sits on the baseline
        if i % COLS == 0:
            grid.append("")
        grid[-1] += ch
    grid[-1] += "\u0000" * (COLS - len(grid[-1]))
    PNG.parent.mkdir(parents=True, exist_ok=True)
    JSON.parent.mkdir(parents=True, exist_ok=True)
    img.save(PNG)
    JSON.write_text(json.dumps({"providers": [
        {"type": "space", "advances": {" ": 3}},
        {"type": "bitmap", "file": "vetosmp:font/tiny.png", "ascent": 7, "height": CELL, "chars": grid},
        {"type": "reference", "id": "minecraft:default"},
    ]}, indent=2, ensure_ascii=True) + "\n", encoding="utf-8")
    print(f"tiny font: {len(chars)} glyphs -> {JSON.relative_to(ROOT)}")


if __name__ == "__main__":
    main()
