#!/usr/bin/env python3
"""Keeps the website in step with the game. Run after editing any of the sources below:

    python3 site/build_guide.py           writes the files
    python3 site/build_guide.py --check   CI: fails if anything is out of date

It does three things:
  1. site/guide.html  from infra/server/essentials/info.txt (the in-game /info pages)
  2. site/data.js     from core/src/main/resources/config.yml (rule deck, town timings, events, votes)
                      and the #ranks page of info.txt, so the site never shows old numbers
  3. the shared <head>, header and footer of every page (between the <!-- site:... --> markers)

No PyYAML needed: config.yml is read with a few small regexes, so it runs on any Python 3.
"""
import hashlib
import html
import json
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parent
REPO = ROOT.parent
INFO = REPO / "infra" / "server" / "essentials" / "info.txt"
CONFIG = REPO / "core" / "src" / "main" / "resources" / "config.yml"
GUIDE = ROOT / "guide.html"
DATA = ROOT / "data.js"
PAGES = ["index.html", "town.html", "live.html", "rules.html", "apply.html", "changelog.html", "404.html", "terms.html", "privacy.html", "brand.html"]
CODE = re.compile(r"(&#[0-9a-fA-F]{6}|&[0-9a-fk-or])")
LAUNCH_LABEL = "Friday 1 January"
YEAR = "2026"

# ---- shared chrome -----------------------------------------------------------------------

THEME_ICONS = {
    "light": '<circle cx="12" cy="12" r="4.5"/><path d="M12 2v2.5M12 19.5V22M2 12h2.5M19.5 12H22M4.9 4.9l1.8 1.8M17.3 17.3l1.8 1.8M4.9 19.1l1.8-1.8M17.3 6.7l1.8-1.8"/>',
    "system": '<rect x="3" y="4" width="18" height="12.5" rx="2"/><path d="M8.5 20.5h7M12 16.5v4"/>',
    "dark": '<path d="M20 14.6A8.5 8.5 0 0 1 9.4 4 8.5 8.5 0 1 0 20 14.6Z"/>',
}
THEME_BUTTONS = "".join(
    f'<button type="button" data-theme-set="{mode}" aria-pressed="false" title="{label}{" (follows your device)" if mode == "system" else ""}">'
    f'<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">{THEME_ICONS[mode]}</svg>'
    f'<span class="sr">{label} theme</span></button>'
    for mode, label in (("light", "Light"), ("system", "System"), ("dark", "Dark"))
)

NAV = [("town.html", "Town Hall"), ("live.html", "Live"), ("guide.html", "Guide"), ("rules.html", "Rules"), ("apply.html", "Apply")]


def asset_version(name: str) -> str:
    """Short content hash, so browsers and Cloudflare never pair new HTML with an old cached file."""
    return hashlib.sha256((ROOT / name).read_bytes()).hexdigest()[:10]


def head(p: str) -> str:
    return f"""<!-- site:head -->
  <meta name="theme-color" content="#071a33">
  <script>/* theme before first paint: localStorage veto-theme = light | dark | system */(function(){{var m,r=document.documentElement;try{{m=localStorage.getItem("veto-theme")}}catch(e){{}}if(m!=="light"&&m!=="dark")m="system";var t=m==="system"?(matchMedia("(prefers-color-scheme: dark)").matches?"dark":"light"):m;r.dataset.mode=m;r.dataset.theme=t;document.querySelector('meta[name="theme-color"]').content=t==="dark"?"#071a33":"#EAF6FF"}})()</script>
  <link rel="icon" href="{p}favicon.svg?v=2" type="image/svg+xml">
  <link rel="apple-touch-icon" href="/img/apple-touch-icon.png?v=2">
  <link rel="manifest" href="/site.webmanifest">
  <link rel="preconnect" href="https://fonts.googleapis.com">
  <link rel="preconnect" href="https://fonts.gstatic.com" crossorigin>
  <link href="https://fonts.googleapis.com/css2?family=Lilita+One&family=Nunito:wght@400;600;800&family=Pixelify+Sans:wght@400;600&family=Space+Mono:wght@400;700&display=swap" rel="stylesheet">
  <link rel="stylesheet" href="{p}style.css?v={asset_version("style.css")}">
  <script src="{p}config.js"></script>
  <script src="{p}data.js"></script>
  <script src="{p}main.js?v={asset_version("main.js")}" defer></script>
  <!-- /site:head -->"""


def header(p: str) -> str:
    links = "\n".join(f'      <a href="{p}{href}">{label}</a>' for href, label in NAV)
    return f"""<!-- site:header -->
  <a class="skip" href="#main">Skip to content</a>
  <p class="xmas-ribbon">❄ Happy holidays from Veto<span class="rib-more"> · Season 1 unwraps on {LAUNCH_LABEL}</span> ❄</p>
  <header class="nav" data-nav>
    <a class="brand" href="{p}index.html"><span class="logo"><img src="{p}img/logo-mark.svg?v=2" alt="" width="32" height="32"></span>VETO SMP</a>
    <button class="nav-toggle" type="button" aria-expanded="false" aria-controls="nav-links" data-nav-toggle><span></span><span></span><span></span><b class="sr">Menu</b></button>
    <nav id="nav-links" aria-label="Main">
{links}
      <button class="chat-key" type="button" data-chat-open title="Open chat (press T)"><kbd>T</kbd> Chat</button>
      <a class="btn btn-small" data-discord href="#">Discord <span class="pill" data-discord-count hidden></span></a>
    </nav>
  </header>
  <!-- /site:header -->"""


def footer(p: str) -> str:
    return f"""<!-- site:footer -->
  <footer class="footer">
    <div class="foot-grid">
      <div class="foot-brand">
        <a class="brand" href="{p}index.html"><span class="logo"><img src="{p}img/logo-mark.svg?v=2" alt="" width="32" height="32"></span>VETO SMP</a>
        <p>A Java survival server where the players elect a mayor and the mayor vetoes the rules.</p>
        <p class="foot-status"><span class="status" data-status><span class="dot"></span> Checking…</span></p>
      </div>
      <div><h2>Play</h2><p><button class="link-btn" type="button" data-copy-ip><span data-ip>play.vetosmp.net</span></button></p><p><a href="{p}index.html#join">How to join</a></p><p><a href="{p}index.html#vote">Vote for Veto</a></p></div>
      <div><h2>The town</h2><p><a href="{p}town.html">Town Hall</a></p><p><a href="{p}live.html">Live stats</a></p><p><a href="{p}guide.html">Guide</a></p><p><a href="{p}rules.html">Rules</a></p></div>
      <div><h2>Community</h2><p><a data-discord href="#">Discord</a></p><p><a href="{p}apply.html">Apply for staff</a></p><p><a href="{p}changelog.html">Changelog</a></p><p><a href="https://github.com/DrizeFrize0/veto-smp">Source on GitHub</a></p></div>
    </div>
    <div class="foot-legal">
      <p class="foot-copy">© {YEAR} Veto SMP™. All rights reserved. The Veto SMP name, logo and artwork belong to the Veto SMP team.</p>
      <p class="foot-links"><a href="{p}terms.html">Terms</a><a href="{p}privacy.html">Privacy</a><a href="{p}brand.html">Brand &amp; copyright</a><a href="{p}rules.html">Rules</a></p>
      <p class="foot-mojang">Not an official Minecraft product. Not approved by or associated with Mojang or Microsoft. Minecraft is a trademark of Mojang AB.</p>
      <div class="foot-theme"><span class="foot-theme-lbl" id="theme-lbl">Theme</span><div class="theme" role="group" aria-labelledby="theme-lbl" data-theme-switch>{THEME_BUTTONS}</div></div>
    </div>
  </footer>
  <!-- /site:footer -->"""


def apply_chrome(text: str, p: str) -> str:
    for name, block in (("head", head(p)), ("header", header(p)), ("footer", footer(p))):
        pattern = re.compile(rf"<!-- site:{name} -->.*?<!-- /site:{name} -->", re.S)
        if not pattern.search(text):
            raise SystemExit(f"missing <!-- site:{name} --> markers")
        text = pattern.sub(lambda _m: block, text, count=1)
    return text

# ---- guide.html ----------------------------------------------------------------------------


def line_html(line: str) -> str:
    """Colour codes to HTML: aqua (&b) becomes <b>, hex colours become coloured <b>, the rest is plain."""
    out, open_tag = [], None
    for part in CODE.split(line):
        if not part:
            continue
        if CODE.fullmatch(part):
            if part in ("&l", "&o", "&n", "&m", "&k"):
                continue
            if open_tag:
                out.append("</b>")
                open_tag = None
            if part == "&b":
                out.append("<b>")
                open_tag = "b"
            elif part.startswith("&#"):
                out.append(f'<b style="color:#{part[2:]}">')
                open_tag = "b"
            continue
        out.append(html.escape(part))
    if open_tag:
        out.append("</b>")
    return "".join(out).strip()


def parse(text: str):
    chapters = []
    for raw in text.splitlines():
        m = re.fullmatch(r"#([\w-]+)\s*", raw)
        if m:
            chapters.append([m.group(1).lower(), []])
        elif raw.startswith("#"):
            continue
        elif chapters:
            chapters[-1][1].append(raw)
    result = []
    for key, lines in chapters:
        lines = [l for l in lines if l.strip()]
        title = CODE.sub("", lines[0]).strip() if lines else key
        result.append((key, title, lines[1:]))
    return result


def render_guide(text: str) -> str:
    chapters = parse(text)
    toc = "\n".join(f'        <li><a href="#{k}">{html.escape(t)}</a></li>' for k, t, _ in chapters)
    sections = []
    for key, title, lines in chapters:
        body = "\n".join(f"        <p>{line_html(l)}</p>" for l in lines)
        sections.append(f'      <section id="{key}" class="card reveal">\n        <h2>{html.escape(title)}</h2>\n{body}\n        <p class="ingame">In game: <code>/info {key}</code></p>\n      </section>')
    page = f"""<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <title>Guide · Veto SMP</title>
  <meta name="description" content="How Veto SMP works: claims, money, PvP, clans, the mayor, ranks and staff.">
  <meta property="og:title" content="Guide · Veto SMP">
  <meta property="og:description" content="How Veto SMP works: claims, money, PvP, clans, the mayor, ranks and staff.">
  <meta property="og:type" content="website">
  <meta property="og:url" content="https://vetosmp.net/guide.html">
  <meta property="og:image" content="https://vetosmp.net/img/og.jpg?v=2">
  <meta name="twitter:card" content="summary_large_image">
  <link rel="canonical" href="https://vetosmp.net/guide.html">
  <!-- site:head --><!-- /site:head -->
</head>
<body class="sub">
  <!-- Generated by site/build_guide.py from infra/server/essentials/info.txt. Edit that file, not this one. -->
  <!-- site:header --><!-- /site:header -->
  <main id="main" class="page guide">
    <div class="page-head">
      <h1>Server guide</h1>
      <p class="lead">Everything for your first day. The same pages are in game (<code>/info</code>) and in our Discord.</p>
    </div>
    <nav class="toc" aria-label="Guide pages">
      <ul>
{toc}
      </ul>
    </nav>
    <div class="guide-list">
{chr(10).join(sections)}
    </div>
  </main>
  <!-- site:footer --><!-- /site:footer -->
</body>
</html>
"""
    return apply_chrome(page, "")

# ---- data.js -------------------------------------------------------------------------------


def yaml_value(raw: str):
    raw = raw.strip()
    if raw.startswith("'") and raw.endswith("'"):
        return raw[1:-1].replace("''", "'")
    if raw.startswith('"') and raw.endswith('"'):
        return raw[1:-1]
    if raw.startswith("[") and raw.endswith("]"):
        return [yaml_value(x) for x in raw[1:-1].split(",") if x.strip()]
    if re.fullmatch(r"-?\d+", raw):
        return int(raw)
    if raw in ("true", "false"):
        return raw == "true"
    return raw


def section(text: str, key: str) -> str:
    m = re.search(rf"^{key}:\n(.*?)(?=^\S)", text, re.S | re.M)
    if not m:
        raise SystemExit(f"config.yml has no '{key}:' section")
    return m.group(1)


def scalar(block: str, key: str, indent: int = 2):
    m = re.search(rf"^ {{{indent}}}{re.escape(key)}:[ \t]*(.+)$", block, re.M)
    if not m:
        raise SystemExit(f"config.yml: '{key}' not found")
    return yaml_value(m.group(1))


FLOW_PAIR = re.compile(r"(\w[\w-]*):\s*('(?:[^']|'')*'|[^,}]+)")


def flow_map(line: str) -> dict:
    return {k: yaml_value(v) for k, v in FLOW_PAIR.findall(line[line.index("{") + 1: line.rindex("}")])}


def ranks_from_info(text: str):
    ranks = []
    for key, _title, lines in parse(text):
        if key != "ranks":
            continue
        for line in lines:
            m = re.match(r"&#([0-9A-Fa-f]{6})(\w+) &7\((\d+)h\) (.*)$", line)
            if m:
                perks = CODE.sub("", m.group(4)).strip()
                ranks.append({"name": m.group(2), "color": "#" + m.group(1).upper(), "hours": int(m.group(3)), "perks": perks})
    return ranks


def build_data(config: str, info: str) -> str:
    town = section(config, "town")
    rules = [flow_map(l) for l in town.splitlines() if re.match(r"^\s{4}- \{id:", l)]
    events = section(config, "events")
    rotation = re.findall(r"- name: '((?:[^']|'')*)'\n\s+description: '((?:[^']|'')*)'", events)
    recall = re.search(r"^  recall:\n(.*?)(?=^  \S)", town, re.S | re.M).group(1)
    mayor = re.search(r"^  mayor:\n(.*?)(?=^  \S)", town, re.S | re.M).group(1)
    season = section(config, "season")
    votes = section(config, "votes")
    sites = [{"name": yaml_value(n), "url": yaml_value(u)} for n, u in re.findall(r"- name: (.+)\n\s+url: (.+)", votes.split("sites:", 1)[1].split("monthly-winner", 1)[0])]
    data = {
        "season": {"name": scalar(season, "name"), "end": scalar(season, "end-date")},
        "town": {
            "zone": scalar(town, "zone"),
            "ruleDays": scalar(town, "rule-days"),
            "ruleTime": scalar(town, "rule-time"),
            "vetoHours": scalar(town, "veto-hours"),
            "vetoesPerMonth": scalar(town, "vetoes-per-month"),
            "nominationsDay": scalar(town, "nominations-day"),
            "votingDay": scalar(town, "voting-day"),
            "signaturesNeeded": scalar(town, "signatures-needed"),
            "minPlaytimeMinutes": scalar(town, "min-playtime-minutes"),
            "maxTermsInRow": scalar(town, "max-terms-in-row"),
            "recallSignatures": scalar(recall, "signatures", 4),
            "recallYesPercent": scalar(recall, "yes-percent", 4),
            "mayorPay": scalar(mayor, "pay", 4),
            "maxTaxPercent": scalar(mayor, "max-tax-percent", 4),
        },
        "rules": [{"id": r["id"], "name": r["name"], "kind": r["kind"], "description": r["description"]} for r in rules],
        "events": {
            "day": scalar(events, "day"),
            "time": scalar(events, "time"),
            "zone": scalar(events, "zone"),
            "first": scalar(events, "first"),
            "meetAt": scalar(events, "meet-at"),
            "rotation": [{"name": n.replace("''", "'"), "description": d.replace("''", "'")} for n, d in rotation],
        },
        "votes": {"sites": sites},
        "ranks": ranks_from_info(info),
    }
    body = json.dumps(data, indent=1, ensure_ascii=False)
    return ("// Generated by site/build_guide.py from core/src/main/resources/config.yml and info.txt.\n"
            "// Edit those files, then run: python3 site/build_guide.py\n"
            f"window.VETO_DATA = {body};\n")

# ---- main ------------------------------------------------------------------------------------


def wanted_files() -> dict:
    info = INFO.read_text(encoding="utf-8")
    out = {GUIDE: render_guide(info), DATA: build_data(CONFIG.read_text(encoding="utf-8"), info)}
    for name in PAGES:
        path = ROOT / name
        out[path] = apply_chrome(path.read_text(encoding="utf-8"), "/" if name == "404.html" else "")
    return out


def main() -> int:
    stale = []
    for path, text in wanted_files().items():
        if not path.exists() or path.read_text(encoding="utf-8") != text:
            stale.append(path)
            if "--check" not in sys.argv:
                path.write_text(text, encoding="utf-8")
                print(f"Wrote {path.relative_to(REPO)}")
    if "--check" in sys.argv:
        if stale:
            print("Out of date: " + ", ".join(str(p.relative_to(REPO)) for p in stale) + ". Run: python3 site/build_guide.py")
            return 1
        print("Website is up to date with info.txt and config.yml.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
