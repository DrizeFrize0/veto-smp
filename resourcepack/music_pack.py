#!/usr/bin/env python3
"""Builds the optional Christmas music pack and VetoCore's radio.yml.

    python3 resourcepack/music_pack.py --music ~/veto-music --server ~/vetosmp

--music holds tracks.json ([{"id","title","credit","license","source","seconds"}]) and the songs:
  - recordings: ogg/<id>.ogg, packed into the optional music pack. Only free-licence recordings
    (CC0 / public domain / CC BY with credit) go in it.
  - note block covers: nbs/<file>.nbs, with "nbs": "<file>.nbs" in the track. VetoCore plays them with the game's
    own note block sounds, so players hear them without the pack. They are copied to plugins/VetoCore/songs.
The audio stays out of the repo. Writes site/pack/VetoSMP-music.zip (served next to the main pack) and, with
--server, plugins/VetoCore/radio.yml + plugins/VetoCore/songs/.
Then run /music reload (or POST /api/setup {"command":"music reload"}): no restart needed.
"""
import argparse
import hashlib
import json
import pathlib
import re
import shutil
import zipfile

ROOT = pathlib.Path(__file__).resolve().parent
OUT = ROOT.parent / "site" / "pack" / "VetoSMP-music.zip"
FIXED_TIME = (2027, 1, 2, 0, 0, 0)
PACK_FORMAT = json.loads((ROOT / "src" / "pack.mcmeta").read_text(encoding="utf-8"))["pack"]


def load_tracks(music: pathlib.Path) -> list[dict]:
    tracks = json.loads((music / "tracks.json").read_text(encoding="utf-8"))
    out = []
    for t in tracks:
        if not re.fullmatch(r"[a-z0-9_]{1,40}", t.get("id", "")):
            raise SystemExit(f"bad track id: {t.get('id')!r}")
        if t.get("nbs"):
            if not re.fullmatch(r"[A-Za-z0-9_.-]{1,80}\.nbs", t["nbs"]) or not (music / "nbs" / t["nbs"]).is_file():
                raise SystemExit(f"{t['id']}: missing nbs/{t['nbs']}")
        else:
            if not (music / "ogg" / f"{t['id']}.ogg").is_file():
                raise SystemExit(f"missing ogg/{t['id']}.ogg")
            if not isinstance(t.get("seconds"), (int, float)) or t["seconds"] <= 0:
                raise SystemExit(f"{t['id']}: seconds must be a positive number")
        if not t.get("license"):
            raise SystemExit(f"{t['id']}: say what licence it's under")
        out.append(t)
    return out


def build(music: pathlib.Path, tracks: list[dict]) -> str:
    tracks = [t for t in tracks if not t.get("nbs")]      # note block covers need no pack
    sounds = {f"music.{t['id']}": {"category": "record",
                                    "sounds": [{"name": f"veto:music/{t['id']}", "stream": True}]} for t in tracks}
    mcmeta = {"pack": {**PACK_FORMAT, "description": "Veto SMP: Christmas music for the hub"}}
    credits = "\n".join(f"{t['title']} - {t.get('credit', '')} - {t['license']} - {t.get('source', '')}" for t in tracks)
    files = {
        "pack.mcmeta": json.dumps(mcmeta, indent=2).encode(),
        "assets/veto/sounds.json": json.dumps(sounds, indent=2).encode(),
        "CREDITS.txt": (credits + "\n").encode(),
    }
    for t in tracks:
        files[f"assets/veto/sounds/music/{t['id']}.ogg"] = (music / "ogg" / f"{t['id']}.ogg").read_bytes()
    OUT.parent.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(OUT, "w", zipfile.ZIP_DEFLATED) as zf:
        for name in sorted(files):
            info = zipfile.ZipInfo(name, FIXED_TIME)
            # ogg is already compressed: store it, so the client doesn't unzip for nothing
            info.compress_type = zipfile.ZIP_STORED if name.endswith(".ogg") else zipfile.ZIP_DEFLATED
            info.external_attr = 0o644 << 16
            zf.writestr(info, files[name])
    return hashlib.sha1(OUT.read_bytes()).hexdigest()


def radio_yml(tracks: list[dict], sha1: str, url: str, radius: int) -> str:
    def q(s: str) -> str:
        return '"' + str(s).replace("\\", "\\\\").replace('"', '\\"') + '"'
    lines = ["# Hub radio: written by resourcepack/music_pack.py. /music reload applies it.",
             f"pack-url: {q(url)}", f"pack-sha1: {sha1}", f"radius: {radius}", "tracks:"]
    for t in tracks:
        lines += [f"  - id: {t['id']}", f"    title: {q(t['title'])}", f"    credit: {q(t.get('credit', ''))}"]
        lines.append(f"    nbs: {q(t['nbs'])}" if t.get("nbs") else f"    seconds: {int(-(-t['seconds'] // 1))}")
    return "\n".join(lines) + "\n"


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--music", type=pathlib.Path, default=pathlib.Path.home() / "veto-music")
    ap.add_argument("--server", type=pathlib.Path, help="server folder; writes plugins/VetoCore/radio.yml")
    ap.add_argument("--url", default="", help="music pack URL (empty = next to the main pack)")
    ap.add_argument("--radius", type=int, default=110)
    a = ap.parse_args()
    tracks = load_tracks(a.music.expanduser())
    sha1 = build(a.music.expanduser(), tracks)
    print(f"Built {OUT} ({OUT.stat().st_size // 1024} KB, {len(tracks)} tracks), SHA-1 {sha1}")
    if a.server:
        dest = a.server.expanduser() / "plugins" / "VetoCore" / "radio.yml"
        dest.write_text(radio_yml(tracks, sha1, a.url, a.radius), encoding="utf-8")
        songs = dest.parent / "songs"
        songs.mkdir(exist_ok=True)
        for t in tracks:
            if t.get("nbs"):
                shutil.copyfile(a.music.expanduser() / "nbs" / t["nbs"], songs / t["nbs"])
        print(f"Wrote {dest}. Run /music reload.")


if __name__ == "__main__":
    main()
