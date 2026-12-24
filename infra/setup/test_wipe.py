"""Tests for wipe.sh. Run: python3 -m unittest infra/setup/test_wipe.py"""
import os
import subprocess
import tempfile
import unittest
from pathlib import Path

SCRIPT = Path(__file__).parent / "wipe.sh"


def make_server(root: Path) -> Path:
    server = root / "vetosmp"
    for d in ["world/region", "world_nether", "world_the_end", "plugins/Essentials/userdata",
              "plugins/GriefPreventionData/ClaimData", "plugins/AuthMe", "plugins/VetoCore",
              "plugins/QuickShop-Hikari", "plugins/LuckPerms"]:
        (server / d).mkdir(parents=True, exist_ok=True)
    (server / "server.properties").write_text("level-name=world\nmotd=x\n")
    (server / "world/region/r.0.0.mca").write_text("chunk")
    (server / "plugins/AuthMe/authme.db").write_text("passwords")
    (server / "plugins/VetoCore/links.db").write_text("links")
    (server / "plugins/VetoCore/votes.db").write_text("votes")
    (server / "plugins/VetoCore/houses.db").write_text("rentals")
    (server / "plugins/VetoCore/town.json").write_text("{\"mayor\": \"beta tester\"}")
    (server / "plugins/QuickShop-Hikari/shops.mv.db").write_text("shops")
    (server / "plugins/VetoCore/clans.db").write_text("clans")
    (server / "plugins/LuckPerms/luckperms-h2.mv.db").write_text("ranks")
    return server


def run(server: Path, root: Path, *args: str) -> subprocess.CompletedProcess:
    env = dict(os.environ, SERVER_DIR=str(server), ARCHIVE_ROOT=str(root / "archive"), PATH="/usr/bin:/bin")
    return subprocess.run(["bash", str(SCRIPT), *args], env=env, capture_output=True, text=True)


class WipeTest(unittest.TestCase):
    def test_dry_run_changes_nothing(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            server = make_server(root)
            result = run(server, root, "--dry-run")
            self.assertEqual(result.returncode, 0, result.stderr)
            self.assertIn("world_nether", result.stdout)
            self.assertTrue((server / "world").exists())
            self.assertFalse((root / "archive").exists())

    def test_moves_season_data_and_keeps_accounts(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            server = make_server(root)
            result = run(server, root, "--yes", "--label", "beta")
            self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
            for gone in ["world", "world_nether", "plugins/Essentials/userdata", "plugins/VetoCore/votes.db",
                         "plugins/VetoCore/town.json", "plugins/VetoCore/houses.db", "plugins/QuickShop-Hikari/shops.mv.db"]:
                self.assertFalse((server / gone).exists(), gone)
            for kept in ["plugins/AuthMe/authme.db", "plugins/VetoCore/links.db",
                         "plugins/VetoCore/clans.db", "plugins/LuckPerms/luckperms-h2.mv.db"]:
                self.assertTrue((server / kept).exists(), kept)
            archives = list((root / "archive").iterdir())
            self.assertEqual(len(archives), 1)
            self.assertTrue(archives[0].name.startswith("beta-"))
            self.assertEqual((archives[0] / "world/region/r.0.0.mca").read_text(), "chunk")

    def test_reset_clans_and_refuses_without_confirmation(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            server = make_server(root)
            env = dict(os.environ, SERVER_DIR=str(server), ARCHIVE_ROOT=str(root / "archive"), PATH="/usr/bin:/bin")
            refused = subprocess.run(["bash", str(SCRIPT)], env=env, input="no\n", capture_output=True, text=True)
            self.assertNotEqual(refused.returncode, 0)
            self.assertTrue((server / "world").exists())
            result = run(server, root, "--yes", "--reset-clans")
            self.assertEqual(result.returncode, 0, result.stderr)
            self.assertFalse((server / "plugins/VetoCore/clans.db").exists())


if __name__ == "__main__":
    unittest.main()
