#!/usr/bin/env python3
"""Shows what a terrain tile sheet looks like in a dive, without the game.

    python preview_terrain.py terrain_water.png out.png            (a water shaft)
    python preview_terrain.py terrain_lava.png out.png --lava      (a lava channel with standing rocks)

It lays a sample shaft out of 8 px blocks and picks a tile for every rock block by the same rules as the game
(see gen_terrain_tiles.py for the sheet's layout): rows 0-1 by which sides are open, row 2 for shelf tops, row 3
inside the rock (one block in / deep), row 4 the floor. The picture is 4x, nearest neighbour.
"""
import random, sys
from PIL import Image

T, COLS, ROWS, SCALE = 8, 20, 34, 4
FLOOR_Y = (ROWS - 3) * T + 4          # like the game: the floor does not start on a block line

def scene(lava, rng):
    solid = [[False] * COLS for _ in range(ROWS)]
    shelf = [False] * ROWS
    left, right = 4, 15
    lefts, rights = [], []
    for r in range(ROWS):
        if r % 3 == 0:
            left = max(2, min(6, left + rng.choice((-1, 0, 0, 1))))
            right = max(13, min(17, right + rng.choice((-1, 0, 0, 1))))
        l, rt = (2, 17) if lava else (left, right)
        if lava and r % 5 == 0:
            l, rt = l + rng.choice((0, 1)), rt - rng.choice((0, 1))
        lefts.append(l)
        rights.append(rt)
        for c in range(COLS):
            solid[r][c] = c < l or c > rt
    if not lava:
        for top, side, reach in ((6, 0, 3), (13, 1, 4), (20, 0, 2), (25, 1, 3)):   # shelves jutting into the shaft
            for r in range(top, top + 2):
                for k in range(reach - (0 if r == top else 1)):
                    c = (lefts[top] + k) if side == 0 else (rights[top] - k)
                    solid[r][c] = True
            shelf[top] = True
        for r in range(9, 12):                                                      # a cove cut into the left wall
            for c in range(lefts[r] - 2, lefts[r]):
                solid[r][c] = False
    else:
        for top, c0, w, h in ((5, 6, 6, 4), (14, 9, 7, 5), (23, 5, 5, 3)):         # standing rocks, corners cut
            for r in range(top, top + h):
                cut = 1 if r in (top, top + h - 1) else 0
                for c in range(c0 + cut, c0 + w - cut):
                    solid[r][c] = True
    return solid, shelf

def render(sheet_path, out_path, lava):
    sheet = Image.open(sheet_path).convert("RGBA")
    assert sheet.size[0] * 5 == sheet.size[1] * 16, f"the sheet must be 16 x 5 tiles (64 x 20), this one is {sheet.size}"
    sheet = sheet.resize((128, 40), Image.NEAREST)  # drawn at 8 px a tile
    rng = random.Random(7)
    solid, shelf = scene(lava, rng)
    is_solid = lambda r, c: r >= 0 and (r >= ROWS or c < 0 or c >= COLS or solid[r][c])
    img = Image.new("RGBA", (COLS * T, ROWS * T))
    px = img.load()
    for y in range(ROWS * T):                                                        # the water / lava behind
        t = y / (ROWS * T)
        a, b = ((0xF0, 0x7A, 0x1E), (0x2A, 0x0A, 0x04)) if lava else ((0x3F, 0x76, 0xE4), (0x04, 0x0A, 0x1A))
        col = tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(3)) + (255,)
        for x in range(COLS * T):
            px[x, y] = col
    def tile(col, row):
        return sheet.crop((col * T, row * T, col * T + T, row * T + T))
    for r in range(ROWS):
        for c in range(COLS):
            wy = r * T
            floor = wy + T / 2 >= FLOOR_Y and not solid[min(r, ROWS - 1)][c] if r < ROWS else False
            h = rng.randrange(1 << 16)
            if wy + T / 2 >= FLOOR_Y and not (c < 2 or c > 17):
                # the floor: its first row starts at FLOOR_Y, so only the top of that tile shows
                top = wy - T < FLOOR_Y - T / 2 or wy <= FLOOR_Y
                t = tile((h % 8) if top else 8 + h % 8, 4)
                y0 = max(wy, FLOOR_Y)
                img.alpha_composite(t.crop((0, 0, T, wy + T - y0)), (c * T, y0))
                continue
            if not is_solid(r, c):
                continue
            below_floor = lambda rr, cc: rr * T + T / 2 >= FLOOR_Y
            s = lambda rr, cc: is_solid(rr, cc) or below_floor(rr, cc)
            mask = (0 if s(r - 1, c) else 1) | (0 if s(r, c + 1) else 2) | (0 if s(r + 1, c) else 4) | (0 if s(r, c - 1) else 8)
            if mask:
                t = tile(mask, 2 if (mask & 1 and shelf[r]) else h % 2)
            else:
                near = any(not s(r + j, c + i) for i in (-1, 0, 1) for j in (-1, 0, 1))
                near2 = any(not s(r + j, c + i) for i in range(-2, 3) for j in range(-2, 3))
                t = tile(0, h % 2) if near else tile(h % 8 if near2 else 8 + h % 8, 3)
            img.alpha_composite(t, (c * T, wy))
    img.resize((img.width * SCALE, img.height * SCALE), Image.NEAREST).save(out_path)

if __name__ == "__main__":
    render(sys.argv[1], sys.argv[2], "--lava" in sys.argv)
