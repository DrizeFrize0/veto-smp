#!/usr/bin/env python3
"""Generates the Season 1 spawn: "Frozen harbour town".

Writes spawn/frozen-harbour.schem (Sponge schematic v2, for WorldEdit/FAWE)
and spawn/preview.png (top-down map). No dependencies except Pillow for the preview.

    python3 spawn/build_harbour.py

Paste in game: stand where the centre of the plaza should be, then
    //schem load frozen-harbour
    //paste
The plaza floor lands one block under your feet. North of the plaza is the
gavel monument, south is the harbour.
"""
import gzip
import io
import math
import struct
from pathlib import Path

HERE = Path(__file__).resolve().parent
W, L, H = 81, 81, 26          # x, z, y
CX, CZ = 40, 40
SURF = 2                      # surface y (players stand at y=3)
SHORE = 60                    # z where the water starts
DATA_VERSION = 4189           # 1.21.4; WorldEdit upgrades it for newer servers

blocks = {}                   # (x, y, z) -> block state string


def put(x, y, z, b):
    if 0 <= x < W and 0 <= y < H and 0 <= z < L:
        blocks[(x, y, z)] = b


def fill(x0, y0, z0, x1, y1, z1, b):
    for x in range(min(x0, x1), max(x0, x1) + 1):
        for y in range(min(y0, y1), max(y0, y1) + 1):
            for z in range(min(z0, z1), max(z0, z1) + 1):
                put(x, y, z, b)


def get(x, y, z):
    return blocks.get((x, y, z), "minecraft:air")


# --- Ground and water -------------------------------------------------------
for x in range(W):
    for z in range(L):
        if z >= SHORE:
            put(x, 0, z, "minecraft:sand")
            put(x, 1, z, "minecraft:water")
            put(x, 2, z, "minecraft:water")
        else:
            put(x, 0, z, "minecraft:stone")
            put(x, 1, z, "minecraft:dirt")
            put(x, 2, z, "minecraft:snow_block")
# a few ice floes in the harbour
for (fx, fz, r) in [(10, 72, 2), (70, 75, 3), (28, 78, 1), (55, 64, 1)]:
    for x in range(fx - r, fx + r + 1):
        for z in range(fz - r, fz + r + 1):
            if (x - fx) ** 2 + (z - fz) ** 2 <= r * r + 1:
                put(x, 2, z, "minecraft:packed_ice")

# --- Plaza ------------------------------------------------------------------
PLAZA_R = 14
for x in range(CX - PLAZA_R, CX + PLAZA_R + 1):
    for z in range(CZ - PLAZA_R, CZ + PLAZA_R + 1):
        d = math.hypot(x - CX, z - CZ)
        if d > PLAZA_R + 0.4:
            continue
        if d > PLAZA_R - 1.4:
            b = "minecraft:light_blue_concrete"
        elif (x == CX or z == CZ) and d <= PLAZA_R - 2:
            b = "minecraft:blue_ice"
        elif abs(d - 7) < 0.6:
            b = "minecraft:packed_ice"
        else:
            b = "minecraft:polished_diorite"
        put(x, SURF, z, b)
put(CX, SURF, CZ, "minecraft:sea_lantern")       # spawn point marker

# Paths out of the plaza (5 wide): north to the wild, east, west, south to the docks
def path(x0, z0, x1, z1):
    for x in range(min(x0, x1), max(x0, x1) + 1):
        for z in range(min(z0, z1), max(z0, z1) + 1):
            edge = (x in (min(x0, x1), max(x0, x1)) and x0 != x1 and abs(x1 - x0) == 4) or \
                   (z in (min(z0, z1), max(z0, z1)) and z0 != z1 and abs(z1 - z0) == 4)
            put(x, SURF, z, "minecraft:smooth_stone" if edge else "minecraft:packed_ice")


path(CX - 2, 0, CX + 2, CZ - PLAZA_R)            # north
path(CX - 2, CZ + PLAZA_R, CX + 2, SHORE - 1)    # south
path(20, CZ - 2, CX - PLAZA_R, CZ + 2)           # west, to the market hall door
path(CX + PLAZA_R, CZ - 2, 60, CZ + 2)           # east, to the clan hall door


def lamp(x, z, y=SURF + 1, h=3):
    fill(x, y, z, x, y + h - 1, z, "minecraft:spruce_fence")
    put(x, y + h, z, "minecraft:lantern")


for a in range(0, 360, 45):
    r = PLAZA_R + 1
    lamp(round(CX + r * math.cos(math.radians(a + 22.5))), round(CZ + r * math.sin(math.radians(a + 22.5))))

# --- Gavel monument (north side of the plaza) -------------------------------
MZ = CZ - 9
fill(CX - 2, SURF + 1, MZ - 2, CX + 2, SURF + 1, MZ + 2, "minecraft:stone_bricks")
for dx, dz in [(-2, -2), (2, -2), (-2, 2), (2, 2)]:
    put(CX + dx, SURF + 1, MZ + dz, "minecraft:sea_lantern")
fill(CX - 1, SURF + 2, MZ - 1, CX + 1, SURF + 3, MZ + 1, "minecraft:quartz_block")
fill(CX, SURF + 4, MZ, CX, SURF + 8, MZ, "minecraft:stripped_spruce_log")
fill(CX - 3, SURF + 9, MZ, CX + 3, SURF + 10, MZ, "minecraft:blue_ice")
put(CX - 3, SURF + 9, MZ, "minecraft:gold_block")
put(CX - 3, SURF + 10, MZ, "minecraft:gold_block")
put(CX + 3, SURF + 9, MZ, "minecraft:gold_block")
put(CX + 3, SURF + 10, MZ, "minecraft:gold_block")


# --- Buildings --------------------------------------------------------------
def house(x0, z0, x1, z1, wall_h=4, door="south", name=""):
    """Spruce cottage with an ice-blue stepped gable roof (ridge along the long side)."""
    y0 = SURF + 1
    fill(x0, SURF, z0, x1, SURF, z1, "minecraft:spruce_planks")      # floor
    for y in range(y0, y0 + wall_h):
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                if x in (x0, x1) or z in (z0, z1):
                    corner = x in (x0, x1) and z in (z0, z1)
                    window = (y in (y0 + 1, y0 + 2)) and not corner and (
                        (z in (z0, z1) and (x - x0) % 3 == 2) or (x in (x0, x1) and (z - z0) % 3 == 2))
                    put(x, y, z, "minecraft:stripped_spruce_log" if corner else
                        "minecraft:light_blue_stained_glass" if window else "minecraft:spruce_planks")
                else:
                    put(x, y, z, "minecraft:air")
    top = y0 + wall_h
    ridge_x = (x1 - x0) >= (z1 - z0)
    span_lo, span_hi = (z0, z1) if ridge_x else (x0, x1)
    k = 0
    while span_lo - 1 + k <= span_hi + 1 - k:
        a, b = span_lo - 1 + k, span_hi + 1 - k
        y = top + k
        if ridge_x:
            for x in range(x0 - 1, x1 + 2):
                for z in (a, b):
                    put(x, y, z, "minecraft:light_blue_concrete")
                    if (x * 7 + z * 3) % 5 == 0:                      # patchy snow, roof stays blue
                        put(x, y + 1, z, "minecraft:snow")
                if x in (x0, x1):                                   # gable ends
                    for z in range(a + 1, b):
                        put(x, y, z, "minecraft:spruce_planks")
        else:
            for z in range(z0 - 1, z1 + 2):
                for x in (a, b):
                    put(x, y, z, "minecraft:light_blue_concrete")
                    if (x * 7 + z * 3) % 5 == 0:                      # patchy snow, roof stays blue
                        put(x, y + 1, z, "minecraft:snow")
                if z in (z0, z1):
                    for x in range(a + 1, b):
                        put(x, y, z, "minecraft:spruce_planks")
        k += 1
    # door opening + lanterns either side
    mx, mz = (x0 + x1) // 2, (z0 + z1) // 2
    dpos = {"south": (mx, z1, 0, 1), "north": (mx, z0, 0, -1),
            "east": (x1, mz, 1, 0), "west": (x0, mz, -1, 0)}[door]
    dx_, dz_ = dpos[0], dpos[1]
    put(dx_, y0, dz_, "minecraft:air")
    put(dx_, y0 + 1, dz_, "minecraft:air")
    if door in ("south", "north"):
        put(dx_ - 1, y0 + 2, dz_ + dpos[3], "minecraft:lantern[hanging=false]")
        put(dx_ + 1, y0 + 2, dz_ + dpos[3], "minecraft:lantern[hanging=false]")
        put(dx_ - 1, y0 + 1, dz_ + dpos[3], "minecraft:spruce_fence")
        put(dx_ + 1, y0 + 1, dz_ + dpos[3], "minecraft:spruce_fence")
        put(dx_ - 1, y0, dz_ + dpos[3], "minecraft:spruce_fence")
        put(dx_ + 1, y0, dz_ + dpos[3], "minecraft:spruce_fence")
    else:
        for dz in (-1, 1):
            put(dx_ + dpos[2], y0, dz_ + dz, "minecraft:spruce_fence")
            put(dx_ + dpos[2], y0 + 1, dz_ + dz, "minecraft:spruce_fence")
            put(dx_ + dpos[2], y0 + 2, dz_ + dz, "minecraft:lantern[hanging=false]")
    put(mx, top - 1, mz, "minecraft:lantern[hanging=true]")      # ceiling light
    return (x0, z0, x1, z1, name)


BUILDINGS = [
    house(5, 32, 19, 48, wall_h=5, door="east", name="Market hall"),
    house(61, 32, 75, 48, wall_h=5, door="west", name="Clan hall"),
    house(8, 6, 18, 16, door="south", name="Rules + info"),
    house(62, 6, 72, 16, door="south", name="Events + Veto Vote"),
    house(10, 50, 20, 56, wall_h=3, door="north", name="Harbour master"),
    house(60, 50, 70, 56, wall_h=3, door="north", name="Fish market"),
]
# Market hall: barrels along the inner walls for the first player shops
for z in range(34, 47, 2):
    put(6, SURF + 1, z, "minecraft:barrel[facing=up]")
    put(18, SURF + 1, z, "minecraft:barrel[facing=up]")

# --- Boardwalk and docks ----------------------------------------------------
fill(2, SURF, SHORE - 3, W - 3, SURF, SHORE - 1, "minecraft:spruce_planks")
for x in range(2, W - 2, 6):
    lamp(x, SHORE - 3)


def pier(x0, z0, x1, z1):
    fill(x0, SURF, z0, x1, SURF, z1, "minecraft:spruce_planks")
    for x in (x0, x1):
        for z in range(z0, z1 + 1, 4):
            fill(x, 0, z, x, SURF - 1, z, "minecraft:spruce_log")


pier(CX - 2, SHORE, CX + 2, L - 3)                   # main pier
pier(16, 68, CX - 3, 70)                             # west arm
pier(CX + 3, 68, 64, 70)                             # east arm
for z in range(SHORE + 2, L - 2, 6):
    lamp(CX - 2, z)
    lamp(CX + 2, z)
lamp(16, 68)
lamp(16, 70)
lamp(64, 68)
lamp(64, 70)
# end of the main pier: a little ice lighthouse
fill(CX - 1, SURF + 1, L - 4, CX + 1, SURF + 7, L - 2, "minecraft:white_concrete")
fill(CX - 1, SURF + 4, L - 4, CX + 1, SURF + 4, L - 2, "minecraft:light_blue_concrete")
fill(CX - 1, SURF + 8, L - 4, CX + 1, SURF + 8, L - 2, "minecraft:sea_lantern")
fill(CX - 1, SURF + 9, L - 4, CX + 1, SURF + 9, L - 2, "minecraft:light_blue_concrete")


# --- Snowy spruces ----------------------------------------------------------
def spruce(x, z, h=7):
    fill(x, SURF + 1, z, x, SURF + h, z, "minecraft:spruce_log")
    for i, r in enumerate([2, 2, 1, 2, 1, 1, 0]):
        y = SURF + 2 + i
        if y > SURF + h + 1:
            break
        for dx in range(-r, r + 1):
            for dz in range(-r, r + 1):
                if abs(dx) + abs(dz) <= r + (1 if r == 2 else 0) and (dx or dz):
                    if get(x + dx, y, z + dz) == "minecraft:air":
                        put(x + dx, y, z + dz, "minecraft:spruce_leaves[persistent=true]")
    put(x, SURF + h + 1, z, "minecraft:spruce_leaves[persistent=true]")
    put(x, SURF + h + 2, z, "minecraft:snow")


for (tx, tz, th) in [(4, 3, 8), (25, 8, 7), (30, 20, 6), (52, 20, 6), (56, 6, 8),
                     (76, 4, 7), (3, 22, 6), (77, 24, 7), (25, 54, 6), (55, 54, 6),
                     (2, 52, 7), (78, 52, 7), (24, 2, 6), (48, 3, 7)]:
    spruce(tx, tz, th)


# --- Sponge schematic v2 writer ---------------------------------------------
def nbt_string(s):
    b = s.encode("utf-8")
    return struct.pack(">H", len(b)) + b


def tag(tid, name, payload):
    return bytes([tid]) + nbt_string(name) + payload


def varint(n):
    out = bytearray()
    while True:
        byte = n & 0x7F
        n >>= 7
        if n:
            out.append(byte | 0x80)
        else:
            out.append(byte)
            return bytes(out)


def build_schem():
    palette = {"minecraft:air": 0}
    data = bytearray()
    for y in range(H):
        for z in range(L):
            for x in range(W):
                b = get(x, y, z)
                if b not in palette:
                    palette[b] = len(palette)
                data += varint(palette[b])
    pal = b"".join(tag(3, k, struct.pack(">i", v)) for k, v in palette.items()) + b"\x00"
    meta = (tag(3, "WEOffsetX", struct.pack(">i", -CX)) +
            tag(3, "WEOffsetY", struct.pack(">i", -(SURF + 1))) +
            tag(3, "WEOffsetZ", struct.pack(">i", -CZ)) + b"\x00")
    body = (
        tag(3, "Version", struct.pack(">i", 2)) +
        tag(3, "DataVersion", struct.pack(">i", DATA_VERSION)) +
        tag(2, "Width", struct.pack(">h", W)) +
        tag(2, "Height", struct.pack(">h", H)) +
        tag(2, "Length", struct.pack(">h", L)) +
        tag(11, "Offset", struct.pack(">i", 3) + struct.pack(">iii", 0, 0, 0)) +
        tag(3, "PaletteMax", struct.pack(">i", len(palette))) +
        tag(10, "Palette", pal) +
        tag(7, "BlockData", struct.pack(">i", len(data)) + bytes(data)) +
        tag(10, "Metadata", meta) +
        b"\x00"
    )
    raw = tag(10, "Schematic", body)
    buf = io.BytesIO()
    with gzip.GzipFile(fileobj=buf, mode="wb", mtime=0) as f:
        f.write(raw)
    return buf.getvalue(), palette


COLOURS = {
    "snow_block": (240, 248, 255), "snow": (250, 252, 255), "water": (63, 118, 228),
    "packed_ice": (141, 180, 250), "blue_ice": (116, 167, 253), "polished_diorite": (200, 200, 205),
    "light_blue_concrete": (79, 195, 247), "sea_lantern": (220, 240, 235), "smooth_stone": (160, 160, 160),
    "spruce_planks": (114, 84, 48), "spruce_fence": (114, 84, 48), "lantern": (255, 213, 79),
    "spruce_leaves": (50, 90, 60), "spruce_log": (60, 40, 25), "stone_bricks": (122, 122, 122),
    "quartz_block": (235, 230, 225), "stripped_spruce_log": (150, 110, 70), "gold_block": (255, 213, 79),
    "white_concrete": (230, 235, 240), "light_blue_stained_glass": (150, 200, 240), "barrel": (120, 85, 50),
    "sand": (220, 210, 160),
}


def preview(path, scale=8):
    from PIL import Image, ImageDraw
    img = Image.new("RGB", (W * scale, L * scale))
    d = ImageDraw.Draw(img)
    for x in range(W):
        for z in range(L):
            for y in range(H - 1, -1, -1):
                b = get(x, y, z)
                if b != "minecraft:air":
                    key = b.split(":")[1].split("[")[0]
                    c = COLOURS.get(key, (255, 0, 255))
                    shade = 0.75 + 0.25 * min(y, 12) / 12
                    c = tuple(min(255, int(v * shade)) for v in c)
                    d.rectangle([x * scale, z * scale, x * scale + scale - 1, z * scale + scale - 1], fill=c)
                    break
    for (x0, z0, x1, z1, name) in BUILDINGS:
        d.text(((x0 + x1) / 2 * scale, (z0 + z1) / 2 * scale), name, fill=(11, 42, 74), anchor="mm")
    d.text((CX * scale, (CZ + 2) * scale), "SPAWN", fill=(11, 42, 74), anchor="mm")
    d.text((CX * scale, (CZ - 13) * scale), "Gavel", fill=(11, 42, 74), anchor="mm")
    d.text((4, 4), "N", fill=(11, 42, 74))
    img.save(path)


if __name__ == "__main__":
    schem, palette = build_schem()
    (HERE / "frozen-harbour.schem").write_bytes(schem)
    preview(HERE / "preview.png")
    print(f"frozen-harbour.schem: {len(schem)} bytes, {len(palette)} block types, {W}x{H}x{L}")
