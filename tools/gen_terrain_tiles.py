#!/usr/bin/env python3
"""Paints the FIRST version of the dive's terrain tile sheets: textures/gui/terrain_water.png and terrain_lava.png.

These reproduce the rock the game used to paint in code (4 x 4 "texels" of 2 px per 8 px block, a little grain, lit
tops, softer sides, dark undersides, worn outer corners, darker inside), so that the look didn't change the day the
game switched to tiles. Codex and Jake redraw the sheets from here.

RE-RUNNING THIS OVERWRITES THE SHEETS IN USE, which are no longer this script's output: Codex redrew them on
2026-12-17 and Jake may edit them by hand. Pass an output folder to try things out:  gen_terrain_tiles.py /tmp/x

THE SHEET: painted at 128 x 40 px and saved at half that (64 x 20, tiles of 4 x 4), 16 columns x 5 rows.
  Rows 0 and 1  rock that touches open water / lava: two versions of each tile (the game picks one per block).
                COLUMN = WHICH SIDES ARE OPEN: add 1 if open above, 2 if open on the right, 4 if open below,
                8 if open on the left. So column 0 = no open side (touches only at a corner), column 1 = open above,
                column 3 = open above and right (an outer corner), column 15 = open all round (a lone block).
  Row 2         the same, for a block whose top is a shelf that catches rest on (brighter top). Only the columns
                with "open above" (the odd ones) are used.
  Row 3         inside the rock: columns 0-7 one block in (8 versions), columns 8-15 deep inside (8 versions).
  Row 4         the floor at the bottom of the shaft: columns 0-7 its top (8 versions), columns 8-15 under the top.
Transparent pixels stay see-through in game (worn corners).
"""
import random, sys
from PIL import Image

T, TX = 8, 2
UP, RIGHT, DOWN, LEFT = 1, 2, 4, 8

def rgb(v):
    return ((v >> 16) & 255, (v >> 8) & 255, v & 255)

def lerp(a, b, t):
    return tuple(int(round(a[i] + (b[i] - a[i]) * t)) for i in range(3))

BLACK, WHITE = (0, 0, 0), (255, 255, 255)

THEMES = {
    "water": dict(mid=rgb(0x173A8A), bottom=rgb(0x040A1A), light=rgb(0x6FA8F0),
                  sand=rgb(0xC9B784), sand_dark=rgb(0xB09E6C), sand_light=rgb(0xDCCB98), sand_top=rgb(0xE6D8A8)),
    "lava": dict(mid=rgb(0xA8360C), bottom=rgb(0x2A0A04), light=rgb(0xFFB238),
                 sand=rgb(0x3A2620), sand_dark=rgb(0x2A1A16), sand_light=rgb(0x5A3424), sand_top=rgb(0x6A3A22)),
}

def rock_tile(th, mask, depth, shelf, rng):
    rock_lit, rock = lerp(th["mid"], BLACK, 0.35), lerp(th["mid"], BLACK, 0.55)
    rock_deep = lerp(th["bottom"], BLACK, 0.65)
    rim, rim_side, under = lerp(th["light"], rock, 0.5), lerp(th["light"], rock, 0.75), lerp(rock, BLACK, 0.5)
    base = rock_lit if depth == 1 else rock if depth == 2 else rock_deep
    up, right, down, left = mask & UP, mask & RIGHT, mask & DOWN, mask & LEFT
    tex = [[base] * 4 for _ in range(4)]
    for _ in range(4):  # grain: a few texels lighter or darker, never a corner
        u, v = rng.randrange(4), rng.randrange(4)
        if u in (0, 3) and v in (0, 3):
            continue
        tex[v][u] = lerp(base, BLACK, 0.18) if rng.random() < 0.5 else lerp(base, rim_side, 0.25)
    if up:
        for u in range(4):
            tex[0][u] = lerp(rim, WHITE, 0.25) if shelf else rim
    if left:
        for v in range(1 if up else 0, 3 if down else 4):
            tex[v][0] = rim_side
    if right:
        for v in range(1 if up else 0, 3 if down else 4):
            tex[v][3] = rim_side
    if down:
        for u in range(4):
            tex[3][u] = under
    # worn corners: an outer corner (open on both sides of it) loses its texel
    if up and left: tex[0][0] = None
    if up and right: tex[0][3] = None
    if down and left: tex[3][0] = None
    if down and right: tex[3][3] = None
    return tex

def sand_tile(th, top, rng):
    tex = [[th["sand"]] * 4 for _ in range(4)]
    for _ in range(7):
        u, v = rng.randrange(4), rng.randrange(4)
        tex[v][u] = th["sand_dark"] if rng.random() < 0.5 else th["sand_light"]
    if top:
        tex[0] = [th["sand_top"]] * 4
    return tex

def put(img, col, row, tex):
    px = img.load()
    for v in range(4):
        for u in range(4):
            c = tex[v][u]
            if c is None:
                continue
            for a in range(TX):
                for b in range(TX):
                    px[col * T + u * TX + a, row * T + v * TX + b] = c + (255,)

def sheet(name):
    th = THEMES[name]
    img = Image.new("RGBA", (16 * T, 5 * T), (0, 0, 0, 0))
    for mask in range(16):
        put(img, mask, 0, rock_tile(th, mask, 1, False, random.Random(1000 + mask)))
        put(img, mask, 1, rock_tile(th, mask, 1, False, random.Random(2000 + mask)))
        if mask & UP:
            put(img, mask, 2, rock_tile(th, mask, 1, True, random.Random(3000 + mask)))
    for k in range(8):
        put(img, k, 3, rock_tile(th, 0, 2, False, random.Random(4000 + k)))
        put(img, 8 + k, 3, rock_tile(th, 0, 3, False, random.Random(5000 + k)))
        put(img, k, 4, sand_tile(th, True, random.Random(6000 + k)))
        put(img, 8 + k, 4, sand_tile(th, False, random.Random(7000 + k)))
    return img

if __name__ == "__main__":
    out = sys.argv[1] if len(sys.argv) > 1 else "common/resources/assets/salvagefishing/textures/gui"
    for name in THEMES:
        sheet(name).resize((64, 20), 0).save(f"{out}/terrain_{name}.png")
