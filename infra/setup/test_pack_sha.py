"""The server.properties template must point at the pack the website serves.
Run: python3 -m unittest infra/setup/test_pack_sha.py"""
import hashlib
import re
import unittest
from pathlib import Path

REPO = Path(__file__).resolve().parents[2]


class PackShaTest(unittest.TestCase):
    def test_template_sha_matches_site_pack(self):
        props = (REPO / "infra/server/server.properties").read_text(encoding="utf-8")
        template_sha = re.search(r"^resource-pack-sha1=([0-9a-f]{40})$", props, re.M).group(1)
        zip_sha = hashlib.sha1((REPO / "site/pack/VetoSMP.zip").read_bytes()).hexdigest()
        site_sha = (REPO / "site/pack/VetoSMP.sha1").read_text().strip()
        self.assertEqual(site_sha, zip_sha, "site/pack/VetoSMP.sha1 is out of date: run python3 resourcepack/build.py")
        self.assertEqual(template_sha, zip_sha, "infra/server/server.properties resource-pack-sha1 is out of date: run python3 resourcepack/build.py")


if __name__ == "__main__":
    unittest.main()
