#!/usr/bin/env python3
"""Draws the rank badges (OWNER, MOD, LEGEND...) as pixel-art PNGs and adds them to the font.

Run:  python3 resourcepack/badges.py   then   python3 resourcepack/build.py

Each badge is a 9 px tall pill: coloured fill, darker outline, tiny 3x5 pixel letters.
It becomes one text character (\\ue100, \\ue101, ...), so LuckPerms prefixes, TAB and chat can show it.
To add a rank: add a line to BADGES, run this script, then use the printed character.
"""
import json
import pathlib

from PIL import Image

ROOT = pathlib.Path(__file__).resolve().parent
FONT_DIR = ROOT / "src" / "assets" / "vetosmp" / "textures" / "font" / "badge"
FONT_JSON = ROOT / "src" / "assets" / "minecraft" / "font" / "default.json"

# (file name, text, fill colour, character). Same colour families as the Discord roles in
# bot/src/setup/layout.ts, which are a bit brighter because names there have no outline.
BADGES = [
    ("owner", "OWNER", "#FF5C7A", ""),
    ("admin", "ADMIN", "#FF7043", ""),
    ("dev", "DEV", "#26C6DA", ""),
    ("srmod", "SR.MOD", "#1565C0", ""),
    ("mod", "MOD", "#1E88E5", ""),
    ("trialmod", "T.MOD", "#64B5F6", ""),
    ("helper", "HELPER", "#4FC3F7", ""),
    ("builder", "BUILDER", "#66BB6A", ""),
    ("founder", "FOUNDER", "#FFD54F", ""),
    ("creator", "CREATOR", "#B388FF", ""),
    ("booster", "BOOSTER", "#F47FFF", ""),
    ("ambassador", "AMBASSADOR", "#69F0AE", ""),
    ("legend", "LEGEND", "#FFB300", ""),
    ("veteran", "VETERAN", "#4FA3D9", ""),
    ("explorer", "EXPLORER", "#80DEEA", ""),
    ("settler", "SETTLER", "#B0BEC5", ""),
]

NAVY = (11, 42, 74, 255)  # brand navy, for text on light fills
WHITE = (255, 255, 255, 255)

# 5 rows each. "#" = pixel. Most letters are 3 wide; M, W and N are 5/4 wide so they stay readable.
GLYPHS = {
    "A": [".#.", "#.#", "###", "#.#", "#.#"],
    "B": ["##.", "#.#", "##.", "#.#", "##."],
    "C": [".##", "#..", "#..", "#..", ".##"],
    "D": ["##.", "#.#", "#.#", "#.#", "##."],
    "E": ["###", "#..", "##.", "#..", "###"],
    "F": ["###", "#..", "##.", "#..", "#.."],
    "G": [".##", "#..", "#.#", "#.#", ".##"],
    "H": ["#.#", "#.#", "###", "#.#", "#.#"],
    "I": ["###", ".#.", ".#.", ".#.", "###"],
    "L": ["#..", "#..", "#..", "#..", "###"],
    "M": ["#...#", "##.##", "#.#.#", "#...#", "#...#"],
    "N": ["#..#", "##.#", "#.##", "#..#", "#..#"],
    "O": [".#.", "#.#", "#.#", "#.#", ".#."],
    "P": ["##.", "#.#", "##.", "#..", "#.."],
    "R": ["##.", "#.#", "##.", "#.#", "#.#"],
    "S": [".##", "#..", ".#.", "..#", "##."],
    "T": ["###", ".#.", ".#.", ".#.", ".#."],
    "U": ["#.#", "#.#", "#.#", "#.#", "###"],
    "V": ["#.#", "#.#", "#.#", "#.#", ".#."],
    "W": ["#...#", "#...#", "#.#.#", "##.##", "#...#"],
    "X": ["#.#", "#.#", ".#.", "#.#", "#.#"],
    ".": [".", ".", ".", ".", "#"],
    " ": ["..", "..", "..", "..", ".."],
}


def hex_rgba(h: str) -> tuple:
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), 255)


def darker(c: tuple, f: float = 0.55) -> tuple:
    return (int(c[0] * f), int(c[1] * f), int(c[2] * f), 255)


def is_light(c: tuple) -> bool:
    return 0.299 * c[0] + 0.587 * c[1] + 0.114 * c[2] > 150


def draw_badge(text: str, colour: str) -> Image.Image:
    fill = hex_rgba(colour)
    ink = NAVY if is_light(fill) else WHITE
    widths = [len(GLYPHS[ch][0]) for ch in text]
    text_w = sum(widths) + len(text) - 1
    w, h = text_w + 6, 9  # 1 outline + 2 padding on each side
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    px = img.load()
    for x in range(w):
        for y in range(h):
            corner = (x in (0, w - 1)) and (y in (0, h - 1))
            if corner:
                continue
            edge = x in (0, w - 1) or y in (0, h - 1)
            px[x, y] = darker(fill) if edge else fill
    # soft highlight on the top inner row
    for x in range(1, w - 1):
        r, g, b, a = px[x, 1]
        px[x, 1] = (min(255, r + 30), min(255, g + 30), min(255, b + 30), a)
    x0 = 3
    for ch, cw in zip(text, widths):
        for row, line in enumerate(GLYPHS[ch]):
            for col, cell in enumerate(line):
                if cell == "#":
                    px[x0 + col, 2 + row] = ink
        x0 += cw + 1
    return img


def main() -> None:
    FONT_DIR.mkdir(parents=True, exist_ok=True)
    for name, text, colour, _ in BADGES:
        draw_badge(text, colour).save(FONT_DIR / f"{name}.png")

    font = json.loads(FONT_JSON.read_text(encoding="utf-8"))
    font["providers"] = [p for p in font["providers"] if not str(p.get("file", "")).startswith("vetosmp:font/badge/")]
    for name, _, _, char in BADGES:
        font["providers"].append({"type": "bitmap", "file": f"vetosmp:font/badge/{name}.png", "ascent": 7, "height": 9, "chars": [char]})
    FONT_JSON.write_text(json.dumps(font, indent=2, ensure_ascii=True) + "\n", encoding="utf-8")

    for name, text, _, char in BADGES:
        print(f"{text:<9} {name:<9} \\u{ord(char):04x}")


if __name__ == "__main__":
    main()
