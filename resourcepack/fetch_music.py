#!/usr/bin/env python3
"""Finds and downloads the hub's Christmas playlist into ~/veto-music, ready for music_pack.py.

    python3 resourcepack/fetch_music.py                  # search, download, write tracks.json
    python3 resourcepack/fetch_music.py --dry-run        # only show what it would pick
    python3 resourcepack/music_pack.py --server ~/vetosmp && (in game) /music reload

jado (10 Dec): famous, long songs. Two kinds, mixed in one playlist:
  - CAROLS: famous carols as real recordings. Only public-domain or free-licence recordings from Wikimedia
    Commons (mostly US military bands: US government work = public domain). Packed into the optional music pack.
  - HITS: famous pop Christmas songs as note block covers (.nbs) from public GitHub collections. VetoCore plays
    them with the game's own note block sounds, so no recording is shipped and no pack is needed. The songs
    themselves are still their writers' copyright: they're covers, like any note block song on a server.
For each song it takes the longest matching file that is long enough. Needs ffmpeg (mp3/wav -> ogg).
"""
import argparse
import json
import pathlib
import re
import shutil
import struct
import subprocess
import sys
import tempfile
import time
import urllib.error
import urllib.parse
import urllib.request

UA = "VetoSMP-music-fetch/1.0 (Minecraft server hub playlist)"
COMMONS = "https://commons.wikimedia.org/w/api.php"
NBS_REPOS = ["flytegg/nbs-songs", "nickg2/NBSsongs", "RoboMWM/AnNBSChristmas"]

# (id, title, credit hint, search words, words that must all be in the file name)
CAROLS = [
    ("carol_of_the_bells", "Carol of the Bells", "Leontovych", "Carol of the Bells", ["carol", "bells"]),
    ("jingle_bells", "Jingle Bells", "Pierpont", "Jingle Bells", ["jingle", "bells"]),
    ("deck_the_halls", "Deck the Halls", "traditional", "Deck the Halls", ["deck", "halls"]),
    ("silent_night", "Silent Night", "Gruber", "Silent Night", ["silent", "night"]),
    ("o_holy_night", "O Holy Night", "Adam", "O Holy Night", ["holy", "night"]),
    ("joy_to_the_world", "Joy to the World", "Handel / Mason", "Joy to the World", ["joy", "world"]),
    ("hark_the_herald", "Hark! The Herald Angels Sing", "Mendelssohn", "Hark the Herald Angels Sing", ["hark"]),
    ("god_rest_ye", "God Rest Ye Merry Gentlemen", "traditional", "God Rest Ye Merry Gentlemen", ["god", "rest"]),
    ("we_wish_you", "We Wish You a Merry Christmas", "traditional", "We Wish You a Merry Christmas", ["wish", "merry"]),
    ("o_come_all_ye", "O Come, All Ye Faithful", "Wade", "O Come All Ye Faithful", ["faithful"]),
    ("first_noel", "The First Noel", "traditional", "The First Noel", ["first", "noel"]),
    ("o_christmas_tree", "O Christmas Tree", "traditional", "O Tannenbaum", ["tannenbaum"]),
    ("away_in_a_manger", "Away in a Manger", "Kirkpatrick", "Away in a Manger", ["away", "manger"]),
    ("good_king_wenceslas", "Good King Wenceslas", "traditional", "Good King Wenceslas", ["wenceslas"]),
    ("sugar_plum", "Dance of the Sugar Plum Fairy", "Tchaikovsky", "Dance of the Sugar Plum Fairy", ["sugar", "plum"]),
    ("waltz_of_flowers", "Waltz of the Flowers", "Tchaikovsky", "Waltz of the Flowers Nutcracker", ["waltz", "flowers"]),
    ("trepak", "Russian Dance (Trepak)", "Tchaikovsky", "Trepak Nutcracker", ["trepak"]),
]

# (id, title, artist, words that must all be in the file name)
HITS = [
    ("last_christmas", "Last Christmas", "Wham!", ["last", "christmas"]),
    ("all_i_want", "All I Want for Christmas Is You", "Mariah Carey", ["all", "want", "christmas"]),
    ("jingle_bell_rock", "Jingle Bell Rock", "Bobby Helms", ["jingle", "bell", "rock"]),
    ("rockin_around", "Rockin' Around the Christmas Tree", "Brenda Lee", ["rockin", "tree"]),
    ("feliz_navidad", "Feliz Navidad", "José Feliciano", ["feliz", "navidad"]),
    ("santa_tell_me", "Santa Tell Me", "Ariana Grande", ["santa", "tell"]),
    ("look_like_christmas", "It's Beginning to Look a Lot Like Christmas", "Michael Bublé", ["look", "like", "christmas"]),
    ("let_it_snow", "Let It Snow!", "Dean Martin", ["let", "snow"]),
    ("sleigh_ride", "Sleigh Ride", "Leroy Anderson", ["sleigh", "ride"]),
    ("wonderful_christmastime", "Wonderful Christmastime", "Paul McCartney", ["wonderful", "christmastime"]),
    ("most_wonderful_time", "It's the Most Wonderful Time of the Year", "Andy Williams", ["wonderful", "time"]),
    ("santa_coming", "Santa Claus Is Comin' to Town", "traditional pop", ["santa", "town"]),
    ("rudolph", "Rudolph the Red-Nosed Reindeer", "Johnny Marks", ["rudolph"]),
    ("frosty", "Frosty the Snowman", "Nelson / Rollins", ["frosty"]),
    ("holly_jolly", "A Holly Jolly Christmas", "Burl Ives", ["holly", "jolly"]),
    ("underneath_the_tree", "Underneath the Tree", "Kelly Clarkson", ["underneath", "tree"]),
    ("mistletoe", "Mistletoe", "Justin Bieber", ["mistletoe"]),
    ("snowman", "Snowman", "Sia", ["snowman", "sia"]),
]

# Share-alike is left out on purpose (the pack is handed out as one file under our own terms).
FREE_LICENCE = re.compile(r"^(public domain|pd\b|pd-|cc0|cc by [0-9.]+)", re.I)
AUDIO = re.compile(r"\.(ogg|oga|opus|mp3|wav|flac)$", re.I)
MILITARY = re.compile(r"air force|usaf|army|navy|marine|coast guard|military|airmen|singing sergeants", re.I)
MIN_SECONDS = {"carol": 120, "hit": 80}
SHORT_OK = {"sugar_plum", "trepak", "waltz_of_flowers"}   # Nutcracker pieces are short by nature
# Old recordings Commons calls public domain because the Swiss/EU term ran out are still protected in the US
# (Music Modernization Act: pre-1947 recordings until 2022-2067), so they're out.
NOT_US_SAFE = re.compile(r"\bpdp\b|78rpm|78 rpm|pd-old|pd-eu|pd-ch|pd-1923|pd-us-unpublished", re.I)


def min_seconds(tid: str) -> int:
    return 60 if tid in SHORT_OK else MIN_SECONDS["carol"]


def get(url: str, params: dict | None = None) -> bytes:
    if params:
        url += "?" + urllib.parse.urlencode(params)
    req = urllib.request.Request(url, headers={"User-Agent": UA})
    for attempt in range(5):
        try:
            with urllib.request.urlopen(req, timeout=60) as r:
                return r.read()
        except urllib.error.HTTPError as e:
            if e.code != 429 or attempt == 4:
                raise
            wait = int(e.headers.get("Retry-After") or 0) or 5 * 2 ** attempt
            print(f"  (rate limited, waiting {wait}s)", file=sys.stderr)
            time.sleep(wait)
    raise RuntimeError("unreachable")


def compact(name: str) -> str:
    """'Last_Christmas (Wham!).nbs' and 'lastchristmas.nbs' both become 'lastchristmaswhamnbs'."""
    return re.sub(r"[^a-z0-9]", "", name.lower())


def has_all(name: str, must: list[str]) -> bool:
    c = compact(name)
    return all(w in c for w in must)


# --- Commons recordings ----------------------------------------------------------------------------------------
def audio_seconds(info: dict) -> float:
    for m in info.get("metadata") or []:
        if m.get("name") in ("length", "playtime_seconds", "duration"):
            try:
                return float(m["value"])
            except (TypeError, ValueError):
                pass
    return 0.0


def commons_candidates(query: str) -> list[dict]:
    time.sleep(2)                                             # be polite: Commons rate-limits bursts
    data = json.loads(get(COMMONS, {
        "action": "query", "format": "json", "generator": "search", "gsrnamespace": 6, "gsrlimit": 40,
        "gsrsearch": f'{query} filemime:audio', "prop": "imageinfo",
        "iiprop": "url|size|mime|metadata|extmetadata",
        "iiextmetadatafilter": "LicenseShortName|License|UsageTerms|Artist|Credit|DateTimeOriginal",
        "iimetadataversion": "latest"}))
    out = []
    for page in (data.get("query") or {}).get("pages", {}).values():
        info = (page.get("imageinfo") or [{}])[0]
        meta = info.get("extmetadata") or {}
        licence = re.sub("<[^>]+>", "", (meta.get("LicenseShortName") or {}).get("value", "")).strip()
        artist = re.sub("<[^>]+>", "", (meta.get("Artist") or {}).get("value", "")).strip()
        terms = " ".join(str((meta.get(k) or {}).get("value", "")) for k in ("License", "UsageTerms", "LicenseShortName"))
        year = re.search(r"\b(1[89]\d\d|20\d\d)\b", re.sub("<[^>]+>", "", str((meta.get("DateTimeOriginal") or {}).get("value", ""))))
        out.append({"file": page["title"], "url": info.get("url", ""), "mime": info.get("mime", ""),
                    "seconds": audio_seconds(info), "bytes": info.get("size", 0), "licence": licence,
                    "artist": " ".join(artist.split())[:80],
                    "us_safe": not NOT_US_SAFE.search(terms + " " + page["title"])
                    and not (year and int(year.group(1)) < 1947),
                    "page": "https://commons.wikimedia.org/wiki/" + urllib.parse.quote(page["title"].replace(" ", "_"))})
    return out


def pick_carol(tid: str, must: list[str], query: str) -> dict | None:
    good = []
    for c in commons_candidates(query):
        name = c["file"].lower()
        if not has_all(name, must) or not FREE_LICENCE.search(c["licence"]) or not AUDIO.search(name) \
                or not c["us_safe"]:
            continue
        if any(bad in name for bad in ("ringtone", "excerpt", "sample", "midi", "lesson")):
            continue
        if not min_seconds(tid) <= c["seconds"] <= 900:       # unknown length (0) is skipped too
            continue
        good.append(c)
    # jado doesn't want a playlist of only US military bands: other performers first, then the longest.
    good.sort(key=lambda c: (bool(MILITARY.search(c["file"] + " " + c["artist"])), -c["seconds"]))
    return good[0] if good else None


def to_ogg(src: pathlib.Path, dest: pathlib.Path) -> float:
    subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", str(src), "-vn", "-ac", "2", "-ar", "44100",
                    "-c:a", "libvorbis", "-q:a", "2", str(dest)], check=True)
    out = subprocess.run(["ffprobe", "-v", "error", "-show_entries", "format=duration", "-of", "csv=p=0", str(dest)],
                         check=True, capture_output=True, text=True).stdout.strip()
    return float(out)


# --- Note block covers -----------------------------------------------------------------------------------------
def nbs_index() -> list[dict]:
    files = []
    for repo in NBS_REPOS:
        try:
            meta = json.loads(get(f"https://api.github.com/repos/{repo}"))
            branch = meta["default_branch"]
            tree = json.loads(get(f"https://api.github.com/repos/{repo}/git/trees/{branch}", {"recursive": 1}))
        except Exception as e:                                 # one missing repo shouldn't stop the rest
            print(f"  ! {repo}: {e}", file=sys.stderr)
            continue
        for t in tree.get("tree", []):
            if t["type"] == "blob" and t["path"].lower().endswith(".nbs"):
                files.append({"repo": repo, "path": t["path"], "bytes": t.get("size", 0),
                              "url": f"https://raw.githubusercontent.com/{repo}/{branch}/"
                                     + urllib.parse.quote(t["path"])})
    return files


def nbs_seconds(data: bytes) -> float:
    """Length in seconds (same format rules as VetoCore's NbsSong; enough to rank and filter)."""
    pos = 0

    def num(fmt: str) -> int:
        nonlocal pos
        v = struct.unpack_from(fmt, data, pos)[0]
        pos += struct.calcsize(fmt)
        return v

    def skip_str() -> None:
        nonlocal pos
        pos += 4 + num("<i")

    version, length = 0, num("<H")
    if length == 0:
        version = num("<B")
        num("<B")                                             # vanilla instrument count
        length = num("<H") if version >= 3 else 0
    num("<H")                                                 # layers
    for _ in range(4):
        skip_str()                                            # name, author, original author, description
    tps = num("<H") / 100
    if tps <= 0:
        return 0
    if length:
        return length / tps
    pos += 3 + 20                                             # auto-save, minutes, time signature, 5 stats
    skip_str()                                                # midi file name
    if version >= 4:
        pos += 4                                              # loop settings
    tick = -1
    while (j := num("<H")) != 0:
        tick += j
        while num("<H") != 0:
            pos += 2 + (4 if version >= 4 else 0)
    return (tick + 1) / tps


def pick_hit(index: list[dict], must: list[str]) -> list[dict]:
    hits = [f for f in index if has_all(pathlib.Path(f["path"]).stem, must)]
    return sorted(hits, key=lambda f: f["bytes"], reverse=True)


# --- Main ------------------------------------------------------------------------------------------------------
def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--music", type=pathlib.Path, default=pathlib.Path.home() / "veto-music")
    ap.add_argument("--dry-run", action="store_true")
    a = ap.parse_args()
    music = a.music.expanduser()
    if not a.dry_run and not shutil.which("ffmpeg"):
        sys.exit("ffmpeg is needed: sudo apt install ffmpeg")
    if not a.dry_run:
        (music / "ogg").mkdir(parents=True, exist_ok=True)
        (music / "nbs").mkdir(parents=True, exist_ok=True)
    tracks, missing = [], []
    old_file = music / "tracks.json"
    old = json.loads(old_file.read_text(encoding="utf-8")) if old_file.exists() else []

    print("Carols (real recordings, Wikimedia Commons):")
    for tid, title, by, query, must in CAROLS:
        # A recording we already have for this song wins if it's long enough and not a military band.
        kept = next((t for t in old if not t.get("nbs") and has_all(t.get("title", ""), must)
                     and t.get("seconds", 0) >= min_seconds(tid)
                     and not MILITARY.search(t.get("credit", "") + " " + t.get("source", ""))
                     and (music / "ogg" / f"{t['id']}.ogg").is_file()), None)
        if kept:
            tracks.append(kept)
            print(f"  = {title}: keeping {kept['id']} ({round(kept['seconds'])}s, {kept.get('credit', '')})")
            continue
        try:
            c = pick_carol(tid, must, query)
        except Exception as e:
            c = None
            print(f"  ! {title}: {e}", file=sys.stderr)
        if not c:
            missing.append(title)
            print(f"  - {title}: nothing free and long enough")
            continue
        seconds = c["seconds"]
        if not a.dry_run:
            with tempfile.TemporaryDirectory() as tmp:
                src = pathlib.Path(tmp) / "in"
                src.write_bytes(get(c["url"]))
                seconds = to_ogg(src, music / "ogg" / f"{tid}.ogg")
        performer = re.sub(r"\s*\(.*?\)\s*", " ", c["artist"]).strip() or "Wikimedia Commons"
        tracks.append({"id": tid, "title": title, "credit": f"{performer[:48]} · {c['licence']}",
                       "license": c["licence"], "source": c["page"], "seconds": round(seconds, 1)})
        print(f"  + {title}: {round(seconds)}s, {c['licence']}, {c['file']}")

    print("Hits (note block covers, played with game sounds):")
    index = nbs_index()
    print(f"  ({len(index)} .nbs files found in {', '.join(NBS_REPOS)})")
    for tid, title, artist, must in HITS:
        chosen = None
        for f in pick_hit(index, must)[:4]:
            try:
                data = get(f["url"])
                seconds = nbs_seconds(data)
            except Exception as e:
                print(f"  ! {f['path']}: {e}", file=sys.stderr)
                continue
            if seconds >= MIN_SECONDS["hit"]:
                chosen = (f, data, seconds)
                break
        if not chosen:
            missing.append(title)
            print(f"  - {title}: no cover long enough")
            continue
        f, data, seconds = chosen
        if not a.dry_run:
            (music / "nbs" / f"{tid}.nbs").write_bytes(data)
        tracks.append({"id": tid, "title": title, "credit": f"{artist} · note block cover", "nbs": f"{tid}.nbs",
                       "license": "note block cover (song © its writers)",
                       "source": f"https://github.com/{f['repo']}/blob/HEAD/{f['path']}", "seconds": round(seconds, 1)})
        print(f"  + {title}: {round(seconds)}s, {f['repo']}/{f['path']}")

    # Carols and hits take turns, so the playlist mixes both.
    carols = [t for t in tracks if not t.get("nbs")]
    hits = [t for t in tracks if t.get("nbs")]
    mixed = [t for pair in zip(hits, carols) for t in pair] + hits[len(carols):] + carols[len(hits):]
    total = sum(t["seconds"] for t in mixed) / 60
    print(f"\n{len(carols)} carols + {len(hits)} hits, {total:.0f} minutes. Missing: {', '.join(missing) or 'none'}")
    if a.dry_run:
        return
    out = music / "tracks.json"
    if out.exists():
        shutil.copyfile(out, music / "tracks.before-fetch.json")
    out.write_text(json.dumps(mixed, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(f"Wrote {out}. Next: python3 resourcepack/music_pack.py --server ~/vetosmp, then /music reload.")


if __name__ == "__main__":
    main()
