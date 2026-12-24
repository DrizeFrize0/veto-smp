#!/usr/bin/env python3
"""Puts snowy hills back where the old spawn (Mayor's Square) stands. Only for the Pi's world: the VPS world never had the square.

    python3 spawn/clear_old_square.py       # writes patches/clear-old-square.schem and renders/clear-old-square.png

The Frost Vault on the Pi sits right under the square: vault spawn point 44, -20, 919, square spawn point 44, 94, 919. So this patch
goes in at the vault's hub.center (/vetosetup patch clear-old-square confirm) and lands 114 blocks higher, on the square's own
195 x 195 x 78 box. Nothing below Y 87 changes. The square stays in the repo (mayors-square.schem) if you ever want it back.
"""
import math
from pathlib import Path

import numpy as np
from PIL import Image

import build_frost_vault as vault

HERE = Path(__file__).resolve().parent
R, H, SURF, TREE_DZ = 97, 78, 6, -30            # the square's box, see build_xmas_hub.py
RISE = 94 - -20                                 # old spawn point above the new one
N = 2 * R + 1
STATES = ["air", "stone", "dirt", "grass_block[snowy=true]", "snow[layers=1]", "snow[layers=2]", "snow[layers=3]", "spruce_log[axis=y]",
          "spruce_leaves[persistent=true]", "packed_ice", "gravel"]
AIR, STONE, DIRT, GRASS, SNOW1, SNOW2, SNOW3, LOG, LEAF, ICE, GRAVEL = range(len(STATES))


def smooth(scale, seed):
    """0..1 noise over the square."""
    rng, out, total = np.random.default_rng(seed), np.zeros((N, N)), 0
    for octave, amp in enumerate((1, .45, .2)):
        s = scale / 2 ** octave
        g = rng.random((int(N / s) + 3,) * 2)
        f = np.arange(N) / s
        i = f.astype(int)
        t = f - i
        t = t * t * (3 - 2 * t)
        a, b = t[:, None], t[None]
        out += amp * ((g[i][:, i] * (1 - a) + g[i + 1][:, i] * a) * (1 - b) + (g[i][:, i + 1] * (1 - a) + g[i + 1][:, i + 1] * a) * b)
        total += amp
    return out / total


def build():
    rng = np.random.default_rng(94)
    x, z = np.meshgrid(np.arange(N), np.arange(N), indexing="ij")
    edge = np.minimum(np.minimum(x, N - 1 - x), np.minimum(z, N - 1 - z))
    fade = np.clip(edge / 40, 0, 1)
    fade = fade * fade * (3 - 2 * fade)                                     # the rim keeps the height of the land around it
    rise = fade * (smooth(52, 5) * 24 - 6)
    top = SURF + np.rint(rise).astype(int)
    top = np.clip(top, SURF - 2, SURF + 14)
    box = np.zeros((N, H, N), dtype=np.uint16)
    y = np.arange(H)[None, :, None]
    t = top[:, None, :]
    box[np.broadcast_to(y < t - 3, box.shape)] = STONE
    box[np.broadcast_to((y >= t - 3) & (y < t), box.shape)] = DIRT
    i, k = np.indices(top.shape)
    box[i, top, k] = GRASS
    box[i, top + 1, k] = np.where(smooth(14, 8) > .56, SNOW2, SNOW1)
    pond = rise < -2.5
    if pond.any():
        box[i[pond], top[pond], k[pond]] = ICE
        box[i[pond], top[pond] + 1, k[pond]] = AIR
    wood, trunks = smooth(40, 21), []
    for a, c in rng.permutation(np.argwhere((edge > 4) & ~pond)):
        gap = 4 + 14 * max(0, .62 - wood[a, c]) * 2
        if len(trunks) >= 260 or any((a - p) ** 2 + (c - q) ** 2 < gap * gap for p, q in trunks):
            continue
        trunks.append((a, c))
        ground, h = top[a, c] + 1, int(rng.integers(7, 14))
        for j in range(2, h + 1):
            r = max(0, (h - j) * .36 * (1 if j % 2 else .65)) + .3
            q = math.ceil(r)
            for u in range(-q, q + 1):
                for v in range(-q, q + 1):
                    if math.hypot(u, v) <= r and 0 <= a + u < N and 0 <= c + v < N and box[a + u, ground + j, c + v] in (AIR, SNOW1, SNOW2):
                        box[a + u, ground + j, c + v] = LEAF
        box[a, ground:ground + h, c] = LOG
    return box, top, len(trunks)


def picture(box, path):
    """From above, light from the north-west: enough to see hills, trees and that nothing of the square is left."""
    colour = np.array([(0, 0, 0), (120, 120, 120), (120, 85, 60), (225, 235, 240), (240, 246, 250), (248, 250, 252), (250, 250, 250), (80, 55, 30),
                       (50, 84, 56), (150, 185, 235), (130, 125, 120)], float)
    high = H - 1 - (box[:, ::-1] > 0).argmax(1)
    i, k = np.indices(high.shape)
    shade = 1 + np.clip(np.gradient(high.astype(float), axis=0) + np.gradient(high.astype(float), axis=1), -3, 3) * .08
    im = np.clip(colour[box[i, high, k]] * shade[..., None], 0, 255).astype(np.uint8).transpose(1, 0, 2)
    Image.fromarray(im).resize((N * 5, N * 5), Image.NEAREST).save(path)


if __name__ == "__main__":
    box, top, trees = build()
    size, _ = vault.write_schem(HERE / "patches" / "clear-old-square.schem", box, ["minecraft:" + s for s in STATES],
                                (-R, RISE - SURF - 1, TREE_DZ - R))
    picture(box, HERE / "renders" / "clear-old-square.png")
    print(f"clear-old-square.schem: {size // 1024} KB, ground {top.min() - SURF:+d} to {top.max() - SURF:+d} blocks, {trees} spruces")
