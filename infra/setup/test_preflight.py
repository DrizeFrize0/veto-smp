"""Tests for preflight.py. Run: python3 -m unittest infra/setup/test_preflight.py"""
import os
import sys
import tempfile
import time
import unittest
from datetime import datetime
from pathlib import Path
from unittest import mock

sys.path.insert(0, str(Path(__file__).parent))
import preflight  # noqa: E402

PROPS = """online-mode=false
white-list=true
enable-rcon=false
max-players=50
resource-pack=https://vetosmp.net/pack/VetoSMP.zip
resource-pack-sha1=5f11458aa66e1c6ab73e6556ccee2e61d5602c84
require-resource-pack=true
"""

VETOCORE = """api:
  enabled: true
  host: 127.0.0.1
  token: 'abc'
bot:
  url: 'http://127.0.0.1:3000/events'
season:
  end-date: '2027-04-15'
founder:
  until: '2027-01-16T23:59:59+03:00' # two weeks
events:
  first: '2027-01-02'
anticheat:
  punish: false
"""

JARS = ["VetoCore.jar", "LuckPerms-Bukkit-5.5.jar", "VaultUnlocked-2.jar", "EssentialsX-2.21.jar",
        "AuthMe-5.7.jar", "FastLoginBukkit.jar", "GriefPrevention-17.jar", "worldedit-bukkit-7.jar",
        "worldguard-bukkit-7.jar", "CoreProtect-dev.jar", "Vulcan-2.9.jar", "packetevents-spigot-2.jar",
        "TAB.v5.jar", "PlaceholderAPI-2.11.6.jar", "ViaVersion-5.jar", "QuickShop-Hikari-6.jar",
        "nuvotifier-2.7.jar", "voicechat-bukkit-2.5.jar", "Chunky-1.4.jar", "spark-1.10.jar"]

BEFORE = datetime.fromisoformat("2026-12-20T12:00:00+03:00")


class PreflightTest(unittest.TestCase):
    def server(self, props=PROPS, vetocore=VETOCORE, jars=JARS, spigot="settings:\n  restart-script: ./restart.sh\n"):
        tmp = Path(tempfile.mkdtemp())
        (tmp / "server.properties").write_text(props)
        (tmp / "plugins" / "VetoCore").mkdir(parents=True)
        (tmp / "plugins" / "VetoCore" / "config.yml").write_text(vetocore)
        for jar in jars:
            (tmp / "plugins" / jar).write_text("x")
        (tmp / "spigot.yml").write_text(spigot)
        (tmp / "restart.sh").write_text("exit 0\n")
        (tmp / "plugins" / "CoreProtect").mkdir()
        (tmp / "plugins" / "CoreProtect" / "blacklist.txt").write_text("/login ; passwords\n/register\n")
        return tmp

    def run_on(self, server, launch=False):
        return preflight.run(server, launch, home=server, repo=server, today=BEFORE, system=False)

    def fails(self, report):
        return [t for lvl, t in report.lines if lvl == preflight.FAIL]

    def test_ready_beta_server_has_no_fails(self):
        self.assertEqual(self.fails(self.run_on(self.server())), [])

    def test_launch_mode_fails_on_whitelist(self):
        fails = self.fails(self.run_on(self.server(), launch=True))
        self.assertTrue(any("whitelist" in f for f in fails), fails)

    def test_cracked_without_authme_fails(self):
        jars = [j for j in JARS if not j.startswith("AuthMe")]
        fails = self.fails(self.run_on(self.server(jars=jars)))
        self.assertTrue(any("anyone can join as anyone" in f for f in fails), fails)

    def test_coreprotect_saving_passwords_fails(self):
        server = self.server()
        (server / "plugins" / "CoreProtect" / "blacklist.txt").unlink()
        fails = self.fails(self.run_on(server))
        self.assertTrue(any("passwords" in f for f in fails), fails)

    def test_warns_about_ops_and_missing_vpn_key(self):
        server = self.server(vetocore=VETOCORE + "guard:\n  vpn:\n    block: true\n    proxycheck-key: ''\n")
        (server / "ops.json").write_text('[{"uuid": "x", "name": "Nulyx", "level": 4}]')
        warns = [t for lvl, t in self.run_on(server).lines if lvl == preflight.WARN]
        self.assertTrue(any("ops: Nulyx" in w for w in warns), warns)
        self.assertTrue(any("proxycheck-key" in w for w in warns), warns)

    def test_duplicate_jars_fail(self):
        fails = self.fails(self.run_on(self.server(jars=JARS + ["VetoCore-0.17.jar"])))
        self.assertTrue(any("VetoCore: 2 jars" in f for f in fails), fails)

    def test_old_founder_date_fails(self):
        cfg = VETOCORE.replace("2027-01-16T23:59:59+03:00", "2026-12-01T00:00:00+03:00")
        fails = self.fails(self.run_on(self.server(vetocore=cfg)))
        self.assertTrue(any("founder.until" in f for f in fails), fails)

    def test_api_open_to_internet_fails(self):
        fails = self.fails(self.run_on(self.server(vetocore=VETOCORE.replace("127.0.0.1\n", "0.0.0.0\n"))))
        self.assertTrue(any("api.host" in f for f in fails), fails)

    def test_default_restart_script_fails(self):
        fails = self.fails(self.run_on(self.server(spigot="settings:\n  restart-script: ./start.sh\n")))
        self.assertTrue(any("SECOND server" in f for f in fails), fails)

    def test_bad_pack_sha_fails(self):
        fails = self.fails(self.run_on(self.server(props=PROPS.replace("5f11458a", "nope"))))
        self.assertTrue(any("resource-pack-sha1" in f for f in fails), fails)

    def test_pack_sha_must_match_the_repo(self):
        server = self.server()
        sha = server / "site" / "pack" / "VetoSMP.sha1"  # run_on uses the server folder as the repo too
        sha.parent.mkdir(parents=True)
        sha.write_text("5f11458aa66e1c6ab73e6556ccee2e61d5602c84\n")
        self.assertEqual(self.fails(self.run_on(server)), [])
        sha.write_text("0" * 40 + "\n")
        fails = self.fails(self.run_on(server))
        self.assertTrue(any("not the pack in this repo" in f for f in fails), fails)

    def test_invite_race_over_before_launch_fails(self):
        race = "invites:\n  race:\n    enabled: true\n    end: '%s'\n"
        good = self.server(vetocore=VETOCORE + race % "2027-01-15T18:00:00+03:00")
        self.assertEqual(self.fails(self.run_on(good)), [])
        bad = self.server(vetocore=VETOCORE + race % "2026-12-30T18:00:00+03:00")
        self.assertTrue(any("invites.race.end" in f for f in self.fails(self.run_on(bad))))

    def test_empty_vote_links_warn_only_at_launch(self):
        def warns(sites, launch):
            server = self.server(vetocore=VETOCORE + "votes:\n  enabled: true\n  sites:" + sites)
            return [t for lvl, t in self.run_on(server, launch).lines if lvl == preflight.WARN and "votes.sites" in t]
        self.assertEqual(warns(" []\n", False), [])
        self.assertEqual(len(warns(" []\n", True)), 1)
        self.assertEqual(warns("\n    - name: 'x'\n      url: 'https://x.example/vote'\n", True), [])

    def test_stale_backup_fails_and_missing_offsite_warns(self):
        home = Path(tempfile.mkdtemp())
        log = home / "backup.log"
        log.write_text("[x] Backing up\n[x] Done\n")
        r = preflight.Report()
        preflight.check_backups(r, home)
        self.assertFalse(any("no backup for" in t for _, t in r.lines))
        self.assertTrue(any("off-site" in t for lvl, t in r.lines if lvl == preflight.WARN))
        os.utime(log, (time.time() - 3 * 86400,) * 2)
        (home / ".veto-backup.env").write_text("OFFSITE_REPOSITORY=s3:https://example/bucket\n")
        r = preflight.Report()
        preflight.check_backups(r, home)
        self.assertTrue(any("no backup for 72 hours" in f for f in self.fails(r)))
        self.assertFalse(any("off-site" in t for _, t in r.lines))

    def test_address_must_point_here_at_launch(self):
        def levels(target, launch):
            r = preflight.Report()
            with mock.patch("preflight.socket.gethostbyname", return_value=target), \
                    mock.patch("preflight.socket.socket") as sock:
                sock.return_value.__enter__.return_value.getsockname.return_value = ("203.0.113.7", 1)
                preflight.check_address(launch, r)
            return [lvl for lvl, _ in r.lines]
        self.assertEqual(levels("203.0.113.7", True), [preflight.OK])
        self.assertEqual(levels("198.51.100.1", True), [preflight.FAIL])
        self.assertEqual(levels("198.51.100.1", False), [preflight.WARN])

    def test_main_exit_codes(self):
        self.assertEqual(preflight.main([]), 2)
        self.assertEqual(preflight.main([str(Path(tempfile.mkdtemp()))]), 2)


if __name__ == "__main__":
    unittest.main()
