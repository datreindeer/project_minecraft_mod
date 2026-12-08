"""Textures for the Capital's wall (docs/capital-plan.md): pixel art in the game's 16-texels-per-block scale.

Rampart Ashlar is one 128 x 128 picture of large coursed stones over 8 x 8 blocks; each block shows the part its
position picks (capital/CapitalBlocks), so the stones run across block edges and the wall shows no grid. Its top is a
128 x 128 picture of flagstones the same way. The rest are ordinary 16 x 16 textures.

Rampart Ashlar Weathered and Mossy are the same picture grimy and mossy (the lower wall and its foot); Capital Pennant the flag cloth; Capital Banner the great hanging banner's cloth, rod and icon.

Run: python scripts/draw_capital_blocks.py [preview]   (writes the textures; "preview" also draws a wall elevation
to docs/concept/capital_wall_textures.png)
"""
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


TEXTURES = {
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
}


def paint():
    TEX.mkdir(parents=True, exist_ok=True)
    out = {}
    for name, f in TEXTURES.items():
        img = f()
        img.save(TEX / f"{name}.png")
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
