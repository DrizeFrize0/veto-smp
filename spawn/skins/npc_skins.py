#!/usr/bin/env python3
"""Skins for every hub NPC, painted from scratch (no Mojang or player textures, so they are ours to use).
jado (10 Dec): "change the npc's skin bro they look so bad". Version 2: shaded faces (light from the top-front),
real faces with eyes/brows/nose/mouth, hair, beards, layered hats, scarves, belts, buttons, gloves and boots.

    python3 spawn/skins/npc_skins.py     -> spawn/skins/<npc>_v2.png (64x64, classic arms) + preview.png

hub-commands.txt sets them with `npc skin <npc> <npc>_v2.png` (configure.py copies them to plugins/FancyNpcs/skins).
FancyNpcs signs them through MineSkin; a key (mineskin_api_key) only makes that faster. Bump VERSION when the
pictures change: FancyNpcs caches a skin by its file name.
"""
import pathlib
import random

from PIL import Image, ImageDraw

HERE = pathlib.Path(__file__).resolve().parent
VERSION = "v2"

# part -> (x, y, w, h, d) in the standard 64x64 layout
PARTS = {
    "head": (0, 0, 8, 8, 8), "hat": (32, 0, 8, 8, 8),
    "body": (16, 16, 8, 12, 4), "jacket": (16, 32, 8, 12, 4),
    "rarm": (40, 16, 4, 12, 4), "rsleeve": (40, 32, 4, 12, 4),
    "larm": (32, 48, 4, 12, 4), "lsleeve": (48, 48, 4, 12, 4),
    "rleg": (0, 16, 4, 12, 4), "rpants": (0, 32, 4, 12, 4),
    "lleg": (16, 48, 4, 12, 4), "lpants": (0, 48, 4, 12, 4),
}
SHADE = {"top": 1.12, "front": 1.0, "right": 0.88, "left": 0.88, "back": 0.80, "bottom": 0.70}


def faces(part):
    x, y, w, h, d = PARTS[part]
    return {"top": (x + d, y, w, d), "bottom": (x + d + w, y, w, d), "right": (x, y + d, d, h),
            "front": (x + d, y + d, w, h), "left": (x + d + w, y + d, d, h), "back": (x + d + w + d, y + d, w, h)}


def hexc(h):
    h = h.lstrip("#")
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))


class Skin:
    def __init__(self, seed):
        self.im = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
        self.rnd = random.Random(seed)

    def px(self, part, face, u, v, col, shade=True, noise=5):
        fx, fy, w, h = faces(part)[face]
        if not (0 <= u < w and 0 <= v < h) or col is None:
            return
        if isinstance(col, str):
            col = hexc(col)
        k = SHADE[face] if shade else 1.0
        n = self.rnd.randint(-noise, noise) if noise else 0
        c = tuple(max(0, min(255, int(ch * k) + n)) for ch in col[:3])
        self.im.putpixel((fx + u, fy + v), (*c, col[3] if len(col) == 4 else 255))

    def paint(self, part, fn, only=None, noise=5):
        """fn(face, u, v, w, h) -> colour or None."""
        for face, (_, _, w, h) in faces(part).items():
            if only and face not in only:
                continue
            for v in range(h):
                for u in range(w):
                    self.px(part, face, u, v, fn(face, u, v, w, h), noise=noise)


# --- building blocks ----------------------------------------------------------------------------------------
def body_skin(s, tone):
    for p in ("head", "body", "rarm", "larm", "rleg", "lleg"):
        s.paint(p, lambda f, u, v, w, h: tone, noise=3)


def face(s, tone, eye="#3E6FB0", brow="#4A3020", mouth="#9C4A3C", beard=None, blush=True, glasses=None):
    dark = tuple(int(c * 0.86) for c in hexc(tone) if True)
    s.px("head", "front", 1, 4, "#FFFFFF", noise=0)
    s.px("head", "front", 2, 4, eye, noise=0)
    s.px("head", "front", 5, 4, eye, noise=0)
    s.px("head", "front", 6, 4, "#FFFFFF", noise=0)
    for u in (1, 2, 5, 6):
        s.px("head", "front", u, 3, brow, noise=2)
    s.px("head", "front", 3, 5, dark, noise=0)            # nose shadow
    s.px("head", "front", 4, 5, dark, noise=0)
    if blush:
        s.px("head", "front", 1, 5, (232, 150, 140), noise=2)
        s.px("head", "front", 6, 5, (232, 150, 140), noise=2)
    for u in (3, 4):
        s.px("head", "front", u, 6, mouth, noise=0)
    if beard:
        b = hexc(beard)
        for u in range(8):
            for v in (5, 6, 7):
                if v == 5 and u in (2, 3, 4, 5):
                    continue                              # moustache gap around the nose
                if v == 6 and u in (3, 4):
                    s.px("head", "front", u, v, tuple(int(c * 0.8) for c in b), noise=4)
                    continue
                s.px("head", "front", u, v, b, noise=8)
        for side in ("left", "right"):
            for u in range(8):
                for v in (5, 6, 7):
                    s.px("head", side, u, v, b, noise=8)
        for u in range(8):
            for v in range(8):
                s.px("head", "bottom", u, v, b, noise=8)
    if glasses:
        g = hexc(glasses)
        for u in (0, 3, 4, 7):
            s.px("hat", "front", u, 4, g, noise=0)
        for u in (1, 2, 5, 6):
            s.px("hat", "front", u, 3, g, noise=0)
            s.px("hat", "front", u, 5, g, noise=0)


def hair(s, col, style="short"):
    c = hexc(col)
    hi = tuple(min(255, int(x * 1.18)) for x in c)

    def fn(f, u, v, w, h):
        if f == "top":
            return hi if (u + v) % 5 == 0 else c
        if f == "back":
            return c if style in ("long", "short") or v < 6 else None
        if f in ("left", "right"):
            if style == "long":
                return c
            return c if v < 3 or (v < 5 and u in ((5, 6, 7) if f == "right" else (0, 1, 2))) else None
        if f == "front":
            if style == "fringe":
                return c if v < 3 and not (v == 2 and u in (2, 5)) else None
            return c if v < 2 or (v == 2 and u in (0, 7)) else None
        return None
    s.paint("head", fn, noise=8)
    if style == "long":
        s.paint("hat", lambda f, u, v, w, h: c if f in ("left", "right", "back") and v >= 2 else None, noise=8)


def outfit_body(s, coat, trim=None, belt=None, buckle="#F0C040", buttons=None, open_front=None, scarf=None,
                apron=None, sash=None, collar=None):
    coat_c = hexc(coat)

    def fn(f, u, v, w, h):
        if apron and f == "front" and v >= 3:
            return apron
        if open_front and f == "front" and u in (3, 4):
            return open_front
        if belt and v in (7, 8) and f != "top":
            if f == "front" and u in (3, 4):
                return buckle
            return belt
        if trim and f != "top" and v == 11:
            return trim
        if trim and f == "front" and u in (3, 4) and v > 1:
            return trim
        return coat_c
    s.paint("body", fn)
    if buttons:
        for v in (2, 4, 9):
            s.px("body", "front", 4 if not trim else 2, v, buttons, noise=0)
    if collar:
        for u in range(8):
            s.px("body", "front", u, 0, collar)
        s.px("body", "front", 3, 1, collar)
        s.px("body", "front", 4, 1, collar)
    if scarf:
        sc = hexc(scarf)
        st = tuple(int(x * 0.75) for x in sc)
        s.paint("jacket", lambda f, u, v, w, h: (sc if (u + v) % 3 else st) if v <= 1 and f != "bottom" else None)
        for v in range(2, 7):
            s.px("jacket", "front", 5, v, sc if v % 2 else st)
            s.px("jacket", "front", 6, v, sc)
    if sash:
        for v in range(12):
            u = 7 - int(v * 8 / 12)
            s.px("jacket", "front", u, v, sash)
            if u - 1 >= 0:
                s.px("jacket", "front", u - 1, v, sash)


def arms(s, sleeve, cuff=None, glove=None, tone="#E0AC8C"):
    for a in ("rarm", "larm"):
        def fn(f, u, v, w, h):
            if f == "bottom":
                return glove or tone
            if glove and v >= 10:
                return glove
            if cuff and v == 9:
                return cuff
            if v >= 10:
                return tone
            return sleeve
        s.paint(a, fn)


def legs(s, pants, boots="#2A2220", boot_from=9, stripe=None, cuff=None):
    for l in ("rleg", "lleg"):
        def fn(f, u, v, w, h):
            if f == "bottom" or v >= boot_from:
                return boots if v != boot_from or f == "top" else tuple(int(c * 1.15) for c in hexc(boots))
            if cuff and v == boot_from - 1:
                return cuff
            if stripe and f in ("left", "right") and u == 1:
                return stripe
            return pants
        s.paint(l, fn)


def beanie(s, col, band="#FFFFFF", pom="#FFFFFF", stripes=None):
    c = hexc(col)

    def fn(f, u, v, w, h):
        if f == "bottom":
            return None
        if f == "top":
            return pom if 3 <= u <= 4 and 3 <= v <= 4 else c
        if v == 2:
            return band
        if v < 2:
            return (stripes if stripes and (u % 3 == 0) else c)
        return None
    s.paint("hat", fn, noise=7)


def santa_hat(s):
    def fn(f, u, v, w, h):
        if f == "bottom":
            return None
        if f == "top":
            return "#FFFFFF" if (u >= 5 and v >= 5) else "#C8202C"
        if v == 2:
            return "#F4F4F4"
        return "#C8202C" if v < 2 else None
    s.paint("hat", fn, noise=8)
    s.px("hat", "right", 1, 3, "#FFFFFF")
    s.px("hat", "right", 1, 4, "#F0F0F0")                 # the bobble flops down the side


def elf_hat(s, a="#2E7D32", b="#C62828"):
    def fn(f, u, v, w, h):
        if f == "bottom":
            return None
        if f == "top":
            return a if (u // 2 + v // 2) % 2 else b
        if v == 2:
            return "#F0C040" if u % 2 else "#FFFFFF"
        return (a if u % 4 < 2 else b) if v < 2 else None
    s.paint("hat", fn, noise=6)
    s.px("hat", "back", 3, 3, "#F0C040", noise=0)          # bell


def top_hat(s, col="#1B1B1F", band="#F0C040"):
    def fn(f, u, v, w, h):
        if f == "bottom":
            return None
        if f == "top":
            return col
        if v == 2:
            return band
        return col if v < 2 else None
    s.paint("hat", fn, noise=3)


def cap(s, col, visor="#1A1A1A", badge=None):
    def fn(f, u, v, w, h):
        if f == "bottom":
            return None
        if f == "top":
            return col
        if f == "front" and v == 2:
            return visor
        return col if v < 2 else None
    s.paint("hat", fn, noise=4)
    if badge:
        s.px("hat", "front", 3, 1, badge, noise=0)
        s.px("hat", "front", 4, 1, badge, noise=0)


def earmuffs(s, col):
    for side in ("left", "right"):
        for v in (3, 4, 5):
            for u in (2, 3, 4, 5):
                s.px("hat", side, u, v, col, noise=6)
    s.paint("hat", lambda f, u, v, w, h: col if f == "top" and u in (3, 4) else None)


# --- the cast ---------------------------------------------------------------------------------------------
TONES = {"light": "#E8BC9C", "fair": "#F2CDB0", "tan": "#C98E66", "brown": "#8D5A3B", "deep": "#5E3A26"}


def santa():
    s = Skin("santa"); t = TONES["fair"]
    body_skin(s, t); face(s, t, eye="#2E5E9E", brow="#FFFFFF", beard="#F6F6F6")
    hair(s, "#EDEDED", "short"); santa_hat(s)
    outfit_body(s, "#C8202C", trim="#F6F6F6", belt="#1E1A18")
    arms(s, "#C8202C", cuff="#F6F6F6", glove="#1E1A18", tone=t)
    legs(s, "#B01C28", boots="#1E1A18", boot_from=8)
    return s


def mayor():
    s = Skin("mayor"); t = TONES["light"]
    body_skin(s, t); face(s, t, eye="#4E6E3A", brow="#5A4030", beard=None)
    hair(s, "#5A4030", "short"); top_hat(s, band="#C62828")
    outfit_body(s, "#1F2A44", collar="#FFFFFF", buttons="#F0C040", sash="#F0C040", trim=None)
    arms(s, "#1F2A44", cuff="#FFFFFF", tone=t)
    legs(s, "#2B2B33", boots="#141414", boot_from=10)
    return s


def businessman():
    s = Skin("shop"); t = TONES["tan"]
    body_skin(s, t); face(s, t, eye="#3A2A1A", brow="#2A1A10")
    hair(s, "#2A1A10", "fringe")
    outfit_body(s, "#26324F", open_front="#F4F4F8", collar="#F4F4F8", scarf=None)
    for v in range(1, 8):
        s.px("body", "front", 3 + (v % 2 == 0), v, "#C62828", noise=0)   # tie
    s.paint("jacket", lambda f, u, v, w, h: "#2E7D32" if f == "front" and u == 1 and v == 2 else None)  # holly pin
    arms(s, "#26324F", cuff="#F4F4F8", tone=t)
    legs(s, "#2D2D38", boots="#151515", boot_from=10)
    return s


def tree_guide():
    """The Wild guide: a ranger in a green parka with a pine-needle hood, not a block of bark."""
    s = Skin("wild"); t = TONES["brown"]
    body_skin(s, t); face(s, t, eye="#2E7D32", brow="#2A1A10")
    hair(s, "#2A1A10", "short"); beanie(s, "#2E7D32", band="#6D4C41", pom="#A5D6A7", stripes="#1B5E20")
    outfit_body(s, "#33691E", trim="#8D6E63", belt="#4E342E", buckle="#BDBDBD", scarf="#F57C00")
    arms(s, "#33691E", cuff="#8D6E63", glove="#4E342E", tone=t)
    legs(s, "#5D4037", boots="#3E2723", boot_from=8, cuff="#8D6E63")
    return s


def knight():
    s = Skin("clans"); t = TONES["light"]
    body_skin(s, t); face(s, t, eye="#5A7FA8", brow="#7A5A30")
    hair(s, "#7A5A30", "short")
    iron, dark, gold = "#B8BEC6", "#7E8792", "#F0C040"
    s.paint("hat", lambda f, u, v, w, h: None if f == "bottom" or (f == "front" and v >= 3) else
            (gold if (f == "front" and v == 2) else (dark if (u + v) % 4 == 0 else iron)), noise=6)
    s.paint("body", lambda f, u, v, w, h: dark if (u + v) % 5 == 0 else iron)
    s.paint("jacket", lambda f, u, v, w, h: (gold if f == "front" and ((v == 4 and 2 <= u <= 5) or (u in (3, 4) and 2 <= v <= 7))
                                             else "#B71C1C") if f in ("front", "back") and v < 10 else None)
    arms(s, iron, cuff=gold, glove=dark, tone=t)
    legs(s, iron, boots=dark, boot_from=9)
    return s


def elf(seed, coat="#2E7D32", hat_a="#2E7D32", hat_b="#C62828", tights=("#C62828", "#FFFFFF"), extra=None):
    s = Skin(seed); t = TONES["fair"]
    body_skin(s, t); face(s, t, eye="#2E7D32", brow="#C77B30", mouth="#B04040")
    hair(s, "#E0A050", "fringe"); elf_hat(s, hat_a, hat_b)
    for side, u in (("left", 0), ("right", 7)):          # pointy ears
        s.px("hat", side, 3 if side == "left" else 4, 4, t, noise=0)
    outfit_body(s, coat, trim="#FFFFFF", belt="#3E2723", buckle="#F0C040", buttons="#F0C040")
    arms(s, coat, cuff="#FFFFFF", tone=t)
    for l in ("rleg", "lleg"):
        s.paint(l, lambda f, u, v, w, h: "#4E342E" if v >= 10 or f == "bottom" else tights[(v // 2) % 2])
    if extra:
        extra(s)
    return s


def judge():
    s = Skin("rules"); t = TONES["deep"]
    body_skin(s, t); face(s, t, eye="#3A2A1A", brow="#D8D8D8", glasses="#C0A040")
    s.paint("hat", lambda f, u, v, w, h: None if f == "bottom" or (f == "front" and v > 1) else
            ("#ECECEC" if (v + u) % 2 else "#D6D6D6"), noise=5)
    s.paint("hat", lambda f, u, v, w, h: ("#ECECEC" if v % 2 else "#D0D0D0") if f in ("left", "right") and v >= 2 else None)
    outfit_body(s, "#1A1A20", collar="#FFFFFF", sash=None)
    s.px("body", "front", 3, 1, "#FFFFFF", noise=0); s.px("body", "front", 4, 1, "#FFFFFF", noise=0)
    s.px("body", "front", 3, 2, "#FFFFFF", noise=0); s.px("body", "front", 4, 2, "#FFFFFF", noise=0)
    arms(s, "#1A1A20", cuff="#5E1A1A", tone=t)
    legs(s, "#1A1A20", boots="#0E0E0E", boot_from=10)
    return s


def banker():
    s = Skin("banker"); t = TONES["light"]
    body_skin(s, t); face(s, t, eye="#3A5A3A", brow="#606060", glasses="#C0A040", beard=None)
    hair(s, "#7A7A7A", "short")
    s.paint("hat", lambda f, u, v, w, h: "#2E7D32" if f == "front" and v == 2 else None, noise=2)  # green visor
    outfit_body(s, "#5D4037", open_front="#F4F4F4", buttons="#F0C040", collar="#F4F4F4")
    for v in range(4, 9):
        s.px("jacket", "front", 6, v, "#F0C040" if v == 6 else None)   # pocket watch chain
    arms(s, "#F4F4F4", cuff="#2E7D32", tone=t)
    legs(s, "#3E2E28", boots="#1A1210", boot_from=10)
    return s


def cocoa():
    s = Skin("cocoa"); t = TONES["tan"]
    body_skin(s, t); face(s, t, eye="#5A3A1A", brow="#3A2414", mouth="#A04030")
    hair(s, "#3A2414", "long"); beanie(s, "#C62828", band="#FFFFFF", pom="#FFFFFF")
    outfit_body(s, "#F3E5D0", apron="#6D4C41", scarf="#2E7D32")
    for u in (2, 5):
        s.px("body", "front", u, 2, "#6D4C41")
    arms(s, "#C62828", cuff="#FFFFFF", glove="#FFFFFF", tone=t)
    legs(s, "#4E342E", boots="#2B1A12", boot_from=9, cuff="#FFFFFF")
    return s


def postie():
    s = Skin("postie"); t = TONES["light"]
    body_skin(s, t); face(s, t, eye="#3E6FB0", brow="#8A5A2A", beard="#8A5A2A")
    hair(s, "#8A5A2A", "short"); cap(s, "#1E3A8A", visor="#111111", badge="#F0C040")
    outfit_body(s, "#1E3A8A", trim="#C62828", buttons="#F0C040")
    for v in range(12):                                  # mail bag strap
        u = int(v * 8 / 12)
        s.px("jacket", "front", u, v, "#6D4C41")
    s.paint("jacket", lambda f, u, v, w, h: "#8D6E63" if f == "left" and 6 <= v <= 10 else None)  # the bag
    arms(s, "#1E3A8A", cuff="#C62828", glove="#3E2723", tone=t)
    legs(s, "#1E3A8A", boots="#1A1A1A", boot_from=10, stripe="#C62828")
    return s


def snowball_elf():
    def goggles(s):
        for u in range(8):
            s.px("hat", "front", u, 3, "#4FC3F7" if u not in (0, 3, 4, 7) else "#37474F", noise=0)
    return elf("snowball_elf", coat="#1565C0", hat_a="#1565C0", hat_b="#FFFFFF", tights=("#FFFFFF", "#1565C0"), extra=goggles)


def toboggan_elf():
    def scarf(s):
        outfit_body(s, "#6A1B9A", trim="#FFFFFF", belt="#3E2723", buckle="#F0C040", scarf="#FFD54F")
        earmuffs(s, "#FFD54F")
    return elf("toboggan_elf", coat="#6A1B9A", hat_a="#6A1B9A", hat_b="#FFD54F", tights=("#FFD54F", "#6A1B9A"), extra=scarf)


def caroler(seed, coat, hat_fn, scarf, tone, hair_col, style, beard=None):
    s = Skin(seed); t = TONES[tone]
    body_skin(s, t); face(s, t, eye="#4A3A2A", brow=hair_col, mouth="#7A2A2A", beard=beard)
    s.px("head", "front", 3, 6, "#3A1010", noise=0); s.px("head", "front", 4, 6, "#3A1010", noise=0)   # singing
    s.px("head", "front", 3, 7, "#3A1010", noise=0); s.px("head", "front", 4, 7, "#3A1010", noise=0)
    hair(s, hair_col, style); hat_fn(s)
    outfit_body(s, coat, trim="#F4F4F4", buttons="#F0C040", scarf=scarf)
    arms(s, coat, cuff="#F4F4F4", glove="#1A1A1A", tone=t)
    legs(s, "#2A2A30", boots="#141414", boot_from=10)
    for v in range(5, 10):                               # songbook held at the front
        s.px("rarm", "front", 1, v, "#7A1F1F" if v != 7 else "#F0C040", noise=0)
    return s


def townsfolk(seed, tone, hair_col, style, coat, pants, hat=None, beard=None, extra=None, cuff=None, glove=None, boots="#2A2220",
              eye="#4A3A2A", **outfit):
    """A Frost Vault local (22 Dec): the shared parts, then whatever makes this one different."""
    s = Skin(seed); t = TONES[tone]
    body_skin(s, t); face(s, t, eye=eye, brow=hair_col, beard=beard)
    hair(s, hair_col, style)
    if hat:
        hat(s)
    outfit_body(s, coat, **outfit)
    arms(s, coat, cuff=cuff, glove=glove, tone=t)
    legs(s, pants, boots=boots, boot_from=9)
    if extra:
        extra(s)
    return s


def headlamp(s):
    cap(s, "#F9A825", visor="#C17900")
    for u in (3, 4):
        s.px("hat", "front", u, 1, "#FFFDE7", noise=0)


def chef_hat(s):
    s.paint("hat", lambda f, u, v, w, h: None if f == "bottom" else "#FFFFFF" if f == "top" or v < 2 else "#DADADA" if v == 2 else None, noise=4)


def helmet(s, metal, trim):
    s.paint("hat", lambda f, u, v, w, h: None if f == "bottom" or (f == "front" and v > 2 and u in (1, 2, 5, 6)) or (f == "front" and v > 4)
            else trim if v == 2 and f != "top" else metal, noise=6)


VAULT = {
    "guide_quests": lambda: townsfolk("quests", "tan", "#3A2414", "short", "#C75B12", "#4E3B2A", lambda s: cap(s, "#6D4C41", visor="#4E342E", badge="#F0C040"),
                                      belt="#3E2723", scarf="#0277BD", cuff="#8D6E63", glove="#4E342E"),
    "innkeeper": lambda: townsfolk("innkeeper", "light", "#A0522D", "short", "#F3E5D0", "#4E342E", beard="#A0522D", apron="#6D4C41", cuff="#C9B79C"),
    "baker": lambda: townsfolk("baker", "brown", "#1A100A", "short", "#FAFAFA", "#5C6B7A", chef_hat, buttons="#B0BEC5", apron="#F1F1F1", cuff="#DADADA"),
    "librarian": lambda: townsfolk("librarian", "fair", "#8E3B1F", "long", "#5E35B1", "#311B92", lambda s: face(s, TONES["fair"], eye="#2E7D32", brow="#8E3B1F",
                                                                                                          glasses="#C0A040"), trim="#D1C4E9", collar="#FFFFFF"),
    "keykeeper": lambda: townsfolk("keykeeper", "deep", "#D8D8D8", "short", "#263238", "#1C262B", lambda s: top_hat(s, "#263238", "#F0C040"), beard="#D8D8D8",
                                   buttons="#F0C040", belt="#5D4037", cuff="#F0C040"),
    "blacksmith": lambda: townsfolk("blacksmith", "tan", "#1A1210", "short", "#5D4037", "#37474F", beard="#1A1210", apron="#3E2723", glove="#212121",
                                    boots="#111111"),
    "fishmonger": lambda: townsfolk("fishmonger", "light", "#C77B30", "long", "#0288D1", "#01579B", lambda s: beanie(s, "#FFFFFF", band="#0288D1", pom="#0288D1"),
                                    apron="#E1F5FE", cuff="#FFFFFF"),
    "tailor": lambda: townsfolk("tailor", "deep", "#1A100A", "long", "#D81B60", "#4A148C", open_front="#FFF3E0", scarf="#FFD54F", cuff="#F8BBD0"),
    "fisher": lambda: townsfolk("fisher", "fair", "#EDEDED", "short", "#F9A825", "#37474F", lambda s: cap(s, "#F9A825", visor="#C17900"), beard="#F2F2F2",
                                buttons="#5D4037", glove="#263238", eye="#3E6FB0"),
    "snowball_kid": lambda: townsfolk("snowball_kid", "brown", "#2A1A10", "fringe", "#E53935", "#1565C0", lambda s: earmuffs(s, "#FFFFFF"), scarf="#FFFFFF",
                                      cuff="#FFFFFF", glove="#FFFFFF"),
    "miner": lambda: townsfolk("miner", "light", "#4A3020", "short", "#546E7A", "#3E2723", headlamp, beard="#4A3020", belt="#3E2723", glove="#5D4037"),
    "lamplighter": lambda: townsfolk("lamplighter", "light", "#BDBDBD", "short", "#37474F", "#263238", lambda s: top_hat(s, "#37474F", "#FFB300"), beard="#BDBDBD",
                                     scarf="#FFB300", buttons="#FFB300", glove="#212121"),
    "capitol_guard": lambda: townsfolk("capitol_guard", "brown", "#1A100A", "short", "#1565C0", "#0B2A4A", lambda s: helmet(s, "#CFD8DC", "#F0C040"),
                                       trim="#F0C040", belt="#0B2A4A", buckle="#F0C040", cuff="#F0C040", glove="#FFFFFF", boots="#101820"),
    "end_guard": lambda: townsfolk("end_guard", "light", "#1A1A1A", "short", "#4A3F6B", "#1F1A2E", lambda s: helmet(s, "#6A5A9A", "#E1D5FF"), trim="#B39DDB",
                                   belt="#1F1A2E", buckle="#E1D5FF", glove="#1F1A2E", boots="#15111F"),
}

CAST = {
    "guide_santa": santa, "guide_shop": businessman, "guide_wild": tree_guide, "guide_clans": knight,
    "guide_events": lambda: elf("events"), "guide_rules": judge,
    "mayor": mayor, "banker": banker, "crate_elf": lambda: elf("crate_elf", coat="#C62828", hat_a="#C62828", hat_b="#2E7D32",
                                                                tights=("#2E7D32", "#FFFFFF")),
    "cocoa": cocoa, "postie": postie, "snowball_elf": snowball_elf, "toboggan_elf": toboggan_elf,
    "caroler_1": lambda: caroler("caroler_1", "#8E1B1B", lambda s: top_hat(s, band="#2E7D32"), "#2E7D32", "light", "#4A3020", "short", beard="#4A3020"),
    "caroler_2": lambda: caroler("caroler_2", "#1B5E20", lambda s: beanie(s, "#FFFFFF", band="#C62828", pom="#C62828"), "#C62828", "brown", "#1A100A", "long"),
    "caroler_3": lambda: caroler("caroler_3", "#4A148C", lambda s: earmuffs(s, "#F48FB1"), "#FFD54F", "fair", "#C77B30", "long"),
    **VAULT,
}


# --- preview: front and back of each, as a player would see them --------------------------------------------
def flat(img, back=False, scale=6):
    """A 16x32 front (or back) view: head, body, arms, legs, with the outer layer on top."""
    out = Image.new("RGBA", (16, 32), (0, 0, 0, 0))
    f = "back" if back else "front"

    def blit(part, overlay, dx, dy, mirror=False):
        for layer in (part, overlay):
            fx, fy, w, h = faces(layer)[f]
            crop = img.crop((fx, fy, fx + w, fy + h))
            if mirror:
                crop = crop.transpose(Image.FLIP_LEFT_RIGHT)
            out.alpha_composite(crop, (dx, dy))
    blit("head", "hat", 4, 0)
    blit("body", "jacket", 4, 8)
    blit("rarm", "rsleeve", 0 if not back else 12, 8)
    blit("larm", "lsleeve", 12 if not back else 0, 8)
    blit("rleg", "rpants", 4 if not back else 8, 20)
    blit("lleg", "lpants", 8 if not back else 4, 20)
    return out.resize((16 * scale, 32 * scale), Image.NEAREST)


def preview(skins, path):
    cell_w, cell_h = 2 * 16 * 6 + 30, 32 * 6 + 40
    cols = 4
    rows = (len(skins) + cols - 1) // cols
    sheet = Image.new("RGBA", (cols * cell_w + 20, rows * cell_h + 20), (22, 34, 58, 255))
    d = ImageDraw.Draw(sheet)
    for i, (name, img) in enumerate(skins.items()):
        x, y = 20 + (i % cols) * cell_w, 20 + (i // cols) * cell_h
        sheet.alpha_composite(flat(img), (x, y))
        sheet.alpha_composite(flat(img, back=True), (x + 16 * 6 + 10, y))
        d.text((x, y + 32 * 6 + 6), name, fill=(235, 245, 255, 255))
    sheet.save(path)


def main():
    out = {}
    for name, fn in CAST.items():
        img = fn().im
        img.save(HERE / f"{name}_{VERSION}.png")
        out[name] = img
    preview(out, HERE / "preview.png")
    print(f"{len(out)} skins + preview.png")


if __name__ == "__main__":
    main()
