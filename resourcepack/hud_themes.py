#!/usr/bin/env python3
"""Three Christmas looks for the scoreboard and tab list, all with the real Veto SMP logo (brand/01-branding).

    python3 resourcepack/hud_themes.py [--out DIR]     # draws the art + in-game previews for each theme
    python3 resourcepack/hud_themes.py --use candy     # makes that theme the HUD in the pack (clean = all year)

Same geometry rules as hud.py (the panel hangs from the scoreboard title, lines are 9 GUI px). The logo needs
more room than the old "VETO SMP" plaque, so the panel sticks up LOGO_TOP px above the vanilla box.
"""
from __future__ import annotations

import argparse
import json
import math
import pathlib
import random

from PIL import Image, ImageDraw, ImageFilter, ImageFont

import hud
from hud import S, CONTENT, LINES, BOTTOM, TAB_W, rgba, snow_cap, lights, holly, snowflake, present

ROOT = pathlib.Path(__file__).resolve().parent
LOCKUP = ROOT.parent / "brand" / "01-branding" / "logo-lockup-transparent.png"
# Pixel-exact versions for the "clean" look, drawn by brand/01-branding/logo.mjs. Never resize these.
LOGO_BOARD = ROOT / "art" / "logo-scoreboard.png"
LOGO_TAB = ROOT / "art" / "logo-tab.png"
LOGO_TOP = 30            # GUI px the panel reaches above the vanilla scoreboard box (logo lives here)
PANEL_FILL = 0           # jado 9 Dec: no coloured fill, just border + logo over the game (0-255)
TAB_H = 52               # tab header picture height (GUI px); the TAB config adds blank lines under it

THEMES = {
    "frost": dict(name="Frost", panel=(11, 40, 72), edge=(79, 195, 247), trim=(191, 233, 255), accent=(255, 213, 79)),
    "candy": dict(name="Candy Cane", panel=(58, 10, 18), edge=(230, 57, 70), trim=(255, 255, 255), accent=(255, 213, 79)),
    "clean": dict(name="Clean", panel=(0, 0, 0), edge=(0, 0, 0), trim=(0, 0, 0), accent=(255, 213, 79)),
    "cabin": dict(name="Gingerbread Cabin", panel=(52, 30, 18), edge=(196, 140, 20), trim=(255, 213, 79), accent=(255, 213, 79)),
}


def logo(width_px: int) -> Image.Image:
    """The lockup (mark + VETO SMP, no tagline), width_px texture pixels wide."""
    im = Image.open(LOCKUP).convert("RGBA")
    im = im.crop(im.getbbox())
    h = round(im.height * width_px / im.width)
    return im.resize((width_px, h), Image.LANCZOS)


def glow(img: Image.Image, src: Image.Image, at: tuple[int, int], col, radius: int = 6, alpha: int = 160) -> None:
    mask = Image.new("L", img.size, 0)
    mask.paste(src.getchannel("A"), at)
    mask = mask.filter(ImageFilter.GaussianBlur(radius)).point(lambda v: min(255, v * alpha // 100))
    layer = Image.new("RGBA", img.size, rgba(col, 0))
    layer.putalpha(mask)
    img.alpha_composite(layer)


def candy_border(d: ImageDraw.ImageDraw, box, width: int, red, white) -> None:
    x0, y0, x1, y1 = box
    d.rounded_rectangle(box, radius=8, fill=None, outline=rgba(white), width=width)
    # red diagonal stripes painted over the white frame
    step = 10
    for t in range(-(y1 - y0), (x1 - x0) + (y1 - y0), step):
        pts = [(x0 + t, y0), (x0 + t + 5, y0), (x0 + t + 5 - (y1 - y0), y1), (x0 + t - (y1 - y0), y1)]
        stripe = Image.new("L", (x1 + 1, y1 + 1), 0)
        ImageDraw.Draw(stripe).polygon(pts, fill=255)
        frame = Image.new("L", (x1 + 1, y1 + 1), 0)
        ImageDraw.Draw(frame).rounded_rectangle(box, radius=8, outline=255, width=width)
        d.bitmap((0, 0), Image.composite(frame, Image.new("L", frame.size, 0), stripe), fill=rgba(red))


def planks(d: ImageDraw.ImageDraw, box, base) -> None:
    x0, y0, x1, y1 = box
    rnd = random.Random(4)
    for y in range(y0 + 4, y1 - 2, 14):
        shade = tuple(max(0, c - rnd.randint(0, 8)) for c in base)
        d.rectangle([x0 + 3, y, x1 - 3, y + 12], fill=rgba(shade, 235))
        d.line([x0 + 3, y + 13, x1 - 3, y + 13], fill=rgba((30, 16, 8), 200))
        for _ in range(3):
            gx = rnd.randint(x0 + 10, x1 - 30)
            d.line([gx, y + 5, gx + rnd.randint(10, 24), y + 5], fill=rgba(tuple(c + 10 for c in shade), 180))


def garland(d: ImageDraw.ImageDraw, x0: int, x1: int, y: int, sag: int, seed: int) -> None:
    rnd = random.Random(seed)
    for x in range(x0, x1, 3):
        t = (x - x0) / max(1, x1 - x0)
        yy = y + sag * math.sin(math.pi * t)
        for _ in range(2):
            d.ellipse([x - 4, yy - 4 + rnd.randint(-2, 2), x + 4, yy + 4 + rnd.randint(-2, 2)],
                      fill=rgba(rnd.choice([hud.GREEN, hud.GREEN_DARK, hud.GREEN_LIGHT])))
    lights(d, x0, x1, y + 2, sag, 18, seed=seed)


def scoreboard(theme: str) -> Image.Image:
    t = THEMES[theme]
    W = (CONTENT + 4) * S
    box_top = LOGO_TOP * S
    box_bottom = (LOGO_TOP + 10 + 9 * LINES) * S
    H = box_bottom + (BOTTOM + 4) * S
    img = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    body = [0, 2, W - 1, box_bottom + 3 * S]
    if theme == "cabin":
        d.rounded_rectangle(body, radius=8, fill=rgba(t["panel"], PANEL_FILL), outline=rgba((30, 16, 8)), width=3)
        planks(d, body, t["panel"])
        d.rounded_rectangle([3, body[1] + 3, W - 4, body[3] - 3], radius=6, outline=rgba(t["edge"]), width=2)
    elif theme == "candy":
        d.rounded_rectangle(body, radius=8, fill=rgba(t["panel"], PANEL_FILL))
        candy_border(d, tuple(body), 5, t["edge"], t["trim"])
    else:
        d.rounded_rectangle(body, radius=8, fill=rgba(t["panel"], PANEL_FILL), outline=rgba(t["edge"]), width=2)
        d.rounded_rectangle([3, body[1] + 3, W - 4, body[3] - 3], radius=6, outline=rgba(t["trim"], 90), width=1)
        rnd = random.Random(7)
        for _ in range(10):
            snowflake(d, rnd.randint(150, W - 12), rnd.randint(box_top + 40, box_bottom - 30), rnd.randint(4, 7), t["trim"], 50)
    # Minecraft draws the title (this picture) AFTER the score lines, so anything solid behind the lines covers
    # them (9 Dec: red text on red). Cut the panel open there: the lines sit on vanilla's see-through dark box.
    inset = 7 if theme == "candy" else 5
    clear = Image.new("RGBA", (W - 2 * inset, box_bottom - (box_top + 10 * S)), (0, 0, 0, 0))
    img.paste(clear, (inset, box_top + 10 * S))
    # dotted dividers after section headers (rows 2, 6, 11)
    for row in hud.section_rows():
        y = box_top + (10 + 9 * (row - 1) + 4) * S
        for x in range(36 * S, W - 10, 6):
            d.rectangle([x, y, x + 2, y + 1], fill=rgba(t["accent"], 150))
    # the logo, centred in the space above the first line
    lw = 104 * S
    lg = logo(lw)
    lx, ly = (W - lw) // 2, (box_top + 10 * S - lg.height) // 2 + 3
    if theme == "cabin":                      # hanging wooden sign behind the logo
        sx0, sy0, sx1, sy1 = lx - 8, ly - 2, lx + lw + 8, ly + lg.height + 2
        for rx in (sx0 + 14, sx1 - 14):
            d.line([rx, 0, rx, sy0], fill=rgba((150, 110, 60)), width=2)
        d.rounded_rectangle([sx0, sy0, sx1, sy1], radius=5, fill=rgba((92, 58, 30)), outline=rgba((40, 22, 10)), width=2)
        planks(d, (sx0, sy0, sx1, sy1), (110, 70, 36))
    elif theme == "frost":
        glow(img, lg, (lx, ly), t["edge"], 8, 140)
    else:
        glow(img, lg, (lx, ly), (255, 255, 255), 7, 120)
    img.alpha_composite(lg, (lx, ly))
    if theme == "candy":
        holly(d, 14, box_top + 2)
        holly(d, W - 15, box_top + 2, flip=True)
        snow_cap(d, 8, W - 9, 3, seed=5, depth=5)
    elif theme == "cabin":
        garland(d, 6, W - 7, box_top + 10 * S - 2, 8, seed=2)
    else:
        snow_cap(d, 8, W - 9, 3, seed=5, depth=5)
        for x in range(12, W - 10, 11):      # icicles under the logo row
            L = 4 + (x * 7) % 9
            d.polygon([(x - 2, box_top + 10 * S), (x + 2, box_top + 10 * S), (x, box_top + 10 * S + L)],
                      fill=rgba(hud.ICE_LIGHT, 200))
    # snow drift + presents at the bottom
    rnd = random.Random(11)
    x = 0
    while x < W:
        w = rnd.randint(14, 26)
        h = rnd.randint(5, 9)
        d.ellipse([x, box_bottom + 3 * S - 2, x + w, box_bottom + 3 * S + h + 2], fill=rgba(hud.WHITE))
        x += w - 6
    present(d, 6, box_bottom + 1, 14, 11, hud.RED, hud.GOLD)
    present(d, 21, box_bottom + 4, 10, 8, hud.GREEN, hud.RED_LIGHT)
    present(d, W - 22, box_bottom + 1, 15, 12, hud.ROYAL, hud.WHITE)
    return img


def tab_header(theme: str) -> Image.Image:
    t = THEMES[theme]
    W, H = TAB_W * S, TAB_H * S
    img = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    by0, by1 = 10, H - 18
    if theme == "candy":
        d.rounded_rectangle([20, by0, W - 21, by1], radius=10, fill=rgba(t["panel"], PANEL_FILL))
        candy_border(d, (20, by0, W - 21, by1), 6, t["edge"], t["trim"])
        holly(d, 34, by0 + 6)
        holly(d, W - 35, by0 + 6, flip=True)
    elif theme == "cabin":
        d.rounded_rectangle([20, by0, W - 21, by1], radius=8, fill=rgba(t["panel"], PANEL_FILL), outline=rgba((30, 16, 8)), width=3)
        planks(d, (20, by0, W - 21, by1), t["panel"])
        d.rounded_rectangle([24, by0 + 4, W - 25, by1 - 4], radius=6, outline=rgba(t["edge"]), width=2)
    else:
        d.rounded_rectangle([20, by0, W - 21, by1], radius=10, fill=rgba(t["panel"], PANEL_FILL), outline=rgba(t["edge"]), width=3)
        for x in (60, W - 61):
            snowflake(d, x, (by0 + by1) // 2, 14, t["trim"])
    lw = 120 * S
    lg = logo(lw)
    lx, ly = (W - lw) // 2, (by0 + by1 - lg.height) // 2
    glow(img, lg, (lx, ly), t["edge"] if theme == "frost" else (255, 255, 255), 8, 120)
    img.alpha_composite(lg, (lx, ly))
    snow_cap(d, 26, W - 27, by0 + 2, seed=21, depth=9)
    if theme == "cabin":
        garland(d, 8, W - 9, by1 + 2, 12, seed=4)
    elif theme == "candy":
        lights(d, 8, W - 9, by1 + 3, 12, 22, seed=0)
    else:
        for x in range(28, W - 28, 13):
            L = 6 + (x * 7) % 11
            d.polygon([(x - 3, by1 + 1), (x + 3, by1 + 1), (x, by1 + 1 + L)], fill=rgba(hud.ICE_LIGHT))
    return img


# ---- "clean" (jado, 10 Dec): no frame, no candy cane, just the logo INSIDE vanilla's own boxes -------------
CLEAN_BOARD_H = 10 + 9 * 2      # title row + 2 blank score lines: the logo lives there, above the first text line


def clean_scoreboard() -> Image.Image:
    """Same 128 GUI px width as the old panel (the title maths in HudText stays), only the logo, centred over the
    text column (which starts 5 px in, HudText.board shifts the picture 5 left)."""
    W, H = (CONTENT + 4) * S, CLEAN_BOARD_H * S
    img = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    lg = Image.open(LOGO_BOARD).convert("RGBA")
    x = (5 + CONTENT // 2) * S - lg.width // 2
    img.alpha_composite(lg, (max(0, x), (H - lg.height) // 2))
    return img


def clean_tab_header() -> Image.Image:
    W, H = TAB_W * S, TAB_H * S
    img = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    lg = Image.open(LOGO_TAB).convert("RGBA")
    img.alpha_composite(lg, ((W - lg.width) // 2, 2 * S))
    return img


def clean_tab_footer() -> Image.Image:
    return Image.new("RGBA", (TAB_W * S, hud.FOOT_H * S), (0, 0, 0, 0))


def tab_footer(theme: str) -> Image.Image:
    W, H = TAB_W * S, hud.FOOT_H * S
    img = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    if theme == "frost":
        d.line([6, 2, W - 7, 2], fill=rgba(hud.ICE), width=2)
        for x in range(10, W - 8, 9):
            L = 4 + (x * 5) % 9
            d.polygon([(x - 2, 3), (x + 2, 3), (x, 3 + L)], fill=rgba(hud.ICE_LIGHT))
    elif theme == "candy":
        for x in range(4, W - 4, 8):
            d.rectangle([x, 2, x + 3, 6], fill=rgba(hud.RED if (x // 8) % 2 else hud.WHITE))
    else:
        garland(d, 4, W - 5, 1, 5, seed=9)
    return img


# ----------------------------------------------------------------------------- in-game previews
def mc_font(px: int) -> ImageFont.FreeTypeFont:
    for f in ("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf", "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"):
        try:
            return ImageFont.truetype(f, px)
        except OSError:
            pass
    return ImageFont.load_default()


SAMPLE = [("", None), ("YOU", "gold"), ("\ue000Coins  12,450", None), ("\ue00cPlaytime  6h 12m", None), ("\ue009PvP  OFF", None),
          ("TOWN", "gold"), ("\ue00bMayor  Nulyx", None), ("\ue00eVetoes left  2", None), ("\ue00dRule  No food regen", None),
          ("\ue003Election  in 12d", None), ("EVENT", "gold"), ("\ue004Snowball fight  Sat 7PM", None), ("\ue002Christmas in 16 days", None),
          ("play.vetosmp.net", "sky")]
ICONS = {"\ue000": "coin", "\ue002": "event_star", "\ue003": "vote", "\ue004": "event_star", "\ue009": "heart",
         "\ue00b": "clan_shield", "\ue00c": "home", "\ue00d": "warning", "\ue00e": "vote"}
FONT_TEX = ROOT / "src" / "assets" / "vetosmp" / "textures" / "font"


def tiny(img: Image.Image, x: int, y: int, text: str, col, G: int, shadow: bool = True) -> int:
    """Draws text the way Minecraft draws the pack's tiny font (1 texel = 1 GUI px = G screen px). Returns the end x."""
    from tiny_font import G as GLYPHS
    for ch in text:
        if ch == " ":
            x += 3 * G
            continue
        if ch in ICONS:
            ic = Image.open(FONT_TEX / f"{ICONS[ch]}.png").convert("RGBA")
            ic = ic.resize((ic.width * 8 // ic.height * G, 8 * G), Image.NEAREST)
            img.alpha_composite(ic, (x, y))
            x += ic.width + 2 * G
            continue
        glyph = GLYPHS.get(ch.upper())
        if glyph is None:
            continue
        for r, line in enumerate(glyph):
            for c, px in enumerate(line):
                if px == "#":
                    for dx, dy, cc in (((G, G, tuple(v // 4 for v in col[:3])),) if shadow else ()) + ((0, 0, col[:3]),):
                        img.paste((*cc, 255), (x + c * G + dx, y + (2 + r) * G + dy, x + (c + 1) * G + dx, y + (3 + r) * G + dy))
        x += (len(glyph[0]) + 1) * G
    return x


def tiny_width(text: str, G: int) -> int:
    probe = Image.new("RGBA", (4000, 40))
    return tiny(probe, 0, 0, text, (0, 0, 0), G, shadow=False)


def badge(name: str, G: int) -> Image.Image:
    b = Image.open(FONT_TEX / "badge" / f"{name}.png").convert("RGBA")
    return b.resize((b.width * G, b.height * G), Image.NEAREST)


def preview(theme: str, background: Image.Image) -> Image.Image:
    G = 3                                   # GUI scale 3 for the preview
    bg = background.resize((427 * G, 240 * G)).convert("RGBA")
    board = scoreboard(theme)
    board = board.resize((board.width * G // S, board.height * G // S), Image.NEAREST)
    bx = bg.width - board.width - 2 * G
    by = bg.height // 2 - (LOGO_TOP + 10 + 9 * LINES) * G // 2
    bg.alpha_composite(board, (bx, by))
    for i, (text, kind) in enumerate(SAMPLE):
        y = by + (LOGO_TOP + 10 + 9 * i) * G
        col = {"gold": (255, 213, 79), "sky": (79, 195, 247), None: (234, 246, 255)}[kind]
        x = bx + 4 * G if kind != "sky" else bx + (board.width - tiny_width(text, G)) // 2
        tiny(bg, x, y, text, col, G)
    # tab list in the top middle: vanilla draws a see-through dark box + lighter rows behind player names
    head = tab_header(theme)
    head = head.resize((head.width * G // S, head.height * G // S), Image.NEAREST)
    hx = (bg.width - head.width) // 2
    bg.alpha_composite(head, (hx, 4 * G))
    ty = 4 * G + head.height
    lines = [("Season 1 · 23 days left", (191, 233, 255)), ("\ue00bMayor Nulyx · \ue00dNo food regen", (191, 233, 255)),
             ("Christmas in 16 days", (255, 138, 128))]
    rows = [("founder", "Nulyx"), ("settler", "Friend_01"), ("mod", "Snowy_Mod")]
    box_h = 9 * G * (len(lines) + len(rows)) + 3 * G
    shade = Image.new("RGBA", bg.size, (0, 0, 0, 0))
    sd = ImageDraw.Draw(shade)
    sd.rectangle([hx + 20 * G, ty, hx + head.width - 20 * G, ty + box_h], fill=(0, 0, 0, 128))
    for j in range(len(rows)):
        ry = ty + 9 * G * len(lines) + 2 * G + 9 * G * j
        sd.rectangle([hx + 60 * G, ry, hx + head.width - 60 * G, ry + 8 * G], fill=(255, 255, 255, 32))
    bg.alpha_composite(shade)
    for i, (l, col) in enumerate(lines):
        tiny(bg, hx + head.width // 2 - tiny_width(l, G) // 2, ty + 9 * G * i, l, col, G)
    d = ImageDraw.Draw(bg)
    f = mc_font(7 * G)
    for j, (rank, name) in enumerate(rows):
        ry = ty + 9 * G * len(lines) + 2 * G + 9 * G * j
        b = badge(rank, G)
        bg.alpha_composite(b, (hx + 62 * G, ry))
        tiny(bg, hx + 62 * G + b.width + 3 * G, ry, name, (255, 255, 255), G)
        for k in range(5):   # ping bars
            d.rectangle([hx + head.width - 70 * G + k * 2 * G, ry + (6 - k) * G, hx + head.width - 69 * G + k * 2 * G, ry + 7 * G], fill=(80, 220, 80))
    foot = tab_footer(theme)
    foot = foot.resize((foot.width * G // S, foot.height * G // S), Image.NEAREST)
    bg.alpha_composite(foot, (hx, ty + box_h + G))
    d.text((24, bg.height - 64), f"Design: {THEMES[theme]['name']}", font=mc_font(40), fill=(255, 255, 255))
    return bg.convert("RGB")


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", type=pathlib.Path, default=ROOT / "previews")
    ap.add_argument("--background", type=pathlib.Path, default=ROOT.parent / "spawn" / "renders" / "mayors-square-night.png")
    ap.add_argument("--use", choices=sorted(THEMES))
    a = ap.parse_args()
    a.out.mkdir(parents=True, exist_ok=True)
    src = Image.open(a.background).convert("RGB")
    w, h = src.size
    crop = src.crop((w // 2 - w // 4, h // 2 - h // 7, w // 2 + w // 4, h // 2 + h // 7))
    for theme in [t for t in THEMES if t != "clean"]:
        preview(theme, crop).save(a.out / f"hud-{theme}.png", optimize=True)
        print("preview", a.out / f"hud-{theme}.png")
    if a.use:
        out = hud.OUT
        clean = a.use == "clean"
        board = clean_scoreboard() if clean else scoreboard(a.use)
        header = clean_tab_header() if clean else tab_header(a.use)
        footer = clean_tab_footer() if clean else tab_footer(a.use)
        # "clean" has nothing Christmassy in it, so it is the winter look too. hud.py's framed winter panel can't be
        # used: it is solid, and Minecraft draws it on top of the score lines (see scoreboard() above).
        seasons = ("christmas", "winter") if clean else ("christmas",)
        for season in seasons:
            board.save(out / f"scoreboard_{season}.png", optimize=True)
            header.save(out / f"tab_{season}.png", optimize=True)
            footer.save(out / f"tab_footer_{season}.png", optimize=True)
        font = json.loads(hud.FONT_JSON.read_text(encoding="utf-8"))
        for p in font["providers"]:
            f = str(p.get("file", ""))
            if any(f.endswith(f"hud/scoreboard_{season}.png") for season in seasons):
                p["ascent"], p["height"] = (8, board.height // S) if clean else (8 + LOGO_TOP, board.height // S)
            elif any(f.endswith(f"hud/tab_{season}.png") for season in seasons):
                p["height"] = TAB_H
        hud.FONT_JSON.write_text(json.dumps(font, indent=2, ensure_ascii=True) + "\n", encoding="utf-8")
        print(f"The HUD is now '{a.use}' ({' and '.join(seasons)}). Rebuild the pack: python3 resourcepack/build.py")


if __name__ == "__main__":
    main()
