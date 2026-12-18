#!/usr/bin/env python3
"""Softens a terrain tile sheet: neighbouring pixel colours are blended a little, so the grain is less hard.

    python soften_tiles.py tiles/terrain_water_hard.png ../common/resources/assets/salvagefishing/textures/gui/terrain_water.png
    python soften_tiles.py tiles/terrain_lava_hard.png  ../common/resources/assets/salvagefishing/textures/gui/terrain_lava.png
    (optional third argument: how much, 0..1, default 1)

Always start from the hard sheets in tools/tiles/ (the ones Codex drew): softening a sheet twice blurs it twice.

Each 8 x 8 tile is blurred on its own (a 3 x 3 weighted average: 1-2-1 across and down), so no colour leaks in
from the tile next to it on the sheet. Only the colours change: which pixels are see-through (the worn corners)
stays exactly as it was, and see-through pixels are left out of the averages.
"""
import sys
import numpy as np
from PIL import Image

T = 8


def soften(src, dst, amount=1.0):
    img = np.asarray(Image.open(src).convert("RGBA")).astype(np.float64)
    out = img.copy()
    k = np.array([1.0, 2.0, 1.0])
    for ty in range(0, img.shape[0], T):
        for tx in range(0, img.shape[1], T):
            tile = img[ty:ty + T, tx:tx + T]
            solid = (tile[..., 3] > 0).astype(np.float64)
            if solid.sum() == 0:
                continue
            rgb = np.pad(tile[..., :3] * solid[..., None], ((1, 1), (1, 1), (0, 0)), mode="edge")
            wgt = np.pad(solid, 1, mode="edge")
            acc = np.zeros((T, T, 3))
            tot = np.zeros((T, T))
            for dy in range(3):
                for dx in range(3):
                    w = k[dy] * k[dx]
                    acc += w * rgb[dy:dy + T, dx:dx + T]
                    tot += w * wgt[dy:dy + T, dx:dx + T]
            blur = acc / np.maximum(tot, 1e-9)[..., None]
            mixed = tile[..., :3] * (1 - amount) + blur * amount
            out[ty:ty + T, tx:tx + T, :3] = np.where(solid[..., None] > 0, mixed, tile[..., :3])
    Image.fromarray(np.clip(np.rint(out), 0, 255).astype(np.uint8), "RGBA").save(dst)


if __name__ == "__main__":
    soften(sys.argv[1], sys.argv[2], float(sys.argv[3]) if len(sys.argv) > 3 else 1.0)
