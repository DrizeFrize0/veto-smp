#!/usr/bin/env python3
"""Role skins for the hub guides, painted from scratch (no Mojang textures needed). jado (9 Dec): the Wild guide
looks like a tree, the shop guide a businessman, and so on.

    python3 spawn/skins/role_skins.py        -> spawn/skins/guide_<role>.png (64x64, classic arms)
FancyNpcs uploads them through MineSkin (needs a MineSkin API key in its config).
"""
import pathlib
import random

from PIL import Image

HERE = pathlib.Path(__file__).resolve().parent

# part -> (x, y, w, h, d): the standard 64x64 skin layout; faces are cut from these boxes
PARTS = {
    "head": (0, 0, 8, 8, 8), "hat": (32, 0, 8, 8, 8),
    "body": (16, 16, 8, 12, 4), "jacket": (16, 32, 8, 12, 4),
    "rarm": (40, 16, 4, 12, 4), "rsleeve": (40, 32, 4, 12, 4),
    "larm": (32, 48, 4, 12, 4), "lsleeve": (48, 48, 4, 12, 4),
    "rleg": (0, 16, 4, 12, 4), "rpants": (0, 32, 4, 12, 4),
    "lleg": (16, 48, 4, 12, 4), "lpants": (0, 48, 4, 12, 4),
}


def faces(part):
    x, y, w, h, d = PARTS[part]
    return {"top": (x + d, y, w, d), "bottom": (x + d + w, y, w, d), "right": (x, y + d, d, h),
            "front": (x + d, y + d, w, h), "left": (x + d + w, y + d, d, h), "back": (x + d + w + d, y + d, w, h)}


def paint(im, part, fn, only=None):
    """fn(face, u, v, w, h) -> colour or None (leave as is)."""
    for face, (fx, fy, w, h) in faces(part).items():
        if only and face not in only:
            continue
        for v in range(h):
            for u in range(w):
                c = fn(face, u, v, w, h)
                if c is not None:
                    im.putpixel((fx + u, fy + v), c if len(c) == 4 else (*c, 255))


def jitter(c, rnd, k=10):
    return tuple(max(0, min(255, ch + rnd.randint(-k, k))) for ch in c[:3])


def solid(c, rnd, k=6):
    return lambda f, u, v, w, h: jitter(c, rnd, k)


def face_features(im, skin, eyes=(255, 255, 255), pupil=(40, 60, 120), mouth=(150, 80, 70), brow=None):
    fx, fy, _, _ = faces("head")["front"]
    for (u, col) in ((1, eyes), (2, pupil), (5, pupil), (6, eyes)):
        im.putpixel((fx + u, fy + 4), (*col, 255))
    for u in (3, 4):
        im.putpixel((fx + u, fy + 6), (*mouth, 255))
    if brow:
        for u in (1, 2, 5, 6):
            im.putpixel((fx + u, fy + 3), (*brow, 255))


def base(rnd, skin=(224, 172, 140)):
    im = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    for p in ("head", "body", "rarm", "larm", "rleg", "lleg"):
        paint(im, p, solid(skin, rnd, 4))
    return im


def santa(rnd):
    im = base(rnd)
    red, white, black, gold = (200, 30, 40), (245, 245, 245), (30, 30, 30), (240, 190, 60)
    paint(im, "hat", lambda f, u, v, w, h: jitter(red, rnd, 8) if f == "top" or v < 2 else (white if v == 2 else None))
    paint(im, "head", lambda f, u, v, w, h: jitter(white, rnd, 6) if f in ("front", "left", "right") and v >= 5 else None)
    paint(im, "hat", lambda f, u, v, w, h: jitter(white, rnd, 6) if f == "front" and v >= 6 and 1 <= u <= 6 else None)
    face_features(im, None, brow=(250, 250, 250))
    paint(im, "body", lambda f, u, v, w, h: black if 6 <= v <= 7 and f != "top" else
          (gold if f == "front" and 6 <= v <= 7 and 3 <= u <= 4 else (white if f == "front" and u in (3, 4) else jitter(red, rnd, 8))))
    paint(im, "body", lambda f, u, v, w, h: gold if f == "front" and 6 <= v <= 7 and 3 <= u <= 4 else None)
    for a in ("rarm", "larm"):
        paint(im, a, lambda f, u, v, w, h: (white if v >= 10 else jitter(red, rnd, 8)) if v < 11 or f == "top" else (224, 172, 140))
    for l in ("rleg", "lleg"):
        paint(im, l, lambda f, u, v, w, h: jitter(black, rnd, 5) if v >= 8 else jitter(red, rnd, 8))
    return im


def businessman(rnd):
    im = base(rnd)
    hair, suit, shirt, tie, shoe = (40, 28, 20), (28, 38, 66), (240, 240, 245), (190, 30, 40), (20, 20, 22)
    paint(im, "head", lambda f, u, v, w, h: jitter(hair, rnd, 5) if f in ("top", "back") or v < 2 or (f in ("left", "right") and v < 4) else None)
    face_features(im, None, brow=hair)
    def body(f, u, v, w, h):
        if f == "front" and 3 <= u <= 4:
            return tie if v >= 1 and not (v == 0) else shirt
        if f == "front" and u in (2, 5) and v < 4:
            return shirt
        return jitter(suit, rnd, 6)
    paint(im, "body", body)
    paint(im, "body", lambda f, u, v, w, h: shirt if f == "front" and v == 0 and 2 <= u <= 5 else None)
    for a in ("rarm", "larm"):
        paint(im, a, lambda f, u, v, w, h: jitter(suit, rnd, 6) if v < 10 or f == "top" else (shirt if v == 10 else (224, 172, 140)))
    for l in ("rleg", "lleg"):
        paint(im, l, lambda f, u, v, w, h: shoe if v >= 10 else jitter((45, 45, 55), rnd, 5))
    # gold watch + pocket square
    im.putpixel((faces("larm")["front"][0] + 1, faces("larm")["front"][1] + 9), (240, 190, 60, 255))
    fx, fy, _, _ = faces("jacket")["front"]
    im.putpixel((fx + 6, fy + 2), (255, 213, 79, 255))
    return im


def tree(rnd):
    im = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    bark, dark, leaf, leaf2, moss = (101, 67, 33), (66, 42, 20), (56, 142, 60), (27, 94, 32), (124, 179, 66)
    def barkfn(f, u, v, w, h):
        if rnd.random() < 0.08:
            return moss
        return jitter(dark if (u + (v // 3)) % 3 == 0 else bark, rnd, 8)
    for p in ("head", "body", "rarm", "larm", "rleg", "lleg"):
        paint(im, p, barkfn)
    paint(im, "hat", lambda f, u, v, w, h: jitter(rnd.choice([leaf, leaf2, leaf]), rnd, 10)
          if f == "top" or v < 3 or (f != "front" and v < 5 and rnd.random() < 0.7) else None)
    for p in ("jacket", "rsleeve", "lsleeve"):
        paint(im, p, lambda f, u, v, w, h: jitter(leaf, rnd, 12) if rnd.random() < 0.18 else None)
    fx, fy, _, _ = faces("head")["front"]
    for u in (1, 2, 5, 6):
        im.putpixel((fx + u, fy + 4), (180, 255, 120, 255))       # glowing eyes
    for u in (2, 3, 4, 5):
        im.putpixel((fx + u, fy + 6), (40, 24, 10, 255))
    return im


def knight(rnd):
    im = base(rnd)
    iron, dark, red, gold = (170, 175, 180), (110, 115, 122), (180, 30, 40), (240, 190, 60)
    plate = lambda f, u, v, w, h: jitter(dark if (u + v) % 5 == 0 else iron, rnd, 6)
    for p in ("rarm", "larm", "rleg", "lleg", "body"):
        paint(im, p, plate)
    paint(im, "hat", lambda f, u, v, w, h: None if f == "front" and v == 4 and 1 <= u <= 6 else jitter(iron, rnd, 6))
    paint(im, "head", lambda f, u, v, w, h: (20, 20, 25) if f == "front" and v == 4 and 1 <= u <= 6 else None)
    paint(im, "jacket", lambda f, u, v, w, h: (gold if (v - 2 in (u - 1, 6 - u) and 2 <= v <= 6) else jitter(red, rnd, 8))
          if f in ("front", "back") and v < 11 else None)
    return im


def elf(rnd):
    im = base(rnd, (240, 196, 160))
    green, red, white, gold, brown = (46, 125, 50), (200, 30, 40), (245, 245, 245), (240, 190, 60), (90, 55, 30)
    paint(im, "hat", lambda f, u, v, w, h: jitter(red if (u + v) % 4 < 2 else green, rnd, 6) if f == "top" or v < 3 else
          (white if v == 3 else None))
    face_features(im, None, eyes=(255, 255, 255), pupil=(30, 110, 50))
    paint(im, "body", lambda f, u, v, w, h: gold if v == 7 else (brown if v == 7 else jitter(green, rnd, 8)))
    paint(im, "jacket", lambda f, u, v, w, h: white if v == 0 else None)
    for a in ("rarm", "larm"):
        paint(im, a, lambda f, u, v, w, h: jitter(green, rnd, 8) if v < 9 or f == "top" else (white if v == 9 else (240, 196, 160)))
    for l in ("rleg", "lleg"):
        paint(im, l, lambda f, u, v, w, h: (brown if v >= 10 else (red if v % 2 else white)))
    return im


def judge(rnd):
    im = base(rnd)
    robe, wig, white, gold = (25, 25, 30), (225, 225, 225), (245, 245, 245), (240, 190, 60)
    paint(im, "hat", lambda f, u, v, w, h: jitter(wig, rnd, 12) if f in ("top", "back", "left", "right") or v < 2 else None)
    paint(im, "head", lambda f, u, v, w, h: jitter(wig, rnd, 12) if f in ("top", "back") or v < 2 else None)
    face_features(im, None, brow=(120, 120, 120))
    paint(im, "body", lambda f, u, v, w, h: (white if f == "front" and v < 2 and 2 <= u <= 5 else jitter(robe, rnd, 5)))
    paint(im, "body", lambda f, u, v, w, h: gold if f == "front" and v == 5 and u in (1, 6) else None)
    for p in ("rarm", "larm", "rleg", "lleg"):
        paint(im, p, lambda f, u, v, w, h: jitter(robe, rnd, 5) if v < 11 or f == "top" else (60, 40, 30))
    return im


ROLES = {"wild": tree, "shop": businessman, "clans": knight, "events": elf, "rules": judge, "santa": santa}


def main():
    for name, fn in ROLES.items():
        img = fn(random.Random(name))
        img.save(HERE / f"guide_{name}.png")
        print("guide_" + name)


if __name__ == "__main__":
    main()
