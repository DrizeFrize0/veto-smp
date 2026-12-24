"""Tests for configure.py. Run: python3 -m unittest infra/setup/test_configure.py"""
import contextlib
import io
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
import configure  # noqa: E402

ESSENTIALS = """# EssentialsX config
# Lots of comments here
teleport-cooldown: 0 # seconds
teleport-delay: 0
sethome-multiple:
  # groups
  default: 1
  vip: 2
newbies:
  announce-format: '&dWelcome {DISPLAYNAME}'
  spawnpoint: none
  kit: ''
currency-symbol: '$'
starting-balance: 0
list:
  - a: 1
"""

GP = """GriefPrevention:
  Claims:
    InitialBlocks: 100
    Blocks Accrued Per Hour:
      Default: 100
    Max Accrued Claim Blocks:
      Default: 80000
    AbandonReturnRatio: 1.0
"""

AUTHME = """settings:
  sessions:
    enabled: false
    timeout: 10
  restrictions:
    allowChat: false
    timeout: 30
    allowedNicknameCharacters: '[a-zA-Z0-9_]*'
    kickOnWrongPassword: false
  security:
    minPasswordLength: 5
    passwordHash: SHA256
    legacyHashes: []
    unsafePasswords:
    - '123456'
    - password
Security:
  tempban:
    enableTempban: false
    maxLoginTries: 10
"""


class ConfigureTest(unittest.TestCase):
    def test_authme_is_hardened(self):
        result = configure.Result()
        out = configure.apply(AUTHME, configure.SETTINGS["plugins/AuthMe/config.yml"], result, "authme")
        self.assertIn("    passwordHash: 'BCRYPT'\n", out)
        self.assertIn("    legacyHashes: ['SHA256']\n", out)
        self.assertIn("    minPasswordLength: 8\n", out)
        self.assertIn("    kickOnWrongPassword: true\n", out)
        self.assertIn("    enableTempban: true\n", out)
        self.assertIn("'minecraft'", out)
        self.assertNotIn("    - password\n", out)  # block list swapped for the one-line list
        self.assertIn("    allowedNicknameCharacters: '[a-zA-Z0-9_]*'\n", out)  # already right
        # Keys this tiny file doesn't have are reported, never invented.
        self.assertTrue(any("captcha" in m for m in result.missing))

    def test_gives_info_back_to_essentials(self):
        text = "aliases:\n  icanhasbukkit:\n  - version $1-\n"
        out = configure.ensure_children(text, "aliases", configure.COMMAND_ALIASES, configure.Result(), "commands.yml")
        self.assertEqual("aliases:\n  info: ['essentials:info $1-']\n  icanhasbukkit:\n  - version $1-\n", out)

    def test_sets_nested_values_and_keeps_comments(self):
        result = configure.Result()
        out = configure.apply(ESSENTIALS, configure.SETTINGS["plugins/Essentials/config.yml"], result, "ess")
        self.assertIn("teleport-cooldown: 30 # seconds\n", out)
        self.assertIn("  default: 3\n", out)
        self.assertIn("  vip: 2\n", out)
        self.assertIn("  spawnpoint: 'default'\n", out)
        self.assertIn("  kit: 'starter'\n", out)
        self.assertIn("starting-balance: 100\n", out)
        self.assertIn("# Lots of comments here\n", out)
        self.assertIn("currency-symbol: '$'\n", out)  # already right, untouched
        self.assertNotIn("currency-symbol", " ".join(result.changed))
        self.assertEqual(
            sorted(m.split(": ")[1].split(" =")[0] for m in result.missing),
            ["disabled-commands", "max-mute-time", "spawn-on-join", "tpa-accept-cancellation"],
        )

    def test_empty_list_is_filled_but_a_section_is_left_alone(self):
        wanted = [(["disabled-commands"], ["rules"])]
        result = configure.Result()
        out = configure.apply("disabled-commands:\n  #- nick\n\nnext: 1\n", wanted, result, "ess")
        self.assertEqual("disabled-commands: ['rules']\n  #- nick\n\nnext: 1\n", out)
        self.assertEqual([], result.missing)
        text = "disabled-commands:\n  nick: true\n"
        self.assertEqual(text, configure.apply(text, wanted, result, "ess"))
        self.assertEqual(1, len(result.missing))

    def test_second_run_changes_nothing(self):
        settings = configure.SETTINGS["plugins/Essentials/config.yml"]
        once = configure.apply(ESSENTIALS, settings, configure.Result(), "ess")
        again = configure.Result()
        self.assertEqual(configure.apply(once, settings, again, "ess"), once)
        self.assertEqual(again.changed, [])

    def test_tries_alternative_paths(self):
        result = configure.Result()
        out = configure.apply(GP, configure.SETTINGS["plugins/GriefPreventionData/config.yml"], result, "gp")
        self.assertIn("    InitialBlocks: 200\n", out)
        self.assertIn("      Default: 20000\n", out)
        self.assertIn("    AbandonReturnRatio: 1.0\n", out)

    def test_adds_home_tiers_once(self):
        text = "sethome-multiple:\n  default: 3\n  vip: 5\n# next\nother: 1\n"
        result = configure.Result()
        out = configure.ensure_children(text, "sethome-multiple", configure.HOME_TIERS, result, "x")
        self.assertIn("  legend: 8\n", out)
        self.assertIn("  explorer: 5\n", out)
        self.assertTrue(out.endswith("other: 1\n"))
        self.assertEqual(configure.ensure_children(out, "sethome-multiple", configure.HOME_TIERS, configure.Result(), "x"), out)

    def test_adds_starter_kit_once(self):
        kits = "kits:\n  tools:\n    delay: 10\n    items:\n      - '272 1'\n"
        result = configure.Result()
        out = configure.add_starter_kit(kits, result)
        self.assertIn("  starter:\n    delay: -1\n", out)
        self.assertIn("  tools:\n", out)
        self.assertEqual(configure.add_starter_kit(out, configure.Result()), out)

    def test_whole_folder_with_backup(self):
        with tempfile.TemporaryDirectory() as tmp:
            server = Path(tmp)
            (server / "server.properties").write_text("motd=x\n")
            (server / "bukkit.yml").write_text("settings:\n  allow-end: false\n  allow-nether: true\n")
            self.assertEqual(configure.main([str(server), "--check"]), 0)
            self.assertIn("allow-end: false", (server / "bukkit.yml").read_text())
            self.assertEqual(configure.main([str(server)]), 0)
            self.assertIn("allow-end: true", (server / "bukkit.yml").read_text())
            self.assertIn("allow-end: false", (server / "bukkit.yml.veto-backup").read_text())

    def test_installs_sell_prices_with_backup(self):
        with tempfile.TemporaryDirectory() as tmp:
            server = Path(tmp)
            (server / "server.properties").write_text("motd=x\n")
            essentials = server / "plugins" / "Essentials"
            essentials.mkdir(parents=True)
            (essentials / "worth.yml").write_text("worth:\n  diamond: 500\n")
            self.assertEqual(configure.main([str(server), "--check"]), 0)
            self.assertIn("diamond", (essentials / "worth.yml").read_text())
            self.assertEqual(configure.main([str(server)]), 0)
            worth = (essentials / "worth.yml").read_text()
            self.assertIn("rottenflesh: 0.25", worth)
            self.assertNotIn("diamond:", worth)
            self.assertIn("diamond: 500", (essentials / "worth.yml.veto-backup").read_text())
            self.assertIn("/info start", (essentials / "motd.txt").read_text())
            self.assertIn("#claims", (essentials / "info.txt").read_text())
            self.assertFalse((essentials / "rules.txt").exists())

    def test_vulcan_routes_every_check_through_vetocore(self):
        vulcan = """alerts:
  format: '%prefix% x'
  custom-commands: []
checks:
  combat:
    aim:
      a:
        enabled: true
        punishable: true
        broadcast-punishment: true
        max-violations: 3
        punishment-commands:
          - 'kick %player% &c[Vulcan] Unfair Advantage'
          - 'ban %player% x'

        buffer:
          max: 3
  movement:
    speed:
      a:
        punishment-commands:
        - 'ban %player% x'
        broadcast-punishment: false
"""
        result = configure.Result()
        out = configure.apply(vulcan, configure.SETTINGS["plugins/Vulcan/config.yml"], result, "vulcan")
        self.assertIn("  custom-commands: ['vetoac alert %player% %check% %type% %vl% %max-vl%']\n", out)
        self.assertEqual(out.count("punishment-commands: ['vetoac punish %player% %check% %type% %vl%']"), 2)
        self.assertNotIn("Unfair Advantage", out)
        self.assertIn("        broadcast-punishment: false\n", out)
        self.assertIn("        max-violations: 3\n", out)
        self.assertIn("\n\n        buffer:\n          max: 3\n", out)
        once = configure.Result()
        self.assertEqual(configure.apply(out, configure.SETTINGS["plugins/Vulcan/config.yml"], once, "vulcan"), out)
        self.assertEqual(once.changed, [])

    def test_luckperms_stacks_cosmetic_colour_and_tag(self):
        lp = """meta-formatting:
  prefix:
    format:
      - "highest"
    duplicates: first-only
    start-spacer: ""
    middle-spacer: " "
    end-spacer: ""
  suffix:
    format:
      - "highest"
    duplicates: first-only
    start-spacer: ""
    middle-spacer: " "
    end-spacer: ""
"""
        settings = configure.SETTINGS["plugins/LuckPerms/config.yml"]
        result = configure.Result()
        out = configure.apply(lp, settings, result, "lp")
        self.assertIn("  prefix:\n    format: ['highest_inherited', 'highest_own']\n    duplicates: first-only\n", out)
        self.assertIn("  suffix:\n    format: ['highest_own', 'highest_inherited']\n", out)
        self.assertEqual(out.count("middle-spacer: ''"), 2)
        self.assertEqual(result.missing, [])
        once = configure.Result()
        self.assertEqual(configure.apply(out, settings, once, "lp"), out)
        self.assertEqual(once.changed, [])

    def test_extra_home_tiers(self):
        result = configure.Result()
        out = configure.ensure_children("sethome-multiple:\n  default: 3\n", "sethome-multiple",
                                        configure.EXTRA_HOME_TIERS, result, "ess")
        self.assertIn("  vh1: 1\n", out)
        self.assertIn("  vh20: 20\n", out)


    def test_hub_commands_copied_once_vetocore_ran(self):
        with tempfile.TemporaryDirectory() as tmp:
            server, src = Path(tmp) / "server", Path(tmp) / "hub-commands.txt"
            src.write_text("npc create guide_wild --position %x% %y% %z%\n", encoding="utf-8")
            result = configure.Result()
            configure.install_hub_commands(server, False, result, src)
            self.assertEqual(result.changed, [])            # VetoCore folder not there yet
            (server / "plugins" / "VetoCore").mkdir(parents=True)
            configure.install_hub_commands(server, False, result, src)
            self.assertEqual((server / "plugins" / "VetoCore" / "hub-commands.txt").read_text(encoding="utf-8"),
                             src.read_text(encoding="utf-8"))
            again = configure.Result()
            configure.install_hub_commands(server, False, again, src)
            self.assertEqual(again.changed, [])


class TabLayoutTest(unittest.TestCase):
    TAB = """# TAB config
header-footer:
  enabled: false
  header:
  - "old"
# scoreboard comment stays
scoreboard:
  enabled: false
  scoreboards:
    a:
      title: x
bossbar:
  enabled: false
"""

    def test_replaces_only_our_sections(self):
        layout = configure.TAB_LAYOUT.read_text(encoding="utf-8")
        out = configure.replace_tab_sections(self.TAB, layout)
        self.assertIn("%vetocore_hud_board%", out)
        self.assertIn("%vetocore_hud_tab%", out)
        self.assertNotIn('"old"', out)
        self.assertIn("# scoreboard comment stays", out)
        self.assertIn("bossbar:\n  enabled: false", out)
        self.assertEqual(out, configure.replace_tab_sections(out, layout))  # safe to run again

    def test_layout_has_fifteen_lines_and_none_is_only_a_placeholder(self):
        import re
        text = configure.TAB_LAYOUT.read_text(encoding="utf-8")
        block = text.split("      lines:")[1]
        lines = [l.strip()[2:].split("   #")[0].strip().strip('"') for l in block.splitlines() if l.strip().startswith("- ")]
        self.assertEqual(15, len(lines))  # Minecraft max; the first two are blank logo rows (clean theme)
        self.assertEqual(["", ""], lines[:2])
        for line in lines:
            self.assertFalse(re.fullmatch(r"%[^%]+%", line), line)

    def test_install_writes_backup(self):
        with tempfile.TemporaryDirectory() as tmp:
            server = Path(tmp)
            (server / "plugins" / "TAB").mkdir(parents=True)
            (server / "plugins" / "TAB" / "config.yml").write_text(self.TAB, encoding="utf-8")
            result = configure.Result()
            configure.install_tab_layout(server, False, result)
            self.assertTrue((server / "plugins" / "TAB" / "config.yml.veto-backup").exists())
            self.assertIn("%vetocore_hud_board%", (server / "plugins" / "TAB" / "config.yml").read_text(encoding="utf-8"))


class ShowcaseFileTest(unittest.TestCase):
    """spawn/showcase.yml must be what VetoCore's ShowcaseSpec accepts, or entries are skipped in game."""

    def test_generated_showcase_is_valid(self):
        import re
        for name in ("showcase.yml", "showcase-winter.yml", "showcase-vault.yml"):
            text = (configure.SHOWCASE.parent / name).read_text(encoding="utf-8")
            entries = re.split(r"^  (?=[^ #])", text.split("displays:\n", 1)[1], flags=re.M)[1:]
            self.assertTrue(entries, name)
            for block in entries:
                sid = block.split(":", 1)[0]
                self.assertRegex(sid, r"^[a-z0-9_]{1,48}$")
                kind = re.search(r"^    type: (\w+)$", block, re.M).group(1)
                self.assertIn(kind, ("text", "item", "block", "click"))
                self.assertRegex(block, r"(?m)^    at: \[-?[\d.]+, -?[\d.]+, -?[\d.]+\]$", sid)
                need = {"text": "text:", "item": "item:", "block": "block:", "click": "command:"}[kind]
                self.assertIn("\n    " + need, "\n" + block, f"{name}:{sid} needs {need}")
                self.assertNotRegex(block, r"%(?!vetocore_)[a-z]+_", f"{sid}: only %vetocore_ placeholders")


class PatchesTest(unittest.TestCase):
    def test_copies_patches_once(self):
        with tempfile.TemporaryDirectory() as d:
            server = Path(d)
            (server / "plugins" / "VetoCore").mkdir(parents=True)
            r = configure.Result()
            configure.install_patches(server, False, r)
            names = sorted(p.name for p in (server / "plugins" / "VetoCore" / "patches").glob("*.schem"))
            for n in ("square.schem", "mansion.schem", "plinths.schem", "portals.schem", "notice-board.schem", "hall-of-fame.schem", "frost-vault.schem", "clear-old-square.schem"):
                self.assertIn(n, names)
            r2 = configure.Result()
            configure.install_patches(server, False, r2)
            self.assertEqual(r2.changed, [])


class ChooseHubTest(unittest.TestCase):
    CONFIG = "setup:\n  hub-file: 'hub-commands.txt'\nhub:\n  music-radius: 110\n  plaza-offset: -30\n  tree-twinkle: true\n"

    def run_configure(self, server, *flags):
        with contextlib.redirect_stdout(io.StringIO()):
            return configure.main([str(server), *flags])

    def test_vault_is_picked_and_remembered_and_can_go_back(self):
        with tempfile.TemporaryDirectory() as d:
            server = Path(d)
            folder = server / "plugins" / "VetoCore"
            folder.mkdir(parents=True)
            (server / "server.properties").write_text("", encoding="utf-8")
            (folder / "config.yml").write_text(self.CONFIG, encoding="utf-8")
            spawn = configure.HUB_COMMANDS.parent

            def showcase():
                return next(n for n in ("showcase.yml", "showcase-vault.yml")
                            if (folder / "showcase.yml").read_text(encoding="utf-8") == (spawn / n).read_text(encoding="utf-8"))

            self.run_configure(server)
            self.assertEqual(showcase(), "showcase.yml")
            self.run_configure(server, "--hub=vault", "--check")
            self.assertEqual((folder / "config.yml").read_text(encoding="utf-8"), self.CONFIG)
            self.run_configure(server, "--hub=vault")
            text = (folder / "config.yml").read_text(encoding="utf-8")
            for part in ("hub-commands-vault.txt", "plaza-offset: -58", "tree-twinkle: false", "music-radius: 180"):
                self.assertIn(part, text)
            self.assertTrue((folder / "hub-commands-vault.txt").exists())
            self.run_configure(server)                              # no flag: keeps the vault
            self.assertEqual(showcase(), "showcase-vault.yml")
            self.run_configure(server, "--hub=square")
            self.assertEqual(showcase(), "showcase.yml")
            self.assertEqual(self.run_configure(server, "--hub=moon"), 2)

    def test_newer_settings_are_set_when_vetocore_has_them_and_skipped_when_not(self):
        with tempfile.TemporaryDirectory() as d:
            server = Path(d)
            (server / "plugins" / "VetoCore").mkdir(parents=True)
            file = server / "plugins" / "VetoCore" / "config.yml"
            file.write_text(self.CONFIG, encoding="utf-8")
            r = configure.Result()
            configure.choose_hub(server, False, r, "square")
            self.assertEqual(r.missing, [])
            file.write_text(self.CONFIG + "  snowball-fights: false\n  welcome:\n    enabled: true\n    name: 'The Frost Vault'\n", encoding="utf-8")
            configure.choose_hub(server, False, r, "square")
            self.assertEqual(r.missing, [])
            text = file.read_text(encoding="utf-8")
            self.assertIn("snowball-fights: true", text)
            self.assertIn("Mayor", text)


class HousesTest(unittest.TestCase):
    def test_houses_come_with_the_hub_and_go_with_it(self):
        with tempfile.TemporaryDirectory() as d, tempfile.TemporaryDirectory() as src:
            server = Path(d)
            dest = server / "plugins" / "VetoCore" / "houses.yml"
            dest.parent.mkdir(parents=True)
            (Path(src) / "vault-homes.yml").write_text("homes: {}\n", encoding="utf-8")
            configure.install_houses(server, False, configure.Result(), "missing.yml", Path(src))
            self.assertFalse(dest.exists())
            configure.install_houses(server, False, configure.Result(), "vault-homes.yml", Path(src))
            self.assertEqual(dest.read_text(encoding="utf-8"), "homes: {}\n")
            configure.install_houses(server, True, configure.Result(), None, Path(src))
            self.assertTrue(dest.exists())                          # --check changes nothing
            configure.install_houses(server, False, configure.Result(), None, Path(src))
            self.assertFalse(dest.exists())


class NpcSkinsTest(unittest.TestCase):
    def test_every_npc_in_hub_commands_has_its_skin_copied(self):
        import re
        with tempfile.TemporaryDirectory() as d:
            server = Path(d)
            (server / "plugins" / "FancyNpcs").mkdir(parents=True)
            r = configure.Result()
            configure.install_npc_skins(server, False, r)
            copied = {p.name for p in (server / "plugins" / "FancyNpcs" / "skins").glob("*.png")}
            for name in ("hub-commands.txt", "hub-commands-vault.txt"):
                hub = (configure.PATCHES.parent / name).read_text(encoding="utf-8")
                created = set(re.findall(r"^npc create (\S+)", hub, re.M))
                skinned = dict(re.findall(r"^npc skin (\S+) (\S+)$", hub, re.M))
                self.assertEqual(created, set(skinned), "every NPC gets a skin")
                for npc, skin in skinned.items():
                    self.assertIn(skin, copied, npc)
            r2 = configure.Result()
            configure.install_npc_skins(server, False, r2)
            self.assertEqual(r2.changed, [])


class CoreProtectBlacklistTest(unittest.TestCase):
    def test_adds_login_commands_once_and_keeps_other_lines(self):
        with tempfile.TemporaryDirectory() as d:
            folder = Path(d) / "plugins" / "CoreProtect"
            folder.mkdir(parents=True)
            target = folder / "blacklist.txt"
            target.write_text("#creeper\n/login", encoding="utf-8")
            first = configure.Result()
            configure.install_coreprotect_blacklist(Path(d), False, first)
            lines = [line.split(";")[0].strip() for line in target.read_text(encoding="utf-8").splitlines()]
            self.assertEqual(lines[:2], ["#creeper", "/login"])
            self.assertEqual(lines.count("/login"), 1)
            self.assertIn("/register", lines)
            self.assertIn("/authme:login", lines)
            self.assertEqual(len(first.changed), 1)
            second = configure.Result()
            configure.install_coreprotect_blacklist(Path(d), False, second)
            self.assertEqual(second.changed, [])


class LoginWelcomeTest(unittest.TestCase):
    def run_on(self, text):
        with tempfile.TemporaryDirectory() as d:
            target = Path(d) / "plugins" / "AuthMe" / "commands.yml"
            target.parent.mkdir(parents=True)
            target.write_text(text, encoding="utf-8")
            result = configure.Result()
            configure.install_login_welcome(Path(d), False, result)
            return target.read_text(encoding="utf-8"), result

    def test_added_once_and_other_events_stay(self):
        fresh = "# onLogin:\n#   rules:\nonJoin: {}\nonLogin: {}\n# note\nonLogout: {}\n"
        text, result = self.run_on(fresh)
        self.assertEqual(len(result.changed), 1)
        self.assertIn("\nonJoin: {}\nonLogin:\n  vetowelcome:\n    command: 'vetowelcome %p'\n    executor: CONSOLE\n# note\n", text)
        again, result = self.run_on(text)
        self.assertEqual((again, result.changed, result.missing), (text, [], []))

    def test_own_commands_are_left_alone(self):
        own = "onLogin:\n  mine:\n    command: 'rules'\n    executor: PLAYER\n"
        text, result = self.run_on(own)
        self.assertEqual(text, own)
        self.assertEqual(len(result.missing), 1)


if __name__ == "__main__":
    unittest.main()
