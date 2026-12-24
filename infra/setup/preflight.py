#!/usr/bin/env python3
"""Launch preflight: reads a Veto SMP server folder and says what's not ready. Changes nothing.

    python3 infra/setup/preflight.py ~/vetosmp            # before beta: whitelist ON is fine
    python3 infra/setup/preflight.py ~/vetosmp --launch   # launch morning: whitelist must be OFF

Each line is OK, WARN (works, but look at it) or FAIL (fix before players join).
Exit code 1 if anything FAILs, so a script or a person can't miss it.
Safe to run while the server is running.
"""
from __future__ import annotations

import json
import os
import re
import shutil
import socket
import subprocess
import sys
import time
from dataclasses import dataclass, field
from datetime import date, datetime, timedelta
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
from configure import key_paths, split_comment  # noqa: E402

# Keep in step with site/config.js (launchAt) and docs/launch-checklist.md.
LAUNCH = datetime.fromisoformat("2027-01-01T18:00:00+03:00")
SERVER_ADDRESS = "play.vetosmp.net"

# Plugin jars that must be there: (what it is, regex for the jar file name, case-insensitive).
REQUIRED_PLUGINS = [
    ("VetoCore", r"^VetoCore.*\.jar$"),
    ("LuckPerms", r"^LuckPerms.*\.jar$"),
    ("Vault (VaultUnlocked)", r"^Vault.*\.jar$"),
    ("EssentialsX", r"^EssentialsX-[0-9].*\.jar$|^EssentialsX\.jar$"),
    ("AuthMe (passwords for cracked accounts)", r"^AuthMe.*\.jar$"),
    ("FastLogin (premium auto-login)", r"^FastLogin.*\.jar$"),
    ("GriefPrevention (claims)", r"^GriefPrevention.*\.jar$"),
    ("WorldEdit", r"^worldedit.*\.jar$"),
    ("WorldGuard (spawn protection)", r"^worldguard.*\.jar$"),
    ("CoreProtect (rollbacks)", r"^CoreProtect.*\.jar$"),
    ("Vulcan (anti-cheat)", r"^Vulcan.*\.jar$"),
    ("packetevents (Vulcan needs it)", r"^packetevents.*\.jar$"),
    ("TAB", r"^TAB.*\.jar$"),
    ("PlaceholderAPI", r"^PlaceholderAPI.*\.jar$"),
    ("ViaVersion", r"^ViaVersion.*\.jar$"),
    ("QuickShop (player shops)", r"^QuickShop.*\.jar$"),
]
OPTIONAL_PLUGINS = [
    ("NuVotifier (server-list votes)", r"^nuvotifier.*\.jar$"),
    ("Simple Voice Chat", r"^voicechat.*\.jar$"),
    ("Chunky (pregen)", r"^Chunky.*\.jar$"),
    ("spark (lag profiler)", r"^spark.*\.jar$"),
]

OK, WARN, FAIL = "OK", "WARN", "FAIL"


@dataclass
class Report:
    lines: list[tuple[str, str]] = field(default_factory=list)

    def add(self, level: str, text: str) -> None:
        self.lines.append((level, text))

    def count(self, level: str) -> int:
        return sum(1 for lvl, _ in self.lines if lvl == level)


# ----------------------------------------------------------------------------- readers
def read_properties(file: Path) -> dict[str, str]:
    props: dict[str, str] = {}
    if not file.exists():
        return props
    for line in file.read_text(encoding="utf-8", errors="replace").splitlines():
        line = line.strip()
        if not line or line.startswith("#") or "=" not in line:
            continue
        key, value = line.split("=", 1)
        props[key.strip()] = value.strip()
    return props


def read_yaml_scalars(file: Path) -> dict[str, str]:
    """Dotted path -> scalar value (quotes stripped). Good enough for the keys we check."""
    if not file.exists():
        return {}
    lines = file.read_text(encoding="utf-8", errors="replace").splitlines()
    out: dict[str, str] = {}
    for path, number in key_paths(lines).items():
        rest = lines[number].split(":", 1)[1] if ":" in lines[number] else ""
        value, _ = split_comment(rest.strip())
        if len(value) >= 2 and value[0] == value[-1] and value[0] in "'\"":
            value = value[1:-1]
        out[path] = value
    return out


def parse_when(text: str) -> datetime | None:
    try:
        when = datetime.fromisoformat(text)
    except ValueError:
        try:
            d = date.fromisoformat(text)
        except ValueError:
            return None
        when = datetime(d.year, d.month, d.day, 23, 59, tzinfo=LAUNCH.tzinfo)
    return when if when.tzinfo else when.replace(tzinfo=LAUNCH.tzinfo)


# ----------------------------------------------------------------------------- checks
def check_properties(server: Path, launch: bool, r: Report, repo: Path) -> None:
    props = read_properties(server / "server.properties")
    if not props:
        r.add(FAIL, "server.properties missing")
        return
    plugins = plugin_names(server)
    if props.get("online-mode", "true") == "false":
        has_auth = any(re.match(r"^AuthMe.*\.jar$", p, re.I) for p in plugins)
        r.add(OK if has_auth else FAIL, "online-mode=false (cracked allowed)"
              + ("" if has_auth else ": AuthMe is NOT installed, anyone can join as anyone"))
    else:
        r.add(OK, "online-mode=true (premium only)")

    whitelist_on = props.get("white-list") == "true"
    if launch:
        r.add(FAIL if whitelist_on else OK, "whitelist " + ("is still ON: run 'whitelist off' and set white-list=false, "
              "enforce-whitelist=false" if whitelist_on else "off (public)"))
    else:
        r.add(OK if whitelist_on else WARN, "whitelist " + ("on (beta)" if whitelist_on else
              "OFF before launch: anyone can join. Fine only if you mean it"))

    if props.get("enable-rcon") == "true":
        r.add(WARN, "RCON is on. It listens on every interface: keep the port closed in the firewall, or set enable-rcon=false")
    else:
        r.add(OK, "RCON off")

    url, sha = props.get("resource-pack", ""), props.get("resource-pack-sha1", "")
    if not url:
        r.add(WARN, "no resource pack set (the HUD, icons and menus need it)")
    else:
        if not re.fullmatch(r"[0-9a-f]{40}", sha):
            r.add(FAIL, "resource-pack-sha1 is missing or not a SHA-1: players re-download every join, or get the wrong pack")
        else:
            r.add(OK, f"resource pack {url} (sha {sha[:8]})")
            # vetosmp.net serves the zip from the repo, so the SHA here has to be the repo's one.
            built = repo / "site" / "pack" / "VetoSMP.sha1"
            newest = built.read_text(encoding="utf-8").strip() if built.exists() else ""
            if "vetosmp.net" in url and newest and newest != sha:
                r.add(FAIL, f"resource-pack-sha1 {sha[:8]} is not the pack in this repo ({newest[:8]}): the download fails and "
                            "a required pack kicks everyone. git pull, then copy the line from infra/server/server.properties")
        if props.get("require-resource-pack") != "true":
            r.add(WARN, "require-resource-pack is not true (jado wants it required)")
    if props.get("enable-command-block") == "true":
        r.add(WARN, "command blocks are on")
    try:
        if int(props.get("max-players", "20")) < 30:
            r.add(WARN, f"max-players={props.get('max-players')}: low for launch night")
    except ValueError:
        pass


def plugin_names(server: Path) -> list[str]:
    folder = server / "plugins"
    return sorted(p.name for p in folder.glob("*.jar")) if folder.exists() else []


def check_plugins(server: Path, r: Report) -> None:
    names = plugin_names(server)
    if not names:
        r.add(FAIL, "no plugins/*.jar at all")
        return
    for label, pattern in REQUIRED_PLUGINS:
        hits = [n for n in names if re.match(pattern, n, re.I)]
        if not hits:
            r.add(FAIL, f"missing plugin: {label}")
        elif len(hits) > 1:
            r.add(FAIL, f"{label}: {len(hits)} jars ({', '.join(hits)}). Keep one, or the server loads a random one")
    for label, pattern in OPTIONAL_PLUGINS:
        if not any(re.match(pattern, n, re.I) for n in names):
            r.add(WARN, f"not installed: {label}")
    found = sum(1 for _, p in REQUIRED_PLUGINS if any(re.match(p, n, re.I) for n in names))
    r.add(OK, f"{found}/{len(REQUIRED_PLUGINS)} required plugins present")


def check_vetocore(server: Path, launch: bool, r: Report, today: datetime) -> None:
    cfg = read_yaml_scalars(server / "plugins" / "VetoCore" / "config.yml")
    if not cfg:
        r.add(FAIL, "plugins/VetoCore/config.yml missing (start the server once)")
        return
    host = cfg.get("api.host", "")
    if cfg.get("api.enabled", "true") == "true" and host not in ("127.0.0.1", "localhost", "::1"):
        r.add(FAIL, f"VetoCore API listens on {host or 'every interface'}: set api.host: 127.0.0.1")
    if cfg.get("guard.vpn.block") == "true" and not cfg.get("guard.vpn.proxycheck-key"):
        r.add(WARN, "guard.vpn.proxycheck-key empty: only 100 VPN checks a day, after that VPNs get in. Free key (1000 a day): proxycheck.io")
    if not cfg.get("bot.url"):
        r.add(WARN, "bot.url empty: no chat bridge, join/leave or live site updates")

    def date_check(key: str, after: datetime, why: str) -> None:
        when = parse_when(cfg.get(key, ""))
        if when is None:
            r.add(WARN, f"{key} not set or not a date")
        elif when <= after:
            r.add(FAIL, f"{key} = {cfg.get(key)} is not after {after:%d %b %Y}: {why}")
        else:
            r.add(OK, f"{key} = {cfg.get(key)}")

    date_check("founder.until", LAUNCH, "nobody would get the Founder tag")
    date_check("season.end-date", LAUNCH, "/season would say the season is over")
    if cfg.get("invites.race.enabled") == "true":
        date_check("invites.race.end", LAUNCH, "the invite race would be over before anyone can join")
    if launch and cfg.get("votes.enabled") == "true" and cfg.get("votes.sites") == "[]":
        r.add(WARN, "votes.sites is empty: /vote has no links (docs/listings-and-announcements.md)")
    first = parse_when(cfg.get("events.first", ""))
    if first is not None and first.date() < LAUNCH.date():
        r.add(WARN, f"events.first = {cfg.get('events.first')} is before launch ({LAUNCH:%d %b})")
    if cfg.get("anticheat.punish") == "true" and today < LAUNCH + timedelta(days=7):
        r.add(WARN, "anticheat.punish is true in launch week: false flags will ban real players (plan: alert-only first week)")
    if cfg.get("commands.filter") == "false":
        r.add(FAIL, "commands.filter is off: players see and can try every plugin's commands")
    if cfg.get("end.open") == "true":
        r.add(WARN, "The End is open already (plan: opens at an event)")


def check_logins(server: Path, r: Report) -> None:
    ops = server / "ops.json"
    try:
        names = [str(o.get("name", "?")) for o in json.loads(ops.read_text(encoding="utf-8"))] if ops.exists() else []
    except (ValueError, AttributeError):
        names = []
    if names:
        r.add(WARN, f"ops: {', '.join(names)}. Op skips every rank limit: use the LuckPerms owner group, then 'deop'")
    if any(re.match(r"^CoreProtect.*\.jar$", n, re.I) for n in plugin_names(server)):
        blacklist = server / "plugins" / "CoreProtect" / "blacklist.txt"
        lines = blacklist.read_text(encoding="utf-8").splitlines() if blacklist.exists() else []
        hidden = "/login" in {line.split(";", 1)[0].strip().lower() for line in lines}
        r.add(OK if hidden else FAIL, "CoreProtect skips login commands" if hidden else
              "CoreProtect saves /login commands with the passwords in them: run configure.py")


def check_restart(server: Path, r: Report) -> None:
    spigot = read_yaml_scalars(server / "spigot.yml")
    script = spigot.get("settings.restart-script", "./start.sh")
    target = (server / (script or "missing")).resolve()
    if Path(script).name == "start.sh":
        r.add(FAIL, f"spigot.yml restart-script is {script}: /restart would start a SECOND server next to systemd's. "
                    "Run configure.py (sets ./restart.sh)")
    elif not target.exists():
        r.add(WARN, f"spigot.yml restart-script {script} doesn't exist: /restart just stops (systemd Restart=always brings it back)")
    else:
        r.add(OK, f"/restart uses {script}")
    unit = Path("/etc/systemd/system/vetosmp.service")
    if unit.exists():
        text = unit.read_text(encoding="utf-8", errors="replace")
        if re.search(r"^Restart=always", text, re.M):
            r.add(OK, "systemd restarts the server whenever it stops (Restart=always)")
        else:
            r.add(WARN, "vetosmp.service has no Restart=always: after /restart or a clean stop the server stays OFF. "
                        "In /etc/systemd/system/vetosmp.service change Restart= to always, then sudo systemctl daemon-reload")


def check_backups(r: Report, home: Path) -> None:
    try:
        cron = subprocess.run(["crontab", "-l"], capture_output=True, text=True, timeout=10).stdout
    except (OSError, subprocess.SubprocessError):
        cron = ""
    r.add(OK if "backup.sh" in cron else FAIL,
          "nightly backup cron" + ("" if "backup.sh" in cron else " missing (infra/backup/backup.sh header)"))
    if not (home / ".restic-pass").exists():
        r.add(WARN, "~/.restic-pass not found (set RESTIC_PASSWORD_FILE if it lives elsewhere)")
    log = home / "backup.log"
    if log.exists():
        tail = log.read_text(encoding="utf-8", errors="replace")[-4000:]
        if "BACKUP FAILED" in tail.rsplit("Backing up", 1)[-1]:
            r.add(FAIL, "the last backup FAILED: see ~/backup.log")
        else:
            r.add(OK, "last backup run didn't report a failure")
        hours = (time.time() - log.stat().st_mtime) / 3600
        if hours > 26:
            r.add(FAIL, f"no backup for {hours:.0f} hours: the nightly job isn't running")
    if not read_properties(home / ".veto-backup.env").get("OFFSITE_REPOSITORY"):
        r.add(WARN, "no off-site backup copy (OFFSITE_REPOSITORY in ~/.veto-backup.env, see infra/backup/backup.sh)")


def check_address(launch: bool, r: Report) -> None:
    """Does play.vetosmp.net point at this machine? (OVH puts the public IP on the VPS itself, so we can compare.)"""
    bad = FAIL if launch else WARN
    try:
        target = socket.gethostbyname(SERVER_ADDRESS)
    except OSError:
        r.add(bad, f"{SERVER_ADDRESS} doesn't resolve: add the A record in Cloudflare (grey cloud)")
        return
    try:
        with socket.socket(socket.AF_INET, socket.SOCK_DGRAM) as s:
            s.connect(("1.1.1.1", 53))  # UDP: sends nothing, only picks the address we go out with
            mine = s.getsockname()[0]
    except OSError:
        mine = "unknown"
    r.add(OK if target == mine else bad, f"{SERVER_ADDRESS} -> {target}"
          + ("" if target == mine else f", but this machine is {mine}: change the A record in Cloudflare (grey cloud). "
             "Normal on the Pi, wrong on the VPS"))


def check_bot(repo: Path, r: Report) -> None:
    env = read_properties(repo / "bot" / ".env")
    if not env:
        r.add(WARN, "bot/.env not found here (fine if the bot runs on another machine)")
        return
    for key in ("DISCORD_TOKEN", "DISCORD_GUILD_ID", "VETOCORE_TOKEN"):
        if not env.get(key):
            r.add(FAIL, f"bot/.env: {key} is empty")
    if not env.get("SITE_PUSH_TOKEN"):
        r.add(WARN, "bot/.env: SITE_PUSH_TOKEN empty, the website won't show live data")


def check_machine(server: Path, r: Report) -> None:
    free_gb = shutil.disk_usage(server).free / 1e9
    r.add(FAIL if free_gb < 5 else WARN if free_gb < 15 else OK, f"{free_gb:.0f} GB free disk")
    try:
        mem = Path("/proc/meminfo").read_text()
        total_gb = int(re.search(r"MemTotal:\s+(\d+)", mem).group(1)) / 1e6
        r.add(WARN if total_gb < 6 else OK, f"{total_gb:.1f} GB RAM")
    except (OSError, AttributeError):
        pass


# ----------------------------------------------------------------------------- main
def run(server: Path, launch: bool, home: Path, repo: Path, today: datetime | None = None,
        system: bool = True) -> Report:
    r = Report()
    today = today or datetime.now(LAUNCH.tzinfo)
    check_properties(server, launch, r, repo)
    check_plugins(server, r)
    check_vetocore(server, launch, r, today)
    check_logins(server, r)
    check_restart(server, r)
    if system:
        check_backups(r, home)
        check_address(launch, r)
        check_machine(server, r)
    check_bot(repo, r)
    return r


def main(argv: list[str]) -> int:
    args = [a for a in argv if not a.startswith("--")]
    if len(args) != 1:
        print(__doc__)
        return 2
    server = Path(args[0]).expanduser()
    if not (server / "server.properties").exists():
        print(f"{server} doesn't look like the server folder (no server.properties).")
        return 2
    report = run(server, "--launch" in argv, Path(os.path.expanduser("~")), Path(__file__).resolve().parents[2])
    colours = {OK: "\033[32m", WARN: "\033[33m", FAIL: "\033[31m"}
    tty = sys.stdout.isatty()
    for level in (FAIL, WARN, OK):
        for lvl, text in report.lines:
            if lvl == level:
                tag = f"{colours[lvl]}{lvl:4}\033[0m" if tty else f"{lvl:4}"
                print(f"{tag}  {text}")
    print(f"\n{report.count(FAIL)} fail, {report.count(WARN)} warn, {report.count(OK)} ok")
    return 1 if report.count(FAIL) else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
