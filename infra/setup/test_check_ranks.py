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
lp group mod permission set essentials.sudo false
"""


def export(*keys):
    return {"groups": {"helper": {"nodes": []}, "mod": {"nodes": [{"key": k.lstrip("!"), "value": k[0] != "!"} for k in keys]}}}


ALL = ("weight.60", "group.helper", "essentials.ban", "!essentials.sudo")


class CheckRanksTest(unittest.TestCase):
    def test_everything_there(self):
        self.assertEqual([], check_ranks.problems(COMMANDS, export(*ALL, "prefix.60.[Mod]")))

    def test_reports_a_lost_permission_and_a_lost_group(self):
        self.assertEqual(["MISSING  mod: essentials.ban"],
                         check_ranks.problems(COMMANDS, export("weight.60", "group.helper", "!essentials.sudo")))
        self.assertEqual(["MISSING  group mod doesn't exist"], check_ranks.problems(COMMANDS, {"groups": {}}))

    def test_allowed_and_denied_are_different(self):
        self.assertEqual(["MISSING  mod: essentials.ban", "MISSING  mod: essentials.sudo (denied)"],
                         check_ranks.problems(COMMANDS, export("weight.60", "group.helper", "!essentials.ban", "essentials.sudo")))

    def test_reports_leftover_powers(self):
        self.assertEqual(["EXTRA    mod: essentials.*", "EXTRA    mod: group.srmod"],
                         check_ranks.problems(COMMANDS, export(*ALL, "essentials.*", "group.srmod")))

    def test_reads_the_real_file(self):
        real = (Path(__file__).parent.parent / "server" / "luckperms-setup.txt").read_text(encoding="utf-8")
        wanted = check_ranks.wanted_nodes(real)
        self.assertIn("*", wanted["owner"])
        self.assertIn("group.headmanager", wanted["owner"])
        self.assertIn("weight.20", wanted["mayor"])


if __name__ == "__main__":
    unittest.main()
