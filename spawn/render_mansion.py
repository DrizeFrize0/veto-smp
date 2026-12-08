#!/usr/bin/env python3
"""Cutaway renders of the mansion inside, one per floor:  python3 spawn/render_mansion.py
Everything above each floor is sliced off at 3 blocks so you can see in, like a doll's house."""
import sys
from pathlib import Path

sys.argv.append("--no-render")
sys.path.insert(0, str(Path(__file__).resolve().parent))
import build_xmas_hub as hub  # noqa: E402  (building the hub fills hub.blocks)
import render  # noqa: E402

OUT = hub.HERE / "renders"
ZC = (hub.MZ0 + hub.MZ1) // 2
floors = [("ground", hub.G, {"Office": (0, -81), "Lobby": (0, -62), "Food court": (-19, -80), "Banquet": (-20, -63),
                             "Fireside lounge": (19, -70), "Piano": (16, -84)}),
          ("first", hub.G + 7, {"Hall of Mayors": (0, -81), "Gallery": (0, -62), "Council Chamber": (-20, -70),
                                "Voting booths": (-21, -84), "Ballroom": (19, -62), "Library": (19, -80)}),
          ("top", hub.G + 14, {"Mayor's suite": (0, -80), "Games room": (0, -60), "Workshop": (-19, -80),
                               "Hot tub": (18, -81), "Guest 1": (-25, -58), "Guest 2": (-15, -58),
                               "Guest 3": (15, -58), "Santa's room": (25, -58)})]
for name, fy, labels in floors:
    cut = {}
    for (x, y, z), b in hub.blocks.items():
        if hub.MX0 - 3 <= x <= hub.MX1 + 3 and hub.MZ0 - 3 <= z <= hub.MZ1 + 3 and hub.SURF - 1 <= y <= fy + 2:
            if y < fy - 1 and not (x in (hub.MX0, hub.MX1) or z in (hub.MZ0, hub.MZ1)):
                continue
            cut[(x, y - hub.SURF, z - ZC)] = b
    render.render_iso(cut, 36, 30, OUT / f"mansion-{name}.png", s=14)
    render.render_iso(cut, 36, 30, OUT / f"mansion-{name}-night.png", s=14, night=True)
    plan = {(x, y, z + ZC - ZC): b for (x, y, z), b in cut.items()}
    render.render_top(plan, 36, 30, OUT / f"mansion-{name}-plan.png",
                      labels={k: (x, z - ZC) for k, (x, z) in labels.items()}, s=12)
print("renders in", OUT)
