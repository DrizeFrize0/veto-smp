#!/usr/bin/env python3
"""Builds the Veto SMP resource pack into site/pack/VetoSMP.zip and prints its SHA-1.

Run from anywhere:  python3 resourcepack/build.py
The zip is built the same way every time (sorted files, fixed timestamps), so the
SHA-1 only changes when the pack really changes.
"""
import hashlib
import json
import pathlib
import zipfile

ROOT = pathlib.Path(__file__).resolve().parent
SRC = ROOT / "src"
OUT = ROOT.parent / "site" / "pack" / "VetoSMP.zip"
SHA_FILE = OUT.with_suffix(".sha1")
FIXED_TIME = (2027, 1, 2, 0, 0, 0)


def main() -> None:
    # Fail early on broken JSON, the most common resource pack mistake.
    for path in SRC.rglob("*.json"):
        json.loads(path.read_text(encoding="utf-8"))
    json.loads((SRC / "pack.mcmeta").read_text(encoding="utf-8"))

    OUT.parent.mkdir(parents=True, exist_ok=True)
    files = sorted(p for p in SRC.rglob("*") if p.is_file())
    with zipfile.ZipFile(OUT, "w", zipfile.ZIP_DEFLATED, compresslevel=9) as zf:
        for path in files:
            info = zipfile.ZipInfo(path.relative_to(SRC).as_posix(), FIXED_TIME)
            info.compress_type = zipfile.ZIP_DEFLATED
            info.external_attr = 0o644 << 16
            zf.writestr(info, path.read_bytes())

    sha1 = hashlib.sha1(OUT.read_bytes()).hexdigest()
    SHA_FILE.write_text(sha1 + "\n")
    print(f"Built {OUT.relative_to(ROOT.parent)} ({OUT.stat().st_size} bytes, {len(files)} files)")
    print(f"SHA-1: {sha1}")
    print("Put this in server.properties as resource-pack-sha1, then restart the server.")


if __name__ == "__main__":
    main()
