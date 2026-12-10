"""Textures for the Capital's wall (docs/capital-plan.md): pixel art in the game's 16-texels-per-block scale.

Rampart Ashlar is one 128 x 128 picture of large coursed stones over 8 x 8 blocks; each block shows the part its
position picks (capital/CapitalBlocks), so the stones run across block edges and the wall shows no grid. Its top is a
128 x 128 picture of flagstones the same way. The rest are ordinary 16 x 16 textures.

Rampart Ashlar Weathered and Mossy are the same picture grimy and mossy (the lower wall and its foot); Capital Pennant the flag cloth; Capital Banner the great hanging banner's cloth, rod and icon.

Run: python scripts/draw_capital_blocks.py [preview]   (writes the textures; "preview" also draws a wall elevation
to docs/concept/capital_wall_textures.png)
"""
import json
import math
import random
import sys
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
TEX = ROOT / "src/main/resources/assets/mechanical/textures/block/capital"

# a cool grey limestone, darkest first; WARM is the same with a little ochre, for a stone here and there
STONE = [(50, 50, 57), (68, 69, 77), (88, 89, 97), (106, 107, 114), (123, 124, 130), (140, 141, 146), (158, 159, 163), (176, 177, 180)]
WARM = [(56, 52, 52), (76, 71, 68), (97, 91, 86), (116, 110, 103), (133, 127, 119), (150, 144, 135), (167, 161, 152), (183, 178, 170)]
# a sandy stone, rarer still, for a warm note across the wall at a distance
OCHRE = [(58, 53, 46), (80, 74, 64), (102, 95, 83), (122, 114, 100), (140, 132, 117), (157, 149, 133), (173, 165, 149), (188, 181, 166)]
MORTAR = (52, 52, 58)
# the nobles' pale limestone, warm white, darkest first; its joints a soft grey, not the wall's dark mortar
NOBLE = [(116, 110, 101), (139, 133, 123), (160, 154, 144), (179, 174, 164), (195, 191, 182), (208, 205, 197), (220, 217, 210), (231, 229, 223)]
NOBLE_MORTAR = (148, 143, 134)
# the castle's blackened stone, blue-black like the guards' steel, darkest first; gold for its gilded band
ROYAL = [(19, 20, 27), (27, 28, 37), (35, 37, 47), (43, 45, 57), (51, 54, 67), (60, 63, 77), (70, 74, 89), (83, 87, 103)]
ROYAL_MORTAR = (14, 14, 19)
GILT = [(112, 76, 18), (168, 120, 30), (212, 166, 52), (244, 212, 104)]
LICHEN = [(96, 106, 84), (118, 128, 98)]
SLATE = [(30, 34, 48), (40, 46, 63), (52, 60, 80), (64, 74, 97), (78, 90, 114), (96, 108, 132), (116, 128, 150)]


def blank(w, h, colour=MORTAR):
    return Image.new("RGBA", (w, h), colour + (255,))


def put(img, x, y, c):
    w, h = img.size
    img.putpixel((x % w, y % h), tuple(c) + (255,) if len(c) == 3 else c)


def smooth_noise(rng, w, h, cell):
    """Value noise that wraps at w x h, 0..1."""
    gw, gh = max(1, w // cell), max(1, h // cell)
    g = [[rng.random() for _ in range(gw)] for _ in range(gh)]

    def at(x, y):
        fx, fy = x / cell, y / cell
        x0, y0 = int(fx), int(fy)
        tx, ty = fx - x0, fy - y0
        tx, ty = tx * tx * (3 - 2 * tx), ty * ty * (3 - 2 * ty)
        a, b = g[y0 % gh][x0 % gw], g[y0 % gh][(x0 + 1) % gw]
        c, d = g[(y0 + 1) % gh][x0 % gw], g[(y0 + 1) % gh][(x0 + 1) % gw]
        return (a * (1 - tx) + b * tx) * (1 - ty) + (c * (1 - tx) + d * tx) * ty
    return at


def stone_face(img, rng, x0, y0, w, h, tone, pal, noise, chips=True, bevel=True, chunky=False):
    """One dressed stone, w x h texels including its mortar on the right and bottom (img wraps): a broad soft cloud of
    tone over it, faint diagonal tooling from the mason's chisel, a lit arris top and left and a shadow under its foot
    two texels deep, so each stone stands a little proud of its sunk joints."""
    fw, fh = w - 1, h - 1
    slope = rng.choice((1, -1))
    for y in range(fh):
        for x in range(fw):
            if chunky:  # the game's own way: blotches two texels across, few tones, a one-texel bevel
                t = tone + (noise((x0 + x) // 2 * 2, (y0 + y) // 2 * 2) - 0.5) * 1.5
                t += 1.0 if y == 0 else 0.5 if x == 0 else 0
                t -= 1.0 if y == fh - 1 or x == fw - 1 else 0
                put(img, x0 + x, y0 + y, pal[max(0, min(len(pal) - 1, round(t)))])
                continue
            t = tone + (noise(x0 + x, y0 + y) - 0.5) * 1.2
            r = rng.random()
            if r < 0.025:
                t -= 1
            elif r < 0.04:
                t += 1
            if (x + slope * y) % 3 == 0 and 1 < x < fw - 2 and 1 < y < fh - 2 and rng.random() < 0.55:
                t -= 0.5  # tooling
            if bevel:
                if y == 0:
                    t += 1.5
                elif x == 0:
                    t += 0.8
                if y == fh - 1:
                    t -= 1.5
                elif y == fh - 2:
                    t -= 0.5
                if x == fw - 1:
                    t -= 1.0
            put(img, x0 + x, y0 + y, pal[max(0, min(len(pal) - 1, round(t)))])
    if chips:  # a knocked corner or two, and a pit
        for cx, cy in ((0, 0), (fw - 1, 0), (0, fh - 1), (fw - 1, fh - 1)):
            if rng.random() < 0.22:
                put(img, x0 + cx, y0 + cy, MORTAR)
        if rng.random() < 0.45 and fw > 4 and fh > 4:
            px, py = x0 + rng.randrange(2, fw - 2), y0 + rng.randrange(2, fh - 2)
            put(img, px, py, pal[max(0, round(tone) - 2)])
            put(img, px + 1, py, pal[max(0, round(tone) - 1)])


def joints(rng, total, lo, hi, avoid=(), gap=5):
    """Stone lengths in one course, wrapping at total; the joints keep gap texels from those in ``avoid``."""
    for _ in range(500):
        start = rng.randrange(total)
        cuts, pos = [], start
        while True:
            n = rng.randint(lo, hi)
            if pos + n - start > total - lo:
                break
            pos += n
            cuts.append(pos % total)
        cuts = [start % total] + cuts
        if all(min(abs(a - b), total - abs(a - b)) >= gap for a in cuts for b in avoid):
            return sorted(cuts)
    return sorted(cuts)


N = 128  # the pattern: 8 x 8 blocks


def ashlar(weathering=0, courses=(16, 14, 18, 16, 15, 17, 16, 16), lengths=(18, 36), chunky=False, cell=7):
    """N x N: eight courses of big stones, 14 to 18 texels high. ``weathering`` 1 or 2: the same stones (same joints,
    so they meet seamlessly on a course line) grimy (1, the lower wall: darkened, damp streaks, a little moss) or
    mossy (2, the foot: darker, streaked, moss in the joints, on the ledges and in cushions)."""
    rng = random.Random(24)
    img = blank(N, N)
    noise = smooth_noise(rng, N, N, cell)
    hue = random.Random(5)  # its own draws, so the share of warm stones does not move the joints
    y, prev = 0, ()
    for h in courses:
        cuts = joints(rng, N, lengths[0], lengths[1], prev, gap=3 if lengths[0] < 14 else 5)
        for a, b in zip(cuts, cuts[1:] + [cuts[0] + N]):
            r = hue.random()
            pal = OCHRE if r < 0.03 else WARM if r < 0.11 else STONE
            tones = (2.4, 2.9, 3.3, 3.7, 4.0, 4.2, 4.5, 4.9, 5.3, 5.8) if pal is STONE else (3.0, 3.4, 3.8, 4.2)  # warm ones never the brightest
            stone_face(img, rng, a, y, b - a, h, rng.choice(tones), pal, noise, chips=not chunky, chunky=chunky)
        prev, y = cuts, y + h
    # a few long hairline cracks that cross a stone, and lichen low on two stones
    for sx, sy, n in ():
        x = sx
        for k in range(n):
            put(img, x, sy + k, STONE[1])
            x += rng.choice((-1, 0, 0, 1))
    for cx, cy in ((22, 44), (109, 124)):
        for _ in range(9):
            put(img, cx + rng.randint(-3, 3), cy + rng.randint(-1, 1), rng.choice(LICHEN))
    return weather(img, weathering) if weathering else img


MOSS = [(58, 76, 46), (78, 98, 56), (100, 120, 68)]


def noble_ashlar():
    """N x N: the nobles' town houses, finely coursed pale limestone: sixteen courses of half-block stones, 16 to 32
    texels long, in running bond; each stone lit along its top arris and shadowed at its foot, thin soft joints."""
    rng = random.Random(31)
    img = blank(N, N, NOBLE_MORTAR)
    noise = smooth_noise(rng, N, N, 6)
    y, prev = 0, ()
    for h in (8,) * 16:
        cuts = joints(rng, N, 16, 32, prev, gap=4)
        for a, b in zip(cuts, cuts[1:] + [cuts[0] + N]):
            stone_face(img, rng, a, y, b - a, h, rng.choice((4.4, 4.8, 5.1, 5.4, 5.7)), NOBLE, noise, chips=False)
        prev, y = cuts, y + h
    return img


def noble_dressed():
    """16 x 16: one big dressed block of the same stone for quoins, lintels, sills and cornices: a drafted margin
    two texels in, a lit arris top and left, a soft joint right and bottom."""
    rng = random.Random(32)
    img = blank(16, 16, NOBLE_MORTAR)
    noise = smooth_noise(rng, 16, 16, 4)
    stone_face(img, rng, 0, 0, 16, 16, 5.6, NOBLE, noise, chips=False)
    for i in range(2, 13):  # the drafted margin: a fine sunk line round the face
        for x, y in ((i, 2), (2, i), (i, 12), (12, i)):
            if 2 <= x <= 12 and 2 <= y <= 12:
                put(img, x, y, NOBLE[4] if y == 12 or x == 12 else NOBLE[7])
    return img


def royal_ashlar():
    """N x N: the castle's walls, the rampart's big stones in blackened blue-black stone: eight courses 14 to 18 texels
    high, each stone its own tone, lit along its top arris, the joints near black."""
    rng = random.Random(41)
    img = blank(N, N, ROYAL_MORTAR)
    noise = smooth_noise(rng, N, N, 7)
    y, prev = 0, ()
    for h in (16, 14, 18, 16, 15, 17, 16, 16):
        cuts = joints(rng, N, 18, 36, prev, gap=5)
        for a, b in zip(cuts, cuts[1:] + [cuts[0] + N]):
            stone_face(img, rng, a, y, b - a, h, rng.choice((2.6, 3.0, 3.3, 3.6, 3.9, 4.2, 4.5, 4.9)), ROYAL, noise)
        prev, y = cuts, y + h
    return img


def royal_dressed(gilt=False):
    """16 x 16: one big dressed block of the castle's stone with a drafted margin; ``gilt``: a gilded fillet across its
    middle, for string courses."""
    rng = random.Random(42)
    img = blank(16, 16, ROYAL_MORTAR)
    noise = smooth_noise(rng, 16, 16, 4)
    stone_face(img, rng, 0, 0, 16, 16, 5.2, ROYAL, noise, chips=False)
    for i in range(2, 13):
        for x, y in ((i, 2), (2, i), (i, 12), (12, i)):
            if 2 <= x <= 12 and 2 <= y <= 12:
                put(img, x, y, ROYAL[2] if y == 12 or x == 12 else ROYAL[7])
    if gilt:
        for x in range(16):
            put(img, x, 5, ROYAL[1])
            put(img, x, 6, GILT[3] if x % 5 == 1 else GILT[2])
            put(img, x, 7, GILT[2] if x % 4 else GILT[1])
            put(img, x, 8, GILT[1])
            put(img, x, 9, GILT[0])
            put(img, x, 10, ROYAL[1])
    return img


def royal_leaded():
    """16 x 16: the castle's clear leaded glass: gilded leads in small lozenges, the glass itself almost nothing (a faint
    cool sheen, a glint here and there), so the room behind shows through. Tiles in both directions."""
    rng = random.Random(43)
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y in range(16):
        for x in range(16):
            u, v = (x + y) % 8, (x - y) % 8
            if u == 0 or v == 0:
                img.putpixel((x, y), (228, 186, 84, 255) if (x + 3 * y) % 5 else (168, 122, 44, 255))
            elif u == 1 and v in (2, 3) and rng.random() < 0.6:
                img.putpixel((x, y), (246, 250, 255, 190))
            else:
                img.putpixel((x, y), (214, 232, 246, 112))
    return img


# the Magic Guild's stone: pale moon-white with a lilac cast, darkest first; its joints a soft lilac grey; silver for
# its runed fillet, violet for its veins, roof tiles and crystal
ARCANE = [(120, 115, 140), (144, 139, 163), (165, 161, 183), (184, 180, 200), (200, 197, 214), (214, 212, 226), (226, 225, 236), (237, 236, 245)]
ARCANE_MORTAR = (134, 127, 156)
SILVER = [(78, 84, 104), (122, 130, 152), (164, 172, 192), (240, 244, 252)]
VEIN = [(150, 118, 196), (176, 152, 212)]
VIOLET = [(30, 18, 54), (42, 26, 74), (56, 36, 96), (72, 48, 120), (90, 62, 144), (112, 82, 168), (138, 108, 192)]
CRYSTAL = [(48, 16, 92), (72, 28, 132), (100, 44, 172), (132, 68, 208), (166, 104, 234), (202, 152, 248), (232, 204, 255), (252, 244, 255)]


def arcane_ashlar():
    """N x N: the Magic Guild's walls, pale moon-white stone with a lilac cast: tall courses of long stones banded with
    thin ones, fine soft joints, and a faint violet vein wandering across a stone here and there."""
    rng = random.Random(61)
    img = blank(N, N, ARCANE_MORTAR)
    noise = smooth_noise(rng, N, N, 7)
    y, prev = 0, ()
    for h in (20, 12, 21, 11, 20, 12, 21, 11):
        cuts = joints(rng, N, 18, 34, prev, gap=5)
        for a, b in zip(cuts, cuts[1:] + [cuts[0] + N]):
            stone_face(img, rng, a, y, b - a, h, rng.choice((3.9, 4.3, 4.6, 4.9, 5.2, 5.5)), ARCANE, noise, chips=False)
        prev, y = cuts, y + h
    for sx, sy, n, lean in ((9, 3, 13, 1), (70, 37, 15, -1), (112, 66, 14, 1), (38, 99, 16, -1), (96, 4, 9, -1)):
        x = sx  # a vein: a thin broken thread, stopped at the joints so it stays inside its stone
        for k in range(n):
            if img.getpixel((x % N, (sy + k) % N))[:3] == ARCANE_MORTAR:
                break
            if rng.random() < 0.85:
                put(img, x, sy + k, VEIN[0] if rng.random() < 0.35 else VEIN[1])
            x += lean * rng.choice((0, 1, 1))
    return img


def arcane_dressed(silver=False):
    """16 x 16: one big dressed block of the guild's stone with a drafted margin; ``silver``: a silver fillet across its
    middle engraved with four small runes, violet in the cuts, for string courses."""
    rng = random.Random(62)
    img = blank(16, 16, ARCANE_MORTAR)
    noise = smooth_noise(rng, 16, 16, 4)
    stone_face(img, rng, 0, 0, 16, 16, 5.3, ARCANE, noise, chips=False)
    for i in range(2, 13):
        for x, y in ((i, 2), (2, i), (i, 12), (12, i)):
            if 2 <= x <= 12 and 2 <= y <= 12:
                put(img, x, y, ARCANE[2] if y == 12 or x == 12 else ARCANE[7])
    if silver:
        glyphs = [("X..", "XX.", "X.X", "X.."), (".X.", "XXX", ".X.", ".X."), ("X.X", ".X.", ".X.", "X.X"), ("XX.", ".X.", ".X.", ".XX")]
        for x in range(16):
            put(img, x, 4, ARCANE[1])
            put(img, x, 5, SILVER[3] if x % 5 != 3 else SILVER[2])
            for y in (6, 7, 8, 9):
                put(img, x, y, SILVER[2])
            put(img, x, 10, SILVER[1])
            put(img, x, 11, SILVER[0])
        for g, glyph in enumerate(glyphs):
            for gy, line in enumerate(glyph):
                for gx, ch in enumerate(line):
                    if ch == "X":
                        put(img, g * 4 + gx, 6 + gy, (150, 108, 222) if (gx, gy) == (1, 1) else (74, 62, 118))
    return img


def arcane_leaded():
    """16 x 16: the guild's leaded glass: silver cames in small lozenges, the quarries a soft violet, every other one
    paler, a glint here and there. Tiles in both directions."""
    rng = random.Random(63)
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y in range(16):
        for x in range(16):
            u, v = (x + y) % 8, (x - y) % 8
            if u == 0 or v == 0:
                img.putpixel((x, y), (222, 228, 240, 255) if (x + 3 * y) % 5 else (138, 146, 170, 255))
            elif u == 1 and v in (2, 3) and rng.random() < 0.6:
                img.putpixel((x, y), (250, 244, 255, 190))
            elif ((x + y) // 8 + (x - y) // 8) % 2:
                img.putpixel((x, y), (176, 138, 236, 128))
            else:
                img.putpixel((x, y), (212, 190, 246, 112))
    return img


def arcane_crystal():
    """16 x 16: a block of glowing violet crystal: angular facets, each shading along its own lean from deep violet to a
    bright edge, white glints where facets meet. Tiles in both directions."""
    rng = random.Random(64)
    seeds = [(3, 2, 2.4, 1, 1), (11, 3, 4.1, -1, 1), (7, 9, 3.2, 1, -1), (14, 11, 2.2, 1, 1), (2, 12, 4.4, -1, -1)]

    def cell(x, y):
        best = None
        for i, (sx, sy, *_) in enumerate(seeds):
            dx, dy = min((x - sx) % 16, (sx - x) % 16), min((y - sy) % 16, (sy - y) % 16)
            d = max(dx, dy) + 0.5 * min(dx, dy) + 0.01 * i  # an eight-sided measure: straight and diagonal facet edges
            if best is None or d < best[0]:
                best = (d, i)
        return best[1]
    img = blank(16, 16, CRYSTAL[2])
    for y in range(16):
        for x in range(16):
            i = cell(x, y)
            sx, sy, tone, lx, ly = seeds[i]
            ox, oy = (x - sx + 8) % 16 - 8, (y - sy + 8) % 16 - 8
            t = tone + (ox * lx + oy * ly) * 0.14  # each facet shades gently along its own lean
            if cell(x, y - 1) != i or cell(x - 1, y) != i:
                t = max(t + 1.0, 4.6)  # the lit arris of a facet
            elif cell(x, y + 1) != i or cell(x + 1, y) != i:
                t -= 1.0
            put(img, x, y, CRYSTAL[max(0, min(6, round(t)))])
    for x, y in ((12, 4), (3, 13)):  # a glint in the two brightest facets
        put(img, x, y, CRYSTAL[7])
        for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            put(img, x + dx, y + dy, CRYSTAL[6])
    return img


MOONBARK = [(92, 88, 114), (120, 116, 144), (148, 145, 170), (176, 174, 196), (202, 200, 218), (224, 223, 236)]
MOONLEAF = [(48, 26, 94), (70, 38, 130), (94, 54, 164), (120, 76, 194), (150, 104, 220), (184, 142, 240), (216, 190, 252)]


def moonwood():
    """16 x 16: the bark of the Magic Guild's trees: pale silver in long upright plates with dark seams between, and thin
    veins of violet light climbing through the seams. Tiles in both directions."""
    rng = random.Random(71)
    img = blank(16, 16, MOONBARK[2])
    coarse, fine = smooth_noise(rng, 16, 16, 4), smooth_noise(rng, 16, 16, 2)
    lean = [rng.choice((-1, 0, 0, 1)) for _ in range(16)]
    seams = [1, 5, 8, 12, 15]
    for y in range(16):
        shift = sum(lean[:y]) // 4
        for x in range(16):
            col = (x + shift) % 16
            t = 2.2 + 2.4 * coarse(col * 1.0, y * 0.35 % 16) + 1.1 * fine(x, y) - 0.6
            if col in seams:
                t -= 1.8
            elif (col - 1) % 16 in seams:
                t += 0.7  # the plate's lit edge
            put(img, x, y, MOONBARK[max(0, min(5, int(t)))])
    for col, start, length in ((5, 2, 9), (12, 9, 10)):  # the veins
        for k in range(length):
            y = (start + k) % 16
            x = (col - sum(lean[:y]) // 4 + (1 if k in (3, 4, 7) else 0)) % 16
            put(img, x, y, CRYSTAL[5] if k % 4 == 1 else CRYSTAL[4] if k % 2 else CRYSTAL[3])
    return img


def moonleaf(bloom=False):
    """16 x 16, see-through between the leaves: small pointed leaves in violets, the upper ones catching light; with
    ``bloom`` pale gold star flowers among them. Tiles in both directions."""
    rng = random.Random(72)
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    density, tone = smooth_noise(rng, 16, 16, 4), smooth_noise(rng, 16, 16, 2)
    for y in range(16):
        for x in range(16):
            d = density(x, y) * 0.6 + rng.random() * 0.4
            if d < 0.3:
                continue
            t = 1.0 + 3.6 * tone(x, y) + (1.2 if (x + 2 * y) % 5 == 0 else 0) - (1.0 if (x * 3 + y) % 7 == 0 else 0)
            put(img, x, y, MOONLEAF[max(0, min(5, int(t)))])
    for _ in range(5):
        put(img, rng.randrange(16), rng.randrange(16), MOONLEAF[6])
    if bloom:
        for cx, cy in ((3, 3), (11, 7), (6, 13)):
            for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                put(img, cx + dx, cy + dy, (255, 236, 190))
            put(img, cx, cy, (255, 255, 250))
            put(img, cx + 1, cy + 1, MOONLEAF[6])
    return img

# the Melee Guild's stone: a rough cool grey rubble, darkest first, with rust-warm stones mixed in; a lighter cut stone
# for its quoins and sills; dark wrought iron for its bands; deep red-brown for its roof tiles
MARTIAL = [(36, 38, 44), (51, 54, 61), (67, 70, 78), (83, 87, 94), (99, 103, 110), (115, 119, 125), (132, 135, 140), (149, 152, 156)]
MARTIAL_WARM = [(42, 39, 39), (59, 54, 53), (77, 70, 68), (94, 87, 82), (110, 102, 96), (126, 118, 110), (142, 133, 124), (157, 148, 138)]
MARTIAL_MORTAR = (33, 33, 37)
MARTIAL_CUT = [(62, 63, 68), (80, 81, 86), (99, 100, 105), (117, 118, 122), (134, 135, 138), (150, 151, 153), (166, 167, 168), (181, 182, 182)]
IRON = [(18, 19, 23), (30, 32, 38), (46, 49, 56), (68, 72, 80), (98, 103, 112)]
OXBLOOD = [(36, 15, 13), (52, 22, 18), (70, 30, 24), (90, 40, 31), (110, 51, 38), (130, 64, 47), (150, 81, 59)]
OXBLOOD_SOOT = [tuple(int(v * 0.86) for v in c) for c in OXBLOOD]  # one tile in a few is sootier, one weathered paler: no even plane
OXBLOOD_PALE = [(int(r * 0.97 + 10), int(g * 1.05 + 9), int(b * 1.05 + 8)) for r, g, b in OXBLOOD]


def martial_rubble():
    """N x N: the Melee Guild's walls, rough coursed rubble: twelve uneven courses of short stones in the game's own
    chunky hand, cool grey with every fourth or fifth stone a rust-warm one, dark sunk joints, a small stone wedged in
    here and there."""
    rng = random.Random(81)
    img = blank(N, N, MARTIAL_MORTAR)
    noise = smooth_noise(rng, N, N, 5)
    hue = random.Random(82)
    y, prev = 0, ()
    for h in (10, 12, 9, 11, 13, 9, 10, 12, 9, 11, 10, 12):
        cuts = joints(rng, N, 7, 17, prev, gap=3)
        for a, b in zip(cuts, cuts[1:] + [cuts[0] + N]):
            warm = hue.random() < 0.16
            pal = MARTIAL_WARM if warm else MARTIAL
            tone = hue.choice((3.0, 3.4, 3.8, 4.1) if warm else (2.3, 2.8, 3.2, 3.6, 4.0, 4.4, 4.9))
            stone_face(img, rng, a, y, b - a, h, tone, pal, noise, chips=False, chunky=True)
            if b - a >= 12 and h >= 11 and hue.random() < 0.4:  # a pinning stone: the lower corner of a big one is its own small stone
                for yy in range(h - 5, h - 1):
                    put(img, a + 5, y + yy, MARTIAL_MORTAR)
                for xx in range(0, 6):
                    put(img, a + xx, y + h - 6, MARTIAL_MORTAR)
            for cx, cy in ((a, y), (b - 2, y), (a, y + h - 2), (b - 2, y + h - 2)):  # knocked corners: rubble is not squared
                if hue.random() < 0.5:
                    put(img, cx, cy, MARTIAL_MORTAR)
        prev, y = cuts, y + h
    return img


def martial_dressed():
    """N x N: the Melee Guild's cut stone, connected by position like the rubble: eight courses a block high of big
    plain stones two blocks long or so, the joints staggered, a thin dark joint between stones only: a quoin, a bay's
    front or a kerb reads as masonry, not as one framed tile a block."""
    rng = random.Random(83)
    img = blank(N, N, MARTIAL_MORTAR)
    noise = smooth_noise(rng, N, N, 6)
    hue = random.Random(87)
    prev = ()
    for row in range(8):
        cuts = joints(rng, N, 26, 38, prev, gap=6)
        for a, b in zip(cuts, cuts[1:] + [cuts[0] + N]):
            stone_face(img, rng, a, row * 16, b - a, 16, hue.choice((3.5, 3.8, 4.0, 4.3)), MARTIAL_CUT, noise, chips=False, bevel=False)
        prev = cuts
    return img


def martial_cut(band=False):
    """16 x 16: the same cut stone without a joint, for the slabs, stairs and walls that sit with it;
    ``band``: a dark wrought-iron band across its middle, a round-headed rivet every four texels."""
    rng = random.Random(83)
    img = blank(16, 16, MARTIAL_MORTAR)
    noise = smooth_noise(rng, 16, 16, 4)
    stone_face(img, rng, 0, 0, 17, 17, 3.9, MARTIAL_CUT, noise, chips=False, bevel=False)
    if band:
        for x in range(16):
            put(img, x, 4, MARTIAL_CUT[1])
            put(img, x, 5, IRON[3])
            for y in (6, 7, 8, 9):
                put(img, x, y, IRON[2] if (x * 7 + y * 3) % 5 else IRON[1])
            put(img, x, 10, IRON[1])
            put(img, x, 11, IRON[0])
        for x in (1, 5, 9, 13):
            put(img, x, 7, IRON[4])
            put(img, x + 1, 7, IRON[3])
            put(img, x, 8, IRON[3])
            put(img, x + 1, 8, IRON[0])
    return img


def martial_iron():
    """16 x 16: a plate of dark wrought iron, hammered, a raised rim and a rivet in each corner: finials, straps."""
    rng = random.Random(84)
    img = blank(16, 16, IRON[0])
    noise = smooth_noise(rng, 16, 16, 4)
    for y in range(16):
        for x in range(16):
            t = 1.9 + (noise(x // 2 * 2, y // 2 * 2) - 0.5) * 1.6 + (rng.random() < 0.08) * rng.choice((-1, 1))
            edge = min(x, y, 15 - x, 15 - y)
            if edge == 0:
                t = 3 if y == 0 or x == 0 else 0
            elif edge == 1:
                t = 2.6 if y == 1 or x == 1 else 1
            put(img, x, y, IRON[max(0, min(4, round(t)))])
    for x, y in ((3, 3), (11, 3), (3, 11), (11, 11)):
        put(img, x, y, IRON[4])
        put(img, x + 1, y, IRON[3])
        put(img, x, y + 1, IRON[3])
        put(img, x + 1, y + 1, IRON[0])
    return img


def martial_panel():
    """16 x 16: the guild's wainscot: a dark oak panel of three upright boards in a frame, a rail over it with two iron
    studs, a shadow under the rail and along the foot. Tiles sideways (a stile where two meet) and stacks in tiers."""
    rng = random.Random(88)
    oak = [(40, 31, 25), (54, 42, 34), (68, 54, 43), (82, 66, 52), (98, 80, 63)]
    img = blank(16, 16, oak[2])
    noise = smooth_noise(rng, 16, 16, 3)
    for y in range(16):
        for x in range(16):
            t = 2.0 + (noise(x, y * 0.3 % 16) - 0.5) * 1.6 + (rng.random() < 0.1) * rng.choice((-1, 1))
            if y <= 2:                                   # the rail
                t += 1.0 if y == 0 else 0.3 if y == 1 else -0.6
            elif x in (0, 15):                           # the stiles
                t += 0.5
            elif y == 3 or x in (1, 14) or y == 15:      # the frame's shadow round the field
                t -= 1.4
            elif x in (5, 10):                           # the boards' seams
                t -= 1.0
            elif x in (6, 11):
                t += 0.4
            put(img, x, y, oak[max(0, min(4, round(t)))])
    for x in (3, 11):                                    # the studs
        put(img, x, 0, IRON[4])
        put(img, x + 1, 0, IRON[3])
        put(img, x, 1, IRON[2])
        put(img, x + 1, 1, IRON[0])
    return img


def martial_leaded():
    """16 x 16: the guild's window: clear glass in small lead lozenges behind an iron grille of two upright bars and
    one across. Tiles in both directions."""
    rng = random.Random(85)
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y in range(16):
        for x in range(16):
            u, v = (x + y) % 8, (x - y) % 8
            if x in (4, 11):
                img.putpixel((x, y), IRON[2] + (255,) if y % 4 else IRON[3] + (255,))
            elif x in (5, 12):
                img.putpixel((x, y), IRON[0] + (255,))
            elif y == 7:
                img.putpixel((x, y), IRON[3] + (255,))
            elif y == 8:
                img.putpixel((x, y), IRON[1] + (255,))
            elif u == 0 or v == 0:
                img.putpixel((x, y), (108, 112, 122, 255) if (x + 3 * y) % 5 else (78, 82, 92, 255))
            elif u == 1 and v in (2, 3) and rng.random() < 0.5:
                img.putpixel((x, y), (244, 248, 252, 170))
            else:
                img.putpixel((x, y), (206, 222, 232, 96))
    return img


def darker(c, k=1):
    """The colour k steps down its own palette (STONE or WARM), or itself if it is in neither."""
    for pal in (STONE, WARM, OCHRE):
        if tuple(c[:3]) in pal:
            return pal[max(0, pal.index(tuple(c[:3])) - k)]
    return tuple(c[:3])


def weather(img, level):
    rng = random.Random(77)
    heavy = level >= 2
    noise = smooth_noise(rng, N, N, 8)
    out = img.copy()
    for y in range(N):
        for x in range(N):
            c = img.getpixel((x, y))[:3]
            if c == MORTAR:
                if rng.random() < (0.45 if heavy else 0.08):
                    put(out, x, y, rng.choice(MOSS[:2]))
                continue
            n = noise(x, y)
            k = (1 if n < 0.62 else 2) if heavy else (1 if n > 0.45 else 0)
            put(out, x, y, darker(c, k))
            above = img.getpixel((x, (y - 1) % N))[:3]
            if above == MORTAR and rng.random() < (0.75 if heavy else 0.12):  # moss on the top edge of each stone
                put(out, x, y, rng.choice(MOSS))
    for _ in range(46 if heavy else 34):  # damp streaks running down from the joints
        x, y = rng.randrange(N), rng.randrange(N)
        for k in range(rng.randint(5, 22)):
            c = out.getpixel((x, (y + k) % N))[:3]
            if c not in MOSS and c != MORTAR:
                put(out, x, y + k, darker(c))
    for _ in range(40 if heavy else 0):  # cushions of moss creeping out of the joints
        cx, cy = rng.randrange(N), rng.randrange(N)
        for _ in range(rng.randint(8, 18)):
            put(out, cx + rng.randint(-3, 3), cy + rng.randint(-2, 1), rng.choice(MOSS))
    return out


def pennant():
    """16 x 16: the left half deep blue cloth with faint folds, the right half gold for the stripe and finial."""
    blue = [(18, 28, 70), (26, 40, 96), (34, 52, 122), (46, 68, 148)]
    gold = [(150, 104, 28), (196, 146, 44), (232, 190, 74), (250, 224, 128)]
    rng = random.Random(61)
    img = blank(16, 16)
    for y in range(16):
        for x in range(16):
            if x < 8:
                t = 2 + (1 if y % 5 == 1 else 0) - (1 if y % 5 == 3 else 0) - (rng.random() < 0.08)
                put(img, x, y, blue[max(0, min(3, t))])
            else:
                t = 2 - (1 if y % 4 == 3 else 0) + (rng.random() < 0.15)
                put(img, x, y, gold[max(0, min(3, t))])
    return img


def pennant_cloth():
    """40 x 24, drawn on the waving pennant (client/PennantRenderer): deep blue cloth with soft folds and a gold stripe,
    tapering from the pole to a swallow tail; outside the cloth transparent."""
    blue = [(18, 28, 70), (26, 40, 96), (34, 52, 122), (46, 68, 148)]
    gold = [(150, 104, 28), (196, 146, 44), (232, 190, 74), (250, 224, 128)]
    rng = random.Random(62)
    img = Image.new("RGBA", (40, 24), (0, 0, 0, 0))
    for x in range(40):
        half = 12 - x * 0.16                       # tapering
        for y in range(24):
            d = abs(y - 11.5)
            if d > half or x >= 30 and d < (x - 29) * 0.75:  # outside, or in the swallow tail's notch
                continue
            if d < 1.6:
                t = 2 - (1 if x % 7 == 3 else 0) + (rng.random() < 0.15)
                c = gold[max(0, min(3, t))]
            else:
                t = 2 + (1 if x % 9 in (1, 2) else 0) - (1 if x % 9 in (5, 6) else 0) - (rng.random() < 0.08)
                c = blue[max(0, min(3, t))]
            img.putpixel((x, y), c + (255,))
    for y in range(24):                            # a hem along the pole
        if img.getpixel((0, y))[3]:
            img.putpixel((0, y), gold[1] + (255,))
    return img


# the great hanging banner (client/CapitalBannerRenderer): the pennant's blue and gold, a shade deeper for a big cloth
BANNER_BLUE = [(10, 15, 40), (14, 22, 58), (20, 31, 78), (27, 41, 100), (36, 54, 126), (48, 70, 150)]
BANNER_GOLD = [(96, 64, 18), (140, 96, 26), (186, 138, 42), (226, 182, 70), (248, 220, 124)]


def banner_cloth(wb, hb, k):
    """wb x hb blocks at 16 texels a block, hung from its rod: deep blue cloth in soft folds, a sleeve over the rod with a
    gold stitch, a gold braid down the edges and round the pointed foot with a tassel at the point, a gold rule inside
    it, the Capital Emblem laid on as it is at k texels a pixel (capital_emblem.py, never redrawn), a band of gold
    lozenges under it, a chain of small lozenges down the field and a chevron over the point; outside it clear."""
    from capital_emblem import COLOURS, EMBLEM
    B, G = BANNER_BLUE, BANNER_GOLD
    W, H = 16 * wb, 16 * hb
    rng = random.Random(70 + wb)
    img = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    cx = (W - 1) / 2
    point, tassel = round(W * 0.55), 9 if wb > 3 else 7
    body = H - point - tassel                      # where the foot starts narrowing to its point
    slope = point / math.hypot(point, W / 2)       # a texel across the slanted edge
    sleeve = 7
    ey, ex = sleeve + 5, (W - 16 * k) // 2
    band = ey + 16 * k + 4
    bh = 2 * k + 2                                 # the lozenge band's height between its rules
    chev = 7 + 3 * k                               # the chevron's distance in from the slanted edges

    def vdist(x, y):                               # in from the slanted edges of the foot (texels)
        half = (W / 2) * (1 - (y - body + 0.5) / point)
        return (half - abs(x - cx)) * slope

    def edge(x, y):
        return min(x, W - 1 - x, vdist(x, y) if y >= body - W else 99)

    for y in range(H):
        for x in range(W):
            if y >= body + point or vdist(x, y) < 0:
                continue
            e = edge(x, y)
            if e < 2:                              # a twisted gold cord
                c = G[1 + int(e) + ((x + y + (2 if e >= 1 else 0)) // 2) % 2]
            elif e < 3:
                c = B[0]
            elif y < sleeve:                       # the sleeve folded over the rod, a stitch along its hem
                c = B[1] if y in (0, sleeve - 2) else B[2]
                if y == sleeve - 1:
                    c = G[2] if x % 3 != 2 else B[1]
            elif y == sleeve:
                c = B[1]
            elif abs(e - (6 + k // 2)) < 0.5 and y > sleeve + 2:
                c = G[1]                           # the inner rule
            else:
                fold = math.sin(2 * math.pi * x / 16 + 0.6) + 0.5 * math.sin(2 * math.pi * x / 37 + 1.9)
                t = 3.2 + 0.75 * fold - 0.6 * y / H - (0.4 if (x + y) % 2 == 0 and rng.random() < 0.3 else 0)
                c = B[max(1, min(5, round(t)))]
                # a band of lozenges between two gold rules under the emblem
                if y in (band, band + bh):
                    c = G[2]
                elif band < y < band + bh:
                    r, sp = k + 1, 2 * k + 4
                    dx = (x - cx + 0.5) % sp - sp / 2
                    d = abs(dx) + abs(y - (band + bh / 2))
                    if d <= r - 1:
                        c = G[4] if d < 0.6 else G[3]
                    elif d <= r:
                        c = G[1]
                # a chevron over the point, and a chain of lozenges down the field between
                v = vdist(x, y)
                if y >= body - W / 2 and abs(v - chev) < 0.55:
                    c = G[2]
                top, bottom = band + bh + 8, body + point - chev / slope - 10
                for i in range(3):
                    ly = top + (bottom - top) * (i + 0.5) / 3
                    d = abs(x - cx) + abs(y - ly)
                    if d <= k:
                        c = G[3] if d > 0.6 else G[4]
                    elif d <= k + 1:
                        c = G[1]
            img.putpixel((x, y), c + (255,))
    # the emblem as it is, k texels a pixel, a shadow under its lower right as embroidery stands off the cloth
    for py, row in enumerate(EMBLEM):
        for px_, ch in enumerate(row):
            if ch == ".":
                continue
            for dy in range(k):
                for dx in range(k):
                    sx, sy = ex + px_ * k + dx + 1, ey + py * k + dy + 1
                    if img.getpixel((sx, sy))[:3] not in [COLOURS[c] for c in COLOURS] and img.getpixel((sx, sy))[3]:
                        img.putpixel((sx, sy), B[0] + (255,))
    for py, row in enumerate(EMBLEM):
        for px_, ch in enumerate(row):
            if ch != ".":
                for dy in range(k):
                    for dx in range(k):
                        img.putpixel((ex + px_ * k + dx, ey + py * k + dy), COLOURS[ch] + (255,))
    # the tassel at the point: a gold knob and its strands
    tip = body + point
    for y in range(tip - 1, H):
        for x in range(W):
            d = abs(x - cx)
            if y < tip + 2 and d <= 1.6:
                img.putpixel((x, y), (G[3] if y == tip else G[2]) + (255,))
            elif y >= tip + 2 and d <= 1.6 + (y - tip) * 0.25 and (y < H - 1 or int(x) % 2 == 0):
                img.putpixel((x, y), (G[2] if int(x - cx + 8) % 2 == 0 else G[1]) + (255,))
    return img


def banner_rod():
    """16 x 16 parts for the banner's rod (client/CapitalBannerRenderer): dark oak along rows 0..3, gold at x 0..7 and
    wrought iron at x 8..15 in rows 4..7."""
    wood = [(44, 28, 16), (58, 38, 22), (74, 50, 30), (92, 64, 38)]
    iron = [(34, 34, 40), (50, 50, 58), (70, 70, 80), (94, 94, 104)]
    rng = random.Random(71)
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for x in range(16):
        for y in range(4):
            t = (2 if y in (1, 2) else 1) + (1 if y == 1 and rng.random() < 0.5 else 0) - (1 if rng.random() < 0.12 else 0)
            put(img, x, y, wood[max(0, min(3, t))])
        for y in range(4, 8):
            put(img, x, y, (BANNER_GOLD[4 if y == 5 else 3 if y == 4 else 2] if x < 8 else iron[3 - abs(y - 5) - (rng.random() < 0.2)]))
    return img


def banner_item():
    """16 x 16 icon: the banner on its rod, the emblem's crowned tower small on it."""
    rows = [
        "................",
        ".GGwwwwwwwwwwGG.",
        "...EssssssssE...",
        "...EBBBBBBBBE...",
        "...EBGBGGBGBE...",
        "...EBGGGGGGBE...",
        "...EBBmmmmBBE...",
        "...EBBmkkmBBE...",
        "...EBBmkkmBBE...",
        "...EBBBBBBBBE...",
        "...EmGmGmGmGE...",
        "...EBBBBBBBBE...",
        "...EBBBBBBBBE...",
        "....EBBBBBBE....",
        ".....EBBBBE.....",
        "......EGGE......",
    ]
    col = {"G": BANNER_GOLD[4], "E": BANNER_GOLD[2], "m": BANNER_GOLD[3], "w": (74, 50, 30), "s": BANNER_BLUE[1], "k": (14, 12, 22)}
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch == "B":
                img.putpixel((x, y), BANNER_BLUE[4 if x == 4 else 2 if x == 11 else 3] + (255,))
            elif ch != ".":
                img.putpixel((x, y), col[ch] + (255,))
    return img


def window_glow():
    """16 x 16 leaded glass lit from within: warm amber quarries in a diamond lattice of dark lead, brightest low in the
    middle where the fire is."""
    amber = [(150, 74, 20), (196, 108, 30), (232, 150, 52), (250, 196, 96), (255, 230, 160)]
    lead = (46, 34, 26)
    rng = random.Random(83)
    img = blank(16, 16)
    for y in range(16):
        for x in range(16):
            if (x + y) % 6 == 0 or (x - y) % 6 == 0:
                put(img, x, y, lead)
                continue
            glow = 4.2 - abs(x - 7.5) * 0.28 - abs(y - 10) * 0.2 + rng.uniform(-0.6, 0.4)
            put(img, x, y, amber[max(0, min(4, round(glow)))])
    return img


def flagstones():
    """N x N top: worn rectangular flags in staggered rows."""
    rng = random.Random(7)
    img = blank(N, N)
    noise = smooth_noise(rng, N, N, 6)
    y, prev = 0, ()
    for h in (17, 15, 18, 14, 16, 16, 15, 17):
        cuts = joints(rng, N, 14, 28, prev, 4)
        for a, b in zip(cuts, cuts[1:] + [cuts[0] + N]):
            stone_face(img, rng, a, y, b - a, h, rng.choice((3.4, 3.8, 4.2, 4.6)), STONE, noise, bevel=False)
            # worn: a softer, lighter middle
            for k in range(rng.randint(3, 7)):
                put(img, a + rng.randint(2, max(2, b - a - 4)), y + rng.randint(2, h - 4), STONE[5])
        prev, y = cuts, y + h
    return img


def dressed(seed=3, tone=4.3):
    """16 x 16 smooth dressed stone with faint tooling: the corbels and the jambs of arrow loops."""
    rng = random.Random(seed)
    img = blank(16, 16)
    noise = smooth_noise(rng, 16, 16, 4)
    stone_face(img, rng, 0, 0, 16, 16, tone, STONE, noise, chips=False)
    for x in range(2, 14, 3):  # drafted tool lines
        for y in range(3, 13):
            if rng.random() < 0.35:
                put(img, x, y, STONE[round(tone) - 1])
    return img


def grain(img, rng, x0, y0, w, h, tone):
    """Weathered, grainy limestone, as busy as the game's own stones beside it: two-texel blotches, a heavy speckle,
    tooled grooves, pits with a lit lower lip."""
    noise = smooth_noise(rng, 16, 16, 4)
    for y in range(y0, y0 + h):
        for x in range(x0, x0 + w):
            t = tone + (noise(x // 2 * 2, y // 2 * 2) - 0.5) * 1.6
            r = rng.random()
            t += -1 if r < 0.13 else 1 if r < 0.26 else 1.8 if r < 0.28 else 0
            put(img, x, y, STONE[max(0, min(7, round(t)))])
    for _ in range(w * h // 50):  # short slanting chisel grooves, their lower side catching the light
        x, y = rng.randrange(x0 + 1, x0 + w - 2), rng.randrange(y0, y0 + h - 2)
        for k in range(2):
            put(img, x + k, y + k, STONE[3])
            put(img, x + k, y + k + 1, STONE[5])
    for _ in range(w * h // 64):
        x, y = rng.randrange(x0, x0 + w - 1), rng.randrange(y0, y0 + h - 1)
        put(img, x, y, STONE[2])
        put(img, x, y + 1, STONE[6])


def coping_side():
    """A moulded coping: a light arris and roll on top, a shadowed groove, then the plain face; one stone per block."""
    rng = random.Random(11)
    img = blank(16, 16)
    grain(img, rng, 0, 0, 16, 16, 4.2)
    for x in range(15):
        put(img, x, 0, STONE[rng.choice((5, 6, 6))])
        for y in (1, 2):
            put(img, x, y, STONE[rng.choice((4, 5, 5, 3))])
        put(img, x, 3, STONE[rng.choice((1, 2, 2))])
        put(img, x, 4, STONE[rng.choice((2, 3, 3))])
        put(img, x, 15, STONE[rng.choice((1, 2, 2))])
    for y in range(16):
        put(img, 15, y, STONE[rng.choice((1, 2, 2))])
    return img


def coping_top():
    """The top of a coping stone: grainy, its edges knocked about, dark joints."""
    rng = random.Random(12)
    img = blank(16, 16)
    grain(img, rng, 0, 0, 16, 16, 4.3)
    for i in range(15):  # a broken lit arris top and left, sunk joints right and bottom
        if rng.random() < 0.75:
            put(img, i, 0, STONE[rng.choice((5, 6))])
        if rng.random() < 0.65:
            put(img, 0, i, STONE[5])
    for i in range(16):
        put(img, 15, i, STONE[rng.choice((1, 2, 2))])
        put(img, i, 15, STONE[rng.choice((1, 2, 2))])
    for x, y in ((14, 3), (14, 4), (6, 14), (7, 14), (0, 0), (10, 0)):  # knocked edges
        put(img, x, y, STONE[2])
    return img


def merlon_face(left, right, top):
    """One course of big stones per block, the joints of the upper block (``top``) set over from the lower one; a free
    end of the merlon shows a dressed corner margin (``left``, ``right``)."""
    rng = random.Random(31 + left * 2 + right + top * 4)
    img = blank(16, 16)
    noise = smooth_noise(rng, 16, 16, 3)
    stone_face(img, rng, 5 if top else 11, 0, 16, 16, 3.9 if top else 4.3, STONE, noise)
    for side, x0 in ((left, 0), (right, 13)):
        if side:  # the quoin margin: a lighter drafted edge three texels wide
            for y in range(16):
                for x in range(x0, x0 + 3):
                    if y == 15:
                        continue
                    t = 5.2 + (noise(x, y) - 0.5) - (0.9 if (x == x0 + 2 and x0 == 0) or (x == x0 and x0 == 13) else 0)
                    put(img, x, y, STONE[max(0, min(7, round(t)))])
    return img


def merlon_cap():
    """The saddleback cap stone: light weathered top, a drip shadow under it."""
    rng = random.Random(41)
    img = blank(16, 16)
    noise = smooth_noise(rng, 16, 16, 4)
    for y in range(16):
        for x in range(16):
            t = 5.0 + (noise(x, y) - 0.5) * 1.4 + (rng.random() < 0.08) * rng.choice((-1, 1))
            if y == 0:
                t += 1
            if y >= 14:
                t = 2.4
            put(img, x, y, STONE[max(0, min(7, round(t)))])
    return img


def loop_stone():
    """The jambs round an arrow loop: dressed, with joints every half block."""
    img = dressed(17, 4.6)
    for x in range(16):
        put(img, x, 7, MORTAR)
        put(img, x, 15, MORTAR)
    return img


def corbel():
    img = dressed(21, 4.4)
    for x in range(16):
        put(img, x, 0, STONE[6])
        put(img, x, 15, STONE[2])
    return img


def slate(SLATE=SLATE, seed=51):
    """Fish-scale slates: rounded tails, each row half a slate over. Also the guild's violet tiles (its palette)."""
    rng = random.Random(seed)
    img = blank(16, 16, SLATE[0])
    for row in range(4):
        y0 = row * 4
        shift = 0 if row % 2 == 0 else 2
        for n in range(4):
            x0 = n * 4 + shift
            tone = rng.choice((2.6, 3.0, 3.4, 3.8))
            for dy in range(5):  # a slate is 4 wide and 5 tall, its rounded tail over the row below
                for dx in range(4):
                    if dy == 4 and dx in (0, 3):
                        continue
                    t = tone + (1.2 if dx == 0 else 0) - (1.3 if dy == 4 or dx == 3 else 0) - (0.6 if dy == 3 else 0)
                    if rng.random() < 0.1:
                        t += rng.choice((-1, 1))
                    put(img, x0 + dx, y0 + dy, SLATE[max(0, min(6, round(t)))])
    return img


def slate_top():
    rng = random.Random(52)
    img = blank(16, 16, SLATE[1])
    for y in range(16):
        for x in range(16):
            t = 2.4 + (rng.random() < 0.15) * rng.choice((-1, 1)) - (1 if y % 4 == 3 else 0)
            put(img, x, y, SLATE[max(0, min(6, round(t)))])
    return img


# the Cathedral's stone: warm ivory limestone, darkest first, its joints a soft umber; the black stone of its plinth and
# its black slates; the faith's deep crimson, ivory and amber glass in dark leads; a little dull gold
CATH = [(118, 104, 82), (143, 128, 103), (166, 151, 124), (186, 172, 145), (203, 190, 164), (217, 206, 182), (229, 220, 199), (240, 233, 215)]
CATH_MORTAR = (124, 110, 88)
CATH_DARK = [(22, 21, 24), (31, 30, 33), (41, 39, 42), (52, 50, 52), (64, 61, 62), (77, 73, 73), (91, 86, 85), (106, 101, 98)]
CATH_SLATE = [(13, 14, 18), (19, 20, 26), (26, 28, 35), (34, 36, 45), (43, 46, 56), (54, 57, 68), (67, 71, 83)]
CATH_SLATE_WET = [(int(r * 0.8), int(g * 0.84), int(b * 0.9)) for r, g, b in CATH_SLATE]
CATH_SLATE_GREY = [(r + 9, g + 10, b + 9) for r, g, b in CATH_SLATE]
CRIMSON = [(60, 6, 14), (92, 10, 22), (124, 16, 30), (156, 24, 38), (190, 40, 50)]
AMBER = [(150, 84, 14), (196, 124, 24), (232, 166, 44), (250, 206, 96)]
IVORY_GLASS = [(178, 166, 132), (212, 202, 168), (236, 228, 198), (250, 246, 226)]
DULL_GOLD = [(84, 60, 20), (124, 92, 30), (160, 124, 44), (196, 160, 70)]
LEAD = (24, 22, 26)


def cathedral_ashlar():
    """N x N: the Cathedral's walls: tall courses of long ivory stones with a thin weathered course between each pair,
    darker and browner, and rain stains running down from those courses over the stone below."""
    rng = random.Random(121)
    img = blank(N, N, CATH_MORTAR)
    noise = smooth_noise(rng, N, N, 8)
    y, prev = 0, ()
    for h in (21, 11, 22, 10, 20, 12, 21, 11):
        thin = h < 14
        cuts = joints(rng, N, 12 if thin else 22, 24 if thin else 44, prev, gap=4)
        for a, b in zip(cuts, cuts[1:] + [cuts[0] + N]):
            tone = rng.choice((2.2, 2.6, 3.0, 3.3)) if thin else rng.choice((4.6, 5.0, 5.3, 5.6, 5.9))
            stone_face(img, rng, a, y, b - a, h, tone, CATH, noise, chips=False)
        if thin:  # stains: the weathered course bleeds down over the pale stones under it
            for _ in range(14):
                x, n = rng.randrange(N), rng.randint(3, 9)
                for k in range(n):
                    px = img.getpixel((x % N, (y + h + k) % N))[:3]
                    if px in CATH and CATH.index(px) > 1:
                        put(img, x, y + h + k, CATH[CATH.index(px) - 1])
        prev, y = cuts, y + h
    return img


def cathedral_dressed(band=False):
    """16 x 16: one cut block of the ivory stone, a drafted margin; ``band``: a string course across it, a lit roll over
    a deep shadowed hollow."""
    rng = random.Random(122)
    img = blank(16, 16, CATH_MORTAR)
    noise = smooth_noise(rng, 16, 16, 4)
    stone_face(img, rng, 0, 0, 16, 16, 5.7, CATH, noise, chips=False)
    for i in range(2, 13):
        for x, y in ((i, 2), (2, i), (i, 12), (12, i)):
            if 2 <= x <= 12 and 2 <= y <= 12:
                put(img, x, y, CATH[4] if y == 12 or x == 12 else CATH[7])
    if band:
        for x in range(16):
            for y, t in ((4, 4), (5, 7), (6, 7), (7, 6), (8, 5), (9, 3), (10, 1), (11, 2), (12, 4)):
                put(img, x, y, CATH[t - (1 if t > 2 and (x * 7 + y) % 11 == 0 else 0)])
    return img


def cathedral_dark():
    """16 x 16: the plinth's black stone: two courses of weathered blocks, a pale bloom along their upper arrises."""
    rng = random.Random(123)
    img = blank(16, 16, CATH_DARK[0])
    noise = smooth_noise(rng, 16, 16, 4)
    for y0, cuts in ((0, (0, 9)), (8, (5, 16))):
        for a, b in zip(cuts, (cuts[1], cuts[0] + 16)):
            stone_face(img, rng, a, y0, b - a, 8, rng.choice((3.4, 3.9, 4.4)), CATH_DARK, noise, chips=False)
    return img


def cath_leads(img, rng, pal, seed_glint=0.12):
    """Leaded quarries over the whole picture: a lozenge lattice of dark lead, each quarry its own tone of the glass."""
    for y in range(16):
        for x in range(16):
            u, v = (x + y) % 8, (x - y) % 8
            if u == 0 or v == 0:
                img.putpixel((x, y), LEAD + (255,))
            else:
                q = ((x + y) // 8 * 3 + (x - y) // 8 * 5) % len(pal)
                t = max(0, min(len(pal) - 1, q - (1 if rng.random() < 0.18 else 0) + (1 if rng.random() < seed_glint else 0)))
                img.putpixel((x, y), pal[t] + (236,))
    return img


def cathedral_glass(pal, seed, eye=None):
    """16 x 16: the Cathedral's glass, thick with colour: lozenge quarries in dark leads, a lead border left and right
    (a light is one block wide); ``eye``: a small roundel of another glass in the middle."""
    rng = random.Random(seed)
    img = cath_leads(Image.new("RGBA", (16, 16), (0, 0, 0, 0)), rng, pal)
    for y in range(16):
        for x in (0, 15):
            img.putpixel((x, y), LEAD + (255,))
    if eye:
        for y in range(16):
            for x in range(16):
                d = math.hypot(x - 7.5, y - 7.5)
                if d < 3.2:
                    img.putpixel((x, y), eye[min(len(eye) - 1, int(3.4 - d))] + (240,))
                elif d < 4.2:
                    img.putpixel((x, y), LEAD + (255,))
    return img


def cathedral_tracery(part):
    """16 x 16, seen from the south (east on the right): stone bars four texels wide over crimson glass (amber in the
    quatrefoil). 0 a mullion, 1 an arch's haunch rising to the east and 2 to the west (stone outside the curve),
    3 a quatrefoil pierced in a stone field, 4 a transom, 5 a bar rising to the east and 6 to the west, 7 a light's
    pointed head."""
    rng = random.Random(130 + part)
    img = cath_leads(Image.new("RGBA", (16, 16), (0, 0, 0, 0)), rng, AMBER if part == 3 else CRIMSON)
    noise = smooth_noise(rng, 16, 16, 4)

    def depth(x, y):  # > 0 inside the stone, the distance to its edge; <= 0 glass
        cx, cy = x + 0.5, y + 0.5
        if part == 0:
            return 2 - abs(cx - 8)
        if part == 4:
            return 2 - abs(cy - 8)
        if part in (1, 2):
            d = math.hypot(cx - (16 if part == 1 else 0), cy - 16)
            return d - 12
        if part in (5, 6):
            return 2.2 - abs((cx - 8) + (cy - 8) * (1 if part == 5 else -1)) / 1.414
        if part == 7:
            return min(math.hypot(cx - 16, cy - 16), math.hypot(cx, cy - 16)) - 12.6 if cy < 13 else 1.5 - min(cx, 16 - cx)
        lobes = min(math.hypot(cx - 8 + dx, cy - 8 + dy) for dx, dy in ((3.2, 0), (-3.2, 0), (0, 3.2), (0, -3.2)))
        return min(lobes - 2.9, math.hypot(cx - 8, cy - 8) - 2.2)
    for y in range(16):
        for x in range(16):
            d = depth(x, y)
            if d <= 0:
                if d > -1:  # the glass's lead against the stone
                    img.putpixel((x, y), LEAD + (255,))
                continue
            t = 5.4 + (noise(x, y) - 0.5) * 1.4
            if d <= 1:  # the bar's moulded edge: lit where it faces up or west, shadowed otherwise
                t += 1.6 if depth(x, y - 1) <= 0 or depth(x - 1, y) <= 0 else -2.4
            elif d <= 2:
                t -= 0.6
            put(img, x, y, CATH[max(0, min(7, round(t)))])
    return img


def cathedral_pier(part):
    """16 x 16: a clustered pier seen from one side: a round core with three shafts standing off it, each lit on its
    left and shadowed on its right; 0 the moulded base on a dark plinth, 1 the shafts, 2 the capital of curled leaves
    under a square abacus."""
    rng = random.Random(140 + part)
    img = blank(16, 16, CATH[1])
    noise = smooth_noise(rng, 16, 16, 4)
    shaft = [(0, 4), (6, 4), (12, 4)]  # x0, width; the core shows between
    for y in range(16):
        for x in range(16):
            t = 3.2 + (noise(x, y) - 0.5)  # the core, in shadow between the shafts
            for x0, w in shaft:
                if x0 <= x < x0 + w:
                    t = (6.6, 5.8, 4.8, 3.6)[x - x0] + (noise(x, y) - 0.5) * 0.8
            if (x + 3 * y) % 23 == 0:
                t -= 0.6
            put(img, x, y, CATH[max(0, min(7, round(t)))])
    if part == 0:
        for x in range(16):
            for y, t in ((6, 3), (7, 7), (8, 6), (9, 4), (10, 2), (11, 6), (12, 5), (13, 3)):
                put(img, x, y, CATH[t - (1 if x % 5 == 4 else 0)])
            put(img, x, 14, CATH_DARK[5 if x % 6 else 4])
            put(img, x, 15, CATH_DARK[3])
    if part == 2:  # a deep square abacus, two tiers of broad curled leaves each casting a shadow, a necking roll
        leaf = ((2, 7, 7, 2), (5, 7, 6, 3), (4, 6, 5, 2), (1, 2, 2, 1))
        for x in range(16):
            for y, t in ((0, 7), (1, 7), (2, 6), (3, 1)):
                put(img, x, y, CATH[t])
            for y in range(4, 12):
                put(img, x, y, CATH[leaf[(y - 4) % 4][(x + (2 if y >= 8 else 0)) % 4]])
            for y, t in ((12, 7), (13, 5), (14, 1)):
                put(img, x, y, CATH[t])
    return img


def cathedral_rib():
    """16 x 16: a vault rib's stone, all sides alike: a deep roll moulding between two hollows, both ways (a cross of
    mouldings), so ribs running any way read as moulded."""
    rng = random.Random(151)
    img = blank(16, 16, CATH[3])
    prof = (2, 3, 5, 6, 7, 7, 6, 5, 4, 3, 2, 1, 2, 4, 5, 3)
    for y in range(16):
        for x in range(16):
            t = (prof[x] + prof[y]) / 2 + (0.6 if rng.random() < 0.08 else 0)
            put(img, x, y, CATH[max(0, min(7, round(t)))])
    return img


def cathedral_boss():
    """16 x 16: the keystone where ribs meet: a carved rosette of eight leaves, its heart dull gold, on crimson ground."""
    img = blank(16, 16, CATH[4])
    for y in range(16):
        for x in range(16):
            dx, dy = x - 7.5, y - 7.5
            d, a = math.hypot(dx, dy), math.atan2(dy, dx)
            if d < 2:
                c = DULL_GOLD[3 if dx + dy < -1 else 2 if d < 1.5 else 1]
            elif d < 6.2 + 1.0 * math.cos(a * 8):
                c = CATH[max(1, min(7, round(5.5 + 1.6 * math.cos(a * 8 + 0.9) - (d - 2) * 0.35 - (0.9 if dx + dy > 3 else 0))))]
            elif d < 7.6:
                c = CRIMSON[1 if (x + y) % 3 else 2]
            else:
                c = CATH[6 if y < 2 or x < 2 else 3]
            put(img, x, y, c)
    return img


def cathedral_floor(kind):
    """16 x 16: the church floor, polished: one square tile set on its corner with four corner pieces, a hair joint;
    0 ivory, 1 black, 2 crimson (the processional bands)."""
    rng = random.Random(160 + kind)
    pal = (CATH[3:], CATH_DARK[1:6], [(74, 12, 20), (96, 16, 26), (118, 22, 32), (138, 30, 40), (156, 42, 50)])[kind]
    joint = (CATH[1], CATH_DARK[0], (48, 8, 14))[kind]
    noise = smooth_noise(rng, 16, 16, 5)
    img = blank(16, 16, joint)
    for y in range(16):
        for x in range(16):
            if x == 15 or y == 15:
                continue
            inner = abs(x - 7) + abs(y - 7) <= 6
            if abs(x - 7) + abs(y - 7) == 7:
                continue  # the joint round the middle tile
            t = (3.0 if inner else 1.8) + (noise(x, y) - 0.5) * 1.6 + (0.9 if inner and abs(x - 7) + abs(y - 7) == 6 and x + y < 14 else 0)
            put(img, x, y, pal[max(0, min(len(pal) - 1, round(t)))])
    return img


def cathedral_paving(kind):
    """16 x 16: the close's paving, out in the weather: a long flag over a course of two short ones; 0 ivory, 1 black,
    2 ivory trodden grey, its joints filled with dirt and a crack through one flag."""
    rng = random.Random(170 + kind)
    pal = (CATH, CATH_DARK, CATH)[kind]
    img = blank(16, 16, (CATH[1], CATH_DARK[0], CATH[0])[kind])
    noise = smooth_noise(rng, 16, 16, 4)
    tones = ((4.4, 4.8, 5.2), (3.0, 3.5, 4.0), (2.8, 3.2, 3.6))[kind]
    for x0, y0, w, h in ((0, 0, 16, 10), (0, 10, 9, 6), (9, 10, 7, 6)):  # a long flag over a course of two short ones
        stone_face(img, rng, x0, y0, w, h, rng.choice(tones), pal, noise, chips=False, bevel=kind != 2)
    if kind == 2:
        for x, y in ((9, 1), (10, 2), (10, 3), (11, 4), (12, 5), (12, 6), (13, 7), (13, 8)):
            put(img, x, y, CATH[0])
    return img


def cathedral_carpet(kind):
    """16 x 16, seen from above with north up: the crimson runner woven into the floor. 0 its field (a small diaper of
    dull gold), 1 a border along the north side (black, a gold band, black), 2 borders north and west (a corner),
    3 borders north and south (a runner one block wide)."""
    rng = random.Random(190)
    noise = smooth_noise(rng, 16, 16, 4)
    img = blank(16, 16, CRIMSON[2])
    for y in range(16):
        for x in range(16):
            c = CRIMSON[2 if noise(x, y) < 0.6 else 3]
            if (x % 8, y % 8) in ((2, 2), (6, 6)):
                c = DULL_GOLD[2]
            elif (x + y) % 8 == 0 or (x - y) % 8 == 4:
                c = CRIMSON[1]
            put(img, x, y, c)
    band = [CATH_DARK[1], DULL_GOLD[3], DULL_GOLD[1], CATH_DARK[1]]
    sides = ((), ("n",), ("n", "w"), ("n", "s"))[kind]
    for i, c in enumerate(band):
        for t in range(16):
            if "n" in sides and ("w" not in sides or t >= i):
                put(img, t, i, c if not (i in (1, 2) and t % 4 == 1) else CRIMSON[3])
            if "s" in sides:
                put(img, t, 15 - i, c if not (i in (1, 2) and t % 4 == 1) else CRIMSON[3])
            if "w" in sides and t >= i:
                put(img, i, t, c if not (i in (1, 2) and t % 4 == 1) else CRIMSON[3])
    return img


def cathedral_inlay(kind):
    """16 x 16, north up: the crossing's floor of cut marbles round the sigil. 0 the ring's band (black, a gold line
    each side, crimson studs), 1 a diagonal ray (ivory and crimson from the south-west corner to the north-east),
    2 a ray pointing north (a long crimson point edged in gold on ivory), 3 a lozenge of crimson in black."""
    rng = random.Random(194 + kind)
    noise = smooth_noise(rng, 16, 16, 5)
    ivory, black = CATH[5:], CATH_DARK[1:5]
    img = blank(16, 16, black[1])
    for y in range(16):
        for x in range(16):
            n = noise(x, y)
            iv, bl, cr = ivory[min(2, int(n * 3))], black[min(3, int(n * 4))], CRIMSON[1 + min(2, int(n * 3))]
            if kind == 0:
                c = DULL_GOLD[2] if x in (2, 13) or y in (2, 13) else cr if 6 <= x <= 9 and 6 <= y <= 9 else bl
            elif kind == 1:
                d = abs(x - (15 - y))
                c = cr if d <= 2 else DULL_GOLD[2] if d == 3 else iv if d <= 6 else bl
            elif kind == 2:
                half = (y + 1) * 6 / 16
                d = abs(x - 7.5)
                c = cr if d < half - 1 else DULL_GOLD[2] if d < half else iv
            else:
                d = abs(x - 7.5) + abs(y - 7.5)
                c = cr if d < 5 else DULL_GOLD[2] if d < 6.5 else iv if d < 8 else bl
            put(img, x, y, c)
    return img


def cathedral_gravel():
    """16 x 16: raked chippings of the ivory stone: small pale stones of many tones, a dark gap here and there."""
    rng = random.Random(174)
    noise = smooth_noise(rng, 16, 16, 4)
    img = blank(16, 16, CATH[3])
    for y in range(16):
        for x in range(16):
            r = rng.random()
            t = 3.6 + (noise(x, y) - 0.5) * 1.4 + (1.6 if r > 0.86 else -2.2 if r < 0.1 else 0.8 if r > 0.6 else -0.6 if r < 0.3 else 0)
            put(img, x, y, CATH[max(0, min(len(CATH) - 1, round(t)))])
    return img


CATH_EARTH = [(58, 45, 31), (71, 56, 39), (84, 67, 47), (97, 79, 56), (110, 91, 66), (150, 136, 112)]


def cathedral_earth():
    """16 x 16: bare earth trodden hard under the yews: brown clods of a few tones, a pale chip of the stone now and then."""
    rng = random.Random(175)
    noise = smooth_noise(rng, 16, 16, 4)
    img = blank(16, 16, CATH_EARTH[2])
    for y in range(16):
        for x in range(16):
            r = rng.random()
            t = 2.2 + (noise(x, y) - 0.5) * 2.2 + (1 if r > 0.85 else -1 if r < 0.15 else 0)
            put(img, x, y, CATH_EARTH[5] if r > 0.985 else CATH_EARTH[max(0, min(4, round(t)))])
    return img


def path_fringe(base, seed, kind):
    """16 x 16, see-through but for the fringe a path block lays over the soil beside it (CapitalBlocks.PathBlock); the
    block's own edge is the picture's row 8 (edge) or the point (8, 8) (corners), the soil lies above it.
    ``edge``: over the block to the north, rows 0..7: the block's own stuff a ragged one to four texels deep along the
    line, wrapping east to west, then single stones thinning out. ``corner``: over the block to the north-east,
    columns 8..15 of rows 0..7: a little heap in the angle where two frayed sides meet. ``inner``: the same place, where
    the soil pokes into an angle of the path: filled a round six texels out, so the angle is a curve."""
    rng = random.Random(seed)
    src = base()
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    noise = smooth_noise(rng, 16, 16, 4)
    for y in range(8):
        for x in range(16) if kind == "edge" else range(8, 16):
            if kind == "edge":
                d = 7 - y  # texels out from the line
                reach = 0.6 + noise(x, 0) * 3.4
            else:
                d = math.hypot(x - 7.5, 7.5 - y)
                reach = (6.2 if kind == "inner" else 2.4) + (noise(x, y) - 0.5) * 1.6
            if d <= reach or rng.random() < 0.5 * max(0.0, 1 - (d - reach) / 4):
                img.putpixel((x, y), src.getpixel((x, (y + 8) % 16)))
    return img


def cathedral_louvre():
    """16 x 16: black slate slats (the model's boards take their rows from it)."""
    img = blank(16, 16, CATH_SLATE[0])
    for y in range(16):
        for x in range(16):
            put(img, x, y, CATH_SLATE[(5, 4, 3, 2, 1)[y % 5] - (1 if (x * 5 + y * 3) % 13 == 0 else 0)])
    return img


def cathedral_railing():
    """16 x 16, cut out: the ridge's cresting of black iron: a rail at the foot, an upright with a dull gold fleuron in
    the middle, trefoil loops either side that meet their neighbours'."""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    iron = [(16, 16, 20), (30, 30, 36), (48, 48, 56)]
    for x in range(16):
        put(img, x, 15, iron[1])
        put(img, x, 14, iron[2])
    for y in range(5, 14):
        put(img, 7, y, iron[2])
        put(img, 8, y, iron[0])
    for cx in (-0.5, 15.5):  # loops shared with the neighbours
        for y in range(16):
            for x in range(16):
                d = math.hypot(x - cx, y - 9.5)
                if 3.4 <= d < 4.6:
                    put(img, x, y, iron[2 if y < 9 else 1])
    for x, y, c in ((7, 1, 3), (8, 1, 2), (6, 2, 3), (7, 2, 3), (8, 2, 2), (9, 2, 1), (5, 3, 2), (6, 3, 3), (7, 3, 2), (8, 3, 2), (9, 3, 1), (10, 3, 1),
                    (7, 4, 2), (8, 4, 1), (7, 0, 3), (8, 0, 2)):
        put(img, x, y, DULL_GOLD[c])
    return img


def cathedral_door(part):
    """16 x 16: a great door's dark oak boards, four to the block, studded with iron; part 1 is crossed by a black iron
    strap hinge that ends in scrolls at both edges (a leaf is any number of blocks wide and stands either way)."""
    rng = random.Random(181 + part)
    oak = [(38, 26, 16), (52, 36, 22), (66, 46, 28), (80, 57, 35)]
    iron = [(14, 14, 18), (30, 30, 36), (54, 54, 62)]
    img = blank(16, 16, oak[1])
    for x in range(16):
        board = x // 4
        for y in range(16):
            t = 1.6 + (board % 2) * 0.5 + (rng.random() - 0.5) * 1.1 + (0.6 if (y + board * 5) % 11 == 0 else 0)
            put(img, x, y, oak[0] if x % 4 == 0 else oak[max(1, min(3, round(t)))])
    for board in range(4):  # a stud in every board, top and bottom
        for y in ((2, 13) if part == 0 else (1, 14)):
            put(img, board * 4 + 2, y, iron[2])
            put(img, board * 4 + 2, y + 1, iron[0])
    if part == 1:
        for x in range(16):
            put(img, x, 7, iron[2])
            put(img, x, 8, iron[1])
            put(img, x, 9, iron[0])
        for x0, way in ((0, 1), (15, -1)):  # the scrolls curl up and down off the strap's ends
            for k, (dx, dy) in enumerate(((2, -1), (3, -2), (4, -3), (5, -3), (6, -2), (5, -1), (2, 3), (3, 4), (4, 5), (5, 5), (6, 4), (5, 3))):
                put(img, x0 + way * dx, 8 + dy, iron[2 if dy < 0 else 1])
        for x in (3, 8, 12):
            put(img, x, 8, iron[2])
    return img


def cathedral_gilt():
    """16 x 16: dull gold leaf over iron, worn dark in the hollows: the finials."""
    rng = random.Random(171)
    img = blank(16, 16, DULL_GOLD[1])
    noise = smooth_noise(rng, 16, 16, 4)
    for y in range(16):
        for x in range(16):
            t = 1.9 + (noise(x, y) - 0.5) * 2.2 + (0.9 if x % 4 == 0 else 0) - (0.9 if x % 4 == 3 else 0)
            put(img, x, y, DULL_GOLD[max(0, min(3, round(t)))])
    return img


def cathedral_weathered():
    """16 x 16: carved stone long out in the rain: the ivory stone gone grey-brown, streaked dark from above (the
    pinnacles and gargoyles)."""
    rng = random.Random(172)
    img = blank(16, 16, CATH[2])
    noise = smooth_noise(rng, 16, 16, 4)
    streak = [rng.random() for _ in range(16)]
    for y in range(16):
        for x in range(16):
            t = 4.3 + (noise(x, y) - 0.5) * 1.8 - (1.3 if streak[x] < 0.3 and y < 4 + streak[x] * 30 else 0) + (0.8 if y == 0 else 0)
            put(img, x, y, CATH[max(0, min(7, round(t)))])
    return img


def cath_sigil():
    """16 x 16: the faith's sign carved in the ivory stone: a pointed arch standing open at its foot, cut in black, and
    a flame standing in it, crimson with a dull gold heart."""
    img = cathedral_dressed()
    for y in range(16):
        for x in range(16):
            cx, cy = x + 0.5, y + 0.5
            d = min(math.hypot(cx - 12.5, cy - 9.5), math.hypot(cx - 3.5, cy - 9.5)) if cy < 9.5 else None
            arch = (d is not None and 7.9 <= max(math.hypot(cx - 12.5, cy - 9.5), math.hypot(cx - 3.5, cy - 9.5)) < 9.6) or (cy >= 9.5 and cy < 14 and (3 <= x <= 4 or 11 <= x <= 12))
            if arch:
                put(img, x, y, CATH_DARK[1 if x < 8 else 2])
    flame = ("....X...", "...XX...", "...XXX..", "..XXOX..", "..XOOXX.", ".XXOOOX.", ".XXOOOX.", "..XXOX..", "...XX...")
    for j, row in enumerate(flame):
        for i, ch in enumerate(row):
            if ch == "X":
                put(img, 4 + i, 5 + j, CRIMSON[3 if i < 4 else 2])
            elif ch == "O":
                put(img, 4 + i, 5 + j, DULL_GOLD[3 if j < 6 else 2])
    return img


# ---------------------------------------------------------------- the Temple: an old faith of grove and water
# its stone grey-green and weathered, darkest first; heavy dark timber; bronze gone green; moss. No blue, crimson or gold.
TEMPLE = [(45, 51, 45), (59, 66, 58), (74, 82, 72), (89, 97, 85), (103, 111, 98), (117, 125, 111), (132, 139, 125), (147, 153, 139)]
TEMPLE_MORTAR = (37, 42, 37)
TEMPLE_MOSS = [(42, 58, 34), (56, 76, 41), (74, 96, 50), (95, 117, 61)]
TEMPLE_LICHEN = [(126, 136, 104), (146, 152, 116), (110, 122, 100)]
BRONZE = [(40, 27, 16), (61, 41, 22), (84, 58, 30), (108, 77, 40), (132, 98, 54), (156, 121, 72)]
VERDIGRIS = [(32, 58, 48), (43, 76, 62), (56, 95, 77), (72, 115, 93), (92, 135, 111), (117, 154, 130), (144, 172, 150)]
VERDIGRIS_WET = [(int(r * 0.78), int(g * 0.84), int(b * 0.84)) for r, g, b in VERDIGRIS]
VERDIGRIS_CHALK = [(int(r * 0.78 + 36), int(g * 0.78 + 40), int(b * 0.78 + 36)) for r, g, b in VERDIGRIS]
TIMBER = [(27, 20, 14), (38, 28, 19), (50, 37, 25), (62, 46, 31), (75, 57, 39), (89, 69, 48)]
GROVE_EARTH = [(66, 53, 37), (78, 63, 44), (90, 74, 52), (102, 85, 61), (114, 96, 70)]  # trodden brown, a shade greyer than the close's
GROVE_LITTER = [(52, 58, 34), (64, 66, 38), (76, 72, 42), (88, 78, 46), (100, 86, 52)]  # last year's leaves gone olive-brown in the grass


def tone(pal, t):
    return pal[max(0, min(len(pal) - 1, round(t)))]


def temple_face(img, rng, x0, y0, w, h, t0, noise, damp, joint=True):
    """One old stone, w x h texels with its joint on the right and bottom: broad clouds of tone, no tooling left on it,
    its arrises worn soft (a faint light along the top, the corners rounded off), and the damp that sits in the joints
    darkening it from the foot and here and there round its edge."""
    fw, fh = (w - 1, h - 1) if joint else (w, h)
    for y in range(fh):
        for x in range(fw):
            gx, gy = x0 + x, y0 + y
            t = t0 + (noise(gx, gy) - 0.5) * 2.0
            r = rng.random()
            t += -1 if r < 0.05 else 0.7 if r < 0.09 else 0
            edge = min(x, y, fw - 1 - x, fh - 1 - y)
            t += 0.8 if y == 0 else 0.35 if x == 0 else 0
            t -= 1.3 if y == fh - 1 else 0.6 if y == fh - 2 else 0
            t -= 0.6 if x == fw - 1 else 0
            if edge <= 2 and damp(gx, gy) > 0.56:
                t -= 0.9 - edge * 0.25
            if x in (0, fw - 1) and y in (0, fh - 1):
                t -= 1.4  # a corner long since knocked round
            put(img, gx, gy, tone(TEMPLE, t))
    if fw > 9 and fh > 9 and rng.random() < 0.35:  # a hairline check wandering down the stone
        x, y = x0 + rng.randrange(3, fw - 3), y0 + rng.randrange(1, fh - 7)
        for k in range(rng.randint(4, 7)):
            put(img, x, y + k, tone(TEMPLE, t0 - 2))
            x += rng.choice((-1, 0, 0, 1)) if x0 + 2 < x < x0 + fw - 3 else 0
    if fw > 5 and fh > 5 and rng.random() < 0.5:  # a pit, its lower lip catching the light
        px, py = x0 + rng.randrange(2, fw - 2), y0 + rng.randrange(2, fh - 3)
        put(img, px, py, tone(TEMPLE, t0 - 2))
        put(img, px, py + 1, tone(TEMPLE, t0 + 1))


def lichen(img, rng, count, size=(2, 5)):
    """Flecks of pale lichen on the stone (never in a joint)."""
    w, h = img.size
    for _ in range(count):
        cx, cy, c = rng.randrange(w), rng.randrange(h), rng.choice(TEMPLE_LICHEN)
        for _ in range(rng.randint(*size)):
            x, y = (cx + rng.randint(-1, 1)) % w, (cy + rng.randint(-1, 1)) % h
            if img.getpixel((x, y))[:3] in TEMPLE[2:]:
                put(img, x, y, c)


def temple_stone(mossy=False):
    """N x N: the Temple's walls: uneven courses of big old blocks, some long and some near square, grey-green, damp in
    the joints, flecked with lichen. ``mossy``: the same stones (same joints), moss filling the joints and creeping down
    from the tops of the stones in patches."""
    rng = random.Random(231)
    img = blank(N, N, TEMPLE_MORTAR)
    noise, damp = smooth_noise(rng, N, N, 8), smooth_noise(rng, N, N, 16)
    y, prev = 0, ()
    for h in (19, 13, 17, 21, 12, 18, 15, 13):
        cuts = joints(rng, N, 13, 40, prev, gap=4)
        for a, b in zip(cuts, cuts[1:] + [cuts[0] + N]):
            temple_face(img, rng, a, y, b - a, h, rng.choice((2.7, 3.1, 3.5, 3.8, 4.1, 4.4, 4.8, 5.2)), noise, damp)
        prev, y = cuts, y + h
    lichen(img, rng, 40)
    if not mossy:
        return img
    m = random.Random(232)
    patch, fine = smooth_noise(m, N, N, 16), smooth_noise(m, N, N, 4)
    out = img.copy()
    joint = lambda x, y: img.getpixel((x % N, y % N))[:3] == TEMPLE_MORTAR
    for y in range(N):
        for x in range(N):
            p = patch(x, y)
            if joint(x, y):
                if m.random() < 0.25 + p * 0.9:
                    put(out, x, y, TEMPLE_MOSS[m.choice((0, 0, 1))])
                continue
            d = next((k - 1 for k in range(1, 8) if joint(x, y - k)), 9)  # texels down from the joint over this stone
            reach = (p - 0.44) * 16 + (fine(x, y) - 0.5) * 3
            if d < reach:
                put(out, x, y, TEMPLE_MOSS[max(0, min(3, round(2.6 - d * 0.5 + (m.random() - 0.5) * 1.6)))])
            elif d < reach + 1.5 and m.random() < 0.3:
                put(out, x, y, TEMPLE_MOSS[1])  # the ragged hem
            elif p > 0.5 and (joint(x - 1, y) or joint(x + 1, y)) and m.random() < 0.45:
                put(out, x, y, TEMPLE_MOSS[1])  # and out of the upright joints
            elif p > 0.4:
                c = out.getpixel((x, y))[:3]
                if c in TEMPLE and m.random() < 0.6:
                    put(out, x, y, TEMPLE[max(0, TEMPLE.index(c) - 1)])  # the stone round the moss stays wet
    return out


def temple_dressed():
    """16 x 16: one cut block of the same stone, calm: a soft margin worn nearly away, a shallow joint."""
    rng = random.Random(240)
    img = blank(16, 16, TEMPLE[1])
    noise = smooth_noise(rng, 16, 16, 5)
    temple_face(img, rng, 0, 0, 16, 16, 4.5, noise, lambda x, y: 0)
    for i in range(2, 13):
        if rng.random() < 0.7:
            put(img, i, 2, TEMPLE[6])
        if rng.random() < 0.55:
            put(img, 2, i, TEMPLE[5])
        if rng.random() < 0.6:
            put(img, i, 12, TEMPLE[3])
        if rng.random() < 0.6:
            put(img, 12, i, TEMPLE[3])
    return img


def temple_paving(kind):
    """16 x 16: the grove's flags: 0 weathered grey-green, 1 the same with moss in the joints, 2 worn smooth by feet."""
    rng = random.Random(245)  # one laying for all three, so they change into each other without a seam
    img = blank(16, 16, TEMPLE[1] if kind == 2 else TEMPLE_MORTAR)
    noise = smooth_noise(rng, 16, 16, 4)
    for x0, y0, w, h in ((0, 0, 10, 7), (10, 0, 6, 7), (0, 7, 6, 9), (6, 7, 10, 9)):
        t0 = rng.choice((3.3, 3.8, 4.3))
        temple_face(img, rng, x0, y0, w, h, t0, noise, lambda x, y: 0)
        if kind == 2:  # the middle of each flag polished paler, its edges no longer standing
            for y in range(h - 1):
                for x in range(w - 1):
                    edge = min(x, y, w - 2 - x, h - 2 - y)
                    put(img, x0 + x, y0 + y, tone(TEMPLE, t0 + 1.2 - (0.7 if edge == 0 else 0) + (noise(x0 + x, y0 + y) - 0.5) * 1.5))
    if kind == 1:
        m = random.Random(246)
        for y in range(16):
            for x in range(16):
                if img.getpixel((x, y))[:3] == TEMPLE_MORTAR:
                    if m.random() < 0.85:
                        put(img, x, y, TEMPLE_MOSS[m.choice((0, 1, 1, 2))])
                    for dx, dy in ((0, -1), (-1, 0), (0, 1), (1, 0)):
                        if m.random() < 0.16 and img.getpixel(((x + dx) % 16, (y + dy) % 16))[:3] in TEMPLE:
                            put(img, x + dx, y + dy, TEMPLE_MOSS[m.choice((1, 2, 3))])
    else:
        lichen(img, rng, 2 if kind == 0 else 0, (2, 3))
    return img


def pebbles(seed, pal, gap, count=5, tones=(1.8, 2.5, 3.1, 3.6, 4.2, 4.9)):
    """16 x 16: rounded pebbles lying close, each its own tone, lit from the upper left, dark between."""
    rng = random.Random(seed)
    pts = [((i + 0.5 + (rng.random() - 0.5) * 0.8) * 16 / count, (j + 0.5 + (rng.random() - 0.5) * 0.8) * 16 / count, rng.choice(tones), rng.random())
           for i in range(count) for j in range(count)]
    img = blank(16, 16, gap)
    for y in range(16):
        for x in range(16):
            ds = sorted((math.hypot((x - px + 8) % 16 - 8, (y - py + 8) % 16 - 8), k) for k, (px, py, _, _) in enumerate(pts))
            px, py, t, hue = pts[ds[0][1]]
            if ds[1][0] - ds[0][0] < 0.3:
                continue
            lean = ((x - px + 8) % 16 - 8) + ((y - py + 8) % 16 - 8)
            r, g, b = tone(pal, t + (0.6 if lean < -1.0 else -0.6 if lean > 1.6 else 0))
            if hue < 0.2:  # a browner pebble among the grey-green
                r, g, b = r + 9, g + 1, b - 7
            put(img, x, y, (r, g, b))
    return img


def temple_gravel():
    """16 x 16: river pebbles, grey-green and wet-dark: the grove's walks."""
    return pebbles(250, TEMPLE[:7], TEMPLE[1], tones=(2.4, 2.9, 3.4, 3.8, 4.3, 4.9))


def temple_earth():
    """16 x 16: dark forest earth, trodden: clods of a few tones, a few scraps of dead leaf and fallen needles."""
    rng = random.Random(255)
    noise = smooth_noise(rng, 16, 16, 4)
    img = blank(16, 16, GROVE_EARTH[2])
    for y in range(16):
        for x in range(16):
            r = rng.random()
            put(img, x, y, tone(GROVE_EARTH, 2.0 + (noise(x // 2 * 2, y) - 0.5) * 2.6 + (1 if r > 0.86 else -1 if r < 0.16 else 0)))
    for x, y, c in ((3, 4, (88, 70, 40)), (11, 10, (78, 60, 34))):  # leaf scraps
        put(img, x, y, c)
        put(img, x + 1, y, tuple(v - 16 for v in c))
        put(img, x + 1, y + 1, tuple(v - 8 for v in c))
    for x, y, dx, dy, c in ((12, 2, 1, 1, (70, 62, 38)), (1, 9, 1, 0, (54, 62, 38)), (7, 14, 1, -1, (72, 62, 40))):  # needles
        for k in range(3):
            put(img, x + dx * k, y + dy * k, c)
    return img


def temple_litter():
    """16 x 16: leaf litter under old trees: olive-brown scraps of leaf lying every way on dark mould, a few green blades through it."""
    rng = random.Random(270)
    noise = smooth_noise(rng, 16, 16, 4)
    img = blank(16, 16, GROVE_LITTER[1])
    for y in range(16):
        for x in range(16):
            put(img, x, y, tone(GROVE_LITTER, 1.2 + (noise(x, y) - 0.5) * 2.0 + (rng.random() - 0.5) * 1.2))
    for _ in range(11):  # leaves: two or three texels, lit one end
        x, y, dx, dy = rng.randrange(16), rng.randrange(16), rng.choice((1, 0, 1)), rng.choice((0, 1, 1))
        c = tone(GROVE_LITTER, 3.0 + rng.random() * 1.4)
        for k in range(rng.choice((2, 2, 3))):
            put(img, (x + dx * k) % 16, (y + dy * k) % 16, tuple(v - 10 * k for v in c))
    for _ in range(7):  # grass coming through
        put(img, rng.randrange(16), rng.randrange(16), (70, 96, 44))
    return img


OAK_BARK = [(27, 20, 15), (41, 30, 21), (56, 42, 29), (72, 55, 38), (89, 69, 48), (106, 84, 60)]  # an old oak's bark: dark and warm


def temple_bark(mossy=False):
    """16 x 16: the great tree's bark: thick plates three texels wide between deep furrows that wander as they climb,
    each plate cracked across here and there, its crest lit; wraps both ways. ``mossy``: moss in the furrows and over
    the plates from the foot, as low on the trunk and on the roots."""
    rng = random.Random(275)
    noise = smooth_noise(rng, 16, 16, 4)
    shift = (0, 0, 1, 1, 1, 0, 0, -1, -1, 0, 0, 1, 1, 0, -1, 0)
    img = blank(16, 16, OAK_BARK[2])
    for y in range(16):
        for x in range(16):
            u = (x + shift[y]) % 16
            plate, k = u // 4, u % 4
            t = (0.0, 2.0, 3.9, 2.9)[k] + (noise(x, y) - 0.5) * 1.2 + (rng.random() - 0.5) * 0.5
            cracks = ((3 + 5 * plate) % 16,) + (((11 + 3 * plate) % 16,) if plate % 2 else ())
            if k and y in cracks:  # a crack across the plate
                t = 0.7
            elif k and (y - 1) % 16 in cracks:  # the lip under it catches the light
                t += 0.8
            put(img, x, y, tone(OAK_BARK, t))
    if mossy:
        mrng = random.Random(276)
        cloud = smooth_noise(mrng, 16, 16, 4)
        for y in range(16):
            for x in range(16):
                k = (x + shift[y]) % 4
                if cloud(x, y) + (0.22 if k == 0 else 0) + y * 0.012 + (mrng.random() - 0.5) * 0.25 > 0.62:
                    put(img, x, y, tone(TEMPLE_MOSS, 0.6 + cloud(x + 5, y + 3) * 2.6 + (0 if k == 0 else 0.5)))
    return img


def temple_raked():
    """16 x 16: the moss garden's pale gravel, raked in lines running east to west, a stray leaf on it."""
    return temple_moss(2)


def temple_moss(kind):
    """16 x 16: the moss garden's ground. 0 deep cushion moss in low swells, 1 the same with paler tufts and a few
    star flowers, 2 pale gravel raked in lines running east to west, a stray leaf on it."""
    rng = random.Random(271 + kind)
    noise = smooth_noise(rng, 16, 16, 4)
    img = blank(16, 16, TEMPLE_MOSS[1])
    if kind == 2:
        pal = TEMPLE[3:8]
        for y in range(16):
            for x in range(16):
                ridge = (1.2, 0.3, -1.0, 0.0)[(y + (1 if noise(x, 0) > 0.72 else 0)) % 4]
                put(img, x, y, tone(pal, 2.2 + ridge + (rng.random() - 0.5) * 1.0))
        put(img, 5, 9, TEMPLE_MOSS[2])
        put(img, 6, 9, TEMPLE_MOSS[1])
        return img
    for y in range(16):
        for x in range(16):
            put(img, x, y, tone(TEMPLE_MOSS, 1.3 + (noise(x, y) - 0.5) * 2.4 + (rng.random() - 0.5) * 0.9))
    for _ in range(5 if kind == 0 else 12):  # cushions: a lit texel over a dark one
        x, y = rng.randrange(16), rng.randrange(16)
        put(img, x, y, TEMPLE_MOSS[3])
        put(img, x, (y + 1) % 16, TEMPLE_MOSS[0])
    if kind == 1:
        for _ in range(3):
            put(img, rng.randrange(16), rng.randrange(16), (188, 194, 160))
    return img


def temple_roof(pal=VERDIGRIS, seed=260):
    """16 x 16: bronze roofing gone green: long sheets with standing seams running down the slope (two to the block),
    each sheet lapped over the next below, the patina streaked by rain and the brown metal showing where it wears."""
    rng = random.Random(seed)
    noise = smooth_noise(rng, 16, 16, 4)
    streak = [rng.random() for _ in range(16)]
    img = blank(16, 16, pal[3])
    for y in range(16):
        for x in range(16):
            s = x % 8
            t = 3.3 + (noise(x, y) - 0.5) * 1.5 + (streak[x] - 0.5) * 1.5 + (rng.random() < 0.07) * rng.choice((-1, 1))
            lap = 5 if 4 <= x < 12 else 12
            t += -1.8 if y == lap else 0.9 if y == (lap + 1) % 16 else 0
            t = t + 1.5 if s == 3 else 0.9 if s == 4 else t  # the seam: its lit side, its shadow
            c = tone(pal, t)
            if s == 3 and rng.random() < 0.16:
                c = BRONZE[rng.choice((2, 3))]  # worn through to the metal along the seam's crest
            elif s == 5 and rng.random() < 0.5:
                c = tone(pal, t - 0.8)  # dirt lying against the seam
            elif noise(x, y) > 0.86 and rng.random() < 0.4:
                c = BRONZE[2]
            put(img, x, y, c)
    return img


def temple_bronze():
    """16 x 16: cast bronze, brown and smooth, a dull shine where hands rub it, green patina lying in its pits and
    along its foot where the wet stands."""
    rng = random.Random(270)
    noise = smooth_noise(rng, 16, 16, 8)
    img = blank(16, 16, BRONZE[2])
    for y in range(16):
        for x in range(16):
            t = 2.0 + noise(x, y) * 2.0 + (0.5 if (x + y) % 16 in (5, 6) else 0) + (rng.random() < 0.1) * rng.choice((-1, 1))
            put(img, x, y, tone(BRONZE[:5], t))
    for cx, cy, n in ((3, 4, 5), (11, 2, 3), (12, 9, 6), (5, 11, 4)):  # pits
        for _ in range(n):
            put(img, cx + rng.randint(-1, 1), cy + rng.randint(-1, 1), VERDIGRIS[rng.choice((1, 2, 2, 3))])
    for x in range(16):
        if rng.random() < 0.6:
            put(img, x, 15, VERDIGRIS[rng.choice((1, 2))])
            if rng.random() < 0.35:
                put(img, x, 14, VERDIGRIS[2])
    return img


def carve_ring(img, r0, r1, colour):
    """A ring about the picture's middle; ``colour(x, y)`` gives each texel's."""
    for y in range(16):
        for x in range(16):
            if r0 <= math.hypot(x - 7.5, y - 7.5) < r1:
                put(img, x, y, colour(x, y))


LEAF = ("....G..", "...GGg.", "..GGBg.", ".GGGBgg", ".GGBggg", "GGGBggg", ".GGBgg.", ".GGBg..", "..GB...", "..B....")  # a leaf standing, its tip leaning


def temple_sigil():
    """16 x 16: the faith's sign set in the stone: a ring of bronze, and one leaf standing in it, green with a bronze midrib."""
    img = temple_dressed()
    carve_ring(img, 5.0, 6.9, lambda x, y: TEMPLE[2])  # the stone cut back round the ring: a shadow
    carve_ring(img, 5.2, 6.4, lambda x, y: BRONZE[4 if x + y < 12 else 2 if x + y > 18 else 3])
    for x, y in ((3, 4), (11, 2), (13, 10)):
        put(img, x, y, VERDIGRIS[3])  # patina on the ring
    for j, row in enumerate(LEAF):
        for i, ch in enumerate(row):
            if ch != ".":
                put(img, 4 + i, 3 + j, {"G": VERDIGRIS[4], "g": VERDIGRIS[2], "B": BRONZE[4 if j < 6 else 3]}[ch])
    return img


def temple_timber():
    """16 x 16: a heavy dark beam's side: long grain, drying checks, the scallops the adze left."""
    rng = random.Random(280)
    col, phase = [rng.choice((1.5, 1.9, 2.3, 2.6, 3.0)) for _ in range(16)], [rng.random() for _ in range(16)]
    img = blank(16, 16, TIMBER[2])
    for y in range(16):
        for x in range(16):
            t = col[x] + 0.6 * math.sin(2 * math.pi * (y / 16 + phase[x])) + (rng.random() - 0.5) * 0.7
            put(img, x, y, tone(TIMBER, t + (0.5 if x == 0 else -0.7 if x == 15 else 0)))
    for x, y, n in ((4, 1, 7), (11, 9, 5)):  # checks
        for k in range(n):
            put(img, x, y + k, TIMBER[0])
    for x, y in ((7, 3), (0, 7), (12, 4), (6, 11), (1, 13)):  # adze marks: a lit lip over a shadowed hollow
        for k in range(3):
            c = img.getpixel(((x + k) % 16, y % 16))[:3]
            put(img, x + k, y, TIMBER[min(5, TIMBER.index(c) + (2 if k == 1 else 1))])
            c = img.getpixel(((x + k) % 16, (y + 1) % 16))[:3]
            put(img, x + k, y + 1, TIMBER[max(0, TIMBER.index(c) - 1)])
    return img


def temple_timber_end():
    """16 x 16: the beam's sawn end: growth rings about an off-centre heart, a check running out from it."""
    rng = random.Random(281)
    img = blank(16, 16, TIMBER[1])
    for y in range(16):
        for x in range(16):
            d = math.hypot(x - 6.6, (y - 8.4) * 1.15)
            t = 1.6 + (1.5 if int(d * 0.8) % 2 == 0 else 0) + min(d, 8) * 0.12 + (rng.random() - 0.5) * 0.8
            put(img, x, y, TIMBER[1 if min(x, y, 15 - x, 15 - y) == 0 else max(1, min(5, round(t)))])
    for k in range(8):
        put(img, 7 + k, 8 - k // 3, TIMBER[0])
    return img


def temple_planks():
    """16 x 16: dark boards, four to the block, butted end to end, a peg at each end."""
    rng = random.Random(285)
    img = blank(16, 16, TIMBER[0])
    for b in range(4):
        base, butt = rng.choice((2.4, 2.8, 3.2)), (3 + b * 5) % 16
        run = [rng.random() for _ in range(3)]
        for y in range(3):
            for x in range(16):
                t = base + (run[y] - 0.5) * 1.2 + (0.7 if y == 0 else 0) + 0.5 * math.sin((x + b * 3) * 0.8 + y) + (rng.random() - 0.5) * 0.6
                put(img, x, b * 4 + y, TIMBER[0] if x == butt else tone(TIMBER[1:], t))
        put(img, butt + 2, b * 4 + 1, TIMBER[1])
        put(img, butt - 2, b * 4 + 1, TIMBER[1])
    return img


def temple_lattice():
    """16 x 16, cut out: a screen of square timber bars crossed close, sixteen small lights, a frame round it."""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    rng = random.Random(288)
    for y in range(16):
        for x in range(16):
            up, across = x % 4 in (3, 0), y % 4 in (3, 0)
            if not (up or across):
                continue
            if x in (0, 15) or y in (0, 15):
                t = 1.2 + (rng.random() < 0.3)
            elif up:
                t = 4 if x % 4 == 3 else 2  # the uprights lie over the rails
            else:
                t = 3.4 if y % 4 == 3 else 1.4
            put(img, x, y, tone(TIMBER, t + (rng.random() - 0.5) * 0.8))
    return img


def temple_column():
    """16 x 16: a column's drum of the grey-green stone: rounded (light on its left, shade on its right), streaked by
    rain down its length, lichen on it, a joint at its foot."""
    rng = random.Random(300)
    noise = smooth_noise(rng, 16, 16, 4)
    streak = [rng.random() for _ in range(16)]
    round_ = (0, 0, -0.5, -0.1, 0.8, 0.9, 0.6, 0.4, 0.2, 0, -0.3, -0.6, -1.1, -1.5, 0, 0)
    img = blank(16, 16, TEMPLE[3])
    for y in range(16):
        for x in range(16):
            t = 4.3 + round_[x] + (noise(x, y) - 0.5) * 1.2 + (streak[x] - 0.5) * 1.3 + (rng.random() < 0.08) * rng.choice((-1, 1))
            put(img, x, y, tone(TEMPLE, t - (1.6 if y == 15 else 0) + (0.5 if y == 0 else 0)))
    lichen(img, rng, 4)
    return img


def temple_boulder():
    """16 x 16: a rounded stone standing in water: moss over its top edge, dark and wet toward its foot."""
    rng = random.Random(310)
    noise, fine = smooth_noise(rng, 16, 16, 4), smooth_noise(rng, 16, 16, 2)
    img = blank(16, 16, TEMPLE[3])
    for y in range(16):
        for x in range(16):
            t = 5.0 - y * 0.12 - max(0, y - 9) * 0.38 + (noise(x // 2 * 2, y // 2 * 2) - 0.5) * 1.8 + (rng.random() < 0.1) * rng.choice((-1, 1))
            c = tone(TEMPLE, t)
            if y < 0.6 + fine(x, 0) * 4.2:
                c = TEMPLE_MOSS[max(0, min(3, round(2.7 - y * 0.6 + (rng.random() - 0.5))))]
            elif y in (11, 12) and rng.random() < 0.3:
                c = TEMPLE_MOSS[0]  # the green line the water leaves
            put(img, x, y, c)
    return img


def temple_boulder_top():
    """16 x 16: the top of such a stone: worn pale, cushions of moss on it."""
    rng = random.Random(311)
    noise, patch = smooth_noise(rng, 16, 16, 4), smooth_noise(rng, 16, 16, 5)
    img = blank(16, 16, TEMPLE[4])
    for y in range(16):
        for x in range(16):
            p = patch(x, y)
            c = tone(TEMPLE, 4.7 + (noise(x // 2 * 2, y // 2 * 2) - 0.5) * 1.8 + (rng.random() < 0.1) * rng.choice((-1, 1)))
            if p > 0.66 or (p > 0.6 and rng.random() < 0.5):
                c = TEMPLE_MOSS[max(0, min(2, round(0.4 + (p - 0.62) * 9 + (rng.random() - 0.5))))]
            put(img, x, y, c)
    lichen(img, rng, 3)
    return img


def temple_monolith(sigil=False):
    """16 x 16: a standing stone's face, never dressed: blotched, pitted, rain-streaked, lichened. ``sigil``: the leaf in
    its ring pecked into it, pale where the crust was broken, no metal."""
    rng = random.Random(320)
    noise = smooth_noise(rng, 16, 16, 4)
    streak = [rng.random() for _ in range(16)]
    img = blank(16, 16, TEMPLE[3])
    for y in range(16):
        for x in range(16):
            t = 3.9 + (noise(x // 2 * 2, y // 2 * 2) - 0.5) * 2.0 + (streak[x] - 0.5) * 1.2 + (rng.random() < 0.12) * rng.choice((-1, 1))
            put(img, x, y, tone(TEMPLE, t))
    for _ in range(4):
        x, y = rng.randrange(16), rng.randrange(16)
        put(img, x, y, TEMPLE[1])
        put(img, x, y + 1, TEMPLE[6])
    lichen(img, rng, 5)
    if sigil:
        peck = random.Random(321)
        mark = lambda x, y: put(img, x, y, TEMPLE[7 if peck.random() < 0.75 else 6])
        for y in range(16):
            for x in range(16):
                d = math.hypot(x - 7.5, y - 7.5)
                if 4.0 <= d < 5.0:
                    mark(x, y)
                elif d < 6.2:
                    put(img, x, y, TEMPLE[max(1, TEMPLE.index(img.getpixel((x, y))[:3]) - 1)] if img.getpixel((x, y))[:3] in TEMPLE else img.getpixel((x, y))[:3])  # the crust darker round the cut
        for j, row in enumerate(("...PP", "..PsP", ".PsPP", ".PsP.", "PsPP.", "sP...", "P....")):
            for i, ch in enumerate(row):
                if ch == "P":
                    mark(5 + i, 4 + j)
                elif ch == "s":
                    put(img, 5 + i, 4 + j, TEMPLE[2])
    return img


def temple_water():
    """16 x 64, four frames (temple_water.png.mcmeta): clear shallow water running over pebbles, green more than blue,
    a few pale ripple lines drifting down it."""
    bed = pebbles(330, [(46, 76, 64), (51, 84, 70), (56, 92, 76), (62, 100, 82), (68, 108, 88), (75, 116, 95)], (44, 72, 61), count=4, tones=(1.6, 2.2, 2.8, 3.4))
    rng = random.Random(331)
    lines = [(1, 2, 5), (9, 7, 6), (4, 13, 4)]
    img = Image.new("RGBA", (16, 64), (0, 0, 0, 255))
    for f in range(4):
        img.paste(bed, (0, f * 16))
        for x0, y0, n in lines:
            for k in range(n):
                x, y = (x0 + k) % 16, (y0 + f * 4) % 16
                r, g, b = bed.getpixel((x, y))[:3]
                img.putpixel((x, f * 16 + y), (r + 40 - 14 * (k in (0, n - 1)), g + 44 - 14 * (k in (0, n - 1)), b + 38 - 12 * (k in (0, n - 1)), 255))
                r, g, b = bed.getpixel((x, (y + 1) % 16))[:3]
                img.putpixel((x, f * 16 + (y + 1) % 16), (r - 8, g - 10, b - 8, 255))
    return img


# the Library: warm honey limestone, darkest first, its joints a deeper ochre; red-brown brick in lime mortar; dark oak
# and paler parquet oak; grey-green slates; copper gone brown with green in its seams; clear glass in warm leads
HONEY = [(122, 94, 54), (150, 118, 70), (174, 141, 88), (194, 162, 106), (210, 180, 124), (223, 196, 143), (234, 210, 162), (243, 224, 183)]
HONEY_MORTAR = (136, 106, 64)
BRICK = [(78, 36, 27), (98, 46, 33), (117, 57, 40), (134, 68, 47), (149, 80, 55), (163, 94, 66), (176, 110, 80)]
BRICK_MORTAR = (158, 138, 108)
LIB_OAK = [(30, 21, 13), (42, 29, 18), (55, 38, 23), (69, 48, 29), (84, 59, 36), (100, 71, 44)]
PARQUET = [(92, 60, 30), (110, 74, 38), (127, 88, 47), (143, 102, 57), (158, 116, 68), (172, 131, 80)]
LIB_SLATE = [(34, 43, 41), (45, 56, 53), (57, 70, 66), (70, 85, 79), (84, 100, 93), (100, 116, 107), (118, 133, 123)]
LIB_SLATE_WET = [(int(r * 0.82), int(g * 0.86), int(b * 0.88)) for r, g, b in LIB_SLATE]
LIB_SLATE_MOSS = [(r + 4, g + 10, b + 1) for r, g, b in LIB_SLATE]
SQ_PALE = [(150, 138, 112), (188, 176, 148), (204, 192, 164), (216, 205, 178), (226, 216, 192)]
SQ_DARK = [(46, 42, 40), (66, 61, 58), (80, 74, 70), (94, 88, 83), (108, 101, 96)]
SQ_RED = [(96, 52, 40), (132, 76, 58), (152, 90, 68), (168, 104, 80), (182, 120, 94)]
LIB_COPPER = [(62, 38, 26), (86, 52, 33), (110, 68, 42), (133, 86, 54), (154, 106, 70), (174, 128, 90)]
LIB_PATINA = [(58, 104, 88), (82, 132, 112)]
LIB_LEAD = (112, 96, 72)
CLEAR = [(188, 208, 204), (204, 222, 216), (220, 234, 228), (236, 245, 240)]
PALE_AMBER = [(222, 190, 112), (234, 206, 134), (244, 222, 160)]
BRASS = [(92, 66, 22), (134, 100, 34), (176, 140, 54), (214, 182, 88), (240, 220, 140)]
BOOKS = [[(96, 28, 24), (124, 38, 30), (150, 52, 40)], [(30, 54, 40), (42, 74, 54), (58, 96, 70)], [(84, 58, 30), (110, 78, 40), (136, 100, 54)], [(44, 40, 56), (60, 56, 76), (80, 76, 100)],
         [(120, 96, 52), (150, 124, 70), (178, 152, 92)], [(60, 30, 26), (80, 40, 34), (102, 54, 44)], [(170, 156, 124), (196, 182, 150), (216, 204, 174)], [(52, 44, 34), (70, 60, 46), (90, 78, 60)]]


SQ_STONE = [(112, 106, 94), (138, 131, 117), (160, 153, 137), (178, 171, 155), (193, 187, 171), (206, 200, 185), (218, 213, 199), (229, 225, 212)]
SQ_STONE_MORTAR = (124, 117, 103)


def square_stone(fn):
    """The Great Square's own arcade stone: the Library's cut of stone drawn in a pale grey limestone, cooler than its honey."""
    def run():
        global HONEY, HONEY_MORTAR
        old = HONEY, HONEY_MORTAR
        HONEY, HONEY_MORTAR = SQ_STONE, SQ_STONE_MORTAR
        try:
            return fn()
        finally:
            HONEY, HONEY_MORTAR = old
    return run


def library_ashlar():
    """N x N: the Library's stone: even courses of long honey blocks, fine joints, one stone in a few a shade browner."""
    rng = random.Random(400)
    img = blank(N, N, HONEY_MORTAR)
    noise = smooth_noise(rng, N, N, 8)
    y, prev = 0, ()
    for h in (16, 16, 16, 16, 16, 16, 16, 16):
        cuts = joints(rng, N, 20, 38, prev, gap=5)
        for a, b in zip(cuts, cuts[1:] + [cuts[0] + N]):
            stone_face(img, rng, a, y, b - a, h, rng.choice((3.5, 3.9, 4.2, 4.5, 4.9)), HONEY, noise, chips=False)
        prev, y = cuts, y + h
    return img


def library_brick():
    """N x N: red-brown brick in flemish bond (a long brick and a short one by turns), thin lime joints; here and
    there a brick burnt darker, and broad faint clouds of tone so a big panel is not one flat red."""
    rng = random.Random(401)
    img = blank(N, N, BRICK_MORTAR)
    noise, cloud = smooth_noise(rng, N, N, 4), smooth_noise(rng, N, N, 32)
    for row in range(32):
        y0, x = row * 4, (0 if row % 2 == 0 else 6)
        k = 0
        while x < N + (0 if row % 2 == 0 else 6):
            w = 8 if k % 2 == 0 else 4
            r = rng.random()
            base = (1.4 if r < 0.07 else 4.3 if r > 0.93 else rng.choice((2.6, 3.0, 3.3, 3.6))) + (cloud(x % N, y0) - 0.5) * 1.6
            for dy in range(3):
                for dx in range(w - 1):
                    t = base + (noise((x + dx) % N, y0 + dy) - 0.5) * 1.0 + (0.6 if dy == 0 else -0.6 if dy == 2 else 0) + (rng.random() < 0.06) * rng.choice((-1, 1))
                    put(img, x + dx, y0 + dy, tone(BRICK, t))
            x, k = x + w, k + 1
    return img


def library_dressed(kind=0):
    """16 x 16: one cut block of the honey stone with a drafted margin. 1: a string course, a lit roll over a shadowed
    hollow. 2: a cornice, a deep top moulding over a row of dentils."""
    rng = random.Random(402)
    img = blank(16, 16, HONEY_MORTAR)
    noise = smooth_noise(rng, 16, 16, 4)
    stone_face(img, rng, 0, 0, 16, 16, 5.0, HONEY, noise, chips=False)
    if kind == 0:
        for i in range(2, 13):
            for x, y in ((i, 2), (2, i), (i, 12), (12, i)):
                put(img, x, y, HONEY[4] if y == 12 or x == 12 else HONEY[6])
    for x in range(16):
        if kind == 1:
            for y, t in ((4, 4), (5, 7), (6, 7), (7, 6), (8, 5), (9, 3), (10, 1), (11, 2), (12, 4)):
                put(img, x, y, HONEY[t - (1 if t > 2 and (x * 7 + y) % 11 == 0 else 0)])
        if kind == 2:
            for y, t in ((0, 7), (1, 7), (2, 6), (3, 5), (4, 3), (5, 1), (6, 5), (7, 6), (12, 2), (13, 6), (14, 5), (15, 3)):
                put(img, x, y, HONEY[t])
            for y in range(8, 12):  # dentils: a block two texels wide, a gap two wide in deep shade
                put(img, x, y, HONEY[(6 if x % 4 == 0 else 5) - (1 if y == 11 else 0)] if x % 4 < 2 else HONEY[0 if y < 10 else 1])
    return img


def library_plinth(kind):
    """16 x 16: the plinth's plain stone, no margin: 0 and 1 a course with one fine upright joint (the two break joint),
    2 the top course, a lit roll over a hollow."""
    rng = random.Random(430 + kind)
    img = blank(16, 16, HONEY_MORTAR)
    stone_face(img, rng, 0, 0, 16, 16, 4.3, HONEY, smooth_noise(rng, 16, 16, 4), chips=False)
    for i in range(16):
        if kind < 2:
            put(img, 0 if kind == 0 else 8, i, HONEY[2])
            put(img, i, 15, HONEY[2])
        else:
            for y, t in ((2, 6), (3, 7), (4, 7), (5, 6), (6, 4), (7, 2), (8, 3)):
                put(img, i, y, HONEY[t])
    return img


def library_sigil(part):
    """16 x 16: the carved lintel over the door, three blocks: an open book in a sunk panel, its pages standing proud
    and lit, lines of text cut into them, the gutter dark in the middle block, a ribbon marker hanging from it."""
    rng = random.Random(403)
    img = blank(16, 16, HONEY_MORTAR)
    stone_face(img, rng, 0, 0, 16, 16, 5.2, HONEY, smooth_noise(rng, 16, 16, 4), chips=False)
    for y in range(16):
        for x in range(16):
            gx = x + part * 16  # 0..47 across the three blocks
            if 2 <= y <= 13 and 2 <= gx <= 45:
                put(img, x, y, HONEY[1 if y == 2 or gx == 2 else 2])  # the sunk panel, shadow under its top and left edge
            d = abs(gx - 23.5)
            top = round(4 + (d / 18) ** 2 * 3 - (1 if d < 3 else 0))  # the pages swell from the gutter and fall to the fore-edges
            if d <= 18 and top <= y <= top + 7:
                r = y - top
                t = 7 if r < 6 else 5 if r == 6 else 0  # the page, the block of leaves under it, its shadow
                if r in (2, 4) and 3 < d < 16 and not (r == 4 and d > 11):
                    t = 4  # lines of text
                if d < 1:
                    t = 0  # the gutter
                elif d < 2:
                    t = 5
                put(img, x, y, HONEY[t])
            if gx in (25, 26) and 11 <= y <= 14:
                put(img, x, y, BRICK[4 if gx == 25 else 2])  # the marker
    return img


def library_copper():
    """16 x 16: copper sheet gone brown, a standing seam every eight texels with green in its shadow side."""
    rng = random.Random(404)
    noise = smooth_noise(rng, 16, 16, 4)
    img = blank(16, 16, LIB_COPPER[2])
    for y in range(16):
        for x in range(16):
            t = 2.6 + (noise(x, y) - 0.5) * 1.8 + (rng.random() < 0.08) * rng.choice((-1, 1))
            c = tone(LIB_COPPER, t + (2 if x % 8 == 3 else 0))
            if x % 8 == 4 and rng.random() < 0.8 or rng.random() < 0.03:
                c = LIB_PATINA[rng.random() < 0.4]
            put(img, x, y, c)
    return img


def library_leaded(part):
    """16 x 16, see-through: small square quarries of clear glass in warm leads, a came down each side; 1: a few of
    them pale amber; 2: a roundel of amber glass in the middle."""
    rng = random.Random(405 + part)
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y in range(16):
        for x in range(16):
            if x in (0, 15) or x % 5 == 0 or y % 4 == 3:
                img.putpixel((x, y), LIB_LEAD + (255,))
                continue
            q = (x // 5) * 3 + (y // 4) * 7
            amber = part == 1 and q % 5 == 2
            pal = PALE_AMBER if amber else CLEAR
            glint = (x % 5 == 1 and y % 4 == 0)
            img.putpixel((x, y), pal[min(len(pal) - 1, (q % 2) + (1 if glint else 0) + (1 if rng.random() < 0.1 else 0))] + (150 if amber else 84 + 40 * glint,))
    if part == 2:
        for y in range(16):
            for x in range(16):
                d = math.hypot(x - 7.5, y - 7.5)
                if d < 3.3:
                    img.putpixel((x, y), PALE_AMBER[min(2, int(3.4 - d))] + (170,))
                elif d < 4.3:
                    img.putpixel((x, y), LIB_LEAD + (255,))
    return img


def library_pier(part):
    """16 x 16: a square pier's face: 0 a moulded base, 1 the shaft with a long sunk panel, 2 a capital of two fillets
    under an abacus."""
    rng = random.Random(410 + part)
    noise = smooth_noise(rng, 16, 16, 4)
    img = blank(16, 16, HONEY[4])
    for y in range(16):
        for x in range(16):
            t = 5.2 + (noise(x, y) - 0.5) * 1.2 + (0.8 if x == 0 else -1.0 if x == 15 else 0)
            lo, hi = (0, 10) if part == 0 else (0, 16) if part == 1 else (6, 16)
            if 4 <= x <= 11 and lo <= y < hi:  # the sunk panel
                t += -1.6 if x == 4 or (part == 2 and y == 6) else 0.9 if x == 11 or (part == 0 and y == 9) else -0.7
            if part == 0:
                t += {10: 1.4, 11: -1.2, 12: 1.0, 13: 0.4, 14: -0.6, 15: -2.2}.get(y, 0)
            if part == 2:
                t += {0: 1.5, 1: 0.6, 2: -1.8, 3: 1.2, 4: -1.4, 5: 0.8}.get(y, 0)
            put(img, x, y, tone(HONEY, t))
    return img


def library_column():
    """16 x 16: a round column's drum of the honey stone: light on its left, shade on its right, a joint at its foot."""
    rng = random.Random(414)
    noise = smooth_noise(rng, 16, 16, 4)
    round_ = (0, 0, 0.6, 1.4, 1.6, 1.3, 1.0, 0.6, 0.2, -0.2, -0.6, -1.1, -1.6, -2.2, 0, 0)
    img = blank(16, 16, HONEY[4])
    for y in range(16):
        for x in range(16):
            put(img, x, y, tone(HONEY, 4.8 + round_[x] + (noise(x, y) - 0.5) * 1.0 - (1.6 if y == 15 else 0) + (0.5 if y == 0 else 0)))
    return img


def library_paving(kind):
    """16 x 16: the floors and the forecourt, calm: a long honey flag over a course of two short ones, flush, fine
    joints; 1 the same trodden duller; 2 a flag with a small dark red-brown lozenge let into its middle."""
    rng = random.Random(415 + kind)
    noise = smooth_noise(rng, 16, 16, 5)
    img = blank(16, 16, HONEY[2])
    flags = ((0, 0, 16, 8), (0, 8, 9, 8), (9, 8, 7, 8)) if kind < 2 else ((0, 0, 16, 16),)
    for x0, y0, w, h in flags:
        base = rng.choice(((4.3, 4.6, 4.9), (3.4, 3.7, 4.0), (4.5,))[kind])
        for y in range(h - 1):
            for x in range(w - 1):
                put(img, x0 + x, y0 + y, tone(HONEY, base + (noise(x0 + x, y0 + y) - 0.5) * 1.3 + (0.5 if y == 0 and kind != 1 else 0)))
    if kind == 2:
        for y in range(16):
            for x in range(16):
                d = abs(x - 7) + abs(y - 7)
                if d <= 4:
                    put(img, x, y, HONEY[1] if d == 4 else tone(BRICK, 2.2 + (noise(x, y) - 0.5) * 1.4 + (1 if x + y < 13 and d == 3 else 0)))
    return img


def square_paving(kind):
    """16 x 16, the Great Square's inlay, calm: 0 a pale warm limestone flag, one to a block, a fine joint on two sides;
    1 four dark setts; 2 a flag of red sandstone."""
    rng = random.Random(461 + kind)
    noise = smooth_noise(rng, 16, 16, 4)
    pal = (SQ_PALE, SQ_DARK, SQ_RED)[kind]
    img = blank(16, 16, pal[0])
    n = 8 if kind == 1 else 16
    for y in range(16):
        for x in range(16):
            if x % n == n - 1 or y % n == n - 1:
                continue
            stone = (x // n * 3 + y // n * 5) % 4 * 0.3 if kind == 1 else 0
            put(img, x, y, tone(pal, 2.6 + stone + (noise(x, y) - 0.5) * 1.6 + (0.6 if y % n == 0 or x % n == 0 else 0)))
    return img


def library_gravel():
    """16 x 16: fine rolled gravel of the honey stone: small warm stones of many tones, duller than the flags."""
    rng = random.Random(418)
    noise = smooth_noise(rng, 16, 16, 4)
    img = blank(16, 16, HONEY[3])
    for y in range(16):
        for x in range(16):
            r = rng.random()
            t = 3.3 + (noise(x, y) - 0.5) * 1.4 + (1.5 if r > 0.88 else -2.0 if r < 0.1 else 0.7 if r > 0.6 else -0.6 if r < 0.3 else 0)
            c = tone(HONEY, t)
            put(img, x, y, tuple(int(v * 0.92 + 10) for v in c))
    return img


def library_beam(end=False):
    """16 x 16: a dark oak beam: long grain and a chamfer's light along its edges; its sawn end, rings about the heart."""
    rng = random.Random(420 + end)
    img = blank(16, 16, LIB_OAK[2])
    col, phase = [rng.choice((1.6, 2.0, 2.4, 2.8, 3.1)) for _ in range(16)], [rng.random() for _ in range(16)]
    for y in range(16):
        for x in range(16):
            if end:
                d = math.hypot(x - 7.2, (y - 8.2) * 1.1)
                t = 1.5 + (1.4 if int(d * 0.8) % 2 == 0 else 0) + min(d, 8) * 0.1 + (rng.random() - 0.5) * 0.8
                put(img, x, y, LIB_OAK[1] if min(x, y, 15 - x, 15 - y) == 0 else tone(LIB_OAK[1:], t - 1))
            else:
                t = col[x] + 0.5 * math.sin(2 * math.pi * (y / 16 + phase[x])) + (rng.random() - 0.5) * 0.6
                put(img, x, y, tone(LIB_OAK, t + (1.2 if x == 1 else -0.9 if x in (0, 15) else 0.6 if x == 14 else 0)))
    return img


def library_planks():
    """16 x 16: dark oak boards, four to the block, butted end to end."""
    rng = random.Random(422)
    img = blank(16, 16, LIB_OAK[0])
    for b in range(4):
        base, butt = rng.choice((2.6, 3.0, 3.4)), (5 + b * 7) % 16
        run = [rng.random() for _ in range(3)]
        for y in range(3):
            for x in range(16):
                t = base + (run[y] - 0.5) * 1.0 + (0.7 if y == 0 else 0) + 0.4 * math.sin((x + b * 3) * 0.8 + y) + (rng.random() - 0.5) * 0.6
                put(img, x, b * 4 + y, LIB_OAK[0] if x == butt else tone(LIB_OAK[1:], t))
    return img


def library_parquet():
    """16 x 16: oak parquet, waxed: squares of four strips, each square turned a quarter from the ones beside it
    (basket weave), the grain along each strip, every strip its own tone, a dark hair joint between."""
    rng = random.Random(423)
    img = blank(16, 16, PARQUET[0])
    tones = {}
    for y in range(16):
        for x in range(16):
            across = (x // 8 + y // 8) % 2 == 0  # this square's strips run east to west
            along, over = (x, y) if across else (y, x)
            key = (x // 8, y // 8, over % 8 // 2)
            if key not in tones:
                tones[key] = rng.choice((1.6, 2.1, 2.6, 3.1, 3.6))
            t = tones[key] + 0.45 * math.sin(along * 1.1 + key[2] * 2) + (rng.random() - 0.5) * 0.5 + (0.5 if over % 2 == 0 else 0)
            put(img, x, y, PARQUET[0] if along % 8 == 7 and over % 2 == 1 and rng.random() < 0.7 else tone(PARQUET[1:], t - (0.9 if along % 8 == 7 else 0)))
    return img


def library_panel():
    """16 x 16: oak wainscot: a raised field in a frame of stiles and rails, the field's bevel lit above and left."""
    rng = random.Random(424)
    img = blank(16, 16, LIB_OAK[2])
    grain = [rng.choice((2.2, 2.6, 3.0)) for _ in range(16)]
    for y in range(16):
        for x in range(16):
            frame = x < 3 or x > 12 or y < 3 or y > 12
            t = (grain[y] if frame and (y < 3 or y > 12) else grain[x]) + (rng.random() - 0.5) * 0.6
            if not frame:
                t += 0.5 + (1.3 if y == 3 or x == 3 else -1.4 if y == 12 or x == 12 else 0)
            elif x in (0, 15) or y in (0, 15):
                t -= 1.2
            put(img, x, y, tone(PARQUET, t - 0.4))  # a warm mid oak: the dark one made the wing rooms black
    return img


def library_balustrade():
    """16 x 16, cut out: an oak balustrade: a moulded handrail, turned balusters (a vase swelling low), a bottom rail."""
    rng = random.Random(425)
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for x in range(16):
        for y, t in ((0, 5), (1, 4), (2, 2), (13, 4), (14, 3), (15, 1)):
            put(img, x, y, tone(LIB_OAK, t + (rng.random() < 0.2)))
    for cx in (1, 5, 9, 13):
        for y in range(3, 13):
            half = (0, 0, 1, 1, 0, 0, 1, 1, 1, 0)[y - 3]
            for x in range(cx - half, cx + 2 + half):
                put(img, x, y, tone(LIB_OAK, 4.4 - (x - cx + half) * 1.1 - (0.8 if y in (3, 12) else 0)))
    return img


def library_shelf(kind, seed):
    """16 x 16: a bay of a bookcase a block wide: two shelves of books between oak uprights, the spines of many
    heights, widths and leathers, one leaning now and then, gilt bands on some; a gap where a book is out.
    kind 1 and 3: the lower shelf gives way to a panelled plinth; 2 and 3: a cornice over the upper shelf."""
    rng = random.Random(430 + seed * 7 + kind)
    img = blank(16, 16, LIB_OAK[0])
    for y in range(16):
        for x in (0, 15):
            put(img, x, y, LIB_OAK[3 if x == 0 else 1])
    plinth, cornice = kind in (1, 3), kind in (2, 3)
    rows = [(3 if cornice else 1, 7)] + ([] if plinth else [(9, 15)])  # each row of books: its top limit and its shelf board's row
    for top, board in rows:
        for x in range(1, 15):
            put(img, x, board, LIB_OAK[4])
        x = 1
        while x < 15:
            w = min(15 - x, rng.choice((1, 2, 2, 2, 3)))
            if rng.random() < 0.06:
                x += w  # a book out on a reader's table
                continue
            pal, h = rng.choice(BOOKS), min(board - top, rng.choice((4, 5, 5, 6, 6)))
            band = rng.random() < 0.4
            for dx in range(w):
                for dy in range(h):
                    y = board - 1 - dy
                    c = pal[1 if w == 1 else 2 if dx == 0 else 0 if dx == w - 1 else 1]
                    if band and dy in (1, h - 2) and h > 4:
                        c = BRASS[2 if dx == 0 else 1]
                    put(img, x + dx, y, c)
            x += w
    if cornice:
        for x in range(16):
            for y, t in ((0, 5), (1, 3), (2, 1)):
                put(img, x, y, LIB_OAK[t])
    if plinth:
        for x in range(1, 15):
            for y in range(8, 16):
                field = 3 <= x <= 12 and 10 <= y <= 13
                put(img, x, y, tone(LIB_OAK, (3.4 if field else 2.4) + (1 if y == 8 else -1.2 if y == 15 else 0) + (0.8 if field and y == 10 else 0) + (rng.random() - 0.5) * 0.5))
    return img


def library_brass():
    """16 x 16: turned brass, bright on its upper left."""
    rng = random.Random(440)
    img = blank(16, 16, BRASS[2])
    for y in range(16):
        for x in range(16):
            put(img, x, y, tone(BRASS, 2.2 + (1.2 if (x + y) % 16 < 5 else -0.8 if (x + y) % 16 > 11 else 0) + (rng.random() - 0.5) * 0.9))
    return img


# ---------------------------------------------------------------- the Market Hall: rose sandstone, grey oak, lime plaster, oak shingles

MKT_ROSE = [(102, 70, 62), (126, 89, 78), (147, 107, 93), (165, 124, 108), (181, 141, 124), (195, 158, 140), (208, 175, 157), (220, 192, 175)]
MKT_ROSE_MORTAR = (120, 92, 82)
MKT_OAK = [(34, 27, 22), (47, 37, 29), (61, 48, 37), (76, 60, 46), (92, 73, 56), (108, 87, 67)]
MKT_SHINGLE = [(44, 38, 33), (57, 49, 42), (71, 61, 52), (86, 74, 63), (101, 88, 75), (117, 103, 88), (134, 119, 102)]
MKT_SHINGLE_WET = [(int(r * 0.84), int(g * 0.86), int(b * 0.88)) for r, g, b in MKT_SHINGLE]
MKT_SHINGLE_SILVER = [(r + 12, g + 12, b + 13) for r, g, b in MKT_SHINGLE]
EM_SHINGLE = [(58, 30, 20), (78, 42, 27), (98, 55, 34), (118, 68, 41), (138, 82, 50), (158, 98, 60), (178, 116, 72)]   # the East Craft Market's russet oak
EM_SHINGLE_DARK = [(int(r * 0.86), int(g * 0.84), int(b * 0.84)) for r, g, b in EM_SHINGLE]
EM_SHINGLE_GOLD = [(min(255, r + 14), min(255, g + 10), b + 2) for r, g, b in EM_SHINGLE]


def market_stone(fn):
    """The Market Hall's stone: the Library's cut of stone drawn in a warm rose sandstone."""
    def run():
        global HONEY, HONEY_MORTAR
        old = HONEY, HONEY_MORTAR
        HONEY, HONEY_MORTAR = MKT_ROSE, MKT_ROSE_MORTAR
        try:
            return fn()
        finally:
            HONEY, HONEY_MORTAR = old
    return run


def market_oak(fn):
    """The Market Hall's timber: the Library's beams and boards in a greyer, weathered oak."""
    def run():
        global LIB_OAK
        old = LIB_OAK
        LIB_OAK = MKT_OAK
        try:
            return fn()
        finally:
            LIB_OAK = old
    return run


def market_shingle(pal=MKT_SHINGLE, seed=470):
    """16 x 16: split oak shingles, four courses, each of a few widths with a dark gap between, its butt in shadow and its head lit."""
    rng = random.Random(seed)
    img = blank(16, 16, pal[0])
    for row in range(4):
        y0, x = row * 4, rng.randint(0, 3)
        start = x
        while x < start + 16:
            w = rng.choice((3, 4, 4, 5))
            base = rng.choice((2.6, 3.0, 3.4, 3.8))
            for dy in range(4):
                for dx in range(w - 1):
                    t = base + (0.8 if dy == 0 else -1.4 if dy == 3 else 0) + (0.5 if dx == 0 else 0) + (rng.random() - 0.5) * 0.7
                    put(img, (x + dx) % 16, y0 + dy, tone(pal, t))
            x += w
    return img


# ---------------------------------------------------------------- the Bank: dark granite, silver granite, lead, marble, walnut, bronze
BANK_GRANITE = [(44, 42, 42), (56, 54, 53), (68, 65, 63), (80, 77, 74), (92, 88, 84), (105, 100, 95), (119, 113, 107), (134, 128, 121)]
BANK_GRANITE_JOINT = (30, 28, 28)
BANK_SILVER = [(112, 110, 106), (130, 127, 122), (146, 143, 137), (160, 157, 150), (172, 169, 162), (183, 180, 173), (194, 191, 185), (206, 203, 197)]
BANK_SILVER_MORTAR = (122, 118, 112)
BANK_WALNUT = [(34, 22, 15), (46, 30, 20), (60, 40, 26), (74, 50, 33), (88, 61, 40), (104, 73, 48)]
BANK_LEAD = [(58, 58, 56), (68, 68, 66), (78, 78, 75), (88, 88, 85), (98, 97, 94), (110, 109, 105)]
BANK_BRONZE = [(70, 48, 22), (96, 68, 32), (124, 90, 44), (152, 112, 56), (182, 138, 72), (212, 170, 98)]


def bank_speckle(img, rng, x0, y0, w, h, pal):
    """A granite's grain: a dark fleck and a pale one here and there over the stone."""
    for y in range(h):
        for x in range(w):
            r = rng.random()
            if r < 0.035:
                put(img, x0 + x, y0 + y, pal[2])
            elif r > 0.988:
                put(img, x0 + x, y0 + y, pal[-1])


def bank_rustic():
    """N x N: banded rusticated granite: courses one block high, stones two blocks long breaking joint, each face
    rock-pitched in broad clouds and proud; a deep chamfered channel under every course (its lit upper arris, its
    shadowed lower one) and only a fine upright joint between the stones of a course."""
    rng = random.Random(480)
    img = blank(N, N, BANK_GRANITE_JOINT)
    noise, cloud = smooth_noise(rng, N, N, 5), smooth_noise(rng, N, N, 14)
    for row in range(8):
        y0, off = row * 16, (row % 2) * 16 + (8 if row % 4 == 3 else 0)
        for k in range(4):
            x0 = (off + k * 32) % N
            base = rng.choice((3.1, 3.5, 3.9))
            for y in range(13):
                for x in range(31):
                    t = base + (noise((x0 + x) % N, y0 + y) - 0.5) * 1.1 + (cloud((x0 + x) % N, y0 + y) - 0.5) * 1.8 + (rng.random() - 0.5) * 0.7
                    t += 2.2 if y == 0 else 1.2 if y == 1 else -1.4 if y == 12 else -0.6 if y == 11 else 0
                    t += 0.6 if x == 0 else -0.8 if x == 30 else 0
                    put(img, x0 + x, y0 + y, tone(BANK_GRANITE, t))
            for x in range(32):  # the channel: shadow up under the course, a glint of the lower stone's arris at its foot
                put(img, x0 + x, y0 + 13, BANK_GRANITE[0])
                put(img, x0 + x, y0 + 14, BANK_GRANITE_JOINT)
                put(img, x0 + x, y0 + 15, BANK_GRANITE[1])
            bank_speckle(img, rng, x0 + 1, y0 + 2, 29, 9, BANK_GRANITE)
    return img


def bank_stone():
    """N x N: the upper storey's smooth silver-grey granite: long even courses, hair joints, a fine speckle."""
    rng = random.Random(481)
    img = blank(N, N, BANK_SILVER_MORTAR)
    noise = smooth_noise(rng, N, N, 8)
    y, prev = 0, ()
    for h in (16, 16, 16, 16, 16, 16, 16, 16):
        cuts = joints(rng, N, 24, 44, prev, gap=6)
        for a, b in zip(cuts, cuts[1:] + [cuts[0] + N]):
            stone_face(img, rng, a, y, b - a, h, rng.choice((3.8, 4.1, 4.4, 4.7)), BANK_SILVER, noise, chips=False)
            bank_speckle(img, rng, a + 1, y + 1, b - a - 2, h - 2, BANK_SILVER)
        prev, y = cuts, y + h
    return img


def bank_dressed(kind=0):
    """16 x 16: the silver granite cut smooth: 0 a block with a fine drafted margin, 1 a cornice (a lit roll and ovolo
    over a row of dentils in shade), 2 the column's drum, fluted: shallow hollows lit on their left."""
    rng = random.Random(482 + kind)
    img = blank(16, 16, BANK_SILVER[4])
    noise = smooth_noise(rng, 16, 16, 4)
    for y in range(16):
        for x in range(16):
            t = 4.6 + (noise(x, y) - 0.5) * 1.0 + (rng.random() - 0.5) * 0.4
            if kind == 0 and (x in (1, 14) or y in (1, 14)) and 0 < x < 15 and 0 < y < 15:
                t += -0.8 if x == 14 or y == 14 else 0.8
            if kind == 1:
                t = {0: 6.5, 1: 6.0, 2: 5.0, 3: 3.4, 4: 6.2, 5: 5.4, 6: 4.4, 7: 2.4}.get(y, 4.6) if y < 8 else (5.4 if x % 4 < 2 else 1.4) if y < 12 else {12: 2.6, 13: 5.8, 14: 5.0, 15: 3.6}[y]
            if kind == 2:
                f = x % 4
                t = 4.8 + (0.9 if f == 0 else -1.2 if f == 3 else -0.4 if f == 2 else 0.2) + (1.0 if x < 4 else -0.8 if x > 11 else 0) + (noise(x, y) - 0.5) * 0.8
            put(img, x, y, tone(BANK_SILVER, t))
    if kind == 0:
        bank_speckle(img, rng, 2, 2, 12, 12, BANK_SILVER)
    return img


def bank_lead():
    """16 x 16: sheet lead dressed over rolls: two sheets with a rounded seam down each, dull and softly mottled."""
    rng = random.Random(483)
    img = blank(16, 16, BANK_LEAD[2])
    noise = smooth_noise(rng, 16, 16, 5)
    for y in range(16):
        for x in range(16):
            s = x % 8
            t = 2.6 + (noise(x, y) - 0.5) * 1.6 + (rng.random() - 0.5) * 0.5 + (1.8 if s == 0 else -1.2 if s == 1 else 0.6 if s == 7 else 0)
            put(img, x, y, tone(BANK_LEAD, t))
    return img


def bank_marble(kind):
    """16 x 16, polished: 0 white marble with soft grey veins, 1 a green-black marble with pale veins, 2 a grey border
    stone with a fine line inlaid near one edge."""
    rng = random.Random(484 + kind)
    noise, vein = smooth_noise(rng, 16, 16, 6), smooth_noise(rng, 16, 16, 3)
    pal = ([(176, 174, 168), (196, 194, 188), (212, 210, 204), (226, 224, 218), (236, 234, 229), (244, 243, 239)],
           [(18, 26, 24), (26, 36, 33), (34, 46, 42), (44, 58, 52), (60, 76, 70), (150, 160, 152)],
           [(96, 94, 90), (112, 110, 105), (126, 124, 118), (140, 137, 131), (154, 151, 145), (182, 160, 110)])[kind]
    img = blank(16, 16, pal[3])
    for y in range(16):
        for x in range(16):
            v = abs(vein(x, y) - 0.5 + (x - y) * 0.02)
            t = 3.0 + (noise(x, y) - 0.5) * 1.4
            if kind == 0 and v < 0.05:
                t -= 2.0
            if kind == 1:
                t = 1.8 + (noise(x, y) - 0.5) * 1.6 + (3.2 if v < 0.035 else 0)
            if kind == 2:
                t = 2.6 + (noise(x, y) - 0.5) * 1.2 + (2.4 if y == 2 else -1.0 if y in (1, 3) else 0)
            if x == 15 or y == 15:
                t -= 0.8
            put(img, x, y, tone(pal, t))
    return img


def bank_coffer():
    """16 x 16: a coffer of the hall's ceiling: a moulded frame of pale plaster stepping in to a sunk field of deep
    green, a gilt rosette in its middle."""
    rng = random.Random(487)
    img = blank(16, 16, (214, 206, 190))
    for y in range(16):
        for x in range(16):
            d = min(x, y, 15 - x, 15 - y)
            c = (226, 220, 206) if d == 0 else (198, 190, 174) if d == 1 else (236, 230, 216) if d == 2 else (170, 160, 142) if d == 3 else (40, 58, 50)
            r = math.hypot(x - 7.5, y - 7.5)
            if d > 3 and r < 2.6:
                a = math.degrees(math.atan2(y - 7.5, x - 7.5)) % 45
                c = (226, 186, 92) if r < 1.2 or a < 26 else (168, 126, 52)
            if d == 3 and (x + y) % 3 == 0:
                c = (184, 174, 156)
            put(img, x, y, tuple(max(0, min(255, v + rng.randint(-3, 3))) for v in c))
    return img


def bank_parquet():
    """16 x 16: walnut parquet in herringbone, waxed, a hair joint between the strips."""
    rng = random.Random(488)
    img = blank(16, 16, BANK_WALNUT[1])
    tones = {}
    for y in range(16):
        for x in range(16):
            u = (x + y) % 16
            band = (x - y) // 4
            k = (band, u // 8)
            if k not in tones:
                tones[k] = rng.choice((2.4, 2.9, 3.3, 3.7, 4.1))
            t = tones[k] + 0.4 * math.sin(u * 0.9) + (rng.random() - 0.5) * 0.5 - (1.6 if (x - y) % 4 == 0 else 0)
            put(img, x, y, tone(BANK_WALNUT, t))
    return img


def bank_panel():
    """16 x 16: walnut wainscot: a raised field in stiles and rails, its bevel lit above and left, a bronze bead."""
    rng = random.Random(489)
    img = blank(16, 16, BANK_WALNUT[3])
    grain = [rng.choice((2.6, 3.0, 3.4)) for _ in range(16)]
    for y in range(16):
        for x in range(16):
            frame = x < 3 or x > 12 or y < 3 or y > 12
            t = (grain[y] if frame and (y < 3 or y > 12) else grain[x]) + (rng.random() - 0.5) * 0.6
            if not frame:
                t += 0.5 + (1.3 if y == 3 or x == 3 else -1.4 if y == 12 or x == 12 else 0)
            elif x in (0, 15) or y in (0, 15):
                t -= 1.4
            put(img, x, y, tone(BANK_WALNUT, t))
    for x in range(16):
        put(img, x, 1, BANK_BRONZE[3 + (x % 3 == 0)])
    return img


def bank_grille():
    """16 x 16, seen through: bronze bars, three upright and two across with bosses where they cross, over dark glass."""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y in range(16):
        for x in range(16):
            bar = x in (2, 7, 8, 13) or y in (5, 10)
            boss = x in (1, 2, 3, 6, 7, 8, 9, 12, 13, 14) and y in (4, 5, 6, 9, 10, 11) and (abs(x - 2) <= 1 or abs(x - 7.5) <= 1.5 or abs(x - 13) <= 1)
            if x in (0, 15) or y in (0, 15):
                img.putpixel((x, y), BANK_BRONZE[1] + (255,))
            elif bar or boss:
                img.putpixel((x, y), BANK_BRONZE[4 if x in (2, 7, 13) or y in (5, 10) and x % 2 else 3] + (255,))
            else:
                img.putpixel((x, y), (40, 46, 44, 120))
    return img


def bank_paving(kind):
    """16 x 16, the forecourt: 0 a grey granite flag, two to a block; 1 four dark granite setts; 2 a pale band flag."""
    rng = random.Random(490 + kind)
    noise = smooth_noise(rng, 16, 16, 4)
    pal = (BANK_GRANITE[2:], BANK_GRANITE[:6], BANK_SILVER[2:])[kind]
    img = blank(16, 16, pal[0])
    for y in range(16):
        for x in range(16):
            if kind == 0 and (y == 7 or y == 15 or x == 15 or (y < 8 and x == 9)):
                continue
            if kind == 1 and (x % 8 == 7 or y % 8 == 7):
                continue
            if kind == 2 and (x == 15 or y == 15):
                continue
            base = 3.0 if kind != 1 else 2.6 + (x // 8 * 3 + y // 8 * 5) % 4 * 0.4
            put(img, x, y, tone(pal, base + (noise(x, y) - 0.5) * 1.5 + (rng.random() - 0.5) * 0.6 + (0.6 if y % 8 == 0 else 0)))
    return img


def market_plaster():
    """16 x 16: lime plaster, warm white, softly uneven, a hair crack here and there."""
    rng = random.Random(473)
    img = blank(16, 16, (222, 210, 186))
    noise = smooth_noise(rng, 16, 16, 4)
    pal = [(184, 170, 146), (204, 191, 166), (218, 206, 182), (228, 217, 194), (236, 227, 206)]
    for y in range(16):
        for x in range(16):
            put(img, x, y, tone(pal, 2.4 + (noise(x, y) - 0.5) * 1.6 + (rng.random() - 0.5) * 0.5))
    for x, y in ((3, 4), (4, 5), (4, 6), (11, 10), (12, 11)):
        put(img, x, y, pal[1])
    return img


def market_louvre():
    """16 x 16: oak louvre boards, four slats sloping out, the dark of the roof space between them, a stile either side."""
    rng = random.Random(474)
    img = blank(16, 16, (20, 16, 13))
    for y in range(16):
        for x in range(16):
            if x < 2 or x > 13:
                put(img, x, y, tone(MKT_OAK, 2.4 + (1.0 if x in (0, 14) else -0.6) + (rng.random() - 0.5) * 0.5))
            elif y % 4 < 3:
                put(img, x, y, tone(MKT_OAK, (4.2 if y % 4 == 0 else 3.2 if y % 4 == 1 else 2.0) + (rng.random() - 0.5) * 0.6))
    return img


MCMETA = {"temple_water": {"animation": {"frametime": 8, "interpolate": True}}}


# ---------------------------------------------------------------- the Order Hall: ironstone, buff sandstone, black-and-white frame, black oak
ORD_IRON = [(58, 38, 28), (74, 49, 36), (89, 60, 44), (103, 70, 51), (117, 81, 59), (131, 93, 68), (145, 106, 79), (160, 121, 92)]
ORD_IRON_MORTAR = (92, 76, 62)
ORD_BUFF = [(132, 112, 82), (152, 131, 98), (170, 149, 113), (186, 165, 128), (199, 179, 142), (210, 191, 155), (220, 203, 168), (230, 215, 182)]
ORD_BUFF_MORTAR = (150, 130, 98)
ORD_BLACK = [(14, 12, 11), (20, 17, 15), (27, 23, 20), (34, 29, 25), (42, 36, 31), (52, 45, 38), (64, 56, 47)]
ORD_OAK = [(66, 44, 26), (86, 59, 35), (106, 74, 44), (126, 90, 54), (146, 106, 65), (164, 122, 77)]
ORD_PLASTER = [(158, 154, 146), (180, 177, 169), (198, 196, 189), (212, 210, 204), (224, 222, 217), (233, 232, 227), (240, 239, 235), (246, 245, 242)]


def order_stone(fn, pal=None, mortar=None):
    """The Order Hall's stone: the Library's cut drawn in rust-brown ironstone, or (pal given) in buff sandstone."""
    def run():
        global HONEY, HONEY_MORTAR
        old = HONEY, HONEY_MORTAR
        HONEY, HONEY_MORTAR = pal or ORD_IRON, mortar or ORD_IRON_MORTAR
        try:
            return fn()
        finally:
            HONEY, HONEY_MORTAR = old
    return run


def order_oak(fn, pal):
    def run():
        global LIB_OAK
        old = LIB_OAK
        LIB_OAK = pal
        try:
            return fn()
        finally:
            LIB_OAK = old
    return run


def order_layout(pattern):
    """A bay of the hall's frame, 4 x 4 blocks (64 texels): the post on the left, plate and sill; 0 four quatrefoil
    panels about a rail and a stud, 1 the window bay (studs either side of blocks 1-2 of rows 1-2, a head and a rail,
    two raking braces under it), 2 close studs with herringbone braces."""
    import draw_capital_houses as H
    f = H.Frame()
    f.rect(0, 0, 3, 63)
    f.rect(0, 0, 63, 3)
    f.rect(0, 60, 63, 63)
    if pattern == 0:
        f.rect(4, 30, 63, 33)
        f.rect(30, 4, 33, 29)
        f.rect(30, 34, 33, 59)
        for cx, cy in ((17, 17), (47, 17), (17, 47), (47, 47)):
            for lx, ly, a0, a1 in ((5.5, 0, 270, 360), (5.5, 0, 0, 90), (-5.5, 0, 90, 270), (0, 5.5, 0, 180), (0, -5.5, 180, 360)):
                f.arc(cx + lx, cy + ly, 5.4, a0, a1, width=3.2)
            f.pegs += [(cx - 1, cy - 12), (cx + 12, cy)]
        f.pegs += [(31, 2), (31, 31), (2, 31), (31, 61)]
    elif pattern == 1:
        f.rect(12, 4, 15, 47)
        f.rect(48, 4, 51, 47)
        f.rect(16, 12, 47, 15)
        f.rect(4, 48, 63, 51)
        f.rect(30, 52, 33, 59)
        f.line(16, 59.5, 30, 52.5, width=3.4)
        f.line(48, 59.5, 34, 52.5, width=3.4)
        f.pegs += [(13, 2), (49, 2), (13, 49), (49, 49), (31, 61), (2, 49)]
    else:
        f.rect(4, 30, 63, 33)
        xs = [4, 14, 18, 30, 34, 46, 50, 64]
        for x in (14, 30, 46):
            f.rect(x, 4, x + 3, 59)
        for i in range(4):
            a, b = xs[2 * i], xs[2 * i + 1]
            if i % 2 == 0:
                f.line(a, 29.5, b, 4.5, width=3.6)
                f.line(a, 34.5, b, 59.5, width=3.6)
            else:
                f.line(a, 4.5, b, 29.5, width=3.6)
                f.line(a, 59.5, b, 34.5, width=3.6)
        f.pegs += [(15, 2), (31, 2), (47, 2), (15, 31), (31, 31), (47, 31), (15, 61), (47, 61)]
    return f


def order_frame(pattern):
    """64 x 64: one bay of the black-and-white frame: tarred oak, near black, on white lime plaster."""
    import draw_capital_houses as H
    old = H.layout, H.OAK
    H.layout, H.OAK = order_layout, ORD_BLACK
    try:
        return H.bay(pattern, 610 + pattern, ORD_PLASTER)
    finally:
        H.layout, H.OAK = old


def order_plaster():
    """16 x 16: white lime plaster, softly uneven."""
    rng = random.Random(620)
    img = blank(16, 16, ORD_PLASTER[5])
    noise = smooth_noise(rng, 16, 16, 5)
    for y in range(16):
        for x in range(16):
            put(img, x, y, tone(ORD_PLASTER, 5.2 + (noise(x, y) - 0.5) * 1.6 + (rng.random() - 0.5) * 0.8))
    return img


def order_floor(kind):
    """16 x 16, the hall's floor: 0 a pale buff flag, two to a block; 1 a dark ironstone border flag; 2 honey oak boards."""
    if kind == 2:
        return order_oak(library_planks, ORD_OAK)()
    rng = random.Random(621 + kind)
    noise = smooth_noise(rng, 16, 16, 4)
    pal = (ORD_BUFF[1:], ORD_IRON[:7])[kind]
    img = blank(16, 16, pal[0])
    for y in range(16):
        for x in range(16):
            if x == 15 or y == 15 or kind == 0 and y == 7:
                continue
            put(img, x, y, tone(pal, 3.4 + (noise(x, y) - 0.5) * 1.4 + (rng.random() - 0.5) * 0.5 + (0.5 if y % 8 == 0 else 0)))
    return img



# ---------------------------------------------------------------- the Arena: weathered travertine, pale limestone, sand
ARENA_TRAV = [(92, 84, 70), (114, 105, 89), (136, 126, 108), (156, 146, 127), (173, 163, 144), (188, 179, 160), (201, 193, 175), (213, 207, 191)]
ARENA_TRAV_JOINT = (122, 113, 97)
ARENA_LIME = [(128, 123, 112), (149, 144, 133), (167, 162, 151), (183, 179, 169), (197, 194, 185), (209, 207, 199), (220, 218, 211), (230, 229, 223)]
ARENA_SAND = [(146, 118, 74), (164, 135, 87), (181, 151, 100), (196, 166, 114), (208, 180, 128), (219, 193, 142), (228, 205, 157)]
ARENA_OAK = [(40, 28, 18), (54, 38, 24), (68, 48, 31), (83, 59, 38), (98, 70, 46), (114, 83, 55)]


def arena_travertine():
    """16 x 16, tiling every way: two courses of travertine blocks, the joints of one course far from the other's, each
    stone a soft cloud of warm cream-grey, and the stone's own mark: little dark pores drawn out along the bedding."""
    rng = random.Random(4801)
    img = blank(16, 16, ARENA_TRAV_JOINT)
    noise = smooth_noise(rng, 16, 16, 4)
    for y0, cuts in ((0, (3, 12)), (8, (7, 16))):
        for a, b in zip(cuts, cuts[1:] + (cuts[0] + 16,)):
            base = rng.choice((3.6, 4.0, 4.4, 4.8))
            for y in range(7):
                for x in range(a, b - 1):
                    t = base + (noise(x % 16, y0 + y) - 0.5) * 1.4 + (0.9 if y == 0 else -0.8 if y == 6 else 0) + (rng.random() - 0.5) * 0.5
                    put(img, x, y0 + y, tone(ARENA_TRAV, t))
            for _ in range(5):  # pores: one to three texels long, darker at their middle
                px, py, n = rng.randrange(a, b - 1), y0 + rng.randrange(1, 6), rng.choice((1, 2, 2, 3))
                for i in range(n):
                    if (px + i) < b - 1:
                        put(img, px + i, py, tone(ARENA_TRAV, 1.2 if 0 < i < n - 1 or n == 1 else 2.0))
    return img


def arena_dressed():
    """16 x 16: the pale limestone of the bands, arches and barrier: one finely tooled block, a faint drafted margin."""
    rng = random.Random(4802)
    img = blank(16, 16, ARENA_LIME[3])
    noise = smooth_noise(rng, 16, 16, 4)
    for y in range(16):
        for x in range(16):
            if y == 15 or x == 15:
                put(img, x, y, ARENA_LIME[2])
                continue
            t = 4.4 + (noise(x, y) - 0.5) * 1.2 + (rng.random() - 0.5) * 0.4 + (0.8 if y == 0 or x == 0 else 0) + (-0.6 if (x + y) % 4 == 0 and 1 < x < 14 and 1 < y < 14 else 0)
            put(img, x, y, tone(ARENA_LIME, t))
    return img


def arena_sand(kind):
    """16 x 16, calm: 0 raked sand, the faintest furrows; 1 trampled, a shade darker and scuffed; 2 fresh, paler."""
    rng = random.Random(4803 + kind)
    noise = smooth_noise(rng, 16, 16, 4)
    base = (3.4, 2.4, 4.3)[kind]
    img = blank(16, 16, ARENA_SAND[3])
    for y in range(16):
        for x in range(16):
            r = rng.random()
            t = base + (noise(x, y) - 0.5) * (1.6 if kind == 1 else 1.0) + (0.7 if r > 0.9 else -0.7 if r < 0.08 else 0)
            if kind == 0 and y % 4 == 3:
                t -= 0.45
            put(img, x, y, tone(ARENA_SAND, t))
    return img


def arena_paving(kind):
    """16 x 16, calm: 0 a travertine flag, one to a block; 1 four dark setts; 2 a band of pale limestone."""
    rng = random.Random(4806 + kind)
    noise = smooth_noise(rng, 16, 16, 4)
    pal = (ARENA_TRAV, [(60, 56, 52), (74, 69, 64), (88, 83, 77), (102, 96, 89), (116, 110, 102), (130, 124, 115)], ARENA_LIME)[kind]
    img = blank(16, 16, pal[1])
    n = 8 if kind == 1 else 16
    for y in range(16):
        for x in range(16):
            if x % n == n - 1 or y % n == n - 1:
                continue
            stone = (x // n * 3 + y // n * 5) % 4 * 0.3 if kind == 1 else 0
            put(img, x, y, tone(pal, (3.0 if kind != 1 else 2.2) + stone + (noise(x, y) - 0.5) * 1.4 + (0.6 if y % n == 0 or x % n == 0 else 0)))
    return img


def arena_oak():
    """16 x 16: the benches' dark oak: boards along x, long grain, a dark gap between."""
    rng = random.Random(4809)
    img = blank(16, 16, ARENA_OAK[2])
    for y in range(16):
        k = y // 4
        shift = (k * 5) % 16
        for x in range(16):
            if y % 4 == 3:
                put(img, x, y, ARENA_OAK[0])
                continue
            g = math.sin((x + shift) * 0.8 + (y % 4) * 1.9) + math.sin(x * 0.31 + k * 1.7)
            put(img, x, y, tone(ARENA_OAK, 3.0 + (0.9 if g > 1.1 else -0.9 if g < -1.2 else 0) + (rng.random() - 0.5) * 0.6))
    return img


SLUM_GREY = [(46, 42, 38), (66, 61, 55), (84, 78, 70), (100, 94, 84), (116, 109, 98), (132, 125, 112), (148, 141, 128)]
SLUM_TAR = [(18, 16, 15), (26, 23, 21), (34, 30, 27), (44, 39, 35), (56, 50, 44), (70, 63, 56), (86, 78, 70)]


def slum_boards(kind):
    """16 x 16, the slum's boards: 0 grey boards on end, split and nailed, 1 a window boarded up (two planks across a dark
    hole in its frame), 2 tarred boards laid flat, the tar worn grey at the edges."""
    rng = random.Random(4901 + kind)
    img = blank(16, 16, SLUM_GREY[1])
    if kind == 1:
        for y in range(16):
            for x in range(16):
                frame = x < 2 or x > 13 or y < 2 or y > 13
                put(img, x, y, tone(SLUM_GREY, 3.4 + (rng.random() - 0.5) * 0.8) if frame else (22 + rng.randint(0, 6), 18 + rng.randint(0, 5), 16 + rng.randint(0, 4)))
        for y0, slope in ((4, 0.35), (10, -0.25)):        # two planks nailed across, a little askew
            for x in range(16):
                yc = y0 + (x - 8) * slope
                for dy in range(3):
                    y = round(yc) + dy
                    if 0 <= y < 16:
                        put(img, x, y, tone(SLUM_GREY, (4.2 if dy == 0 else 3.4 if dy == 1 else 2.2) + (rng.random() - 0.5) * 0.7))
                if x in (1, 14):
                    put(img, x, round(yc) + 1, (36, 34, 32))
        return img
    pal_ = SLUM_TAR if kind == 2 else SLUM_GREY
    for y in range(16):
        for x in range(16):
            u, v = (y, x) if kind == 0 else (x, y)          # boards on end (0) or laid flat (2), four to a block
            board = v // 4
            if v % 4 == 3:
                put(img, x, y, pal_[0])
                continue
            g = math.sin(u * 0.7 + board * 2.3) + math.sin(u * 0.23 + board)
            t = 3.2 + (0.8 if g > 1.0 else -0.7 if g < -1.1 else 0) + (rng.random() - 0.5) * 0.7 + ((board * 5) % 3 - 1) * 0.4
            if kind == 2 and (v % 4 == 0 or rng.random() < 0.06):
                t += 1.6                                    # the tar worn through to grey wood
            put(img, x, y, tone(pal_, t))
    for _ in range(3):                                      # nail heads, a rust streak under one
        x, y = rng.randrange(16), rng.randrange(16)
        if (x if kind == 0 else y) % 4 != 3:
            put(img, x, y, (30, 28, 26))
            if kind == 0 and y < 15:
                put(img, x, y + 1, (96, 60, 40))
    return img


TEXTURES = {
    **{f"slum_boards_{k}": (lambda k: lambda: slum_boards(k))(k) for k in range(3)},
    "order_stone": order_stone(library_ashlar), "order_dressed": order_stone(library_dressed, ORD_BUFF, ORD_BUFF_MORTAR),
    **{f"order_frame_{k}": (lambda k: lambda: order_frame(k))(k) for k in range(3)}, "order_beam": order_oak(library_beam, ORD_BLACK[1:]),
    "order_beam_end": order_oak(lambda: library_beam(True), ORD_BLACK[1:]), "order_plaster": order_plaster,
    **{f"order_floor_{k}": (lambda k: lambda: order_floor(k))(k) for k in range(3)}, "order_planks": order_oak(library_planks, ORD_OAK),
    "rampart_ashlar": ashlar, "rampart_ashlar_weathered": lambda: ashlar(1), "rampart_ashlar_mossy": lambda: ashlar(2), "capital_pennant": pennant, "capital_pennant_cloth": pennant_cloth, "capital_banner_cloth": lambda: banner_cloth(3, 10, 2), "capital_banner_cloth_large": lambda: banner_cloth(5, 14, 3), "capital_banner_rod": banner_rod, "window_glow": window_glow,"rampart_flagstones": flagstones, "rampart_dressed": dressed,
    "rampart_coping": coping_side, "rampart_coping_top": coping_top,
    **{f"merlon_{part}{end}": (lambda l, r, t: lambda: merlon_face(l, r, t))("l" in end, "r" in end, part == "top")
       for part in ("face", "top") for end in ("", "_l", "_r", "_lr")},
    "merlon_cap": merlon_cap, "loop_stone": loop_stone, "corbel": corbel,
    "royal_slate": slate, "royal_slate_top": slate_top,
    "noble_ashlar": noble_ashlar, "noble_dressed": noble_dressed,
    "royal_ashlar": royal_ashlar, "royal_dressed": royal_dressed, "royal_gilded": lambda: royal_dressed(True),
    "royal_leaded": royal_leaded,
    "arcane_ashlar": arcane_ashlar, "arcane_dressed": arcane_dressed, "arcane_silvered": lambda: arcane_dressed(True),
    "arcane_tile": lambda: slate(VIOLET, 65), "arcane_leaded": arcane_leaded, "arcane_crystal": arcane_crystal,
    "martial_rubble": martial_rubble, "martial_dressed": martial_dressed, "martial_dressed_block": martial_cut, "martial_banded": lambda: martial_cut(True),
    "martial_iron": martial_iron, "martial_panel": martial_panel, "martial_leaded": martial_leaded, "martial_tile": lambda: slate(OXBLOOD, 86), "martial_tile_b": lambda: slate(OXBLOOD_SOOT, 87), "martial_tile_c": lambda: slate(OXBLOOD_PALE, 88),
    "moonwood": moonwood, "moonleaf": moonleaf, "moonleaf_bloom": lambda: moonleaf(True),
    "cathedral_ashlar": cathedral_ashlar, "cathedral_dressed": cathedral_dressed, "cathedral_banded": lambda: cathedral_dressed(True), "cathedral_dark": cathedral_dark,
    "cathedral_slate": lambda: slate(CATH_SLATE, 111), "cathedral_slate_b": lambda: slate(CATH_SLATE_WET, 112), "cathedral_slate_c": lambda: slate(CATH_SLATE_GREY, 113),
    **{f"cathedral_tracery_{k}": (lambda k: lambda: cathedral_tracery(k))(k) for k in range(8)},
    "cathedral_glass_crimson": lambda: cathedral_glass(CRIMSON, 114), "cathedral_glass_ivory": lambda: cathedral_glass(IVORY_GLASS, 115), "cathedral_glass_amber": lambda: cathedral_glass(AMBER, 116),
    **{f"cathedral_pier_{k}": (lambda k: lambda: cathedral_pier(k))(k) for k in range(3)}, **{f"cathedral_floor_{k}": (lambda k: lambda: cathedral_floor(k))(k) for k in range(3)},
    "cathedral_rib": cathedral_rib, "cathedral_boss": cathedral_boss, "cathedral_louvre": cathedral_louvre, "cathedral_railing": cathedral_railing, "cathedral_door_0": lambda: cathedral_door(0), "cathedral_door_1": lambda: cathedral_door(1),
    **{f"cathedral_paving_{k}": (lambda k: lambda: cathedral_paving(k))(k) for k in range(3)}, "cathedral_gravel": cathedral_gravel, "cathedral_earth": cathedral_earth,
    **{f"cathedral_{b}_{k}": (lambda f, s, k: lambda: path_fringe(f, s, k))(f, s + i, k) for b, f, s in (("gravel", cathedral_gravel, 176), ("earth", cathedral_earth, 180))
       for i, k in enumerate(("edge", "corner", "inner"))},
    **{f"cathedral_carpet_{k}": (lambda k: lambda: cathedral_carpet(k))(k) for k in range(4)}, **{f"cathedral_inlay_{k}": (lambda k: lambda: cathedral_inlay(k))(k) for k in range(4)},
    "cathedral_gilt": cathedral_gilt, "cathedral_weathered": cathedral_weathered, "cath_sigil": cath_sigil,
    "temple_stone": temple_stone, "temple_stone_mossy": lambda: temple_stone(True), "temple_dressed": temple_dressed,
    **{f"temple_paving_{k}": (lambda k: lambda: temple_paving(k))(k) for k in range(3)}, "temple_gravel": temple_gravel, "temple_earth": temple_earth,
    "temple_litter": temple_litter, **{f"temple_moss_{k}": (lambda k: lambda: temple_moss(k))(k) for k in range(3)},
    "temple_bark": temple_bark, "temple_bark_mossy": lambda: temple_bark(True), "temple_raked": temple_raked,
    **{f"temple_{b}_{k}": (lambda f, s, k: lambda: path_fringe(f, s, k))(f, s + i, k) for b, f, s in (("gravel", temple_gravel, 251), ("earth", temple_earth, 256), ("raked", temple_raked, 277))
       for i, k in enumerate(("edge", "corner", "inner"))},
    "temple_roof": temple_roof, "temple_roof_b": lambda: temple_roof(VERDIGRIS_WET, 261), "temple_roof_c": lambda: temple_roof(VERDIGRIS_CHALK, 262),
    "temple_bronze": temple_bronze, "temple_sigil": temple_sigil, "temple_timber": temple_timber, "temple_timber_end": temple_timber_end,
    "temple_planks": temple_planks, "temple_lattice": temple_lattice, "temple_column": temple_column, "temple_boulder": temple_boulder,
    "temple_boulder_top": temple_boulder_top, "temple_monolith": temple_monolith, "temple_monolith_sigil": lambda: temple_monolith(True), "temple_water": temple_water,
    "library_ashlar": library_ashlar, "library_brick": library_brick, "library_dressed": library_dressed, "library_string": lambda: library_dressed(1), "library_cornice": lambda: library_dressed(2),
    **{f"library_sigil_{k}": (lambda k: lambda: library_sigil(k))(k) for k in range(3)},
    "library_slate": lambda: slate(LIB_SLATE, 441), "library_slate_b": lambda: slate(LIB_SLATE_WET, 442), "library_slate_c": lambda: slate(LIB_SLATE_MOSS, 443), "library_copper": library_copper,
    **{f"library_leaded_{k}": (lambda k: lambda: library_leaded(k))(k) for k in range(3)}, **{f"library_pier_{k}": (lambda k: lambda: library_pier(k))(k) for k in range(3)}, **{f"library_plinth_{k}": (lambda k: lambda: library_plinth(k))(k) for k in range(3)},
    "library_column": library_column, **{f"library_paving_{k}": (lambda k: lambda: library_paving(k))(k) for k in range(3)}, "library_gravel": library_gravel,
    **{f"library_gravel_{k}": (lambda s, k: lambda: path_fringe(library_gravel, s, k))(444 + i, k) for i, k in enumerate(("edge", "corner", "inner"))},
    "library_beam": library_beam, "library_beam_end": lambda: library_beam(True), "library_planks": library_planks, "library_parquet": library_parquet, "library_panel": library_panel,
    **{f"square_paving_{k}": (lambda k: lambda: square_paving(k))(k) for k in range(3)},
    "square_ashlar": square_stone(library_ashlar), "square_dressed": square_stone(library_dressed), "square_column": square_stone(library_column),
    "market_stone": market_stone(library_ashlar), "market_dressed": market_stone(library_dressed), "market_string": market_stone(lambda: library_dressed(1)),
    "market_column": market_stone(library_column), "market_beam": market_oak(library_beam), "market_beam_end": market_oak(lambda: library_beam(True)),
    "market_planks": market_oak(library_planks), "market_shingle": market_shingle, "market_shingle_b": lambda: market_shingle(MKT_SHINGLE_WET, 471),
    "market_shingle_c": lambda: market_shingle(MKT_SHINGLE_SILVER, 472), "market_plaster": market_plaster, "market_louvre": market_louvre,
    "eastmarket_shingle": lambda: market_shingle(EM_SHINGLE, 480), "eastmarket_shingle_b": lambda: market_shingle(EM_SHINGLE_DARK, 481), "eastmarket_shingle_c": lambda: market_shingle(EM_SHINGLE_GOLD, 482),
    "bank_rustic": bank_rustic, "bank_stone": bank_stone, "bank_dressed": bank_dressed, "bank_cornice": lambda: bank_dressed(1), "bank_column": lambda: bank_dressed(2),
    "bank_lead": bank_lead, **{f"bank_marble_{k}": (lambda k: lambda: bank_marble(k))(k) for k in range(3)}, "bank_coffer": bank_coffer, "bank_parquet": bank_parquet,
    "bank_panel": bank_panel, "bank_grille": bank_grille, **{f"bank_paving_{k}": (lambda k: lambda: bank_paving(k))(k) for k in range(3)},
    "arena_travertine": arena_travertine, "arena_dressed": arena_dressed, **{f"arena_sand_{k}": (lambda k: lambda: arena_sand(k))(k) for k in range(3)},
    **{f"arena_paving_{k}": (lambda k: lambda: arena_paving(k))(k) for k in range(3)}, "arena_oak": arena_oak,
    "library_balustrade": library_balustrade, **{f"library_shelf_{k}_{v}": (lambda k, v: lambda: library_shelf(k, v))(k, v) for k in range(4) for v in range(3)}, "library_brass": library_brass,
}


def paint():
    TEX.mkdir(parents=True, exist_ok=True)
    out = {}
    for name, f in TEXTURES.items():
        img = f()
        img.save(TEX / f"{name}.png")
        if name in MCMETA:
            (TEX / f"{name}.png.mcmeta").write_text(json.dumps(MCMETA[name], indent=2) + "\n", encoding="utf-8")
        out[name] = img
    banner_item().save(TEX.parent.parent / "item/capital_banner.png")
    return out


def preview(tex):
    """A wall elevation: 16 x 10 blocks of ashlar picked by position (as the game does), merlons and coping on top,
    plus a plain 16 x 16 tiling of vanilla-like stone bricks for scale. Scaled x4."""
    W, H = 18, 12
    img = Image.new("RGBA", (W * 16, H * 16), (150, 190, 230, 255))
    a = tex["rampart_ashlar"]
    for by in range(9):           # world y 0..8, drawn bottom up
        for bx in range(W):
            u, v = bx % 8, 7 - by % 8
            img.paste(a.crop((u * 16, v * 16, u * 16 + 16, v * 16 + 16)), (bx * 16, (H - 1 - by) * 16))
    y = (H - 1 - 9) * 16          # coping course at y 9
    for bx in range(W):
        img.paste(tex["rampart_coping"], (bx * 16, y))
    for bx in range(W):           # merlons two wide, one gap
        if bx % 3 == 2:
            continue
        left, right = bx % 3 == 0, bx % 3 == 1
        end = "_l" if left else "_r"
        img.paste(tex["merlon_face" + end], (bx * 16, y - 16))
        top = tex["merlon_top" + end].copy()
        cap = tex["merlon_cap"]
        top.paste(cap.crop((0, 0, 16, 3)), (0, 0))
        img.paste(top, (bx * 16, y - 32))
    img = img.resize((img.width * 4, img.height * 4), Image.NEAREST)
    sheet = Image.new("RGBA", (img.width + 40 + 16 * 4 * 4, img.height), (40, 40, 44, 255))
    sheet.paste(img, (0, 0))
    x = img.width + 20
    for i, name in enumerate(["rampart_flagstones", "rampart_dressed", "rampart_coping", "rampart_coping_top", "merlon_cap",
                              "loop_stone", "corbel", "royal_slate", "royal_slate_top"]):
        t = tex[name].resize((tex[name].width * 4, tex[name].height * 4), Image.NEAREST)
        if t.width > 64 * 4:
            t = t.resize((256, 256), Image.NEAREST)
        sheet.paste(t, (x + (i % 2) * 130, 10 + (i // 2) * 140)) if t.width <= 64 else sheet.paste(t, (x, 10 + 4 * 140 + 140))
    sheet.save(ROOT / "docs/concept/capital_wall_textures.png")


if __name__ == "__main__":
    t = paint()
    if "preview" in sys.argv:
        preview(t)
