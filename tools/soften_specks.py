"""Softens the dark specks of a terrain sheet (4 px tiles): each speck gives a bit of its darkness to the plain rock
next to it, inside its own tile. Light edges, black undersides and transparent corners stay as they are.
Run once on a sheet: python3 tools/soften_specks.py in.png out.png"""
import sys
from PIL import Image
import numpy as np
KEEP, SPREAD = 0.55, 0.17   # how much of its darkness a speck keeps; how much each plain neighbour takes on


def soften(a, T=4):
    out = a.astype(float).copy()
    lum = a[..., :3].astype(int).sum(2)
    for ty in range(0, a.shape[0], T):
        for tx in range(0, a.shape[1], T):
            row, col = ty // T, tx // T
            half = 0 if tx < a.shape[1] // 2 else a.shape[1] // 2          # rows 3 and 4 hold two kinds of tile
            band = a[ty:ty + T] if row < 3 else a[ty:ty + T, half:half + a.shape[1] // 2]
            px = [tuple(p) for p in band.reshape(-1, 4) if p[3]]
            body = np.array(max(set(px), key=px.count))
            under = row < 3 and col & 4                                    # open below: its bottom line is the underside
            for y in range(ty, ty + T - (1 if under else 0)):
                for x in range(tx, tx + T):
                    if not a[y, x, 3] or lum[y, x] >= body[:3].astype(int).sum():
                        continue
                    dark = a[y, x, :3].astype(float) - body[:3]
                    out[y, x, :3] = body[:3] + dark * KEEP
                    for ny, nx in ((y - 1, x), (y + 1, x), (y, x - 1), (y, x + 1)):
                        if ty <= ny < ty + T and tx <= nx < tx + T and (a[ny, nx] == body).all():
                            out[ny, nx, :3] = np.minimum(out[ny, nx, :3], body[:3] + dark * SPREAD)
    return np.rint(out).clip(0, 255).astype(np.uint8)


if __name__ == '__main__':
    Image.fromarray(soften(np.array(Image.open(sys.argv[1]).convert('RGBA')))).save(sys.argv[2], optimize=True)
