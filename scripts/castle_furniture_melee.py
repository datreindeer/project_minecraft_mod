"""The Melee Guild's furniture: a fighters' hold's straw men and pells, racks of arms, its forge and grindstone, the
hall's boards and benches, bunks, the surgeon's and the quartermaster's corners, its banner, trophies and lights.
Deep red-brown leather, dark and bright iron, undyed linen, grey-brown oak, straw and grey wool: no city blue, no gold,
nothing of the castle's walnut, the Magic Guild's violet and silver or the Archery Guild's green and bronze.
Everything faces north (front to z = 0, the wall of a wall piece behind z = 16); left is west (x = 0). The textures are
this file's own (``mel_``).

A piece two cells high is drawn whole (y to 32) and cut into lower (part 0) and upper (part 1) by ``tall``; a run
east-west has part 0 single, 1 west end, 2 middle, 3 east end. The bunk is two long and two high: part 0 west lower,
1 west upper, 2 east lower, 3 east upper.

  python scripts/castle_furniture_melee.py <dir>            pictures of the set: a page a piece and sheet.png
  python scripts/castle_furniture_melee.py --check          that every blockstate, model and texture of the set is there
"""
import math
import random

from PIL import Image, ImageDraw

from castle_furniture_arcane import _cloth, _halves, _patches, _tex
from castle_furniture_archery import _rope, _straw, _straw_end
from castle_furniture_hall import flat, mirror
from castle_furniture_keep import split

NS, WE, UD = ("north", "south"), ("west", "east"), ("down", "up")
SIDES = NS + WE
OAK, OAK_D, OAK_L = (130, 108, 84), (90, 72, 54), (160, 138, 110)
DRK, DRK_D, DRK_L = (88, 72, 58), (58, 46, 38), (114, 96, 78)
PALE, PALE_D, PALE_L = (200, 174, 128), (152, 126, 86), (226, 204, 162)
LEA, LEA_D, LEA_L = (120, 50, 36), (80, 30, 24), (156, 78, 56)
IRON, IRON_D, IRON_L = (72, 74, 82), (42, 44, 50), (114, 118, 128)
STEEL, STEEL_D, STEEL_L = (178, 182, 190), (120, 124, 136), (234, 237, 242)
LIN, LIN_D, LIN_L = (222, 212, 188), (186, 174, 146), (240, 234, 216)
WOOL, WOOL_D, WOOL_L = (124, 124, 128), (92, 92, 98), (152, 152, 156)
SLATE = (50, 52, 58)
CHALK = (236, 234, 226)

# the patches of mel_bits: 0 bright iron 1 dark iron 2 leather 3 linen / 4 black 5 rope 6 chalk 7 dark leather /
# 8 clay 9 ink 10 red wax 11 bread / 12 pale wood 13 pewter 14 ember 15 water
BITS = [(204, 208, 216), (70, 72, 80), (120, 50, 36), (226, 216, 192), (22, 20, 22), (176, 150, 104), (236, 234, 226), (70, 30, 24),
        (150, 98, 68), (30, 30, 40), (140, 34, 30), (190, 140, 76), (206, 180, 132), (150, 152, 156), (240, 130, 40), (58, 84, 98)]

# shields as rows (y0, y1, x0, x1) of a board on the wall
HEATER = ((6, 15, 3, 13), (4, 6, 4, 12), (3, 4, 5, 11), (2, 3, 6, 10), (1, 2, 7, 9))
KITE = ((14, 15, 5, 11), (9, 14, 4, 12), (6, 9, 5, 11), (3, 6, 6, 10), (1, 3, 7, 9))
NOTCHED = ((13, 15, 3, 6), (13, 15, 8, 13), (6, 13, 3, 13), (4, 6, 4, 10), (3, 4, 5, 10), (2, 3, 6, 10), (1, 2, 7, 9))


def _disc_rows(r):
    """The half width of each pixel row of a disc of radius r, from its middle outwards."""
    return [round(math.sqrt(r * r - (d + 0.5) ** 2) + 0.2) for d in range(r)]


# ---------------------------------------------------------------- textures

def _wood(base, dark, light, joint=0):
    """Timber, the grain along x: calm long streaks, a short check here and there; ``joint``: a seam every so many rows."""
    mid = tuple((a + b) // 2 for a, b in zip(base, dark))

    def fn(x, y, r):
        g = math.sin(y * 1.9 + math.sin(x * 0.3) * 0.7)
        c = light if g > 0.9 else mid if g < -0.88 else base
        if (y, x // 5) in ((2, 1), (9, 0), (13, 2)) and x % 5 < 3:
            c = mid
        return dark if joint and y % joint == joint - 1 else c
    return fn


def _leather(x, y, r):
    """Oiled hide: even, a crease here and there, a worn shine."""
    if (x * 5 + y * 9) % 29 < 2:
        return LEA_D
    return LEA_L if (x + y * 3) % 13 == 0 else LEA


def _plate(base, dark, light):
    """Beaten iron: a slanting glint, a duller band, no rivets."""
    def fn(x, y, r):
        t = (x + y * 2) % 9
        return light if t == 0 else dark if t == 5 and y % 2 else base
    return fn


def _mail(x, y, r):
    """Rings in rows, every other row half a ring along."""
    if y % 2:
        return (70, 74, 84) if (x + y // 2) % 2 else (96, 100, 110)
    return (178, 182, 192) if (x + y // 2) % 2 == 0 else (124, 128, 138)


def _stone(x, y, r):
    g = math.sin(x * 0.9 + y * 0.4) + math.sin(y * 1.3 - x * 0.5)
    c = (154, 152, 147) if g > 1.25 else (118, 116, 114) if g < -1.35 else (136, 134, 130)
    return (96, 94, 94) if (x * 7 + y * 13) % 41 == 0 else c


def _boulder(x, y, r):
    """A lifting stone: warm pale fieldstone, worn smooth, a darker vein."""
    g = math.sin(x * 0.7 + y * 0.5) + math.sin(y * 1.1 - x * 0.4)
    c = (206, 196, 172) if g > 1.3 else (160, 148, 126) if g < -1.4 else (184, 173, 150)
    return (140, 128, 108) if (x - y * 2) % 13 == 0 and y % 3 else c


def _ashlar(x, y, r):
    """Dressed blocks, 8 x 4, their joints dark and their top edges lit."""
    c = _stone(x, y, r)
    if y % 4 == 3 or (x + (y // 4) * 4) % 8 == 0:
        return (80, 78, 78)
    return tuple(v + 16 for v in c) if y % 4 == 0 else c


def _wheel(x, y, r):
    """The side of a grindstone: rings of grit round an iron hub, its rim dark with water."""
    d = math.hypot(x - 7.5, y - 7.5)
    if d < 1.3:
        return IRON_L if (x, y) == (7, 7) else IRON
    c = (150, 142, 126) if 3.4 < d < 4.3 else (176, 168, 150)
    if d > 5.2:
        c = (124, 118, 108)
    return (196, 190, 172) if (x * 5 + y * 3) % 17 == 0 else c


def _grit(x, y, r):
    """The running face of the grindstone."""
    return (150, 144, 130) if (x + y * 3) % 5 else (118, 112, 100)


def _coals(x, y, r):
    """Glowing coals: lumps two pixels across, the heart of the fire between them."""
    cell, k = ((x // 2) * 7 + (y // 2) * 13) % 5, r.random()
    if cell == 0:
        return (255, 222, 120) if k < 0.5 else (252, 166, 54)
    if cell in (1, 3):
        return (232, 100, 30) if k < 0.6 else (168, 52, 22)
    return (54, 34, 30) if k < 0.7 else (104, 40, 26)


def _water(x, y, r):
    return (112, 138, 146) if (x + 3 * y) % 11 == 0 and x % 2 else (52, 76, 88)


_CUTS = {(x0 + s * i, y0 + i) for x0, y0, n, s in ((3, 2, 5, 1), (12, 7, 5, -1), (2, 9, 4, 1), (9, 1, 3, -1), (13, 12, 3, -1), (6, 12, 3, 1)) for i in range(n)}


def _hacked(x, y, r):
    """A post hewn by blades: fresh pale wood, the cuts slanting dark across it, a lit lip to each."""
    if (x, y) in _CUTS:
        return (84, 60, 44)
    return (234, 214, 172) if (x - 1, y) in _CUTS else (206, 178, 130) if x % 5 == 1 else (190, 160, 112)


def _ticking(x, y, r):
    """A straw mattress's linen, a grey stripe woven in."""
    return (132, 132, 138) if x % 4 == 1 else LIN_D if (x + y) % 5 == 0 else LIN


def _blanket(x, y, r):
    """Grey wool, two darker stripes near each end (along x)."""
    c = _cloth(WOOL, WOOL_D, WOOL_L)(x, y, r)
    return (70, 70, 78) if x in (2, 4, 11, 13) else c


def _page(x, y, r):
    if y % 3 == 1 and 1 <= x <= 14 and (x + y * 5) % 7:
        return (62, 50, 46)
    return (226, 212, 176) if (x + y) % 6 else (206, 190, 150)


def _face(x, y, r):
    """The straw man's sack head, 6 x 6 in the top left: two knots for eyes and a stitched mouth."""
    c = _cloth(LIN, LIN_D, LIN_L)(x, y, r)
    if (x, y) in ((1, 2), (4, 2)) or (y == 4 and x in (1, 3, 4)):
        return (52, 36, 30)
    return (176, 160, 130) if (x, y) in ((2, 4),) else c


def _tally(x, y, r):
    """The bouts chalked on slate: a name, then its strokes in fives."""
    c = (62, 64, 70) if (x * 3 + y * 7) % 11 == 0 else SLATE
    if y in (0, 15) or x in (0, 15):
        return c
    row, k = (y - 2) // 4, (y - 2) % 4
    if y < 2 or row > 2 or k == 3:
        return c
    if 1 <= x <= 5:                                               # the name: a scribble
        return CHALK if k == 1 and x != (3, 2, 4)[row] and x <= (5, 4, 5)[row] else c
    n = (4, 3, 2)[row]
    if 7 <= x <= 13 and (x - 7) % 2 == 0 and (x - 7) // 2 < n:
        return CHALK
    if n == 4 and k == 1 and 7 <= x <= 14:
        return (200, 198, 192)                                    # the fifth, struck across
    return c


def _shield(rows, design):
    """A shield's face as the viewer sees it (x = 16 - column): an iron rim round the board, its charge inside."""
    def inside(c, row):
        x, y = 15.5 - c, 15.5 - row
        return any(y0 < y < y1 and x0 < x < x1 for y0, y1, x0, x1 in rows)

    def fn(c, row, r):
        if not inside(c, row):
            return None
        if not all(inside(c + dx, row + dy) for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))):
            return IRON_L if (c + row) % 3 == 0 else IRON
        return design(c, row)
    return fn


def _heater(c, row):
    if abs(c - row + 1) <= 1:                                     # a linen bend
        return LIN if (c + row) % 4 else LIN_D
    return LEA if (c * 3 + row) % 7 else LEA_L


def _kite(c, row):
    if c in (7, 8) or row in (5, 6):                              # a red-brown cross
        return LEA if (c + row) % 5 else LEA_D
    return LIN if (c + row * 3) % 7 else LIN_D


def _hewn(c, row):
    """The trophy's shield: plain leather, hewn through to the pale board."""
    if (c, row) in ((6, 4), (7, 5), (8, 6), (10, 9), (9, 10), (5, 8), (5, 9), (11, 4), (8, 11)):
        return PALE_L
    if (c, row) in ((7, 4), (8, 5), (9, 6), (11, 9), (10, 10), (6, 8), (6, 9)):
        return (60, 24, 20)
    return LEA if (c * 3 + row) % 7 else LEA_D


def _round(rad, battered):
    """A round shield's face about (7.5, 7.5): quartered leather and linen (or bare hacked boards), rim and boss iron."""
    hw = _disc_rows(rad)

    def fn(x, y, r):
        ax, ay = abs(x - 7.5), abs(y - 7.5)
        if ay > rad or ax > hw[int(ay)]:
            return None
        d = math.hypot(ax, ay)
        if ay + 1 > rad or ax + 1 > hw[int(ay)] or (ay + 1 < rad and ax > hw[int(ay + 1)] and ay > 1):
            return IRON_L if (x + y) % 3 == 0 else IRON
        if d < 1.6:
            return STEEL_L if (x, y) == (7, 7) else STEEL if x <= 7 else STEEL_D
        if battered:
            c = OAK_D if x % 3 == 0 else OAK
            return PALE_L if (x * 5 + y * 3) % 11 == 0 else (58, 44, 34) if (x - y) % 7 == 0 else c
        q = (x < 7.5) != (y < 7.5)
        return (LEA if (x + y) % 5 else LEA_L) if q else (LIN if (x + y) % 5 else LIN_D)
    return fn


def _banner():
    """The guild's hanging, 16 x 32, the cloth at x 1..14, y 3..28, two tails under it: deep red-brown, a linen hem,
    a broad dark iron shield and two bright swords crossed over it, points up, their hilts and pommels dark below it."""
    img = Image.new("RGBA", (16, 32), (0, 0, 0, 0))
    rng = random.Random(913)
    shield = {(x, y) for y0, y1, x0, x1 in ((15, 23, 3, 12), (13, 14, 4, 11), (12, 12, 5, 10), (11, 11, 6, 9), (10, 10, 7, 8)) for y in range(y0, y1 + 1) for x in range(x0, x1 + 1)}
    rim = {p for p in shield if any((p[0] + dx, p[1] + dy) not in shield for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)))}
    blade, edge, hilt = {}, set(), set()
    for s in (1, -1):
        def col(i, s=s):
            return 3 + i if s > 0 else 12 - i

        def row(i):
            return 7 + (3 * i) // 2
        for i in range(10):
            x, y = col(i), row(i)
            if i < 2:
                hilt.update({(x, y), (x, y + 1)})
            else:
                for k in range(3):
                    blade[(x, y + k)] = STEEL_L if k else STEEL
                edge.update({(x + s, y), (x - s, y + 2)})
        x, y = col(2), row(2)
        hilt.update({(x - s, y + 1), (x - 2 * s, y + 2), (x - s, y + 2), (x + s, y - 1), (x + 2 * s, y - 2), (x + s, y - 2),      # the cross
                     (col(0) - s, 5), (col(0) - s, 6), (col(0), 5), (col(0), 6)})                                                # the pommel
    for y in range(0, 29):
        for x in range(1, 15):
            if y < 3 and abs(x - 7.5) < 3.6 - y:
                continue
            c = LEA if (x + y) % 4 else (128, 56, 40)
            if x in (1, 14) or y == 28 or (y < 3 and abs(x - 7.5) < 4.6 - y) or (y == 3 and 5 <= x <= 10):
                c = LIN if (x + y) % 2 else LIN_D
            elif y in (26, 27):
                c = LEA_D
            if (x, y) in shield:
                c = IRON_L if (x, y) in rim else IRON
                if (x, y) in edge:
                    c = IRON_D
            c = blade.get((x, y), c)
            if (x, y) in hilt:
                c = (26, 24, 28)
            n = rng.randint(-3, 3)
            img.putpixel((x, 31 - y), tuple(max(0, min(255, v + n)) for v in c) + (255,))
    return _halves(img)


def _great_banner():
    """The guild's war banner, 16 x 64 (four cells, bottom to top), the cloth at x 1..14 with two long tails: the same
    deep red-brown and linen hem as the banner, its dark iron shield and crossed bright swords drawn large, a dark
    stripe over and under them, iron studs along its head."""
    img = Image.new("RGBA", (16, 64), (0, 0, 0, 0))
    rng = random.Random(933)

    def in_shield(x, y):
        return 22 <= y <= 47 and abs(x - 7.5) < (6 if y >= 34 else (y - 21) / 2)
    blade, dark = {}, set()
    for s in (1, -1):
        for y in range(12, 57):
            xc = 2 + (y - 16) * 11 / 40
            for k in (0, 1):
                x = round(xc) + k
                x = x if s > 0 else 15 - x
                if y >= 23:
                    blade[(x, y)] = STEEL_L if k == (s > 0) else STEEL
                elif y >= 14:
                    dark.add((x, y))                                    # the grip
                else:
                    dark.update({(x, y), (x - s, y)})                   # the pommel
        for d in range(-3, 4):                                          # the cross
            x = round(2 + 6 * 11 / 40) + d
            dark.add((x if s > 0 else 15 - x, 22))
    for y in range(64):
        for x in range(1, 15):
            if y < 9 and abs(x - 7.5) < 4.2 - y * 0.45:
                continue                                                # between the tails
            c = LEA if (x + y) % 4 else (128, 56, 40)
            if x in (1, 14) or (y < 9 and abs(x - 7.5) < 5.2 - y * 0.45) or y >= 60:
                c = LIN if (x + y) % 2 else LIN_D
            elif y in (10, 11, 18, 19, 50, 51, 57, 58):
                c = LEA_D
            if y in (61, 62) and x % 3 == 2:
                c = IRON_L if y == 62 else IRON_D
            if in_shield(x, y):
                rim = not all(in_shield(x + dx, y + dy) for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)))
                c = IRON_L if rim else IRON if (x + y) % 5 else IRON_D
            c = blade.get((x, y), c)
            if (x, y) in dark:
                c = (26, 24, 28)
            n = rng.randint(-3, 3)
            img.putpixel((x, 63 - y), tuple(max(0, min(255, v + n)) for v in c) + (255,))
    return [img.crop((0, 48 - 16 * k, 16, 64 - 16 * k)) for k in range(4)]


def _textures():
    oak, drk, pale = _tex(_wood(OAK, OAK_D, OAK_L), 901, 2), _tex(_wood(DRK, DRK_D, DRK_L), 902, 2), _tex(_wood(PALE, PALE_D, PALE_L), 903, 2)
    straw, ban = _tex(_straw, 909), _banner()
    great = {f"mel_great_banner_{k}": t for k, t in enumerate(_great_banner())}
    return great | {"mel_oak_h": oak, "mel_oak_v": oak.transpose(Image.ROTATE_90), "mel_dark_h": drk, "mel_dark_v": drk.transpose(Image.ROTATE_90),
            "mel_pale_h": pale, "mel_pale_v": pale.transpose(Image.ROTATE_90),
            "mel_stave": _tex(_wood(OAK, OAK_D, OAK_L, joint=4), 904, 2).transpose(Image.ROTATE_90),
            "mel_leather": _tex(_leather, 905), "mel_iron": _tex(_plate(IRON, IRON_D, IRON_L), 906, 2), "mel_steel": _tex(_plate(STEEL, STEEL_D, STEEL_L), 907, 2),
            "mel_linen": _tex(_cloth(LIN, LIN_D, LIN_L), 908), "mel_wool": _tex(_cloth(WOOL, WOOL_D, WOOL_L), 910),
            "mel_straw": straw, "mel_straw_v": straw.transpose(Image.ROTATE_90), "mel_straw_end": _tex(_straw_end, 911),
            "mel_rope": _tex(_rope, 912, 3), "mel_mail": _tex(_mail, 914, 2), "mel_stone": _tex(_stone, 915, 4), "mel_ashlar": _tex(_ashlar, 916, 4), "mel_boulder": _tex(_boulder, 932, 3),
            "mel_wheel": _tex(_wheel, 917, 3), "mel_grit": _tex(_grit, 918, 3), "mel_coals": _tex(_coals, 919, 6), "mel_water": _tex(_water, 920, 2),
            "mel_hacked": _tex(_hacked, 921, 3), "mel_ticking": _tex(_ticking, 922, 3), "mel_blanket": _tex(_blanket, 923, 3), "mel_page": _tex(_page, 924, 2),
            "mel_face": _tex(_face, 925, 2), "mel_tally": _tex(_tally, 926, 2),
            "mel_shield_heater": _tex(_shield(HEATER, _heater), 927, 3), "mel_shield_kite": _tex(_shield(KITE, _kite), 928, 3),
            "mel_shield_hewn": _tex(_shield(NOTCHED, _hewn), 929, 3),
            "mel_shield_round": _tex(_round(6, False), 930, 3), "mel_buckler": _tex(_round(4, True), 931, 3),
            "mel_bits": _patches(BITS), "mel_banner_lo": ban[0], "mel_banner_hi": ban[1]}


# ---------------------------------------------------------------- the pieces

PREVIEW = {}        # id -> (kind, wall): how the pictures show the piece


def register(F):
    F.mats.update(_textures())
    OH, OV, DH, DV, PH, PV = ("mel_" + n for n in ("oak_h", "oak_v", "dark_h", "dark_v", "pale_h", "pale_v"))
    LE, IR, SL, LI, WO, ST, STV, SE, ROPE, BT = ("mel_" + n for n in ("leather", "iron", "steel", "linen", "wool", "straw", "straw_v", "straw_end", "rope", "bits"))
    STONE, ASHLAR, COALS, STAVE = "mel_stone", "mel_ashlar", "mel_coals", "mel_stave"

    def B(lo, hi, mat, **kw):
        """F.box; the material may be a dict face -> material ("*": the rest)."""
        m = mat if isinstance(mat, str) else mat["*"]
        el = F.box(lo, hi, m, **kw)
        if not isinstance(mat, str):
            for f, face in el["faces"].items():
                face["texture"] = "#" + mat.get(f, m)
        return el

    def block(bid, name, parts, kind="single", wall=False, **kw):
        PREVIEW["castle_melee_" + bid] = (kind, wall)
        F.block("castle_melee_" + bid, "Melee " + name, [flat(p) for p in parts], **kw)

    def tall(els):
        return split(flat(els), 1)

    def pat(i):
        x, y = i % 4 * 4, i // 4 * 4
        return {f: (x, y, x + 4, y + 4) for f in UD + SIDES}

    def bit(lo, hi, i, **kw):
        return B(lo, hi, BT, uv=pat(i), **kw)

    def turn(els, axis, angle, origin):
        """The elements turned as one about a line through origin."""
        els = flat(els if isinstance(els, list) else [els])
        for e in els:
            e["rotation"] = {"origin": [float(v) for v in origin], "axis": axis, "angle": angle}
        return els

    def sq(y0, y1, r, mat, cx=8, cz=8, **kw):
        return B((cx - r, y0, cz - r), (cx + r, y1, cz + r), mat, **kw)

    def rnd(y0, y1, r, mat, cx=8, cz=8, **kw):
        """A round of radius r, near enough: a square and the same square turned an eighth."""
        a = r * 0.82
        return [sq(y0, y1, a, mat, cx, cz, **kw), sq(y0, y1, a, mat, cx, cz, rot=("y", 45, (cx, y0, cz)), **kw)]

    def candle(x, y, z, h=3.0, w=1.0):
        return [B((x - w / 2, y, z - w / 2), (x + w / 2, y + h, z + w / 2), "wax"),
                B((x - 0.1, y + h, z - 0.1), (x + 0.1, y + h + 0.4, z + 0.1), "soot"),
                F.cross((x, y + h + 0.2, z), 2.4, 3.2, "flame")]

    def stepped(rows, z0, z1, mat, face=None):
        """A board cut in steps (rows of y0, y1, x0, x1); ``face``: its north face, painted as the viewer sees it."""
        m = mat if face is None else {"*": mat, "north": face}
        return [B((x0, y0, z0), (x1, y1, z1), m, uv={"north": (16 - x1, 16 - y1, 16 - x0, 16 - y0)} if face else None) for y0, y1, x0, x1 in rows]

    def disc(cx, cy, r, z0, z1, mat, face=None):
        """A disc standing across the piece (its faces north and south), in steps; ``face``: painted about (8, 8)."""
        hw, out, a = _disc_rows(r), [], 0
        m = mat if face is None else {"*": mat, "north": face, "south": face}
        for d in range(1, r + 1):
            if d == r or hw[d] != hw[a]:
                h = hw[a]
                for y0, y1 in (((-d, d),) if a == 0 else ((a, d), (-d, -a))):
                    uv = (8 - h, 8 - y1, 8 + h, 8 - y0)
                    out.append(B((cx - h, cy + y0, z0), (cx + h, cy + y1, z1), m, uv={"north": uv, "south": uv} if face else None))
                a = d
        return out

    def flipy(els, c):
        """The elements turned upside down about y = c."""
        els = flat(els if isinstance(els, list) else [els])
        for e in els:
            a, b = e["from"][1], e["to"][1]
            e["from"][1], e["to"][1] = 2 * c - b, 2 * c - a
            f = e["faces"]
            f["up"], f["down"] = f.get("down"), f.get("up")
            e["faces"] = {k: v for k, v in f.items() if v}
        return els

    # ---- arms. Each stands at x, its foot at y0, its front at z (0.6 thick): the piece turns or flips it as it needs.
    def sword(x, y0, z, n=17.0, w=1.6, guard=2.3, grip=4.0, hilt=LE):
        """Point down: the point, the blade n long, a cross of dark iron, the grip, the pommel."""
        t = y0 + n
        return [bit((x - w / 4, y0, z + 0.1), (x + w / 4, y0 + 1.2, z + 0.5), 0), B((x - w / 2, y0 + 1.2, z), (x + w / 2, t, z + 0.6), SL),
                B((x - guard, t, z - 0.3), (x + guard, t + 1, z + 0.9), IR),
                B((x - 0.5, t + 1, z - 0.1), (x + 0.5, t + 1 + grip, z + 0.7), hilt),
                B((x - 0.9, t + 1 + grip, z - 0.3), (x + 0.9, t + 2.4 + grip, z + 0.9), IR)]

    def axe(x, y0, z, n=25.0, double=False, s=1):
        """Head up: an oak haft, a bearded blade to the side s (or one to each side)."""
        t = y0 + n - 0.6
        els = [B((x - 0.5, y0, z - 0.1), (x + 0.5, y0 + n, z + 0.7), OV), B((x - 0.7, t - 4.6, z - 0.2), (x + 0.7, t - 1.6, z + 0.8), IR)]
        for k in ((s, -s) if double else (s,)):
            a, b, c, d = (sorted((x + k * v, x + k * w)) for v, w in ((0.7, 2.0), (2.0, 3.6), (3.6, 4.2), (0, 0)))
            els += [B((a[0], t - 4.2, z), (a[1], t - 2, z + 0.6), IR), B((b[0], t - 5.6, z), (b[1], t - 0.8, z + 0.6), SL),
                    bit((c[0], t - 5, z + 0.1), (c[1], t - 1.4, z + 0.5), 0)]
        if not double:                                            # the poll behind the blade
            a = sorted((x - s * 0.7, x - s * 1.5))
            els.append(B((a[0], t - 4, z), (a[1], t - 2.2, z + 0.6), IR))
        return els

    def spear(x, y0, z, n=24.0, head=4.0, wing=False, pennon=False):
        els = [B((x - 0.4, y0, z), (x + 0.4, y0 + n, z + 0.8), PV), B((x - 0.6, y0 + n, z - 0.1), (x + 0.6, y0 + n + 1, z + 0.9), IR),
               B((x - 0.5, y0 + n + 1, z + 0.1), (x + 0.5, y0 + n + 2, z + 0.7), SL), B((x - 1, y0 + n + 2, z + 0.1), (x + 1, y0 + n + head - 0.5, z + 0.7), SL),
               bit((x - 0.5, y0 + n + head - 0.5, z + 0.2), (x + 0.5, y0 + n + head + 1, z + 0.6), 0)]
        if wing:
            els.append(B((x - 1.7, y0 + n + 0.2, z + 0.1), (x + 1.7, y0 + n + 0.9, z + 0.7), IR))
        if pennon:
            els += [B((x + 0.4, y0 + n - 3.4, z + 0.3), (x + 2.6, y0 + n - 0.6, z + 0.5), LE), B((x + 2.6, y0 + n - 2.8, z + 0.3), (x + 3.6, y0 + n - 1.2, z + 0.5), LE)]
        return els

    def waster(x, z, top, across="x"):
        """A wooden practice sword, hilt up, its guard across x or z, the grip bound in leather."""
        g = (2.0, 0.4) if across == "x" else (0.4, 2.0)
        b = (0.7, 0.3) if across == "x" else (0.3, 0.7)
        return [B((x - b[0], top - 14, z - b[1]), (x + b[0], top - 5.5, z + b[1]), PV), B((x - g[0], top - 5.5, z - g[1]), (x + g[0], top - 4.5, z + g[1]), PH),
                B((x - 0.5, top - 4.5, z - 0.5), (x + 0.5, top - 1.2, z + 0.5), LE), B((x - 0.8, top - 1.2, z - 0.8), (x + 0.8, top, z + 0.8), PH)]

    def helm(cx, y, cz, nasal=True):
        """An iron helm sitting at y, looking north: the bowl, its bright rim, a ridge, the nasal."""
        return [B((cx - 3.3, y, cz - 2.8), (cx + 3.3, y + 2.4, cz + 2.8), IR), B((cx - 2.5, y + 2.4, cz - 2), (cx + 2.5, y + 3.6, cz + 2), IR),
                B((cx - 3.5, y - 0.4, cz - 3), (cx + 3.5, y + 0.4, cz + 3), SL), B((cx - 0.5, y + 0.4, cz - 2.95), (cx + 0.5, y + 3.75, cz + 2.2), SL),
                B((cx - 0.5, y - 2.4, cz - 3.1), (cx + 0.5, y, cz - 2.7), SL) if nasal else []]

    def stand(reach=23.0):
        """A cross foot with two braces and a post."""
        brace = B((10.6, 1, 7.7), (11.6, 6, 8.7), DV, rot=("z", 45, (11.1, 1.4, 8.2)))
        return [B((2, 0, 7), (14, 1.5, 9.4), OH), B((6.8, 0, 2.5), (9.2, 1.5, 13.5), OH), B((7, 1.5, 7.2), (9, reach, 9.2), DV), brace, mirror([brace])]

    # ---- the training dummy: a straw man bound to a post, a sack for a head under a dented helm, a battered
    # shield on one arm and a wooden sword tied to the other
    dummy = [stand(),
             B((4.5, 11, 5.5), (11.5, 22, 10.5), STV), B((5, 9.4, 6), (11, 11, 10), SE),
             [B((4.3, y, 5.3), (11.7, y + 1, 10.7), ROPE) for y in (13, 19)],
             B((0, 18.6, 7.4), (16, 20.4, 9), DH),                                                             # the arms' bar
             B((1, 17.8, 5.5), (4.5, 21.2, 10), ST), B((11.5, 17.8, 6.4), (15, 21.2, 10), ST),
             B((-0.6, 17.6, 6), (1, 21.4, 9.8), SE), B((15, 17.6, 6.6), (16.6, 21.4, 9.8), SE), B((5.6, 21.4, 6), (10.4, 22, 10), SE),
             B((5, 22, 5.5), (11, 28, 10.5), {"*": LI, "north": "mel_face"}, uv={"north": (0, 0, 6, 6)}), B((4.8, 22, 5.3), (11.2, 22.8, 10.7), ROPE),
             helm(8, 26.8, 8), bit((9.6, 27.6, 5.15), (10.6, 28.4, 5.2), 4, faces=("north",)),                 # a dent in it
             disc(4, 17, 4, 4.5, 5.5, OH, "mel_buckler"), B((3, 16, 3.9), (5, 18, 4.5), IR), bit((3.5, 16.5, 3.6), (4.5, 17.5, 3.9), 0),
             waster(13.8, 6, 30), B((13, 19, 5.3), (14.6, 20, 6.5), ROPE),
             B((3, 0, 3.2), (6, 0.3, 3.7), ST), B((10.5, 0, 11.6), (11, 0.3, 14.4), STV), B((11.6, 0, 4.4), (13.6, 0.3, 4.8), ST)]
    block("training_dummy", "Training Dummy", tall(dummy), "tall", shape=(4, 0, 5, 12, 16, 11))

    # ---- the pell: a striking post set in stones, bound with rope where the low cuts fall, hewn thin above
    cut = {"*": "mel_hacked", "up": DH, "down": DH}
    pell = [sq(0, 1.6, 4, STONE), B((3.6, 0, 5), (5.2, 2.4, 8.4), STONE), B((10.6, 0, 8), (12.4, 2, 11), STONE),
            B((5.5, 1.6, 5.5), (10.5, 13, 10.5), DV), B((5.2, 7, 5.2), (10.8, 11, 10.8), ROPE),
            B((6, 13, 6.2), (10.5, 16, 10.5), cut), B((6.6, 16, 5.6), (10, 19, 9.8), cut), B((5.8, 19, 6.4), (9.6, 22, 10.4), cut),
            B((5.5, 22, 5.5), (10.5, 28, 10.5), DV), B((5.3, 26, 5.3), (10.7, 27.2, 10.7), IR), bit((7.5, 26.3, 5.1), (8.5, 26.9, 5.3), 0),
            turn(flipy(waster(13, 8, 14), 8), "z", -22.5, (13, 0, 8)),                                          # a waster leant against it
            B((2.5, 0, 11.5), (4.5, 0.4, 12.3), PH), B((11, 0, 3), (11.8, 0.4, 4.6), PH), B((4, 0, 2.6), (5, 0.4, 3.2), PH)]   # chips
    block("pell", "Pell", tall(pell), "tall", shape=(5, 0, 5, 11, 16, 11))

    # ---- the sparring ring: posts with two ropes; a run of posts, a span of rope alone, a corner post
    def ropes(a, b, axis="x", sag=0.0):
        return [B((a, y - sag, 7.5), (b, y + 1 - sag, 8.5), ROPE) if axis == "x" else B((7.5, y - sag, a), (8.5, y + 1 - sag, b), ROPE) for y in (6.5, 11.5)]

    def ring_post(west, east, south=False):
        els = [sq(0, 1.2, 2.6, STONE), B((6.5, 1.2, 6.5), (9.5, 15, 9.5), DV), sq(15, 16, 1.8, IR), bit((7.5, 16, 7.5), (8.5, 16.5, 8.5), 0),
               [sq(y, y + 1.6, 1.8, ROPE) for y in (6.2, 11.2)],
               [B((6.3, 11.6, z), (9.7, 12.4, z + 0.2), IR, faces=("north", "south", "up", "down")) for z in (6.1, 9.7)]]
        return els + (ropes(9.5, 16) if east else []) + (ropes(0, 6.5) if west else []) + (ropes(9.5, 16, "z") if south else [])
    block("ring_post", "Ring Post", [ring_post(False, False), ring_post(False, True), ring_post(True, True), ring_post(True, False)], "run", shape=(6, 0, 6, 10, 16, 10))
    span = [ropes(0, 4), ropes(4, 12, sag=0.5), ropes(12, 16),
            B((7.2, 7.6, 7.4), (8.8, 11.2, 8.6), LI), B((7, 10.8, 7.3), (9, 12.2, 8.7), LI)]                    # a rag knotted on the top rope
    block("ring_rope", "Ring Rope", [span], "rope", shape=(0, 0, 7.2, 16, 13, 8.8))
    block("ring_corner", "Ring Corner Post", [ring_post(False, True, True)], "corner", shape=(6, 0, 6, 10, 16, 10))

    # ---- the weapon rack: two swords and two axes standing in an oak rack on the wall
    rack = [B((0.5, 0, 11.5), (15.5, 1.2, 16), OH), B((0.5, 1.2, 11.5), (15.5, 2, 12.2), DH),
            B((0, 0, 14.6), (1.5, 30, 16), DV), B((14.5, 0, 14.6), (16, 30, 16), DV),
            [B((1.5, y, 14.2), (14.5, y + 2, 16), OH) for y in (8, 21)],
            B((0, 29, 14.2), (16, 30.6, 16), DH), B((0.6, 30.6, 14.8), (15.4, 31.4, 16), OH),
            [B((x, y + 0.4, 14.05), (x + 0.8, y + 1.6, 14.2), IR, faces=("north", "up", "down", "west", "east")) for x in (0.35, 14.85) for y in (8, 21)],
            sword(2.6, 1.2, 13.2, n=17), sword(6.3, 1.2, 13.2, n=20, w=1.8, guard=2.6, grip=5),
            axe(9.8, 1.2, 13.2, n=26), axe(13, 1.2, 13.2, n=24, double=True),
            [[B((wx + d, y + 0.6, 12.4), (wx + d + 0.6, y + 1.4, 14.2), DV), bit((wx + d - 0.1, y + 0.5, 12.2), (wx + d + 0.7, y + 1.5, 12.4), 1)]
             for wx, d0 in ((2.6, 1.0), (6.3, 1.1), (9.8, 0.7), (13, 0.7)) for y in (8,) for d in (-d0 - 0.6, d0)]]
    block("weapon_rack", "Weapon Rack", tall(rack), "tall", True, shape=(0, 0, 11.5, 16, 16, 16), collide=False)

    # ---- the spear rack: five spears standing in a trestle of two rails, free of the wall
    side = [B((0.4, 0, 4), (2.6, 1.4, 12), OH), B((0.8, 1.4, 7), (2.2, 22, 9), DV), B((0.8, 1, 4.6), (2.2, 8, 5.8), DV, rot=("x", 22.5, (1.5, 1.4, 5.2))),
            B((0.8, 1, 10.2), (2.2, 8, 11.4), DV, rot=("x", -22.5, (1.5, 1.4, 10.8))), sq(22, 22.8, 1, IR, 1.5, 8)]
    spears = [side, mirror(side), B((2.2, 2.4, 6.4), (13.8, 3.6, 9.6), OH), B((2.2, 3.6, 6.4), (13.8, 4.4, 7), DH), B((2.2, 3.6, 9), (13.8, 4.4, 9.6), DH),
              B((2.2, 18, 6.6), (13.8, 19.4, 7.4), OH), B((2.2, 18, 8.6), (13.8, 19.4, 9.4), OH),
              [B((x, 18, 7.4), (x + 0.5, 19.4, 8.6), DH) for x in (2.2, 4.75, 7.3, 9.85, 12.4, 13.3)],
              spear(3.5, 3.6, 7.6, 22.5), spear(6, 3.6, 7.6, 22.5, 4.5, wing=True), spear(8.6, 3.6, 7.6, 21.5, pennon=True), spear(11.1, 3.6, 7.6, 23), spear(12.9, 3.6, 7.6, 22, 3.5)]
    block("spear_rack", "Spear Rack", tall(spears), "tall", shape=(0, 0, 5, 16, 16, 11))

    # ---- the shields on the wall: a heater, a round shield, a kite, each on its hook
    def hung(top):
        return [B((7.4, top - 0.4, 15.2), (8.6, top + 0.9, 16), IR), bit((7.6, top + 0.2, 15), (8.4, top + 0.7, 15.2), 0)]

    def boss(y):
        return [B((6.5, y - 1.5, 14), (9.5, y + 1.5, 14.6), IR), B((7.2, y - 0.8, 13.5), (8.8, y + 0.8, 14), SL)]
    heater = [stepped(HEATER, 14.6, 16, OH, "mel_shield_heater"), hung(15)]
    roundel = [disc(8, 8, 6, 14.6, 16, OH, "mel_shield_round"), boss(8), hung(14)]
    kite = [stepped(KITE, 14.6, 16, OH, "mel_shield_kite"), boss(11.5), hung(15)]
    block("shield_wall", "Shield", [heater, roundel, kite], "variants", True, shape=(3, 1, 13.5, 13, 15, 16), collide=False)

    # ---- the armour stand: a mail shirt and a helm on a cross post, a belt round it
    mail = "mel_mail"
    armour = [stand(24.5), B((1.5, 20.6, 7.4), (14.5, 22.2, 9), DH),
              B((4, 9, 5.6), (12, 23, 10.4), mail), B((4, 7.6, 5.6), (7.4, 9, 10.4), mail), B((8.6, 7.6, 5.6), (12, 9, 10.4), mail),   # the skirt, split
              B((1, 16.5, 6), (4, 23, 10), mail), B((12, 16.5, 6), (15, 23, 10), mail),
              B((3.8, 12.6, 5.4), (12.2, 14.2, 10.6), LE), B((7, 12.4, 5.1), (9, 14.4, 5.4), SL), bit((7.5, 12.9, 5), (8.5, 13.9, 5.1), 4, faces=("north",)),
              B((0.8, 22.4, 5.7), (5, 23.6, 10.3), LE), B((11, 22.4, 5.7), (15.2, 23.6, 10.3), LE),             # leather at the shoulders
              B((5.6, 23, 6), (10.4, 25.4, 10), mail),                                                         # the coif
              helm(8, 25.4, 8, nasal=False), B((7.5, 22.8, 4.9), (8.5, 25.4, 5.3), SL),
              bit((5.4, 24, 5.15), (7.5, 24.8, 5.2), 4, faces=("north",)), bit((8.5, 24, 5.15), (10.6, 24.8, 5.2), 4, faces=("north",))]
    block("armour_stand", "Armour Stand", tall(armour), "tall", shape=(4, 0, 5, 12, 16, 11))

    # ---- the grindstone: a wheel standing in a trough of water, its crank driven by a treadle
    grind = [[B((x, 0, z), (x + 1.6, 5, z + 1.6), DV) for x in (2, 12.4) for z in (4.8, 9.6)],
             B((1.5, 5, 4.5), (14.5, 6, 11.5), OH), B((1.5, 6, 4.5), (14.5, 8.5, 5.5), OH), B((1.5, 6, 10.5), (14.5, 8.5, 11.5), OH),
             B((1.5, 6, 5.5), (2.5, 8.5, 10.5), OH), B((13.5, 6, 5.5), (14.5, 8.5, 10.5), OH),
             F.box((2.5, 7.8, 5.5), (13.5, 7.8, 10.5), "mel_water", faces=("up",)),
             disc(8, 12, 6, 6.9, 9.1, "mel_grit", "mel_wheel"),
             B((7.2, 8.5, 4.5), (8.8, 12.9, 5.5), DV), B((7.2, 8.5, 10.5), (8.8, 12.9, 11.5), DV),               # the bearers
             B((7.4, 11.4, 3.4), (8.6, 12.6, 12.4), IR),                                                        # the axle
             B((8.6, 11.7, 3.4), (11.2, 12.3, 4), IR), B((10.5, 11.6, 1.4), (11.2, 12.4, 3.4), IR),             # the crank
             B((10.5, 3, 1.4), (11.2, 11.6, 2), IR),                                                            # its rod
             turn(B((9.4, 0.4, 0.6), (12.3, 1.2, 7.2), OH), "x", 22.5, (10.8, 0.8, 7)), B((9.2, 0, 6.4), (12.5, 1, 7.6), DH),   # the treadle
             B((3, 8.5, 4.4), (6, 8.9, 5.6), LI), B((3.4, 6.6, 4.3), (5.6, 8.5, 4.5), LI)]                      # a rag over the trough's edge
    block("grindstone", "Grindstone", [grind], shape=(1, 0, 3, 15, 16, 12))

    # ---- the forge hearth: a raised hearth of dressed stone, coals glowing in its bed, a fireback, wood under
    # it and the smith's tongs and hammer hung at its front. Only the coals are unshaded, so only they shine.
    def glow(lo, hi, **kw):
        return F.box(lo, hi, COALS, shade=False, **kw)
    hearth = [B((0, 0, 1), (16, 8, 16), ASHLAR),
              B((0, 8, 1), (16, 10.5, 3), STONE), B((0, 8, 13), (16, 10.5, 16), STONE), B((0, 8, 3), (2, 10.5, 13), STONE), B((14, 8, 3), (16, 10.5, 13), STONE),
              B((0, 10.5, 13.5), (16, 16, 16), ASHLAR), F.box((3, 10.5, 13.45), (13, 15, 13.45), "soot", faces=("north",)),
              B((0, 9.2, 0.8), (16, 10, 1), IR, faces=("north", "up", "down", "west", "east")), [bit((x, 9.3, 0.7), (x + 0.6, 9.9, 0.8), 0) for x in (1.2, 5.4, 10, 14.2)],
              glow((2, 8, 3), (14, 9.4, 13), faces=("up",)), glow((3.5, 9.4, 4.5), (7, 10.6, 8)), glow((8, 9.4, 7), (12.5, 10.4, 11.5)), glow((4.5, 9.4, 9.5), (7, 10.2, 12)),
              bit((9.5, 9.4, 4), (12, 10, 6), 4), bit((6, 10.6, 5.5), (7.5, 11.2, 7), 4),                        # dead coal
              F.box((5, 0.5, 0.97), (11, 6, 0.97), "soot", faces=("north",)),                                   # the wood store's mouth
              [B((x, y, 0.5), (x + 1.8, y + 1.8, 1.2), {"*": DH, "north": PH}) for x, y in ((5.3, 0.5), (7.2, 0.5), (9.1, 0.5), (6.2, 2.3), (8.2, 2.3))],
              B((1.8, 7.2, 0.4), (4.2, 7.8, 1), IR), B((2.3, 2, 0.5), (2.8, 7.2, 0.9), IR), B((3.2, 2, 0.5), (3.7, 7.2, 0.9), IR), B((2.3, 1.2, 0.5), (3.7, 2, 0.9), IR),   # tongs
              B((12, 7.2, 0.4), (14.4, 7.8, 1), IR), B((12.9, 2.4, 0.5), (13.5, 7.2, 1), OV), B((11.9, 1, 0.3), (14.5, 2.6, 1), IR),                                   # a hammer
              B((10.4, 10.5, 0.2), (11, 11.1, 7), IR), bit((10.2, 10.4, -0.4), (11.2, 11.2, 0.2), 7)]             # the poker, its end in the fire
    block("forge_hearth", "Forge Hearth", [hearth], shape=(0, 0, 1, 16, 16, 16), light=13)

    # ---- the lifting stones: rounded boulders of pale fieldstone, a thick iron ring standing from each, its
    # weight chalked on its face
    def lift(x0, z0, w, h, d, marks=0):
        x1, z1, cx, cz, R = x0 + w, z0 + d, x0 + w / 2, z0 + d / 2, "mel_boulder"
        k = 2 if w >= 6 else 1                                    # how deep the corners are cut
        r, t = (max(1.5, w * 0.28), 1.0 if w >= 5 else 0.8)       # the ring: half its width, its thickness
        rh = r * 1.5 + t
        return [B((x0 + k, 0, z0 + k), (x1 - k, h, z1 - k), R), B((x0 + k / 2, 0.5, z0 + k / 2), (x1 - k / 2, h - 0.5, z1 - k / 2), R),
                B((x0, 1 + k / 2, z0 + k), (x1, h - 1 - k / 2, z1 - k), R), B((x0 + k, 1 + k / 2, z0), (x1 - k, h - 1 - k / 2, z1), R),
                B((cx - r - 0.4, h, cz - t), (cx + r + 0.4, h + 0.4, cz + t), IR),                                       # the plate it is leaded into
                B((cx - r, h, cz - t / 2), (cx - r + t, h + rh, cz + t / 2), IR), B((cx + r - t, h, cz - t / 2), (cx + r, h + rh, cz + t / 2), IR),
                B((cx - r, h + rh - t, cz - t / 2), (cx + r, h + rh, cz + t / 2), IR),
                [bit((cx - marks * 0.5 + i + 0.2, h * 0.38, z0 - 0.04), (cx - marks * 0.5 + i + 0.8, h * 0.38 + (1.2 if h < 5 else 2), z0), 6, faces=("north",)) for i in range(marks)]]
    chalk = [bit((3, 0, 13.6), (5.4, 0.2, 15), 6), bit((11.6, 0, 7.6), (13, 0.2, 8.4), 6)]
    block("weights", "Lifting Stones", [[lift(1, 4.5, 8, 8, 8, 4), lift(10, 1.5, 5, 5, 5, 2), lift(11, 10, 3, 3, 3, 1), chalk],
                                        [lift(2.5, 2.5, 11, 10, 11, 5), chalk[:1]],
                                        [lift(1, 2, 7, 6, 7, 3), lift(9.5, 8.5, 5, 4, 5, 2), chalk[1:]]], "variants", shape=(1, 0, 2, 15, 10, 14))

    # ---- the weight bar: an iron bar on two forked rests, a hewn stone pinned to each end
    def bar(left, right):
        x0, x1 = (1 if left else 0), (15 if right else 16)
        w = 2 if left and right else 3                             # the stones thinner on a bar one cell long
        els = [B((x0, 7, 7.5), (x1, 8, 8.5), IR)]
        for on, at in ((left, 1.8), (right, 14.2 - w)):
            if on:
                els += [B((at, 4.5, 4.5), (at + w, 10.5, 11.5), STONE), B((at, 4, 5.5), (at + w, 11, 10.5), STONE),
                        B((at - 0.6, 6.6, 7.1), (at, 8.4, 8.9), IR), B((at + w, 6.6, 7.1), (at + w + 0.6, 8.4, 8.9), IR)]
        for at in ([4.9, 9.5] if left and right else [9.6] if left else [4.8] if right else [7.2]):
            els += [B((at, 0, 3.5), (at + 1.6, 1.2, 12.5), OH), B((at, 1.2, 7), (at + 1.6, 7, 9), DV),
                    B((at, 7, 6.4), (at + 1.6, 8.8, 7.5), DV), B((at, 7, 8.5), (at + 1.6, 8.8, 9.6), DV),
                    B((at + 0.2, 1, 4.6), (at + 1.4, 5.4, 5.6), DV, rot=("x", 22.5, (at + 0.8, 1.2, 5.1))), B((at + 0.2, 1, 10.4), (at + 1.4, 5.4, 11.4), DV, rot=("x", -22.5, (at + 0.8, 1.2, 10.9)))]
        return els
    block("weight_bar", "Weight Bar", [bar(True, True), bar(True, False), bar(False, False), bar(False, True)], "run", shape=(0, 0, 4, 16, 12, 12))

    # ---- the sandbag frame: a timber gallows, a leather bag of sand hung from its beam
    gpost = [B((0, 0, 3.5), (3, 1.5, 12.5), OH), B((0.5, 1.5, 7), (2.5, 29, 9), DV),
             B((0.9, 1, 4.4), (2.1, 8, 5.6), DV, rot=("x", 22.5, (1.5, 1.4, 5))), B((0.9, 1, 10.4), (2.1, 8, 11.6), DV, rot=("x", -22.5, (1.5, 1.4, 11))),
             B((2.2, 22.5, 7.4), (3.4, 29.5, 8.6), DV, rot=("z", -45, (2.8, 23, 8)))]
    gallows = [gpost, mirror(gpost), B((0, 29, 6.8), (16, 31.4, 9.2), DH), [B((x, 28.8, 6.6), (x + 1, 31.6, 9.4), IR) for x in (1, 14)],
               B((6.9, 28.6, 6.6), (9.1, 31.7, 9.4), ROPE), B((7.5, 24, 7.5), (8.5, 28.6, 8.5), ROPE),          # lashed round the beam
               B((6, 23, 6), (10, 24, 10), LE), B((5, 9, 5), (11, 23, 11), LE), B((6, 8, 6), (10, 9, 10), LE),
               B((4.8, 20.5, 4.8), (11.2, 21.5, 11.2), ROPE), B((4.85, 12, 4.85), (11.15, 13, 11.15), "mel_iron"),
               B((6.5, 14.5, 4.9), (9, 18, 5), LI, faces=("north",)), bit((7.7, 9, 4.9), (8.3, 23, 5), 7, faces=("north",)),   # a patch, the seam
               B((6.5, 0, 6.6), (9.5, 0.3, 9.6), LI)]                                                           # sand under it
    block("sandbag_frame", "Sandbag Frame", tall(gallows), "tall", shape=(0, 0, 5, 16, 16, 11))

    # ---- the practice bin: wooden swords standing hilts up in a barrel
    def plan(y0, y1, r, mat, **kw):
        """A round of radius r in boxes square to the piece: a cross, its inner corners filled."""
        return [B((8 - r, y0, 8 - r + 2), (8 + r, y1, 8 + r - 2), mat, **kw), B((8 - r + 2, y0, 8 - r), (8 + r - 2, y1, 8 + r), mat, **kw),
                B((8 - r + 1, y0, 8 - r + 1), (8 + r - 1, y1, 8 + r - 1), mat, **kw)]

    def cask(top, r=5.0, inside="soot"):
        """A barrel standing: narrow at foot and head, a bulge between, two iron hoops, its open head ``inside``."""
        wood = {"*": STAVE, "up": OH, "down": OH}
        a, b = round(top * 0.3), top - round(top * 0.3)
        return [plan(0, a, r - 0.5, wood), plan(a, b, r, wood), plan(b, top, r - 0.5, wood),
                plan(a - 1.4, a - 0.4, r - 0.25, IR), plan(b + 0.4, b + 1.4, r - 0.25, IR),
                plan(top + 0.02, top + 0.04, r - 1.5, inside, faces=("up",))]
    wbin = [cask(11),
            waster(5.8, 6.6, 22), waster(10, 6.2, 20.5, "z"), waster(8.2, 9.8, 23.5),
            turn(waster(6.6, 9.4, 22, "z"), "z", 22.5, (6.6, 10, 9.4)), turn(waster(10.4, 8.6, 22.5), "z", -22.5, (10.4, 10, 8.6))]
    block("practice_bin", "Practice Sword Bin", [wbin], shape=(3, 0, 3, 13, 11, 13))

    # ---- the hall table: a heavy board on trestle ends, iron-strapped, the fighters' meal left on it
    def tankard(x, z):
        return [B((x - 1.1, 15, z - 1.1), (x + 1.1, 17.6, z + 1.1), STAVE), B((x - 1.2, 15.4, z - 1.2), (x + 1.2, 15.9, z + 1.2), IR), B((x - 1.2, 16.8, z - 1.2), (x + 1.2, 17.3, z + 1.2), IR),
                B((x + 1.1, 15.5, z - 0.3), (x + 1.9, 17.1, z + 0.3), OV), bit((x - 0.8, 17.6, z - 0.8), (x + 0.8, 17.65, z + 0.8), 3, faces=("up",))]

    def trencher(x, z):
        return [B((x - 2, 15, z - 1.6), (x + 2, 15.4, z + 1.6), PH), bit((x - 1.4, 15.4, z - 1), (x + 0.6, 16.4, z + 1), 11), bit((x + 0.8, 15.4, z - 0.6), (x + 1.6, 15.9, z + 0.4), 8)]

    def dagger(x, z):
        return turn([B((x - 0.4, 15, z - 0.1), (x + 0.4, 17.6, z + 0.1), SL), B((x - 1.1, 17.6, z - 0.3), (x + 1.1, 18.1, z + 0.3), IR),
                     B((x - 0.35, 18.1, z - 0.3), (x + 0.35, 20, z + 0.3), LE), B((x - 0.5, 20, z - 0.4), (x + 0.5, 20.6, z + 0.4), IR)], "z", 22.5, (x, 15, z))

    def jug(x, z):
        return [rnd(15, 18, 1.7, BT, x, z, uv=pat(8)), sq(18, 19.4, 0.9, BT, x, z, uv=pat(8)), sq(19.4, 19.8, 1.2, BT, x, z, uv=pat(8)), bit((x + 1.2, 16.4, z - 0.3), (x + 2, 19, z + 0.3), 8)]

    def table(left, right, kit):
        els = [B((0, 13, 1), (16, 15, 15), OH), B((0, 11, 2.6), (16, 13, 3.6), DH), B((0, 11, 12.4), (16, 13, 13.4), DH), B((0, 4, 7.2), (16, 5.8, 8.8), OH)]
        for at, on in ((1, left), (12.4, right)):
            if on:
                els += [B((at, 0, 2), (at + 2.6, 1.6, 14), OH), B((at + 0.2, 1.6, 2.6), (at + 2.4, 13, 5), DV), B((at + 0.2, 1.6, 11), (at + 2.4, 13, 13.4), DV),
                        B((at + 0.5, 3.6, 5), (at + 2.1, 6.2, 11), DH), B((at + 0.2 if at < 8 else at + 1.7, 4.4, 7.6), (at + 0.9 if at < 8 else at + 2.4, 5.4, 8.4), PH),
                        B((at - 0.2, 15, 1), (at + 1, 15.15, 15), IR, faces=("up",) + SIDES), B((at - 0.2, 12.6, 0.85), (at + 1, 15.15, 1), IR, faces=("north", "up", "down", "west", "east")),
                        [bit((at + 0.1, 15.15, z), (at + 0.7, 15.3, z + 0.6), 0) for z in (2.4, 7.7, 13)]]
        if kit == 0:
            els += [tankard(4.6, 4.4), trencher(9.4, 10.6), jug(11.6, 4.6), dagger(5.4, 10.6)]
        elif kit == 1:
            els += [tankard(6, 4.2), tankard(12.6, 11.4), trencher(10.6, 5.4), dagger(6.4, 11)]
        elif kit == 2:
            els += [helm(5, 15.4, 8, nasal=False), B((9.4, 15, 9.8), (13.4, 15.4, 13.2), PH), bit((10, 15.4, 10.4), (12.4, 16.6, 12.4), 11), tankard(11.4, 4.4),
                    B((9.6, 15, 6.2), (12, 15.7, 8.4), LE), [bit((9.7 + i * 0.8, 15, 5), (10.2 + i * 0.8, 15.5, 6.2), 7) for i in range(3)]]   # a gauntlet
        else:
            els += [jug(4.4, 10.8), tankard(8.6, 4.6), trencher(5, 5.2), tankard(10.4, 11.2)]
        return els
    block("hall_table", "Hall Table", [table(True, True, 0), table(True, False, 1), table(False, False, 2), table(False, True, 3)], "run", shape=(0, 0, 1, 16, 15, 15))

    # ---- the hall bench: a thick plank on slab ends, a stretcher wedged through them
    def bench(left, right):
        els = [B((0, 7, 4.5), (16, 8.6, 11.5), OH), B((0, 3, 7.3), (16, 4.4, 8.7), DH)]
        for at, on in ((1.2, left), (12.8, right)):
            if on:
                w = at - 0.9 if at < 8 else at + 2
                els += [B((at, 0, 5), (at + 2, 7, 7), DV), B((at, 0, 9), (at + 2, 7, 11), DV), B((at, 3.4, 7), (at + 2, 7, 9), DV),
                        B((w, 2.6, 7.6), (w + 0.9, 4.8, 8.4), PH),
                        B((at - 0.3, 8.6, 4.5), (at + 2.3, 8.75, 11.5), IR, faces=("up",) + SIDES), B((at - 0.3, 7.4, 4.35), (at + 2.3, 8.75, 4.5), IR, faces=("north", "up", "down", "west", "east")),
                        B((at - 0.3, 7.4, 11.5), (at + 2.3, 8.75, 11.65), IR, faces=("south", "up", "down", "west", "east"))]
        return els
    block("hall_bench", "Hall Bench", [bench(True, True), bench(True, False), bench(False, False), bench(False, True)], "run", shape=(0, 0, 4.5, 16, 8.6, 11.5))

    # ---- the high seat: the guildmaster's, heavy and plain: oak slabs, a leather seat and back nailed on,
    # iron at its corners, a grey wolf-wool throw over one arm. Not a throne.
    arm = [B((1, 0, 2.6), (3.4, 15, 14.6), DV), B((0.7, 15, 2.2), (3.7, 16.6, 14.8), OH), B((0.6, 15.4, 2.05), (3.8, 16.75, 2.2), IR, faces=("north", "up", "down", "west", "east")),
           bit((1.7, 16.6, 2.8), (2.7, 16.9, 3.8), 0), B((0.9, 0, 2.5), (3.5, 1.4, 2.6), IR, faces=("north", "up", "west", "east"))]
    seat = [arm, mirror(arm), B((3.4, 0, 4), (12.6, 8.4, 14), OH), B((3.4, 5.4, 3.6), (12.6, 8.4, 4), DH), B((3.4, 8.4, 3.2), (12.6, 10, 12.6), LE),
            [bit((x, 8.9, 3.1), (x + 0.6, 9.5, 3.2), 0, faces=("north",)) for x in (4, 6.2, 9.2, 11.4)],
            B((1.4, 0, 12.6), (14.6, 28, 15), OH), B((3.6, 11.5, 12.3), (12.4, 24.5, 12.6), LE),
            [bit((x, y, 12.2), (x + 0.7, y + 0.7, 12.3), 0, faces=("north",)) for x in (3.9, 7.65, 11.4) for y in (11.9, 17.6, 23.4)],
            B((1, 28, 12.2), (15, 30, 15.4), DH), B((0.8, 28.4, 12), (15.2, 29.4, 12.2), IR, faces=("north", "up", "down", "west", "east")),
            [bit((x, 28.6, 11.9), (x + 0.6, 29.2, 12), 0, faces=("north",)) for x in (2, 5.2, 10.2, 13.4)],
            [[B((x, 30, 12.6), (x + 2, 31, 15), IR), B((x + 0.5, 31, 13.3), (x + 1.5, 32, 14.3), IR)] for x in (1.2, 12.8)],
            B((12.3, 15.6, 4.6), (16.2, 17.2, 10.6), WO), B((15.75, 9, 4.6), (16.2, 15.6, 10.6), WO), B((12.3, 12.6, 4.6), (12.75, 15.6, 10.6), WO)]   # the throw
    block("high_seat", "High Seat", tall(seat), "tall", shape=(1, 0, 2, 15, 16, 15))

    # ---- the banner: the guild's shield and crossed swords in iron on red-brown, hung from an iron rod
    banner = [F.box((0, 0, 15.6), (16, 16, 15.7), "mel_banner_lo", faces=("north",), shade=False), F.box((0, 16, 15.6), (16, 32, 15.7), "mel_banner_hi", faces=("north",), shade=False),
              B((1, 28.7, 15), (15, 29.7, 15.9), IR), [[B((x, 28.3, 14.8), (x + 1, 30.1, 16), IR), bit((x + 0.2, 28.9, 14.7), (x + 0.8, 29.5, 14.8), 0)] for x in (0.2, 14.8)],
              [B((x, 27.4, 14.9), (x + 1.6, 30, 15.95), LE) for x in (2.2, 7.2, 12.2)],
              [bit((x, 30.1, 15.4), (x + 0.4, 31.4, 15.8), 1) for x in (4.2, 11.4)], bit((4.2, 31, 15.4), (11.8, 31.4, 15.8), 1), B((7.4, 30.8, 15), (8.6, 32, 16), IR)]
    block("banner", "Banner", tall(banner), "tall", True, shape=(1, 0, 14.5, 15, 16, 16), collide=False)

    # ---- the great banner: the war banner four cells long, seen from both sides (it also hangs free under a beam)
    great = [[F.box((0, 0, 15.6), (16, 16, 15.7), f"mel_great_banner_{k}", faces=NS, shade=False)] for k in range(4)]
    great[3] += [B((0.5, 13, 15), (15.5, 14, 15.9), IR), [B((x, 12.4, 14.9), (x + 1.6, 14.6, 15.95), LE) for x in (2.2, 7.2, 12.2)],
                 [bit((x, 14, 15.3), (x + 0.5, 16, 15.8), 1) for x in (3.5, 12)]]
    block("great_banner", "Great Banner", great, "tall4", True, shape=(1, 0, 14.5, 15, 16, 16), collide=False)

    # ---- the trophy: an oak board on the wall with crossed swords, crossed axes, or a shield hewn in a fight
    board = [[B((x0, y0, 15.2), (x1, y1, 16), DV) for y0, y1, x0, x1 in ((4, 14, 2.5, 13.5), (2, 4, 4, 12), (14, 15, 4, 12))],
             [bit((x, 13, 15.1), (x + 0.7, 13.7, 15.2), 1, faces=("north",)) for x in (3.2, 12.1)]]
    swords = [turn(flipy(sword(8, 0.5, z, n=11, w=1.4, guard=2, grip=2.4), 8), "z", a, (8, 8, z)) for a, z in ((45, 14.5), (-45, 13.7))]
    axes = [turn(axe(8, 0.5, z, n=15, s=s), "z", a, (8, 8, z)) for a, z, s in ((45, 14.5, -1), (-45, 13.7, 1))]
    knot = [B((6.8, 6.8, 13.2), (9.2, 9.2, 13.5), LE), bit((7.5, 7.5, 13), (8.5, 8.5, 13.2), 0)]
    hewn = [stepped(NOTCHED, 14.2, 15.2, OH, "mel_shield_hewn"), boss(9.5)[0:1] and [B((6.7, 8.4, 13.7), (9.3, 11, 14.2), IR), B((7.3, 9, 13.3), (8.7, 10.4, 13.7), SL)],
            turn([B((10.2, 5.5, 13.6), (11, 12, 14.2), SL), bit((10.35, 12, 13.7), (10.85, 13, 14.1), 0)], "z", 22.5, (10.6, 5.5, 13.9))]     # a blade's end left in it
    block("trophy", "Trophy", [board + swords + knot, board + axes + knot, board + hewn], "variants", True, shape=(1, 1, 13, 15, 15, 16), collide=False)

    # ---- the bunk: two soldiers' beds one over the other, straw ticks and grey blankets, a ladder at its foot.
    # Drawn 32 long, its head at the west.
    def bed(y, made):
        els = [B((2, y, 1.4), (30, y + 3, 2.6), OH), B((2, y, 13.4), (30, y + 3, 14.6), OH), B((2, y + 0.6, 2.6), (16, y + 1.6, 13.4), DH), B((16, y + 0.6, 2.6), (30, y + 1.6, 13.4), DH),
               B((2, y + 1.6, 2.6), (16, y + 4, 13.4), "mel_ticking"), B((16, y + 1.6, 2.6), (30, y + 4, 13.4), "mel_ticking"),
               B((0.4, y, 3), (1.6, y + 7, 13), OH), B((3, y + 4, 4.4), (8.4, y + 5.8, 11.6), LI)]
        if made:                                                  # the blanket drawn up, the sheet turned back over it
            els += [B((12, y + 4, 2.5), (16, y + 4.6, 13.5), "mel_blanket"), B((16, y + 4, 2.5), (30, y + 4.6, 13.5), "mel_blanket"),
                    B((12, y + 1.2, 1.15), (16, y + 4.6, 1.4), "mel_blanket"), B((16, y + 1.2, 1.15), (30, y + 4.6, 1.4), "mel_blanket"),
                    B((10.4, y + 4, 2.5), (12, y + 4.9, 13.5), LI), B((10.4, y + 2.6, 1.15), (12, y + 4.9, 1.4), LI)]
        else:                                                     # rolled and strapped at the foot
            els += [B((24, y + 4, 3.4), (28.6, y + 7.6, 12.6), {"*": "mel_blanket", "north": WO, "south": WO}), [B((23.9, y + 4, z), (28.7, y + 7.7, z + 0.8), LE) for z in (5, 10.2)]]
        return els
    bunk = [[B((x, 0, z), (x + 2, 30, z + 2), DV) for x in (0, 30) for z in (1, 13)], [sq(30, 30.6, 1.0, IR, x, z) for x in (1, 31) for z in (2, 14)],
            bed(4, True), bed(19, False),
            [B((30.4, y, 3), (31.6, y + 1.2, 13), PH) for y in (3, 8.5, 14, 19.5, 25)],                          # the ladder at the foot
            B((0.4, 26, 3), (1.6, 28, 13), OH), B((2, 26.5, 13.6), (16, 28, 14.4), OH), B((16, 26.5, 13.6), (30, 28, 14.4), OH),   # a rail by the upper bed
            bit((5, 0, 5), (7.2, 3.4, 7), 7), bit((5, 0, 3.6), (7.2, 1.2, 5), 7), bit((8.4, 0, 5.4), (10.6, 3.4, 7.4), 7), bit((8.4, 0, 4), (10.6, 1.2, 5.4), 7),   # boots
            B((18, 0, 5), (26, 3.6, 11), OH), B((18.9, 0, 4.9), (19.9, 3.7, 11.1), IR), B((24.1, 0, 4.9), (25.1, 3.7, 11.1), IR)]   # a kit box
    west, east = split(flat(bunk), 0)
    block("bunk", "Bunk", split(west, 1) + split(east, 1), "bunk", shape=(0, 0, 1, 16, 16, 15))

    # ---- the surgeon's table: a scrubbed board under a linen sheet, the saw, knife and probes laid out, a bowl
    # and bandage, a strap to hold a man still, a bucket under it
    surgeon = [[B((x, 0, z), (x + 2, 12, z + 2), DV) for x in (0.8, 13.2) for z in (2.8, 11.2)], B((0, 12, 2), (16, 13.5, 14), OH),
               B((2.8, 4, 3.4), (13.2, 5.2, 4.4), DH), B((2.8, 4, 11.6), (13.2, 5.2, 12.6), DH),
               B((1.5, 13.5, 2), (14.5, 13.8, 14), LI), B((1.5, 10.4, 1.8), (14.5, 13.8, 2), LI), B((1.5, 11, 14), (14.5, 13.8, 14.2), LI),
               bit((2.4, 13.8, 3.6), (7.6, 14, 5), 0), [bit((2.6 + i, 13.8, 3.3), (3.1 + i, 14, 3.6), 0) for i in range(5)], B((7.6, 13.8, 3.3), (10, 14.5, 5.2), OV),   # the saw
               bit((2.6, 13.8, 6.6), (6, 13.95, 7.3), 0), B((6, 13.8, 6.5), (8, 14.2, 7.4), LE),                 # the knife
               bit((2.6, 13.8, 8.6), (7.4, 13.95, 8.9), 1), bit((2.6, 13.8, 9.8), (6.6, 13.95, 10.1), 1), bit((6.6, 13.8, 9.6), (7.6, 14, 10.3), 1),   # probes
               rnd(13.8, 15.4, 2.3, BT, 11.6, 6.2, uv=pat(13)), sq(15.4, 15.42, 1.5, "mel_water", 11.6, 6.2, faces=("up",)),
               B((12.6, 15.1, 5.4), (14.6, 15.5, 7), LI), B((14.2, 13.8, 5.4), (14.6, 15.1, 7), LI),             # a cloth over its rim
               B((10, 13.8, 10), (12.6, 15.6, 12.4), LI), bit((10.6, 14.2, 9.95), (12, 15.2, 10), 3, faces=("north",)), bit((11, 14.5, 9.9), (11.6, 14.9, 9.95), 7, faces=("north",)),
               B((3.4, 13.8, 11), (5.4, 16.2, 13), BT, uv=pat(8)), bit((3.9, 16.2, 11.5), (4.9, 17, 12.5), 8), bit((4.05, 17, 11.65), (4.75, 17.5, 12.35), 5),   # a jar
               B((8.2, 13.8, 2), (9.4, 14, 14), LE), B((8.2, 9.4, 1.6), (9.4, 14, 1.8), LE), B((8, 10, 1.4), (9.6, 11.2, 1.6), IR),      # the strap and its buckle
               bit((12.4, 13.8, 11.4), (13.6, 13.9, 12.8), 10, faces=("up",)),
               rnd(0, 5, 2.6, STAVE, 8, 8.2), rnd(1.2, 2, 2.75, IR, 8, 8.2), sq(5, 5.02, 1.7, "mel_water", 8, 8.2, faces=("up",))]   # the bucket
    block("surgeon_table", "Surgeon's Table", [surgeon], shape=(0, 0, 2, 16, 14, 14))

    # ---- the bandage shelf: an open press on the wall: rolled bandages, folded linen, jars of salve
    def roll(x, y):
        return [B((x, y, 11.6), (x + 2, y + 2, 15), LI), bit((x + 0.6, y + 0.6, 11.55), (x + 1.4, y + 1.4, 11.6), 5, faces=("north",))]

    def pot(x, y, i=8, w=2.4, h=3.0):
        return [B((x, y, 12), (x + w, y + h, 14.4), BT, uv=pat(i)), B((x - 0.2, y + h, 11.8), (x + w + 0.2, y + h + 0.6, 14.6), LI), bit((x - 0.25, y + h - 0.3, 11.75), (x + w + 0.25, y + h, 14.65), 5)]
    press = [B((0, 1, 15.2), (16, 16, 16), DH), B((0, 1, 11), (1.2, 16, 15.2), DV), B((14.8, 1, 11), (16, 16, 15.2), DV),
             [B((1.2, y, 11), (14.8, y + 1, 15.2), OH) for y in (1, 8)], B((0, 15, 10.6), (16, 16, 15.2), OH),
             [roll(x, 2) for x in (1.6, 3.8, 6, 8.2)], [roll(x, 4) for x in (2.7, 4.9, 7.1)], pot(11.2, 2),
             [B((1.8, 9 + i, 11.5), (7, 10 + i, 15), LI if i % 2 == 0 else "mel_ticking") for i in range(4)],
             pot(8.2, 9, 13, 2, 2.4), pot(11, 9, 8, 2.6, 3.6)]
    block("bandage_shelf", "Bandage Shelf", [press], wall=True, shape=(0, 1, 10.5, 16, 16, 16), collide=False)

    # ---- the quartermaster's desk: a counter with drawers, pigeonholes at its back, the ledger open, tally
    # sticks, ink and quill, the keys of the stores
    desk = [B((0.5, 0, 3.6), (15.5, 11, 14.5), OH), B((0, 11, 3), (16, 12.5, 15), DH), B((0, 0, 3.4), (16, 1.4, 14.7), DH),
            [[B((x, y, 3.4), (x + 6, y + 3.6, 3.6), DH), bit((x + 2.5, y + 1.4, 3.1), (x + 3.5, y + 2.2, 3.4), 1)] for x in (1.4, 8.6) for y in (2.2, 6.6)],
            B((0.5, 12.5, 11.6), (15.5, 19, 15), DH), [F.box((x, 13.2, 11.57), (x + 4, 18.2, 11.57), "soot", faces=("north",)) for x in (1.2, 6, 10.8)],
            [bit((x, y, 11.2), (x + 1.2, y + 1.2, 11.9), 3) for x, y in ((1.6, 13.2), (3, 13.2), (2.3, 14.4), (11.2, 13.2), (13, 13.2))], B((6.6, 13.2, 11.3), (9.4, 14.2, 12), LE),
            B((2, 12.5, 4.6), (9, 13, 10), LE), F.box((2.3, 13.02, 4.9), (5.4, 13.02, 9.7), "mel_page", faces=("up",)), F.box((5.6, 13.02, 4.9), (8.7, 13.02, 9.7), "mel_page", faces=("up",)),
            B((2.3, 13, 4.9), (8.7, 13.02, 9.7), LI, faces=SIDES),
            rnd(12.5, 14.3, 1.2, IR, 11.2, 5.4), sq(14.3, 14.32, 0.6, BT, 11.2, 5.4, faces=("up",), uv=pat(9)),   # ink
            turn([bit((11, 14, 5.2), (11.4, 19.5, 5.6), 3), bit((10.6, 16.5, 5.3), (11.8, 19, 5.5), 6)], "z", -22.5, (11.2, 14, 5.4)),   # the quill
            [B((10.4 + i * 0.9, 12.5, 7.6), (11.1 + i * 0.9, 13.1, 10.6), PH) for i in range(4)], B((10.2, 12.5, 8.6), (14.2, 13.25, 9.4), LE),   # tally sticks, tied
            [bit((10.4 + i * 0.9, 13.1, 7.9 + k * 0.6), (11.1 + i * 0.9, 13.15, 8.1 + k * 0.6), 4, faces=("up",)) for i in range(4) for k in range(1 + i % 2)],
            bit((13.2, 12.5, 4.2), (14.6, 12.7, 5.6), 1), bit((13.6, 12.5, 5.6), (14, 12.7, 7), 1), bit((13.4, 12.5, 6.6), (14.4, 12.7, 7), 1),   # a ring and its key
            bit((0.9, 12.5, 4.4), (1.7, 13.3, 5.2), 10)]                                                         # sealing wax
    block("quartermaster_desk", "Quartermaster's Desk", [desk], shape=(0, 0, 3, 16, 13, 15))

    # ---- the arms chest: oak bound in iron, a hasp and lock, a ring at each end
    chest = [B((1, 0, 3), (15, 8, 13), OH), B((1, 8, 3), (15, 10.6, 13), OH), B((2, 10.6, 4), (14, 11.6, 12), OH), B((1, 7.7, 2.9), (15, 8.1, 13.1), DH),
             [[B((x, 0, 2.8), (x + 1.6, 10.6, 13.2), IR), B((x, 10.6, 3.8), (x + 1.6, 11.8, 12.2), IR), [bit((x + 0.5, y, 2.7), (x + 1.1, y + 0.6, 2.8), 0, faces=("north",)) for y in (1.4, 5, 9.2)]]
              for x in (2.6, 11.8)],
             [B((x, 0, z), (x + 1.4, 2, z + 1.4), IR) for x in (0.8, 13.8) for z in (2.8, 11.8)],
             B((6.8, 4.6, 2.6), (9.2, 7.4, 3), IR), B((7.5, 7.4, 2.7), (8.5, 9.6, 3), IR), bit((7.6, 5.4, 2.5), (8.4, 6.2, 2.6), 4, faces=("north",)),
             [[B((x, 5.4, 6.4), (x + 0.4, 6.2, 7), IR), B((x, 5.4, 9), (x + 0.4, 6.2, 9.6), IR), B((x, 3.6, 6.4), (x + 0.4, 5.4, 9.6), IR, faces=WE + UD)] for x in (0.6, 15)]]
    block("arms_chest", "Arms Chest", [chest], shape=(1, 0, 3, 15, 12, 13))

    # ---- the brazier: an iron basket of coals on three legs. Only the coals and the flame are unshaded.
    def bars(y0, y1, r, w=0.8):
        return [B((8 - r, y0, 8 - r), (8 + r, y1, 8 - r + w), IR), B((8 - r, y0, 8 + r - w), (8 + r, y1, 8 + r), IR),
                B((8 - r, y0, 8 - r + w), (8 - r + w, y1, 8 + r - w), IR), B((8 + r - w, y0, 8 - r + w), (8 + r, y1, 8 + r - w), IR)]
    brazier = [[B((x, 0, z), (x + 1.2, 8, z + 1.2), IR) for x, z in ((3.4, 3.4), (11.4, 3.4), (3.4, 11.4), (11.4, 11.4))],
               [B((x, 0, z), (x + 2, 0.6, z + 2), IR) for x, z in ((2.6, 2.6), (11.4, 2.6), (2.6, 11.4), (11.4, 11.4))],
               bars(3.6, 4.4, 4.6), sq(8, 9, 4.6, IR), bars(9, 10, 5.4, 1), bars(13.4, 14.4, 5.4, 1),
               [B((x, 10, z), (x + 0.8, 13.4, z + 0.8), IR) for x, z in ((2.6, 2.6), (12.6, 2.6), (2.6, 12.6), (12.6, 12.6), (7.6, 2.6), (7.6, 12.6), (2.6, 7.6), (12.6, 7.6))],
               glow((3.6, 9, 3.6), (12.4, 13, 12.4)), glow((5, 13, 5), (11, 14.2, 11)), glow((6.5, 14.2, 6.8), (9.5, 15, 9.6)),
               F.cross((8, 14.6, 8), 6, 7, "flame")]
    block("brazier", "Brazier", [brazier], shape=(2.5, 0, 2.5, 13.5, 15, 13.5), light=14)

    # ---- the chandelier: an iron cartwheel hung flat on a chain, a candle over every spoke
    def eight(el_fn):
        return [el_fn(None), el_fn(("y", 45, (8, 4, 8)))]
    wheel = [eight(lambda r: [B((5.1, 3.4, 1), (10.9, 4.8, 2.2), IR, rot=r), B((5.1, 3.4, 13.8), (10.9, 4.8, 15), IR, rot=r),
                              B((1, 3.4, 5.1), (2.2, 4.8, 10.9), IR, rot=r), B((13.8, 3.4, 5.1), (15, 4.8, 10.9), IR, rot=r),
                              B((7.5, 3.7, 2.2), (8.5, 4.5, 13.8), IR, rot=r), B((2.2, 3.7, 7.5), (13.8, 4.5, 8.5), IR, rot=r)]),
             rnd(3, 5.2, 1.7, IR), sq(5.2, 5.8, 0.8, IR), sq(2.4, 3, 0.8, IR), bit((7.6, 1.6, 7.6), (8.4, 2.4, 8.4), 0),
             [B((7.7, y, 7.4), (8.3, y + 1.5, 8.6), IR) if i % 2 else B((7.4, y, 7.7), (8.6, y + 1.5, 8.3), IR) for i, y in enumerate(5.8 + 1.2 * k for k in range(8))],
             sq(15.3, 16, 1.6, IR),
             [[sq(4.8, 5.3, 0.9, SL, x, z), candle(x, 5.3, z, 2.4)] for x, z in ((8, 1.6), (8, 14.4), (1.6, 8), (14.4, 8), (3.5, 3.5), (12.5, 3.5), (3.5, 12.5), (12.5, 12.5))]]
    block("chandelier", "Wheel Chandelier", [wheel], "hang", shape=(1, 2, 1, 15, 16, 15), light=15, collide=False)
    # ---- the timber post: squared oak a third of a block thick, stacked to the height wanted; its head with a brace up
    # each way to the plate it carries (they reach into the cells beside it); and a length with a lantern on an iron arm
    shaft = [B((5, 0, 5), (11, 16, 11), OV)]
    head = shaft + [B((4, 3, 7), (6, 19, 9), DV, rot=("z", 45, (5, 3, 8))), B((10, 3, 7), (12, 19, 9), DV, rot=("z", -45, (11, 3, 8))),
                    B((4.5, 14.5, 4.5), (11.5, 16, 11.5), OH)]
    lit = shaft + [B((7.5, 12, 1.5), (8.5, 13, 5), IR), B((7.6, 10.8, 2.4), (8.4, 12, 3.2), IR), sq(10.2, 10.8, 1.9, IR, 8, 2.8),
                   glow((6.5, 6.4, 1.3), (9.5, 10.2, 4.3)), sq(5.8, 6.4, 1.9, IR, 8, 2.8),
                   [B((x, 6.4, z), (x + 0.4, 10.2, z + 0.4), IR) for x in (6.3, 9.3) for z in (1.1, 4.1)]]     # the lantern's cage
    # the light is the lantern's alone: CapitalFurniture.LIT_PART keeps the bare lengths dark
    block("post", "Timber Post", [shaft, head, lit], "variants", shape=(5, 0, 5, 11, 16, 11), light=13)

    # ---- the water barrel: an open cask full to the brim, a dipper hooked on its rim
    water = [cask(13, 5.5, "mel_water"),
             B((11.6, 13, 7.5), (14.6, 13.6, 8.5), IR), B((11.6, 12.2, 7.5), (12.2, 13, 8.5), IR), B((13.9, 9.4, 7.6), (14.5, 13, 8.4), PV),
             B((13.3, 7, 6.8), (15.5, 9.4, 9.2), PH), sq(9.4, 9.42, 0.7, "soot", 14.4, 8, faces=("up",)),
             bit((2.4, 0, 12.6), (5, 0.2, 14.4), 15, faces=("up",))]                                             # a wet patch on the ground
    block("water_barrel", "Water Barrel", [water], shape=(2, 0, 2, 14, 13, 14))

    # ---- the tally board: bouts and names chalked on slate in an oak frame, the chalk and a rag on its ledge
    tally = [B((1, 3, 15.2), (15, 15, 16), {"*": DH, "north": "mel_tally"}, uv={"north": (1, 1, 15, 13)}),
             B((0.4, 14.6, 14.8), (15.6, 15.8, 16), OH), B((0.4, 2.4, 14.8), (1.4, 14.6, 16), OV), B((14.6, 2.4, 14.8), (15.6, 14.6, 16), OV),
             B((0.4, 1.4, 13.4), (15.6, 2.6, 16), OH), bit((4, 2.6, 14), (5.6, 3.1, 14.6), 6), bit((6.4, 2.6, 13.9), (7.2, 3, 14.5), 6),
             B((10.4, 2.6, 13.5), (13.4, 3, 15), LI), B((11, 0.2, 13.2), (13, 2.6, 13.4), LI),
             [[B((x, 15.4, 15.3), (x + 0.8, 16, 16), IR), bit((x + 0.1, 14.9, 14.7), (x + 0.7, 15.5, 14.8), 0, faces=("north",))] for x in (3, 12.2)]]
    block("tally_board", "Tally Board", [tally], wall=True, shape=(0, 1, 13, 16, 16, 16), collide=False)

    # ---- the peg rail: an oak rail on the wall with iron pegs, and what a fighter hangs up between bouts:
    # a padded jack and a coil of rope; a helm, a towel and a waster; a shirt, a sword belt and a water skin
    pegs = [B((0, 11, 15), (16, 13.4, 16), OH), B((0, 10.6, 15.4), (16, 11, 16), DH),
            [[B((x, 11.8, 13.2), (x + 0.8, 12.6, 15), IR), B((x - 0.1, 11.7, 13), (x + 0.9, 12.7, 13.2), SL)] for x in (1.6, 5.6, 9.6, 13.6)]]
    jack = [B((0.4, 2, 14), (7, 11.6, 15), LE), B((-0.6, 7.4, 14.1), (0.4, 11.4, 15), LE), B((7, 7.4, 14.1), (8, 11.4, 15), LE),
            B((0.4, 5, 13.8), (7, 6, 14), IR), B((3.2, 4.8, 13.6), (4.4, 6.2, 13.8), SL), [B((3.6, y, 13.8), (4, y + 0.5, 14), PH) for y in (7.2, 8.6, 10)],
            B((10.4, 4.6, 14.2), (15.4, 5.8, 15), ROPE), B((10.4, 10, 14.2), (15.4, 11.2, 15), ROPE), B((10.4, 5.8, 14.2), (11.6, 10, 15), ROPE),
            B((14.2, 5.8, 14.2), (15.4, 10, 15), ROPE), B((10.8, 5, 13.7), (15, 5.6, 14.2), ROPE), B((10.8, 10.2, 13.7), (15, 10.8, 14.2), ROPE)]
    kit = [helm(3, 7.2, 12.4, nasal=False), B((1, 10.6, 13.2), (5, 11.8, 14), LE),
           B((6.4, 1.5, 14.4), (9.4, 11.6, 15), LI), B((6.4, 1.5, 14.2), (9.4, 2.4, 14.4), "mel_ticking"),
           waster(13.9, 14.4, 13.4)]
    shirt = [B((0.6, 2.6, 14.2), (6.6, 11.6, 15), LI), B((-0.4, 7.6, 14.3), (0.6, 11.4, 15), LI), B((6.6, 7.6, 14.3), (7.6, 11.4, 15), LI),
             B((9.2, 1, 14.2), (10.2, 12, 15), LE), B((8.6, -1, 13.8), (10.8, 4, 14.2), LE), B((8.8, 4, 13.8), (10.6, 4.6, 14.2), IR), B((9.1, 4.6, 13.7), (10.3, 7.6, 14.1), SL),
             B((12.2, 4, 13.4), (15.2, 9.6, 15), LE), B((13.2, 9.6, 13.8), (14.2, 11.8, 14.8), LE), B((13.3, 11.2, 13.7), (14.1, 12, 14.9), PH)]
    block("peg_rail", "Peg Rail", [pegs + jack, pegs + kit, pegs + shirt], "variants", True, shape=(0, 1, 13, 16, 14, 16), collide=False)

    # ---- the curtain: undyed linen on an iron rod across an opening two cells high, drawn half back (turn it about for
    # the other side); its third part is the rod alone, for the open span between two
    cloth = [[B((i * 1.6, 1, 7.2 + (i % 2) * 0.6), (i * 1.6 + 1.6, 29.6, 8.2 + (i % 2) * 0.6), LI) for i in range(6)],
             [B((i * 1.6, 1, 7.15 + (i % 2) * 0.6), (i * 1.6 + 1.6, 2.4, 8.25 + (i % 2) * 0.6), "mel_ticking") for i in range(6)],
             B((0, 29.6, 7.5), (16, 30.6, 8.5), IR), [B((x, 29.3, 7.2), (x + 0.6, 30.9, 8.8), SL) for x in (0.5, 2.1, 3.7, 5.3, 6.9, 8.5)]]
    rod = [B((0, 13.6, 7.5), (16, 14.6, 8.5), IR), [B((x, 13.3, 7.2), (x + 0.6, 14.9, 8.8), SL) for x in (0.4, 1.4)]]
    block("curtain", "Linen Curtain", tall(cloth) + [flat(rod)], "variants", shape=(0, 0, 7, 16, 16, 9), collide=False)

    # ---- the stool: three legs and a round oak seat, a leather pad nailed on
    stool = [rnd(7.4, 9, 4.4, OH), sq(9, 9.5, 3, LE), [bit((x, 9.5, z), (x + 0.5, 9.6, z + 0.5), 0, faces=("up",)) for x, z in ((5.4, 5.4), (10.1, 5.4), (5.4, 10.1), (10.1, 10.1))],
             [B((x, 0, z), (x + 1.6, 7.4, z + 1.6), DV) for x, z in ((4.2, 4.4), (10.2, 4.4), (7.2, 10.4))], B((5.8, 3, 4.8), (10.2, 4, 5.8), DH)]
    block("stool", "Stool", [stool], shape=(3.5, 0, 3.5, 12.5, 9.5, 12.5))


# ---------------------------------------------------------------- pictures and checks

VIEWS = {"front": (-0.55, 0.5, -1.0), "right": (0.75, 0.55, -1.0), "back": (0.6, 0.6, 1.0), "above": (-0.5, 1.3, -1.0)}


def _scenes(kind):
    """name -> cells (x, y, z, part, turn) of a picture of a piece of this kind."""
    if kind == "tall":
        return {"": [(0, 0, 0, 0, 0), (0, 1, 0, 1, 0)]}
    if kind == "tall4":
        return {"": [(0, k, 0, k, 0) for k in range(4)]}
    if kind == "run":
        return {"": [(0, 0, 0, 0, 0)], "2": [(0, 0, 0, 1, 0), (1, 0, 0, 3, 0)], "4": [(0, 0, 0, 1, 0), (1, 0, 0, 2, 0), (2, 0, 0, 2, 0), (3, 0, 0, 3, 0)],
                "3 north-south": [(0, 0, 0, 1, 90), (0, 0, 1, 2, 90), (0, 0, 2, 3, 90)]}
    if kind == "variants":
        return {str(i): [(0, 0, 0, i, 0)] for i in range(3)}
    if kind == "bunk":
        return {"": [(0, 0, 0, 0, 0), (0, 1, 0, 1, 0), (1, 0, 0, 2, 0), (1, 1, 0, 3, 0)]}
    if kind == "hang":
        return {"": [(0, 1, 0, 0, 0)]}
    return {"": [(0, 0, 0, 0, 0)]}


def _ring():
    """A sparring ring five cells square of the three ring blocks: (id, x, z, part, turn)."""
    P, R, C = "castle_melee_ring_post", "castle_melee_ring_rope", "castle_melee_ring_corner"
    cells = [(C, 0, 0, 0, 0), (C, 4, 0, 0, 90), (C, 4, 4, 0, 180), (C, 0, 4, 0, 270)]
    for i in (1, 3):
        cells += [(R, i, 0, 0, 0), (R, i, 4, 0, 0), (R, 0, i, 0, 90), (R, 4, i, 0, 90)]
    return cells + [(P, 2, 0, 2, 0), (P, 2, 4, 2, 0), (P, 0, 2, 2, 90), (P, 4, 2, 2, 90)]


def _draw(F, rm, cells, view, wall=False, size=300):
    """cells: (id, x, y, z, part, turn). A picture from ``view`` (the way to the camera)."""
    import numpy as np
    names, imgs, quads = [], [], []

    def tex(n, img):
        if n not in names:
            names.append(n)
            imgs.append(img)
        return names.index(n)
    floor, stone = tex("#floor", Image.new("RGBA", (2, 2), (150, 140, 120, 255))), tex("#wall", Image.new("RGBA", (2, 2), (112, 110, 112, 255)))
    for bid, cx, cy, cz, part, turn in cells:
        b = F.blocks[bid]
        for el in b["parts"][part]:
            for _, pos, uv, t in rm.element_faces(el, {n: n for n in F.used(b["parts"][part], b["extra"])}):
                p = np.array(pos, dtype=float).reshape(4, 3)
                for _ in range(turn // 90):
                    p = np.stack([16 - p[:, 2], p[:, 1], p[:, 0]], axis=1)
                quads.append((tex(t, F.mats[t]), p + np.array([cx, cy, cz]) * 16, uv))
        x, z = cx * 16, cz * 16
        if cy == 0 or wall:
            quads.append((floor, np.array([[x, -0.05, z], [x + 16, -0.05, z], [x + 16, -0.05, z + 16], [x, -0.05, z + 16]], dtype=float), [0, 0, 1, 0, 1, 1, 0, 1]))
        if wall:
            y = cy * 16
            quads.append((stone, np.array([[x, y, z + 16.05], [x + 16, y, z + 16.05], [x + 16, y + 16, z + 16.05], [x, y + 16, z + 16.05]], dtype=float), [0, 0, 1, 0, 1, 1, 0, 1]))

    def basis(cam):
        f = -np.array(cam, dtype=float) / np.linalg.norm(cam)
        r = np.cross(f, [0.0, 1.0, 0.0])
        r /= np.linalg.norm(r)
        return np.stack([r, np.cross(r, f), f])
    R = basis((-1.0, 0.85, -1.0)).T @ basis(view)                 # turns the scene so that render_thumb's own camera sees it from ``view``
    return rm.render_thumb([(t, (p @ R.T).reshape(-1).tolist(), uv) for t, p, uv in quads], imgs, size=size, ss=2)


def pictures(out, only):
    import sys
    from pathlib import Path
    sys.path.insert(0, str(Path(__file__).parent))
    import gen_castle_furniture as G
    import registry_models as rm
    F = G.load()
    out = Path(out)
    out.mkdir(parents=True, exist_ok=True)
    kinds = sys.modules["castle_furniture_melee"].PREVIEW
    sheet = []

    def strip(tiles, path):
        img = Image.new("RGB", (len(tiles) * 310, 330), (58, 54, 60))
        d = ImageDraw.Draw(img)
        for n, (label, t) in enumerate(tiles):
            img.paste(t, (n * 310 + 5, 5), t)
            d.text((n * 310 + 9, 312), label, fill=(240, 230, 200))
        img.save(path)
    for bid, (kind, wall) in kinds.items():
        name = bid[len("castle_melee_"):]
        if kind == "rope":
            cells = [[(i, x, 0, z, p, t) for i, x, z, p, t in _ring()]]
            tiles = [("ring 5 x 5 " + v, _draw(F, rm, cells[0], VIEWS[v])) for v in ("front", "above")] + [("rope span", _draw(F, rm, [(bid, 0, 0, 0, 0, 0)], VIEWS["front"]))]
        else:
            scenes = {k: [(bid, *c) for c in cells] for k, cells in _scenes(kind).items()}
            first = next(iter(scenes))
            tiles = [((k + " " + v).strip(), _draw(F, rm, cells, VIEWS[v], wall)) for k, cells in scenes.items()
                     for v in (("front", "right", "back") if k == first and not wall else ("front", "right") if k == first else ("front",))]
            if kind == "corner":
                tiles += [("turned " + str(t), _draw(F, rm, [(bid, 0, 0, 0, 0, t)], VIEWS["above"])) for t in (0, 90)]
        sheet.append((name, tiles[0][1]))
        if not only or name in only or bid in only:
            strip(tiles, out / f"{name}.png")
    cols = 6
    img = Image.new("RGB", (cols * 310, ((len(sheet) + cols - 1) // cols) * 330), (58, 54, 60))
    d = ImageDraw.Draw(img)
    for n, (label, t) in enumerate(sheet):
        img.paste(t, (n % cols * 310 + 5, n // cols * 330 + 5), t)
        d.text((n % cols * 310 + 9, n // cols * 330 + 312), label, fill=(240, 230, 200))
    img.save(out / "sheet.png")
    far = img.resize((img.width // 5, img.height // 5), Image.BOX)   # the set as from ten blocks off
    far.resize((far.width * 2, far.height * 2), Image.NEAREST).save(out / "sheet_far.png")
    print(f"{len(sheet)} pieces drawn to {out}")


def check():
    """Every blockstate of the set names models that exist, every model textures that exist; item, loot, lang, tag
    and the generated list have each piece; every box lies in a model's bounds."""
    import json
    import re
    import sys
    from pathlib import Path
    sys.path.insert(0, str(Path(__file__).parent))
    import gen_castle_furniture as G
    F = G.load()
    ids = [b for b in F.blocks if b.startswith("castle_melee_")]
    lang = json.loads((G.A / "lang/en_us.json").read_text(encoding="utf-8"))
    axe = json.loads((G.D / "minecraft/tags/block/mineable/axe.json").read_text(encoding="utf-8"))["values"]
    java = (G.ROOT / "src/main/java/com/mechanical/capital/CapitalFurnitureList.java").read_text(encoding="utf-8")
    defs = re.findall(r'new Def\("(\w+)", new double\[\] \{([^}]*)\}, (\d+), (true|false), (\d)\)', java)
    assert len(defs) == len(F.blocks) == java.count("new Def("), (len(defs), len(F.blocks))
    listed = {d[0]: d for d in defs}
    models = textures = lit = 0
    for bid in ids:
        b = F.blocks[bid]
        state = json.loads((G.A / f"blockstates/{bid}.json").read_text(encoding="utf-8"))
        assert len(state["variants"]) == 16, bid
        for v in state["variants"].values():
            assert v["model"].startswith("mechanical:") and (G.A / f"models/{v['model'][11:]}.json").exists(), (bid, v)
        used = sorted({v["model"] for v in state["variants"].values()})
        assert len(used) == len(b["parts"]), bid
        for m in used:
            model = json.loads((G.A / f"models/{m[11:]}.json").read_text(encoding="utf-8"))
            models += 1
            for key, t in model["textures"].items():
                assert t.startswith("mechanical:block/castle/") and (G.A / f"textures/{t[11:]}.png").exists(), (m, key, t)
                textures += 1
            for e in model["elements"]:
                assert all(-16 <= v <= 32 for v in e["from"] + e["to"]) and all(a <= c for a, c in zip(e["from"], e["to"])), (m, e)
                assert all(f["texture"][1:] in model["textures"] for f in e["faces"].values()), (m, e)
                assert all(0 <= v <= 16 for f in e["faces"].values() for v in f["uv"]), (m, e)
                if "light_emission" in e:
                    lit += 1
                    assert e.get("shade") is False and b["light"] > 0, (m, e)
        for p in (G.A / f"items/{bid}.json", G.D / f"mechanical/loot_table/blocks/{bid}.json"):
            json.loads(p.read_text(encoding="utf-8"))
        assert lang.get(f"block.mechanical.{bid}") == b["name"], bid
        assert "mechanical:" + bid in axe, bid
        d = listed[bid]
        assert [float(v) for v in d[1].split(",")] == [float(v) for v in b["shape"]] and int(d[2]) == b["light"] and int(d[4]) == len(b["parts"]), d
        assert (d[3] == "true") == b["collide"], d
    own = sorted(n for n in F.mats if n.startswith("mel_"))
    unused = [n for n in own if not any(n in F.used(p, b["extra"]) for bid in ids for b in [F.blocks[bid]] for p in b["parts"])]
    print(f"{len(ids)} pieces, {models} models, {textures} texture references, {len(own)} own textures ({len(unused)} unused: {unused}), "
          f"{lit} glowing boxes, {len(defs)} entries in CapitalFurnitureList: all there")


if __name__ == "__main__":
    import sys
    if "--check" in sys.argv:
        check()
    else:
        pictures(sys.argv[1], set(sys.argv[2:]))
