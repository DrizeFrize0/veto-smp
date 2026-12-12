#!/usr/bin/env python3
"""Builds the Veto SMP resource pack into site/pack/VetoSMP.zip and prints its SHA-1.

Run from anywhere:  python3 resourcepack/build.py
The zip is built the same way every time (sorted files, fixed timestamps), so the
SHA-1 only changes when the pack really changes.
"""
import hashlib
import io
import json
import pathlib
import re
import zipfile

from PIL import Image

ROOT = pathlib.Path(__file__).resolve().parent
SRC = ROOT / "src"
OUT = ROOT.parent / "site" / "pack" / "VetoSMP.zip"
SHA_FILE = OUT.with_suffix(".sha1")
FIXED_TIME = (2027, 1, 2, 0, 0, 0)

# Minecraft packs font glyphs into 256x256 atlas pages, so a bitmap glyph bigger than 256 px either way is
# never drawn (it shows as an empty box). The big HUD pictures are split into two glyphs in the built pack;
# VetoCore's HudText puts the two characters back together. src/ keeps the single picture for easy editing.
# char -> (second char, "v" = split top/bottom, "h" = split left/right)
TILE_MAX = 256
TILES = {
    "\ue300": ("\ue302", "v"), "\ue301": ("\ue303", "v"),      # scoreboard panel (Christmas, winter)
    "\ue310": ("\ue314", "h"), "\ue311": ("\ue315", "h"),      # tab header
    "\ue312": ("\ue316", "h"), "\ue313": ("\ue317", "h"),      # tab footer
}


def keep_width(img: Image.Image) -> Image.Image:
    """Minecraft measures a glyph up to its last non-transparent column: mark that column so the width stays."""
    img = img.convert("RGBA")
    x = img.width - 1
    if all(img.getpixel((x, y))[3] == 0 for y in range(img.height)):
        img.putpixel((x, 0), (0, 0, 0, 1))
    return img


def png(img: Image.Image) -> bytes:
    buf = io.BytesIO()
    img.save(buf, "PNG", optimize=True)
    return buf.getvalue()


def tiled_font(font: dict, extra: dict) -> dict:
    """Splits oversized single-glyph bitmap providers; puts the new PNGs (zip path -> bytes) in extra."""
    out = []
    for p in font["providers"]:
        chars = "".join(p.get("chars", []))
        if p.get("type") != "bitmap" or chars not in TILES:
            out.append(p)
            continue
        ns, _, rel = p["file"].partition(":")
        path = SRC / "assets" / ns / "textures" / rel
        img = Image.open(path).convert("RGBA")
        second, way = TILES[chars]
        scale = p.get("height", 8) / img.height
        base = path.relative_to(SRC).as_posix()[:-4]
        file_base = p["file"][:-4]
        if way == "v" and img.height > TILE_MAX:
            a, b = img.crop((0, 0, img.width, TILE_MAX)), img.crop((0, TILE_MAX, img.width, img.height))
            ha, hb = round(a.height * scale), round(b.height * scale)
            parts = [(chars, a, ha, p["ascent"]), (second, b, hb, p["ascent"] - ha)]
        elif way == "h" and img.width > TILE_MAX:
            a, b = img.crop((0, 0, TILE_MAX, img.height)), img.crop((TILE_MAX, 0, img.width, img.height))
            parts = [(chars, a, p["height"], p["ascent"]), (second, b, p["height"], p["ascent"])]
        else:
            # small enough: the second char gets an invisible glyph of the same size, so the joined string
            # (first, back 129, second) still advances exactly like the big picture did
            transparent = Image.new("RGBA", img.size, (0, 0, 0, 0))
            parts = [(chars, img, p["height"], p["ascent"]), (second, transparent, p["height"], p["ascent"])]
        for i, (ch, im, h, asc) in enumerate(parts):
            suffix = "_" + "ab"[i]
            extra[base + suffix + ".png"] = png(keep_width(im))
            out.append({"type": "bitmap", "file": file_base + suffix + ".png", "ascent": asc, "height": h, "chars": [ch]})
    return {**font, "providers": out}


def main() -> None:
    # Fail early on broken JSON, the most common resource pack mistake.
    for path in SRC.rglob("*.json"):
        json.loads(path.read_text(encoding="utf-8"))
    json.loads((SRC / "pack.mcmeta").read_text(encoding="utf-8"))

    OUT.parent.mkdir(parents=True, exist_ok=True)
    font_path = SRC / "assets" / "minecraft" / "font" / "default.json"
    extra: dict = {}
    font = tiled_font(json.loads(font_path.read_text(encoding="utf-8")), extra)
    entries = {p.relative_to(SRC).as_posix(): p.read_bytes() for p in SRC.rglob("*") if p.is_file()}
    tiled_sources = {f"assets/{q['file'].partition(':')[0]}/textures/{q['file'].partition(':')[2]}"
                     for q in json.loads(font_path.read_text(encoding="utf-8"))["providers"]
                     if q.get("type") == "bitmap" and "".join(q.get("chars", [])) in TILES}
    for name in tiled_sources:
        entries.pop(name, None)
    entries.update(extra)
    entries["assets/minecraft/font/default.json"] = (json.dumps(font, indent=2, ensure_ascii=True) + "\n").encode()
    files = sorted(entries)
    with zipfile.ZipFile(OUT, "w", zipfile.ZIP_DEFLATED, compresslevel=9) as zf:
        for name in files:
            info = zipfile.ZipInfo(name, FIXED_TIME)
            info.compress_type = zipfile.ZIP_DEFLATED
            info.external_attr = 0o644 << 16
            zf.writestr(info, entries[name])

    sha1 = hashlib.sha1(OUT.read_bytes()).hexdigest()
    SHA_FILE.write_text(sha1 + "\n")
    print(f"Built {OUT.relative_to(ROOT.parent)} ({OUT.stat().st_size} bytes, {len(files)} files)")
    print(f"SHA-1: {sha1}")
    # Keep the repo's server.properties template in step (infra/setup/test_pack_sha.py checks it).
    props = ROOT.parent / "infra" / "server" / "server.properties"
    if props.exists():
        text = props.read_text(encoding="utf-8")
        props.write_text(re.sub(r"^resource-pack-sha1=.*$", f"resource-pack-sha1={sha1}", text, flags=re.M), encoding="utf-8")
    print("Put this in the live server.properties as resource-pack-sha1, then restart the server.")


if __name__ == "__main__":
    main()
