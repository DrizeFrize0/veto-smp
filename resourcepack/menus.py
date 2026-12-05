#!/usr/bin/env python3
"""Draws the ice-blue menu backgrounds and adds them (plus "space" characters) to the font.

Run:  python3 resourcepack/menus.py   then   python3 resourcepack/build.py

How custom menus work: a chest menu's title is text, and text can contain font characters that
are pictures. VetoCore writes the title as
    <move left 8 px> <background picture> <move left 169 px> Title text
so the picture covers the whole chest screen and the title still sits where it normally does.
The "move" characters come from a "space" font provider (characters \\uf800-\\uf80f below).
"""
import json
import pathlib

from PIL import Image, ImageDraw

ROOT = pathlib.Path(__file__).resolve().parent
OUT = ROOT / "src" / "assets" / "vetosmp" / "textures" / "font" / "menu"
FONT_JSON = ROOT / "src" / "assets" / "minecraft" / "font" / "default.json"

ICE = (234, 246, 255, 255)
ICE_BLUE = (191, 233, 255, 255)
NAVY = (11, 59, 102, 255)
ROYAL = (21, 101, 192, 255)
SLOT = (168, 216, 245, 255)
SLOT_DARK = (11, 42, 74, 255)
WHITE = (255, 255, 255, 255)

# Space characters: advance in pixels. Negative moves left.
SPACES = {
    "": -1, "": -2, "": -4, "": -8, "": -16, "": -32, "": -64, "": -128,
    "": 1, "": 2, "": 4, "": 8, "": 16, "": 32, "": 64, "": 128,
}

# (name, character, rows of chest slots)
MENUS = [
    ("chest3", "", 3),
    ("chest6", "", 6),
]


# Other pictures in the font (already drawn, not generated): (file, character, ascent, height)
EXTRA = [
    ("vetosmp:font/logo.png", "\ue202", 12, 16),  # Veto logo mark for the tab list header
]


def slot(d: ImageDraw.ImageDraw, x: int, y: int) -> None:
    """An 18x18 slot like vanilla's: dark top-left edge, light bottom-right, blue inside."""
    d.rectangle([x, y, x + 17, y + 17], fill=SLOT)
    d.line([x, y, x + 16, y], fill=SLOT_DARK)
    d.line([x, y, x, y + 16], fill=SLOT_DARK)
    d.line([x + 1, y + 17, x + 17, y + 17], fill=WHITE)
    d.line([x + 17, y + 1, x + 17, y + 17], fill=WHITE)


def draw(rows: int) -> Image.Image:
    h = 114 + rows * 18  # vanilla chest screen height
    img = Image.new("RGBA", (176, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    # body with a 2 px navy border and cut corners
    d.rounded_rectangle([0, 0, 175, h - 1], radius=4, fill=ICE, outline=NAVY, width=2)
    # title band
    d.rounded_rectangle([2, 2, 173, 15], radius=2, fill=ROYAL)
    # snowflake dots in the band corners
    for x in (6, 169):
        d.point([(x, 8), (x - 1, 8), (x + 1, 8), (x, 7), (x, 9)], fill=ICE_BLUE)
    # menu slots
    for r in range(rows):
        for c in range(9):
            slot(d, 7 + c * 18, 17 + r * 18)
    # "Inventory" band, then the player's inventory and hotbar
    inv_y = 17 + rows * 18 + 14  # vanilla: player slots at y = 140 for 6 rows
    d.rounded_rectangle([2, inv_y - 13, 173, inv_y - 3], radius=2, fill=ICE_BLUE)
    for r in range(3):
        for c in range(9):
            slot(d, 7 + c * 18, inv_y + r * 18)
    for c in range(9):
        slot(d, 7 + c * 18, inv_y + 58)
    return img


def main() -> None:
    OUT.mkdir(parents=True, exist_ok=True)
    font = json.loads(FONT_JSON.read_text(encoding="utf-8"))
    font["providers"] = [p for p in font["providers"]
                         if not str(p.get("file", "")).startswith("vetosmp:font/menu/") and p.get("type") != "space"
                         and p.get("file") not in {e[0] for e in EXTRA}]
    font["providers"].insert(0, {"type": "space", "advances": SPACES})
    for name, char, rows in MENUS:
        img = draw(rows)
        img.save(OUT / f"{name}.png")
        # ascent 13: the picture's top lines up with the top of the chest screen
        font["providers"].append({"type": "bitmap", "file": f"vetosmp:font/menu/{name}.png",
                                  "ascent": 13, "height": img.height, "chars": [char]})
        print(f"{name:<7} \\u{ord(char):04x}  176x{img.height}")
    for file, char, ascent, height in EXTRA:
        font["providers"].append({"type": "bitmap", "file": file, "ascent": ascent, "height": height, "chars": [char]})
    FONT_JSON.write_text(json.dumps(font, indent=2, ensure_ascii=True) + "\n", encoding="utf-8")


if __name__ == "__main__":
    main()
