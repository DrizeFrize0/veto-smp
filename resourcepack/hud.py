#!/usr/bin/env python3
"""Draws the Christmas (and plain winter) scoreboard and tab list art, and adds it to the font.

Run:  python3 resourcepack/hud.py   then   python3 resourcepack/build.py

How it works (no shaders, so it keeps working on new Minecraft versions):
the sidebar title and the tab header are text, and text can contain font characters that are
pictures. The scoreboard title is one big picture (the whole framed panel: banner, lights, snow)
that hangs down behind the score lines, because Minecraft draws the title before the lines.
"space" characters (menus.py) shift it so it lines up exactly with the vanilla box.

The maths, in GUI pixels (vanilla Gui.displayScoreboardSidebar):
    box width  = widest line + 4,  box height = 10 (title row) + 9 per line
    the title is centred over the widest line, so if the title is the widest thing (width CONTENT),
    it starts exactly at the box's left edge + 2.
    Title = <move -2> <panel, CONTENT+4 wide> <move -3>  ->  title width = CONTENT.
Keep every line under CONTENT px (VetoCore's *_short placeholders cut long names) or the box gets
wider than the panel. Change LINES and you must change the TAB config's line count to match.

Characters (keep in sync with VetoCore HudTheme.java and infra/server/tab/):
    \\ue300 scoreboard panel, Christmas     \\ue301 scoreboard panel, winter
    \\ue310 tab header banner, Christmas    \\ue311 tab header banner, winter
    \\ue312 tab footer lights, Christmas    \\ue313 tab footer icicles, winter
    \\ue00b crown  \\ue00c clock  \\ue00d scroll  \\ue00e veto stamp  \\ue00f gift  \\ue010 snowflake
"""
from __future__ import annotations

import json
import math
import pathlib
import random

from PIL import Image, ImageDraw

ROOT = pathlib.Path(__file__).resolve().parent
OUT = ROOT / "src" / "assets" / "vetosmp" / "textures" / "font" / "hud"
FONT_JSON = ROOT / "src" / "assets" / "minecraft" / "font" / "default.json"

S = 2  # texture pixels per GUI pixel: double resolution for finer detail

# ---- scoreboard geometry (GUI pixels)
CONTENT = 124          # the widest a line may be; the panel is CONTENT + 4 wide
LINES = 14             # number of score lines the TAB config uses
TOP = 14               # how far the banner sticks up above the vanilla box
BOTTOM = 8             # snow drift below the box
PANEL_ALPHA = 225      # 0-255: how solid the navy panel is (0 = vanilla see-through grey)

# ---- tab list geometry (GUI pixels)
TAB_W = 220
TAB_H = 44             # header picture; the TAB config adds 4 empty lines under it (5 x 9 = 45)
FOOT_H = 8

# ---- colours
NAVY = (11, 40, 72)
NAVY_DARK = (6, 24, 46)
ROYAL = (21, 101, 192)
ICE = (191, 233, 255)
ICE_LIGHT = (234, 246, 255)
WHITE = (255, 255, 255)
SNOW_SHADE = (200, 222, 240)
RED = (198, 40, 40)
RED_DARK = (127, 20, 28)
RED_LIGHT = (255, 82, 82)
GOLD = (255, 213, 79)
GOLD_DARK = (196, 140, 20)
GREEN = (46, 125, 50)
GREEN_DARK = (27, 80, 32)
GREEN_LIGHT = (102, 187, 106)
BULBS = [RED_LIGHT, GOLD, (105, 240, 174), (79, 195, 247)]


def rgba(c, a=255):
    return (*c, a)


# 5x7 letters for the banners
BIG = {
    "V": ["#...#", "#...#", "#...#", "#...#", ".#.#.", ".#.#.", "..#.."],
    "E": ["#####", "#....", "#....", "####.", "#....", "#....", "#####"],
    "T": ["#####", "..#..", "..#..", "..#..", "..#..", "..#..", "..#.."],
    "O": [".###.", "#...#", "#...#", "#...#", "#...#", "#...#", ".###."],
    "S": [".####", "#....", "#....", ".###.", "....#", "....#", "####."],
    "M": ["#...#", "##.##", "#.#.#", "#.#.#", "#...#", "#...#", "#...#"],
    "P": ["####.", "#...#", "#...#", "####.", "#....", "#....", "#...."],
    " ": ["...", "...", "...", "...", "...", "...", "..."],
}


def text_width(text: str, scale: int) -> int:
    return sum((len(BIG[ch][0]) + 1) * scale for ch in text) - scale


def draw_text(img: Image.Image, x: int, y: int, text: str, scale: int, face, shade, outline) -> None:
    """Pixel letters with a 1 px outline. x, y, scale in texture pixels."""
    d = ImageDraw.Draw(img)
    cells = []
    cx = x
    for ch in text:
        rows = BIG[ch]
        for r, row in enumerate(rows):
            for c, v in enumerate(row):
                if v == "#":
                    cells.append((cx + c * scale, y + r * scale, r))
        cx += (len(rows[0]) + 1) * scale
    o = max(1, scale // 2)
    for px, py, _ in cells:  # outline first
        d.rectangle([px - o, py - o, px + scale - 1 + o, py + scale - 1 + o + o], fill=rgba(outline))
    for px, py, r in cells:
        d.rectangle([px, py, px + scale - 1, py + scale - 1], fill=rgba(face if r < 4 else shade))


def snow_cap(d: ImageDraw.ImageDraw, x0: int, x1: int, y: int, seed: int, depth: int = 6) -> None:
    """Lumpy snow along a top edge (texture pixels): y is the edge, snow sits on it and drips a bit."""
    rnd = random.Random(seed)
    x = x0
    while x < x1:
        w = rnd.randint(8, 16)
        h = rnd.randint(depth - 2, depth + 1)
        d.ellipse([x, y - h, min(x + w, x1), y + h // 2], fill=rgba(WHITE))
        x += w - 4
    d.rectangle([x0 + 2, y - 2, x1 - 2, y + 1], fill=rgba(WHITE))
    for _ in range((x1 - x0) // 22):  # icicle drips
        ix = rnd.randint(x0 + 6, x1 - 6)
        L = rnd.randint(3, 7)
        d.polygon([(ix - 2, y + 1), (ix + 2, y + 1), (ix, y + 1 + L)], fill=rgba(ICE_LIGHT))
    # shading under the snow
    d.line([x0 + 3, y + 2, x1 - 3, y + 2], fill=rgba(SNOW_SHADE, 200))


def lights(d: ImageDraw.ImageDraw, x0: int, x1: int, y: int, sag: int, gap: int, seed: int = 0) -> None:
    """A string of fairy lights hanging between x0 and x1 (texture pixels)."""
    pts = []
    for x in range(x0, x1 + 1, 2):
        t = (x - x0) / max(1, x1 - x0)
        pts.append((x, y + sag * math.sin(math.pi * t)))
    d.line(pts, fill=rgba(GREEN_DARK), width=2)
    i = seed
    for x in range(x0 + gap // 2, x1 - 2, gap):
        t = (x - x0) / max(1, x1 - x0)
        by = int(y + sag * math.sin(math.pi * t)) + 1
        col = BULBS[i % len(BULBS)]
        d.rectangle([x - 1, by, x + 1, by + 1], fill=rgba((40, 40, 40)))  # socket
        d.ellipse([x - 3, by + 2, x + 3, by + 9], fill=rgba(col))
        d.ellipse([x - 6, by - 1, x + 6, by + 12], outline=rgba(col, 60), width=2)  # glow
        d.point([(x - 1, by + 3), (x - 1, by + 4)], fill=rgba(WHITE))
        i += 1


def holly(d: ImageDraw.ImageDraw, x: int, y: int, flip: bool = False) -> None:
    """Two holly leaves and three berries centred on x, y (texture pixels)."""
    s = -1 if flip else 1
    for ang in (-1, 1):
        cx = x + s * ang * 7
        d.polygon([(x, y), (cx, y - 5), (x + s * ang * 14, y - 1), (cx + s * ang * 2, y + 4)], fill=rgba(GREEN))
        d.line([(x, y), (x + s * ang * 12, y - 1)], fill=rgba(GREEN_DARK), width=1)
    for bx, by in ((x - 3, y - 1), (x + 3, y - 1), (x, y + 3)):
        d.ellipse([bx - 3, by - 3, bx + 3, by + 3], fill=rgba(RED_LIGHT), outline=rgba(RED_DARK))
        d.point((bx - 1, by - 1), fill=rgba(WHITE))


def snowflake(d: ImageDraw.ImageDraw, x: int, y: int, r: int, col, alpha: int = 255) -> None:
    for a in range(3):
        ang = a * math.pi / 3
        dx, dy = r * math.cos(ang), r * math.sin(ang)
        d.line([(x - dx, y - dy), (x + dx, y + dy)], fill=rgba(col, alpha), width=1)
    d.point((x, y), fill=rgba(WHITE, alpha))


def present(d: ImageDraw.ImageDraw, x: int, y: int, w: int, h: int, box, ribbon) -> None:
    d.rectangle([x, y, x + w, y + h], fill=rgba(box), outline=rgba(tuple(int(c * 0.6) for c in box)))
    d.rectangle([x + w // 2 - 1, y, x + w // 2 + 1, y + h], fill=rgba(ribbon))
    d.rectangle([x, y + h // 3, x + w, y + h // 3 + 2], fill=rgba(ribbon))
    d.ellipse([x + w // 2 - 6, y - 5, x + w // 2 - 1, y + 1], outline=rgba(ribbon), width=2)
    d.ellipse([x + w // 2 + 1, y - 5, x + w // 2 + 6, y + 1], outline=rgba(ribbon), width=2)


# ----------------------------------------------------------------------------- scoreboard panel
def section_rows() -> dict[int, str]:
    """Which score lines are section headers (1-based) -> dotted line colour. Matches the TAB config."""
    return {2: "gold", 6: "gold", 11: "gold"}


def scoreboard(christmas: bool) -> Image.Image:
    W = (CONTENT + 4) * S
    box_top = TOP * S
    box_bottom = (TOP + 10 + 9 * LINES) * S
    H = box_bottom + BOTTOM * S
    img = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)

    # panel body
    d.rounded_rectangle([0, box_top, W - 1, box_bottom - 1], radius=6, fill=rgba(NAVY, PANEL_ALPHA),
                        outline=rgba(ROYAL), width=2)
    d.rounded_rectangle([2, box_top + 2, W - 3, box_bottom - 3], radius=5, outline=rgba(ICE, 90), width=1)
    # faint snowflakes in the background
    rnd = random.Random(7)
    for _ in range(9):
        snowflake(d, rnd.randint(150, W - 12), rnd.randint(box_top + 40, box_bottom - 30), rnd.randint(4, 7), ICE, 45)

    # section dividers: a dotted line right of the header text
    for row, _ in section_rows().items():
        y = box_top + (10 + 9 * (row - 1) + 4) * S
        col = GOLD if christmas else ICE
        for x in range(36 * S, W - 8, 6):
            d.rectangle([x, y, x + 2, y + 1], fill=rgba(col, 150))

    # banner plaque over the title row
    pw, ph = 90 * S, 19 * S
    px0 = (W - pw) // 2
    py0 = box_top + 10 * S - ph + 1 * S
    face, edge, dark = (RED, GOLD, RED_DARK) if christmas else (ROYAL, ICE, NAVY_DARK)
    d.rounded_rectangle([px0 - 2, py0 - 2, px0 + pw + 1, py0 + ph + 3], radius=6, fill=rgba(dark))
    d.rounded_rectangle([px0, py0, px0 + pw - 1, py0 + ph - 1], radius=5, fill=rgba(face), outline=rgba(edge), width=2)
    d.line([px0 + 6, py0 + 4, px0 + pw - 7, py0 + 4], fill=rgba(WHITE, 70), width=1)
    tw = text_width("VETO SMP", S)
    draw_text(img, (W - tw) // 2, py0 + (ph - 7 * S) // 2 + 1, "VETO SMP", S, WHITE, ICE, dark)
    snow_cap(d, px0 + 2, px0 + pw - 2, py0 + 1, seed=3, depth=7)
    if christmas:
        holly(d, px0 + 2, py0 + ph // 2 + 2)
        holly(d, px0 + pw - 3, py0 + ph // 2 + 2, flip=True)
        # lights across the top of the panel, under the banner
        lights(d, 6, W - 7, box_top + 10 * S + 2, 7, 16, seed=1)
    else:
        for x in (px0 - 10, px0 + pw + 9):
            snowflake(d, x, py0 + ph // 2, 8, ICE)

    # snow drift along the bottom edge (and sitting on the top corners of the box)
    rnd = random.Random(11)
    x = 0
    while x < W:
        w = rnd.randint(14, 26)
        h = rnd.randint(5, 9)
        d.ellipse([x, box_bottom - 2, x + w, box_bottom + h + 4], fill=rgba(WHITE))
        x += w - 6
    d.line([4, box_bottom + 3, W - 5, box_bottom + 3], fill=rgba(SNOW_SHADE), width=1)
    snow_cap(d, 4, px0 - 8, box_top + 1, seed=5, depth=4)
    snow_cap(d, px0 + pw + 8, W - 5, box_top + 1, seed=6, depth=4)
    if christmas:
        present(d, 6, box_bottom + 1, 14, 11, RED, GOLD)
        present(d, 21, box_bottom + 4, 10, 8, GREEN, RED_LIGHT)
        present(d, W - 22, box_bottom + 1, 15, 12, ROYAL, WHITE)
    return img


# ----------------------------------------------------------------------------- tab list
def tab_header(christmas: bool) -> Image.Image:
    W, H = TAB_W * S, TAB_H * S
    img = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    face, edge, dark = (RED, GOLD, RED_DARK) if christmas else (ROYAL, ICE, NAVY_DARK)
    # ribbon banner with folded ends
    by0, by1 = 14, H - 22
    tail = [(4, by0 + 12), (34, by0 + 12), (34, by1 + 10), (4, by1 + 10), (14, (by0 + by1) // 2 + 11)]
    d.polygon(tail, fill=rgba(dark))
    d.polygon([(W - 1 - x, y) for x, y in tail], fill=rgba(dark))
    d.rounded_rectangle([24, by0, W - 25, by1], radius=8, fill=rgba(face), outline=rgba(edge), width=3)
    d.line([34, by0 + 6, W - 35, by0 + 6], fill=rgba(WHITE, 70), width=2)
    scale = 2 * S
    tw = text_width("VETO SMP", scale)
    draw_text(img, (W - tw) // 2 + 14, (by0 + by1) // 2 - 7 * scale // 2 + 1, "VETO SMP", scale, WHITE, ICE, dark)
    # logo mark from the existing font picture
    logo = Image.open(ROOT / "src" / "assets" / "vetosmp" / "textures" / "font" / "logo.png").convert("RGBA")
    logo = logo.resize((40, 40), Image.NEAREST)
    img.alpha_composite(logo, ((W - tw) // 2 - 40, (by0 + by1) // 2 - 20))
    snow_cap(d, 30, W - 31, by0 + 2, seed=21, depth=9)
    if christmas:
        holly(d, 30, by0 + 6)
        holly(d, W - 31, by0 + 6, flip=True)
        lights(d, 10, W - 11, by1 + 4, 14, 22, seed=0)
    else:
        for x in (52, W - 53):
            snowflake(d, x, (by0 + by1) // 2 + 2, 12, ICE)
        for x in range(30, W - 30, 14):  # icicles under the ribbon
            L = 6 + (x * 7) % 11
            d.polygon([(x - 3, by1 + 1), (x + 3, by1 + 1), (x, by1 + 1 + L)], fill=rgba(ICE_LIGHT))
    return img


def tab_footer(christmas: bool) -> Image.Image:
    W, H = TAB_W * S, FOOT_H * S
    img = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    if christmas:
        lights(d, 4, W // 2, 1, 7, 20, seed=1)
        lights(d, W // 2, W - 5, 1, 7, 20, seed=3)
    else:
        d.line([6, 2, W - 7, 2], fill=rgba(ICE), width=2)
        for x in range(10, W - 8, 9):
            L = 4 + (x * 5) % 9
            d.polygon([(x - 2, 3), (x + 2, 3), (x, 3 + L)], fill=rgba(ICE_LIGHT))
    return img


# ----------------------------------------------------------------------------- 9x9 icons
PAL = {".": None, "G": GOLD, "g": GOLD_DARK, "R": RED_LIGHT, "r": RED, "W": WHITE, "I": ICE, "B": (79, 195, 247),
       "N": NAVY, "n": (60, 90, 130), "K": (30, 30, 40), "Y": (255, 236, 179), "E": GREEN_LIGHT, "e": GREEN,
       "P": (240, 220, 170), "p": (190, 160, 110)}
ICONS = {
    "crown": ("", [
        ".........",
        "G...G...G",
        "GG.GRG.GG",
        "GGGGGGGGG",
        "GBGGRGGBG",
        "GGGGGGGGG",
        "ggggggggg",
        ".........",
        ".........",
    ]),
    "clock": ("", [
        "..nnnnn..",
        ".nWWWWWn.",
        "nWWWNWWWn",
        "nWWWNWWWn",
        "nWWWNNNWn",
        "nWWWWWWWn",
        "nWWWWWWWn",
        ".nWWWWWn.",
        "..nnnnn..",
    ]),
    "scroll": ("", [
        ".ppppppp.",
        "pPPPPPPPp",
        ".PnnnnnP.",
        ".PPPPPPP.",
        ".PnnnnPP.",
        ".PPPPPPP.",
        ".PnnnnnP.",
        "pPPPPPPPp",
        ".ppppppp.",
    ]),
    "stamp": ("", [
        "..rrrrr..",
        ".rRRRRRr.",
        "rRWRRRWRr",
        "rRRWRWRRr",
        "rRRRWRRRr",
        "rRRWRWRRr",
        "rRWRRRWRr",
        ".rRRRRRr.",
        "..rrrrr..",
    ]),
    "gift": ("", [
        "..G...G..",
        "...G.G...",
        "rrrrGrrrr",
        "RRRRGRRRR",
        "GGGGGGGGG",
        "RRRRGRRRR",
        "RRRRGRRRR",
        "RRRRGRRRR",
        "rrrrGrrrr",
    ]),
    "snowflake": ("", [
        "....I....",
        ".I..I..I.",
        "..I.I.I..",
        "...WWW...",
        "IIIWWWIII",
        "...WWW...",
        "..I.I.I..",
        ".I..I..I.",
        "....I....",
    ]),
}


def icon(rows: list[str]) -> Image.Image:
    img = Image.new("RGBA", (9 * S, 9 * S), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            col = PAL[ch]
            if col:
                d.rectangle([x * S, y * S, x * S + S - 1, y * S + S - 1], fill=rgba(col))
    return img


# ----------------------------------------------------------------------------- font
def build() -> list[dict]:
    OUT.mkdir(parents=True, exist_ok=True)
    providers = []

    def add(name: str, img: Image.Image, char: str, ascent: int) -> None:
        img.save(OUT / f"{name}.png", optimize=True)
        providers.append({"type": "bitmap", "file": f"vetosmp:font/hud/{name}.png",
                          "ascent": ascent, "height": img.height // S, "chars": [char]})
        print(f"{name:<18} \\u{ord(char):04x}  {img.width // S}x{img.height // S} GUI px")

    # ascent: the title is drawn 9 px above the first line; its box starts 1 px higher -> 8, plus the overhang
    add("scoreboard_christmas", scoreboard(True), "", 8 + TOP)
    add("scoreboard_winter", scoreboard(False), "", 8 + TOP)
    add("tab_christmas", tab_header(True), "", 8)
    add("tab_winter", tab_header(False), "", 8)
    add("tab_footer_christmas", tab_footer(True), "", 7)
    add("tab_footer_winter", tab_footer(False), "", 7)
    for name, (char, rows) in ICONS.items():
        add(f"icon_{name}", icon(rows), char, 8)
    return providers


def main() -> None:
    providers = build()
    font = json.loads(FONT_JSON.read_text(encoding="utf-8"))
    font["providers"] = [p for p in font["providers"] if not str(p.get("file", "")).startswith("vetosmp:font/hud/")]
    font["providers"].extend(providers)
    FONT_JSON.write_text(json.dumps(font, indent=2, ensure_ascii=True) + "\n", encoding="utf-8")


if __name__ == "__main__":
    main()
