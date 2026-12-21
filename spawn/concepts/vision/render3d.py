"""Perspective renders of a block grid: compiles trace.c (needs gcc) and adds glow + tone mapping."""
import ctypes
import subprocess
import tempfile
from pathlib import Path

import numpy as np
from PIL import Image, ImageFilter

HERE = Path(__file__).resolve().parent
_lib = None


def lib():
    global _lib
    if _lib is None:
        so = Path(tempfile.gettempdir()) / "veto_trace.so"
        src = HERE / "trace.c"
        if not so.exists() or so.stat().st_mtime < src.stat().st_mtime:
            subprocess.run(["gcc", "-O3", "-march=native", "-ffast-math", "-fopenmp", "-shared", "-fPIC", str(src), "-o", str(so),
                            "-lm"], check=True)
        _lib = ctypes.CDLL(str(so))
        _lib.setup.argtypes = [ctypes.c_void_p] + [ctypes.c_int] * 3 + [ctypes.c_void_p]
        _lib.render.argtypes = [ctypes.c_void_p] + [ctypes.c_int] * 3 + [ctypes.c_void_p]
        _lib.lamps.argtypes = [ctypes.c_int, ctypes.c_void_p]
        _lib.probe.argtypes = [ctypes.c_void_p, ctypes.c_void_p, ctypes.c_int, ctypes.c_void_p]
    return _lib


def linear(rgb):
    return [(c / 255) ** 2.2 for c in rgb]


MOODS = {
    # sun direction, sun colour, zenith, horizon, fog, ambient, block light, exposure, stars, aurora
    "morning": ((-.55, .55, .62), (3.0, 2.7, 2.3), (.18, .38, .85), (.62, .78, 1.0), .0011, 1.0, 1.6, .62, 0, 0),
    "sunset": ((-.62, .36, .62), (3.5, 2.1, 1.15), (.11, .22, .60), (.95, .62, .50), .0009, .9, 2.4, .70, 0, 0),
    "dusk": ((.70, .30, .48), (1.9, .85, .6), (.10, .11, .36), (.60, .34, .44), .0008, .95, 2.6, .85, .5, 0),
    "night": ((-.45, .62, .45), (.20, .27, .46), (.012, .026, .085), (.05, .10, .22), .0020, 1.5, 4.6, 1.35, 1.2, .55),
    "game": ((0, 1, 0), (0, 0, 0), (.010, .014, .024), (.010, .014, .024), .0012, 1.0, 2.6, 1.0, 0, 0),
    "cave": ((.05, .97, .15), (3.4, 3.7, 4.2), (.20, .32, .55), (.10, .20, .38), .0016, .8, 4.2, 1.25, 0, 0),
}


class View:
    """Loads one grid; shot() can then be called for any camera."""

    def __init__(self, grid, palette, ground_y, lamps=None):
        """lamps=(brightest level, nine tint numbers) swaps the concept lighting for something else."""
        self.grid = np.ascontiguousarray(grid)
        self.pal = np.ascontiguousarray(palette, dtype=np.float32)
        self.ground_y = ground_y
        if lamps:
            tint = np.array(lamps[1], dtype=np.float32)
            lib().lamps(lamps[0], tint.ctypes.data)
        lib().setup(self.grid.ctypes.data, *self.grid.shape, self.pal.ctypes.data)

    def shot(self, path, cam, look, fov, mood, size=(1600, 900), spp=24, exposure=1.0, fog=1.0, paint=None):
        """paint(image): draws on the finished picture before it is saved."""
        d, sun, zen, hor, fg, amb, blk, exp, stars, aur = MOODS[mood]
        d = np.array(d) / np.linalg.norm(d)
        if fov <= 0:
            stars = aur = 0
        s = np.array([*cam, *look, fov, *d, *sun, *zen, *hor, fg * fog, amb, blk, exp * exposure, stars, aur, self.ground_y,
                      *linear((225, 236, 246))], dtype=np.float32)
        w, h = size
        out = np.zeros((h, w, 3), dtype=np.float32)
        lib().render(s.ctypes.data, w, h, spp, out.ctypes.data)
        # glow: the bright part, blurred at quarter size
        hot = np.clip(out - 0.9, 0, 3) / 3
        small = Image.fromarray((np.sqrt(hot) * 255).astype(np.uint8)).resize((w // 4, h // 4), Image.BOX)
        glow = sum(np.asarray(small.filter(ImageFilter.GaussianBlur(r)).resize((w, h), Image.BICUBIC), dtype=np.float32)
                   for r in (2, 7, 18)) / 3 / 255
        out += glow ** 2 * 1.6
        x = out * 0.8
        x = (x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14)
        im = Image.fromarray((np.clip(x, 0, 1) ** (1 / 2.2) * 255).astype(np.uint8))
        if paint:
            im = paint(im)
        im.save(path, quality=90)
        return im
