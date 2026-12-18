#!/usr/bin/env python3
"""Paints the first version of the void dive's tile sheet (textures/gui/void_tiles.png).

The sheet is 192 x 144: cells of 48 x 48, 4 columns x 3 rows. Row 0 = large meteors, row 1 = medium, row 2 = small;
each column is a different rock. The game draws a cell centred on the meteor and turns it as the meteor spins, so
keep each rock centred in its cell. Sizes the game collides with (radius from the cell's centre): large 18, medium
12, small 7 px.

Style: the same as the dive's rock walls, at half their block size so a rock can be round: 4 px blocks of 2 px texels, a little grain, the top faces lit, the sides
less, the underside dark, darker toward the middle, outer corners losing a texel.

RE-RUNNING THIS OVERWRITES THE SHEET IN USE, which is no longer this script's output: Codex redrew it on
2026-12-17 and Jake may edit it by hand. Pass another file name to try things out.
"""
import random, sys
from PIL import Image

CELL, T = 48, 2
ROCK_LIT, ROCK, ROCK_DEEP = (0x5A, 0x52, 0x6E), (0x45, 0x3E, 0x57), (0x33, 0x2D, 0x42)
RIM, RIM_SIDE, UNDER = (0x9C, 0x86, 0xD0), (0x6E, 0x5E, 0x92), (0x22, 0x1F, 0x2B)
PIT, PIT_LIP = (0x29, 0x24, 0x35), (0x74, 0x69, 0x8C)

def shade(c, k):
    return tuple(max(0, min(255, int(v * k))) for v in c)

def blocks(rng, n, block, radius):
    """An n x n grid of blocks (each `block` px): a lumpy disc, its edge pushed in and out round the rock."""
    import math
    c = (n - 1) / 2
    lobes = [rng.uniform(0.82, 1.08) for _ in range(7)]
    def edge(a):
        t = (a + math.pi) / (2 * math.pi) * len(lobes)
        k, f = int(t) % len(lobes), t - int(t)
        return radius * (lobes[k] * (1 - f) + lobes[(k + 1) % len(lobes)] * f)
    g = [[False] * n for _ in range(n)]
    for j in range(n):
        for i in range(n):
            g[j][i] = math.hypot(i - c, j - c) <= edge(math.atan2(j - c, i - c))
    # no nubs: a block needs two neighbours to stay
    for _ in range(3):
        for j in range(n):
            for i in range(n):
                if g[j][i]:
                    nb = sum(0 <= i + a < n and 0 <= j + b < n and g[j + b][i + a] for a, b in ((1, 0), (-1, 0), (0, 1), (0, -1)))
                    if nb < 2:
                        g[j][i] = False
    return g

def paint(img, ox, oy, rng, n, block, radius):
    g = blocks(rng, n, block, radius)
    per = block // T
    size = n * block
    x0, y0 = ox + (CELL - size) // 2, oy + (CELL - size) // 2
    has = lambda i, j: 0 <= i < n and 0 <= j < n and g[j][i]
    deep = lambda i, j: all(has(i + a, j + b) for a in (-2, 0, 2) for b in (-2, 0, 2))
    px = img.load()
    solid = {}
    for j in range(n):
        for i in range(n):
            if not g[j][i]:
                continue
            up, down, left, right = has(i, j - 1), has(i, j + 1), has(i - 1, j), has(i + 1, j)
            edge = not (up and down and left and right)
            inner2 = all(has(i + a, j + b) for a in (-1, 0, 1) for b in (-1, 0, 1))
            base = ROCK_LIT if edge else (ROCK_DEEP if inner2 and deep(i, j) else ROCK)
            for v in range(per):
                for u in range(per):
                    # outer corners lose a texel
                    if (u == 0 and v == 0 and not up and not left) or (u == per - 1 and v == 0 and not up and not right) \
                            or (u == 0 and v == per - 1 and not down and not left) or (u == per - 1 and v == per - 1 and not down and not right):
                        continue
                    c = base
                    if v == 0 and not up:
                        c = RIM
                    elif v == per - 1 and not down:
                        c = UNDER
                    elif (u == 0 and not left) or (u == per - 1 and not right):
                        c = RIM_SIDE
                    else:
                        roll = rng.random()
                        if roll < 0.10:
                            c = shade(base, 1.16)
                        elif roll < 0.22:
                            c = shade(base, 0.86)
                    solid[(i * per + u, j * per + v)] = c
    # one or two pits on the bigger rocks: a dark 2 x 2 texel hollow with a lighter lower lip
    inner = [k for k in solid if all((k[0] + a, k[1] + b) in solid for a in range(-1, 4) for b in range(-1, 4))]
    for _ in range(0 if n < 6 else 1 if n < 9 else 2):
        if not inner:
            break
        cx, cy = rng.choice(inner)
        for a in range(2):
            for b in range(2):
                solid[(cx + a, cy + b)] = PIT
            solid[(cx + a, cy + 2)] = PIT_LIP
        inner = [k for k in inner if abs(k[0] - cx) > 4 or abs(k[1] - cy) > 4]
    for (tx, ty), c in solid.items():
        for a in range(T):
            for b in range(T):
                px[x0 + tx * T + a, y0 + ty * T + b] = c + (255,)

def main(out):
    img = Image.new("RGBA", (CELL * 4, CELL * 3), (0, 0, 0, 0))
    for col in range(4):
        paint(img, col * CELL, 0, random.Random(100 + col), 10, 4, 4.9)          # large: about 40 px across
        paint(img, col * CELL, CELL, random.Random(200 + col), 7, 4, 3.3)        # medium: about 26 px
        paint(img, col * CELL, CELL * 2, random.Random(300 + col), 5, 4, 2.35)   # small: about 16 px
    img.save(out)

if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else "common/resources/assets/salvagefishing/textures/gui/void_tiles.png")
