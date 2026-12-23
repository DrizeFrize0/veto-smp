"""Tests for check_ranks.py. Run: python3 -m unittest infra/setup/test_check_ranks.py"""
import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
import check_ranks  # noqa: E402

COMMANDS = """# comment
lp creategroup mod
lp group mod setweight 60
lp group mod parent add helper
lp group mod permission set essentials.ban true
"""


def export(*keys):
    return {"groups": {"helper": {"nodes": []}, "mod": {"nodes": [{"key": k, "value": True} for k in keys]}}}


class CheckRanksTest(unittest.TestCase):
    def test_everything_there(self):
        self.assertEqual([], check_ranks.missing(COMMANDS, export("weight.60", "group.helper", "essentials.ban")))

    def test_reports_a_lost_permission_and_a_lost_group(self):
        self.assertEqual(["mod: essentials.ban"], check_ranks.missing(COMMANDS, export("weight.60", "group.helper")))
        self.assertEqual(["group mod doesn't exist"], check_ranks.missing(COMMANDS, {"groups": {}}))

    def test_a_denied_permission_counts_as_missing(self):
        data = export("weight.60", "group.helper")
        data["groups"]["mod"]["nodes"].append({"key": "essentials.ban", "value": False})
        self.assertEqual(["mod: essentials.ban"], check_ranks.missing(COMMANDS, data))

    def test_reads_the_real_file(self):
        real = (Path(__file__).parent.parent / "server" / "luckperms-setup.txt").read_text(encoding="utf-8")
        wanted = check_ranks.wanted_nodes(real)
        self.assertIn("*", wanted["owner"])
        self.assertIn("group.headmanager", wanted["owner"])
        self.assertIn("weight.20", wanted["mayor"])


if __name__ == "__main__":
    unittest.main()
