#!/usr/bin/env python3
"""Applies the Veto SMP plugin settings to a server's generated config files.

    python3 infra/setup/configure.py ~/vetosmp            # change the files
    python3 infra/setup/configure.py ~/vetosmp --check    # only show what would change
    python3 infra/setup/configure.py ~/vetosmp --hub=vault   # use the Frost Vault as the hub (--hub=square goes back)

Run it with the server STOPPED, after the plugins have started once and written their default configs.
Safe to run again. It edits values in place, so every comment in the plugin's own file stays.

It never adds a key that isn't in the file: plugins rename settings between versions, and an invented
key would silently do nothing. A key it can't find is listed at the end so you can set it by hand
(infra/server/plugin-settings.md explains each one). Before the first change to a file it keeps a
copy next to it as <name>.veto-backup.
"""
from __future__ import annotations

import re
import shutil
import sys
from dataclasses import dataclass, field
from pathlib import Path

# ----------------------------------------------------------------------------- settings
# Passwords AuthMe refuses (the most leaked ones, plus the server's own name).
UNSAFE_PASSWORDS = [
    "123456", "12345678", "123456789", "1234567890", "password", "password1", "qwerty", "qwerty123",
    "11111111", "00000000", "abc12345", "iloveyou", "minecraft", "minecraft1", "vetosmp", "veto1234",
    "letmein1", "asdfghjk", "12341234", "11223344",
]

# file -> list of (paths to try, value). The first path that exists in the file wins.
# Keep this in sync with infra/server/plugin-settings.md.
SETTINGS: dict[str, list[tuple[list[str], object]]] = {
    "bukkit.yml": [
        # The End world exists from day one; VetoCore keeps the portal locked until /endgate open.
        (["settings.allow-end"], True),
        # Performance (launch night, 30-50 players): slightly fewer natural mobs. Vanilla 70/10.
        (["spawn-limits.monsters"], 55),
        (["spawn-limits.animals"], 8),
    ],
    "commands.yml": [],  # see COMMAND_ALIASES
    # Paper world settings (Purpur reads them too). Standard SMP tuning plus anti-xray.
    "config/paper-world-defaults.yml": [
        # Anti-xray: hides ores from x-ray packs and clients. Engine 1 is the cheap one. Vulcan doesn't do x-ray.
        (["anticheat.anti-xray.enabled"], True),
        (["anticheat.anti-xray.engine-mode"], 1),
        (["environment.optimize-explosions"], True),
        # Faster, lag-free redstone that behaves like vanilla for almost every build.
        (["misc.redstone-implementation"], "ALTERNATE_CURRENT"),
        # Mob farms with 100 cows in one block stop costing the whole server.
        (["collisions.max-entity-collisions"], 2),
        (["chunks.max-auto-save-chunks-per-tick"], 8),
        (["entities.behavior.disable-chest-cat-detection"], True),
    ],
    # /restart (and Spigot's restart-on-crash) runs this script after the server stops. The default,
    # ./start.sh, would start a second server beside the one systemd runs. Ours does nothing:
    # vetosmp.service has Restart=always, so systemd starts the server again by itself.
    "spigot.yml": [
        (["settings.restart-script"], "./restart.sh"),
        # Items and XP orbs on the ground merge from a bit further away (fewer entities). Vanilla-ish 2.5/3.
        (["world-settings.default.merge-radius.item"], 3.5),
        (["world-settings.default.merge-radius.exp"], 4.0),
    ],
    "plugins/Essentials/config.yml": [
        (["sethome-multiple.default"], 3),
        (["tpa-accept-cancellation"], 120),
        (["teleport-cooldown"], 30),
        (["teleport-delay"], 3),
        (["spawn-on-join"], False),
        (["newbies.spawnpoint"], "default"),
        # /rules comes from Skript now (infra/skript/veto/rules.sk)
        (["disabled-commands"], ["rules"]),
        (["newbies.kit"], "starter"),
        (["starting-balance"], 100),
        # Helpers mute for 24 h at most (docs/staff-rules/helper.md). Trial Mods and up have mute.unlimited.
        (["max-mute-time"], 86400),
        (["currency-symbol"], "$"),
    ],
    # Login security (lesson: learn/19-secure-login-and-admin.md). Cracked accounts type a password;
    # premium accounts are auto-logged in by FastLogin (below) after a real Mojang check.
    "plugins/AuthMe/config.yml": [
        # Passwords: BCRYPT (slow on purpose, salted). Old SHA256 hashes still work once and are
        # upgraded to BCRYPT the next time that player logs in.
        (["settings.security.passwordHash"], "BCRYPT"),
        (["settings.security.legacyHashes"], ["SHA256"]),
        (["ExternalBoardOptions.bCryptLog2Round"], 12),
        (["settings.security.minPasswordLength"], 8),
        (["settings.security.passwordMaxLength"], 64),
        (["settings.security.unsafePasswords"], UNSAFE_PASSWORDS),
        # Sessions: skip the password if you rejoin from the same IP within 60 minutes.
        (["settings.sessions.enabled"], True),
        (["settings.sessions.timeout"], 60),
        # Before login: can't move, chat, run commands (except /login /register), see your
        # inventory or the tab list, and you're blind. 60 s to log in or you're kicked.
        (["settings.restrictions.allowChat"], False),
        (["settings.restrictions.allowMovement"], False),
        (["settings.restrictions.ProtectInventoryBeforeLogIn"], True),
        (["settings.applyBlindEffect"], True),
        (["settings.restrictions.timeout"], 60),
        # One person, one login: wrong password = kick, same name can't log in twice, name rules.
        (["settings.restrictions.kickOnWrongPassword"], True),
        (["settings.restrictions.ForceSingleSession"], True),
        (["settings.restrictions.allowedNicknameCharacters"], "[a-zA-Z0-9_]*"),
        (["settings.restrictions.maxNicknameLength"], 16),
        # Alt and bot limits per IP (VetoCore anti-VPN + alt alerts do the rest).
        (["settings.restrictions.maxRegPerIp"], 2),
        (["settings.restrictions.maxLoginPerIp"], 2),
        (["settings.restrictions.maxJoinPerIp"], 3),
        # Brute force: captcha after 3 wrong tries, 1 hour IP tempban after 5.
        (["Security.captcha.useCaptcha"], True),
        (["Security.captcha.maxLoginTry"], 3),
        (["Security.captcha.captchaLength"], 5),
        (["Security.captcha.requireForRegistration"], True),
        (["Security.tempban.enableTempban"], True),
        (["Security.tempban.maxLoginTries"], 5),
        (["Security.tempban.tempbanLength"], 60),
    ],
    # Premium auto-login. FastLogin asks Mojang "does this player really own this account?" during
    # the join (the same check an online-mode server does). Only a yes skips the password.
    "plugins/FastLogin/config.yml": [
        # A brand-new name that belongs to a paid account is locked to that paid account, so a
        # cracked player can't sign up as "Dream" and get in.
        (["autoRegister"], True),
        (["respectIpLimit"], True),
        # No "failed the premium check, let them in as cracked on try two": that would undo the lock.
        (["secondAttemptCracked"], False),
        # Keep offline UUIDs for everyone, so nobody's homes, claims or stats get lost.
        (["premiumUuid"], False),
        (["nameChangeCheck"], True),
        (["autoLogin"], True),
        (["anti-bot.enabled"], True),
    ],
    "plugins/GriefPreventionData/config.yml": [
        (["GriefPrevention.Claims.InitialBlocks"], 200),
        (["GriefPrevention.Claims.BlocksAccruedPerHour", "GriefPrevention.Claims.Blocks Accrued Per Hour.Default", "GriefPrevention.Claims.Claim Blocks Accrued Per Hour.Default"], 100),
        (["GriefPrevention.Claims.MaxAccruedBlocks", "GriefPrevention.Claims.Max Accrued Claim Blocks.Default"], 20000),
        (["GriefPrevention.Claims.AbandonReturnRatio"], 1.0),
        (["GriefPrevention.PvP.ProtectPlayersInLandClaims.PlayerOwnedClaims"], True),
        # GriefPrevention makes everyone wait 60 s between two joins. A crash or a failed pack download would lock a new
        # player out for a minute. AuthMe and VetoCore already stop join spam.
        (["GriefPrevention.Spam.LoginCooldownSeconds"], 5),
        # Money sink: /buyclaimblocks costs $2 a block. Selling blocks back is off, so it can't be farmed.
        (["GriefPrevention.Economy.ClaimBlocksPurchaseCost"], 2.0),
        (["GriefPrevention.Economy.ClaimBlocksSellValue"], 0.0),
    ],
    "plugins/QuickShop-Hikari/config.yml": [
        (["shop.cost"], 50),
        (["limits.use"], True),
        (["limits.default"], 10),
    ],
}

# LuckPerms: show the rank prefix AND the player's own prefix (a /cosmetics name colour), and their
# own suffix (a /cosmetics chat tag) before the group one (the Founder badge). No spacer between them,
# so a colour code in the own prefix colours the name.
SETTINGS["plugins/LuckPerms/config.yml"] = [
    (["meta-formatting.prefix.format"], ["highest_inherited", "highest_own"]),
    (["meta-formatting.prefix.middle-spacer"], ""),
    (["meta-formatting.suffix.format"], ["highest_own", "highest_inherited"]),
    (["meta-formatting.suffix.middle-spacer"], ""),
]

# Vulcan (paid anti-cheat, dropped in by hand). Checks live in config.yml too. "*.key" = that key
# everywhere in the file (every check). Alerts and punishments go through VetoCore (/vetoac) to the
# Discord bot, which posts branded embeds in #anticheat. Vulcan's own webhook stays off.
# Whether a punishment really bans is VetoCore's anticheat.punish (alert-only at launch).
SETTINGS["plugins/Vulcan/config.yml"] = [
    (["alerts.custom-commands"], ["vetoac alert %player% %check% %type% %vl% %max-vl%"]),
    (["*.punishment-commands"], ["vetoac punish %player% %check% %type% %vl%"]),
    (["*.broadcast-punishment"], False),
    (["discord-webhook.alerts.enabled"], False),
    (["discord-webhook.punishments.enabled"], False),
    (["client-brand-alerts.enabled"], True),
    (["violation-reset.enabled"], True),
]

# GSit (sit/lay/crawl). Stand up when hit, so nobody can sit to dodge a fight. No sitting on the hub
# NPCs. Lying in bed-less spots still counts toward skipping the night (lay-night-skip).
SETTINGS["plugins/GSit/config.yml"] = [
    (["Options.check-for-update"], False),
    (["Options.get-up-damage"], True),
    (["Options.PlayerSit.allow-sit-npc"], False),
    (["Options.PlayerSit.max-stack"], 3),
    (["Options.CommandBlacklist"], ["skin", "nick", "tpa", "tpahere", "home", "spawn", "warp"]),
]

# The login streak pays its money itself; the second command only plays the bells (infra/skript/veto/welcome.sk).
SETTINGS["plugins/VetoCore/config.yml"] = [
    (["quests.streak.commands"], ["essentials:eco give %player% %amount%", "vetostreak %player% %amount%"]),
]

# AxGraves: a grave keeps your items 15 min, only you (and staff) can open it, then it spills them.
# Max 3 graves each so a death loop can't litter the world.
SETTINGS["plugins/AxGraves/config.yml"] = [
    (["despawn-time-seconds"], 900),
    (["interact-only-own"], True),
    (["instant-pickup-only-own"], True),
    (["grave-limit"], 3),
    (["update-notifier.on-join"], False),
]

# AxTrade: no trading between two accounts on the same IP (alts on a cracked server).
SETTINGS["plugins/AxTrade/config.yml"] = [
    (["disallow-same-ip-trade"], True),
    (["trade-max-distance"], 10),
    (["update-notifier.on-join"], False),
]

# AxInventoryRestore: the Pi runs off an SD card, so fewer writes: no backup on every chest close,
# autosave every 10 min, keep 7 days, small DB pool.
SETTINGS["plugins/AxInventoryRestore/config.yml"] = [
    (["cleanup-after-days"], 7),
    (["automatic-backup.seconds"], 600),
    (["enabled-backups.container-close"], False),
    (["database.pool.maximum-pool-size"], 2),
    (["database.pool.minimum-idle"], 1),
    (["update-notifier.on-join"], False),
]

# ArmorStandEditor: no giant or tiny stands, no update pings.
SETTINGS["plugins/ArmorStandEditor/config.yml"] = [
    (["maxScaleValue"], 2),
    (["minScaleValue"], 0.5),
    (["runTheUpdateChecker"], False),
]

# Chunky: carry on with the overnight pregen after a restart instead of dropping it.
SETTINGS["plugins/Chunky/config.yml"] = [
    (["continue-on-restart"], True),
]

# Essentials starter kit (kits.yml). Added only if there's no "starter" kit yet.
STARTER_KIT = """  starter:
    delay: -1
    items:
      - stone_sword 1
      - stone_pickaxe 1
      - stone_axe 1
      - bread 16
      - golden_shovel 1 name:&bClaim_Shovel lore:Right-click_two_corners_to_claim_land
"""

# Essentials files that are fully ours, so they're copied in, not edited:
# worth.yml = /sell prices, motd.txt = join message, info.txt = /info guide. (/rules is a Skript script.)
ESSENTIALS_FILES_DIR = Path(__file__).resolve().parent.parent / "server" / "essentials"
ESSENTIALS_FILES = ["worth.yml", "motd.txt", "info.txt"]

# Skript scripts, copied to plugins/Skript/scripts/veto/ when Skript is installed.
SKRIPT_DIR = Path(__file__).resolve().parent.parent / "skript" / "veto"
# NPCs, holograms, leaderboards and warps for the spawn hub, written by the spawn generator.
# Copied to plugins/VetoCore/ and run in game with /vetosetup hub.
HUB_COMMANDS = Path(__file__).resolve().parent.parent.parent / "spawn" / "hub-commands.txt"
# VetoCore display entities (leaderboards, notice board): /showcase reload after copying.
SHOWCASE = Path(__file__).resolve().parent.parent.parent / "spawn" / "showcase.yml"
# The hubs you can pick with --hub=<name>: the files each uses, and its VetoCore settings. The choice is remembered
# in VetoCore's config (setup.hub-file), so later runs without --hub keep it.
HUBS: dict[str, dict] = {
    "square": {"commands": "hub-commands.txt", "showcase": "showcase.yml", "plaza-offset": -30, "tree-twinkle": True, "music-radius": 110,
               "snowball-fights": True, "welcome.name": "Mayor's Square"},
    "vault": {"commands": "hub-commands-vault.txt", "showcase": "showcase-vault.yml", "plaza-offset": -58, "tree-twinkle": False,
              "music-radius": 180, "snowball-fights": False, "welcome.name": "The Frost Vault", "houses": "vault-homes.yml"},
}
# The ranks and their permissions: /vetosetup ranks runs this file.
RANKS = Path(__file__).resolve().parent.parent / "server" / "luckperms-setup.txt"
# Hub settings that VetoCore got in 0.24. An older VetoCore has neither the setting nor the feature, so there's nothing to set.
HUB_KEYS_SINCE_0_24 = ("snowball-fights", "welcome.name")
PATCHES = Path(__file__).resolve().parent.parent.parent / "spawn" / "patches"
# Commands CoreProtect must not save (logins: they contain passwords).
COREPROTECT_BLACKLIST = Path(__file__).resolve().parent.parent / "server" / "coreprotect" / "blacklist.txt"
# The resource-pack scoreboard and tab list: these top-level sections replace TAB's own.
TAB_LAYOUT = Path(__file__).resolve().parent.parent / "server" / "tab" / "veto-hud.yml"
TAB_SECTIONS = ("header-footer", "scoreboard")

# ----------------------------------------------------------------------------- yaml line editor
KEY_LINE = re.compile(r"""^(?P<indent>\s*)(?P<key>"[^"]*"|'[^']*'|[^\s#'"-][^:#]*?)\s*:(?P<sep>\s*)(?P<rest>.*)$""")


def format_value(value: object) -> str:
    if isinstance(value, list):
        return "[" + ", ".join(format_value(v) for v in value) + "]"
    if isinstance(value, bool):
        return "true" if value else "false"
    if isinstance(value, (int, float)):
        return str(value)
    text = str(value).replace("'", "''")
    return f"'{text}'"


def split_comment(rest: str) -> tuple[str, str]:
    """Splits "3 # homes" into ("3", " # homes"), ignoring # inside quotes."""
    quote = None
    for i, ch in enumerate(rest):
        if quote:
            if ch == quote:
                quote = None
        elif ch in "'\"":
            quote = ch
        elif ch == "#" and (i == 0 or rest[i - 1] in " \t"):
            return rest[:i].rstrip(), " " + rest[i:]
    return rest.rstrip(), ""


def key_paths(lines: list[str]) -> dict[str, int]:
    """Maps dotted key path -> line number, for every 'key: value' line."""
    stack: list[tuple[int, str]] = []
    found: dict[str, int] = {}
    for number, line in enumerate(lines):
        stripped = line.strip()
        if not stripped or stripped.startswith("#") or stripped.startswith("- "):
            continue
        match = KEY_LINE.match(line.rstrip("\n"))
        if not match:
            continue
        indent = len(match["indent"].expandtabs(2))
        key = match["key"].strip()
        if key[:1] in "'\"":
            key = key[1:-1]
        while stack and stack[-1][0] >= indent:
            stack.pop()
        path = ".".join([k for _, k in stack] + [key])
        found.setdefault(path, number)
        stack.append((indent, key))
    return found


@dataclass
class Result:
    changed: list[str] = field(default_factory=list)
    missing: list[str] = field(default_factory=list)


def apply(text: str, settings: list[tuple[list[str], object]], result: Result, label: str) -> str:
    lines = text.splitlines(keepends=True)
    for candidates, value in settings:
        if candidates[0].startswith("*."):
            key = candidates[0][2:]
            hits = 0
            # Bottom to top, so replacing a block list doesn't shift lines we haven't reached yet.
            for path, number in sorted(key_paths(lines).items(), key=lambda kv: -kv[1]):
                if path == key or path.endswith("." + key):
                    hits += 1
                    lines = set_value(lines, number, path, value, result, label)
            if hits == 0:
                result.missing.append(f"{label}: no '{key}' keys found")
            continue
        paths = key_paths(lines)
        path = next((p for p in candidates if p in paths), None)
        if path is None:
            result.missing.append(f"{label}: {candidates[0]} = {format_value(value)}")
            continue
        lines = set_value(lines, paths[path], path, value, result, label)
    return "".join(lines)


def set_value(lines: list[str], number: int, path: str, value: object, result: Result, label: str) -> list[str]:
    line = lines[number]
    newline = "\n" if line.endswith("\n") else ""
    match = KEY_LINE.match(line.rstrip("\n"))
    current, comment = split_comment(match["rest"])
    wanted = format_value(value)
    end = number + 1
    if current == "" and isinstance(value, list):
        # A block list ("key:" then "- item" lines): swap the whole thing for a one-line list.
        indent = len(match["indent"].expandtabs(2))
        while end < len(lines):
            nxt = lines[end]
            stripped = nxt.strip()
            if stripped == "" or (stripped.startswith("- ") or stripped == "-") and len(nxt) - len(nxt.lstrip()) >= indent:
                end += 1
                continue
            break
        while end > number + 1 and lines[end - 1].strip() == "":
            end -= 1  # keep blank lines after the list
        if end == number + 1:
            # Nothing under the key: an empty list, unless the next setting is indented deeper (then it's a section).
            after = next((l for l in lines[end:] if l.strip() and not l.lstrip().startswith("#")), "")
            if len(after) - len(after.lstrip()) > indent:
                result.missing.append(f"{label}: {path} is a section, not a list. Set it by hand.")
                return lines
        current = " | ".join(l.strip()[2:] for l in lines[number + 1:end])
    elif current == "" or current.startswith(("|", ">")):
        result.missing.append(f"{label}: {path} is a section, not a value. Set it by hand.")
        return lines
    if normalise(current) == normalise(wanted):
        return lines
    new = f"{match['indent']}{match['key']}:{match['sep'] or ' '}{wanted}{comment}{newline}"
    result.changed.append(f"{label}: {path}: {current} -> {wanted}")
    return lines[:number] + [new] + lines[end:]


def normalise(value: str) -> str:
    value = value.strip()
    if len(value) >= 2 and value[0] == value[-1] and value[0] in "'\"":
        value = value[1:-1]
    return value.lower()


# Homes for the playtime ranks (LuckPerms gives essentials.sethome.multiple.<name>, see luckperms-setup.txt).
HOME_TIERS = {"explorer": 5, "veteran": 6, "legend": 8}
# Paid extra homes: VetoCore /buyhome gives essentials.sethome.multiple.vh<total> (homes/HomeRules.java).
EXTRA_HOME_TIERS = {f"vh{n}": n for n in range(1, 21)}


# WorldEdit has its own /info (a builder tool) and wins the name, so players typing /info got "no permission".
COMMAND_ALIASES = {"info": ["essentials:info $1-"]}


def ensure_children(text: str, section: str, children: dict[str, object], result: Result, label: str) -> str:
    """Adds "name: value" lines under a top-level section when they're missing. Never changes existing ones."""
    lines = text.splitlines(keepends=True)
    paths = key_paths(lines)
    if section not in paths:
        result.missing.append(f"{label}: no '{section}:' section, add {', '.join(children)} by hand")
        return text
    start = paths[section]
    indent = "  "
    for line in lines[start + 1:]:
        if line.strip() and not line.lstrip().startswith("#"):
            indent = line[: len(line) - len(line.lstrip())] or "  "
            break
    added = []
    for name, value in children.items():
        if f"{section}.{name}" in paths:
            continue
        lines.insert(start + 1, f"{indent}{name}: {format_value(value)}\n")
        added.append(name)
    if added:
        result.changed.append(f"{label}: {section}: added {', '.join(reversed(added))}")
    return "".join(lines)


def add_starter_kit(text: str, result: Result) -> str:
    lines = text.splitlines(keepends=True)
    if "kits.starter" in key_paths(lines):
        return text
    for i, line in enumerate(lines):
        if line.rstrip() == "kits:" or line.startswith("kits: "):
            if line.strip() != "kits:":
                break  # "kits: {}" or similar, leave it alone
            lines.insert(i + 1, STARTER_KIT)
            result.changed.append("plugins/Essentials/kits.yml: added the starter kit")
            return "".join(lines)
    result.missing.append("plugins/Essentials/kits.yml: no 'kits:' section, add the starter kit by hand")
    return text


def install_essentials_files(server: Path, check: bool, result: Result) -> None:
    """Puts Veto's sell prices and in-game texts in plugins/Essentials/ once Essentials has made its folder."""
    folder = server / "plugins" / "Essentials"
    if not folder.is_dir():
        return
    for name in ESSENTIALS_FILES:
        source = ESSENTIALS_FILES_DIR / name
        if not source.exists():
            continue
        target = folder / name
        wanted = source.read_text(encoding="utf-8")
        if target.exists() and target.read_text(encoding="utf-8") == wanted:
            continue
        result.changed.append(f"plugins/Essentials/{name}: Veto version")
        if check:
            continue
        backup = target.with_name(name + ".veto-backup")
        if target.exists() and not backup.exists():
            shutil.copy2(target, backup)
        target.write_text(wanted, encoding="utf-8")


def install_coreprotect_blacklist(server: Path, check: bool, result: "Result", source: Path = COREPROTECT_BLACKLIST) -> None:
    """Adds our lines to plugins/CoreProtect/blacklist.txt and keeps any others. Skipped until CoreProtect has run once."""
    folder = server / "plugins" / "CoreProtect"
    if not folder.is_dir():
        return
    target = folder / "blacklist.txt"
    current = target.read_text(encoding="utf-8") if target.exists() else ""
    entry = lambda line: line.split(";", 1)[0].strip().lower()  # noqa: E731
    have = {entry(line) for line in current.splitlines()}
    new = [line for line in source.read_text(encoding="utf-8").splitlines() if entry(line) and entry(line) not in have]
    if not new:
        return
    result.changed.append(f"plugins/CoreProtect/blacklist.txt: {len(new)} login commands no longer saved")
    if not check:
        if current and not current.endswith("\n"):
            current += "\n"
        target.write_text(current + "\n".join(new) + "\n", encoding="utf-8")


def install_skript_scripts(server: Path, check: bool, result: "Result") -> None:
    """Copies our .sk files in. Skipped until Skript has started once (its folder exists)."""
    scripts = server / "plugins" / "Skript" / "scripts"
    if not scripts.is_dir():
        return
    for src in sorted(SKRIPT_DIR.glob("*.sk")):
        dest = scripts / "veto" / src.name
        new = src.read_text(encoding="utf-8")
        if dest.exists() and dest.read_text(encoding="utf-8") == new:
            continue
        result.changed.append(f"plugins/Skript/scripts/veto/{src.name}: {'updated' if dest.exists() else 'added'}")
        if not check:
            dest.parent.mkdir(parents=True, exist_ok=True)
            dest.write_text(new, encoding="utf-8")


# AuthMe runs this once the password is right (or a paid account was logged in), so the welcome title never plays for
# someone who only typed the name. The commands are in infra/skript/veto/welcome.sk.
AUTHME_ON_LOGIN = """onLogin:
  vetowelcome:
    command: 'vetowelcome %p'
    executor: CONSOLE
"""


def install_login_welcome(server: Path, check: bool, result: "Result") -> None:
    """Hooks /vetowelcome into plugins/AuthMe/commands.yml. Leaves the file alone if someone added their own onLogin."""
    label = "plugins/AuthMe/commands.yml"
    target = server / label
    if not target.exists():
        return
    before = target.read_text(encoding="utf-8")
    if re.search(r"^\s+command:.*\bvetowelcome\b", before, re.M):
        return
    after, hits = re.subn(r"^onLogin:[ ]*\{\}[ ]*\n?", lambda _: AUTHME_ON_LOGIN, before, count=1, flags=re.M)
    if not hits:
        result.missing.append(f"{label}: onLogin already has commands. Add 'vetowelcome %p' (executor CONSOLE) by hand")
        return
    result.changed.append(f"{label}: onLogin runs vetowelcome")
    if check:
        return
    backup = target.with_name("commands.yml.veto-backup")
    if not backup.exists():
        shutil.copy2(target, backup)
    target.write_text(after, encoding="utf-8")


def install_hub_commands(server: Path, check: bool, result: "Result", source: Path = HUB_COMMANDS,
                         name: str = "hub-commands.txt") -> None:
    """Copies a spawn generator file (hub-commands.txt for /vetosetup hub, showcase.yml for /showcase reload)
    into plugins/VetoCore. Skipped until VetoCore has run once."""
    folder = server / "plugins" / "VetoCore"
    if not folder.is_dir() or not source.exists():
        return
    dest = folder / name
    new = source.read_text(encoding="utf-8")
    if dest.exists() and dest.read_text(encoding="utf-8") == new:
        return
    result.changed.append(f"plugins/VetoCore/{name}: {'updated' if dest.exists() else 'added'}")
    if not check:
        dest.write_text(new, encoding="utf-8")


def install_houses(server: Path, check: bool, result: "Result", name: str | None, folder: Path = HUB_COMMANDS.parent) -> None:
    """The rentable houses of this hub, as plugins/VetoCore/houses.yml. A hub without houses takes the file away:
    positions from another hub would make regions in the wrong place."""
    dest = server / "plugins" / "VetoCore" / "houses.yml"
    if name:
        install_hub_commands(server, check, result, folder / name, "houses.yml")
    elif dest.exists():
        result.changed.append("plugins/VetoCore/houses.yml: removed (this hub has no houses)")
        if not check:
            dest.unlink()


def choose_hub(server: Path, check: bool, result: "Result", wanted: str | None) -> str:
    """Switches VetoCore's config to another hub (wanted), or finds out which one this server uses (None)."""
    label = "plugins/VetoCore/config.yml"
    file = server / label
    text = file.read_text(encoding="utf-8") if file.exists() else ""
    if wanted is None:
        return next((name for name, hub in HUBS.items() if re.search(rf"^\s+hub-file:\s*['\"]?{re.escape(hub['commands'])}\b", text, re.M)), "square")
    hub = HUBS[wanted]
    known = key_paths(text.splitlines(keepends=True))
    keys = [k for k in hub if k not in ("commands", "showcase", "houses") and (k not in HUB_KEYS_SINCE_0_24 or f"hub.{k}" in known)]
    after = apply(text, [(["setup.hub-file"], hub["commands"])]
                  + [([f"hub.{key}"], hub[key]) for key in keys], result, label)
    if after != text and not check:
        backup = file.with_name(file.name + ".veto-backup")
        if not backup.exists():
            shutil.copy2(file, backup)
        file.write_text(after, encoding="utf-8")
    return wanted


def install_patches(server: Path, check: bool, result: "Result", source: Path = PATCHES) -> None:
    """Copies the hub patch schematics into plugins/VetoCore/patches for /vetosetup patch. Skipped until VetoCore
    has run once."""
    folder = server / "plugins" / "VetoCore"
    if not folder.is_dir() or not source.is_dir():
        return
    dest_dir = folder / "patches"
    for src in sorted(source.glob("*.schem")):
        dest = dest_dir / src.name
        data = src.read_bytes()
        if dest.exists() and dest.read_bytes() == data:
            continue
        result.changed.append(f"plugins/VetoCore/patches/{src.name}: {'updated' if dest.exists() else 'added'}")
        if not check:
            dest_dir.mkdir(exist_ok=True)
            dest.write_bytes(data)


SKINS = Path(__file__).resolve().parent.parent.parent / "spawn" / "skins"


def install_npc_skins(server: Path, check: bool, result: "Result", source: Path = SKINS) -> None:
    """Copies the NPC skin pictures (spawn/skins/*_v*.png) into plugins/FancyNpcs/skins, where `npc skin <npc>
    <file>.png` reads them. Skipped until FancyNpcs has run once."""
    folder = server / "plugins" / "FancyNpcs"
    if not folder.is_dir() or not source.is_dir():
        return
    dest_dir = folder / "skins"
    for src in sorted(source.glob("*_v[0-9]*.png")):
        dest = dest_dir / src.name
        data = src.read_bytes()
        if dest.exists() and dest.read_bytes() == data:
            continue
        result.changed.append(f"plugins/FancyNpcs/skins/{src.name}: {'updated' if dest.exists() else 'added'}")
        if not check:
            dest_dir.mkdir(exist_ok=True)
            dest.write_bytes(data)


def top_level_blocks(text: str) -> dict[str, tuple[int, int]]:
    """Top-level YAML keys -> (first line, line after the block). Comment lines between blocks go with the next key."""
    lines = text.splitlines(keepends=True)
    starts = [(i, m.group(1)) for i, line in enumerate(lines) if (m := re.match(r"^([A-Za-z0-9_-]+):", line))]
    blocks = {}
    for n, (i, key) in enumerate(starts):
        end = starts[n + 1][0] if n + 1 < len(starts) else len(lines)
        while end > i + 1 and (lines[end - 1].startswith("#") or not lines[end - 1].strip()):
            end -= 1  # leave the next section's leading comments and blank lines alone
        blocks[key] = (i, end)
    return blocks


def replace_tab_sections(current: str, layout: str) -> str:
    """Puts our header-footer and scoreboard sections in place of TAB's, keeping everything else."""
    ours_lines = layout.splitlines(keepends=True)
    ours = top_level_blocks(layout)
    out = current
    for key in TAB_SECTIONS:
        a, b = ours[key]
        block = "".join(ours_lines[a:b]).rstrip("\n") + "\n"
        lines = out.splitlines(keepends=True)
        where = top_level_blocks(out).get(key)
        if where is None:
            out = out.rstrip("\n") + "\n\n" + block
        else:
            out = "".join(lines[:where[0]]) + block + "".join(lines[where[1]:])
    return out


def install_tab_layout(server: Path, check: bool, result: "Result", source: Path = TAB_LAYOUT) -> None:
    """Applies infra/server/tab/veto-hud.yml to plugins/TAB/config.yml. Skipped until TAB has run once."""
    target = server / "plugins" / "TAB" / "config.yml"
    if not target.exists() or not source.exists():
        return
    before = target.read_text(encoding="utf-8")
    after = replace_tab_sections(before, source.read_text(encoding="utf-8"))
    if after == before:
        return
    result.changed.append("plugins/TAB/config.yml: Veto scoreboard + tab list")
    if check:
        return
    backup = target.with_name("config.yml.veto-backup")
    if not backup.exists():
        shutil.copy2(target, backup)
    target.write_text(after, encoding="utf-8")


def main(argv: list[str]) -> int:
    args = [a for a in argv if not a.startswith("--")]
    check = "--check" in argv
    hub = next((a.split("=", 1)[1] for a in argv if a.startswith("--hub=")), None)
    if len(args) != 1 or (hub is not None and hub not in HUBS):
        print(__doc__)
        return 2
    server = Path(args[0]).expanduser()
    if not (server / "server.properties").exists():
        print(f"{server} doesn't look like the server folder (no server.properties).")
        return 2
    if not check and (server / "world" / "session.lock").exists() and _server_running(server):
        print("The server looks like it's running. Stop it first: sudo systemctl stop vetosmp")
        return 1

    result = Result()
    skipped = []
    jobs = list(SETTINGS.items()) + [("plugins/Essentials/kits.yml", None)]
    for relative, settings in jobs:
        file = server / relative
        if not file.exists():
            skipped.append(relative)
            continue
        before = file.read_text(encoding="utf-8")
        after = add_starter_kit(before, result) if settings is None else apply(before, settings, result, relative)
        if relative == "plugins/Essentials/config.yml":
            after = ensure_children(after, "sethome-multiple", HOME_TIERS, result, relative)
            after = ensure_children(after, "sethome-multiple", EXTRA_HOME_TIERS, result, relative)
        if relative == "commands.yml":
            after = ensure_children(after, "aliases", COMMAND_ALIASES, result, relative)
        if after != before and not check:
            backup = file.with_name(file.name + ".veto-backup")
            if not backup.exists():
                shutil.copy2(file, backup)
            file.write_text(after, encoding="utf-8")

    install_essentials_files(server, check, result)
    install_coreprotect_blacklist(server, check, result)
    install_skript_scripts(server, check, result)
    install_login_welcome(server, check, result)
    hub = choose_hub(server, check, result, hub)
    for name in (h["commands"] for h in HUBS.values()):
        install_hub_commands(server, check, result, HUB_COMMANDS.parent / name, name)
    install_hub_commands(server, check, result, HUB_COMMANDS.parent / HUBS[hub]["showcase"], "showcase.yml")
    install_houses(server, check, result, HUBS[hub].get("houses"))
    install_hub_commands(server, check, result, RANKS, "ranks.txt")
    install_patches(server, check, result)
    install_npc_skins(server, check, result)
    install_tab_layout(server, check, result)

    print(("Would change:" if check else "Changed:") if result.changed else "Nothing to change.")
    for line in result.changed:
        print(f"  {line}")
    if skipped:
        print("\nNot found (plugin not installed, or the server hasn't started with it yet):")
        for line in skipped:
            print(f"  {line}")
    if result.missing:
        print("\nSet these by hand (key not in this plugin version, see infra/server/plugin-settings.md):")
        for line in result.missing:
            print(f"  {line}")
    if result.changed and not check:
        print("\nStart the server again for the changes to apply.")
    return 0


def _server_running(server: Path) -> bool:
    """Best guess: a java process whose working folder is the server folder."""
    proc = Path("/proc")
    if not proc.exists():
        return False
    target = server.resolve()
    for pid in proc.iterdir():
        if not pid.name.isdigit():
            continue
        try:
            if (pid / "cwd").resolve() == target and b"java" in (pid / "cmdline").read_bytes():
                return True
        except OSError:
            continue
    return False


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
